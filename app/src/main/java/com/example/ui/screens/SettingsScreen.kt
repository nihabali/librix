package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.AppIconVariant
import com.example.core.AppUpdateChecker
import com.example.core.AppUpdateInfo
import com.example.domain.model.AppPreferences
import com.example.domain.model.ProxyMode
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.CustomPaletteDialog
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.StorageStats
import kotlinx.coroutines.launch

private enum class SettingsCategory(
  val title: String,
  val icon: ImageVector
) {
  APPEARANCE("Appearance & Layout", Icons.Default.Palette),
  NETWORK("Network, DNS & Proxy", Icons.Default.Public),
  DOWNLOADS_STORAGE("Downloads & Storage", Icons.Default.CloudDownload),
  READING_PLAYBACK("Reading & Playback", Icons.AutoMirrored.Filled.MenuBook),
  PERFORMANCE("Performance", Icons.Default.Speed),
  UPDATES("App Updates", Icons.Default.SystemUpdate),
  ABOUT("About Librix", Icons.Default.Info)
}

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
  val proxyTestState by viewModel.proxyTestState.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }
  var showCustomPaletteDialog by remember { mutableStateOf(false) }
  var isCheckingStable by remember { mutableStateOf(false) }
  var isCheckingBeta by remember { mutableStateOf(false) }
  var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }

  BackHandler(enabled = activeCategory != null) {
    activeCategory = null
  }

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
        title = {
          Text(
            text = activeCategory?.title ?: "Settings",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        },
        navigationIcon = {
          IconButton(
            onClick = {
              if (activeCategory != null) activeCategory = null else onBack()
            }
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        }
      )
    }
  ) { innerPadding ->
    AnimatedContent(
      targetState = activeCategory,
      transitionSpec = {
        val enteringSub = targetState != null
        val enterSlide = slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) {
          if (enteringSub) it / 4 else -it / 4
        } + fadeIn(tween(180))
        val exitSlide = slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) {
          if (enteringSub) -it / 6 else it / 4
        } + fadeOut(tween(160))
        enterSlide togetherWith exitSlide
      },
      label = "settings_category_transition",
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) { category ->
      when (category) {
        null -> SettingsHubContent(
          prefs = prefs,
          stats = stats,
          formatBytes = viewModel::formatBytes,
          onSelectCategory = { activeCategory = it },
          onOpenDownloads = onOpenDownloads,
          onOpenBackup = onOpenBackup
        )

        SettingsCategory.APPEARANCE -> AppearanceSettingsContent(
          prefs = prefs,
          viewModel = viewModel,
          onOpenCustomPalette = { showCustomPaletteDialog = true }
        )

        SettingsCategory.NETWORK -> NetworkSettingsContent(
          prefs = prefs,
          proxyTestState = proxyTestState,
          viewModel = viewModel
        )

        SettingsCategory.DOWNLOADS_STORAGE -> DownloadsStorageSettingsContent(
          prefs = prefs,
          stats = stats,
          viewModel = viewModel,
          onPickFolder = { folderPicker.launch(null) },
          onRequestNotifPermission = {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
              notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
          },
          onOpenDownloads = onOpenDownloads,
          onOpenBackup = onOpenBackup
        )

        SettingsCategory.READING_PLAYBACK -> ReadingPlaybackSettingsContent(
          prefs = prefs,
          viewModel = viewModel
        )

        SettingsCategory.PERFORMANCE -> PerformanceSettingsContent(
          prefs = prefs,
          stats = stats,
          viewModel = viewModel,
          onOpenStorage = { activeCategory = SettingsCategory.DOWNLOADS_STORAGE }
        )

        SettingsCategory.UPDATES -> UpdatesSettingsContent(
          prefs = prefs,
          isCheckingStable = isCheckingStable,
          isCheckingBeta = isCheckingBeta,
          viewModel = viewModel,
          onCheckStableNow = {
            isCheckingStable = true
            scope.launch {
              val res = AppUpdateChecker.checkLatestStableRelease()
              isCheckingStable = false
              res.onSuccess { info ->
                if (info != null) {
                  availableUpdate = info
                } else {
                  snackbarHostState.showSnackbar(
                    "You are on the latest Stable version (v${BuildConfig.VERSION_NAME})."
                  )
                }
              }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "Could not check Stable updates right now.")
              }
            }
          },
          onCheckBetaNow = {
            isCheckingBeta = true
            scope.launch {
              val res = AppUpdateChecker.checkLatestBetaRelease()
              isCheckingBeta = false
              res.onSuccess { info ->
                if (info != null) {
                  availableUpdate = info
                } else {
                  snackbarHostState.showSnackbar(
                    "No newer Beta pre-release available (current v${BuildConfig.VERSION_NAME})."
                  )
                }
              }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "Could not check Beta updates right now.")
              }
            }
          }
        )

        SettingsCategory.ABOUT -> AboutLibrixSettingsContent(
          appIconVariantId = prefs.appIconVariantId,
          updateChannelLabel = prefs.autoUpdateChannel.label,
          onOpenExternalUrl = onOpenExternalUrl,
          onVersionInfoCopied = {
            scope.launch {
              snackbarHostState.showSnackbar("Version info copied to clipboard.")
            }
          }
        )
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

  availableUpdate?.let { info ->
    AppUpdateDialog(
      info = info,
      onDismiss = { availableUpdate = null },
      onSkipVersion = {
        availableUpdate = null
        viewModel.setSkippedUpdateTag(info.tagName)
      }
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsHubContent(
  prefs: AppPreferences,
  stats: StorageStats,
  formatBytes: (Long) -> String,
  onSelectCategory: (SettingsCategory) -> Unit,
  onOpenDownloads: () -> Unit,
  onOpenBackup: () -> Unit
) {
  val iconVariant = remember(prefs.appIconVariantId) { AppIconVariant.fromId(prefs.appIconVariantId) }
  val primary = MaterialTheme.colorScheme.primary
  val summaryGradient = remember(primary) {
    Brush.linearGradient(
      colors = listOf(
        primary.copy(alpha = 0.14f),
        primary.copy(alpha = 0.04f)
      )
    )
  }
  val proxyChipText = if (prefs.proxyMode == ProxyMode.NONE) "Proxy Off" else prefs.proxyMode.label

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // 1. Top compact status summary card
    item {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(summaryGradient)
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Image(
              painter = painterResource(iconVariant.drawableRes),
              contentDescription = "Librix app icon",
              modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Librix v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = "${formatBytes(stats.cacheBytes)} cache • ${formatBytes(stats.offlineDownloadsBytes)} offline",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            StatusPillChip(
              text = prefs.themeMode.label,
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
            StatusPillChip(
              text = prefs.dnsProvider.label,
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            StatusPillChip(
              text = proxyChipText,
              containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }

    // 2. 2×2 Quick Access Grid Cards
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          QuickAccessCard(
            title = "Downloads",
            subtitle = formatBytes(stats.offlineDownloadsBytes),
            icon = Icons.Default.Download,
            tint = MaterialTheme.colorScheme.primary,
            onClick = onOpenDownloads,
            modifier = Modifier.weight(1f).testTag("settings_quick_downloads")
          )
          QuickAccessCard(
            title = "Backup & Restore",
            subtitle = "Export or import",
            icon = Icons.Default.Backup,
            tint = MaterialTheme.colorScheme.tertiary,
            onClick = onOpenBackup,
            modifier = Modifier.weight(1f).testTag("settings_quick_backup")
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          QuickAccessCard(
            title = "Performance",
            subtitle = if (prefs.forceHighRefreshRate) "High refresh" else "System refresh",
            icon = Icons.Default.Speed,
            tint = MaterialTheme.colorScheme.secondary,
            onClick = { onSelectCategory(SettingsCategory.PERFORMANCE) },
            modifier = Modifier.weight(1f).testTag("settings_quick_performance")
          )
          QuickAccessCard(
            title = "Updates",
            subtitle = if (prefs.autoCheckUpdates) "Auto • ${prefs.autoUpdateChannel.label}" else prefs.autoUpdateChannel.label,
            icon = Icons.Default.SystemUpdate,
            tint = MaterialTheme.colorScheme.primary,
            onClick = { onSelectCategory(SettingsCategory.UPDATES) },
            modifier = Modifier.weight(1f).testTag("settings_quick_updates")
          )
        }
      }
    }

    // 3. Grouped Settings Sections
    item {
      SettingsGroupContainer(title = "Personalization") {
        GroupedSettingsRow(
          title = SettingsCategory.APPEARANCE.title,
          subtitle = "${prefs.themeMode.label} • ${prefs.colorPalette.label}",
          badgeText = prefs.viewMode.label,
          icon = SettingsCategory.APPEARANCE.icon,
          iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
          iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
          onClick = { onSelectCategory(SettingsCategory.APPEARANCE) },
          testTag = "settings_cat_appearance"
        )
      }
    }

    item {
      val proxySummary = if (prefs.proxyMode == ProxyMode.NONE) "Proxy Off"
      else "${prefs.proxyMode.label} (${prefs.proxyHost})"
      SettingsGroupContainer(title = "Connectivity") {
        GroupedSettingsRow(
          title = SettingsCategory.NETWORK.title,
          subtitle = "${prefs.dnsProvider.label} • $proxySummary",
          badgeText = if (prefs.preferIpv4) "IPv4" else "Auto",
          icon = SettingsCategory.NETWORK.icon,
          iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
          iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
          onClick = { onSelectCategory(SettingsCategory.NETWORK) },
          testTag = "settings_cat_network"
        )
      }
    }

    item {
      SettingsGroupContainer(title = "Media & Storage") {
        GroupedSettingsRow(
          title = SettingsCategory.READING_PLAYBACK.title,
          subtitle = "Font ${prefs.readerFontSizeSp}sp • Speed ${String.format("%.1f", prefs.defaultPlaybackSpeed)}×",
          badgeText = if (prefs.autoResumeMedia) "Resume" else null,
          icon = SettingsCategory.READING_PLAYBACK.icon,
          iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
          iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
          onClick = { onSelectCategory(SettingsCategory.READING_PLAYBACK) },
          testTag = "settings_cat_reading_playback"
        )
        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 16.dp),
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
        GroupedSettingsRow(
          title = SettingsCategory.DOWNLOADS_STORAGE.title,
          subtitle = "${formatBytes(stats.cacheBytes)} cache • ${formatBytes(stats.offlineDownloadsBytes)} offline",
          badgeText = "${prefs.maxConcurrentDownloads}×",
          icon = SettingsCategory.DOWNLOADS_STORAGE.icon,
          iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
          iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
          onClick = { onSelectCategory(SettingsCategory.DOWNLOADS_STORAGE) },
          testTag = "settings_cat_downloads_storage"
        )
        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 16.dp),
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
        GroupedSettingsRow(
          title = "Backup & Restore",
          subtitle = "Save or restore library, bookmarks & settings",
          badgeText = null,
          icon = Icons.Default.Backup,
          iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
          iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
          onClick = onOpenBackup,
          testTag = "settings_cat_backup"
        )
      }
    }

    item {
      SettingsGroupContainer(title = "System & Info") {
        GroupedSettingsRow(
          title = SettingsCategory.PERFORMANCE.title,
          subtitle = if (prefs.forceHighRefreshRate) "High refresh rate enabled" else "Using system refresh rate",
          badgeText = if (prefs.fastCacheMode) "Fast Cache" else null,
          icon = SettingsCategory.PERFORMANCE.icon,
          iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
          iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
          onClick = { onSelectCategory(SettingsCategory.PERFORMANCE) },
          testTag = "settings_cat_performance"
        )
        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 16.dp),
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
        GroupedSettingsRow(
          title = SettingsCategory.UPDATES.title,
          subtitle = "Auto-check ${if (prefs.autoCheckUpdates) "On" else "Off"} • Stable & Beta channels",
          badgeText = prefs.autoUpdateChannel.label,
          icon = SettingsCategory.UPDATES.icon,
          iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
          iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
          onClick = { onSelectCategory(SettingsCategory.UPDATES) },
          testTag = "settings_cat_updates"
        )
        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 16.dp),
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
        GroupedSettingsRow(
          title = SettingsCategory.ABOUT.title,
          subtitle = "Librix v${BuildConfig.VERSION_NAME} • Open-source & ad-free",
          badgeText = null,
          icon = SettingsCategory.ABOUT.icon,
          iconContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          iconTint = MaterialTheme.colorScheme.onSurface,
          onClick = { onSelectCategory(SettingsCategory.ABOUT) },
          testTag = "settings_cat_about"
        )
      }
    }

    item {
      Spacer(Modifier.height(12.dp))
    }
  }
}

@Composable
private fun StatusPillChip(
  text: String,
  containerColor: Color,
  contentColor: Color
) {
  Surface(
    shape = CircleShape,
    color = containerColor
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = contentColor,
      maxLines = 1,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
    )
  }
}

@Composable
private fun QuickAccessCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.size(20.dp)
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
private fun SettingsGroupContainer(
  title: String,
  content: @Composable () -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.padding(horizontal = 6.dp)
    )
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        content()
      }
    }
  }
}

@Composable
private fun GroupedSettingsRow(
  title: String,
  subtitle: String,
  badgeText: String?,
  icon: ImageVector,
  iconContainerColor: Color,
  iconTint: Color,
  onClick: () -> Unit,
  testTag: String
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 14.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(CircleShape)
        .background(iconContainerColor),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(20.dp)
      )
    }
    Spacer(Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
    if (!badgeText.isNullOrBlank()) {
      Spacer(Modifier.width(8.dp))
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
      ) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
      }
    }
    Spacer(Modifier.width(4.dp))
    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}
