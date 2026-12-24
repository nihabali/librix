package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.core.AppIconVariant
import com.example.core.AppUpdateChecker
import com.example.core.BackgroundPermissionsHelper
import com.example.core.ExternalLinksConfig
import com.example.domain.model.AppPreferences
import com.example.domain.model.ColorPalettePreset
import com.example.domain.model.DnsProvider
import com.example.domain.model.ProxyMode
import com.example.domain.model.ReadingFontFamily
import com.example.domain.model.ThemeMode
import com.example.domain.model.UpdateChannel
import com.example.domain.model.ViewMode
import com.example.ui.theme.AccentColorOptions
import com.example.ui.viewmodel.ProxyTestState
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.StorageStats

@Composable
internal fun AppearanceSettingsContent(
  prefs: AppPreferences,
  viewModel: SettingsViewModel,
  onOpenCustomPalette: () -> Unit
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      SettingsSectionCard(title = "Theme & Colors") {
        Text("Theme Mode", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(ThemeMode.entries, key = { it.id }, contentType = { "theme_chip" }) { mode ->
            FilterChip(
              selected = prefs.themeMode == mode,
              onClick = { viewModel.setThemeMode(mode) },
              shape = CircleShape,
              label = { Text(mode.label, maxLines = 1, softWrap = false) }
            )
          }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          SettingSwitchRow(
            title = "Dynamic Color (Material You)",
            subtitle = "Use wallpaper-derived colors",
            checked = prefs.dynamicColor,
            onCheckedChange = { viewModel.setDynamicColor(it) }
          )
        }
        SettingSwitchRow(
          title = "Pure Black Dark Mode",
          subtitle = "True #000000 AMOLED backgrounds",
          checked = prefs.pureBlackDarkMode,
          onCheckedChange = { viewModel.setPureBlackDarkMode(it) }
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Color Palette", style = MaterialTheme.typography.labelLarge)
          TextButton(
            onClick = onOpenCustomPalette,
            modifier = Modifier.testTag("custom_palette_btn")
          ) {
            Icon(Icons.Default.ColorLens, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Custom", maxLines = 1, softWrap = false)
          }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(ColorPalettePreset.entries, key = { it.id }, contentType = { "palette_chip" }) { preset ->
            val isSelected = if (preset == ColorPalettePreset.MONOCHROME) {
              prefs.monochromeMode || (!prefs.dynamicColor && prefs.colorPalette == preset && prefs.accentOverrideHex == null)
            } else {
              !prefs.dynamicColor && !prefs.monochromeMode && prefs.colorPalette == preset && prefs.accentOverrideHex == null
            }
            FilterChip(
              selected = isSelected,
              onClick = { viewModel.setColorPalette(preset) },
              shape = CircleShape,
              leadingIcon = {
                Box(
                  modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(preset.primaryHex))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
                )
              },
              label = { Text(preset.label, maxLines = 1, softWrap = false) }
            )
          }
        }
        Text("Quick Swatches", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(AccentColorOptions, key = { it }, contentType = { "accent_swatch" }) { hex ->
            val selected = !prefs.monochromeMode && !prefs.dynamicColor && prefs.accentOverrideHex == hex
            Box(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(hex))
                .border(
                  width = if (selected) 3.dp else 1.dp,
                  color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                  shape = CircleShape
                )
                .clickable {
                  viewModel.setDynamicColor(false)
                  viewModel.setAccentOverride(hex)
                },
              contentAlignment = Alignment.Center
            ) {
              if (selected) {
                Icon(Icons.Default.Check, contentDescription = "Selected swatch", tint = Color.White, modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }
    }

    item {
      SettingsSectionCard(title = "Navigation & Layout") {
        SettingSwitchRow(
          title = "Show Bottom Bar Labels",
          subtitle = "Turn off for a sleek icon-only floating pill bar",
          checked = prefs.showNavLabels,
          onCheckedChange = { viewModel.setShowNavLabels(it) },
          switchTestTag = "show_nav_labels_switch"
        )
        HorizontalDivider()
        Text("Default View Mode", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ViewMode.displayEntries.forEach { mode ->
            val selected = if (mode == ViewMode.GRID) prefs.viewMode.isGrid else !prefs.viewMode.isGrid
            FilterChip(
              selected = selected,
              onClick = { viewModel.setViewMode(mode) },
              shape = CircleShape,
              label = { Text(mode.label, maxLines = 1, softWrap = false) }
            )
          }
        }
        Text("Card Corner Radius: ${prefs.cardCornerRadiusDp} dp", style = MaterialTheme.typography.labelLarge)
        Slider(
          value = prefs.cardCornerRadiusDp.toFloat(),
          onValueChange = { viewModel.setCardCornerRadius(it.toInt()) },
          valueRange = 4f..24f
        )
        Text("Item Spacing: ${prefs.itemSpacingDp} dp", style = MaterialTheme.typography.labelLarge)
        Slider(
          value = prefs.itemSpacingDp.toFloat(),
          onValueChange = { viewModel.setItemSpacing(it.toInt()) },
          valueRange = 6f..20f
        )
        Text("Grid Columns: ${prefs.gridColumns}", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(listOf(2, 3, 4), key = { it }, contentType = { "grid_col_chip" }) { cols ->
            FilterChip(
              selected = prefs.gridColumns == cols,
              onClick = { viewModel.setGridColumns(cols) },
              shape = CircleShape,
              label = { Text("$cols Cols", maxLines = 1, softWrap = false) }
            )
          }
        }
        SettingSwitchRow(
          title = "Compact Card Density",
          checked = prefs.cardDensityCompact,
          onCheckedChange = { viewModel.setCardDensityCompact(it) }
        )
        SettingSwitchRow(
          title = "Large Thumbnails",
          checked = prefs.largeThumbnails,
          onCheckedChange = { viewModel.setLargeThumbnails(it) }
        )
      }
    }

    item {
      SettingsSectionCard(title = "App Launcher Icon (${AppIconVariant.entries.size})") {
        Text(
          text = "Tap any icon style to update your home screen icon. Switching may briefly close the app on some launchers.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        val iconRows = remember { AppIconVariant.entries.chunked(3) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          iconRows.forEach { rowVariants ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              rowVariants.forEach { variant ->
                val isSelected = prefs.appIconVariantId == variant.id
                val isLightIcon = variant == AppIconVariant.MONOCHROME_WHITE || variant == AppIconVariant.LIGHT
                Surface(
                  onClick = { viewModel.selectAppIcon(variant) },
                  shape = RoundedCornerShape(16.dp),
                  color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                  } else {
                    MaterialTheme.colorScheme.surfaceContainer
                  },
                  border = if (isSelected) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                  } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                  },
                  modifier = Modifier
                    .weight(1f)
                    .testTag("icon_variant_${variant.id}")
                ) {
                  Box(modifier = Modifier.fillMaxWidth()) {
                    if (isSelected) {
                      Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                          .align(Alignment.TopEnd)
                          .padding(6.dp)
                          .size(18.dp)
                      ) {
                        Box(contentAlignment = Alignment.Center) {
                          Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(12.dp)
                          )
                        }
                      }
                    }
                    Column(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                      horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                      Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = if (isLightIcon) {
                          BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        } else null,
                        modifier = Modifier.size(48.dp)
                      ) {
                        Image(
                          painter = painterResource(variant.drawableRes),
                          contentDescription = variant.displayName,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.fillMaxSize()
                        )
                      }
                      Spacer(Modifier.height(8.dp))
                      Text(
                        text = variant.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }
                }
              }
              repeat(3 - rowVariants.size) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun NetworkSettingsContent(
  prefs: AppPreferences,
  proxyTestState: ProxyTestState,
  viewModel: SettingsViewModel
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      SettingsSectionCard(title = "Smart DNS (DNS-over-HTTPS)") {
        Text(
          "Bypasses slow ISP DNS so Internet Archive responds quickly without needing a VPN.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(DnsProvider.entries, key = { it.id }, contentType = { "dns_chip" }) { provider ->
            FilterChip(
              selected = prefs.dnsProvider == provider,
              onClick = { viewModel.setDnsProvider(provider) },
              shape = CircleShape,
              label = { Text(provider.label, maxLines = 1, softWrap = false) },
              modifier = Modifier.testTag("dns_chip_${provider.id}")
            )
          }
        }
        Text(
          text = "Active: ${prefs.dnsProvider.label} (${prefs.dnsProvider.subtitle}) • Auto-falls back to System DNS if blocked.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SettingSwitchRow(
          title = "Prefer IPv4 Connections",
          subtitle = "Avoids multi-second stalls on broken IPv6 routes",
          checked = prefs.preferIpv4,
          onCheckedChange = { viewModel.setPreferIpv4(it) },
          switchTestTag = "prefer_ipv4_switch"
        )
        SettingSwitchRow(
          title = "Fast Response & Disk Cache",
          subtitle = "Reuses saved feeds & metadata across restarts",
          checked = prefs.fastCacheMode,
          onCheckedChange = { viewModel.setFastCacheMode(it) },
          switchTestTag = "fast_cache_mode_switch"
        )
      }
    }

    item {
      SettingsProxyCard(
        prefs = prefs,
        proxyTestState = proxyTestState,
        onSaveAndTest = { mode, host, port, user, pass ->
          viewModel.saveProxySettings(mode, host, port, user, pass)
        },
        onTestSaved = { viewModel.testSavedProxyConnection() },
        onDisableProxy = { viewModel.saveProxySettings(ProxyMode.NONE, "", "8080", "", "") }
      )
    }
  }
}

@Composable
internal fun DownloadsStorageSettingsContent(
  prefs: AppPreferences,
  stats: StorageStats,
  viewModel: SettingsViewModel,
  onPickFolder: () -> Unit,
  onRequestNotifPermission: () -> Unit,
  onOpenDownloads: () -> Unit
) {
  val context = LocalContext.current
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      SettingsSectionCard(title = "Downloads") {
        SettingSwitchRow(
          title = "Save to Public Downloads",
          subtitle = "Export files to Downloads/Librix/<Category>",
          checked = prefs.saveToPublicDownloads,
          onCheckedChange = { viewModel.setSaveToPublicDownloads(it) }
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Custom Download Folder", style = MaterialTheme.typography.titleSmall)
            Text(
              prefs.downloadTreeUri ?: if (prefs.saveToPublicDownloads) "Downloads/Librix/ (Default)" else "App Storage",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
          Spacer(Modifier.width(8.dp))
          OutlinedButton(onClick = onPickFolder) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Choose", maxLines = 1, softWrap = false)
          }
        }
        if (prefs.downloadTreeUri != null) {
          TextButton(onClick = { viewModel.setDownloadTreeUri(null) }) {
            Text("Use Default Folder")
          }
        }
        HorizontalDivider()
        Text("Concurrent Downloads: ${prefs.maxConcurrentDownloads}", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(listOf(1, 2, 3, 4, 5), key = { it }, contentType = { "concurrency_chip" }) { c ->
            FilterChip(
              selected = prefs.maxConcurrentDownloads == c,
              onClick = { viewModel.setMaxConcurrentDownloads(c) },
              shape = CircleShape,
              label = { Text("$c", maxLines = 1, softWrap = false) }
            )
          }
        }
        Text("Threads per Download: ${prefs.downloadThreads}", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(listOf(1, 2, 3, 4), key = { it }, contentType = { "thread_chip" }) { t ->
            FilterChip(
              selected = prefs.downloadThreads == t,
              onClick = { viewModel.setDownloadThreads(t) },
              shape = CircleShape,
              label = { Text("${t}x", maxLines = 1, softWrap = false) }
            )
          }
        }
        SettingSwitchRow(
          title = "Auto Retry Failed Downloads",
          checked = prefs.autoRetryDownloads,
          onCheckedChange = { viewModel.setAutoRetryDownloads(it) }
        )
        if (prefs.autoRetryDownloads) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(1, 2, 3, 5), key = { it }, contentType = { "retry_count_chip" }) { r ->
              FilterChip(
                selected = prefs.downloadMaxRetries == r,
                onClick = { viewModel.setDownloadMaxRetries(r) },
                shape = CircleShape,
                label = { Text("$r tries", maxLines = 1, softWrap = false) }
              )
            }
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(5, 10, 30, 60), key = { it }, contentType = { "retry_delay_chip" }) { sec ->
              FilterChip(
                selected = prefs.downloadRetryDelaySec == sec,
                onClick = { viewModel.setDownloadRetryDelaySec(sec) },
                shape = CircleShape,
                label = { Text("${sec}s delay", maxLines = 1, softWrap = false) }
              )
            }
          }
        }
        SettingSwitchRow(
          title = "Wi-Fi Only Downloads",
          checked = prefs.wifiOnlyDownloads,
          onCheckedChange = { viewModel.setWifiOnlyDownloads(it) }
        )
        SettingSwitchRow(
          title = "Download Notifications",
          subtitle = "Progress bar with Pause, Resume & Cancel",
          checked = prefs.downloadNotifications,
          onCheckedChange = { enabled ->
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
              ) == PackageManager.PERMISSION_GRANTED
              if (!granted) onRequestNotifPermission() else viewModel.setDownloadNotifications(true)
            } else {
              viewModel.setDownloadNotifications(enabled)
            }
          }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { BackgroundPermissionsHelper.openBatteryOptimizationRequest(context) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Background", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = { BackgroundPermissionsHelper.openAutoStartSettings(context) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Auto-Start", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        OutlinedButton(onClick = onOpenDownloads, modifier = Modifier.fillMaxWidth()) {
          Text("Open Download Manager")
        }
      }
    }

    item {
      SettingsSectionCard(title = "Cache Limits") {
        Text(
          "Thumbnails: ${viewModel.formatBytes(stats.imageCacheBytes)} / ${prefs.imageCacheLimitMb} MB • HTTP: ${viewModel.formatBytes(stats.httpCacheBytes)} / ${prefs.httpCacheLimitMb} MB",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
          "Offline Downloads: ${viewModel.formatBytes(stats.offlineDownloadsBytes)} • DB: ${viewModel.formatBytes(stats.databaseBytes)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("Thumbnail Cache Limit", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(listOf(50, 100, 150, 250, 500), key = { it }, contentType = { "image_cache_chip" }) { mb ->
            FilterChip(
              selected = prefs.imageCacheLimitMb == mb,
              onClick = { viewModel.setImageCacheLimitMb(mb) },
              shape = CircleShape,
              label = { Text("${mb} MB", maxLines = 1, softWrap = false) }
            )
          }
        }
        Text("HTTP / Feed Cache Limit", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(listOf(16, 32, 64, 128), key = { it }, contentType = { "http_cache_chip" }) { mb ->
            FilterChip(
              selected = prefs.httpCacheLimitMb == mb,
              onClick = { viewModel.setHttpCacheLimitMb(mb) },
              shape = CircleShape,
              label = { Text("${mb} MB", maxLines = 1, softWrap = false) }
            )
          }
        }
        OutlinedButton(
          onClick = { viewModel.clearCache() },
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("clear_all_caches_btn")
        ) {
          Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Clear All Caches", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@Composable
internal fun PerformanceSettingsContent(
  prefs: AppPreferences,
  stats: StorageStats,
  viewModel: SettingsViewModel,
  onOpenStorage: () -> Unit
) {
  var showResetConfirm by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      SettingsSectionCard(title = "Display Performance") {
        SettingSwitchRow(
          title = "Force High Refresh Rate",
          subtitle = "Use device's highest screen refresh rate (90/120 Hz)",
          checked = prefs.forceHighRefreshRate,
          onCheckedChange = { viewModel.setForceHighRefreshRate(it) },
          switchTestTag = "force_high_refresh_switch"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        SettingSwitchRow(
          title = "Keep Screen Awake in Reader",
          subtitle = "Prevent display sleep while reading PDF or EPUB books",
          checked = prefs.keepScreenAwakeInReader,
          onCheckedChange = { viewModel.setKeepScreenAwakeInReader(it) },
          switchTestTag = "keep_screen_awake_reader_switch"
        )
      }
    }

    item {
      SettingsSectionCard(title = "Caching & Speed") {
        SettingSwitchRow(
          title = "Fast Response & Disk Cache",
          subtitle = "Reuse saved feeds and metadata for instant browsing",
          checked = prefs.fastCacheMode,
          onCheckedChange = { viewModel.setFastCacheMode(it) },
          switchTestTag = "perf_fast_cache_switch"
        )
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Storage,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Current Cache Footprint",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
              )
              Text(
                text = "${viewModel.formatBytes(stats.cacheBytes)} total • Thumbnails ${prefs.imageCacheLimitMb} MB • HTTP ${prefs.httpCacheLimitMb} MB",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
        OutlinedButton(
          onClick = onOpenStorage,
          modifier = Modifier.fillMaxWidth()
        ) {
          Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Manage Cache Limits & Storage")
        }
      }
    }

    item {
      SettingsSectionCard(title = "Reset") {
        Text(
          text = "Restore all app preferences to defaults without deleting your downloads, favorites, collections, or Archive.org sign-in.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
          onClick = { showResetConfirm = true },
          colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("reset_settings_defaults_btn")
        ) {
          Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Reset Settings to Defaults")
        }
      }
    }

    item { Spacer(Modifier.height(10.dp)) }
  }

  if (showResetConfirm) {
    AlertDialog(
      onDismissRequest = { showResetConfirm = false },
      icon = {
        Icon(
          imageVector = Icons.Default.RestartAlt,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error
        )
      },
      title = { Text("Reset settings?") },
      text = {
        Text(
          "This restores Theme, Player, Search, Reader, Network/Proxy, Download, and Update preferences to their defaults.\n\nYour offline downloads, favorites, collections, bookmarks, and account login will NOT be deleted."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showResetConfirm = false
            viewModel.resetSettingsToDefaults()
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
          ),
          modifier = Modifier.testTag("confirm_reset_settings_btn")
        ) {
          Text("Reset")
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetConfirm = false }) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
internal fun UpdatesSettingsContent(
  prefs: AppPreferences,
  isCheckingStable: Boolean,
  isCheckingBeta: Boolean,
  viewModel: SettingsViewModel,
  onCheckStableNow: () -> Unit,
  onCheckBetaNow: () -> Unit
) {
  val context = LocalContext.current
  val buildLabel = remember {
    BuildConfig.BUILD_TYPE.replaceFirstChar { it.uppercaseChar() }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Default.SystemUpdate,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(24.dp)
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Installed Version",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = "Librix v${BuildConfig.VERSION_NAME}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold
            )
          }
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer
          ) {
            Text(
              text = buildLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
          }
        }
      }
    }

    item {
      SettingsSectionCard(title = "Automatic Checks") {
        SettingSwitchRow(
          title = "Auto-Check on App Launch",
          subtitle = "Check GitHub Releases & notify when a newer build is available",
          checked = prefs.autoCheckUpdates,
          onCheckedChange = { enabled ->
            viewModel.setAutoCheckUpdates(enabled)
            if (enabled && !AppUpdateChecker.canRequestInstalls(context)) {
              AppUpdateChecker.openInstallPermissionSettings(context)
            }
          },
          switchTestTag = "auto_check_updates_switch"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Auto-Check Channel",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UpdateChannel.entries.forEach { channel ->
              FilterChip(
                selected = prefs.autoUpdateChannel == channel,
                onClick = { viewModel.setAutoUpdateChannel(channel) },
                shape = CircleShape,
                leadingIcon = {
                  Icon(
                    imageVector = if (channel == UpdateChannel.STABLE) Icons.Default.Verified else Icons.Default.Science,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                  )
                },
                label = { Text(channel.label, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("auto_update_channel_${channel.id}")
              )
            }
          }
          Text(
            text = if (prefs.autoUpdateChannel == UpdateChannel.STABLE) {
              "Recommended. Checks official stable releases only."
            } else {
              "Checks the latest pre-release beta builds with early features."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }

    item {
      SettingsSectionCard(title = "Manual Update Checks") {
        UpdateCheckActionCard(
          title = "Check Stable Updates",
          subtitle = "Official verified releases (releases/latest)",
          icon = Icons.Default.NewReleases,
          badgeText = "Stable",
          badgeContainer = MaterialTheme.colorScheme.primaryContainer,
          badgeContent = MaterialTheme.colorScheme.onPrimaryContainer,
          isChecking = isCheckingStable,
          enabled = !isCheckingStable && !isCheckingBeta,
          onClick = onCheckStableNow,
          buttonTestTag = "check_stable_updates_btn"
        )
        UpdateCheckActionCard(
          title = "Check Beta Updates",
          subtitle = "Newest pre-release build (prerelease == true)",
          icon = Icons.Default.Science,
          badgeText = "Beta",
          badgeContainer = MaterialTheme.colorScheme.tertiaryContainer,
          badgeContent = MaterialTheme.colorScheme.onTertiaryContainer,
          isChecking = isCheckingBeta,
          enabled = !isCheckingStable && !isCheckingBeta,
          onClick = onCheckBetaNow,
          buttonTestTag = "check_beta_updates_btn"
        )
      }
    }
  }
}

@Composable
private fun UpdateCheckActionCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  badgeText: String,
  badgeContainer: Color,
  badgeContent: Color,
  isChecking: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  buttonTestTag: String
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(badgeContainer),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = badgeContent,
            modifier = Modifier.size(20.dp)
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Surface(shape = CircleShape, color = badgeContainer) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = badgeContent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }
      OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
          .fillMaxWidth()
          .testTag(buttonTestTag)
      ) {
        if (isChecking) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp)
          )
          Spacer(Modifier.width(8.dp))
          Text("Checking $badgeText…", maxLines = 1, softWrap = false)
        } else {
          Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(title, maxLines = 1, softWrap = false)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutLibrixSettingsContent(
  appIconVariantId: String,
  updateChannelLabel: String = "Stable",
  onOpenExternalUrl: (String) -> Unit,
  onVersionInfoCopied: () -> Unit = {}
) {
  val context = LocalContext.current
  val iconVariant = remember(appIconVariantId) { AppIconVariant.fromId(appIconVariantId) }
  val primary = MaterialTheme.colorScheme.primary
  val heroBrush = remember(primary) {
    Brush.verticalGradient(
      colors = listOf(
        primary.copy(alpha = 0.20f),
        primary.copy(alpha = 0.05f),
        Color.Transparent
      )
    )
  }
  val initials = remember {
    ExternalLinksConfig.DEVELOPER_NAME
      .split(" ")
      .filter { it.isNotBlank() }
      .take(2)
      .joinToString("") { it.first().uppercaseChar().toString() }
      .ifBlank { "LA" }
  }
  val buildVariant = remember {
    BuildConfig.BUILD_TYPE.replaceFirstChar { it.uppercaseChar() }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Hero brand card
    item {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(heroBrush)
            .padding(horizontal = 20.dp, vertical = 26.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          val isLightAboutIcon = iconVariant == AppIconVariant.MONOCHROME_WHITE || iconVariant == AppIconVariant.LIGHT
          Surface(
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 8.dp,
            border = if (isLightAboutIcon) {
              BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            } else null,
            modifier = Modifier.size(76.dp)
          ) {
            Image(
              painter = painterResource(iconVariant.drawableRes),
              contentDescription = "Librix icon",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          }
          Text(
            text = "Librix",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
          )
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
          ) {
            Text(
              text = "v${BuildConfig.VERSION_NAME} • $updateChannelLabel",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
          }
          Text(
            text = "A fast, privacy-first Internet Archive client built for effortless reading, listening, watching, and archiving.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp)
          ) {
            listOf("Zero Ads", "Zero Tracking", "Offline-First", "GPL-3.0").forEach { label ->
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                  )
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium
                  )
                }
              }
            }
          }
        }
      }
    }

    // Developer & Support card
    item {
      SettingsSectionCard(title = "Developer & Support") {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.padding(bottom = 4.dp)
        ) {
          Box(
            modifier = Modifier
              .size(46.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = initials,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = ExternalLinksConfig.DEVELOPER_NAME,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = "Creator & Maintainer • Open Source",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          AboutTonalTile(
            label = "GitHub",
            icon = Icons.Default.Person,
            onClick = { onOpenExternalUrl(ExternalLinksConfig.GITHUB_PROFILE_URL) },
            modifier = Modifier.weight(1f)
          )
          AboutTonalTile(
            label = "Source Code",
            icon = Icons.Default.Code,
            onClick = { onOpenExternalUrl(ExternalLinksConfig.GITHUB_SOURCE_URL) },
            modifier = Modifier.weight(1f)
          )
          AboutTonalTile(
            label = "Buy Coffee",
            icon = Icons.Default.Coffee,
            onClick = { onOpenExternalUrl(ExternalLinksConfig.BUY_ME_A_COFFEE_URL) },
            modifier = Modifier.weight(1f)
          )
        }
      }
    }

    // Compact App Info card
    item {
      SettingsSectionCard(title = "App Info") {
        AboutInfoRow(label = "Package ID", value = BuildConfig.APPLICATION_ID)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        AboutInfoRow(label = "Build Variant", value = buildVariant)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        AboutInfoRow(label = "Android SDK", value = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        Spacer(Modifier.height(4.dp))
        Button(
          onClick = {
            val summary = buildString {
              append("Librix v${BuildConfig.VERSION_NAME} ($buildVariant, $updateChannelLabel)")
              append("\nPackage: ${BuildConfig.APPLICATION_ID}")
              append("\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            }
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Librix Version Info", summary))
            onVersionInfoCopied()
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("about_copy_version_btn")
        ) {
          Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(8.dp))
          Text("Copy Version Info")
        }
      }
    }

    item {
      Spacer(Modifier.height(10.dp))
    }
  }
}

@Composable
private fun AboutTonalTile(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = modifier
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp)
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun AboutInfoRow(
  label: String,
  value: String
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}
