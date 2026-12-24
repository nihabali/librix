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
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.example.domain.model.AppPreferences
import com.example.domain.model.ColorPalettePreset
import com.example.domain.model.ThemeMode

@Composable
fun LibrixTheme(
  preferences: AppPreferences = AppPreferences(),
  content: @Composable () -> Unit
) {
  val systemDark = isSystemInDarkTheme()
  val darkTheme = when (preferences.themeMode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  val pureBlack = darkTheme && preferences.pureBlackDarkMode
  val context = LocalContext.current

  val colorScheme: ColorScheme = remember(
    darkTheme,
    pureBlack,
    preferences.dynamicColor,
    preferences.colorPalette,
    preferences.accentOverrideHex,
    preferences.customSecondaryHex
  ) {
    val isMonochrome = !preferences.dynamicColor &&
      preferences.accentOverrideHex == null &&
      preferences.colorPalette == ColorPalettePreset.MONOCHROME

    val baseScheme: ColorScheme = when {
      isMonochrome -> {
        if (darkTheme) {
          darkColorScheme(
            primary = Color(0xFFFFFFFF),
            onPrimary = Color(0xFF000000),
            primaryContainer = Color(0xFF2B2B2B),
            onPrimaryContainer = Color(0xFFFFFFFF),
            secondary = Color(0xFFD0D0D0),
            onSecondary = Color(0xFF000000),
            secondaryContainer = Color(0xFF262626),
            onSecondaryContainer = Color(0xFFF0F0F0),
            tertiary = Color(0xFFA8A8A8),
            onTertiary = Color(0xFF000000),
            tertiaryContainer = Color(0xFF222222),
            onTertiaryContainer = Color(0xFFE6E6E6),
            background = PureBlack,
            onBackground = Color(0xFFF5F5F5),
            surface = PureBlack,
            onSurface = Color(0xFFF5F5F5),
            surfaceVariant = Color(0xFF141414),
            onSurfaceVariant = Color(0xFFB3B3B3),
            surfaceContainerLowest = PureBlack,
            surfaceContainerLow = Color(0xFF0E0E0E),
            surfaceContainer = Color(0xFF171717),
            surfaceContainerHigh = Color(0xFF222222),
            surfaceContainerHighest = Color(0xFF2E2E2E),
            outline = Color(0xFF525252),
            outlineVariant = Color(0xFF2B2B2B),
            error = Color(0xFFE0E0E0),
            onError = Color(0xFF000000),
            errorContainer = Color(0xFF2B2B2B),
            onErrorContainer = Color(0xFFF5F5F5)
          )
        } else {
          lightColorScheme(
            primary = Color(0xFF111111),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFE3E3E3),
            onPrimaryContainer = Color(0xFF111111),
            secondary = Color(0xFF444444),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFEBEBEB),
            onSecondaryContainer = Color(0xFF1A1A1A),
            tertiary = Color(0xFF666666),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFEEEEEE),
            onTertiaryContainer = Color(0xFF1E1E1E),
            background = Color(0xFFFFFFFF),
            onBackground = Color(0xFF111111),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111111),
            surfaceVariant = Color(0xFFF2F2F2),
            onSurfaceVariant = Color(0xFF525252),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF7F7F7),
            surfaceContainer = Color(0xFFF2F2F2),
            surfaceContainerHigh = Color(0xFFE8E8E8),
            surfaceContainerHighest = Color(0xFFDCDCDC),
            outline = Color(0xFF8C8C8C),
            outlineVariant = Color(0xFFDCDCDC),
            error = Color(0xFF262626),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFE5E5E5),
            onErrorContainer = Color(0xFF111111)
          )
        }
      }
      preferences.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      else -> {
        val basePrimary = Color(preferences.accentOverrideHex ?: preferences.colorPalette.primaryHex)
        val baseSecondary = Color(preferences.customSecondaryHex ?: preferences.colorPalette.secondaryHex)
        val baseTertiary = Color(preferences.colorPalette.tertiaryHex)

        if (darkTheme) {
          val lightenedPrimary = lerp(basePrimary, Color.White, 0.36f)
          val lightenedSecondary = lerp(baseSecondary, Color.White, 0.34f)
          val lightenedTertiary = lerp(baseTertiary, Color.White, 0.34f)
          darkColorScheme(
            primary = lightenedPrimary,
            onPrimary = Color(0xFF0A0F1A),
            primaryContainer = lerp(basePrimary, Color.Black, 0.42f),
            onPrimaryContainer = Color(0xFFEAF0FF),
            secondary = lightenedSecondary,
            onSecondary = Color(0xFF0C121D),
            secondaryContainer = lerp(baseSecondary, Color.Black, 0.48f),
            onSecondaryContainer = Color(0xFFE8EEF7),
            tertiary = lightenedTertiary,
            background = ArchivalPaperDark,
            onBackground = ArchivalOnSurfaceDark,
            surface = ArchivalPaperDark,
            onSurface = ArchivalOnSurfaceDark,
            surfaceVariant = ArchivalSurfaceDark,
            onSurfaceVariant = ArchivalOnSurfaceMutedDark,
            surfaceContainerLowest = Color(0xFF0A0D12),
            surfaceContainerLow = ArchivalSurfaceDark,
            surfaceContainer = ArchivalSurfaceElevatedDark,
            surfaceContainerHigh = Color(0xFF262E3A),
            surfaceContainerHighest = Color(0xFF313B4A),
            outline = ArchivalOutlineDark,
            outlineVariant = Color(0xFF232A35)
          )
        } else {
          lightColorScheme(
            primary = basePrimary,
            onPrimary = Color.White,
            primaryContainer = lerp(basePrimary, Color.White, 0.85f),
            onPrimaryContainer = lerp(basePrimary, Color.Black, 0.45f),
            secondary = baseSecondary,
            onSecondary = Color.White,
            secondaryContainer = lerp(baseSecondary, Color.White, 0.86f),
            onSecondaryContainer = lerp(baseSecondary, Color.Black, 0.45f),
            tertiary = baseTertiary,
            background = ArchivalPaperLight,
            onBackground = ArchivalOnSurfaceLight,
            surface = ArchivalPaperLight,
            onSurface = ArchivalOnSurfaceLight,
            surfaceVariant = ArchivalSurfaceLight,
            onSurfaceVariant = ArchivalOnSurfaceMutedLight,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFFFFFFF),
            surfaceContainer = ArchivalSurfaceLight,
            surfaceContainerHigh = Color(0xFFE5E8F0),
            surfaceContainerHighest = Color(0xFFDCE0EA),
            outline = ArchivalOutlineLight,
            outlineVariant = Color(0xFFE2E6F0)
          )
        }
      }
    }

    if (pureBlack) {
      baseScheme.copy(
        background = PureBlack,
        surface = PureBlack,
        surfaceContainerLowest = PureBlack,
        surfaceContainerLow = PureBlackSurfaceLow,
        surfaceContainer = PureBlackSurface,
        surfaceContainerHigh = PureBlackSurfaceHigh,
        surfaceContainerHighest = PureBlackSurfaceHighest,
        surfaceVariant = PureBlackSurface,
        outlineVariant = Color(0xFF222222)
      )
    } else {
      baseScheme
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = buildLibrixTypography(preferences.uiTextScale),
    content = content
  )
}
