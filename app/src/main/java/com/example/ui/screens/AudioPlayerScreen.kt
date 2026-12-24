package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.ArtworkColorExtractor
import com.example.core.FormatUtils
import com.example.domain.model.ArchiveFile
import com.example.download.DownloadManagerController
import com.example.media.AudioTrackItem
import com.example.media.MediaPlaybackController
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.ui.components.AddTimestampBookmarkDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ExpressiveCookieShape
import com.example.ui.components.ExpressiveWavySeekBar
import com.example.ui.components.TimestampBookmarksSheet
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
  val viewConfig = LocalViewConfiguration.current

  var showSpeedSheet by remember { mutableStateOf(false) }
  var showSleepDialog by remember { mutableStateOf(false) }
  var showQueueSheet by remember { mutableStateOf(false) }
  var showMoreSheet by remember { mutableStateOf(false) }
  var showAddBookmarkDialog by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }
  var showJumpDialog by remember { mutableStateOf(false) }
  var showRemainingTime by remember { mutableStateOf(false) }
  var toastMsg by remember { mutableStateOf<String?>(null) }

  var isScrubbing by remember { mutableStateOf(false) }
  var scrubPositionMs by remember { mutableLongStateOf(0L) }
  var scrubStartMs by remember { mutableLongStateOf(0L) }

  var artworkDragX by remember { mutableFloatStateOf(0f) }
  var isArtworkDragging by remember { mutableStateOf(false) }
  var isHoldBoosting by remember { mutableStateOf(false) }
  var lastTrackIndex by remember { mutableIntStateOf(state.currentIndex) }
  var transitionDirection by remember { mutableIntStateOf(1) }

  val latestPlaylistSize by rememberUpdatedState(state.playlist.size)
  val latestSwipeEnabled by rememberUpdatedState(swipeArtworkToSkip)
  val latestHoldBoostSpeed by rememberUpdatedState(holdSpeedBoost)

  val playCookieShape = remember { ExpressiveCookieShape(lobes = 9, depthFraction = 0.082f) }
  val pausedSquircleShape = remember { RoundedCornerShape(26.dp) }

  LaunchedEffect(state.currentIndex) {
    if (state.currentIndex != lastTrackIndex) {
      transitionDirection = if (state.currentIndex > lastTrackIndex) 1 else -1
      lastTrackIndex = state.currentIndex
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      if (isHoldBoosting) {
        mediaController.stopHoldSpeedBoost()
      }
    }
  }

  val itemBookmarksFlow = remember(libraryRepository, state.identifier) {
    if (libraryRepository != null && state.identifier.isNotBlank()) {
      libraryRepository.observeBookmarksForItem(state.identifier)
    } else null
  }
  val allItemBookmarks =
    itemBookmarksFlow?.collectAsStateWithLifecycle(initialValue = emptyList())?.value ?: emptyList()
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
  val currentArtworkAccent = artworkAccent
  val targetAccent =
    if (dynamicArtworkColors && currentArtworkAccent != null) currentArtworkAccent else fallbackPrimary
  val accentColor by animateColorAsState(
    targetValue = targetAccent,
    animationSpec = tween(durationMillis = 480),
    label = "audio_artwork_accent"
  )
  val onAccentColor = remember(accentColor) {
    if (accentColor.luminance() > 0.56f) Color(0xFF111318) else Color.White
  }

  val bgBase = MaterialTheme.colorScheme.background
  val ambientBrush = remember(accentColor, bgBase, dynamicArtworkColors) {
    val topAlpha = if (dynamicArtworkColors) 0.28f else 0.14f
    val midAlpha = if (dynamicArtworkColors) 0.10f else 0.05f
    Brush.verticalGradient(
      colors = listOf(
        accentColor.copy(alpha = topAlpha),
        accentColor.copy(alpha = midAlpha),
        bgBase,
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
      // M3 Expressive Top Bar: tonal circular pills + center status capsule
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .height(60.dp)
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Surface(
          onClick = onBack,
          color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
          shape = CircleShape,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .testTag("audio_back_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.KeyboardArrowDown,
              contentDescription = "Minimize player",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(26.dp)
            )
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f),
          shape = CircleShape
        ) {
          Text(
            text = if (state.playlist.size > 1) {
              "TRACK ${state.currentIndex + 1} / ${state.playlist.size}"
            } else {
              "NOW PLAYING"
            },
            style = MaterialTheme.typography.labelSmall.copy(
              letterSpacing = 1.4.sp,
              fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
          )
        }

        Surface(
          onClick = { if (state.hasActiveMedia) showMoreSheet = true },
          enabled = state.hasActiveMedia,
          color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
          shape = CircleShape,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .testTag("audio_top_more_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.MoreVert,
              contentDescription = "More options",
              tint = if (state.hasActiveMedia) {
                MaterialTheme.colorScheme.onSurface
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
              },
              modifier = Modifier.size(22.dp)
            )
          }
        }
      }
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

      val swipeThresholdPx = with(density) { 80.dp.toPx() }
      val maxDragPx = with(density) { 132.dp.toPx() }
      val animatedDragX by animateFloatAsState(
        targetValue = if (isArtworkDragging) artworkDragX else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 380f),
        label = "artwork_swipe_x"
      )
      val artworkScale by animateFloatAsState(
        targetValue = when {
          isHoldBoosting -> 0.94f
          state.isPlaying -> 1.0f
          else -> 0.92f
        },
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 320f),
        label = "artwork_play_scale"
      )

      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .navigationBarsPadding()
      ) {
        val availableHeight = maxHeight
        val availableWidth = maxWidth
        val isCompactHeight = availableHeight < 600.dp
        val maxArtworkSize = minOf(
          (availableHeight * if (isCompactHeight) 0.39f else 0.45f).coerceIn(176.dp, 326.dp),
          (availableWidth - 44.dp).coerceAtLeast(176.dp)
        )

        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .heightIn(min = availableHeight)
            .padding(horizontal = 22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.SpaceBetween
        ) {
          Spacer(Modifier.height(if (isCompactHeight) 4.dp else 10.dp))

          // Hero Expressive Artwork Card (sharp 720px, organic 36.dp corners, zero spinning rings)
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(maxArtworkSize + 12.dp)
              .pointerInput(mediaController) {
                val touchSlop = viewConfig.touchSlop
                awaitEachGesture {
                  val down = awaitFirstDown(requireUnconsumed = false)
                  var dragStarted = false
                  var verticalScrollDetected = false
                  var crossedThreshold = false
                  var boostActivated = false
                  var pointerReleased = false

                  val boostJob = scope.launch {
                    delay(360L)
                    if (!dragStarted && !verticalScrollDetected && !pointerReleased && latestHoldBoostSpeed > 1.05f) {
                      boostActivated = true
                      isHoldBoosting = true
                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                      mediaController.startHoldSpeedBoost(latestHoldBoostSpeed)
                    }
                  }

                  try {
                    while (true) {
                      val event = awaitPointerEvent()
                      val active = event.changes.firstOrNull { it.id == down.id }
                      if (active == null || !active.pressed) {
                        pointerReleased = true
                        break
                      }

                      val totalDx = active.position.x - down.position.x
                      val totalDy = active.position.y - down.position.y

                      if (!dragStarted && !verticalScrollDetected && !boostActivated) {
                        if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx)) {
                          verticalScrollDetected = true
                          boostJob.cancel()
                          break
                        }
                        if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                          dragStarted = true
                          boostJob.cancel()
                          isArtworkDragging = true
                          crossedThreshold = false
                        }
                      }

                      if (dragStarted) {
                        active.consume()
                        val canSwipe = latestSwipeEnabled && latestPlaylistSize > 1
                        val damping = if (canSwipe) 0.85f else 0.22f
                        val clamped = (totalDx * damping).coerceIn(-maxDragPx, maxDragPx)
                        artworkDragX = clamped
                        if (canSwipe) {
                          val over = abs(clamped) >= swipeThresholdPx
                          if (over && !crossedThreshold) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                          }
                          crossedThreshold = over
                        }
                      }
                    }
                  } finally {
                    boostJob.cancel()
                    if (boostActivated) {
                      mediaController.stopHoldSpeedBoost()
                      isHoldBoosting = false
                    }
                    if (dragStarted) {
                      val finalDrag = artworkDragX
                      isArtworkDragging = false
                      artworkDragX = 0f
                      if (latestSwipeEnabled && latestPlaylistSize > 1) {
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
                    }
                  }
                }
              },
            contentAlignment = Alignment.Center
          ) {
            val dragProgress = (abs(animatedDragX) / swipeThresholdPx).coerceIn(0f, 1f)
            if (state.playlist.size > 1 && dragProgress > 0.08f) {
              val goingNext = animatedDragX < 0f
              Surface(
                color = accentColor.copy(alpha = 0.25f + dragProgress * 0.65f),
                shape = CircleShape,
                modifier = Modifier
                  .align(if (goingNext) Alignment.CenterEnd else Alignment.CenterStart)
                  .alpha(dragProgress)
              ) {
                Icon(
                  imageVector = if (goingNext) Icons.Default.SkipNext else Icons.Default.SkipPrevious,
                  contentDescription = null,
                  tint = onAccentColor,
                  modifier = Modifier.padding(10.dp).size(24.dp)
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
                (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { width -> dir * width / 5 }) togetherWith
                  (fadeOut(tween(180)) + slideOutHorizontally(tween(200)) { width -> -dir * width / 5 })
              },
              label = "artwork_track_transition"
            ) { (_, thumbUrl, titleText) ->
              AudioExpressiveArtwork(
                url = thumbUrl,
                contentDescription = titleText.ifBlank { state.trackTitle },
                accentColor = accentColor,
                modifier = Modifier
                  .size(maxArtworkSize)
                  .graphicsLayer {
                    scaleX = artworkScale
                    scaleY = artworkScale
                    translationX = animatedDragX
                    rotationZ = (animatedDragX / maxDragPx) * 4f
                    alpha = 1f - (abs(animatedDragX) / (maxDragPx * 3.4f)).coerceIn(0f, 0.28f)
                  }
              )
            }

            androidx.compose.animation.AnimatedVisibility(
              visible = isHoldBoosting,
              enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.88f),
              exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.88f),
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
            ) {
              Surface(
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.90f),
                shape = CircleShape
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.FastForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = "${formatSpeedLabel(holdSpeedBoost)} speed",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.inverseOnSurface
                  )
                }
              }
            }
          }

          Spacer(Modifier.height(if (isCompactHeight) 10.dp else 18.dp))

          // Expressive Track Info Row + Bookmark Squircle
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = state.trackTitle,
                  style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    lineHeight = 28.sp,
                    letterSpacing = (-0.3).sp
                  ),
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
                val primaryCreator = state.creator.ifBlank { state.itemTitle }
                if (primaryCreator.isNotBlank()) {
                  Spacer(Modifier.height(4.dp))
                  Text(
                    text = primaryCreator,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                if (state.itemTitle.isNotBlank() && state.itemTitle != primaryCreator) {
                  Spacer(Modifier.height(2.dp))
                  Text(
                    text = state.itemTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }

              if (libraryRepository != null) {
                val hasTrackBookmarks = trackBookmarks.isNotEmpty()
                Surface(
                  onClick = { showAddBookmarkDialog = true },
                  color = if (hasTrackBookmarks) {
                    accentColor.copy(alpha = 0.18f)
                  } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                  },
                  shape = RoundedCornerShape(16.dp),
                  modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .testTag("audio_add_bookmark_btn")
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = if (hasTrackBookmarks) {
                        Icons.Default.Bookmark
                      } else {
                        Icons.Default.BookmarkAdd
                      },
                      contentDescription = if (hasTrackBookmarks) {
                        "Add timestamp bookmark (${trackBookmarks.size} saved)"
                      } else {
                        "Bookmark current timestamp"
                      },
                      tint = if (hasTrackBookmarks) {
                        accentColor
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                      modifier = Modifier.size(22.dp)
                    )
                  }
                }
              }
            }

            // Active status pills strip (shown only when active)
            val hasBadges = state.sleepTimerRemainingSec != null ||
              state.sleepAtEndOfTrack ||
              state.abPointAMs != null ||
              state.skipSilenceEnabled ||
              state.loudnessBoostDb > 0 ||
              abs(state.pitch - 1.0f) > 0.02f

            if (hasBadges) {
              Spacer(Modifier.height(10.dp))
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                when {
                  state.sleepAtEndOfTrack -> {
                    Surface(
                      color = MaterialTheme.colorScheme.secondaryContainer,
                      shape = CircleShape,
                      onClick = { showSleepDialog = true }
                    ) {
                      Text(
                        text = "Sleep • End of track",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                      )
                    }
                  }
                  state.sleepTimerRemainingSec != null -> {
                    val sec = state.sleepTimerRemainingSec ?: 0
                    Surface(
                      color = MaterialTheme.colorScheme.secondaryContainer,
                      shape = CircleShape,
                      onClick = { showSleepDialog = true }
                    ) {
                      Text(
                        text = "Sleep • ${FormatUtils.formatDurationMs(sec * 1000L)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                      )
                    }
                  }
                }
                val pointA = state.abPointAMs
                if (pointA != null) {
                  val pointB = state.abPointBMs
                  Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = CircleShape,
                    onClick = { mediaController.clearAbLoop() }
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                      val label = if (pointB != null) {
                        "Loop ${FormatUtils.formatDurationMs(pointA)}–${FormatUtils.formatDurationMs(pointB)}"
                      } else {
                        "A: ${FormatUtils.formatDurationMs(pointA)}"
                      }
                      Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                      )
                      Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear loop",
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                      )
                    }
                  }
                }
                if (state.skipSilenceEnabled) {
                  Surface(
                    color = accentColor.copy(alpha = 0.14f),
                    shape = CircleShape,
                    onClick = { showMoreSheet = true }
                  ) {
                    Text(
                      text = "Skip silence",
                      style = MaterialTheme.typography.labelSmall,
                      color = accentColor,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                  }
                }
                if (state.loudnessBoostDb > 0) {
                  Surface(
                    color = accentColor.copy(alpha = 0.14f),
                    shape = CircleShape,
                    onClick = { showMoreSheet = true }
                  ) {
                    Text(
                      text = "+${state.loudnessBoostDb} dB",
                      style = MaterialTheme.typography.labelSmall,
                      color = accentColor,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                  }
                }
                if (abs(state.pitch - 1.0f) > 0.02f) {
                  Surface(
                    color = accentColor.copy(alpha = 0.14f),
                    shape = CircleShape,
                    onClick = { showSpeedSheet = true }
                  ) {
                    Text(
                      text = "Pitch ${formatPitchLabel(state.pitch)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = accentColor,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                  }
                }
              }
            }
          }

          Spacer(Modifier.height(if (isCompactHeight) 8.dp else 14.dp))

          // Signature Material 3 Expressive Thick Wavy SeekBar
          val duration = state.durationMs.coerceAtLeast(1L)
          val displayPosMs = if (isScrubbing) scrubPositionMs else state.positionMs
          Column(modifier = Modifier.fillMaxWidth()) {
            ExpressiveWavySeekBar(
              positionMs = displayPosMs,
              bufferedMs = state.bufferedMs,
              durationMs = duration,
              isPlaying = state.isPlaying,
              isScrubbing = isScrubbing,
              scrubStartMs = scrubStartMs,
              bookmarkPositionsMs = bookmarkPositionsMs,
              activeColor = accentColor,
              bufferedColor = accentColor.copy(alpha = 0.28f),
              inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
              thumbColor = accentColor,
              bookmarkColor = accentColor,
              bookmarkStrokeColor = MaterialTheme.colorScheme.surface,
              previewBgColor = MaterialTheme.colorScheme.inverseSurface,
              previewTextColor = MaterialTheme.colorScheme.inverseOnSurface,
              previewDeltaColor = accentColor,
              abPointAMs = state.abPointAMs,
              abPointBMs = state.abPointBMs,
              loopColor = MaterialTheme.colorScheme.tertiary,
              restingTrackHeight = 6.dp,
              scrubbingTrackHeight = 8.dp,
              waveAmplitude = 3.2.dp,
              waveLength = 30.dp,
              onScrubStart = { target ->
                isScrubbing = true
                scrubStartMs = state.positionMs
                scrubPositionMs = target
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              },
              onScrubChange = { target -> scrubPositionMs = target },
              onScrubFinished = { target ->
                isScrubbing = false
                mediaController.seekTo(target)
              },
              semanticsLabel = "Audio seek bar",
              modifier = Modifier
                .fillMaxWidth()
                .testTag("audio_seek_slider")
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = FormatUtils.formatDurationMs(displayPosMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              val endLabel = if (showRemainingTime && state.durationMs > 0L) {
                "-${FormatUtils.formatDurationMs((state.durationMs - displayPosMs).coerceAtLeast(0L))}"
              } else {
                FormatUtils.formatDurationMs(state.durationMs)
              }
              Box(
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { showRemainingTime = !showRemainingTime }
                  .padding(horizontal = 4.dp, vertical = 2.dp),
                contentAlignment = Alignment.CenterEnd
              ) {
                Text(
                  text = endLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }

          Spacer(Modifier.height(if (isCompactHeight) 6.dp else 12.dp))

          // Iconic Material 3 Expressive Transport Row:
          // Shuffle | Squircle Prev | Cookie/Pill Play-Pause | Squircle Next | Repeat
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Surface(
              onClick = { mediaController.toggleShuffle() },
              color = if (state.shuffleEnabled) {
                accentColor.copy(alpha = 0.20f)
              } else {
                Color.Transparent
              },
              shape = CircleShape,
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.Shuffle,
                  contentDescription = if (state.shuffleEnabled) "Shuffle on" else "Shuffle off",
                  tint = if (state.shuffleEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(22.dp)
                )
              }
            }

            Surface(
              onClick = {
                transitionDirection = -1
                mediaController.skipPrevious()
              },
              color = MaterialTheme.colorScheme.surfaceContainerHighest,
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(20.dp))
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.SkipPrevious,
                  contentDescription = "Previous track",
                  tint = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(30.dp)
                )
              }
            }

            val heroShape = if (state.isPlaying) playCookieShape else pausedSquircleShape
            val heroScale by animateFloatAsState(
              targetValue = if (state.isPlaying) 1.04f else 1.0f,
              animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
              label = "hero_play_scale"
            )
            Surface(
              onClick = { mediaController.togglePlayPause() },
              color = accentColor,
              contentColor = onAccentColor,
              shape = heroShape,
              modifier = Modifier
                .size(82.dp)
                .graphicsLayer {
                  scaleX = heroScale
                  scaleY = heroScale
                }
                .clip(heroShape)
                .testTag("audio_play_pause_btn")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                  contentDescription = if (state.isPlaying) "Pause" else "Play",
                  modifier = Modifier.size(38.dp)
                )
              }
            }

            Surface(
              onClick = {
                transitionDirection = 1
                mediaController.skipNext()
              },
              color = MaterialTheme.colorScheme.surfaceContainerHighest,
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(20.dp))
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.SkipNext,
                  contentDescription = "Next track",
                  tint = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(30.dp)
                )
              }
            }

            val repeatActive = state.repeatMode != Player.REPEAT_MODE_OFF
            Surface(
              onClick = { mediaController.cycleRepeatMode() },
              color = if (repeatActive) {
                accentColor.copy(alpha = 0.20f)
              } else {
                Color.Transparent
              },
              shape = CircleShape,
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                    Icons.Default.RepeatOne
                  } else {
                    Icons.Default.Repeat
                  },
                  contentDescription = when (state.repeatMode) {
                    Player.REPEAT_MODE_ONE -> "Repeat one"
                    Player.REPEAT_MODE_ALL -> "Repeat all"
                    else -> "Repeat off"
                  },
                  tint = if (repeatActive) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(22.dp)
                )
              }
            }
          }

          Spacer(Modifier.height(if (isCompactHeight) 10.dp else 16.dp))

          // Compact Material 3 bottom action row — clean, open, no heavy outer box
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = if (isCompactHeight) 8.dp else 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            ExpressiveDockItem(
              icon = Icons.AutoMirrored.Filled.QueueMusic,
              label = "Queue",
              active = showQueueSheet,
              showDot = state.playlist.size > 1 && !showQueueSheet,
              accentColor = accentColor,
              onClick = { showQueueSheet = true },
              modifier = Modifier.testTag("audio_queue_btn")
            )
            val speedActive = abs(state.speed - 1.0f) > 0.04f || abs(state.pitch - 1.0f) > 0.02f
            ExpressiveDockItem(
              icon = Icons.Default.Speed,
              label = if (abs(state.speed - 1.0f) > 0.04f) formatSpeedLabel(state.speed) else "Speed",
              active = speedActive,
              showDot = false,
              accentColor = accentColor,
              onClick = { showSpeedSheet = true },
              modifier = Modifier.testTag("audio_speed_btn")
            )
            val remainingSec = state.sleepTimerRemainingSec
            val sleepActive = remainingSec != null || state.sleepAtEndOfTrack
            val sleepLabel = when {
              remainingSec != null -> {
                val mins = (remainingSec + 59) / 60
                "${mins}m"
              }
              state.sleepAtEndOfTrack -> "End"
              else -> "Sleep"
            }
            ExpressiveDockItem(
              icon = Icons.Default.Bedtime,
              label = sleepLabel,
              active = sleepActive,
              showDot = false,
              accentColor = accentColor,
              onClick = { showSleepDialog = true },
              modifier = Modifier.testTag("audio_timer_btn")
            )
            val moreActive = state.abPointAMs != null || state.skipSilenceEnabled || state.loudnessBoostDb > 0
            ExpressiveDockItem(
              icon = Icons.Default.MoreHoriz,
              label = "More",
              active = moreActive,
              showDot = moreActive,
              accentColor = accentColor,
              onClick = { showMoreSheet = true },
              modifier = Modifier.testTag("audio_more_btn")
            )
          }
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
        Surface(
          color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
          shape = CircleShape
        ) {
          Text(
            text = toastMsg.orEmpty(),
            color = MaterialTheme.colorScheme.inverseOnSurface,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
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
        onDismiss = { showSpeedSheet = false },
        accentColor = accentColor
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
        onDismiss = { showMoreSheet = false },
        accentColor = accentColor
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
        onDismiss = { showSleepDialog = false },
        accentColor = accentColor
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
private fun AudioExpressiveArtwork(
  url: String,
  contentDescription: String,
  accentColor: Color,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val shape = RoundedCornerShape(36.dp)
  var loadFailed by remember(url) { mutableStateOf(false) }

  Box(
    modifier = modifier
      .aspectRatio(1f)
      .shadow(elevation = 16.dp, shape = shape, clip = false)
      .clip(shape)
      .background(
        Brush.linearGradient(
          colors = listOf(
            accentColor.copy(alpha = 0.24f),
            MaterialTheme.colorScheme.surfaceContainerHighest
          )
        )
      ),
    contentAlignment = Alignment.Center
  ) {
    val showFallback = url.isBlank() || loadFailed
    if (showFallback) {
      Icon(
        imageVector = Icons.Default.GraphicEq,
        contentDescription = contentDescription,
        tint = accentColor.copy(alpha = 0.78f),
        modifier = Modifier.size(68.dp)
      )
    } else {
      val imageRequest = remember(url, context) {
        ImageRequest.Builder(context)
          .data(url)
          .size(720)
          .crossfade(true)
          .build()
      }
      AsyncImage(
        model = imageRequest,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        onError = { loadFailed = true },
        onSuccess = { loadFailed = false },
        modifier = Modifier.fillMaxSize()
      )
    }
  }
}

@Composable
private fun ExpressiveDockItem(
  icon: ImageVector,
  label: String,
  active: Boolean,
  showDot: Boolean,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
  ) {
    Surface(
      color = if (active) accentColor.copy(alpha = 0.14f) else Color.Transparent,
      shape = CircleShape
    ) {
      Row(
        modifier = Modifier
          .height(34.dp)
          .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        Box(contentAlignment = Alignment.TopEnd) {
          Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp)
          )
          if (showDot) {
            Box(
              modifier = Modifier
                .offset(x = 3.dp, y = (-2).dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(accentColor)
            )
          }
        }
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
          color = tint,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}
