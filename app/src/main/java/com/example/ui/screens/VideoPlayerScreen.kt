package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.core.FormatUtils
import com.example.database.ListeningProgressEntity
import com.example.repository.LibraryRepository
import com.example.ui.components.AddTimestampBookmarkDialog
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.TimestampBookmarksSheet
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DragGestureMode { NONE, BRIGHTNESS, VOLUME, SEEK }

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
  identifier: String,
  itemTitle: String,
  creator: String,
  fileName: String,
  localFilePath: String?,
  thumbnailUrl: String,
  subtitleFileNames: List<String>,
  defaultSpeed: Float,
  autoResume: Boolean,
  libraryRepository: LibraryRepository,
  onPauseBackgroundAudio: () -> Unit = {},
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivity() }
  val audioManager = remember(context) {
    context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  }
  val maxVolume = remember(audioManager) {
    audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
  }
  val scope = rememberCoroutineScope()

  // Player options & UI state
  var fullscreen by remember { mutableStateOf(false) }
  var isLandscape by remember { mutableStateOf(false) }
  var isLocked by remember { mutableStateOf(false) }
  var controlsVisible by remember { mutableStateOf(true) }
  var interactionTick by remember { mutableIntStateOf(0) }

  var speed by remember { mutableFloatStateOf(defaultSpeed) }
  var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
  var showSpeedDialog by remember { mutableStateOf(false) }
  var subtitlesEnabled by remember { mutableStateOf(subtitleFileNames.isNotEmpty()) }
  var isMuted by remember { mutableStateOf(false) }
  var isLooping by remember { mutableStateOf(false) }
  var audioOnlyMode by remember { mutableStateOf(false) }
  var showAddBookmarkDialog by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }

  val itemBookmarks by libraryRepository.observeBookmarksForItem(identifier)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val videoBookmarks = remember(itemBookmarks, fileName) {
    itemBookmarks.filter { it.fileName == fileName }.sortedBy { it.scrollOffset }
  }

  // Live playback state (with seek convergence guard to stop jumping back/forth)
  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(true) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var bufferedMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubPositionMs by remember { mutableLongStateOf(0L) }
  var pendingSeekTargetMs by remember { mutableStateOf<Long?>(null) }
  var pendingSeekSetAtMs by remember { mutableLongStateOf(0L) }

  // Gesture HUD states
  var containerSize by remember { mutableStateOf(IntSize.Zero) }
  var dragMode by remember { mutableStateOf(DragGestureMode.NONE) }
  var brightnessLevel by remember {
    val initial = activity?.window?.attributes?.screenBrightness
    mutableFloatStateOf(if (initial != null && initial >= 0f) initial else 0.6f)
  }
  var volumeFloat by remember {
    mutableFloatStateOf(
      audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
    )
  }
  var seekDeltaMs by remember { mutableLongStateOf(0L) }
  var seekTargetMs by remember { mutableLongStateOf(0L) }
  var doubleTapFeedback by remember { mutableIntStateOf(0) } // -10 or +10
  var doubleTapTick by remember { mutableIntStateOf(0) }

  val currentIsLocked by rememberUpdatedState(isLocked)
  val currentIsScrubbing by rememberUpdatedState(isScrubbing)
  val currentContainerSize by rememberUpdatedState(containerSize)
  val currentPositionMs by rememberUpdatedState(positionMs)
  val currentDurationMs by rememberUpdatedState(durationMs)

  val mediaUri = remember(identifier, fileName, localFilePath) {
    val local = localFilePath?.let { File(it) }
    if (local != null && local.exists()) Uri.fromFile(local)
    else Uri.parse(FormatUtils.downloadUrlFor(identifier, fileName))
  }

  val player = remember {
    val audioAttrs = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .build()
    ExoPlayer.Builder(context)
      .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
      .build()
  }

  fun commitSeek(targetMs: Long) {
    val safeTarget = if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)
    pendingSeekTargetMs = safeTarget
    pendingSeekSetAtMs = System.currentTimeMillis()
    positionMs = safeTarget
    player.seekTo(safeTarget)
  }

  // Keep player listener in sync
  DisposableEffect(player) {
    val listener = object : Player.Listener {
      override fun onIsPlayingChanged(playing: Boolean) {
        isPlaying = playing
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        isBuffering = playbackState == Player.STATE_BUFFERING
        val dur = player.duration
        if (dur > 0L) durationMs = dur
      }
    }
    player.addListener(listener)
    onDispose { player.removeListener(listener) }
  }

  LaunchedEffect(mediaUri, subtitlesEnabled) {
    val savedPos = if (positionMs > 0L) {
      positionMs
    } else if (autoResume) {
      libraryRepository.getListeningProgress(identifier, fileName)?.positionMs ?: 0L
    } else 0L

    val subtitleConfigs = if (subtitlesEnabled) {
      subtitleFileNames.map { subName ->
        val mime = if (subName.endsWith(".vtt", ignoreCase = true)) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
        MediaItem.SubtitleConfiguration.Builder(Uri.parse(FormatUtils.downloadUrlFor(identifier, subName)))
          .setMimeType(mime)
          .setLanguage("en")
          .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
          .build()
      }
    } else emptyList()

    val item = MediaItem.Builder()
      .setUri(mediaUri)
      .setSubtitleConfigurations(subtitleConfigs)
      .build()

    onPauseBackgroundAudio()
    player.setMediaItem(item, savedPos)
    player.setPlaybackSpeed(speed)
    player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    player.volume = if (isMuted) 0f else 1f
    player.prepare()
    player.playWhenReady = true
  }

  // Poll playback position smoothly without rubber-banding during seeks
  LaunchedEffect(player) {
    while (true) {
      val actualPos = player.currentPosition.coerceAtLeast(0L)
      bufferedMs = player.bufferedPosition.coerceAtLeast(actualPos)
      val dur = player.duration
      if (dur > 0L) durationMs = dur

      if (!currentIsScrubbing) {
        val pending = pendingSeekTargetMs
        if (pending != null) {
          val elapsed = System.currentTimeMillis() - pendingSeekSetAtMs
          if (abs(actualPos - pending) < 850L || elapsed > 1800L) {
            pendingSeekTargetMs = null
            positionMs = actualPos
          }
        } else {
          // Avoid tiny backward jitter when keyframes settle during streaming
          if (actualPos >= positionMs || positionMs - actualPos > 1500L) {
            positionMs = actualPos
          }
        }
      }
      delay(140L)
    }
  }

  // Auto-hide controls after 4 seconds of inactivity while playing
  LaunchedEffect(controlsVisible, isPlaying, isScrubbing, dragMode, interactionTick, showSpeedDialog, isLocked) {
    if (controlsVisible && isPlaying && !isScrubbing && dragMode == DragGestureMode.NONE && !showSpeedDialog && !isLocked) {
      delay(4000L)
      controlsVisible = false
    }
  }

  // Clear double-tap visual indicator
  LaunchedEffect(doubleTapTick) {
    if (doubleTapFeedback != 0) {
      delay(700L)
      doubleTapFeedback = 0
    }
  }

  // Sync system bars for fullscreen
  LaunchedEffect(fullscreen, activity) {
    val window = activity?.window ?: return@LaunchedEffect
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (fullscreen) {
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  // Sync orientation toggle
  LaunchedEffect(isLandscape, activity) {
    activity?.requestedOrientation = if (isLandscape) {
      ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
      ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
  }

  // Handle back press gracefully
  BackHandler {
    when {
      isLocked -> {
        controlsVisible = true
        interactionTick++
      }
      fullscreen || isLandscape -> {
        fullscreen = false
        isLandscape = false
      }
      else -> onBack()
    }
  }

  // Persist progress & restore window settings on exit
  DisposableEffect(Unit) {
    onDispose {
      val pos = player.currentPosition.coerceAtLeast(0L)
      val dur = player.duration.coerceAtLeast(0L)
      scope.launch {
        libraryRepository.saveListeningProgress(
          ListeningProgressEntity(
            identifier = identifier,
            itemTitle = itemTitle,
            fileName = fileName,
            creator = creator,
            positionMs = pos,
            durationMs = dur,
            mediaKind = "video",
            thumbnailUrl = thumbnailUrl
          )
        )
      }
      activity?.window?.let { window ->
        val attrs = window.attributes
        attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = attrs
        WindowCompat.getInsetsController(window, window.decorView)
          .show(WindowInsetsCompat.Type.systemBars())
      }
      activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      player.release()
    }
  }

  val aspectLabel = when (resizeMode) {
    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
    else -> "Fit"
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black)
      .onSizeChanged { containerSize = it }
      // Tap / double-tap gesture detector
      .pointerInput(Unit) {
        detectTapGestures(
          onTap = {
            controlsVisible = !controlsVisible
            interactionTick++
          },
          onDoubleTap = { offset ->
            if (currentIsLocked) {
              controlsVisible = true
              interactionTick++
              return@detectTapGestures
            }
            val w = currentContainerSize.width.toFloat().coerceAtLeast(1f)
            val ratio = offset.x / w
            when {
              ratio < 0.35f -> {
                val target = (positionMs - 10_000L).coerceAtLeast(0L)
                commitSeek(target)
                doubleTapFeedback = -10
                doubleTapTick++
              }
              ratio > 0.65f -> {
                val maxDur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                val target = (positionMs + 10_000L).coerceAtMost(maxDur)
                commitSeek(target)
                doubleTapFeedback = 10
                doubleTapTick++
              }
              else -> {
                if (player.isPlaying) player.pause() else player.play()
                controlsVisible = true
                interactionTick++
              }
            }
          }
        )
      }
      // VLC / MPV vertical brightness + volume & horizontal seek drag gestures
      .pointerInput(Unit) {
        var lockedAxis = DragGestureMode.NONE
        var startX = 0f
        var accumX = 0f
        var accumY = 0f
        var initialSeekPos = 0L
        var currentBrightness = brightnessLevel
        var currentVolume = volumeFloat

        detectDragGestures(
          onDragStart = { startOffset ->
            if (currentIsLocked) return@detectDragGestures
            lockedAxis = DragGestureMode.NONE
            startX = startOffset.x
            accumX = 0f
            accumY = 0f
            initialSeekPos = player.currentPosition.coerceAtLeast(0L)
            currentBrightness = activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: brightnessLevel
            currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
            volumeFloat = currentVolume
          },
          onDragEnd = {
            if (lockedAxis == DragGestureMode.SEEK && currentDurationMs > 0L) {
              commitSeek(seekTargetMs)
            }
            lockedAxis = DragGestureMode.NONE
            dragMode = DragGestureMode.NONE
            interactionTick++
          },
          onDragCancel = {
            lockedAxis = DragGestureMode.NONE
            dragMode = DragGestureMode.NONE
          },
          onDrag = { change, dragAmount ->
            if (currentIsLocked) return@detectDragGestures
            change.consume()
            accumX += dragAmount.x
            accumY += dragAmount.y

            val w = currentContainerSize.width.toFloat().coerceAtLeast(1f)
            val h = currentContainerSize.height.toFloat().coerceAtLeast(1f)

            if (lockedAxis == DragGestureMode.NONE && (abs(accumX) > 18f || abs(accumY) > 18f)) {
              lockedAxis = if (abs(accumX) > abs(accumY)) {
                DragGestureMode.SEEK
              } else if (startX < w / 2f) {
                DragGestureMode.BRIGHTNESS
              } else {
                DragGestureMode.VOLUME
              }
              dragMode = lockedAxis
            }

            when (lockedAxis) {
              DragGestureMode.BRIGHTNESS -> {
                val delta = -dragAmount.y / (h * 0.65f)
                currentBrightness = (currentBrightness + delta).coerceIn(0.02f, 1.0f)
                brightnessLevel = currentBrightness
                activity?.window?.let { win ->
                  val attrs = win.attributes
                  attrs.screenBrightness = currentBrightness
                  win.attributes = attrs
                }
              }
              DragGestureMode.VOLUME -> {
                val delta = -dragAmount.y / (h * 0.65f)
                currentVolume = (currentVolume + delta).coerceIn(0f, 1f)
                volumeFloat = currentVolume
                val targetStep = (currentVolume * maxVolume).roundToInt().coerceIn(0, maxVolume)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                if (targetStep > 0 && isMuted) {
                  isMuted = false
                  player.volume = 1f
                }
              }
              DragGestureMode.SEEK -> {
                val dur = currentDurationMs
                if (dur > 0L) {
                  val maxSwipeWindowMs = dur.coerceAtMost(180_000L).toFloat()
                  val deltaMs = (accumX / w * maxSwipeWindowMs).toLong()
                  val target = (initialSeekPos + deltaMs).coerceIn(0L, dur)
                  seekTargetMs = target
                  seekDeltaMs = target - initialSeekPos
                }
              }
              DragGestureMode.NONE -> Unit
            }
          }
        )
      }
  ) {
    // Video surface (custom Compose controller layered on top)
    AndroidView(
      factory = { ctx ->
        PlayerView(ctx).apply {
          this.player = player
          this.resizeMode = resizeMode
          useController = false
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
          )
        }
      },
      update = { view ->
        view.resizeMode = resizeMode
      },
      modifier = Modifier.fillMaxSize()
    )

    // Audio-Only mode overlay (keeps audio playing without video distraction)
    if (audioOnlyMode) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                Color(0xFF0E1014),
                Color.Black
              )
            )
          ),
        contentAlignment = Alignment.Center
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp),
          modifier = Modifier.padding(horizontal = 32.dp)
        ) {
          ArchiveThumbnail(
            url = thumbnailUrl,
            mediaType = "audio",
            contentDescription = itemTitle,
            modifier = Modifier
              .size(190.dp)
              .clip(RoundedCornerShape(24.dp))
          )
          Text(
            text = "Audio-Only Mode",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
          )
          Text(
            text = itemTitle,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
          )
        }
      }
    }

    // Always-visible subtle buffering spinner when controls are hidden
    if (isBuffering && !controlsVisible) {
      CircularProgressIndicator(
        color = Color.White,
        modifier = Modifier
          .align(Alignment.Center)
          .size(44.dp)
      )
    }

    // Gesture HUD: Brightness / Volume / Seek preview
    AnimatedVisibility(
      visible = dragMode != DragGestureMode.NONE,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.Center)
    ) {
      Surface(
        color = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(16.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
          when (dragMode) {
            DragGestureMode.BRIGHTNESS -> {
              val pct = (brightnessLevel * 100).roundToInt()
              Icon(
                imageVector = if (brightnessLevel < 0.35f) Icons.Default.BrightnessLow else Icons.Default.BrightnessHigh,
                contentDescription = "Brightness",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
              )
              Text("Brightness $pct%", color = Color.White, style = MaterialTheme.typography.titleSmall)
              LinearProgressIndicator(
                progress = { brightnessLevel },
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.28f),
                modifier = Modifier
                  .width(128.dp)
                  .height(6.dp)
              )
            }
            DragGestureMode.VOLUME -> {
              val pct = (volumeFloat * 100).roundToInt()
              Icon(
                imageVector = if (pct == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "Volume",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
              )
              Text("Volume $pct%", color = Color.White, style = MaterialTheme.typography.titleSmall)
              LinearProgressIndicator(
                progress = { volumeFloat },
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.28f),
                modifier = Modifier
                  .width(128.dp)
                  .height(6.dp)
              )
            }
            DragGestureMode.SEEK -> {
              val sign = if (seekDeltaMs >= 0L) "+" else "-"
              Icon(
                imageVector = if (seekDeltaMs >= 0L) Icons.Default.FastForward else Icons.Default.FastRewind,
                contentDescription = "Seeking",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
              )
              Text(
                text = FormatUtils.formatDurationMs(seekTargetMs),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
              )
              Text(
                text = "$sign${FormatUtils.formatDurationMs(abs(seekDeltaMs))}",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelMedium
              )
            }
            DragGestureMode.NONE -> Unit
          }
        }
      }
    }

    // Double-tap seek feedback pill
    AnimatedVisibility(
      visible = doubleTapFeedback != 0,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(if (doubleTapFeedback < 0) Alignment.CenterStart else Alignment.CenterEnd)
        .padding(horizontal = 36.dp)
    ) {
      Surface(
        color = Color.Black.copy(alpha = 0.65f),
        shape = CircleShape
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
          Icon(
            imageVector = if (doubleTapFeedback < 0) Icons.Default.Replay10 else Icons.Default.Forward10,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(30.dp)
          )
          Text(
            text = if (doubleTapFeedback < 0) "-10s" else "+10s",
            color = Color.White,
            style = MaterialTheme.typography.labelMedium
          )
        }
      }
    }

    // Locked controls overlay (shows only unlock button)
    AnimatedVisibility(
      visible = isLocked && controlsVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopStart)
        .statusBarsPadding()
        .padding(16.dp)
    ) {
      Surface(
        onClick = {
          isLocked = false
          controlsVisible = true
          interactionTick++
        },
        color = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(99.dp),
        modifier = Modifier.testTag("video_unlock_btn")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
          Icon(Icons.Default.Lock, contentDescription = "Unlock controls", tint = Color.White, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Tap to Unlock", color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    // Full VLC / MPV-style controls overlay
    AnimatedVisibility(
      visible = !isLocked && controlsVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize()
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Top scrim + bar
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .background(
              Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
              )
            )
            .then(if (fullscreen) Modifier else Modifier.statusBarsPadding())
            .padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = {
              if (fullscreen || isLandscape) {
                fullscreen = false
                isLandscape = false
              } else {
                onBack()
              }
            }) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = itemTitle,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              if (creator.isNotBlank()) {
                Text(
                  text = creator,
                  color = Color.White.copy(alpha = 0.75f),
                  style = MaterialTheme.typography.bodySmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
            if (subtitleFileNames.isNotEmpty()) {
              IconButton(onClick = {
                subtitlesEnabled = !subtitlesEnabled
                interactionTick++
              }) {
                Icon(
                  Icons.Default.ClosedCaption,
                  contentDescription = if (subtitlesEnabled) "Disable subtitles" else "Enable subtitles",
                  tint = if (subtitlesEnabled) MaterialTheme.colorScheme.primary else Color.White
                )
              }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
              IconButton(
                onClick = {
                  runCatching {
                    val params = PictureInPictureParams.Builder()
                      .setAspectRatio(Rational(16, 9))
                      .build()
                    controlsVisible = false
                    activity.enterPictureInPictureMode(params)
                  }
                },
                modifier = Modifier.testTag("video_pip_btn")
              ) {
                Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Picture-in-Picture", tint = Color.White, modifier = Modifier.size(21.dp))
              }
            }
            IconButton(
              onClick = {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                  setDataAndType(mediaUri, "video/*")
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {
                  context.startActivity(Intent.createChooser(intent, "Open video in…"))
                }
                interactionTick++
              },
              modifier = Modifier.testTag("video_open_external_btn")
            ) {
              Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in another app", tint = Color.White, modifier = Modifier.size(21.dp))
            }
            IconButton(
              onClick = {
                val shareUrl = FormatUtils.downloadUrlFor(identifier, fileName)
                val share = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, itemTitle)
                  putExtra(Intent.EXTRA_TEXT, "$itemTitle\n$shareUrl")
                }
                runCatching { context.startActivity(Intent.createChooser(share, "Share video")) }
                interactionTick++
              }
            ) {
              Icon(Icons.Default.Share, contentDescription = "Share video", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            IconButton(
              onClick = {
                isLandscape = !isLandscape
                interactionTick++
              },
              modifier = Modifier.testTag("video_rotate_btn")
            ) {
              Icon(
                Icons.Default.ScreenRotation,
                contentDescription = "Rotate screen",
                tint = if (isLandscape) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.size(21.dp)
              )
            }
            IconButton(
              onClick = {
                isLocked = true
                controlsVisible = true
                interactionTick++
              },
              modifier = Modifier.testTag("video_lock_btn")
            ) {
              Icon(Icons.Default.LockOpen, contentDescription = "Lock controls", tint = Color.White, modifier = Modifier.size(21.dp))
            }
          }
        }

        // Center playback controls (-10s, Play/Pause, +10s)
        Row(
          modifier = Modifier.align(Alignment.Center),
          horizontalArrangement = Arrangement.spacedBy(28.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            onClick = {
              val target = (positionMs - 10_000L).coerceAtLeast(0L)
              commitSeek(target)
              interactionTick++
            },
            color = Color.Black.copy(alpha = 0.45f),
            shape = CircleShape,
            modifier = Modifier.size(52.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Default.Replay10, contentDescription = "Rewind 10 seconds", tint = Color.White, modifier = Modifier.size(28.dp))
            }
          }

          Surface(
            onClick = {
              if (player.isPlaying) {
                player.pause()
              } else {
                onPauseBackgroundAudio()
                player.play()
              }
              interactionTick++
            },
            color = Color.Black.copy(alpha = 0.58f),
            shape = CircleShape,
            modifier = Modifier
              .size(68.dp)
              .testTag("video_play_pause_btn")
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (isBuffering) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
              } else {
                Icon(
                  imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                  contentDescription = if (isPlaying) "Pause" else "Play",
                  tint = Color.White,
                  modifier = Modifier.size(38.dp)
                )
              }
            }
          }

          Surface(
            onClick = {
              val maxDur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
              val target = (positionMs + 10_000L).coerceAtMost(maxDur)
              commitSeek(target)
              interactionTick++
            },
            color = Color.Black.copy(alpha = 0.45f),
            shape = CircleShape,
            modifier = Modifier.size(52.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(28.dp))
            }
          }
        }

        // Bottom scrim + sleek slim buffered seekbar + compact pill control strip
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
              )
            )
            .then(if (fullscreen) Modifier else Modifier.navigationBarsPadding())
            .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
          val sliderValue = if (isScrubbing) scrubPositionMs else positionMs
          val safeDuration = durationMs.coerceAtLeast(1L)

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(
              text = FormatUtils.formatDurationMs(sliderValue),
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Medium
            )
            SleekVideoSeekBar(
              positionMs = sliderValue,
              bufferedMs = bufferedMs,
              durationMs = safeDuration,
              isScrubbing = isScrubbing,
              activeColor = MaterialTheme.colorScheme.primary,
              onScrubChange = { target ->
                isScrubbing = true
                scrubPositionMs = target
                interactionTick++
              },
              onScrubFinished = { target ->
                isScrubbing = false
                commitSeek(target)
                interactionTick++
              },
              modifier = Modifier
                .weight(1f)
                .testTag("video_seek_slider")
            )
            Text(
              text = FormatUtils.formatDurationMs(durationMs),
              color = Color.White.copy(alpha = 0.8f),
              style = MaterialTheme.typography.labelSmall
            )
          }

          Spacer(Modifier.height(6.dp))

          // Compact centered pill bar so controls never spread awkwardly in landscape
          Surface(
            color = Color.Black.copy(alpha = 0.52f),
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
          ) {
            Row(
              modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(2.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              PlayerControlChip(
                icon = Icons.Default.Speed,
                label = "${speed}x",
                contentDescription = "Playback speed",
                onClick = { showSpeedDialog = true }
              )
              PlayerControlChip(
                icon = Icons.Default.AspectRatio,
                label = aspectLabel,
                contentDescription = "Aspect ratio",
                onClick = {
                  resizeMode = when (resizeMode) {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                  }
                  interactionTick++
                }
              )
              PlayerControlChip(
                icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                label = if (isMuted) "Muted" else "Sound",
                active = isMuted,
                contentDescription = if (isMuted) "Unmute" else "Mute",
                onClick = {
                  isMuted = !isMuted
                  player.volume = if (isMuted) 0f else 1f
                  interactionTick++
                }
              )
              PlayerControlChip(
                icon = if (isLooping) Icons.Default.RepeatOne else Icons.Default.Repeat,
                label = "Loop",
                active = isLooping,
                contentDescription = if (isLooping) "Disable loop" else "Enable loop",
                onClick = {
                  isLooping = !isLooping
                  player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                  interactionTick++
                }
              )
              PlayerControlChip(
                icon = if (audioOnlyMode) Icons.Default.Videocam else Icons.Default.Headphones,
                label = if (audioOnlyMode) "Video" else "Audio",
                active = audioOnlyMode,
                contentDescription = if (audioOnlyMode) "Show video" else "Audio-only mode",
                onClick = {
                  audioOnlyMode = !audioOnlyMode
                  interactionTick++
                }
              )
              PlayerControlChip(
                icon = if (videoBookmarks.isNotEmpty()) Icons.Default.Bookmark else Icons.Default.BookmarkAdd,
                label = if (videoBookmarks.isNotEmpty()) "${videoBookmarks.size}" else "Mark",
                active = videoBookmarks.isNotEmpty(),
                contentDescription = "Timestamp bookmarks",
                onClick = {
                  if (videoBookmarks.isEmpty()) showAddBookmarkDialog = true
                  else showBookmarksSheet = true
                  interactionTick++
                }
              )
              PlayerControlChip(
                icon = if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                label = if (fullscreen) "Exit" else "Full",
                active = fullscreen,
                contentDescription = if (fullscreen) "Exit fullscreen" else "Enter fullscreen",
                onClick = {
                  fullscreen = !fullscreen
                  interactionTick++
                }
              )
            }
          }
        }
      }
    }

    if (showSpeedDialog) {
      val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f)
      AlertDialog(
        onDismissRequest = { showSpeedDialog = false },
        title = { Text("Playback Speed") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            speeds.forEach { spd ->
              OutlinedButton(
                onClick = {
                  speed = spd
                  player.setPlaybackSpeed(spd)
                  showSpeedDialog = false
                },
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = if (spd == speed) "${spd}x (Active)" else "${spd}x",
                  fontWeight = if (spd == speed) FontWeight.Bold else FontWeight.Normal
                )
              }
            }
          }
        },
        confirmButton = {
          TextButton(onClick = { showSpeedDialog = false }) { Text("Close") }
        }
      )
    }

    if (showAddBookmarkDialog) {
      val savedPos = positionMs
      AddTimestampBookmarkDialog(
        positionMs = savedPos,
        onDismiss = { showAddBookmarkDialog = false },
        onSave = { note ->
          scope.launch {
            libraryRepository.addBookmark(
              identifier = identifier,
              itemTitle = itemTitle,
              fileName = fileName,
              positionLabel = FormatUtils.formatDurationMs(savedPos),
              pageOrChapter = 0,
              scrollOffset = savedPos.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
              note = note
            )
          }
          showAddBookmarkDialog = false
        }
      )
    }

    if (showBookmarksSheet) {
      TimestampBookmarksSheet(
        bookmarks = videoBookmarks,
        currentPositionMs = positionMs,
        onDismiss = { showBookmarksSheet = false },
        onAddNew = {
          showBookmarksSheet = false
          showAddBookmarkDialog = true
        },
        onSeekTo = { ms -> commitSeek(ms) },
        onDelete = { id -> scope.launch { libraryRepository.deleteBookmark(id) } }
      )
    }
  }
}

@Composable
private fun SleekVideoSeekBar(
  positionMs: Long,
  bufferedMs: Long,
  durationMs: Long,
  isScrubbing: Boolean,
  activeColor: Color,
  onScrubChange: (Long) -> Unit,
  onScrubFinished: (Long) -> Unit,
  modifier: Modifier = Modifier
) {
  val safeDur = durationMs.coerceAtLeast(1L).toFloat()
  val fraction = (positionMs.toFloat() / safeDur).coerceIn(0f, 1f)
  val bufferedFraction = (bufferedMs.toFloat() / safeDur).coerceIn(fraction, 1f)
  val trackHeight by animateDpAsState(
    targetValue = if (isScrubbing) 5.5.dp else 3.5.dp,
    animationSpec = spring(),
    label = "seek_track_h"
  )
  val thumbRadius by animateDpAsState(
    targetValue = if (isScrubbing) 8.dp else 5.5.dp,
    animationSpec = spring(),
    label = "seek_thumb_r"
  )
  var lastScrubTarget by remember { mutableLongStateOf(positionMs) }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .height(34.dp)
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
            onScrubChange(target)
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

      // Base track
      drawRoundRect(
        color = Color.White.copy(alpha = 0.24f),
        topLeft = Offset(0f, cy - th / 2f),
        size = Size(size.width, th),
        cornerRadius = corner
      )
      // Buffered track
      if (bufferedFraction > 0f) {
        drawRoundRect(
          color = Color.White.copy(alpha = 0.42f),
          topLeft = Offset(0f, cy - th / 2f),
          size = Size(size.width * bufferedFraction, th),
          cornerRadius = corner
        )
      }
      // Played progress track
      val activeW = size.width * fraction
      if (activeW > 0f) {
        drawRoundRect(
          color = activeColor,
          topLeft = Offset(0f, cy - th / 2f),
          size = Size(activeW, th),
          cornerRadius = corner
        )
      }
      // Small glowing thumb
      val tr = thumbRadius.toPx()
      val cx = activeW.coerceIn(tr, (size.width - tr).coerceAtLeast(tr))
      drawCircle(color = activeColor.copy(alpha = 0.30f), radius = tr * 1.55f, center = Offset(cx, cy))
      drawCircle(color = Color.White, radius = tr, center = Offset(cx, cy))
    }
  }
}

@Composable
private fun PlayerControlChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  contentDescription: String,
  active: Boolean = false,
  onClick: () -> Unit
) {
  val tint = if (active) MaterialTheme.colorScheme.primary else Color.White
  Surface(
    onClick = onClick,
    color = if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent,
    shape = RoundedCornerShape(99.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .height(48.dp)
        .padding(horizontal = 9.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(17.dp)
      )
      Text(
        text = label,
        color = tint,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        softWrap = false
      )
    }
  }
}
