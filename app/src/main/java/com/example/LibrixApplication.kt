package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.di.AppContainer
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
    NetworkModule.init(this)
    container = AppContainer(this)

    // Keep OkHttp / Coil / Downloader proxy settings in sync reactively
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
          NetworkModule.applyProxy(proxy)
        }
    }
  }

  override fun newImageLoader(): ImageLoader {
    return ImageLoader.Builder(this)
      .okHttpClient { NetworkModule.imageOkHttpClient }
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(0.25)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("image_cache"))
          .maxSizeBytes(120L * 1024L * 1024L) // 120 MB thumbnail cache
          .build()
      }
      .crossfade(120)
      .allowRgb565(true)
      .dispatcher(Dispatchers.IO)
      .respectCacheHeaders(false)
      .build()
  }
}
