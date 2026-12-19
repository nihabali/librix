package com.example.network

import android.content.Context
import com.example.domain.model.ProxyMode
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import okhttp3.Authenticator
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody
import retrofit2.Retrofit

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
  private var apiClientInstance: OkHttpClient = buildApiClient(ProxyConfig(), null)

  @Volatile
  private var downloadClientInstance: OkHttpClient = buildDownloadClient(ProxyConfig())

  @Volatile
  private var imageClientInstance: OkHttpClient = buildImageClient(ProxyConfig(), null)

  @Volatile
  private var currentHttpCacheLimitMb: Int = 32

  val okHttpClient: OkHttpClient
    get() = apiClientInstance

  val downloadOkHttpClient: OkHttpClient
    get() = downloadClientInstance

  val imageOkHttpClient: OkHttpClient
    get() = imageClientInstance

  fun init(context: Context, proxy: ProxyConfig = ProxyConfig(), httpCacheLimitMb: Int = 32) {
    val dir = File(context.applicationContext.cacheDir, "http_cache")
    if (!dir.exists()) dir.mkdirs()
    cacheDir = dir
    currentHttpCacheLimitMb = httpCacheLimitMb.coerceIn(8, 256)
    if (httpCache == null) {
      httpCache = Cache(dir, currentHttpCacheLimitMb.toLong() * 1024L * 1024L)
    }
    applyProxy(proxy, forceRebuild = false)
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
    applyProxy(currentProxy, forceRebuild = true)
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

  fun applyProxy(proxy: ProxyConfig, forceRebuild: Boolean = false) {
    if (!forceRebuild && proxy == currentProxy && httpCache != null) return
    currentProxy = proxy
    apiClientInstance = buildApiClient(proxy, httpCache)
    downloadClientInstance = buildDownloadClient(proxy)
    imageClientInstance = buildImageClient(proxy, httpCache)
  }

  private class ArchiveRateLimitInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
      val request = chain.request().newBuilder()
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json, */*")
        .build()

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

  private fun buildSharedDispatcher(): Dispatcher = Dispatcher().apply {
    maxRequests = 32
    maxRequestsPerHost = 12
  }

  private fun buildApiClient(proxyConfig: ProxyConfig, cache: Cache?): OkHttpClient {
    return OkHttpClient.Builder()
      .dispatcher(buildSharedDispatcher())
      .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(28, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .apply { if (cache != null) cache(cache) }
      .applyProxyConfig(proxyConfig)
      .addInterceptor(ArchiveRateLimitInterceptor())
      .build()
  }

  private fun buildImageClient(proxyConfig: ProxyConfig, cache: Cache?): OkHttpClient {
    return OkHttpClient.Builder()
      .dispatcher(Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 12
      })
      .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .apply { if (cache != null) cache(cache) }
      .applyProxyConfig(proxyConfig)
      .addInterceptor { chain ->
        val req = chain.request().newBuilder()
          .header("User-Agent", USER_AGENT)
          .build()
        chain.proceed(req)
      }
      .build()
  }

  private fun buildDownloadClient(proxyConfig: ProxyConfig): OkHttpClient {
    return OkHttpClient.Builder()
      .dispatcher(Dispatcher().apply {
        maxRequests = 24
        maxRequestsPerHost = 12
      })
      .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(90, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .applyProxyConfig(proxyConfig)
      .addInterceptor { chain ->
        val req = chain.request().newBuilder()
          .header("User-Agent", USER_AGENT)
          .build()
        chain.proceed(req)
      }
      .build()
  }

  // Dynamic Call.Factory ensures Retrofit always uses the latest proxy-configured client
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
