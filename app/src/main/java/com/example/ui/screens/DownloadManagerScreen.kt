package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text("Download Manager") },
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
          text = { Text("Active (${active.size})") }
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("Completed (${completed.size})") }
        )
      }

      val list = if (selectedTab == 0) active else completed
      if (list.isEmpty()) {
        EmptyStateView(
          icon = if (selectedTab == 0) Icons.Default.Downloading else Icons.Default.DownloadDone,
          title = if (selectedTab == 0) "No active downloads" else "No completed downloads",
          subtitle = if (selectedTab == 0) {
            "Queued, downloading, paused, or failed tasks appear here."
          } else {
            "Finished offline books, audio, video, and files appear here."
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
              onOpen = { onOpenDownloadedTask(task) }
            )
          }
        }
      }
    }
  }
}

@Composable
fun DownloadTaskCard(
  task: DownloadTaskEntity,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit,
  onDelete: () -> Unit,
  onOpen: () -> Unit
) {
  val state = DownloadState.fromId(task.state)
  val progress = if (task.totalBytes > 0L) {
    (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
  } else 0f
  val pct = (progress * 100).toInt()

  val isCompleted = state == DownloadState.COMPLETED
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
          mediaType = "",
          contentDescription = task.fileName,
          modifier = Modifier
            .size(56.dp)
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
            text = "${task.format} • ${task.itemTitle}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(Modifier.height(4.dp))
          Surface(
            color = when (state) {
              DownloadState.COMPLETED -> MaterialTheme.colorScheme.primaryContainer
              DownloadState.FAILED -> MaterialTheme.colorScheme.errorContainer
              else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
            shape = RoundedCornerShape(6.dp)
          ) {
            Text(
              text = state.label + if (!task.supportsRange && state == DownloadState.PAUSED) " (No Range Resume)" else "",
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }
      }

      Spacer(Modifier.height(10.dp))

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
          if (task.totalBytes > 0L) {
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
              val lower = task.fileName.lowercase()
              val openIcon = when {
                lower.endsWith(".pdf") || lower.endsWith(".epub") -> Icons.AutoMirrored.Filled.MenuBook
                lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
                  lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp") -> Icons.Default.Image
                lower.endsWith(".mp3") || lower.endsWith(".ogg") || lower.endsWith(".flac") ||
                  lower.endsWith(".m4a") || lower.endsWith(".wav") || lower.endsWith(".opus") ||
                  lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".webm") ||
                  lower.endsWith(".ogv") || lower.endsWith(".m4v") -> Icons.Default.PlayArrow
                else -> Icons.Default.FolderOpen
              }
              IconButton(
                onClick = onOpen,
                modifier = Modifier.testTag("download_open_${task.id}")
              ) {
                Icon(openIcon, contentDescription = "Open or play file", tint = MaterialTheme.colorScheme.primary)
              }
              IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete file")
              }
            }
          }
        }
      }

      if (!task.errorMessage.isNullOrBlank()) {
        Text(
          text = task.errorMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error
        )
      }
    }
  }
}
