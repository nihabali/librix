package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.database.DownloadTaskEntity
import com.example.domain.model.DownloadCategory
import com.example.domain.model.DownloadState
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.EmptyStateView
import com.example.ui.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadManagerScreen(
  viewModel: LibraryViewModel,
  onBack: () -> Unit,
  onOpenDownloadedTask: (DownloadTaskEntity) -> Unit,
  modifier: Modifier = Modifier
) {
  val active by viewModel.activeDownloads.collectAsStateWithLifecycle()
  val completed by viewModel.completedDownloads.collectAsStateWithLifecycle()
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

      if (selectedTab == 1 && completed.isNotEmpty()) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(DownloadCategory.entries) { cat ->
            val count = if (cat == DownloadCategory.ALL) completed.size
            else completed.count { DownloadCategory.classify(it.fileName, it.format) == cat }
            if (cat == DownloadCategory.ALL || count > 0) {
              FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text("${cat.label} ($count)", maxLines = 1, softWrap = false) }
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
            "Queued, downloading, paused, or failed tasks appear here."
          } else {
            "Finished offline books, images, videos, audio, ZIP archives, and APKs appear organized here."
          }
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          items(list, key = { it.id }) { task ->
            DownloadTaskCard(
              task = task,
              onPause = { viewModel.pauseDownload(task.id) },
              onResume = { viewModel.resumeDownload(task.id) },
              onRetry = { viewModel.retryDownload(task.id) },
              onCancel = { viewModel.cancelDownload(task.id) },
              onDelete = { viewModel.deleteDownload(task.id) },
              onOpen = { onOpenDownloadedTask(task) },
              onOpenExternal = { viewModel.openDownloadExternally(task) },
              onShareFile = { viewModel.shareDownloadFile(task) },
              onShowInfo = { infoTask = task }
            )
          }
        }
      }
    }
  }

  infoTask?.let { task ->
    val cat = DownloadCategory.classify(task.fileName, task.format)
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
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadTaskCard(
  task: DownloadTaskEntity,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit,
  onDelete: () -> Unit,
  onOpen: () -> Unit,
  onOpenExternal: (() -> Unit)? = null,
  onShareFile: (() -> Unit)? = null,
  onShowInfo: (() -> Unit)? = null
) {
  val state = DownloadState.fromId(task.state)
  val category = DownloadCategory.classify(task.fileName, task.format)
  val progress = if (task.totalBytes > 0L) {
    (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
  } else 0f
  val pct = (progress * 100).toInt()
  val isCompleted = state == DownloadState.COMPLETED
  var menuOpen by remember { mutableStateOf(false) }

  Card(
    onClick = { if (isCompleted) onOpen() },
    enabled = isCompleted,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ),
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("download_task_${task.id}")
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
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
            .size(54.dp)
            .clip(RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = task.fileName.substringAfterLast('/'),
            style = MaterialTheme.typography.titleSmall,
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
          Spacer(Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
              color = when (state) {
                DownloadState.COMPLETED -> MaterialTheme.colorScheme.primaryContainer
                DownloadState.FAILED -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
              },
              shape = RoundedCornerShape(6.dp)
            ) {
              Text(
                text = state.label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
            if (!task.safUri.isNullOrBlank() && isCompleted) {
              Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(6.dp)
              ) {
                Text(
                  text = "Saved to Device",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  maxLines = 1,
                  softWrap = false,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }
          }
        }
      }

      Spacer(Modifier.height(8.dp))

      if (state == DownloadState.DOWNLOADING || state == DownloadState.PAUSED || state == DownloadState.QUEUED) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        val statsText = buildString {
          append(FormatUtils.formatBytes(task.downloadedBytes))
          if (task.totalBytes > 0L && !isCompleted) {
            append(" / ${FormatUtils.formatBytes(task.totalBytes)} ($pct%)")
          }
          if (state == DownloadState.DOWNLOADING && task.speedBytesPerSec > 0L) {
            append(" • ${FormatUtils.formatSpeed(task.speedBytesPerSec)}")
            if (task.etaSeconds > 0L) append(" • ${FormatUtils.formatEta(task.etaSeconds)}")
          }
        }
        Text(
          text = statsText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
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

      if (!task.errorMessage.isNullOrBlank()) {
        Text(
          text = task.errorMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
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
