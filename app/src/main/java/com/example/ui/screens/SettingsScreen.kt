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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.AppUpdateChecker
import com.example.core.AppUpdateInfo
import com.example.domain.model.ProxyMode
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.CustomPaletteDialog
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

private enum class SettingsCategory(
  val title: String,
  val icon: ImageVector
) {
  APPEARANCE("Appearance & Layout", Icons.Default.Palette),
  NETWORK("Network, DNS & Proxy", Icons.Default.Public),
  DOWNLOADS_STORAGE("Downloads & Storage", Icons.Default.CloudDownload),
  READING_PLAYBACK("Reading & Playback", Icons.AutoMirrored.Filled.MenuBook),
  PERFORMANCE_UPDATES("Performance & Updates", Icons.Default.Speed),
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
  var isCheckingUpdate by remember { mutableStateOf(false) }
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
        null -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            item {
              SettingsHubRow(
                category = SettingsCategory.APPEARANCE,
                subtitle = "${prefs.themeMode.label} • ${prefs.viewMode.label} • Labels ${if (prefs.showNavLabels) "On" else "Off"}",
                onClick = { activeCategory = SettingsCategory.APPEARANCE }
              )
            }
            item {
              val proxySummary = if (prefs.proxyMode == ProxyMode.NONE) "Proxy Off"
              else "${prefs.proxyMode.label} (${prefs.proxyHost})"
              SettingsHubRow(
                category = SettingsCategory.NETWORK,
                subtitle = "${prefs.dnsProvider.label} • $proxySummary",
                onClick = { activeCategory = SettingsCategory.NETWORK }
              )
            }
            item {
              SettingsHubRow(
                category = SettingsCategory.DOWNLOADS_STORAGE,
                subtitle = "${viewModel.formatBytes(stats.cacheBytes)} cache • ${viewModel.formatBytes(stats.offlineDownloadsBytes)} offline",
                onClick = { activeCategory = SettingsCategory.DOWNLOADS_STORAGE }
              )
            }
            item {
              SettingsHubRow(
                category = SettingsCategory.READING_PLAYBACK,
                subtitle = "Font ${prefs.readerFontSizeSp}sp • Speed ${String.format("%.1f", prefs.defaultPlaybackSpeed)}x",
                onClick = { activeCategory = SettingsCategory.READING_PLAYBACK }
              )
            }
            item {
              SettingsHubRow(
                category = SettingsCategory.PERFORMANCE_UPDATES,
                subtitle = "${if (prefs.forceHighRefreshRate) "High Refresh" else "System Refresh"} • Auto-update ${if (prefs.autoCheckUpdates) "On" else "Off"}",
                onClick = { activeCategory = SettingsCategory.PERFORMANCE_UPDATES }
              )
            }
            item {
              SettingsHubRow(
                category = SettingsCategory.ABOUT,
                subtitle = "Librix v${BuildConfig.VERSION_NAME} • Open-source & ad-free",
                onClick = { activeCategory = SettingsCategory.ABOUT }
              )
            }
          }
        }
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
        SettingsCategory.PERFORMANCE_UPDATES -> PerformanceUpdatesSettingsContent(
          prefs = prefs,
          isCheckingUpdate = isCheckingUpdate,
          viewModel = viewModel,
          onCheckUpdatesNow = {
            isCheckingUpdate = true
            scope.launch {
              val res = AppUpdateChecker.checkLatestRelease()
              isCheckingUpdate = false
              res.onSuccess { info ->
                if (info != null) {
                  availableUpdate = info
                } else {
                  snackbarHostState.showSnackbar("You are on the latest version (v${BuildConfig.VERSION_NAME}).")
                }
              }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "Could not check for updates right now.")
              }
            }
          }
        )
        SettingsCategory.ABOUT -> AboutLibrixSettingsContent(
          appIconVariantId = prefs.appIconVariantId,
          onOpenExternalUrl = onOpenExternalUrl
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

@Composable
private fun SettingsHubRow(
  category: SettingsCategory,
  subtitle: String,
  onClick: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .testTag("settings_cat_${category.name.lowercase()}")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = category.icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.size(22.dp)
        )
      }
      Spacer(Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = category.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Medium,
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
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}
