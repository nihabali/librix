package com.example.domain.model

enum class ThemeMode(val id: String, val label: String) {
  SYSTEM("system", "System Default"),
  LIGHT("light", "Light"),
  DARK("dark", "Dark");

  companion object {
    fun fromId(id: String): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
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

data class AppPreferences(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val dynamicColor: Boolean = false,
  val pureBlackDarkMode: Boolean = false,
  val monochromeMode: Boolean = false,
  val colorPalette: ColorPalettePreset = ColorPalettePreset.INDIGO,
  val accentOverrideHex: Long? = null,
  val customSecondaryHex: Long? = null,
  val forceHighRefreshRate: Boolean = false,
  val viewMode: ViewMode = ViewMode.STANDARD_CARD,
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
  val defaultPlaybackSpeed: Float = 1.0f,
  val autoResumeMedia: Boolean = true,
  val defaultSleepTimerMinutes: Int = 30,
  val downloadTreeUri: String? = null,
  val maxConcurrentDownloads: Int = 2,
  val wifiOnlyDownloads: Boolean = false,
  val downloadNotifications: Boolean = true,
  val autoRetryDownloads: Boolean = true,
  val manualSyncEnabled: Boolean = false,
  val lastSyncTimestamp: Long = 0L,
  val appIconVariantId: String = "indigo"
)
