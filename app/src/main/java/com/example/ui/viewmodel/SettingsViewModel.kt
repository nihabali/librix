package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppIconManager
import com.example.core.AppIconVariant
import com.example.core.FormatUtils
import com.example.domain.model.AppPreferences
import com.example.domain.model.ColorPalettePreset
import com.example.domain.model.DnsProvider
import com.example.domain.model.ProxyMode
import com.example.domain.model.ReaderTheme
import com.example.domain.model.ReadingFontFamily
import com.example.domain.model.SearchFieldScope
import com.example.domain.model.ThemeMode
import com.example.domain.model.UpdateChannel
import com.example.domain.model.VideoAspectMode
import com.example.domain.model.ViewMode
import com.example.network.DnsConfig
import com.example.network.NetworkModule
import com.example.network.ProxyConfig
import com.example.authentication.ArchiveAuthManager
import com.example.domain.model.SyncInterval
import com.example.domain.model.UserAccount
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.sync.CloudSyncCoordinator
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StorageStats(
  val cacheBytes: Long = 0L,
  val imageCacheBytes: Long = 0L,
  val httpCacheBytes: Long = 0L,
  val offlineDownloadsBytes: Long = 0L,
  val databaseBytes: Long = 0L
)

sealed interface ProxyTestState {
  data object Idle : ProxyTestState
  data object Testing : ProxyTestState
  data class Success(val latencyMs: Long) : ProxyTestState
  data class Error(val message: String) : ProxyTestState
}

class SettingsViewModel(
  private val context: Context,
  private val settingsDataStore: SettingsDataStore,
  private val libraryRepository: LibraryRepository,
  private val authManager: ArchiveAuthManager? = null,
  private val cloudSyncCoordinator: CloudSyncCoordinator? = null
) : ViewModel() {

  val preferences: StateFlow<AppPreferences> = settingsDataStore.preferences
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

  val account: StateFlow<UserAccount> = authManager?.account
    ?: MutableStateFlow(UserAccount()).asStateFlow()

  val isSyncing: StateFlow<Boolean> = cloudSyncCoordinator?.isSyncing
    ?: MutableStateFlow(false).asStateFlow()

  private val _storageStats = MutableStateFlow(StorageStats())
  val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

  private val _feedback = MutableStateFlow<String?>(null)
  val feedback: StateFlow<String?> = _feedback.asStateFlow()

  private val _proxyTestState = MutableStateFlow<ProxyTestState>(ProxyTestState.Idle)
  val proxyTestState: StateFlow<ProxyTestState> = _proxyTestState.asStateFlow()

  init {
    refreshStorageStats()
  }

  fun refreshStorageStats() {
    viewModelScope.launch {
      val stats = withContext(Dispatchers.IO) {
        val app = context.applicationContext as? com.example.LibrixApplication
        val imgBytes = app?.getImageCacheSizeBytes() ?: folderSize(File(context.cacheDir, "image_cache"))
        val httpBytes = app?.getHttpCacheSizeBytes() ?: folderSize(File(context.cacheDir, "http_cache"))
        val cacheSize = folderSize(context.cacheDir)
        val dlSize = folderSize(File(context.filesDir, "downloads"))
        val dbFile = context.getDatabasePath("librix_library.db")
        val dbSize = if (dbFile.exists()) dbFile.length() else 0L
        StorageStats(cacheSize, imgBytes, httpBytes, dlSize, dbSize)
      }
      _storageStats.value = stats
    }
  }

  fun clearCache() {
    viewModelScope.launch(Dispatchers.IO) {
      val app = context.applicationContext as? com.example.LibrixApplication
      app?.clearAllCaches()
      context.cacheDir.listFiles()?.forEach { f ->
        if (f.name != "updates") f.deleteRecursively()
      }
      refreshStorageStats()
      _feedback.value = "All thumbnail & HTTP caches cleared."
    }
  }

  fun clearSearchHistory() {
    viewModelScope.launch {
      libraryRepository.clearSearchHistory()
      _feedback.value = "Search history cleared."
    }
  }

  fun clearViewingHistory() {
    viewModelScope.launch {
      libraryRepository.clearViewedHistory()
      _feedback.value = "Viewing history cleared."
    }
  }

  fun resetSettingsToDefaults() {
    viewModelScope.launch {
      settingsDataStore.resetSettingsToDefaults()
      NetworkModule.applyNetworkConfig(DnsConfig())
      NetworkModule.applyProxy(ProxyConfig())
      NetworkModule.updateCacheLimitMb(context, AppPreferences().httpCacheLimitMb)
      _proxyTestState.value = ProxyTestState.Idle
      _feedback.value = "Settings reset to defaults."
    }
  }

  fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsDataStore.setThemeMode(mode) }
  fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setDynamicColor(enabled) }
  fun setPureBlackDarkMode(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setPureBlackDarkMode(enabled) }
  fun setMonochromeMode(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setMonochromeMode(enabled) }
  fun setColorPalette(preset: ColorPalettePreset) = viewModelScope.launch { settingsDataStore.setColorPalette(preset) }
  fun setAccentOverride(hex: Long?) = viewModelScope.launch { settingsDataStore.setAccentOverride(hex) }
  fun setCustomPalette(primaryHex: Long, secondaryHex: Long?) = viewModelScope.launch {
    settingsDataStore.setCustomPalette(primaryHex, secondaryHex)
    _feedback.value = "Custom color palette applied."
  }
  fun setForceHighRefreshRate(enabled: Boolean) = viewModelScope.launch {
    settingsDataStore.setForceHighRefreshRate(enabled)
  }
  fun setViewMode(mode: ViewMode) = viewModelScope.launch { settingsDataStore.setViewMode(mode) }
  fun setSearchViewMode(mode: ViewMode) = viewModelScope.launch { settingsDataStore.setSearchViewMode(mode) }
  fun setSearchDefaultScope(scope: SearchFieldScope) = viewModelScope.launch { settingsDataStore.setSearchDefaultScope(scope) }
  fun setSearchDefaultPublicOnly(publicOnly: Boolean) = viewModelScope.launch { settingsDataStore.setSearchDefaultPublicOnly(publicOnly) }
  fun setSaveSearchHistory(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setSaveSearchHistory(enabled) }
  fun setSaveViewingHistory(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setSaveViewingHistory(enabled) }
  fun setCardCornerRadius(dp: Int) = viewModelScope.launch { settingsDataStore.setCardCornerRadius(dp) }
  fun setCardDensityCompact(compact: Boolean) = viewModelScope.launch { settingsDataStore.setCardDensityCompact(compact) }
  fun setItemSpacing(dp: Int) = viewModelScope.launch { settingsDataStore.setItemSpacing(dp) }
  fun setGridColumns(cols: Int) = viewModelScope.launch { settingsDataStore.setGridColumns(cols) }
  fun setLargeThumbnails(large: Boolean) = viewModelScope.launch { settingsDataStore.setLargeThumbnails(large) }
  fun setShowNavLabels(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setShowNavLabels(enabled) }
  fun setUiTextScale(scale: Float) = viewModelScope.launch { settingsDataStore.setUiTextScale(scale) }
  fun setReaderFontSize(sp: Int) = viewModelScope.launch { settingsDataStore.setReaderFontSize(sp) }
  fun setReaderFontFamily(family: ReadingFontFamily) = viewModelScope.launch { settingsDataStore.setReaderFontFamily(family) }
  fun setReaderLineSpacing(spacing: Float) = viewModelScope.launch { settingsDataStore.setReaderLineSpacing(spacing) }
  fun setReaderParagraphSpacing(dp: Int) = viewModelScope.launch { settingsDataStore.setReaderParagraphSpacing(dp) }
  fun setReaderTheme(theme: ReaderTheme) = viewModelScope.launch { settingsDataStore.setReaderTheme(theme) }
  fun setKeepScreenAwakeInReader(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setKeepScreenAwakeInReader(enabled) }
  fun setDefaultPlaybackSpeed(speed: Float) = viewModelScope.launch { settingsDataStore.setDefaultPlaybackSpeed(speed) }
  fun setHoldSpeedBoost(speed: Float) = viewModelScope.launch { settingsDataStore.setHoldSpeedBoost(speed) }
  fun setAutoResumeMedia(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setAutoResumeMedia(enabled) }
  fun setDefaultSleepTimer(minutes: Int) = viewModelScope.launch { settingsDataStore.setDefaultSleepTimer(minutes) }
  fun setAudioSkipSeconds(seconds: Int) = viewModelScope.launch { settingsDataStore.setAudioSkipSeconds(seconds) }
  fun setAudioSkipSilenceDefault(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setAudioSkipSilenceDefault(enabled) }
  fun setAudioSwipeArtworkToSkip(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setAudioSwipeArtworkToSkip(enabled) }
  fun setVideoSeekSkipSeconds(seconds: Int) = viewModelScope.launch { settingsDataStore.setVideoSeekSkipSeconds(seconds) }
  fun setVideoDefaultAspectMode(mode: VideoAspectMode) = viewModelScope.launch { settingsDataStore.setVideoDefaultAspectMode(mode) }
  fun setVideoAutoRotateLandscape(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVideoAutoRotateLandscape(enabled) }
  fun setVideoSwipeBrightnessVolume(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVideoSwipeBrightnessVolume(enabled) }
  fun setVideoHorizontalSwipeSeek(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVideoHorizontalSwipeSeek(enabled) }
  fun setVideoPinchToZoom(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVideoPinchToZoom(enabled) }
  fun setVideoSwipeDownToClose(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVideoSwipeDownToClose(enabled) }
  fun setVideoAutoEnableSubtitles(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVideoAutoEnableSubtitles(enabled) }
  fun setVideoRememberLastBrightness(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVideoRememberLastBrightness(enabled) }
  fun setVideoKeepScreenAwake(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setVideoKeepScreenAwake(enabled) }
  fun setDownloadTreeUri(uri: String?) = viewModelScope.launch { settingsDataStore.setDownloadTreeUri(uri) }
  fun setSaveToPublicDownloads(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setSaveToPublicDownloads(enabled) }
  fun setMaxConcurrentDownloads(count: Int) = viewModelScope.launch { settingsDataStore.setMaxConcurrentDownloads(count) }
  fun setDownloadThreads(threads: Int) = viewModelScope.launch { settingsDataStore.setDownloadThreads(threads) }
  fun setWifiOnlyDownloads(wifiOnly: Boolean) = viewModelScope.launch { settingsDataStore.setWifiOnlyDownloads(wifiOnly) }
  fun setDownloadNotifications(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setDownloadNotifications(enabled) }
  fun setAutoRetryDownloads(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setAutoRetryDownloads(enabled) }
  fun setDownloadMaxRetries(retries: Int) = viewModelScope.launch { settingsDataStore.setDownloadMaxRetries(retries) }
  fun setDownloadRetryDelaySec(sec: Int) = viewModelScope.launch { settingsDataStore.setDownloadRetryDelaySec(sec) }
  fun setManualSyncEnabled(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setManualSyncEnabled(enabled) }
  fun setAutoSyncEnabled(enabled: Boolean) = viewModelScope.launch {
    settingsDataStore.setAutoSyncEnabled(enabled)
    val updated = settingsDataStore.getCurrent()
    cloudSyncCoordinator?.applySchedule(updated)
    if (enabled && account.value.isSignedIn) {
      _feedback.value = "Auto Sync enabled. Syncing encrypted vault…"
      runSyncNowInternal()
    } else if (!enabled) {
      _feedback.value = "Auto Sync turned off."
    }
  }
  fun setSyncOnAppOpen(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setSyncOnAppOpen(enabled) }
  fun setSyncOnChanges(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setSyncOnChanges(enabled) }
  fun setSyncInterval(interval: SyncInterval) = viewModelScope.launch {
    settingsDataStore.setSyncInterval(interval)
    cloudSyncCoordinator?.applySchedule(settingsDataStore.getCurrent())
    _feedback.value = "Sync interval set to ${interval.label}."
  }
  fun setSyncWifiOnly(wifiOnly: Boolean) = viewModelScope.launch {
    settingsDataStore.setSyncWifiOnly(wifiOnly)
    cloudSyncCoordinator?.applySchedule(settingsDataStore.getCurrent())
  }
  fun setSyncPublicFavorites(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setSyncPublicFavorites(enabled) }
  fun setSyncCustomPassphrase(passphrase: String) = viewModelScope.launch {
    settingsDataStore.setSyncCustomPassphrase(passphrase)
    _feedback.value = if (passphrase.isBlank()) {
      "Custom sync passphrase cleared. Vault uses your private S3 keys."
    } else {
      "Custom sync passphrase saved securely."
    }
  }
  fun hasSavedS3Keys(): Boolean = authManager?.getS3Keys() != null
  fun runSyncNow(forceUpload: Boolean = false) {
    viewModelScope.launch { runSyncNowInternal(forceUpload) }
  }
  private suspend fun runSyncNowInternal(forceUpload: Boolean = false) {
    val coordinator = cloudSyncCoordinator ?: run {
      _feedback.value = "Sync service is unavailable."
      return
    }
    coordinator.runSyncNow(forceUpload = forceUpload).fold(
      onSuccess = { summary -> _feedback.value = "Synced: ${summary.toShortLabel()}" },
      onFailure = { err -> _feedback.value = err.message ?: "Sync failed." }
    )
  }
  fun setDynamicArtworkColors(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setDynamicArtworkColors(enabled) }
  fun setImageCacheLimitMb(mb: Int) = viewModelScope.launch {
    settingsDataStore.setImageCacheLimitMb(mb)
    _feedback.value = "Thumbnail cache limit set to $mb MB."
  }
  fun setHttpCacheLimitMb(mb: Int) = viewModelScope.launch {
    settingsDataStore.setHttpCacheLimitMb(mb)
    NetworkModule.updateCacheLimitMb(context, mb)
    _feedback.value = "HTTP / background cache limit set to $mb MB."
  }
  fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setAutoCheckUpdates(enabled) }
  fun setAutoUpdateChannel(channel: UpdateChannel) = viewModelScope.launch { settingsDataStore.setAutoUpdateChannel(channel) }
  fun setSkippedUpdateTag(tag: String) = viewModelScope.launch { settingsDataStore.setSkippedUpdateTag(tag) }

  fun setDnsProvider(provider: DnsProvider) {
    viewModelScope.launch {
      settingsDataStore.setDnsProvider(provider)
      val cur = preferences.value
      NetworkModule.applyNetworkConfig(
        DnsConfig(provider = provider, preferIpv4 = cur.preferIpv4, fastCacheMode = cur.fastCacheMode)
      )
      _feedback.value = "DNS switched to ${provider.label} (${provider.subtitle})."
    }
  }

  fun setPreferIpv4(enabled: Boolean) {
    viewModelScope.launch {
      settingsDataStore.setPreferIpv4(enabled)
      val cur = preferences.value
      NetworkModule.applyNetworkConfig(
        DnsConfig(provider = cur.dnsProvider, preferIpv4 = enabled, fastCacheMode = cur.fastCacheMode)
      )
    }
  }

  fun setFastCacheMode(enabled: Boolean) {
    viewModelScope.launch {
      settingsDataStore.setFastCacheMode(enabled)
      val cur = preferences.value
      NetworkModule.applyNetworkConfig(
        DnsConfig(provider = cur.dnsProvider, preferIpv4 = cur.preferIpv4, fastCacheMode = enabled)
      )
    }
  }

  fun saveProxySettings(
    mode: ProxyMode,
    host: String,
    portText: String,
    username: String,
    password: String
  ) {
    val cleanHost = host.trim()
    val parsedPort = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 8080
    val config = ProxyConfig(
      mode = mode,
      host = cleanHost,
      port = parsedPort,
      username = username.trim(),
      password = password
    )
    viewModelScope.launch {
      settingsDataStore.setProxySettings(mode, cleanHost, parsedPort, username.trim(), password)
      NetworkModule.applyProxy(config)
      if (mode == ProxyMode.NONE) {
        _proxyTestState.value = ProxyTestState.Idle
        _feedback.value = "Proxy disabled."
      } else {
        testProxyConnection(config)
      }
    }
  }

  fun testSavedProxyConnection() {
    val prefs = preferences.value
    val config = ProxyConfig(
      mode = prefs.proxyMode,
      host = prefs.proxyHost,
      port = prefs.proxyPort,
      username = prefs.proxyUsername,
      password = prefs.proxyPassword
    )
    testProxyConnection(config)
  }

  private fun testProxyConnection(config: ProxyConfig) {
    if (config.mode == ProxyMode.NONE) {
      _proxyTestState.value = ProxyTestState.Idle
      return
    }
    if (config.host.isBlank()) {
      _proxyTestState.value = ProxyTestState.Error("Proxy host is empty.")
      return
    }
    viewModelScope.launch {
      _proxyTestState.value = ProxyTestState.Testing
      val result = NetworkModule.testProxyConnection(config)
      result.fold(
        onSuccess = { ms ->
          _proxyTestState.value = ProxyTestState.Success(ms)
          _feedback.value = "${config.mode.label} proxy connected ($ms ms)."
        },
        onFailure = { err ->
          val msg = err.message?.take(120) ?: "Connection failed."
          _proxyTestState.value = ProxyTestState.Error(msg)
          _feedback.value = "Proxy test failed: $msg"
        }
      )
    }
  }

  fun clearProxyTestState() {
    _proxyTestState.value = ProxyTestState.Idle
  }

  fun selectAppIcon(variant: AppIconVariant) {
    viewModelScope.launch {
      settingsDataStore.setAppIconVariant(variant.id)
      AppIconManager.applyIconVariant(context, variant)
      _feedback.value = "App icon updated to ${variant.displayName}."
    }
  }

  fun clearFeedback() {
    _feedback.value = null
  }

  fun formatBytes(bytes: Long): String = FormatUtils.formatBytes(bytes)

  private fun folderSize(file: File): Long {
    if (!file.exists()) return 0L
    if (file.isFile) return file.length()
    return file.listFiles()?.sumOf { folderSize(it) } ?: 0L
  }
}
