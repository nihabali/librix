package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.example.domain.model.AppPreferences
import com.example.domain.model.ThemeMode

@Composable
fun LibrixTheme(
  preferences: AppPreferences = AppPreferences(),
  content: @Composable () -> Unit
) {
  val darkTheme = when (preferences.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }

  val colorScheme: ColorScheme = if (
    preferences.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  ) {
    val context = LocalContext.current
    if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
  } else {
    val basePrimary = Color(preferences.accentOverrideHex ?: preferences.colorPalette.primaryHex)
    val baseSecondary = Color(preferences.colorPalette.secondaryHex)
    val baseTertiary = Color(preferences.colorPalette.tertiaryHex)

    if (darkTheme) {
      val lightenedPrimary = lerp(basePrimary, Color.White, 0.42f)
      val lightenedSecondary = lerp(baseSecondary, Color.White, 0.38f)
      val lightenedTertiary = lerp(baseTertiary, Color.White, 0.38f)
      darkColorScheme(
        primary = lightenedPrimary,
        onPrimary = Color(0xFF0E141C),
        primaryContainer = lerp(basePrimary, Color.Black, 0.35f),
        onPrimaryContainer = Color(0xFFEAF0F7),
        secondary = lightenedSecondary,
        onSecondary = Color(0xFF1A140B),
        secondaryContainer = lerp(baseSecondary, Color.Black, 0.45f),
        onSecondaryContainer = Color(0xFFF9EBD2),
        tertiary = lightenedTertiary,
        background = ArchivalPaperDark,
        onBackground = ArchivalOnSurfaceDark,
        surface = ArchivalPaperDark,
        onSurface = ArchivalOnSurfaceDark,
        surfaceVariant = ArchivalSurfaceDark,
        onSurfaceVariant = ArchivalOnSurfaceMutedDark,
        surfaceContainerLowest = Color(0xFF0C0F12),
        surfaceContainerLow = ArchivalSurfaceDark,
        surfaceContainer = ArchivalSurfaceElevatedDark,
        surfaceContainerHigh = Color(0xFF282E38),
        outline = ArchivalOutlineDark,
        outlineVariant = Color(0xFF252A33)
      )
    } else {
      lightColorScheme(
        primary = basePrimary,
        onPrimary = Color.White,
        primaryContainer = lerp(basePrimary, Color.White, 0.82f),
        onPrimaryContainer = lerp(basePrimary, Color.Black, 0.45f),
        secondary = baseSecondary,
        onSecondary = Color.White,
        secondaryContainer = lerp(baseSecondary, Color.White, 0.82f),
        onSecondaryContainer = lerp(baseSecondary, Color.Black, 0.45f),
        tertiary = baseTertiary,
        background = ArchivalPaperLight,
        onBackground = ArchivalOnSurfaceLight,
        surface = ArchivalPaperLight,
        onSurface = ArchivalOnSurfaceLight,
        surfaceVariant = ArchivalSurfaceLight,
        onSurfaceVariant = ArchivalOnSurfaceMutedLight,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF6F3EC),
        surfaceContainer = ArchivalSurfaceLight,
        surfaceContainerHigh = Color(0xFFECE6DA),
        outline = ArchivalOutlineLight,
        outlineVariant = Color(0xFFE7E2D8)
      )
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = buildLibrixTypography(preferences.uiTextScale),
    content = content
  )
}
