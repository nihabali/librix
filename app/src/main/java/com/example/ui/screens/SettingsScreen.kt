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
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VideoSettings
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
import androidx.compose.ui.layout.ContentScale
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
import java.util.Locale
import kotlinx.coroutines.launch

private enum class SettingsCategory(
  val title: String,
  val icon: ImageVector
) {
  APPEARANCE("Appearance & Layout", Icons.Default.Palette),
  VIDEO_PLAYER("Video Player", Icons.Default.VideoSettings),
  AUDIO_PLAYER("Audio Player", Icons.Default.Headphones),
  READER_TYPOGRAPHY("Reader & Typography", Icons.AutoMirrored.Filled.MenuBook),
  SEARCH_PRIVACY("Search & History", Icons.Default.Search),
  NETWORK("Network, DNS & Proxy", Icons.Default.Public),
  DOWNLOADS_STORAGE("Downloads & Storage", Icons.Default.CloudDownload),
  CLOUD_SYNC("Cloud Sync", Icons.Default.Sync),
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
  onOpenAccount: () -> Unit = {},
  onOpenExternalUrl: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val prefs by viewModel.preferences.collectAsStateWithLifecycle()
  val account by viewModel.account.collectAsStateWithLifecycle()
  val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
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
          onOpenBackup = onOpenBackup
        )

        SettingsCategory.APPEARANCE -> AppearanceSettingsContent(
          prefs = prefs,
          viewModel = viewModel,
          onOpenCustomPalette = { showCustomPaletteDialog = true }
        )

        SettingsCategory.VIDEO_PLAYER -> VideoPlayerSettingsContent(
          prefs = prefs,
          viewModel = viewModel
        )

        SettingsCategory.AUDIO_PLAYER -> AudioPlayerSettingsContent(
          prefs = prefs,
          viewModel = viewModel
        )

        SettingsCategory.READER_TYPOGRAPHY -> ReaderTypographySettingsContent(
          prefs = prefs,
          viewModel = viewModel
        )

        SettingsCategory.SEARCH_PRIVACY -> SearchPrivacySettingsContent(
          prefs = prefs,
          viewModel = viewModel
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
          onOpenDownloads = onOpenDownloads
        )

        SettingsCategory.CLOUD_SYNC -> CloudSyncSettingsContent(
          prefs = prefs,
          account = account,
          isSyncing = isSyncing,
          viewModel = viewModel,
          onOpenAccount = onOpenAccount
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
  val dnsProxyStatus = if (prefs.proxyMode == ProxyMode.NONE) {
    prefs.dnsProvider.label
  } else {
    "${prefs.dnsProvider.label} • ${prefs.proxyMode.label}"
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // Single compact read-only App Status Hero Card (zero duplicate clickable cards)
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
            val isLightIcon = iconVariant == AppIconVariant.MONOCHROME_WHITE || iconVariant == AppIconVariant.LIGHT
            Surface(
              shape = RoundedCornerShape(14.dp),
              border = if (isLightIcon) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
              } else null,
              modifier = Modifier.size(52.dp)
            ) {
              Image(
                painter = painterResource(iconVariant.drawableRes),
                contentDescription = "Librix app icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Text(
                  text = "Librix v${BuildConfig.VERSION_NAME}",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                StatusPillChip(
                  text = prefs.autoUpdateChannel.label,
                  containerColor = MaterialTheme.colorScheme.primaryContainer,
                  contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
              }
              Text(
                text = "Privacy-first Internet Archive client",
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
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            StatusPillChip(
              text = dnsProxyStatus,
              containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StatusPillChip(
              text = "${formatBytes(stats.cacheBytes)} cache",
              containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }

    // Personalization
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

    // Playback & Reading
    item {
      SettingsGroupContainer(title = "Playback & Reading") {
        GroupedSettingsRow(
          title = SettingsCategory.VIDEO_PLAYER.title,
          subtitle = "Skip ${prefs.videoSeekSkipSeconds}s • ${prefs.videoDefaultAspectMode.label} • Boost ${String.format(Locale.US, "%.1f", prefs.holdSpeedBoost)}×",
          badgeText = if (prefs.videoKeepScreenAwake) "Awake" else null,
          icon = SettingsCategory.VIDEO_PLAYER.icon,
          iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
          iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
          onClick = { onSelectCategory(SettingsCategory.VIDEO_PLAYER) },
          testTag = "settings_cat_video_player"
        )
        GroupDivider()
        GroupedSettingsRow(
          title = SettingsCategory.AUDIO_PLAYER.title,
          subtitle = "Speed ${String.format(Locale.US, "%.1f", prefs.defaultPlaybackSpeed)}× • Skip ${prefs.audioSkipSeconds}s • Timer ${prefs.defaultSleepTimerMinutes}m",
          badgeText = if (prefs.audioSkipSilenceDefault) "Skip Silence" else null,
          icon = SettingsCategory.AUDIO_PLAYER.icon,
          iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
          iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
          onClick = { onSelectCategory(SettingsCategory.AUDIO_PLAYER) },
          testTag = "settings_cat_audio_player"
        )
        GroupDivider()
        GroupedSettingsRow(
          title = SettingsCategory.READER_TYPOGRAPHY.title,
          subtitle = "${prefs.readerFontFamily.label} • ${prefs.readerFontSizeSp}sp • Scale ${String.format(Locale.US, "%.2f", prefs.uiTextScale)}×",
          badgeText = null,
          icon = SettingsCategory.READER_TYPOGRAPHY.icon,
          iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
          iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
          onClick = { onSelectCategory(SettingsCategory.READER_TYPOGRAPHY) },
          testTag = "settings_cat_reader_typography"
        )
      }
    }

    // Discovery & Privacy
    item {
      val proxySummary = if (prefs.proxyMode == ProxyMode.NONE) "Proxy Off"
      else "${prefs.proxyMode.label} (${prefs.proxyHost})"
      SettingsGroupContainer(title = "Discovery & Privacy") {
        GroupedSettingsRow(
          title = SettingsCategory.SEARCH_PRIVACY.title,
          subtitle = "${prefs.searchViewMode.label} • ${prefs.searchDefaultScope.label} • ${if (prefs.saveSearchHistory) "History On" else "History Off"}",
          badgeText = if (prefs.searchDefaultPublicOnly) "Public" else null,
          icon = SettingsCategory.SEARCH_PRIVACY.icon,
          iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
          iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
          onClick = { onSelectCategory(SettingsCategory.SEARCH_PRIVACY) },
          testTag = "settings_cat_search_privacy"
        )
        GroupDivider()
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

    // Storage & Data
    item {
      SettingsGroupContainer(title = "Storage & Data") {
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
        GroupDivider()
        GroupedSettingsRow(
          title = SettingsCategory.CLOUD_SYNC.title,
          subtitle = if (prefs.autoSyncEnabled) {
            "Auto Sync On • ${prefs.syncInterval.label} • Encrypted vault"
          } else {
            "Auto Sync Off • Encrypted collection vault"
          },
          badgeText = if (prefs.autoSyncEnabled) prefs.syncInterval.shortLabel else "Off",
          icon = SettingsCategory.CLOUD_SYNC.icon,
          iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
          iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
          onClick = { onSelectCategory(SettingsCategory.CLOUD_SYNC) },
          testTag = "settings_cat_cloud_sync"
        )
        GroupDivider()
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

    // System & Info
    item {
      SettingsGroupContainer(title = "System & Info") {
        GroupedSettingsRow(
          title = SettingsCategory.PERFORMANCE.title,
          subtitle = if (prefs.forceHighRefreshRate) "High refresh rate enabled" else "System refresh rate • Reset defaults",
          badgeText = if (prefs.fastCacheMode) "Fast Cache" else null,
          icon = SettingsCategory.PERFORMANCE.icon,
          iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
          iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
          onClick = { onSelectCategory(SettingsCategory.PERFORMANCE) },
          testTag = "settings_cat_performance"
        )
        GroupDivider()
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
        GroupDivider()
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
private fun GroupDivider() {
  HorizontalDivider(
    modifier = Modifier.padding(horizontal = 16.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
  )
}

@Composable
internal fun StatusPillChip(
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
