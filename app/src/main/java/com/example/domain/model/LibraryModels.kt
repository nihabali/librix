package com.example.domain.model

enum class ThemeMode(val id: String, val label: String) {
  SYSTEM("system", "System Default"),
  LIGHT("light", "Light"),
  DARK("dark", "Dark");

  companion object {
    fun fromId(id: String): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
  }
}

enum class UpdateChannel(val id: String, val label: String) {
  STABLE("stable", "Stable"),
  BETA("beta", "Beta");

  companion object {
    fun fromId(id: String): UpdateChannel = entries.firstOrNull { it.id == id } ?: STABLE
  }
}

enum class ColorPalettePreset(
  val id: String,
  val label: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val tertiaryHex: Long
) {
  INDIGO("indigo", "Librix Indigo", 0xFF3F51B5, 0xFF5C6BC0, 0xFF00897B),
  EMERALD("emerald", "Emerald", 0xFF00897B, 0xFF26A69A, 0xFF0288D1),
  SKY_BLUE("sky_blue", "Sky Blue", 0xFF0288D1, 0xFF039BE5, 0xFF00897B),
  PURPLE("purple", "Royal Purple", 0xFF7B1FA2, 0xFF9C27B0, 0xFF3F51B5),
  CRIMSON("crimson", "Crimson", 0xFFD32F2F, 0xFFE53935, 0xFF5C6BC0),
  ORANGE("orange", "Amber Orange", 0xFFF57C00, 0xFFFF9800, 0xFF3F51B5),
  MIDNIGHT("midnight", "Midnight Slate", 0xFF334155, 0xFF475569, 0xFF0288D1),
  MONOCHROME("monochrome", "Monochrome", 0xFF141414, 0xFF525252, 0xFF737373);

  companion object {
    fun fromId(id: String): ColorPalettePreset = when (id) {
      "archival_navy", "warm_parchment", "midnight_gold" -> INDIGO
      "botanical_sage" -> EMERALD
      "crimson_codex" -> CRIMSON
      else -> entries.firstOrNull { it.id == id } ?: INDIGO
    }
  }
}

enum class ReaderTheme(val id: String, val label: String, val bgHex: Long, val textHex: Long) {
  LIGHT("light", "Paper White", 0xFFFAF8F5, 0xFF1E1C1A),
  SEPIA("sepia", "Warm Sepia", 0xFFF3E9D2, 0xFF3B2F23),
  DARK("dark", "Night Ink", 0xFF141619, 0xFFE4E0D8);

  companion object {
    fun fromId(id: String): ReaderTheme = entries.firstOrNull { it.id == id } ?: LIGHT
  }
}

enum class ReadingFontFamily(val id: String, val label: String) {
  SERIF("serif", "Instrument Serif"),
  SANS("sans", "Plus Jakarta Sans"),
  MONO("mono", "JetBrains Mono");

  companion object {
    fun fromId(id: String): ReadingFontFamily = entries.firstOrNull { it.id == id } ?: SERIF
  }
}

enum class DownloadState(val id: String, val label: String) {
  QUEUED("queued", "Queued"),
  DOWNLOADING("downloading", "Downloading"),
  PAUSED("paused", "Paused"),
  COMPLETED("completed", "Completed"),
  FAILED("failed", "Failed"),
  CANCELLED("cancelled", "Cancelled");

  companion object {
    fun fromId(id: String): DownloadState = entries.firstOrNull { it.id == id } ?: QUEUED
  }
}

data class CollectionSummary(
  val id: Long,
  val name: String,
  val description: String,
  val coverUrl: String?,
  val itemCount: Int,
  val createdAt: Long
)

data class BookmarkEntry(
  val id: Long,
  val identifier: String,
  val itemTitle: String,
  val fileName: String,
  val positionLabel: String,
  val pageOrChapter: Int,
  val scrollOffset: Int,
  val note: String,
  val createdAt: Long
)

data class UserAccount(
  val isSignedIn: Boolean = false,
  val username: String = "",
  val screenName: String = "",
  val email: String = "",
  val itemCount: Int = 0
)

enum class ProxyMode(val id: String, val label: String) {
  NONE("none", "Off"),
  HTTP("http", "HTTP / HTTPS"),
  SOCKS5("socks5", "SOCKS5");

  companion object {
    fun fromId(id: String): ProxyMode = entries.firstOrNull { it.id == id } ?: NONE
  }
}

enum class DnsProvider(val id: String, val label: String, val subtitle: String) {
  CLOUDFLARE("cloudflare", "Cloudflare", "1.1.1.1 DoH"),
  GOOGLE("google", "Google", "8.8.8.8 DoH"),
  QUAD9("quad9", "Quad9", "9.9.9.9 DoH"),
  ADGUARD("adguard", "AdGuard", "94.140.14.14 DoH"),
  SYSTEM("system", "System", "ISP default");

  companion object {
    fun fromId(id: String): DnsProvider = entries.firstOrNull { it.id == id } ?: CLOUDFLARE
  }
}

enum class DownloadCategory(val id: String, val label: String, val folderName: String) {
  ALL("all", "All", ""),
  IMAGES("images", "Images", "Images"),
  VIDEOS("videos", "Videos", "Videos"),
  AUDIO("audio", "Audio", "Audio"),
  DOCUMENTS("documents", "Books & Docs", "Documents"),
  ARCHIVES("archives", "Archives / ZIP", "Archives"),
  APKS("apks", "APKs", "Apps"),
  OTHER("other", "Other", "Other");

  companion object {
    fun classify(fileName: String, format: String = ""): DownloadCategory {
      val lower = fileName.lowercase()
      val fmt = format.lowercase()
      return when {
        lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
          lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp") ||
          lower.endsWith(".svg") || lower.endsWith(".tiff") || fmt.contains("jpeg") ||
          fmt.contains("png") -> IMAGES
        com.example.core.FormatUtils.isVideoFileName(fileName) || fmt.contains("mpeg4") ||
          fmt.contains("h.264") -> VIDEOS
        lower.endsWith(".mp3") || lower.endsWith(".ogg") || lower.endsWith(".flac") ||
          lower.endsWith(".m4a") || lower.endsWith(".wav") || lower.endsWith(".opus") ||
          lower.endsWith(".aac") || lower.endsWith(".wma") || fmt.contains("mp3") ||
          fmt.contains("flac") -> AUDIO
        lower.endsWith(".pdf") || lower.endsWith(".epub") || lower.endsWith(".mobi") ||
          lower.endsWith(".djvu") || lower.endsWith(".txt") || lower.endsWith(".cbz") ||
          lower.endsWith(".cbr") || lower.endsWith(".doc") || lower.endsWith(".docx") ||
          fmt.contains("pdf") || fmt.contains("epub") -> DOCUMENTS
        lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".7z") ||
          lower.endsWith(".tar") || lower.endsWith(".gz") || lower.endsWith(".bz2") ||
          lower.endsWith(".xz") || lower.endsWith(".iso") || fmt.contains("zip") -> ARCHIVES
        lower.endsWith(".apk") || lower.endsWith(".xapk") || lower.endsWith(".apks") -> APKS
        else -> OTHER
      }
    }
  }
}

enum class VideoAspectMode(val id: String, val label: String) {
  FIT("fit", "Fit"),
  FILL("fill", "Fill"),
  ZOOM("zoom", "Zoom");

  companion object {
    fun fromId(id: String): VideoAspectMode = entries.firstOrNull { it.id == id } ?: FIT
  }
}

enum class SyncInterval(val id: String, val label: String, val shortLabel: String, val minutes: Long) {
  OFF("off", "Changes only", "Changes", 0L),
  MIN_15("15m", "Every 15 min", "15m", 15L),
  MIN_30("30m", "Every 30 min", "30m", 30L),
  HOUR_1("1h", "Every 1 hour", "1h", 60L),
  HOUR_6("6h", "Every 6 hours", "6h", 360L),
  DAILY("24h", "Daily", "Daily", 1440L);

  companion object {
    fun fromId(id: String): SyncInterval = entries.firstOrNull { it.id == id } ?: HOUR_1
  }
}

data class AppPreferences(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val dynamicColor: Boolean = false,
  val pureBlackDarkMode: Boolean = false,
  val monochromeMode: Boolean = false,
  val colorPalette: ColorPalettePreset = ColorPalettePreset.INDIGO,
  val accentOverrideHex: Long? = null,
  val customSecondaryHex: Long? = null,
  val forceHighRefreshRate: Boolean = false,
  val viewMode: ViewMode = ViewMode.GRID,
  val searchViewMode: ViewMode = ViewMode.LIST,
  val searchDefaultScope: SearchFieldScope = SearchFieldScope.ALL,
  val searchDefaultPublicOnly: Boolean = true,
  val saveSearchHistory: Boolean = true,
  val saveViewingHistory: Boolean = true,
  val cardCornerRadiusDp: Int = 16,
  val cardDensityCompact: Boolean = false,
  val itemSpacingDp: Int = 12,
  val gridColumns: Int = 2,
  val largeThumbnails: Boolean = true,
  val uiTextScale: Float = 1.0f,
  val readerFontSizeSp: Int = 18,
  val readerFontFamily: ReadingFontFamily = ReadingFontFamily.SERIF,
  val readerLineSpacing: Float = 1.55f,
  val readerParagraphSpacingDp: Int = 12,
  val readerTheme: ReaderTheme = ReaderTheme.LIGHT,
  val keepScreenAwakeInReader: Boolean = true,
  val defaultPlaybackSpeed: Float = 1.0f,
  val holdSpeedBoost: Float = 2.0f,
  val autoResumeMedia: Boolean = true,
  val defaultSleepTimerMinutes: Int = 30,
  val audioSkipSeconds: Int = 15,
  val audioSkipSilenceDefault: Boolean = false,
  val audioSwipeArtworkToSkip: Boolean = true,
  val videoSeekSkipSeconds: Int = 10,
  val videoDefaultAspectMode: VideoAspectMode = VideoAspectMode.FIT,
  val videoAutoRotateLandscape: Boolean = false,
  val videoSwipeBrightnessVolume: Boolean = true,
  val videoHorizontalSwipeSeek: Boolean = true,
  val videoPinchToZoom: Boolean = true,
  val videoSwipeDownToClose: Boolean = true,
  val videoAutoEnableSubtitles: Boolean = true,
  val videoRememberLastBrightness: Boolean = false,
  val videoLastBrightness: Float = -1f,
  val videoKeepScreenAwake: Boolean = true,
  val downloadTreeUri: String? = null,
  val saveToPublicDownloads: Boolean = true,
  val maxConcurrentDownloads: Int = 2,
  val downloadThreads: Int = 2,
  val wifiOnlyDownloads: Boolean = false,
  val downloadNotifications: Boolean = true,
  val autoRetryDownloads: Boolean = true,
  val downloadMaxRetries: Int = 3,
  val downloadRetryDelaySec: Int = 5,
  val proxyMode: ProxyMode = ProxyMode.NONE,
  val proxyHost: String = "",
  val proxyPort: Int = 8080,
  val proxyUsername: String = "",
  val proxyPassword: String = "",
  val autoStartPromptShown: Boolean = false,
  val manualSyncEnabled: Boolean = false,
  val autoSyncEnabled: Boolean = false,
  val syncOnAppOpen: Boolean = true,
  val syncOnChanges: Boolean = true,
  val syncInterval: SyncInterval = SyncInterval.HOUR_1,
  val syncWifiOnly: Boolean = false,
  val syncPublicFavorites: Boolean = true,
  val syncCustomPassphrase: String = "",
  val lastSyncTimestamp: Long = 0L,
  val lastSyncSummary: String = "",
  val lastSyncError: String = "",
  val appIconVariantId: String = "monochrome",
  val dynamicArtworkColors: Boolean = true,
  val imageCacheLimitMb: Int = 150,
  val httpCacheLimitMb: Int = 32,
  val autoCheckUpdates: Boolean = false,
  val autoUpdateChannel: UpdateChannel = UpdateChannel.STABLE,
  val skippedUpdateTag: String = "",
  val readerHighlightsJson: String = "{}",
  val dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE,
  val preferIpv4: Boolean = true,
  val fastCacheMode: Boolean = true,
  val showNavLabels: Boolean = true
)
