package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.example.core.ArtworkColorExtractor
import com.example.core.FormatUtils
import com.example.domain.model.ArchiveFile
import com.example.download.DownloadManagerController
import com.example.media.AudioTrackItem
import com.example.media.MediaPlaybackController
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.ui.components.AddTimestampBookmarkDialog
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.EmptyStateView
import com.example.ui.components.TimestampBookmarksSheet
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
  mediaController: MediaPlaybackController,
  libraryRepository: LibraryRepository? = null,
  downloadManager: DownloadManagerController? = null,
  settingsDataStore: SettingsDataStore? = null,
  holdSpeedBoost: Float = 2.0f,
  dynamicArtworkColors: Boolean = true,
  audioSkipSeconds: Int = 15,
  swipeArtworkToSkip: Boolean = true,
  defaultSleepTimerMinutes: Int = 30,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val state by mediaController.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val haptic = LocalHapticFeedback.current
  val density = LocalDensity.current

  var showSpeedSheet by remember { mutableStateOf(false) }
  var showSleepDialog by remember { mutableStateOf(false) }
  var showQueueSheet by remember { mutableStateOf(false) }
  var showMoreSheet by remember { mutableStateOf(false) }
  var showAddBookmarkDialog by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }
  var showJumpDialog by remember { mutableStateOf(false) }
  var showRemainingTime by remember { mutableStateOf(false) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  // Seek scrubbing state so thumb follows drag smoothly without fighting the 250ms ticker
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubPositionMs by remember { mutableLongStateOf(0L) }
  var scrubStartMs by remember { mutableLongStateOf(0L) }

  // Artwork swipe skip state & track transition direction
  var artworkDragX by remember { mutableFloatStateOf(0f) }
  var isArtworkDragging by remember { mutableStateOf(false) }
  var crossedSwipeThreshold by remember { mutableStateOf(false) }
  var lastTrackIndex by remember { mutableIntStateOf(state.currentIndex) }
  var transitionDirection by remember { mutableIntStateOf(1) }

  LaunchedEffect(state.currentIndex) {
    if (state.currentIndex != lastTrackIndex) {
      transitionDirection = if (state.currentIndex > lastTrackIndex) 1 else -1
      lastTrackIndex = state.currentIndex
    }
  }

  val itemBookmarksFlow = remember(libraryRepository, state.identifier) {
    if (libraryRepository != null && state.identifier.isNotBlank()) {
      libraryRepository.observeBookmarksForItem(state.identifier)
    } else null
  }
  val allItemBookmarks = itemBookmarksFlow?.collectAsStateWithLifecycle(initialValue = emptyList())?.value ?: emptyList()
  val trackBookmarks = remember(allItemBookmarks, state.fileName) {
    allItemBookmarks.filter { it.fileName == state.fileName }.sortedBy { it.scrollOffset }
  }
  val bookmarkPositionsMs = remember(trackBookmarks) {
    trackBookmarks.map { it.scrollOffset.toLong().coerceAtLeast(0L) }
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

  fun shareTrack(track: AudioTrackItem) {
    val url = FormatUtils.detailsUrlFor(track.identifier)
    val share = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, track.title)
      putExtra(Intent.EXTRA_TEXT, "${track.title} — ${track.creator}\n$url")
    }
    context.startActivity(Intent.createChooser(share, "Share audio"))
  }

  fun downloadTrack(track: AudioTrackItem) {
    val dm = downloadManager ?: return
    scope.launch {
      dm.enqueueDownload(
        identifier = track.identifier,
        itemTitle = track.itemTitle,
        file = ArchiveFile(
          name = track.fileName,
          format = track.fileName.substringAfterLast('.', "MP3").uppercase(),
          sizeBytes = 0L,
          source = "original",
          title = track.title,
          track = null,
          lengthSeconds = null,
          md5 = null
        ),
        thumbnailUrl = track.thumbnailUrl
      )
      toastMsg = "Added to downloads"
    }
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
                color = accentColor,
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

      val swipeThresholdPx = with(density) { 84.dp.toPx() }
      val maxDragPx = with(density) { 140.dp.toPx() }
      val animatedDragX by animateFloatAsState(
        targetValue = if (isArtworkDragging) artworkDragX else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
        label = "artwork_swipe_x"
      )
      val artworkScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.90f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 320f),
        label = "artwork_play_scale"
      )

      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .navigationBarsPadding()
      ) {
        val availableHeight = maxHeight
        val isCompactHeight = availableHeight < 580.dp
        val maxArtworkSize = (availableHeight * if (isCompactHeight) 0.40f else 0.46f)
          .coerceIn(156.dp, 316.dp)

        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .heightIn(min = availableHeight)
            .padding(horizontal = 24.dp, vertical = 8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.SpaceBetween
        ) {
          // Artwork hero with subtle playing/paused spring scale, track crossfade/slide, & swipe skip
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(maxArtworkSize + 20.dp)
              .pointerInput(state.playlist.size, state.currentIndex, swipeArtworkToSkip) {
                val canSwipe = swipeArtworkToSkip && state.playlist.size > 1
                detectHorizontalDragGestures(
                  onDragStart = {
                    isArtworkDragging = true
                    crossedSwipeThreshold = false
                  },
                  onDragCancel = {
                    isArtworkDragging = false
                    artworkDragX = 0f
                    crossedSwipeThreshold = false
                  },
                  onDragEnd = {
                    val finalDrag = artworkDragX
                    isArtworkDragging = false
                    artworkDragX = 0f
                    crossedSwipeThreshold = false
                    if (canSwipe) {
                      when {
                        finalDrag <= -swipeThresholdPx -> {
                          transitionDirection = 1
                          mediaController.skipNext()
                        }
                        finalDrag >= swipeThresholdPx -> {
                          transitionDirection = -1
                          mediaController.skipPrevious()
                        }
                      }
                    }
                  },
                  onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    val damping = if (canSwipe) 0.85f else 0.25f
                    val next = (artworkDragX + dragAmount * damping).coerceIn(-maxDragPx, maxDragPx)
                    artworkDragX = next
                    if (canSwipe) {
                      val over = abs(next) >= swipeThresholdPx
                      if (over && !crossedSwipeThreshold) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                      }
                      crossedSwipeThreshold = over
                    }
                  }
                )
              },
            contentAlignment = Alignment.Center
          ) {
            val dragProgress = (abs(animatedDragX) / swipeThresholdPx).coerceIn(0f, 1f)
            if (state.playlist.size > 1 && dragProgress > 0.08f) {
              val goingNext = animatedDragX < 0f
              Surface(
                color = accentColor.copy(alpha = 0.22f + dragProgress * 0.55f),
                shape = CircleShape,
                modifier = Modifier
                  .align(if (goingNext) Alignment.CenterEnd else Alignment.CenterStart)
                  .padding(horizontal = 4.dp)
                  .alpha(dragProgress)
              ) {
                Icon(
                  imageVector = if (goingNext) Icons.Default.SkipNext else Icons.Default.SkipPrevious,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.padding(10.dp).size(26.dp)
                )
              }
            }

            AnimatedContent(
              targetState = Triple(
                "${state.identifier}::${state.fileName}",
                state.thumbnailUrl,
                state.itemTitle
              ),
              transitionSpec = {
                val dir = if (transitionDirection >= 0) 1 else -1
                (fadeIn(tween(260)) + slideInHorizontally(tween(280)) { width -> dir * width / 5 }) togetherWith
                  (fadeOut(tween(200)) + slideOutHorizontally(tween(220)) { width -> -dir * width / 5 })
              },
              label = "artwork_track_transition"
            ) { (_, thumbUrl, titleText) ->
              ArchiveThumbnail(
                url = thumbUrl,
                mediaType = "audio",
                contentDescription = titleText,
                modifier = Modifier
                  .widthIn(max = maxArtworkSize)
                  .fillMaxWidth(0.86f)
                  .aspectRatio(1f)
                  .graphicsLayer {
                    scaleX = artworkScale
                    scaleY = artworkScale
                    translationX = animatedDragX
                    rotationZ = (animatedDragX / maxDragPx) * 4.5f
                    alpha = 1f - (abs(animatedDragX) / (maxDragPx * 3.2f)).coerceIn(0f, 0.35f)
                  }
                  .shadow(elevation = 22.dp, shape = RoundedCornerShape(30.dp))
                  .clip(RoundedCornerShape(30.dp))
              )
            }
          }

          Spacer(Modifier.height(12.dp))

          // Track metadata + active status badges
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

            val hasBadges = state.sleepTimerRemainingSec != null ||
              state.sleepAtEndOfTrack ||
              state.abPointAMs != null ||
              state.skipSilenceEnabled ||
              state.loudnessBoostDb > 0 ||
              abs(state.pitch - 1.0f) > 0.02f

            if (hasBadges) {
              Spacer(Modifier.height(8.dp))
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                when {
                  state.sleepAtEndOfTrack -> {
                    Surface(
                      color = MaterialTheme.colorScheme.primaryContainer,
                      shape = CircleShape,
                      onClick = { showSleepDialog = true }
                    ) {
                      Text(
                        text = "Sleep • End of track",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                      )
                    }
                  }
                  state.sleepTimerRemainingSec != null -> {
                    val sec = state.sleepTimerRemainingSec!!
                    Surface(
                      color = MaterialTheme.colorScheme.primaryContainer,
                      shape = CircleShape,
                      onClick = { showSleepDialog = true }
                    ) {
                      Text(
                        text = "Sleep • ${FormatUtils.formatDurationMs(sec * 1000L)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                      )
                    }
                  }
                }
                if (state.abPointAMs != null) {
                  Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = CircleShape,
                    onClick = { mediaController.clearAbLoop() }
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                      val label = if (state.abPointBMs != null) {
                        "Loop ${FormatUtils.formatDurationMs(state.abPointAMs!!)}–${FormatUtils.formatDurationMs(state.abPointBMs!!)}"
                      } else {
                        "A: ${FormatUtils.formatDurationMs(state.abPointAMs!!)}"
                      }
                      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                      Icon(Icons.Default.Close, contentDescription = "Clear loop", modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                  }
                }
                if (state.skipSilenceEnabled) {
                  Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    shape = CircleShape,
                    onClick = { showMoreSheet = true }
                  ) {
                    Text(
                      text = "Skip silence",
                      style = MaterialTheme.typography.labelSmall,
                      color = accentColor,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                  }
                }
                if (state.loudnessBoostDb > 0) {
                  Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    shape = CircleShape,
                    onClick = { showMoreSheet = true }
                  ) {
                    Text(
                      text = "+${state.loudnessBoostDb} dB",
                      style = MaterialTheme.typography.labelSmall,
                      color = accentColor,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                  }
                }
                if (abs(state.pitch - 1.0f) > 0.02f) {
                  Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    shape = CircleShape,
                    onClick = { showSpeedSheet = true }
                  ) {
                    Text(
                      text = "Pitch ${formatPitchLabel(state.pitch)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = accentColor,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                  }
                }
              }
            }
          }

          Spacer(Modifier.height(12.dp))

          // Sleek custom buffered seekbar with A-B loop range & bookmark markers
          val duration = state.durationMs.coerceAtLeast(1L)
          val displayPosMs = if (isScrubbing) scrubPositionMs else state.positionMs
          Column(modifier = Modifier.fillMaxWidth()) {
            SleekAudioSeekBar(
              positionMs = displayPosMs,
              bufferedMs = state.bufferedMs,
              durationMs = duration,
              isScrubbing = isScrubbing,
              scrubStartMs = scrubStartMs,
              abPointAMs = state.abPointAMs,
              abPointBMs = state.abPointBMs,
              bookmarkPositionsMs = bookmarkPositionsMs,
              activeColor = accentColor,
              loopColor = MaterialTheme.colorScheme.tertiary,
              onScrubStart = { target ->
                isScrubbing = true
                scrubStartMs = state.positionMs
                scrubPositionMs = target
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              },
              onScrubChange = { target ->
                scrubPositionMs = target
              },
              onScrubFinished = { target ->
                isScrubbing = false
                mediaController.seekTo(target)
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("audio_seek_slider")
            )
            Spacer(Modifier.height(2.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = FormatUtils.formatDurationMs(displayPosMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Text(
                text = formatSpeedLabel(state.speed),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { showSpeedSheet = true }
                  .padding(horizontal = 8.dp, vertical = 2.dp)
              )
              val endLabel = if (showRemainingTime && state.durationMs > 0L) {
                "-${FormatUtils.formatDurationMs((state.durationMs - displayPosMs).coerceAtLeast(0L))}"
              } else {
                FormatUtils.formatDurationMs(state.durationMs)
              }
              Text(
                text = endLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { showRemainingTime = !showRemainingTime }
                  .padding(horizontal = 4.dp, vertical = 2.dp)
              )
            }
          }

          Spacer(Modifier.height(10.dp))

          // Hero Transport Row with Material 3 Expressive morphing Play/Pause squircle
          val playCorner by animateDpAsState(
            targetValue = if (state.isPlaying) 22.dp else 36.dp,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
            label = "play_btn_corner"
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = { mediaController.toggleShuffle() }) {
              Icon(
                Icons.Default.Shuffle,
                contentDescription = "Shuffle",
                tint = if (state.shuffleEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            IconButton(onClick = {
              transitionDirection = -1
              mediaController.skipPrevious()
            }) {
              Icon(Icons.Default.SkipPrevious, contentDescription = "Previous track", modifier = Modifier.size(32.dp))
            }
            FilledIconButton(
              onClick = { mediaController.togglePlayPause() },
              shape = RoundedCornerShape(playCorner),
              colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = accentColor,
                contentColor = Color.White
              ),
              modifier = Modifier
                .width(78.dp)
                .height(68.dp)
                .testTag("audio_play_pause_btn")
            ) {
              Icon(
                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (state.isPlaying) "Pause" else "Play",
                modifier = Modifier.size(38.dp)
              )
            }
            IconButton(onClick = {
              transitionDirection = 1
              mediaController.skipNext()
            }) {
              Icon(Icons.Default.SkipNext, contentDescription = "Next track", modifier = Modifier.size(32.dp))
            }
            IconButton(onClick = { mediaController.cycleRepeatMode() }) {
              Icon(
                imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                contentDescription = "Repeat mode",
                tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          Spacer(Modifier.height(14.dp))

          // Clean 4-item Expressive Utility Pill
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically
            ) {
              PlayerDockAction(
                icon = Icons.Default.Speed,
                label = formatSpeedLabel(state.speed),
                active = abs(state.speed - 1.0f) > 0.04f || abs(state.pitch - 1.0f) > 0.02f,
                accentColor = accentColor,
                onClick = { showSpeedSheet = true },
                modifier = Modifier.weight(1f).testTag("audio_speed_btn")
              )
              PlayerDockAction(
                icon = Icons.Default.Bedtime,
                label = "Timer",
                active = state.sleepTimerRemainingSec != null || state.sleepAtEndOfTrack,
                accentColor = accentColor,
                onClick = { showSleepDialog = true },
                modifier = Modifier.weight(1f).testTag("audio_timer_btn")
              )
              PlayerDockAction(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                label = if (state.playlist.size > 1) "Queue (${state.playlist.size})" else "Queue",
                active = showQueueSheet,
                accentColor = accentColor,
                onClick = { showQueueSheet = true },
                modifier = Modifier.weight(1f).testTag("audio_queue_btn")
              )
              PlayerDockAction(
                icon = Icons.Default.MoreHoriz,
                label = "More",
                active = state.abPointAMs != null || state.skipSilenceEnabled || state.loudnessBoostDb > 0,
                accentColor = accentColor,
                onClick = { showMoreSheet = true },
                modifier = Modifier.weight(1f).testTag("audio_more_btn")
              )
            }
          }

          Spacer(Modifier.height(8.dp))
        }
      }

      AnimatedVisibility(
        visible = toastMsg != null,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 72.dp)
      ) {
        LaunchedEffect(toastMsg) {
          if (toastMsg != null) {
            delay(1800L)
            toastMsg = null
          }
        }
        Surface(color = Color.Black.copy(alpha = 0.80f), shape = CircleShape) {
          Text(
            text = toastMsg.orEmpty(),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
          )
        }
      }
    }

    if (showQueueSheet) {
      AudioQueueSheet(
        playlist = state.playlist,
        currentIndex = state.currentIndex,
        accentColor = accentColor,
        canDownload = downloadManager != null,
        onJumpTo = { idx ->
          transitionDirection = if (idx >= state.currentIndex) 1 else -1
          mediaController.jumpToIndex(idx)
          showQueueSheet = false
        },
        onPlayNext = { idx ->
          mediaController.playNext(idx)
          toastMsg = "Moved to play next"
        },
        onMoveItem = { from, to -> mediaController.moveQueueItem(from, to) },
        onRemoveItem = { idx -> mediaController.removeQueueItem(idx) },
        onDownloadTrack = ::downloadTrack,
        onShareTrack = ::shareTrack,
        onStopAndClear = {
          showQueueSheet = false
          mediaController.stopAndClear()
          onBack()
        },
        onDismiss = { showQueueSheet = false }
      )
    }

    if (showSpeedSheet) {
      AudioSpeedAndBoostSheet(
        currentSpeed = state.speed,
        currentPitch = state.pitch,
        onSelectSpeed = { mediaController.setPlaybackSpeed(it) },
        onSelectPitch = { mediaController.setPlaybackPitch(it) },
        onReset = {
          mediaController.resetSpeedAndPitch()
          toastMsg = "Speed & pitch reset"
        },
        onDismiss = { showSpeedSheet = false }
      )
    }

    if (showMoreSheet) {
      val currentTrack = state.playlist.getOrNull(state.currentIndex)
      val skipMs = audioSkipSeconds.coerceIn(5, 60) * 1000L
      AudioMoreActionsSheet(
        state = state,
        bookmarksCount = trackBookmarks.size,
        canDownload = downloadManager != null && currentTrack != null,
        skipSeconds = audioSkipSeconds,
        onSkipBack10 = { mediaController.seekTo((state.positionMs - skipMs).coerceAtLeast(0L)) },
        onSkipForward30 = { mediaController.seekTo(state.positionMs + skipMs) },
        onToggleSkipSilence = { enabled ->
          mediaController.setSkipSilence(enabled)
          toastMsg = if (enabled) "Skip silence enabled" else "Skip silence off"
        },
        onChangeLoudnessBoostDb = { db ->
          mediaController.setLoudnessBoostDb(db)
        },
        onSetAbA = { mediaController.setAbPointA(); toastMsg = "Loop start A set" },
        onSetAbB = { mediaController.setAbPointB(); toastMsg = "Loop end B set" },
        onClearAb = { mediaController.clearAbLoop(); toastMsg = "Loop cleared" },
        onOpenBookmarks = { showBookmarksSheet = true },
        onOpenJumpToTime = { showJumpDialog = true },
        onDownloadCurrent = { currentTrack?.let(::downloadTrack) },
        onShareCurrent = { currentTrack?.let(::shareTrack) },
        onOpenExternal = {
          if (currentTrack != null) {
            runCatching {
              val parsedUri = Uri.parse(currentTrack.uri)
              val targetUri = if (parsedUri.scheme.equals("file", ignoreCase = true)) {
                val file = parsedUri.path?.let { File(it) } ?: return@runCatching
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
              } else {
                parsedUri
              }
              val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(targetUri, "audio/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
              }
              context.startActivity(Intent.createChooser(intent, "Open audio in another app"))
            }
          }
        },
        onDismiss = { showMoreSheet = false }
      )
    }

    if (showSleepDialog) {
      AudioSleepTimerDialog(
        sleepTimerRemainingSec = state.sleepTimerRemainingSec,
        sleepAtEndOfTrack = state.sleepAtEndOfTrack,
        defaultMinutes = defaultSleepTimerMinutes,
        onSelectMinutes = { min ->
          mediaController.setSleepTimer(min)
          toastMsg = if (min == null) "Sleep timer off" else "Sleep in $min min"
        },
        onSelectEndOfTrack = {
          mediaController.setSleepAtEndOfTrack()
          toastMsg = "Sleep at end of track"
        },
        onDismiss = { showSleepDialog = false }
      )
    }

    if (showJumpDialog) {
      JumpToTimeDialog(
        durationMs = state.durationMs,
        onJump = { ms -> mediaController.seekTo(ms) },
        onDismiss = { showJumpDialog = false }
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

@Composable
private fun SleekAudioSeekBar(
  positionMs: Long,
  bufferedMs: Long,
  durationMs: Long,
  isScrubbing: Boolean,
  scrubStartMs: Long,
  abPointAMs: Long?,
  abPointBMs: Long?,
  bookmarkPositionsMs: List<Long>,
  activeColor: Color,
  loopColor: Color,
  onScrubStart: (Long) -> Unit,
  onScrubChange: (Long) -> Unit,
  onScrubFinished: (Long) -> Unit,
  modifier: Modifier = Modifier
) {
  val safeDur = durationMs.coerceAtLeast(1L).toFloat()
  val fraction = (positionMs.toFloat() / safeDur).coerceIn(0f, 1f)
  val bufferedFraction = (bufferedMs.toFloat() / safeDur).coerceIn(fraction, 1f)
  val trackHeight by animateDpAsState(
    targetValue = if (isScrubbing) 7.dp else 4.dp,
    animationSpec = spring(dampingRatio = 0.78f, stiffness = 560f),
    label = "audio_seek_track_h"
  )
  val thumbRadius by animateDpAsState(
    targetValue = if (isScrubbing) 9.5.dp else 6.dp,
    animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
    label = "audio_seek_thumb_r"
  )
  var lastScrubTarget by remember { mutableLongStateOf(positionMs) }
  val density = LocalDensity.current
  val baseTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
  val bufferedTrackColor = activeColor.copy(alpha = 0.30f)
  val bookmarkDotColor = MaterialTheme.colorScheme.surface
  val thumbHaloColor = activeColor.copy(alpha = 0.24f)

  BoxWithConstraints(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .height(48.dp)
      .semantics {
        contentDescription = "Audio seek bar at ${FormatUtils.formatDurationMs(positionMs)} of ${FormatUtils.formatDurationMs(durationMs)}"
      }
  ) {
    val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
    val pillWidthPx = with(density) { 124.dp.toPx() }
    val thumbX = widthPx * fraction
    val clampedPillX = (thumbX - pillWidthPx / 2f).coerceIn(0f, (widthPx - pillWidthPx).coerceAtLeast(0f))

    // Floating timestamp preview pill above the active thumb while scrubbing
    AnimatedVisibility(
      visible = isScrubbing,
      enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.85f, animationSpec = spring(stiffness = 700f)),
      exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.85f),
      modifier = Modifier
        .align(Alignment.CenterStart)
        .offset { IntOffset(clampedPillX.roundToInt(), (-40).dp.roundToPx()) }
    ) {
      val deltaMs = positionMs - scrubStartMs
      val sign = if (deltaMs >= 0L) "+" else "-"
      Surface(
        color = Color.Black.copy(alpha = 0.86f),
        shape = CircleShape,
        border = BorderStroke(1.dp, activeColor.copy(alpha = 0.55f))
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = FormatUtils.formatDurationMs(positionMs),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
          )
          if (abs(deltaMs) >= 1000L) {
            Text(
              text = "$sign${FormatUtils.formatDurationMs(abs(deltaMs))}",
              color = activeColor,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(durationMs) {
          detectTapGestures { offset ->
            val pct = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            onScrubFinished((pct * safeDur).toLong())
          }
        }
        .pointerInput(durationMs) {
          detectHorizontalDragGestures(
            onDragStart = { offset ->
              val pct = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
              val target = (pct * safeDur).toLong()
              lastScrubTarget = target
              onScrubStart(target)
            },
            onDragEnd = { onScrubFinished(lastScrubTarget) },
            onDragCancel = { onScrubFinished(lastScrubTarget) },
            onHorizontalDrag = { change, _ ->
              change.consume()
              val pct = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
              val target = (pct * safeDur).toLong()
              lastScrubTarget = target
              onScrubChange(target)
            }
          )
        }
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val th = trackHeight.toPx()
        val cy = size.height / 2f
        val corner = CornerRadius(th / 2f, th / 2f)

        // Base inactive track
        drawRoundRect(
          color = baseTrackColor,
          topLeft = Offset(0f, cy - th / 2f),
          size = Size(size.width, th),
          cornerRadius = corner
        )

        // Buffered track
        if (bufferedFraction > 0f) {
          drawRoundRect(
            color = bufferedTrackColor,
            topLeft = Offset(0f, cy - th / 2f),
            size = Size(size.width * bufferedFraction, th),
            cornerRadius = corner
          )
        }

        // Active played track
        if (fraction > 0f) {
          drawRoundRect(
            color = activeColor,
            topLeft = Offset(0f, cy - th / 2f),
            size = Size(size.width * fraction, th),
            cornerRadius = corner
          )
        }

        // A-B Loop highlighted range overlay
        if (abPointAMs != null && durationMs > 0L) {
          val fracA = (abPointAMs.toFloat() / safeDur).coerceIn(0f, 1f)
          val xA = size.width * fracA
          if (abPointBMs != null && abPointBMs > abPointAMs) {
            val fracB = (abPointBMs.toFloat() / safeDur).coerceIn(fracA, 1f)
            val xB = size.width * fracB
            drawRoundRect(
              color = loopColor.copy(alpha = 0.72f),
              topLeft = Offset(xA, cy - th / 2f - 1.5.dp.toPx()),
              size = Size((xB - xA).coerceAtLeast(3.dp.toPx()), th + 3.dp.toPx()),
              cornerRadius = CornerRadius(th, th)
            )
            // End-point ticks for A & B
            drawCircle(
              color = loopColor,
              radius = 3.5.dp.toPx(),
              center = Offset(xA, cy)
            )
            drawCircle(
              color = loopColor,
              radius = 3.5.dp.toPx(),
              center = Offset(xB, cy)
            )
          } else {
            drawCircle(
              color = loopColor,
              radius = 4.dp.toPx(),
              center = Offset(xA, cy)
            )
          }
        }

        // Bookmark marker dots
        if (durationMs > 0L) {
          bookmarkPositionsMs.forEach { bmMs ->
            val bmFrac = (bmMs.toFloat() / safeDur).coerceIn(0f, 1f)
            val bx = size.width * bmFrac
            drawCircle(
              color = bookmarkDotColor,
              radius = 3.2.dp.toPx(),
              center = Offset(bx, cy)
            )
            drawCircle(
              color = activeColor,
              radius = 2.dp.toPx(),
              center = Offset(bx, cy)
            )
          }
        }

        // Thumb halo while scrubbing + main thumb
        val tr = thumbRadius.toPx()
        val tx = (size.width * fraction).coerceIn(tr, (size.width - tr).coerceAtLeast(tr))
        if (isScrubbing) {
          drawCircle(
            color = thumbHaloColor,
            radius = tr + 6.dp.toPx(),
            center = Offset(tx, cy)
          )
        }
        drawCircle(
          color = activeColor,
          radius = tr,
          center = Offset(tx, cy)
        )
        drawCircle(
          color = Color.White,
          radius = tr * 0.42f,
          center = Offset(tx, cy)
        )
      }
    }
  }
}

@Composable
private fun PlayerDockAction(
  icon: ImageVector,
  label: String,
  active: Boolean,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
  Surface(
    onClick = onClick,
    color = if (active) accentColor.copy(alpha = 0.12f) else Color.Transparent,
    shape = RoundedCornerShape(18.dp),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier
        .padding(vertical = 8.dp, horizontal = 4.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(21.dp)
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}
