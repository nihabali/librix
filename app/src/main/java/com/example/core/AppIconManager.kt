package com.example.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.R

enum class AppIconVariant(
  val id: String,
  val displayName: String,
  val subtitle: String,
  val aliasClassName: String,
  val drawableRes: Int
) {
  INDIGO(
    id = "indigo",
    displayName = "Indigo Original",
    subtitle = "Classic Indigo & Gold",
    aliasClassName = "com.example.LauncherIndigo",
    drawableRes = R.drawable.ic_librix_preview_indigo
  ),
  EMERALD(
    id = "emerald",
    displayName = "Emerald",
    subtitle = "Deep Teal & Gold",
    aliasClassName = "com.example.LauncherEmerald",
    drawableRes = R.drawable.ic_librix_preview_emerald
  ),
  CRIMSON(
    id = "crimson",
    displayName = "Crimson",
    subtitle = "Ruby Red & Warm Gold",
    aliasClassName = "com.example.LauncherCrimson",
    drawableRes = R.drawable.ic_librix_preview_crimson
  ),
  PURPLE(
    id = "purple",
    displayName = "Purple",
    subtitle = "Royal Violet & Gold",
    aliasClassName = "com.example.LauncherPurple",
    drawableRes = R.drawable.ic_librix_preview_purple
  ),
  ORANGE(
    id = "orange",
    displayName = "Orange",
    subtitle = "Amber & Obsidian",
    aliasClassName = "com.example.LauncherOrange",
    drawableRes = R.drawable.ic_librix_preview_orange
  ),
  SKY_BLUE(
    id = "sky_blue",
    displayName = "Sky Blue",
    subtitle = "Cerulean & Sun Gold",
    aliasClassName = "com.example.LauncherSkyBlue",
    drawableRes = R.drawable.ic_librix_preview_sky_blue
  ),
  MIDNIGHT(
    id = "midnight",
    displayName = "Midnight",
    subtitle = "Deep Slate & Gold",
    aliasClassName = "com.example.LauncherMidnight",
    drawableRes = R.drawable.ic_librix_preview_midnight
  ),
  LIGHT(
    id = "light",
    displayName = "Light",
    subtitle = "Soft Mist & Indigo",
    aliasClassName = "com.example.LauncherLight",
    drawableRes = R.drawable.ic_librix_preview_light
  ),
  MONOCHROME(
    id = "monochrome",
    displayName = "Monochrome",
    subtitle = "Pure Black & Silver",
    aliasClassName = "com.example.LauncherMonochrome",
    drawableRes = R.drawable.ic_librix_preview_monochrome
  );

  companion object {
    fun fromId(id: String): AppIconVariant =
      entries.firstOrNull { it.id == id } ?: INDIGO
  }
}

object AppIconManager {
  fun applyIconVariant(context: Context, variant: AppIconVariant) {
    val pm = context.packageManager
    val packageName = context.packageName
    AppIconVariant.entries.forEach { candidate ->
      val component = ComponentName(packageName, candidate.aliasClassName)
      val state = if (candidate == variant) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
      } else {
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
      }
      runCatching {
        pm.setComponentEnabledSetting(
          component,
          state,
          PackageManager.DONT_KILL_APP
        )
      }
    }
  }
}
