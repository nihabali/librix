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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.example.core.FormatUtils
import com.example.media.MediaPlaybackController
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.EmptyStateView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
  mediaController: MediaPlaybackController,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val state by mediaController.state.collectAsStateWithLifecycle()
  var showSpeedDialog by remember { mutableStateOf(false) }
  var showSleepDialog by remember { mutableStateOf(false) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text("Now Playing", maxLines = 1) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(onClick = { showSpeedDialog = true }) {
            Icon(Icons.Default.Speed, contentDescription = "Playback speed")
          }
          IconButton(onClick = { showSleepDialog = true }) {
            Icon(
              imageVector = Icons.Default.Bedtime,
              contentDescription = "Sleep timer",
              tint = if (state.sleepTimerRemainingSec != null) {
                MaterialTheme.colorScheme.primary
              } else MaterialTheme.colorScheme.onSurface
            )
          }
        }
      )
    }
  ) { innerPadding ->
    if (!state.hasActiveMedia) {
      EmptyStateView(
        icon = Icons.Default.GraphicEq,
        title = "Nothing playing",
        subtitle = "Select an audio recording or audiobook from Internet Archive to start listening.",
        modifier = Modifier.padding(innerPadding)
      )
      return@Scaffold
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      item {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          ArchiveThumbnail(
            url = state.thumbnailUrl,
            mediaType = "audio",
            contentDescription = state.itemTitle,
            modifier = Modifier
              .size(220.dp)
              .clip(RoundedCornerShape(20.dp))
          )
          Spacer(Modifier.height(16.dp))
          Text(
            text = state.trackTitle,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = "${state.itemTitle} • ${state.creator}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          state.sleepTimerRemainingSec?.let { sec ->
            Spacer(Modifier.height(6.dp))
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(99.dp)
            ) {
              Text(
                text = "Sleep timer: ${FormatUtils.formatDurationMs(sec * 1000L)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
              )
            }
          }
        }
      }

      // Seek bar
      item {
        val duration = state.durationMs.coerceAtLeast(1L)
        Column(modifier = Modifier.fillMaxWidth()) {
          Slider(
            value = state.positionMs.toFloat().coerceIn(0f, duration.toFloat()),
            onValueChange = { mediaController.seekTo(it.toLong()) },
            valueRange = 0f..duration.toFloat()
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = FormatUtils.formatDurationMs(state.positionMs),
              style = MaterialTheme.typography.labelSmall
            )
            Text(
              text = "${state.speed}x",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary
            )
            Text(
              text = FormatUtils.formatDurationMs(state.durationMs),
              style = MaterialTheme.typography.labelSmall
            )
          }
        }
      }

      // Transport Controls
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = { mediaController.toggleShuffle() }) {
            Icon(
              Icons.Default.Shuffle,
              contentDescription = "Shuffle",
              tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          IconButton(onClick = { mediaController.skipPrevious() }) {
            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous track")
          }
          IconButton(onClick = { mediaController.seekTo((state.positionMs - 10_000L).coerceAtLeast(0L)) }) {
            Icon(Icons.Default.Replay10, contentDescription = "Back 10 seconds")
          }
          FilledIconButton(
            onClick = { mediaController.togglePlayPause() },
            shape = CircleShape,
            modifier = Modifier.size(64.dp)
          ) {
            Icon(
              imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
              contentDescription = if (state.isPlaying) "Pause" else "Play",
              modifier = Modifier.size(32.dp)
            )
          }
          IconButton(onClick = { mediaController.seekTo(state.positionMs + 30_000L) }) {
            Icon(Icons.Default.Forward30, contentDescription = "Forward 30 seconds")
          }
          IconButton(onClick = { mediaController.skipNext() }) {
            Icon(Icons.Default.SkipNext, contentDescription = "Next track")
          }
          IconButton(onClick = { mediaController.cycleRepeatMode() }) {
            Icon(
              imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
              contentDescription = "Repeat mode",
              tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      // Playlist / Chapters
      if (state.playlist.size > 1) {
        item {
          Text(
            text = "Tracks & Chapters (${state.playlist.size})",
            style = MaterialTheme.typography.titleMedium
          )
        }
        itemsIndexed(state.playlist) { idx, track ->
          val active = idx == state.currentIndex
          Surface(
            color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { mediaController.jumpToIndex(idx) }
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "${idx + 1}.",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.width(28.dp)
              )
              Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
              )
              if (active) {
                Icon(
                  Icons.Default.GraphicEq,
                  contentDescription = "Currently playing",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }
        }
      }
    }

    if (showSpeedDialog) {
      val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
      AlertDialog(
        onDismissRequest = { showSpeedDialog = false },
        title = { Text("Playback Speed") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            speeds.forEach { spd ->
              OutlinedButton(
                onClick = {
                  mediaController.setPlaybackSpeed(spd)
                  showSpeedDialog = false
                },
                modifier = Modifier.fillMaxWidth()
              ) { Text("${spd}x") }
            }
          }
        },
        confirmButton = { TextButton(onClick = { showSpeedDialog = false }) { Text("Close") } }
      )
    }

    if (showSleepDialog) {
      val options = listOf<Int?>(null, 15, 30, 45, 60)
      AlertDialog(
        onDismissRequest = { showSleepDialog = false },
        title = { Text("Sleep Timer") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { min ->
              OutlinedButton(
                onClick = {
                  mediaController.setSleepTimer(min)
                  showSleepDialog = false
                },
                modifier = Modifier.fillMaxWidth()
              ) { Text(if (min == null) "Off" else "$min minutes") }
            }
          }
        },
        confirmButton = { TextButton(onClick = { showSleepDialog = false }) { Text("Close") } }
      )
    }
  }
}
