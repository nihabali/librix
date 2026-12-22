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
  MONOCHROME(
    id = "monochrome",
    displayName = "Archive Black",
    subtitle = "Classic White on Black",
    aliasClassName = "com.example.LauncherMonochrome",
    drawableRes = R.drawable.ic_librix_preview_monochrome
  ),
  MONOCHROME_WHITE(
    id = "monochrome_white",
    displayName = "Archive White",
    subtitle = "Classic Black on White",
    aliasClassName = "com.example.LauncherMonochromeWhite",
    drawableRes = R.drawable.ic_librix_preview_monochrome_white
  ),
  ORIGINAL_GRAY(
    id = "original_gray",
    displayName = "Original Gray",
    subtitle = "Slate Gray & Charcoal",
    aliasClassName = "com.example.LauncherOriginalGray",
    drawableRes = R.drawable.ic_librix_preview_original_gray
  ),
  INDIGO(
    id = "indigo",
    displayName = "Indigo",
    subtitle = "Indigo & White",
    aliasClassName = "com.example.LauncherIndigo",
    drawableRes = R.drawable.ic_librix_preview_indigo
  ),
  EMERALD(
    id = "emerald",
    displayName = "Emerald",
    subtitle = "Deep Teal & White",
    aliasClassName = "com.example.LauncherEmerald",
    drawableRes = R.drawable.ic_librix_preview_emerald
  ),
  CRIMSON(
    id = "crimson",
    displayName = "Crimson",
    subtitle = "Ruby Red & White",
    aliasClassName = "com.example.LauncherCrimson",
    drawableRes = R.drawable.ic_librix_preview_crimson
  ),
  PURPLE(
    id = "purple",
    displayName = "Purple",
    subtitle = "Royal Violet & White",
    aliasClassName = "com.example.LauncherPurple",
    drawableRes = R.drawable.ic_librix_preview_purple
  ),
  ORANGE(
    id = "orange",
    displayName = "Orange",
    subtitle = "Warm Orange & White",
    aliasClassName = "com.example.LauncherOrange",
    drawableRes = R.drawable.ic_librix_preview_orange
  ),
  SKY_BLUE(
    id = "sky_blue",
    displayName = "Sky Blue",
    subtitle = "Cerulean & White",
    aliasClassName = "com.example.LauncherSkyBlue",
    drawableRes = R.drawable.ic_librix_preview_sky_blue
  ),
  MIDNIGHT(
    id = "midnight",
    displayName = "Midnight",
    subtitle = "Deep Slate & Amber",
    aliasClassName = "com.example.LauncherMidnight",
    drawableRes = R.drawable.ic_librix_preview_midnight
  ),
  LIGHT(
    id = "light",
    displayName = "Light",
    subtitle = "Soft Mist & Indigo",
    aliasClassName = "com.example.LauncherLight",
    drawableRes = R.drawable.ic_librix_preview_light
  );

  companion object {
    fun fromId(id: String): AppIconVariant =
      entries.firstOrNull { it.id == id } ?: MONOCHROME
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
