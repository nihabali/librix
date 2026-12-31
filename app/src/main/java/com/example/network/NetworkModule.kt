package com.example.network

import android.content.Context
import com.example.core.FormatUtils
import com.example.domain.model.ProxyMode
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import okhttp3.Authenticator
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import retrofit2.Retrofit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ProxyConfig(
  val mode: ProxyMode = ProxyMode.NONE,
  val host: String = "",
  val port: Int = 8080,
  val username: String = "",
  val password: String = ""
)

object NetworkModule {

  private const val USER_AGENT = "Librix/1.0 (Android; Native Internet Archive Client)"

  @Volatile
  private var cacheDir: File? = null

  @Volatile
  private var httpCache: Cache? = null

  @Volatile
  private var currentProxy: ProxyConfig = ProxyConfig()

  @Volatile
  private var currentDnsConfig: DnsConfig = DnsConfig()

  private val smartDnsResolver = SmartDnsResolver(DnsConfig())

  private val sharedConnectionPool = ConnectionPool(12, 5, TimeUnit.MINUTES)

  @Volatile
  private var apiClientInstance: OkHttpClient = buildApiClient(ProxyConfig(), DnsConfig(), null)

  @Volatile
  private var downloadClientInstance: OkHttpClient = buildDownloadClient(ProxyConfig())

  @Volatile
  private var imageClientInstance: OkHttpClient = buildImageClient(ProxyConfig(), DnsConfig(), null)

  @Volatile
  private var currentHttpCacheLimitMb: Int = 32

  @Volatile
  private var cookieHeaderProvider: (() -> String?)? = null

  val okHttpClient: OkHttpClient
    get() = apiClientInstance

  val downloadOkHttpClient: OkHttpClient
    get() = downloadClientInstance

  val imageOkHttpClient: OkHttpClient
    get() = imageClientInstance

  fun isInitialized(): Boolean = httpCache != null

  fun setCookieHeaderProvider(provider: (() -> String?)?) {
    cookieHeaderProvider = provider
  }

  fun init(
    context: Context,
    proxy: ProxyConfig = ProxyConfig(),
    dnsConfig: DnsConfig = DnsConfig(),
    httpCacheLimitMb: Int = 32,
    cookieHeaderProvider: (() -> String?)? = this.cookieHeaderProvider
  ) {
    this.cookieHeaderProvider = cookieHeaderProvider
    val dir = File(context.applicationContext.cacheDir, "http_cache")
    if (!dir.exists()) dir.mkdirs()
    cacheDir = dir
    currentHttpCacheLimitMb = httpCacheLimitMb.coerceIn(8, 256)
    if (httpCache == null) {
      httpCache = Cache(dir, currentHttpCacheLimitMb.toLong() * 1024L * 1024L)
    }
    currentDnsConfig = dnsConfig
    smartDnsResolver.updateConfig(dnsConfig)
    applyProxy(proxy, forceRebuild = true)
  }

  fun updateCacheLimitMb(context: Context, limitMb: Int) {
    val clamped = limitMb.coerceIn(8, 256)
    if (clamped == currentHttpCacheLimitMb && httpCache != null) return
    currentHttpCacheLimitMb = clamped
    val dir = cacheDir ?: File(context.applicationContext.cacheDir, "http_cache").also {
      if (!it.exists()) it.mkdirs()
      cacheDir = it
    }
    runCatching { httpCache?.close() }
    httpCache = Cache(dir, clamped.toLong() * 1024L * 1024L)
    rebuildClients()
  }

  fun getHttpCacheSizeBytes(context: Context): Long {
    val dir = cacheDir ?: File(context.applicationContext.cacheDir, "http_cache")
    return dirSizeBytes(dir)
  }

  fun clearHttpCache(context: Context) {
    runCatching { httpCache?.evictAll() }
    val dir = cacheDir ?: File(context.applicationContext.cacheDir, "http_cache")
    runCatching { dir.listFiles()?.forEach { it.deleteRecursively() } }
  }

  internal fun dirSizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }

  suspend fun testProxyConnection(proxyConfig: ProxyConfig): Result<Long> = withContext(Dispatchers.IO) {
    runCatching {
      val testClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .apply {
          if (proxyConfig.mode == ProxyMode.NONE) dns(smartDnsResolver)
        }
        .applyProxyConfig(proxyConfig)
        .build()
      val request = Request.Builder()
        .url("https://archive.org/advancedsearch.php?q=identifier%3Ainternetarchive&fl%5B%5D=identifier&rows=1&output=json")
        .header("User-Agent", USER_AGENT)
        .get()
        .build()
      val startedAt = System.nanoTime()
      testClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          throw IOException("Archive returned HTTP ${response.code} through proxy.")
        }
        val elapsedMs = ((System.nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(1L)
        elapsedMs
      }
    }
  }

  fun applyNetworkConfig(dnsConfig: DnsConfig, forceRebuild: Boolean = false) {
    if (!forceRebuild && dnsConfig == currentDnsConfig) return
    currentDnsConfig = dnsConfig
    smartDnsResolver.updateConfig(dnsConfig)
    rebuildClients()
  }

  fun applyProxy(proxy: ProxyConfig, forceRebuild: Boolean = false) {
    if (!forceRebuild && proxy == currentProxy && httpCache != null) return
    currentProxy = proxy
    rebuildClients()
  }

  private fun rebuildClients() {
    apiClientInstance = buildApiClient(currentProxy, currentDnsConfig, httpCache)
    downloadClientInstance = buildDownloadClient(currentProxy)
    imageClientInstance = buildImageClient(currentProxy, currentDnsConfig, httpCache)
  }

  private fun isCacheableArchiveGet(method: String, host: String, encodedPath: String): Boolean {
    if (!method.equals("GET", ignoreCase = true)) return false
    if (!host.equals("archive.org", ignoreCase = true)) return false
    return encodedPath.startsWith("/advancedsearch.php") || encodedPath.startsWith("/metadata/")
  }

  private class FastCacheFallbackInterceptor(
    private val enabledProvider: () -> Boolean
  ) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
      val request = chain.request()
      val url = request.url
      val cacheable = enabledProvider() && isCacheableArchiveGet(request.method, url.host, url.encodedPath)
      if (!cacheable) return chain.proceed(request)

      return try {
        val response = chain.proceed(request)
        if (response.isSuccessful || response.code !in 500..504) {
          response
        } else {
          val staleReq = request.newBuilder()
            .cacheControl(
              CacheControl.Builder()
                .onlyIfCached()
                .maxStale(1, TimeUnit.DAYS)
                .build()
            )
            .build()
          val cached = runCatching { chain.proceed(staleReq) }.getOrNull()
          if (cached != null && cached.isSuccessful) {
            response.close()
            cached
          } else {
            cached?.close()
            response
          }
        }
      } catch (e: IOException) {
        val staleReq = request.newBuilder()
          .cacheControl(
            CacheControl.Builder()
              .onlyIfCached()
              .maxStale(1, TimeUnit.DAYS)
              .build()
          )
          .build()
        val cached = runCatching { chain.proceed(staleReq) }.getOrNull()
        if (cached != null && cached.isSuccessful) {
          cached
        } else {
          cached?.close()
          throw e
        }
      }
    }
  }

  internal class ArchiveCookieInterceptor(
    private val providerRef: () -> (() -> String?)?
  ) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
      val request = chain.request()
      val url = request.url
      val isHttpsArchive = url.isHttps &&
        url.port == 443 &&
        url.username.isEmpty() &&
        url.password.isEmpty() &&
        FormatUtils.isArchiveHost(url.host)
      if (isHttpsArchive) {
        if (request.header("Cookie").isNullOrBlank()) {
          val cookie = providerRef()?.invoke()?.trim()
          if (!cookie.isNullOrBlank()) {
            return chain.proceed(request.newBuilder().header("Cookie", cookie).build())
          }
        }
        return chain.proceed(request)
      }
      // Never forward Archive.org session cookies off https://*.archive.org:443
      if (request.header("Cookie") != null) {
        return chain.proceed(request.newBuilder().removeHeader("Cookie").build())
      }
      return chain.proceed(request)
    }
  }

  private class FastCacheNetworkInterceptor(
    private val enabledProvider: () -> Boolean
  ) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
      val request = chain.request()
      val response = chain.proceed(request)
      val url = request.url
      if (enabledProvider() && response.isSuccessful && isCacheableArchiveGet(request.method, url.host, url.encodedPath)) {
        val cc = response.header("Cache-Control").orEmpty()
        val hasCookie = !request.header("Cookie").isNullOrBlank()
        if (hasCookie && cc.contains("no-store", ignoreCase = true)) {
          return response
        }
        val maxAgeMatch = Regex("max-age=(\\d+)", RegexOption.IGNORE_CASE).find(cc)
        val existingMaxAge = maxAgeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        if (existingMaxAge < 180) {
          val cacheHeader = if (hasCookie) "private, max-age=180" else "public, max-age=180"
          return response.newBuilder()
            .removeHeader("Pragma")
            .header("Cache-Control", cacheHeader)
            .build()
        }
      }
      return response
    }
  }

  private class ArchiveRateLimitInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
      val orig = chain.request()
      val reqBuilder = orig.newBuilder()
      if (orig.header("User-Agent").isNullOrBlank()) {
        reqBuilder.header("User-Agent", USER_AGENT)
      }
      if (orig.header("Accept").isNullOrBlank()) {
        reqBuilder.header("Accept", "application/json, */*")
      }
      val request = reqBuilder.build()

      var response = chain.proceed(request)
      var attempt = 0
      while ((response.code == 429 || response.code == 503) && attempt < 2) {
        attempt++
        val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 5L) ?: (attempt * 1L)
        response.close()
        try {
          Thread.sleep(retryAfterSec * 1000L)
        } catch (_: InterruptedException) {
          break
        }
        response = chain.proceed(request)
      }
      return response
    }
  }

  private fun OkHttpClient.Builder.applyProxyConfig(proxyConfig: ProxyConfig): OkHttpClient.Builder {
    val host = proxyConfig.host.trim()
    val port = proxyConfig.port.coerceIn(1, 65535)
    if (proxyConfig.mode != ProxyMode.NONE && host.isNotBlank()) {
      val type = when (proxyConfig.mode) {
        ProxyMode.HTTP -> Proxy.Type.HTTP
        ProxyMode.SOCKS5 -> Proxy.Type.SOCKS
        ProxyMode.NONE -> Proxy.Type.DIRECT
      }
      proxy(Proxy(type, InetSocketAddress(host, port)))
      if (proxyConfig.username.isNotBlank()) {
        val credential = Credentials.basic(proxyConfig.username, proxyConfig.password)
        proxyAuthenticator(Authenticator { _, response ->
          if (response.request.header("Proxy-Authorization") != null) null
          else response.request.newBuilder().header("Proxy-Authorization", credential).build()
        })
      }
    }
    return this
  }

  private fun buildApiDispatcher(): Dispatcher = Dispatcher().apply {
    maxRequests = 40
    maxRequestsPerHost = 6
  }

  private fun buildApiClient(
    proxyConfig: ProxyConfig,
    dnsConfig: DnsConfig,
    cache: Cache?
  ): OkHttpClient {
    return OkHttpClient.Builder()
      .dispatcher(buildApiDispatcher())
      .connectionPool(sharedConnectionPool)
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(24, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .apply {
        if (proxyConfig.mode == ProxyMode.NONE) dns(smartDnsResolver)
        if (cache != null) cache(cache)
      }
      .applyProxyConfig(proxyConfig)
      .addInterceptor(FastCacheFallbackInterceptor { currentDnsConfig.fastCacheMode })
      .addInterceptor(ArchiveRateLimitInterceptor())
      .addNetworkInterceptor(ArchiveCookieInterceptor { cookieHeaderProvider })
      .addNetworkInterceptor(FastCacheNetworkInterceptor { currentDnsConfig.fastCacheMode })
      .build()
  }

  private fun buildImageClient(
    proxyConfig: ProxyConfig,
    dnsConfig: DnsConfig,
    cache: Cache?
  ): OkHttpClient {
    return OkHttpClient.Builder()
      .dispatcher(Dispatcher().apply {
        maxRequests = 40
        maxRequestsPerHost = 6
      })
      .connectionPool(sharedConnectionPool)
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(18, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .apply {
        if (proxyConfig.mode == ProxyMode.NONE) dns(smartDnsResolver)
        if (cache != null) cache(cache)
      }
      .applyProxyConfig(proxyConfig)
      .addInterceptor { chain ->
        val req = chain.request().newBuilder()
          .header("User-Agent", USER_AGENT)
          .build()
        chain.proceed(req)
      }
      .addNetworkInterceptor(ArchiveCookieInterceptor { cookieHeaderProvider })
      .build()
  }

  private fun buildDownloadClient(proxyConfig: ProxyConfig): OkHttpClient {
    return OkHttpClient.Builder()
      .dispatcher(Dispatcher().apply {
        maxRequests = 24
        maxRequestsPerHost = 12
      })
      .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(90, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .apply {
        if (proxyConfig.mode == ProxyMode.NONE) dns(smartDnsResolver)
      }
      .applyProxyConfig(proxyConfig)
      .addInterceptor { chain ->
        val req = chain.request().newBuilder()
          .header("User-Agent", USER_AGENT)
          .build()
        chain.proceed(req)
      }
      .addNetworkInterceptor(ArchiveCookieInterceptor { cookieHeaderProvider })
      .build()
  }

  // Dynamic Call.Factory ensures Retrofit always uses the latest DNS/proxy-configured client
  private val dynamicApiCallFactory = okhttp3.Call.Factory { request ->
    apiClientInstance.newCall(request)
  }

  val archiveRetrofit: Retrofit by lazy {
    Retrofit.Builder()
      .baseUrl("https://archive.org/")
      .callFactory(dynamicApiCallFactory)
      .build()
  }

  val waybackRetrofit: Retrofit by lazy {
    Retrofit.Builder()
      .baseUrl("https://web.archive.org/")
      .callFactory(dynamicApiCallFactory)
      .build()
  }

  val archiveApiService: ArchiveApiService by lazy {
    archiveRetrofit.create(ArchiveApiService::class.java)
  }

  val waybackCdxService: WaybackCdxApiService by lazy {
    waybackRetrofit.create(WaybackCdxApiService::class.java)
  }
}

fun ResponseBody.safeString(): String = use { it.string() }
