package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.authentication.KeystoreCrypto
import com.example.domain.model.AppPreferences
import com.example.domain.model.ColorPalettePreset
import com.example.domain.model.DnsProvider
import com.example.domain.model.ProxyMode
import com.example.domain.model.ReaderTheme
import com.example.domain.model.ReadingFontFamily
import com.example.domain.model.SearchFieldScope
import com.example.domain.model.SyncInterval
import com.example.domain.model.ThemeMode
import com.example.domain.model.UpdateChannel
import com.example.domain.model.VideoAspectMode
import com.example.domain.model.ViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.librixDataStore: DataStore<Preferences> by preferencesDataStore(name = "librix_prefs")

class SettingsDataStore(private val context: Context) {

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    val PURE_BLACK_DARK = booleanPreferencesKey("pure_black_dark")
    val MONOCHROME_MODE = booleanPreferencesKey("monochrome_mode")
    val COLOR_PALETTE = stringPreferencesKey("color_palette")
    val ACCENT_OVERRIDE = longPreferencesKey("accent_override")
    val HAS_ACCENT_OVERRIDE = booleanPreferencesKey("has_accent_override")
    val CUSTOM_SECONDARY = longPreferencesKey("custom_secondary")
    val HAS_CUSTOM_SECONDARY = booleanPreferencesKey("has_custom_secondary")
    val FORCE_HIGH_REFRESH = booleanPreferencesKey("force_high_refresh_rate")
    val VIEW_MODE = stringPreferencesKey("view_mode")
    val SEARCH_VIEW_MODE = stringPreferencesKey("search_view_mode")
    val SEARCH_DEFAULT_SCOPE = stringPreferencesKey("search_default_scope")
    val SEARCH_DEFAULT_PUBLIC_ONLY = booleanPreferencesKey("search_default_public_only")
    val SAVE_SEARCH_HISTORY = booleanPreferencesKey("save_search_history")
    val SAVE_VIEWING_HISTORY = booleanPreferencesKey("save_viewing_history")
    val CARD_RADIUS = intPreferencesKey("card_radius")
    val CARD_DENSITY_COMPACT = booleanPreferencesKey("card_density_compact")
    val ITEM_SPACING = intPreferencesKey("item_spacing")
    val GRID_COLUMNS = intPreferencesKey("grid_columns")
    val LARGE_THUMBNAILS = booleanPreferencesKey("large_thumbnails")
    val UI_TEXT_SCALE = floatPreferencesKey("ui_text_scale")
    val READER_FONT_SIZE = intPreferencesKey("reader_font_size")
    val READER_FONT_FAMILY = stringPreferencesKey("reader_font_family")
    val READER_LINE_SPACING = floatPreferencesKey("reader_line_spacing")
    val READER_PARAGRAPH_SPACING = intPreferencesKey("reader_paragraph_spacing")
    val READER_THEME = stringPreferencesKey("reader_theme")
    val KEEP_SCREEN_AWAKE_IN_READER = booleanPreferencesKey("keep_screen_awake_in_reader")
    val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
    val HOLD_SPEED_BOOST = floatPreferencesKey("hold_speed_boost")
    val AUTO_RESUME_MEDIA = booleanPreferencesKey("auto_resume_media")
    val SLEEP_TIMER_MINUTES = intPreferencesKey("sleep_timer_minutes")
    val AUDIO_SKIP_SECONDS = intPreferencesKey("audio_skip_seconds")
    val AUDIO_SKIP_SILENCE_DEFAULT = booleanPreferencesKey("audio_skip_silence_default")
    val AUDIO_SWIPE_ARTWORK_SKIP = booleanPreferencesKey("audio_swipe_artwork_skip")
    val VIDEO_SEEK_SKIP_SECONDS = intPreferencesKey("video_seek_skip_seconds")
    val VIDEO_DEFAULT_ASPECT_MODE = stringPreferencesKey("video_default_aspect_mode")
    val VIDEO_AUTO_ROTATE_LANDSCAPE = booleanPreferencesKey("video_auto_rotate_landscape")
    val VIDEO_SWIPE_BRIGHTNESS_VOLUME = booleanPreferencesKey("video_swipe_brightness_volume")
    val VIDEO_HORIZONTAL_SWIPE_SEEK = booleanPreferencesKey("video_horizontal_swipe_seek")
    val VIDEO_PINCH_TO_ZOOM = booleanPreferencesKey("video_pinch_to_zoom")
    val VIDEO_SWIPE_DOWN_TO_CLOSE = booleanPreferencesKey("video_swipe_down_to_close")
    val VIDEO_AUTO_ENABLE_SUBTITLES = booleanPreferencesKey("video_auto_enable_subtitles")
    val VIDEO_REMEMBER_LAST_BRIGHTNESS = booleanPreferencesKey("video_remember_last_brightness")
    val VIDEO_LAST_BRIGHTNESS = floatPreferencesKey("video_last_brightness")
    val VIDEO_KEEP_SCREEN_AWAKE = booleanPreferencesKey("video_keep_screen_awake")
    val DOWNLOAD_TREE_URI = stringPreferencesKey("download_tree_uri")
    val SAVE_TO_PUBLIC_DOWNLOADS = booleanPreferencesKey("save_to_public_downloads")
    val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
    val DOWNLOAD_THREADS = intPreferencesKey("download_threads")
    val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
    val DOWNLOAD_NOTIFICATIONS = booleanPreferencesKey("download_notifications")
    val AUTO_RETRY_DOWNLOADS = booleanPreferencesKey("auto_retry_downloads")
    val DOWNLOAD_MAX_RETRIES = intPreferencesKey("download_max_retries")
    val DOWNLOAD_RETRY_DELAY_SEC = intPreferencesKey("download_retry_delay_sec")
    val PROXY_MODE = stringPreferencesKey("proxy_mode")
    val PROXY_HOST = stringPreferencesKey("proxy_host")
    val PROXY_PORT = intPreferencesKey("proxy_port")
    val PROXY_USERNAME = stringPreferencesKey("proxy_username")
    val PROXY_PASSWORD = stringPreferencesKey("proxy_password")
    val AUTO_START_PROMPT_SHOWN = booleanPreferencesKey("auto_start_prompt_shown")
    val MANUAL_SYNC_ENABLED = booleanPreferencesKey("manual_sync_enabled")
    val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
    val SYNC_ON_APP_OPEN = booleanPreferencesKey("sync_on_app_open")
    val SYNC_ON_CHANGES = booleanPreferencesKey("sync_on_changes")
    val SYNC_INTERVAL = stringPreferencesKey("sync_interval")
    val SYNC_WIFI_ONLY = booleanPreferencesKey("sync_wifi_only")
    val SYNC_PUBLIC_FAVORITES = booleanPreferencesKey("sync_public_favorites")
    val SYNC_CUSTOM_PASSPHRASE = stringPreferencesKey("sync_custom_passphrase")
    val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
    val LAST_SYNC_SUMMARY = stringPreferencesKey("last_sync_summary")
    val LAST_SYNC_ERROR = stringPreferencesKey("last_sync_error")
    val APP_ICON_VARIANT = stringPreferencesKey("app_icon_variant")
    val DYNAMIC_ARTWORK_COLORS = booleanPreferencesKey("dynamic_artwork_colors")
    val IMAGE_CACHE_LIMIT_MB = intPreferencesKey("image_cache_limit_mb")
    val HTTP_CACHE_LIMIT_MB = intPreferencesKey("http_cache_limit_mb")
    val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    val AUTO_UPDATE_CHANNEL = stringPreferencesKey("auto_update_channel")
    val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
    val READER_HIGHLIGHTS_JSON = stringPreferencesKey("reader_highlights_json")
    val DNS_PROVIDER = stringPreferencesKey("dns_provider")
    val PREFER_IPV4 = booleanPreferencesKey("prefer_ipv4")
    val FAST_CACHE_MODE = booleanPreferencesKey("fast_cache_mode")
    val SHOW_NAV_LABELS = booleanPreferencesKey("show_nav_labels")
  }

  val preferences: Flow<AppPreferences> = context.librixDataStore.data.map { p ->
    val hasAccent = p[Keys.HAS_ACCENT_OVERRIDE] ?: false
    val hasSecondary = p[Keys.HAS_CUSTOM_SECONDARY] ?: false
    AppPreferences(
      themeMode = ThemeMode.fromId(p[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.id),
      dynamicColor = p[Keys.DYNAMIC_COLOR] ?: false,
      pureBlackDarkMode = p[Keys.PURE_BLACK_DARK] ?: false,
      monochromeMode = p[Keys.MONOCHROME_MODE] ?: false,
      colorPalette = ColorPalettePreset.fromId(p[Keys.COLOR_PALETTE] ?: ColorPalettePreset.INDIGO.id),
      accentOverrideHex = if (hasAccent) p[Keys.ACCENT_OVERRIDE] else null,
      customSecondaryHex = if (hasSecondary) p[Keys.CUSTOM_SECONDARY] else null,
      forceHighRefreshRate = p[Keys.FORCE_HIGH_REFRESH] ?: false,
      viewMode = ViewMode.fromId(p[Keys.VIEW_MODE] ?: ViewMode.GRID.id),
      searchViewMode = ViewMode.fromId(p[Keys.SEARCH_VIEW_MODE] ?: ViewMode.LIST.id),
      searchDefaultScope = SearchFieldScope.entries.firstOrNull { it.id == p[Keys.SEARCH_DEFAULT_SCOPE] } ?: SearchFieldScope.ALL,
      searchDefaultPublicOnly = p[Keys.SEARCH_DEFAULT_PUBLIC_ONLY] ?: true,
      saveSearchHistory = p[Keys.SAVE_SEARCH_HISTORY] ?: true,
      saveViewingHistory = p[Keys.SAVE_VIEWING_HISTORY] ?: true,
      cardCornerRadiusDp = p[Keys.CARD_RADIUS] ?: 16,
      cardDensityCompact = p[Keys.CARD_DENSITY_COMPACT] ?: false,
      itemSpacingDp = p[Keys.ITEM_SPACING] ?: 12,
      gridColumns = (p[Keys.GRID_COLUMNS] ?: 2).coerceIn(2, 4),
      largeThumbnails = p[Keys.LARGE_THUMBNAILS] ?: true,
      uiTextScale = (p[Keys.UI_TEXT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.3f),
      readerFontSizeSp = (p[Keys.READER_FONT_SIZE] ?: 18).coerceIn(12, 32),
      readerFontFamily = ReadingFontFamily.fromId(p[Keys.READER_FONT_FAMILY] ?: ReadingFontFamily.SERIF.id),
      readerLineSpacing = (p[Keys.READER_LINE_SPACING] ?: 1.55f).coerceIn(1.2f, 2.2f),
      readerParagraphSpacingDp = (p[Keys.READER_PARAGRAPH_SPACING] ?: 12).coerceIn(4, 28),
      readerTheme = ReaderTheme.fromId(p[Keys.READER_THEME] ?: ReaderTheme.LIGHT.id),
      keepScreenAwakeInReader = p[Keys.KEEP_SCREEN_AWAKE_IN_READER] ?: true,
      defaultPlaybackSpeed = (p[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 3.0f),
      holdSpeedBoost = (p[Keys.HOLD_SPEED_BOOST] ?: 2.0f).coerceIn(1.5f, 3.0f),
      autoResumeMedia = p[Keys.AUTO_RESUME_MEDIA] ?: true,
      defaultSleepTimerMinutes = (p[Keys.SLEEP_TIMER_MINUTES] ?: 30).let { if (it in listOf(15, 30, 45, 60)) it else 30 },
      audioSkipSeconds = (p[Keys.AUDIO_SKIP_SECONDS] ?: 15).let { if (it in listOf(10, 15, 30)) it else 15 },
      audioSkipSilenceDefault = p[Keys.AUDIO_SKIP_SILENCE_DEFAULT] ?: false,
      audioSwipeArtworkToSkip = p[Keys.AUDIO_SWIPE_ARTWORK_SKIP] ?: true,
      videoSeekSkipSeconds = (p[Keys.VIDEO_SEEK_SKIP_SECONDS] ?: 10).let { if (it in listOf(5, 10, 15, 30)) it else 10 },
      videoDefaultAspectMode = VideoAspectMode.fromId(p[Keys.VIDEO_DEFAULT_ASPECT_MODE] ?: VideoAspectMode.FIT.id),
      videoAutoRotateLandscape = p[Keys.VIDEO_AUTO_ROTATE_LANDSCAPE] ?: false,
      videoSwipeBrightnessVolume = p[Keys.VIDEO_SWIPE_BRIGHTNESS_VOLUME] ?: true,
      videoHorizontalSwipeSeek = p[Keys.VIDEO_HORIZONTAL_SWIPE_SEEK] ?: true,
      videoPinchToZoom = p[Keys.VIDEO_PINCH_TO_ZOOM] ?: true,
      videoSwipeDownToClose = p[Keys.VIDEO_SWIPE_DOWN_TO_CLOSE] ?: true,
      videoAutoEnableSubtitles = p[Keys.VIDEO_AUTO_ENABLE_SUBTITLES] ?: true,
      videoRememberLastBrightness = p[Keys.VIDEO_REMEMBER_LAST_BRIGHTNESS] ?: false,
      videoLastBrightness = p[Keys.VIDEO_LAST_BRIGHTNESS] ?: -1f,
      videoKeepScreenAwake = p[Keys.VIDEO_KEEP_SCREEN_AWAKE] ?: true,
      downloadTreeUri = p[Keys.DOWNLOAD_TREE_URI],
      saveToPublicDownloads = p[Keys.SAVE_TO_PUBLIC_DOWNLOADS] ?: true,
      maxConcurrentDownloads = (p[Keys.MAX_CONCURRENT_DOWNLOADS] ?: 2).coerceIn(1, 5),
      downloadThreads = (p[Keys.DOWNLOAD_THREADS] ?: 2).coerceIn(1, 4),
      wifiOnlyDownloads = p[Keys.WIFI_ONLY_DOWNLOADS] ?: false,
      downloadNotifications = p[Keys.DOWNLOAD_NOTIFICATIONS] ?: true,
      autoRetryDownloads = p[Keys.AUTO_RETRY_DOWNLOADS] ?: true,
      downloadMaxRetries = (p[Keys.DOWNLOAD_MAX_RETRIES] ?: 3).coerceIn(1, 5),
      downloadRetryDelaySec = (p[Keys.DOWNLOAD_RETRY_DELAY_SEC] ?: 5).coerceIn(3, 60),
      proxyMode = ProxyMode.fromId(p[Keys.PROXY_MODE] ?: ProxyMode.NONE.id),
      proxyHost = p[Keys.PROXY_HOST] ?: "",
      proxyPort = (p[Keys.PROXY_PORT] ?: 8080).coerceIn(1, 65535),
      proxyUsername = p[Keys.PROXY_USERNAME] ?: "",
      proxyPassword = decryptProxyPassword(p[Keys.PROXY_PASSWORD] ?: ""),
      autoStartPromptShown = p[Keys.AUTO_START_PROMPT_SHOWN] ?: false,
      manualSyncEnabled = p[Keys.MANUAL_SYNC_ENABLED] ?: false,
      autoSyncEnabled = p[Keys.AUTO_SYNC_ENABLED] ?: false,
      syncOnAppOpen = p[Keys.SYNC_ON_APP_OPEN] ?: true,
      syncOnChanges = p[Keys.SYNC_ON_CHANGES] ?: true,
      syncInterval = SyncInterval.fromId(p[Keys.SYNC_INTERVAL] ?: SyncInterval.HOUR_1.id),
      syncWifiOnly = p[Keys.SYNC_WIFI_ONLY] ?: false,
      syncPublicFavorites = p[Keys.SYNC_PUBLIC_FAVORITES] ?: true,
      syncCustomPassphrase = decryptProxyPassword(p[Keys.SYNC_CUSTOM_PASSPHRASE] ?: ""),
      lastSyncTimestamp = p[Keys.LAST_SYNC_TIMESTAMP] ?: 0L,
      lastSyncSummary = p[Keys.LAST_SYNC_SUMMARY] ?: "",
      lastSyncError = p[Keys.LAST_SYNC_ERROR] ?: "",
      appIconVariantId = p[Keys.APP_ICON_VARIANT] ?: "monochrome",
      dynamicArtworkColors = p[Keys.DYNAMIC_ARTWORK_COLORS] ?: true,
      imageCacheLimitMb = (p[Keys.IMAGE_CACHE_LIMIT_MB] ?: 150).coerceIn(32, 1024),
      httpCacheLimitMb = (p[Keys.HTTP_CACHE_LIMIT_MB] ?: 32).coerceIn(8, 256),
      autoCheckUpdates = p[Keys.AUTO_CHECK_UPDATES] ?: false,
      autoUpdateChannel = UpdateChannel.fromId(p[Keys.AUTO_UPDATE_CHANNEL] ?: UpdateChannel.STABLE.id),
      skippedUpdateTag = p[Keys.SKIPPED_UPDATE_TAG] ?: "",
      readerHighlightsJson = p[Keys.READER_HIGHLIGHTS_JSON] ?: "{}",
      dnsProvider = DnsProvider.fromId(p[Keys.DNS_PROVIDER] ?: DnsProvider.CLOUDFLARE.id),
      preferIpv4 = p[Keys.PREFER_IPV4] ?: true,
      fastCacheMode = p[Keys.FAST_CACHE_MODE] ?: true,
      showNavLabels = p[Keys.SHOW_NAV_LABELS] ?: true
    )
  }

  suspend fun getCurrent(): AppPreferences = preferences.first()

  suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.id }
  suspend fun setDynamicColor(enabled: Boolean) = edit {
    it[Keys.DYNAMIC_COLOR] = enabled
    if (enabled) it[Keys.MONOCHROME_MODE] = false
  }
  suspend fun setPureBlackDarkMode(enabled: Boolean) = edit { it[Keys.PURE_BLACK_DARK] = enabled }
  suspend fun setForceHighRefreshRate(enabled: Boolean) = edit { it[Keys.FORCE_HIGH_REFRESH] = enabled }
  suspend fun setMonochromeMode(enabled: Boolean) = edit {
    it[Keys.MONOCHROME_MODE] = enabled
    if (enabled) {
      it[Keys.DYNAMIC_COLOR] = false
      it[Keys.HAS_ACCENT_OVERRIDE] = false
      it[Keys.HAS_CUSTOM_SECONDARY] = false
      it[Keys.COLOR_PALETTE] = ColorPalettePreset.MONOCHROME.id
    } else if (it[Keys.COLOR_PALETTE] == ColorPalettePreset.MONOCHROME.id) {
      it[Keys.COLOR_PALETTE] = ColorPalettePreset.INDIGO.id
    }
  }
  suspend fun setColorPalette(preset: ColorPalettePreset) = edit {
    it[Keys.COLOR_PALETTE] = preset.id
    it[Keys.HAS_ACCENT_OVERRIDE] = false
    it[Keys.HAS_CUSTOM_SECONDARY] = false
    it[Keys.MONOCHROME_MODE] = (preset == ColorPalettePreset.MONOCHROME)
    it[Keys.DYNAMIC_COLOR] = false
  }
  suspend fun setAccentOverride(hex: Long?) = edit {
    if (hex == null) {
      it[Keys.HAS_ACCENT_OVERRIDE] = false
    } else {
      it[Keys.ACCENT_OVERRIDE] = hex
      it[Keys.HAS_ACCENT_OVERRIDE] = true
      it[Keys.MONOCHROME_MODE] = false
      it[Keys.DYNAMIC_COLOR] = false
    }
  }
  suspend fun setCustomPalette(primaryHex: Long, secondaryHex: Long?) = edit {
    it[Keys.DYNAMIC_COLOR] = false
    it[Keys.MONOCHROME_MODE] = false
    it[Keys.ACCENT_OVERRIDE] = primaryHex
    it[Keys.HAS_ACCENT_OVERRIDE] = true
    if (secondaryHex != null) {
      it[Keys.CUSTOM_SECONDARY] = secondaryHex
      it[Keys.HAS_CUSTOM_SECONDARY] = true
    } else {
      it[Keys.HAS_CUSTOM_SECONDARY] = false
    }
  }

  suspend fun setViewMode(mode: ViewMode) = edit { it[Keys.VIEW_MODE] = mode.id }
  suspend fun setSearchViewMode(mode: ViewMode) = edit { it[Keys.SEARCH_VIEW_MODE] = mode.id }
  suspend fun setSearchDefaultScope(scope: SearchFieldScope) = edit { it[Keys.SEARCH_DEFAULT_SCOPE] = scope.id }
  suspend fun setSearchDefaultPublicOnly(publicOnly: Boolean) = edit { it[Keys.SEARCH_DEFAULT_PUBLIC_ONLY] = publicOnly }
  suspend fun setSaveSearchHistory(enabled: Boolean) = edit { it[Keys.SAVE_SEARCH_HISTORY] = enabled }
  suspend fun setSaveViewingHistory(enabled: Boolean) = edit { it[Keys.SAVE_VIEWING_HISTORY] = enabled }
  suspend fun setCardCornerRadius(radiusDp: Int) = edit { it[Keys.CARD_RADIUS] = radiusDp.coerceIn(4, 28) }
  suspend fun setCardDensityCompact(compact: Boolean) = edit { it[Keys.CARD_DENSITY_COMPACT] = compact }
  suspend fun setItemSpacing(spacingDp: Int) = edit { it[Keys.ITEM_SPACING] = spacingDp.coerceIn(4, 24) }
  suspend fun setGridColumns(cols: Int) = edit { it[Keys.GRID_COLUMNS] = cols.coerceIn(2, 4) }
  suspend fun setLargeThumbnails(large: Boolean) = edit { it[Keys.LARGE_THUMBNAILS] = large }
  suspend fun setUiTextScale(scale: Float) = edit { it[Keys.UI_TEXT_SCALE] = scale.coerceIn(0.85f, 1.3f) }
  suspend fun setReaderFontSize(sp: Int) = edit { it[Keys.READER_FONT_SIZE] = sp.coerceIn(12, 32) }
  suspend fun setReaderFontFamily(family: ReadingFontFamily) = edit { it[Keys.READER_FONT_FAMILY] = family.id }
  suspend fun setReaderLineSpacing(spacing: Float) = edit { it[Keys.READER_LINE_SPACING] = spacing.coerceIn(1.2f, 2.2f) }
  suspend fun setReaderParagraphSpacing(dp: Int) = edit { it[Keys.READER_PARAGRAPH_SPACING] = dp.coerceIn(4, 28) }
  suspend fun setReaderTheme(theme: ReaderTheme) = edit { it[Keys.READER_THEME] = theme.id }
  suspend fun setKeepScreenAwakeInReader(enabled: Boolean) = edit { it[Keys.KEEP_SCREEN_AWAKE_IN_READER] = enabled }
  suspend fun setDefaultPlaybackSpeed(speed: Float) = edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 3.0f) }
  suspend fun setHoldSpeedBoost(speed: Float) = edit { it[Keys.HOLD_SPEED_BOOST] = speed.coerceIn(1.5f, 3.0f) }
  suspend fun setAutoResumeMedia(enabled: Boolean) = edit { it[Keys.AUTO_RESUME_MEDIA] = enabled }
  suspend fun setDefaultSleepTimer(minutes: Int) = edit { it[Keys.SLEEP_TIMER_MINUTES] = minutes }
  suspend fun setAudioSkipSeconds(seconds: Int) = edit { it[Keys.AUDIO_SKIP_SECONDS] = seconds.coerceIn(5, 60) }
  suspend fun setAudioSkipSilenceDefault(enabled: Boolean) = edit { it[Keys.AUDIO_SKIP_SILENCE_DEFAULT] = enabled }
  suspend fun setAudioSwipeArtworkToSkip(enabled: Boolean) = edit { it[Keys.AUDIO_SWIPE_ARTWORK_SKIP] = enabled }
  suspend fun setVideoSeekSkipSeconds(seconds: Int) = edit { it[Keys.VIDEO_SEEK_SKIP_SECONDS] = seconds.coerceIn(5, 60) }
  suspend fun setVideoDefaultAspectMode(mode: VideoAspectMode) = edit { it[Keys.VIDEO_DEFAULT_ASPECT_MODE] = mode.id }
  suspend fun setVideoAutoRotateLandscape(enabled: Boolean) = edit { it[Keys.VIDEO_AUTO_ROTATE_LANDSCAPE] = enabled }
  suspend fun setVideoSwipeBrightnessVolume(enabled: Boolean) = edit { it[Keys.VIDEO_SWIPE_BRIGHTNESS_VOLUME] = enabled }
  suspend fun setVideoHorizontalSwipeSeek(enabled: Boolean) = edit { it[Keys.VIDEO_HORIZONTAL_SWIPE_SEEK] = enabled }
  suspend fun setVideoPinchToZoom(enabled: Boolean) = edit { it[Keys.VIDEO_PINCH_TO_ZOOM] = enabled }
  suspend fun setVideoSwipeDownToClose(enabled: Boolean) = edit { it[Keys.VIDEO_SWIPE_DOWN_TO_CLOSE] = enabled }
  suspend fun setVideoAutoEnableSubtitles(enabled: Boolean) = edit { it[Keys.VIDEO_AUTO_ENABLE_SUBTITLES] = enabled }
  suspend fun setVideoRememberLastBrightness(enabled: Boolean) = edit { it[Keys.VIDEO_REMEMBER_LAST_BRIGHTNESS] = enabled }
  suspend fun setVideoLastBrightness(level: Float) = edit { it[Keys.VIDEO_LAST_BRIGHTNESS] = level.coerceIn(0.02f, 1.0f) }
  suspend fun setVideoKeepScreenAwake(enabled: Boolean) = edit { it[Keys.VIDEO_KEEP_SCREEN_AWAKE] = enabled }
  suspend fun setDownloadTreeUri(uri: String?) = edit {
    if (uri == null) it.remove(Keys.DOWNLOAD_TREE_URI) else it[Keys.DOWNLOAD_TREE_URI] = uri
  }
  suspend fun setSaveToPublicDownloads(enabled: Boolean) = edit { it[Keys.SAVE_TO_PUBLIC_DOWNLOADS] = enabled }
  suspend fun setMaxConcurrentDownloads(count: Int) = edit { it[Keys.MAX_CONCURRENT_DOWNLOADS] = count.coerceIn(1, 5) }
  suspend fun setDownloadThreads(threads: Int) = edit { it[Keys.DOWNLOAD_THREADS] = threads.coerceIn(1, 4) }
  suspend fun setWifiOnlyDownloads(wifiOnly: Boolean) = edit { it[Keys.WIFI_ONLY_DOWNLOADS] = wifiOnly }
  suspend fun setDownloadNotifications(enabled: Boolean) = edit { it[Keys.DOWNLOAD_NOTIFICATIONS] = enabled }
  suspend fun setAutoRetryDownloads(enabled: Boolean) = edit { it[Keys.AUTO_RETRY_DOWNLOADS] = enabled }
  suspend fun setDownloadMaxRetries(retries: Int) = edit { it[Keys.DOWNLOAD_MAX_RETRIES] = retries.coerceIn(1, 5) }
  suspend fun setDownloadRetryDelaySec(sec: Int) = edit { it[Keys.DOWNLOAD_RETRY_DELAY_SEC] = sec.coerceIn(3, 60) }
  suspend fun setProxySettings(
    mode: ProxyMode,
    host: String,
    port: Int,
    username: String,
    password: String
  ) = edit {
    it[Keys.PROXY_MODE] = mode.id
    it[Keys.PROXY_HOST] = host.trim()
    it[Keys.PROXY_PORT] = port.coerceIn(1, 65535)
    it[Keys.PROXY_USERNAME] = username.trim()
    it[Keys.PROXY_PASSWORD] = encryptProxyPassword(password)
  }
  suspend fun setAutoStartPromptShown(shown: Boolean) = edit { it[Keys.AUTO_START_PROMPT_SHOWN] = shown }
  suspend fun setManualSyncEnabled(enabled: Boolean) = edit { it[Keys.MANUAL_SYNC_ENABLED] = enabled }
  suspend fun setAutoSyncEnabled(enabled: Boolean) = edit { it[Keys.AUTO_SYNC_ENABLED] = enabled }
  suspend fun setSyncOnAppOpen(enabled: Boolean) = edit { it[Keys.SYNC_ON_APP_OPEN] = enabled }
  suspend fun setSyncOnChanges(enabled: Boolean) = edit { it[Keys.SYNC_ON_CHANGES] = enabled }
  suspend fun setSyncInterval(interval: SyncInterval) = edit { it[Keys.SYNC_INTERVAL] = interval.id }
  suspend fun setSyncWifiOnly(wifiOnly: Boolean) = edit { it[Keys.SYNC_WIFI_ONLY] = wifiOnly }
  suspend fun setSyncPublicFavorites(enabled: Boolean) = edit { it[Keys.SYNC_PUBLIC_FAVORITES] = enabled }
  suspend fun setSyncCustomPassphrase(passphrase: String) = edit {
    it[Keys.SYNC_CUSTOM_PASSPHRASE] = encryptProxyPassword(passphrase.trim())
  }
  suspend fun setLastSyncTimestamp(ts: Long) = edit { it[Keys.LAST_SYNC_TIMESTAMP] = ts }
  suspend fun setLastSyncStatus(ts: Long, summary: String, error: String) = edit {
    if (ts > 0L) it[Keys.LAST_SYNC_TIMESTAMP] = ts
    it[Keys.LAST_SYNC_SUMMARY] = summary
    it[Keys.LAST_SYNC_ERROR] = error
  }
  suspend fun setAppIconVariant(id: String) = edit { it[Keys.APP_ICON_VARIANT] = id }
  suspend fun setDynamicArtworkColors(enabled: Boolean) = edit { it[Keys.DYNAMIC_ARTWORK_COLORS] = enabled }
  suspend fun setImageCacheLimitMb(mb: Int) = edit { it[Keys.IMAGE_CACHE_LIMIT_MB] = mb.coerceIn(32, 1024) }
  suspend fun setHttpCacheLimitMb(mb: Int) = edit { it[Keys.HTTP_CACHE_LIMIT_MB] = mb.coerceIn(8, 256) }
  suspend fun setAutoCheckUpdates(enabled: Boolean) = edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
  suspend fun setAutoUpdateChannel(channel: UpdateChannel) = edit { it[Keys.AUTO_UPDATE_CHANNEL] = channel.id }
  suspend fun setSkippedUpdateTag(tag: String) = edit { it[Keys.SKIPPED_UPDATE_TAG] = tag }
  suspend fun setReaderHighlightsJson(json: String) = edit { it[Keys.READER_HIGHLIGHTS_JSON] = json }
  suspend fun setDnsProvider(provider: DnsProvider) = edit { it[Keys.DNS_PROVIDER] = provider.id }
  suspend fun setPreferIpv4(enabled: Boolean) = edit { it[Keys.PREFER_IPV4] = enabled }
  suspend fun setFastCacheMode(enabled: Boolean) = edit { it[Keys.FAST_CACHE_MODE] = enabled }
  suspend fun setShowNavLabels(enabled: Boolean) = edit { it[Keys.SHOW_NAV_LABELS] = enabled }

  suspend fun restoreFromBackup(prefs: AppPreferences) {
    context.librixDataStore.edit { p ->
      p[Keys.THEME_MODE] = prefs.themeMode.id
      p[Keys.DYNAMIC_COLOR] = prefs.dynamicColor
      p[Keys.PURE_BLACK_DARK] = prefs.pureBlackDarkMode
      p[Keys.MONOCHROME_MODE] = prefs.monochromeMode
      p[Keys.COLOR_PALETTE] = prefs.colorPalette.id
      if (prefs.accentOverrideHex != null) {
        p[Keys.ACCENT_OVERRIDE] = prefs.accentOverrideHex
        p[Keys.HAS_ACCENT_OVERRIDE] = true
      } else {
        p[Keys.HAS_ACCENT_OVERRIDE] = false
      }
      if (prefs.customSecondaryHex != null) {
        p[Keys.CUSTOM_SECONDARY] = prefs.customSecondaryHex
        p[Keys.HAS_CUSTOM_SECONDARY] = true
      } else {
        p[Keys.HAS_CUSTOM_SECONDARY] = false
      }
      p[Keys.FORCE_HIGH_REFRESH] = prefs.forceHighRefreshRate
      p[Keys.VIEW_MODE] = prefs.viewMode.id
      p[Keys.SEARCH_VIEW_MODE] = prefs.searchViewMode.id
      p[Keys.SEARCH_DEFAULT_SCOPE] = prefs.searchDefaultScope.id
      p[Keys.SEARCH_DEFAULT_PUBLIC_ONLY] = prefs.searchDefaultPublicOnly
      p[Keys.SAVE_SEARCH_HISTORY] = prefs.saveSearchHistory
      p[Keys.SAVE_VIEWING_HISTORY] = prefs.saveViewingHistory
      p[Keys.CARD_RADIUS] = prefs.cardCornerRadiusDp
      p[Keys.CARD_DENSITY_COMPACT] = prefs.cardDensityCompact
      p[Keys.ITEM_SPACING] = prefs.itemSpacingDp
      p[Keys.GRID_COLUMNS] = prefs.gridColumns
      p[Keys.LARGE_THUMBNAILS] = prefs.largeThumbnails
      p[Keys.UI_TEXT_SCALE] = prefs.uiTextScale
      p[Keys.READER_FONT_SIZE] = prefs.readerFontSizeSp
      p[Keys.READER_FONT_FAMILY] = prefs.readerFontFamily.id
      p[Keys.READER_LINE_SPACING] = prefs.readerLineSpacing
      p[Keys.READER_PARAGRAPH_SPACING] = prefs.readerParagraphSpacingDp
      p[Keys.READER_THEME] = prefs.readerTheme.id
      p[Keys.KEEP_SCREEN_AWAKE_IN_READER] = prefs.keepScreenAwakeInReader
      p[Keys.PLAYBACK_SPEED] = prefs.defaultPlaybackSpeed
      p[Keys.HOLD_SPEED_BOOST] = prefs.holdSpeedBoost
      p[Keys.AUTO_RESUME_MEDIA] = prefs.autoResumeMedia
      p[Keys.SLEEP_TIMER_MINUTES] = prefs.defaultSleepTimerMinutes
      p[Keys.AUDIO_SKIP_SECONDS] = prefs.audioSkipSeconds
      p[Keys.AUDIO_SKIP_SILENCE_DEFAULT] = prefs.audioSkipSilenceDefault
      p[Keys.AUDIO_SWIPE_ARTWORK_SKIP] = prefs.audioSwipeArtworkToSkip
      p[Keys.VIDEO_SEEK_SKIP_SECONDS] = prefs.videoSeekSkipSeconds
      p[Keys.VIDEO_DEFAULT_ASPECT_MODE] = prefs.videoDefaultAspectMode.id
      p[Keys.VIDEO_AUTO_ROTATE_LANDSCAPE] = prefs.videoAutoRotateLandscape
      p[Keys.VIDEO_SWIPE_BRIGHTNESS_VOLUME] = prefs.videoSwipeBrightnessVolume
      p[Keys.VIDEO_HORIZONTAL_SWIPE_SEEK] = prefs.videoHorizontalSwipeSeek
      p[Keys.VIDEO_PINCH_TO_ZOOM] = prefs.videoPinchToZoom
      p[Keys.VIDEO_SWIPE_DOWN_TO_CLOSE] = prefs.videoSwipeDownToClose
      p[Keys.VIDEO_AUTO_ENABLE_SUBTITLES] = prefs.videoAutoEnableSubtitles
      p[Keys.VIDEO_REMEMBER_LAST_BRIGHTNESS] = prefs.videoRememberLastBrightness
      p[Keys.VIDEO_LAST_BRIGHTNESS] = prefs.videoLastBrightness
      p[Keys.VIDEO_KEEP_SCREEN_AWAKE] = prefs.videoKeepScreenAwake
      p[Keys.SAVE_TO_PUBLIC_DOWNLOADS] = prefs.saveToPublicDownloads
      p[Keys.MAX_CONCURRENT_DOWNLOADS] = prefs.maxConcurrentDownloads
      p[Keys.DOWNLOAD_THREADS] = prefs.downloadThreads
      p[Keys.WIFI_ONLY_DOWNLOADS] = prefs.wifiOnlyDownloads
      p[Keys.DOWNLOAD_NOTIFICATIONS] = prefs.downloadNotifications
      p[Keys.AUTO_RETRY_DOWNLOADS] = prefs.autoRetryDownloads
      p[Keys.DOWNLOAD_MAX_RETRIES] = prefs.downloadMaxRetries
      p[Keys.DOWNLOAD_RETRY_DELAY_SEC] = prefs.downloadRetryDelaySec
      p[Keys.PROXY_MODE] = prefs.proxyMode.id
      p[Keys.PROXY_HOST] = prefs.proxyHost
      p[Keys.PROXY_PORT] = prefs.proxyPort
      p[Keys.PROXY_USERNAME] = prefs.proxyUsername
      p[Keys.PROXY_PASSWORD] = encryptProxyPassword(prefs.proxyPassword)
      p[Keys.DYNAMIC_ARTWORK_COLORS] = prefs.dynamicArtworkColors
      p[Keys.IMAGE_CACHE_LIMIT_MB] = prefs.imageCacheLimitMb
      p[Keys.HTTP_CACHE_LIMIT_MB] = prefs.httpCacheLimitMb
      p[Keys.AUTO_CHECK_UPDATES] = prefs.autoCheckUpdates
      p[Keys.AUTO_UPDATE_CHANNEL] = prefs.autoUpdateChannel.id
      p[Keys.READER_HIGHLIGHTS_JSON] = prefs.readerHighlightsJson
      p[Keys.DNS_PROVIDER] = prefs.dnsProvider.id
      p[Keys.PREFER_IPV4] = prefs.preferIpv4
      p[Keys.FAST_CACHE_MODE] = prefs.fastCacheMode
      p[Keys.SHOW_NAV_LABELS] = prefs.showNavLabels
    }
  }

  /**
   * Resets all user-configurable settings back to defaults while preserving
   * reader highlights and sync metadata. Never touches Room DB or account credentials.
   */
  suspend fun resetSettingsToDefaults() {
    context.librixDataStore.edit { p ->
      val keepHighlights = p[Keys.READER_HIGHLIGHTS_JSON]
      val keepAutoStart = p[Keys.AUTO_START_PROMPT_SHOWN]
      val keepManualSync = p[Keys.MANUAL_SYNC_ENABLED]
      val keepAutoSync = p[Keys.AUTO_SYNC_ENABLED]
      val keepSyncOpen = p[Keys.SYNC_ON_APP_OPEN]
      val keepSyncChanges = p[Keys.SYNC_ON_CHANGES]
      val keepSyncInterval = p[Keys.SYNC_INTERVAL]
      val keepSyncWifi = p[Keys.SYNC_WIFI_ONLY]
      val keepSyncPubFavs = p[Keys.SYNC_PUBLIC_FAVORITES]
      val keepSyncPass = p[Keys.SYNC_CUSTOM_PASSPHRASE]
      val keepLastSync = p[Keys.LAST_SYNC_TIMESTAMP]
      val keepLastSummary = p[Keys.LAST_SYNC_SUMMARY]
      p.clear()
      if (keepHighlights != null) p[Keys.READER_HIGHLIGHTS_JSON] = keepHighlights
      if (keepAutoStart != null) p[Keys.AUTO_START_PROMPT_SHOWN] = keepAutoStart
      if (keepManualSync != null) p[Keys.MANUAL_SYNC_ENABLED] = keepManualSync
      if (keepAutoSync != null) p[Keys.AUTO_SYNC_ENABLED] = keepAutoSync
      if (keepSyncOpen != null) p[Keys.SYNC_ON_APP_OPEN] = keepSyncOpen
      if (keepSyncChanges != null) p[Keys.SYNC_ON_CHANGES] = keepSyncChanges
      if (keepSyncInterval != null) p[Keys.SYNC_INTERVAL] = keepSyncInterval
      if (keepSyncWifi != null) p[Keys.SYNC_WIFI_ONLY] = keepSyncWifi
      if (keepSyncPubFavs != null) p[Keys.SYNC_PUBLIC_FAVORITES] = keepSyncPubFavs
      if (keepSyncPass != null) p[Keys.SYNC_CUSTOM_PASSPHRASE] = keepSyncPass
      if (keepLastSync != null) p[Keys.LAST_SYNC_TIMESTAMP] = keepLastSync
      if (keepLastSummary != null) p[Keys.LAST_SYNC_SUMMARY] = keepLastSummary
    }
  }

  /**
   * Migrates any legacy plaintext PROXY_PASSWORD value in DataStore to Keystore-encrypted format.
   */
  suspend fun migrateLegacyProxyPassword() {
    edit { p ->
      val raw = p[Keys.PROXY_PASSWORD] ?: return@edit
      if (raw.isNotBlank() && !raw.startsWith(ENCRYPTED_PREFIX)) {
        val encrypted = encryptProxyPassword(raw)
        if (encrypted.startsWith(ENCRYPTED_PREFIX)) {
          p[Keys.PROXY_PASSWORD] = encrypted
        }
      }
    }
  }

  private fun encryptProxyPassword(plaintext: String): String {
    if (plaintext.isEmpty()) return ""
    return runCatching { ENCRYPTED_PREFIX + KeystoreCrypto.encrypt(plaintext) }
      .getOrDefault("")
  }

  private fun decryptProxyPassword(stored: String): String {
    if (stored.isEmpty()) return ""
    return if (stored.startsWith(ENCRYPTED_PREFIX)) {
      KeystoreCrypto.decrypt(stored.removePrefix(ENCRYPTED_PREFIX)).orEmpty()
    } else {
      // Legacy plaintext value; migrated on app start by migrateLegacyProxyPassword()
      stored
    }
  }

  private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
    context.librixDataStore.edit(block)
  }

  companion object {
    private const val ENCRYPTED_PREFIX = "enc_v1:"
  }
}
