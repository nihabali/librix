package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.AppIconVariant
import com.example.core.ExternalLinksConfig
import com.example.domain.model.ColorPalettePreset
import com.example.domain.model.ReadingFontFamily
import com.example.domain.model.ThemeMode
import com.example.domain.model.ViewMode
import com.example.ui.components.CustomPaletteDialog
import com.example.ui.theme.AccentColorOptions
import com.example.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  onBack: () -> Unit,
  onOpenDownloads: () -> Unit,
  onOpenBackup: () -> Unit,
  onOpenExternalUrl: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val prefs by viewModel.preferences.collectAsStateWithLifecycle()
  val stats by viewModel.storageStats.collectAsStateWithLifecycle()
  val feedback by viewModel.feedback.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  var showCustomPaletteDialog by remember { mutableStateOf(false) }

  val folderPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree()
  ) { uri ->
    if (uri != null) {
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
      }
      viewModel.setDownloadTreeUri(uri.toString())
    }
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    viewModel.setDownloadNotifications(granted)
  }

  LaunchedEffect(feedback) {
    feedback?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearFeedback()
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = { Text("Settings", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        }
      )
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // A. Appearance & Color Palette
      item {
        SettingsSectionCard(title = "Appearance") {
          Text("Theme Mode", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ThemeMode.entries) { mode ->
              FilterChip(
                selected = prefs.themeMode == mode,
                onClick = { viewModel.setThemeMode(mode) },
                label = { Text(mode.label, maxLines = 1, softWrap = false) }
              )
            }
          }

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SettingSwitchRow(
              title = "Dynamic Color (Material You)",
              subtitle = "Use wallpaper-derived system colors",
              checked = prefs.dynamicColor,
              onCheckedChange = { viewModel.setDynamicColor(it) }
            )
          }

          SettingSwitchRow(
            title = "Pure Black Dark Mode (AMOLED)",
            subtitle = "Use true #000000 backgrounds in dark theme",
            checked = prefs.pureBlackDarkMode,
            onCheckedChange = { viewModel.setPureBlackDarkMode(it) }
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              "Color Palette",
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            TextButton(
              onClick = { showCustomPaletteDialog = true },
              modifier = Modifier.testTag("custom_palette_btn")
            ) {
              Icon(Icons.Default.ColorLens, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Custom", maxLines = 1, softWrap = false)
            }
          }

          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ColorPalettePreset.entries) { preset ->
              val isSelected = if (preset == ColorPalettePreset.MONOCHROME) {
                prefs.monochromeMode || (!prefs.dynamicColor && prefs.colorPalette == preset && prefs.accentOverrideHex == null)
              } else {
                !prefs.dynamicColor && !prefs.monochromeMode && prefs.colorPalette == preset && prefs.accentOverrideHex == null
              }
              FilterChip(
                selected = isSelected,
                onClick = { viewModel.setColorPalette(preset) },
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
            items(AccentColorOptions) { hex ->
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
                  Icon(
                    Icons.Default.Check,
                    contentDescription = "Selected palette swatch",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }

          HorizontalDivider()
          Text("App Launcher Icon", style = MaterialTheme.typography.labelLarge)
          Text(
            "Choose your preferred Librix icon style",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(AppIconVariant.entries, key = { it.id }) { variant ->
              val isSelected = prefs.appIconVariantId == variant.id
              Card(
                onClick = { viewModel.selectAppIcon(variant) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                  containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier
                  .width(126.dp)
                  .testTag("icon_variant_${variant.id}")
              ) {
                Column(
                  modifier = Modifier.padding(10.dp),
                  horizontalAlignment = Alignment.CenterHorizontally
                ) {
                  Image(
                    painter = painterResource(variant.drawableRes),
                    contentDescription = variant.displayName,
                    modifier = Modifier.size(50.dp)
                  )
                  Spacer(Modifier.height(6.dp))
                  Text(
                    text = variant.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = variant.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }
          }
        }
      }

      // B. Performance
      item {
        SettingsSectionCard(title = "Performance") {
          SettingSwitchRow(
            title = "Force High Refresh Rate",
            subtitle = "Off by default to save battery. Turn on to request your screen's highest Hz (90/120/144Hz).",
            checked = prefs.forceHighRefreshRate,
            onCheckedChange = { viewModel.setForceHighRefreshRate(it) },
            switchTestTag = "force_high_refresh_switch"
          )
        }
      }

      // C. Layout Customization
      item {
        SettingsSectionCard(title = "Layout Customization") {
          Text("Default View Mode", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ViewMode.entries) { mode ->
              FilterChip(
                selected = prefs.viewMode == mode,
                onClick = { viewModel.setViewMode(mode) },
                label = { Text(mode.label, maxLines = 1, softWrap = false) }
              )
            }
          }
          Text("Card Corner Radius: ${prefs.cardCornerRadiusDp} dp", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.cardCornerRadiusDp.toFloat(),
            onValueChange = { viewModel.setCardCornerRadius(it.toInt()) },
            valueRange = 4f..26f
          )
          Text("Item Spacing: ${prefs.itemSpacingDp} dp", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.itemSpacingDp.toFloat(),
            onValueChange = { viewModel.setItemSpacing(it.toInt()) },
            valueRange = 6f..22f
          )
          Text("Grid Columns: ${prefs.gridColumns}", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(2, 3, 4)) { cols ->
              FilterChip(
                selected = prefs.gridColumns == cols,
                onClick = { viewModel.setGridColumns(cols) },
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

      // D. Typography
      item {
        SettingsSectionCard(title = "Typography & Reading") {
          Text("Interface Text Scale: ${String.format("%.2f", prefs.uiTextScale)}x", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.uiTextScale,
            onValueChange = { viewModel.setUiTextScale(it) },
            valueRange = 0.85f..1.25f
          )
          Text("Reader Font Size: ${prefs.readerFontSizeSp} sp", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.readerFontSizeSp.toFloat(),
            onValueChange = { viewModel.setReaderFontSize(it.toInt()) },
            valueRange = 13f..30f
          )
          Text("Reading Font", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ReadingFontFamily.entries) { ff ->
              FilterChip(
                selected = prefs.readerFontFamily == ff,
                onClick = { viewModel.setReaderFontFamily(ff) },
                label = { Text(ff.label, maxLines = 1, softWrap = false) }
              )
            }
          }
          Text("Reader Line Spacing: ${String.format("%.2f", prefs.readerLineSpacing)}x", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.readerLineSpacing,
            onValueChange = { viewModel.setReaderLineSpacing(it) },
            valueRange = 1.2f..2.1f
          )
        }
      }

      // E. Playback
      item {
        SettingsSectionCard(title = "Playback") {
          Text("Default Playback Speed: ${String.format("%.2f", prefs.defaultPlaybackSpeed)}x", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.defaultPlaybackSpeed,
            onValueChange = { viewModel.setDefaultPlaybackSpeed(it) },
            valueRange = 0.5f..2.0f
          )
          SettingSwitchRow(
            title = "Auto Resume Media",
            subtitle = "Continue audio and video from saved position",
            checked = prefs.autoResumeMedia,
            onCheckedChange = { viewModel.setAutoResumeMedia(it) }
          )
          Text("Default Sleep Timer: ${prefs.defaultSleepTimerMinutes} min", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(15, 30, 45, 60)) { min ->
              FilterChip(
                selected = prefs.defaultSleepTimerMinutes == min,
                onClick = { viewModel.setDefaultSleepTimer(min) },
                label = { Text("${min}m", maxLines = 1, softWrap = false) }
              )
            }
          }
        }
      }

      // F. Downloads
      item {
        SettingsSectionCard(title = "Downloads") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Download Location", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(
                prefs.downloadTreeUri ?: "App Private Storage (Default)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { folderPicker.launch(null) }) {
              Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Choose", maxLines = 1, softWrap = false)
            }
          }
          if (prefs.downloadTreeUri != null) {
            TextButton(onClick = { viewModel.setDownloadTreeUri(null) }) {
              Text("Reset to App Storage", maxLines = 1, softWrap = false)
            }
          }
          Text("Concurrent Downloads: ${prefs.maxConcurrentDownloads}", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(1, 2, 3)) { c ->
              FilterChip(
                selected = prefs.maxConcurrentDownloads == c,
                onClick = { viewModel.setMaxConcurrentDownloads(c) },
                label = { Text("$c", maxLines = 1, softWrap = false) }
              )
            }
          }
          SettingSwitchRow(
            title = "Wi-Fi Only Downloads",
            checked = prefs.wifiOnlyDownloads,
            onCheckedChange = { viewModel.setWifiOnlyDownloads(it) }
          )
          SettingSwitchRow(
            title = "Download Notifications",
            subtitle = "Show live progress with Pause, Resume, and Cancel",
            checked = prefs.downloadNotifications,
            onCheckedChange = { enabled ->
              if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                  context,
                  Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                  notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                  viewModel.setDownloadNotifications(true)
                }
              } else {
                viewModel.setDownloadNotifications(enabled)
              }
            }
          )
          SettingSwitchRow(
            title = "Auto Retry on Transient Error",
            checked = prefs.autoRetryDownloads,
            onCheckedChange = { viewModel.setAutoRetryDownloads(it) }
          )
          OutlinedButton(onClick = onOpenDownloads, modifier = Modifier.fillMaxWidth()) {
            Text("Open Download Manager", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }

      // G. Privacy & Storage
      item {
        SettingsSectionCard(title = "Privacy & Storage") {
          Text(
            "Cache: ${viewModel.formatBytes(stats.cacheBytes)} • Offline: ${viewModel.formatBytes(stats.offlineDownloadsBytes)} • DB: ${viewModel.formatBytes(stats.databaseBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { viewModel.clearCache() },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Clear Cache", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = { viewModel.clearSearchHistory() },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
              modifier = Modifier.weight(1f)
            ) {
              Text("Clear History", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          OutlinedButton(onClick = onOpenBackup, modifier = Modifier.fillMaxWidth()) {
            Text("Backup & Restore Library", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }

      // H. About & External Links
      item {
        SettingsSectionCard(title = "About Librix") {
          Text("Librix v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
          Text(
            "Privacy-first native Android Internet Archive client. Zero ads, zero tracking, local-first digital library.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { onOpenExternalUrl(ExternalLinksConfig.INTERNET_ARCHIVE_ABOUT) },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
              modifier = Modifier.weight(1f)
            ) {
              Text("About Archive", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = { onOpenExternalUrl(ExternalLinksConfig.INTERNET_ARCHIVE_TERMS) },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
              modifier = Modifier.weight(1f)
            ) {
              Text("Archive Terms", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          ExternalLinksConfig.GITHUB_SOURCE_URL?.let { url ->
            TextButton(onClick = { onOpenExternalUrl(url) }) { Text("GitHub Source Code") }
          }
          ExternalLinksConfig.PRIVACY_POLICY_URL?.let { url ->
            TextButton(onClick = { onOpenExternalUrl(url) }) { Text("Privacy Policy") }
          }
          ExternalLinksConfig.SUPPORT_DONATION_URL?.let { url ->
            TextButton(onClick = { onOpenExternalUrl(url) }) { Text("Support Developer") }
          }
        }
      }
    }
  }

  if (showCustomPaletteDialog) {
    CustomPaletteDialog(
      initialPrimaryHex = prefs.accentOverrideHex ?: prefs.colorPalette.primaryHex,
      initialSecondaryHex = prefs.customSecondaryHex ?: prefs.colorPalette.secondaryHex,
      onDismiss = { showCustomPaletteDialog = false },
      onApply = { primary, secondary ->
        showCustomPaletteDialog = false
        viewModel.setCustomPalette(primary, secondary)
      }
    )
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  content: @Composable () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      content()
    }
  }
}

@Composable
private fun SettingSwitchRow(
  title: String,
  subtitle: String? = null,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  switchTestTag: String? = null
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
      if (!subtitle.isNullOrBlank()) {
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    Spacer(Modifier.width(8.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
    )
  }
}
