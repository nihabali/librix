package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.database.DownloadTaskEntity
import com.example.domain.model.DownloadCategory
import com.example.domain.model.DownloadState
import com.example.download.DownloadLiveStats
import com.example.download.DownloadRuntimeRegistry
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.EmptyStateView
import com.example.ui.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadManagerScreen(
  viewModel: LibraryViewModel,
  onBack: () -> Unit,
  onOpenDownloadedTask: (DownloadTaskEntity) -> Unit,
  bottomContentPadding: Dp = 16.dp,
  modifier: Modifier = Modifier
) {
  val active by viewModel.activeDownloads.collectAsStateWithLifecycle()
  val completed by viewModel.completedDownloads.collectAsStateWithLifecycle()
  val liveStatsMap by DownloadRuntimeRegistry.stats.collectAsStateWithLifecycle()
  var selectedTab by remember { mutableIntStateOf(0) }
  var selectedCategory by remember { mutableStateOf(DownloadCategory.ALL) }
  var infoTask by remember { mutableStateOf<DownloadTaskEntity?>(null) }

  val filteredCompleted = remember(completed, selectedCategory) {
    if (selectedCategory == DownloadCategory.ALL) completed
    else completed.filter { DownloadCategory.classify(it.fileName, it.format) == selectedCategory }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text("Download Manager", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        }
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("Active (${active.size})", maxLines = 1, softWrap = false) }
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("Completed (${completed.size})", maxLines = 1, softWrap = false) }
        )
      }

      if (selectedTab == 0 && active.isNotEmpty()) {
        val hasRunningOrQueued = active.any {
          val s = DownloadState.fromId(it.state)
          s == DownloadState.DOWNLOADING || s == DownloadState.QUEUED
        }
        val hasPaused = active.any { DownloadState.fromId(it.state) == DownloadState.PAUSED }
        val hasFailed = active.any {
          val s = DownloadState.fromId(it.state)
          s == DownloadState.FAILED || s == DownloadState.CANCELLED
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (hasRunningOrQueued) {
            OutlinedButton(
              onClick = { viewModel.pauseAllDownloads() },
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.testTag("dl_pause_all_btn")
            ) {
              Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Pause All", maxLines = 1, softWrap = false)
            }
          }
          if (hasPaused) {
            OutlinedButton(
              onClick = { viewModel.resumeAllDownloads() },
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.testTag("dl_resume_all_btn")
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Resume All", maxLines = 1, softWrap = false)
            }
          }
          if (hasFailed) {
            OutlinedButton(
              onClick = { viewModel.retryAllFailedDownloads() },
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.testTag("dl_retry_all_btn")
            ) {
              Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Retry All", maxLines = 1, softWrap = false)
            }
          }
        }
      }

      if (selectedTab == 1 && completed.isNotEmpty()) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(
            items = DownloadCategory.entries,
            key = { it.name },
            contentType = { "category_chip" }
          ) { cat ->
            val count = if (cat == DownloadCategory.ALL) completed.size
            else completed.count { DownloadCategory.classify(it.fileName, it.format) == cat }
            if (cat == DownloadCategory.ALL || count > 0) {
              FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text("${cat.label} ($count)", maxLines = 1, softWrap = false) },
                shape = RoundedCornerShape(16.dp)
              )
            }
          }
        }
      }

      val list = if (selectedTab == 0) active else filteredCompleted
      if (list.isEmpty()) {
        EmptyStateView(
          icon = if (selectedTab == 0) Icons.Default.Downloading else Icons.Default.DownloadDone,
          title = if (selectedTab == 0) "No active downloads" else "No files in ${selectedCategory.label}",
          subtitle = if (selectedTab == 0) {
            "Queued, downloading, paused, or failed tasks appear here with live speed & thread diagnostics."
          } else {
            "Finished offline books, images, videos, audio, ZIP archives, and APKs appear organized here."
          },
          modifier = Modifier.padding(bottom = bottomContentPadding)
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          items(
            items = list,
            key = { it.id },
            contentType = { "download_task_card" }
          ) { task ->
            DownloadTaskCard(
              task = task,
              liveStats = liveStatsMap[task.id],
              onPause = { viewModel.pauseDownload(task.id) },
              onResume = { viewModel.resumeDownload(task.id) },
              onRetry = { viewModel.retryDownload(task.id) },
              onCancel = { viewModel.cancelDownload(task.id) },
              onDelete = { viewModel.deleteDownload(task.id) },
              onOpen = { onOpenDownloadedTask(task) },
              onOpenExternal = { viewModel.openDownloadExternally(task) },
              onShareFile = { viewModel.shareDownloadFile(task) },
              onShowInfo = { infoTask = task },
              modifier = Modifier.animateItem()
            )
          }
        }
      }
    }
  }

  infoTask?.let { task ->
    val cat = DownloadCategory.classify(task.fileName, task.format)
    val live = liveStatsMap[task.id]
    val state = DownloadState.fromId(task.state)
    if (state == DownloadState.COMPLETED) {
      val locationLabel = when {
        !task.safUri.isNullOrBlank() && task.safUri.startsWith("content://") ->
          "Saved to Downloads/Librix/${cat.folderName} (or selected folder)"
        else -> task.localFilePath
      }
      AlertDialog(
        onDismissRequest = { infoTask = null },
        title = { Text("File Details") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(task.fileName.substringAfterLast('/'), style = MaterialTheme.typography.titleSmall)
            Text("Category: ${cat.label}", style = MaterialTheme.typography.bodySmall)
            Text("Format: ${task.format}", style = MaterialTheme.typography.bodySmall)
            Text("Size: ${FormatUtils.formatBytes(task.totalBytes.coerceAtLeast(task.downloadedBytes))}", style = MaterialTheme.typography.bodySmall)
            Text("Source: ${task.itemTitle}", style = MaterialTheme.typography.bodySmall)
            Text("Saved to: $locationLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        },
        confirmButton = {
          TextButton(onClick = { infoTask = null }) { Text("Close") }
        }
      )
    } else {
      LiveDownloadDetailsSheet(
        task = task,
        liveStats = live,
        onDismiss = { infoTask = null },
        onPause = { viewModel.pauseDownload(task.id) },
        onResume = { viewModel.resumeDownload(task.id) },
        onRetry = { viewModel.retryDownload(task.id) },
        onCancel = {
          viewModel.cancelDownload(task.id)
          infoTask = null
        }
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadTaskCard(
  task: DownloadTaskEntity,
  liveStats: DownloadLiveStats? = null,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit,
  onDelete: () -> Unit,
  onOpen: () -> Unit,
  onOpenExternal: (() -> Unit)? = null,
  onShareFile: (() -> Unit)? = null,
  onShowInfo: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val state = DownloadState.fromId(task.state)
  val category = DownloadCategory.classify(task.fileName, task.format)
  val stats = liveStats
  val effectiveTotal = if (state == DownloadState.DOWNLOADING && (stats?.totalBytes ?: 0L) > 0L) {
    stats?.totalBytes ?: task.totalBytes
  } else {
    task.totalBytes
  }
  val effectiveDownloaded = if (state == DownloadState.DOWNLOADING && stats != null && stats.downloadedBytes >= 0L) {
    stats.downloadedBytes
  } else {
    task.downloadedBytes
  }
  val effectiveSpeed = if (state == DownloadState.DOWNLOADING && stats != null) {
    stats.speedBytesPerSec
  } else {
    task.speedBytesPerSec
  }
  val effectiveEta = if (state == DownloadState.DOWNLOADING && stats != null) {
    stats.etaSeconds
  } else {
    task.etaSeconds
  }
  val rawProgress = if (effectiveTotal > 0L) {
    (effectiveDownloaded.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
  } else 0f
  val animatedProgress by animateFloatAsState(
    targetValue = rawProgress,
    animationSpec = spring(stiffness = 280f),
    label = "dl_progress"
  )
  val pct = (rawProgress * 100).toInt()
  val isCompleted = state == DownloadState.COMPLETED
  val isActive = state == DownloadState.DOWNLOADING || state == DownloadState.QUEUED || state == DownloadState.PAUSED
  var menuOpen by remember { mutableStateOf(false) }

  Card(
    onClick = { if (isCompleted) onOpen() else onShowInfo?.invoke() },
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ),
    shape = RoundedCornerShape(18.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("download_task_${task.id}")
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        ArchiveThumbnail(
          url = task.thumbnailUrl,
          mediaType = when (category) {
            DownloadCategory.AUDIO -> "audio"
            DownloadCategory.VIDEOS -> "movies"
            DownloadCategory.IMAGES -> "image"
            DownloadCategory.DOCUMENTS -> "texts"
            else -> ""
          },
          contentDescription = task.fileName,
          modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = task.fileName.substringAfterLast('/'),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "${category.label} • ${task.itemTitle}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(Modifier.height(5.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
              color = when (state) {
                DownloadState.COMPLETED -> MaterialTheme.colorScheme.primaryContainer
                DownloadState.DOWNLOADING -> MaterialTheme.colorScheme.primaryContainer
                DownloadState.FAILED -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
              },
              shape = RoundedCornerShape(99.dp)
            ) {
              val liveMsg = stats?.statusMessage
              Text(
                text = if (state == DownloadState.DOWNLOADING && !liveMsg.isNullOrBlank()) {
                  liveMsg
                } else if (state == DownloadState.DOWNLOADING && effectiveTotal > 0L) {
                  "$pct% • Downloading"
                } else state.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = when (state) {
                  DownloadState.FAILED -> MaterialTheme.colorScheme.onErrorContainer
                  DownloadState.COMPLETED, DownloadState.DOWNLOADING -> MaterialTheme.colorScheme.onPrimaryContainer
                  else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
              )
            }
            if (!task.safUri.isNullOrBlank() && isCompleted) {
              Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(99.dp)
              ) {
                Text(
                  text = "Saved to Device",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  maxLines = 1,
                  softWrap = false,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
              }
            }
          }
        }
        // Info / 3-dot button on ALL download states
        if (!isCompleted && onShowInfo != null) {
          IconButton(
            onClick = onShowInfo,
            modifier = Modifier.testTag("download_info_${task.id}")
          ) {
            Icon(Icons.Default.Info, contentDescription = "Live download status")
          }
        }
      }

      if (isActive) {
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
          progress = { animatedProgress },
          strokeCap = StrokeCap.Round,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(99.dp))
        )
        Spacer(Modifier.height(10.dp))

        // Stylish pill telemetry badges
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          val sizeLabel = if (effectiveTotal > 0L) {
            "${FormatUtils.formatBytes(effectiveDownloaded)} / ${FormatUtils.formatBytes(effectiveTotal)}"
          } else {
            FormatUtils.formatBytes(effectiveDownloaded)
          }
          StatPill(icon = Icons.Default.DataUsage, text = sizeLabel)

          if (state == DownloadState.DOWNLOADING && effectiveSpeed > 0L) {
            StatPill(
              icon = Icons.Default.Speed,
              text = FormatUtils.formatSpeed(effectiveSpeed),
              highlighted = true
            )
          }
          if (state == DownloadState.DOWNLOADING && effectiveEta > 0L) {
            StatPill(
              icon = Icons.Default.Schedule,
              text = FormatUtils.formatEta(effectiveEta)
            )
          }
          val threads = liveStats?.activeThreads ?: if (state == DownloadState.DOWNLOADING) 1 else 0
          if (threads > 0) {
            StatPill(
              icon = Icons.Default.Layers,
              text = "${threads}T${if (liveStats != null && liveStats.maxThreads > 1) "/${liveStats.maxThreads}" else ""}"
            )
          }
        }
      }

      Spacer(Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        val hintText = when {
          isCompleted -> FormatUtils.formatBytes(task.totalBytes.coerceAtLeast(task.downloadedBytes))
          state == DownloadState.DOWNLOADING -> liveStats?.statusMessage?.takeIf { it.isNotBlank() } ?: "Tap info for live thread details"
          state == DownloadState.PAUSED -> "Paused • ${FormatUtils.formatBytes(task.downloadedBytes)} saved"
          state == DownloadState.QUEUED -> "Waiting in queue…"
          else -> task.errorMessage ?: "Download stopped"
        }
        Text(
          text = hintText,
          style = MaterialTheme.typography.labelSmall,
          color = if (state == DownloadState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
          when (state) {
            DownloadState.DOWNLOADING, DownloadState.QUEUED -> {
              IconButton(onClick = onPause) {
                Icon(Icons.Default.Pause, contentDescription = "Pause download")
              }
              IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Cancel download")
              }
            }
            DownloadState.PAUSED -> {
              IconButton(onClick = onResume) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Resume download")
              }
              IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Cancel download")
              }
            }
            DownloadState.FAILED, DownloadState.CANCELLED -> {
              IconButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = "Retry download")
              }
              IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete download")
              }
            }
            DownloadState.COMPLETED -> {
              val openIcon = when (category) {
                DownloadCategory.DOCUMENTS -> Icons.AutoMirrored.Filled.MenuBook
                DownloadCategory.IMAGES -> Icons.Default.Image
                DownloadCategory.AUDIO -> Icons.Default.AudioFile
                DownloadCategory.VIDEOS -> Icons.Default.VideoFile
                DownloadCategory.ARCHIVES -> Icons.Default.FolderZip
                DownloadCategory.APKS -> Icons.Default.Android
                else -> Icons.Default.FolderOpen
              }
              IconButton(
                onClick = onOpen,
                modifier = Modifier.testTag("download_open_${task.id}")
              ) {
                Icon(openIcon, contentDescription = "Open or play file", tint = MaterialTheme.colorScheme.primary)
              }
              IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.testTag("download_more_${task.id}")
              ) {
                Icon(Icons.Default.MoreVert, contentDescription = "More file options")
              }
            }
          }
        }
      }
    }
  }

  if (menuOpen) {
    ModalBottomSheet(onDismissRequest = { menuOpen = false }) {
      Column(modifier = Modifier.padding(bottom = 20.dp)) {
        Text(
          text = task.fileName.substringAfterLast('/'),
          style = MaterialTheme.typography.titleMedium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        ListItem(
          headlineContent = { Text("Open / Play in Librix") },
          leadingContent = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
          modifier = Modifier.clickable {
            menuOpen = false
            onOpen()
          }
        )
        if (onOpenExternal != null) {
          ListItem(
            headlineContent = { Text("Open in Another App") },
            leadingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
            modifier = Modifier.clickable {
              menuOpen = false
              onOpenExternal()
            }
          )
        }
        if (onShareFile != null) {
          ListItem(
            headlineContent = { Text("Share File") },
            leadingContent = { Icon(Icons.Default.Share, contentDescription = null) },
            modifier = Modifier.clickable {
              menuOpen = false
              onShareFile()
            }
          )
        }
        if (onShowInfo != null) {
          ListItem(
            headlineContent = { Text("File Details & Location") },
            leadingContent = { Icon(Icons.Default.Info, contentDescription = null) },
            modifier = Modifier.clickable {
              menuOpen = false
              onShowInfo()
            }
          )
        }
        ListItem(
          headlineContent = { Text("Delete File", color = MaterialTheme.colorScheme.error) },
          leadingContent = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
          modifier = Modifier.clickable {
            menuOpen = false
            onDelete()
          }
        )
      }
    }
  }
}

@Composable
private fun StatPill(
  icon: ImageVector,
  text: String,
  highlighted: Boolean = false
) {
  Surface(
    color = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
    else MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(99.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(13.dp)
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
        color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveDownloadDetailsSheet(
  task: DownloadTaskEntity,
  liveStats: DownloadLiveStats?,
  onDismiss: () -> Unit,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit
) {
  val context = LocalContext.current
  val state = DownloadState.fromId(task.state)
  val cat = DownloadCategory.classify(task.fileName, task.format)
  val stats = liveStats
  val effectiveTotal = if (state == DownloadState.DOWNLOADING && (stats?.totalBytes ?: 0L) > 0L) {
    stats?.totalBytes ?: task.totalBytes
  } else {
    task.totalBytes
  }
  val effectiveDownloaded = if (state == DownloadState.DOWNLOADING && stats != null && stats.downloadedBytes >= 0L) {
    stats.downloadedBytes
  } else {
    task.downloadedBytes
  }
  val rawProgress = if (effectiveTotal > 0L) {
    (effectiveDownloaded.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
  } else 0f
  val animatedProgress by animateFloatAsState(
    targetValue = rawProgress,
    animationSpec = spring(stiffness = 280f),
    label = "sheet_progress"
  )
  val pct = (rawProgress * 100).toInt()
  val remainingBytes = (effectiveTotal - effectiveDownloaded).coerceAtLeast(0L)
  val speed = liveStats?.speedBytesPerSec?.takeIf { it > 0L } ?: task.speedBytesPerSec
  val eta = liveStats?.etaSeconds?.takeIf { it > 0L } ?: task.etaSeconds

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text(
        text = "Live Download Status",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        text = task.fileName.substringAfterLast('/'),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )

      LinearProgressIndicator(
        progress = { animatedProgress },
        strokeCap = StrokeCap.Round,
        modifier = Modifier
          .fillMaxWidth()
          .height(7.dp)
          .clip(RoundedCornerShape(99.dp))
      )

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          val liveMsg = stats?.statusMessage
          DiagRow("Status", when {
            state == DownloadState.DOWNLOADING && !liveMsg.isNullOrBlank() -> liveMsg
            state == DownloadState.DOWNLOADING && effectiveTotal > 0L -> "Downloading ($pct%)"
            else -> state.label
          })
          DiagRow("Downloaded", "${FormatUtils.formatBytes(effectiveDownloaded)}${if (effectiveTotal > 0L) " / ${FormatUtils.formatBytes(effectiveTotal)}" else ""}")
          if (effectiveTotal > 0L) DiagRow("Remaining", FormatUtils.formatBytes(remainingBytes))
          DiagRow("Current Speed", if (speed > 0L) FormatUtils.formatSpeed(speed) else "—")
          DiagRow("Estimated Time", if (eta > 0L) FormatUtils.formatEta(eta) else "—")
          HorizontalDivider()
          val threadsText = if (liveStats != null) {
            if (liveStats.maxThreads > 1 && liveStats.activeThreads > 1) {
              "${liveStats.activeThreads} / ${liveStats.maxThreads} parallel threads"
            } else {
              "1 thread (single stream)"
            }
          } else {
            if (state == DownloadState.DOWNLOADING) "1 thread active" else "Not connected"
          }
          DiagRow("Connected Threads", threadsText)
          DiagRow("Resume / Range", if (liveStats?.supportsRange == true || task.supportsRange) "Supported" else "Not supported")
          DiagRow("Retry Attempt", "${liveStats?.retryAttempt ?: 0} / ${liveStats?.maxRetries ?: 0}")
          DiagRow("Category", cat.label)
          DiagRow("Destination", liveStats?.destinationHint?.ifBlank { "Downloads/Librix/${cat.folderName}" } ?: "Downloads/Librix/${cat.folderName}")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedButton(
          onClick = {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Download URL", task.downloadUrl))
            Toast.makeText(context, "Download link copied", Toast.LENGTH_SHORT).show()
          },
          modifier = Modifier.weight(1f)
        ) {
          Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Copy URL", maxLines = 1, softWrap = false)
        }
        when (state) {
          DownloadState.DOWNLOADING, DownloadState.QUEUED -> {
            Button(onClick = onPause, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Pause", maxLines = 1, softWrap = false)
            }
          }
          DownloadState.PAUSED -> {
            Button(onClick = onResume, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Resume", maxLines = 1, softWrap = false)
            }
          }
          else -> {
            Button(onClick = onRetry, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Retry", maxLines = 1, softWrap = false)
            }
          }
        }
      }
      TextButton(
        onClick = onCancel,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Cancel Download", color = MaterialTheme.colorScheme.error)
      }
    }
  }
}

@Composable
private fun DiagRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}
