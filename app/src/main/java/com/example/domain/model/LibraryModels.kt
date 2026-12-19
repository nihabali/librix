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
  ARCHIVAL_NAVY("archival_navy", "Archival Navy", 0xFF1E3A5F, 0xFF9E6B24, 0xFF2E6F5E),
  WARM_PARCHMENT("warm_parchment", "Warm Folio", 0xFF6B4423, 0xFF8C5E35, 0xFF3E6B52),
  MIDNIGHT_GOLD("midnight_gold", "Obsidian Gold", 0xFF273447, 0xFFB8862D, 0xFF4A6B82),
  BOTANICAL_SAGE("botanical_sage", "Botanical Sage", 0xFF244D42, 0xFF8A6D3B, 0xFF3A5A78),
  CRIMSON_CODEX("crimson_codex", "Crimson Codex", 0xFF6E2630, 0xFF9B7132, 0xFF2B4C65),
  MONOCHROME("monochrome", "Monochrome", 0xFF141414, 0xFF525252, 0xFF737373);

  companion object {
    fun fromId(id: String): ColorPalettePreset =
      entries.firstOrNull { it.id == id } ?: ARCHIVAL_NAVY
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
  val monochromeMode: Boolean = false,
  val colorPalette: ColorPalettePreset = ColorPalettePreset.ARCHIVAL_NAVY,
  val accentOverrideHex: Long? = null,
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
