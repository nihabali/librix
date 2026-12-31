package com.example

import android.app.Application
import android.content.Context
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.authentication.KeystoreCrypto
import com.example.di.AppContainer
import com.example.domain.model.DnsProvider
import com.example.domain.model.ProxyMode
import com.example.network.DnsConfig
import com.example.network.NetworkModule
import com.example.network.ProxyConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class LibrixApplication : Application(), ImageLoaderFactory {
  lateinit var container: AppContainer
    private set

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onCreate() {
    super.onCreate()
    val cachePrefs = getSharedPreferences(CACHE_PREFS_NAME, Context.MODE_PRIVATE)
    val initialHttpMb = cachePrefs.getInt(KEY_HTTP_CACHE_MB, 32).coerceIn(8, 256)
    val initialDns = DnsConfig(
      provider = DnsProvider.fromId(cachePrefs.getString(KEY_DNS_PROVIDER, DnsProvider.CLOUDFLARE.id).orEmpty()),
      preferIpv4 = cachePrefs.getBoolean(KEY_PREFER_IPV4, true),
      fastCacheMode = cachePrefs.getBoolean(KEY_FAST_CACHE_MODE, true)
    )
    val initialProxy = ProxyConfig(
      mode = ProxyMode.fromId(cachePrefs.getString(KEY_PROXY_MODE, ProxyMode.NONE.id).orEmpty()),
      host = cachePrefs.getString(KEY_PROXY_HOST, "").orEmpty(),
      port = cachePrefs.getInt(KEY_PROXY_PORT, 8080).coerceIn(1, 65535),
      username = cachePrefs.getString(KEY_PROXY_USERNAME, "").orEmpty(),
      password = cachePrefs.getString(KEY_PROXY_PASSWORD_ENC, null)
        ?.takeIf { it.isNotBlank() }
        ?.let { KeystoreCrypto.decrypt(it) }
        .orEmpty()
    )
    NetworkModule.init(this, proxy = initialProxy, dnsConfig = initialDns, httpCacheLimitMb = initialHttpMb)
    container = AppContainer(this)
    NetworkModule.setCookieHeaderProvider { container.authManager.getEncryptedCookieHeader() }
    container.authManager.addAuthStateListener {
      appScope.launch {
        container.archiveRepository.clearMemoryCache()
        NetworkModule.clearHttpCache(this@LibrixApplication)
      }
    }

    // Migrate any legacy plaintext proxy password in DataStore to Keystore-encrypted format
    appScope.launch {
      container.settingsDataStore.migrateLegacyProxyPassword()
    }

    // Keep OkHttp / Coil / Downloader proxy, DNS, and cache limits in sync reactively
    appScope.launch {
      container.settingsDataStore.preferences
        .map { p ->
          ProxyConfig(
            mode = p.proxyMode,
            host = p.proxyHost,
            port = p.proxyPort,
            username = p.proxyUsername,
            password = p.proxyPassword
          )
        }
        .distinctUntilChanged()
        .collect { proxy ->
          val encPass = if (proxy.password.isEmpty()) "" else runCatching { KeystoreCrypto.encrypt(proxy.password) }.getOrDefault("")
          cachePrefs.edit()
            .putString(KEY_PROXY_MODE, proxy.mode.id)
            .putString(KEY_PROXY_HOST, proxy.host)
            .putInt(KEY_PROXY_PORT, proxy.port)
            .putString(KEY_PROXY_USERNAME, proxy.username)
            .putString(KEY_PROXY_PASSWORD_ENC, encPass)
            .apply()
          NetworkModule.applyProxy(proxy)
        }
    }
    appScope.launch {
      container.settingsDataStore.preferences
        .map { p ->
          DnsConfig(
            provider = p.dnsProvider,
            preferIpv4 = p.preferIpv4,
            fastCacheMode = p.fastCacheMode
          )
        }
        .distinctUntilChanged()
        .collect { dns ->
          cachePrefs.edit()
            .putString(KEY_DNS_PROVIDER, dns.provider.id)
            .putBoolean(KEY_PREFER_IPV4, dns.preferIpv4)
            .putBoolean(KEY_FAST_CACHE_MODE, dns.fastCacheMode)
            .apply()
          NetworkModule.applyNetworkConfig(dns)
        }
    }
    appScope.launch {
      container.settingsDataStore.preferences
        .map { it.httpCacheLimitMb to it.imageCacheLimitMb }
        .distinctUntilChanged()
        .collect { (httpMb, imageMb) ->
          cachePrefs.edit()
            .putInt(KEY_HTTP_CACHE_MB, httpMb)
            .putInt(KEY_IMAGE_CACHE_MB, imageMb)
            .apply()
          NetworkModule.updateCacheLimitMb(this@LibrixApplication, httpMb)
        }
    }
    appScope.launch {
      container.settingsDataStore.preferences
        .map { Triple(it.autoSyncEnabled, it.syncInterval, it.syncWifiOnly) }
        .distinctUntilChanged()
        .collect {
          val latest = container.settingsDataStore.getCurrent()
          container.cloudSyncCoordinator.applySchedule(latest)
        }
    }
    container.authManager.addAuthStateListener {
      if (!container.authManager.account.value.isSignedIn) {
        container.cloudSyncCoordinator.notifyAccountSignedOut()
      }
    }
  }

  override fun newImageLoader(): ImageLoader {
    val cachePrefs = getSharedPreferences(CACHE_PREFS_NAME, Context.MODE_PRIVATE)
    val imageLimitMb = cachePrefs.getInt(KEY_IMAGE_CACHE_MB, 150).coerceIn(32, 1024)
    return ImageLoader.Builder(this)
      .okHttpClient { NetworkModule.imageOkHttpClient }
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(0.20)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("image_cache"))
          .maxSizeBytes(imageLimitMb.toLong() * 1024L * 1024L)
          .build()
      }
      .crossfade(80)
      .allowRgb565(true)
      .dispatcher(Dispatchers.IO)
      .respectCacheHeaders(false)
      .build()
  }

  fun getImageCacheSizeBytes(): Long =
    NetworkModule.dirSizeBytes(cacheDir.resolve("image_cache"))

  fun getHttpCacheSizeBytes(): Long =
    NetworkModule.getHttpCacheSizeBytes(this)

  fun clearAllCaches() {
    runCatching {
      val loader = Coil.imageLoader(this)
      loader.memoryCache?.clear()
      loader.diskCache?.clear()
    }
    runCatching { cacheDir.resolve("image_cache").listFiles()?.forEach { it.deleteRecursively() } }
    NetworkModule.clearHttpCache(this)
    if (::container.isInitialized) {
      container.archiveRepository.clearMemoryCache()
    }
  }

  companion object {
    const val CACHE_PREFS_NAME = "librix_cache_limits"
    const val KEY_IMAGE_CACHE_MB = "image_cache_limit_mb"
    const val KEY_HTTP_CACHE_MB = "http_cache_limit_mb"
    const val KEY_DNS_PROVIDER = "dns_provider"
    const val KEY_PREFER_IPV4 = "prefer_ipv4"
    const val KEY_FAST_CACHE_MODE = "fast_cache_mode"
    const val KEY_PROXY_MODE = "proxy_mode"
    const val KEY_PROXY_HOST = "proxy_host"
    const val KEY_PROXY_PORT = "proxy_port"
    const val KEY_PROXY_USERNAME = "proxy_username"
    const val KEY_PROXY_PASSWORD_ENC = "proxy_password_enc"
  }
}
