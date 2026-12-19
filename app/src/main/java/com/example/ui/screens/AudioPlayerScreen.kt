package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.example.core.ArtworkColorExtractor
import com.example.core.FormatUtils
import com.example.media.MediaPlaybackController
import com.example.repository.LibraryRepository
import com.example.ui.components.AddTimestampBookmarkDialog
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.EmptyStateView
import com.example.ui.components.TimestampBookmarksSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
  mediaController: MediaPlaybackController,
  libraryRepository: LibraryRepository? = null,
  dynamicArtworkColors: Boolean = true,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val state by mediaController.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var showSpeedDialog by remember { mutableStateOf(false) }
  var showSleepDialog by remember { mutableStateOf(false) }
  var showQueueSheet by remember { mutableStateOf(false) }
  var showAddBookmarkDialog by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }

  val itemBookmarksFlow = remember(libraryRepository, state.identifier) {
    if (libraryRepository != null && state.identifier.isNotBlank()) {
      libraryRepository.observeBookmarksForItem(state.identifier)
    } else null
  }
  val allItemBookmarks = itemBookmarksFlow?.collectAsStateWithLifecycle(initialValue = emptyList())?.value ?: emptyList()
  val trackBookmarks = remember(allItemBookmarks, state.fileName) {
    allItemBookmarks.filter { it.fileName == state.fileName }.sortedBy { it.scrollOffset }
  }

  val fallbackPrimary = MaterialTheme.colorScheme.primary
  var artworkAccent by remember(state.thumbnailUrl) { mutableStateOf<Color?>(null) }
  LaunchedEffect(state.thumbnailUrl, dynamicArtworkColors) {
    artworkAccent = if (dynamicArtworkColors && state.thumbnailUrl.isNotBlank()) {
      ArtworkColorExtractor.extractAccent(context, state.thumbnailUrl)
    } else {
      null
    }
  }
  val targetAccent = if (dynamicArtworkColors && artworkAccent != null) artworkAccent!! else fallbackPrimary
  val accentColor by animateColorAsState(
    targetValue = targetAccent,
    animationSpec = tween(durationMillis = 480),
    label = "audio_artwork_accent"
  )

  val bgBase = MaterialTheme.colorScheme.background
  val ambientBrush = remember(accentColor, bgBase) {
    Brush.verticalGradient(
      colors = listOf(
        accentColor.copy(alpha = 0.28f),
        accentColor.copy(alpha = 0.08f),
        bgBase
      )
    )
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        title = {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "NOW PLAYING",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1
            )
            if (state.playlist.size > 1) {
              Text(
                text = "Track ${state.currentIndex + 1} of ${state.playlist.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
              )
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("audio_back_btn")) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Minimize player", modifier = Modifier.size(30.dp))
          }
        },
        actions = {
          if (libraryRepository != null && state.hasActiveMedia) {
            IconButton(
              onClick = { showAddBookmarkDialog = true },
              modifier = Modifier.testTag("audio_add_bookmark_btn")
            ) {
              Icon(
                imageVector = Icons.Default.BookmarkAdd,
                contentDescription = "Bookmark current timestamp",
                tint = accentColor
              )
            }
          }
          IconButton(
            onClick = {
              val url = FormatUtils.detailsUrlFor(state.identifier)
              val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, state.trackTitle)
                putExtra(Intent.EXTRA_TEXT, "${state.trackTitle} — ${state.creator}\n$url")
              }
              context.startActivity(Intent.createChooser(share, "Share audio"))
            }
          ) {
            Icon(Icons.Default.Share, contentDescription = "Share audio")
          }
        }
      )
    }
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(ambientBrush)
    ) {
      if (!state.hasActiveMedia) {
        EmptyStateView(
          icon = Icons.Default.GraphicEq,
          title = "Nothing playing",
          subtitle = "Pick an audio track or audiobook to start listening.",
          modifier = Modifier.padding(innerPadding)
        )
        return@Box
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        // Artwork hero (balanced and generously sized even for single-track items)
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
          contentAlignment = Alignment.Center
        ) {
          ArchiveThumbnail(
            url = state.thumbnailUrl,
            mediaType = "audio",
            contentDescription = state.itemTitle,
            modifier = Modifier
              .widthIn(max = 310.dp)
              .fillMaxWidth(0.86f)
              .aspectRatio(1f)
              .shadow(elevation = 18.dp, shape = RoundedCornerShape(28.dp))
              .clip(RoundedCornerShape(28.dp))
          )
        }

        Spacer(Modifier.height(14.dp))

        // Track metadata
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Text(
            text = state.trackTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = listOf(state.creator, state.itemTitle).filter { it.isNotBlank() }.distinct().joinToString(" • "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          state.sleepTimerRemainingSec?.let { sec ->
            Spacer(Modifier.height(8.dp))
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(99.dp)
            ) {
              Text(
                text = "Sleep timer • ${FormatUtils.formatDurationMs(sec * 1000L)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
              )
            }
          }
        }

        Spacer(Modifier.height(16.dp))

        // Seekbar + timestamps
        val duration = state.durationMs.coerceAtLeast(1L)
        Column(modifier = Modifier.fillMaxWidth()) {
          Slider(
            value = state.positionMs.toFloat().coerceIn(0f, duration.toFloat()),
            onValueChange = { mediaController.seekTo(it.toLong()) },
            valueRange = 0f..duration.toFloat(),
            colors = SliderDefaults.colors(
              thumbColor = accentColor,
              activeTrackColor = accentColor,
              inactiveTrackColor = accentColor.copy(alpha = 0.22f)
            )
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = FormatUtils.formatDurationMs(state.positionMs),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = "${state.speed}x",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.primary
            )
            Text(
              text = FormatUtils.formatDurationMs(state.durationMs),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Spacer(Modifier.height(10.dp))

        // Primary transport controls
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
            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous track", modifier = Modifier.size(30.dp))
          }
          FilledIconButton(
            onClick = { mediaController.togglePlayPause() },
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
              containerColor = accentColor,
              contentColor = Color.White
            ),
            modifier = Modifier.size(72.dp).testTag("audio_play_pause_btn")
          ) {
            Icon(
              imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
              contentDescription = if (state.isPlaying) "Pause" else "Play",
              modifier = Modifier.size(38.dp)
            )
          }
          IconButton(onClick = { mediaController.skipNext() }) {
            Icon(Icons.Default.SkipNext, contentDescription = "Next track", modifier = Modifier.size(30.dp))
          }
          IconButton(onClick = { mediaController.cycleRepeatMode() }) {
            Icon(
              imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
              contentDescription = "Repeat mode",
              tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Spacer(Modifier.height(12.dp))

        // Compact utility strip (open-source music player style)
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f),
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = { mediaController.seekTo((state.positionMs - 10_000L).coerceAtLeast(0L)) }) {
              Icon(Icons.Default.Replay10, contentDescription = "Back 10 seconds")
            }
            IconButton(onClick = { showSpeedDialog = true }) {
              Icon(Icons.Default.Speed, contentDescription = "Playback speed")
            }
            IconButton(onClick = { showSleepDialog = true }) {
              Icon(
                imageVector = Icons.Default.Bedtime,
                contentDescription = "Sleep timer",
                tint = if (state.sleepTimerRemainingSec != null) accentColor else MaterialTheme.colorScheme.onSurface
              )
            }
            if (libraryRepository != null) {
              IconButton(
                onClick = { showBookmarksSheet = true },
                modifier = Modifier.testTag("audio_bookmarks_btn")
              ) {
                Icon(
                  imageVector = Icons.Default.Bookmark,
                  contentDescription = "Timestamp bookmarks (${trackBookmarks.size})",
                  tint = if (trackBookmarks.isNotEmpty()) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            IconButton(
              onClick = {
                val track = state.playlist.getOrNull(state.currentIndex)
                if (track != null) {
                  runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                      setDataAndType(Uri.parse(track.uri), "audio/*")
                      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(intent, "Open audio in another app"))
                  }
                }
              }
            ) {
              Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in another app")
            }
            IconButton(onClick = { showQueueSheet = true }, modifier = Modifier.testTag("audio_queue_btn")) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = "View playlist queue (${state.playlist.size})",
                tint = if (state.playlist.size > 1) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            IconButton(onClick = { mediaController.seekTo(state.positionMs + 10_000L) }) {
              Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds")
            }
          }
        }

        Spacer(Modifier.height(8.dp))
      }
    }

    // Queue / Tracks Bottom Sheet
    if (showQueueSheet) {
      ModalBottomSheet(onDismissRequest = { showQueueSheet = false }) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "Queue (${state.playlist.size})",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold
            )
            TextButton(
              onClick = {
                showQueueSheet = false
                mediaController.stopAndClear()
                onBack()
              }
            ) {
              Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Stop & Clear")
            }
          }
          LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            itemsIndexed(state.playlist) { idx, track ->
              val active = idx == state.currentIndex
              Surface(
                color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    mediaController.jumpToIndex(idx)
                    showQueueSheet = false
                  }
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = "${idx + 1}.",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(28.dp)
                  )
                  Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                  )
                  if (active) {
                    Icon(
                      Icons.Default.GraphicEq,
                      contentDescription = "Playing",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (showSpeedDialog) {
      val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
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
      val options = listOf<Int?>(null, 15, 30, 45, 60, 90)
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

    if (showAddBookmarkDialog && libraryRepository != null) {
      val savedPos = state.positionMs
      AddTimestampBookmarkDialog(
        positionMs = savedPos,
        onDismiss = { showAddBookmarkDialog = false },
        onSave = { note ->
          scope.launch {
            libraryRepository.addBookmark(
              identifier = state.identifier,
              itemTitle = state.itemTitle,
              fileName = state.fileName,
              positionLabel = FormatUtils.formatDurationMs(savedPos),
              pageOrChapter = state.currentIndex,
              scrollOffset = savedPos.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
              note = note
            )
          }
          showAddBookmarkDialog = false
        }
      )
    }

    if (showBookmarksSheet && libraryRepository != null) {
      TimestampBookmarksSheet(
        bookmarks = trackBookmarks,
        currentPositionMs = state.positionMs,
        onDismiss = { showBookmarksSheet = false },
        onAddNew = {
          showBookmarksSheet = false
          showAddBookmarkDialog = true
        },
        onSeekTo = { ms -> mediaController.seekTo(ms) },
        onDelete = { id -> scope.launch { libraryRepository.deleteBookmark(id) } }
      )
    }
  }
}
