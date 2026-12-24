package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MimeTypes
import com.example.core.FormatUtils
import com.example.database.ListeningProgressEntity
import com.example.domain.model.VideoAspectMode
import com.example.player.ExoVideoEngine
import com.example.player.FallbackDecision
import com.example.player.UnifiedTrackOption
import com.example.player.VideoEngineListener
import com.example.player.VideoEngineSelector
import com.example.player.VideoEngineType
import com.example.player.VideoMediaSpec
import com.example.player.VideoPlaybackEngine
import com.example.player.VideoSubtitleSource
import com.example.player.VlcVideoEngine
import com.example.repository.LibraryRepository
import com.example.ui.components.AddTimestampBookmarkDialog
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.ExpressiveCookieShape
import com.example.ui.components.ExpressiveWavySeekBar
import com.example.ui.components.TimestampBookmarksSheet
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DragGestureMode { NONE, BRIGHTNESS, VOLUME, SEEK, SWIPE_EXIT }

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

private fun readInitialBrightness(context: Context, activity: Activity?): Float {
  val winBrightness = activity?.window?.attributes?.screenBrightness
  if (winBrightness != null && winBrightness >= 0f) {
    return winBrightness.coerceIn(0.02f, 1.0f)
  }
  return runCatching {
    val sys = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    (sys / 255f).coerceIn(0.02f, 1.0f)
  }.getOrDefault(0.5f)
}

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
  holdSpeedBoost: Float = 2.0f,
  autoResume: Boolean,
  videoSeekSkipSeconds: Int = 10,
  defaultAspectMode: VideoAspectMode = VideoAspectMode.FIT,
  autoRotateLandscape: Boolean = false,
  swipeBrightnessVolume: Boolean = true,
  horizontalSwipeSeek: Boolean = true,
  pinchToZoom: Boolean = true,
  swipeDownToClose: Boolean = true,
  autoEnableSubtitles: Boolean = true,
  rememberLastBrightness: Boolean = false,
  lastBrightness: Float = -1f,
  keepScreenAwake: Boolean = true,
  libraryRepository: LibraryRepository,
  onHoldSpeedBoostChange: (Float) -> Unit = {},
  onBrightnessChanged: (Float) -> Unit = {},
  onPauseBackgroundAudio: () -> Unit = {},
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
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
  var isLandscape by remember { mutableStateOf(autoRotateLandscape) }
  var isLocked by remember { mutableStateOf(false) }
  var controlsVisible by remember { mutableStateOf(true) }
  var interactionTick by remember { mutableIntStateOf(0) }
  var showRemainingTime by remember { mutableStateOf(false) }

  var speed by remember { mutableFloatStateOf(defaultSpeed) }
  var isHoldBoosting by remember { mutableStateOf(false) }
  var suppressTapFromBoost by remember { mutableStateOf(false) }
  var holdBoostJob by remember { mutableStateOf<Job?>(null) }
  val currentHoldBoost by rememberUpdatedState(holdSpeedBoost)
  val currentBaseSpeed by rememberUpdatedState(speed)

  var aspectMode by remember { mutableStateOf(defaultAspectMode) }
  var isMuted by remember { mutableStateOf(false) }
  var isLooping by remember { mutableStateOf(false) }
  var audioOnlyMode by remember { mutableStateOf(false) }

  // Tracks & dialogs/sheets
  var subtitlesEnabled by remember { mutableStateOf(autoEnableSubtitles && subtitleFileNames.isNotEmpty()) }
  var subtitleTracks by remember { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
  var selectedSubtitleId by remember { mutableStateOf<String?>(null) }
  var audioTracks by remember { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
  var selectedAudioId by remember { mutableStateOf<String?>(null) }
  var resolutionBadge by remember { mutableStateOf<String?>(null) }

  var sleepOption by remember { mutableStateOf<VideoSleepOption>(VideoSleepOption.Off) }
  var sleepRemainingSeconds by remember { mutableStateOf<Int?>(null) }

  var showSpeedDialog by remember { mutableStateOf(false) }
  var showSubtitleSheet by remember { mutableStateOf(false) }
  var showAudioTrackSheet by remember { mutableStateOf(false) }
  var showSleepSheet by remember { mutableStateOf(false) }
  var showMoreSheet by remember { mutableStateOf(false) }
  var showAddBookmarkDialog by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }

  val itemBookmarks by libraryRepository.observeBookmarksForItem(identifier)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val videoBookmarks = remember(itemBookmarks, fileName) {
    itemBookmarks.filter { it.fileName == fileName }.sortedBy { it.scrollOffset }
  }
  val bookmarkPositionsMs = remember(videoBookmarks) {
    videoBookmarks.map { it.scrollOffset.toLong().coerceAtLeast(0L) }
  }

  // Live playback state (with seek convergence guard to stop jumping back/forth)
  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(true) }
  var playbackEnded by remember { mutableStateOf(false) }
  var endedCountdown by remember { mutableStateOf<Int?>(null) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var bufferedMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubStartPosMs by remember { mutableLongStateOf(0L) }
  var scrubPositionMs by remember { mutableLongStateOf(0L) }
  var pendingSeekTargetMs by remember { mutableStateOf<Long?>(null) }
  var pendingSeekSetAtMs by remember { mutableLongStateOf(0L) }

  // Engine selection, fallback, and error recovery state
  val initialEngineType = remember(fileName, localFilePath) {
    VideoEngineSelector.initialEngineFor(fileName)
  }
  var activeEngineType by remember(identifier, fileName, localFilePath) {
    mutableStateOf(initialEngineType)
  }
  var triedVlcFallback by remember(identifier, fileName, localFilePath) {
    mutableStateOf(initialEngineType == VideoEngineType.LIBVLC)
  }
  var engineGeneration by remember(identifier, fileName, localFilePath) { mutableIntStateOf(0) }
  var resumePosForNextEngine by remember(identifier, fileName, localFilePath) {
    mutableStateOf<Long?>(null)
  }
  var autoPlayNextEngine by remember { mutableStateOf(true) }
  var playbackError by remember { mutableStateOf<String?>(null) }
  var engineNoticeBanner by remember { mutableStateOf<String?>(null) }
  var activeEngine by remember { mutableStateOf<VideoPlaybackEngine?>(null) }
  var lastKnownPosMs by remember { mutableLongStateOf(0L) }
  var lastKnownDurMs by remember { mutableLongStateOf(0L) }

  // Gesture HUD states
  var containerSize by remember { mutableStateOf(IntSize.Zero) }
  var dragMode by remember { mutableStateOf(DragGestureMode.NONE) }
  var brightnessLevel by remember {
    mutableFloatStateOf(
      if (rememberLastBrightness && lastBrightness in 0.02f..1.0f) {
        lastBrightness
      } else {
        readInitialBrightness(context, activity)
      }
    )
  }
  var volumeFloat by remember {
    mutableFloatStateOf(
      audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
    )
  }
  var seekDeltaMs by remember { mutableLongStateOf(0L) }
  var seekTargetMs by remember { mutableLongStateOf(0L) }
  var doubleTapAccumSec by remember { mutableIntStateOf(0) }
  var doubleTapTick by remember { mutableIntStateOf(0) }

  // Pinch-to-zoom state
  var targetZoomScale by remember { mutableFloatStateOf(1f) }
  var targetZoomOffsetX by remember { mutableFloatStateOf(0f) }
  var targetZoomOffsetY by remember { mutableFloatStateOf(0f) }
  val animatedZoomScale by animateFloatAsState(
    targetValue = targetZoomScale,
    animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
    label = "video_zoom_scale"
  )
  val animatedZoomOffsetX by animateFloatAsState(
    targetValue = targetZoomOffsetX,
    animationSpec = spring(dampingRatio = 0.85f, stiffness = 550f),
    label = "video_zoom_ox"
  )
  val animatedZoomOffsetY by animateFloatAsState(
    targetValue = targetZoomOffsetY,
    animationSpec = spring(dampingRatio = 0.85f, stiffness = 550f),
    label = "video_zoom_oy"
  )

  // Swipe-down-to-exit state (portrait non-locked)
  var rawExitOffsetY by remember { mutableFloatStateOf(0f) }
  val exitOffsetY by animateFloatAsState(
    targetValue = rawExitOffsetY,
    animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
    label = "video_exit_drag_y"
  )
  val exitThresholdPx = with(LocalDensity.current) { 145.dp.toPx() }
  val exitProgress = (exitOffsetY / exitThresholdPx.coerceAtLeast(1f)).coerceIn(0f, 1.3f)

  val currentIsLocked by rememberUpdatedState(isLocked)
  val currentIsScrubbing by rememberUpdatedState(isScrubbing)
  val currentContainerSize by rememberUpdatedState(containerSize)
  val currentPositionMs by rememberUpdatedState(positionMs)
  val currentDurationMs by rememberUpdatedState(durationMs)
  val currentIsPortrait by rememberUpdatedState(
    !isLandscape && !fullscreen && containerSize.height >= containerSize.width
  )
  val currentLooping by rememberUpdatedState(isLooping)
  val currentSleepOption by rememberUpdatedState(sleepOption)
  val currentSeekSkipSeconds by rememberUpdatedState(videoSeekSkipSeconds.coerceIn(5, 60))
  val currentSwipeBrightnessVolume by rememberUpdatedState(swipeBrightnessVolume)
  val currentHorizontalSwipeSeek by rememberUpdatedState(horizontalSwipeSeek)
  val currentPinchToZoom by rememberUpdatedState(pinchToZoom)
  val currentSwipeDownToClose by rememberUpdatedState(swipeDownToClose)
  val currentRememberLastBrightness by rememberUpdatedState(rememberLastBrightness)
  val currentOnBrightnessChanged by rememberUpdatedState(onBrightnessChanged)

  val isLocalMedia = remember(localFilePath) {
    val local = localFilePath?.let { File(it) }
    local != null && local.exists()
  }

  val resolvedSource = remember(identifier, fileName, localFilePath, isLocalMedia) {
    if (isLocalMedia && localFilePath != null) localFilePath
    else FormatUtils.downloadUrlFor(identifier, fileName)
  }

  val mediaUri = remember(resolvedSource, isLocalMedia) {
    if (isLocalMedia) Uri.fromFile(File(resolvedSource))
    else Uri.parse(resolvedSource)
  }

  val subtitleSources = remember(identifier, subtitleFileNames) {
    subtitleFileNames.mapIndexed { idx, subName ->
      val mime = if (subName.endsWith(".vtt", ignoreCase = true)) {
        MimeTypes.TEXT_VTT
      } else {
        MimeTypes.APPLICATION_SUBRIP
      }
      val displayName = subName.substringAfterLast('/').substringBeforeLast('.')
      VideoSubtitleSource(
        urlOrPath = FormatUtils.downloadUrlFor(identifier, subName),
        isLocal = false,
        label = displayName.ifBlank { "Subtitle ${idx + 1}" },
        mimeType = mime
      )
    }
  }

  val currentEngineType by rememberUpdatedState(activeEngineType)
  val currentTriedVlcFallback by rememberUpdatedState(triedVlcFallback)
  val currentAudioOnlyMode by rememberUpdatedState(audioOnlyMode)

  fun switchToEngine(
    targetType: VideoEngineType,
    resumeAtMs: Long,
    autoPlay: Boolean,
    notice: String? = null,
    resetFallbackFlag: Boolean = false
  ) {
    lastKnownPosMs = resumeAtMs.coerceAtLeast(0L)
    resumePosForNextEngine = lastKnownPosMs
    autoPlayNextEngine = autoPlay
    playbackError = null
    playbackEnded = false
    endedCountdown = null
    isBuffering = true
    if (resetFallbackFlag) {
      triedVlcFallback = targetType == VideoEngineType.LIBVLC
    } else if (targetType == VideoEngineType.LIBVLC) {
      triedVlcFallback = true
    }
    if (notice != null) {
      engineNoticeBanner = notice
    }
    activeEngineType = targetType
    engineGeneration++
  }

  fun retryPlayback() {
    val resumeAt = (activeEngine?.currentPositionMs ?: lastKnownPosMs).coerceAtLeast(0L)
    switchToEngine(
      targetType = initialEngineType,
      resumeAtMs = resumeAt,
      autoPlay = true,
      notice = null,
      resetFallbackFlag = true
    )
  }

  fun commitSeek(targetMs: Long) {
    val safeTarget = if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)
    pendingSeekTargetMs = safeTarget
    pendingSeekSetAtMs = System.currentTimeMillis()
    positionMs = safeTarget
    lastKnownPosMs = safeTarget
    if (playbackEnded) {
      playbackEnded = false
      endedCountdown = null
    }
    activeEngine?.seekTo(safeTarget)
  }

  fun replayVideo() {
    playbackEnded = false
    endedCountdown = null
    playbackError = null
    pendingSeekTargetMs = 0L
    pendingSeekSetAtMs = System.currentTimeMillis()
    positionMs = 0L
    lastKnownPosMs = 0L
    onPauseBackgroundAudio()
    activeEngine?.seekTo(0L)
    activeEngine?.play()
    controlsVisible = false
    interactionTick++
  }

  fun resetZoom() {
    targetZoomScale = 1f
    targetZoomOffsetX = 0f
    targetZoomOffsetY = 0f
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    interactionTick++
  }

  fun applySubtitleEnabled(enabled: Boolean, specificTrack: VideoTrackOption? = null) {
    subtitlesEnabled = enabled
    if (enabled && specificTrack != null) {
      selectedSubtitleId = specificTrack.id
      activeEngine?.selectSubtitleTrack(specificTrack)
    } else {
      activeEngine?.setSubtitlesEnabled(enabled)
    }
    interactionTick++
  }

  fun applyAudioTrack(track: VideoTrackOption) {
    selectedAudioId = track.id
    activeEngine?.selectAudioTrack(track)
    interactionTick++
  }

  fun enterPip() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
      runCatching {
        val builder = PictureInPictureParams.Builder()
          .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          builder.setAutoEnterEnabled(true)
        }
        controlsVisible = false
        activity.enterPictureInPictureMode(builder.build())
      }
    }
  }

  // Keep Android 12+ auto-PiP synced with active playback and reset when leaving screen
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activity != null) {
    LaunchedEffect(isPlaying, activity) {
      runCatching {
        val params = PictureInPictureParams.Builder()
          .setAspectRatio(Rational(16, 9))
          .setAutoEnterEnabled(isPlaying)
          .build()
        activity.setPictureInPictureParams(params)
      }
    }
    DisposableEffect(activity) {
      onDispose {
        runCatching {
          val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setAutoEnterEnabled(false)
            .build()
          activity.setPictureInPictureParams(params)
        }
      }
    }
  }

  fun openExternalVideo() {
    runCatching {
      val targetUri = if (mediaUri.scheme.equals("file", ignoreCase = true)) {
        val file = mediaUri.path?.let { File(it) } ?: return@runCatching
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      } else {
        mediaUri
      }
      val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(targetUri, "video/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      context.startActivity(Intent.createChooser(intent, "Open video in…"))
    }
    interactionTick++
  }

  fun shareVideo() {
    val shareUrl = FormatUtils.downloadUrlFor(identifier, fileName)
    val share = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, itemTitle)
      putExtra(Intent.EXTRA_TEXT, "$itemTitle\n$shareUrl")
    }
    runCatching { context.startActivity(Intent.createChooser(share, "Share video")) }
    interactionTick++
  }

  fun cycleAspectRatio() {
    val next = when (aspectMode) {
      VideoAspectMode.FIT -> VideoAspectMode.FILL
      VideoAspectMode.FILL -> VideoAspectMode.ZOOM
      VideoAspectMode.ZOOM -> VideoAspectMode.FIT
    }
    aspectMode = next
    activeEngine?.setAspectMode(next)
    interactionTick++
  }

  // Create and manage the active VideoPlaybackEngine (ExoPlayer or libVLC)
  LaunchedEffect(resolvedSource, isLocalMedia, activeEngineType, engineGeneration) {
    val startPos = resumePosForNextEngine
      ?: if (autoResume) {
        libraryRepository.getListeningProgress(identifier, fileName)?.positionMs ?: 0L
      } else 0L
    resumePosForNextEngine = null
    val spec = VideoMediaSpec(
      urlOrPath = resolvedSource,
      isLocal = isLocalMedia,
      fileName = fileName,
      subtitleSources = subtitleSources,
      startPositionMs = startPos.coerceAtLeast(0L),
      autoPlay = autoPlayNextEngine,
      playbackSpeed = currentBaseSpeed,
      isMuted = isMuted,
      isLooping = isLooping,
      subtitlesEnabled = subtitlesEnabled,
      aspectMode = aspectMode
    )

    onPauseBackgroundAudio()
    playbackError = null
    isBuffering = true
    val listener = object : VideoEngineListener {
      override fun onIsPlayingChanged(playing: Boolean) {
        isPlaying = playing
        if (playing && playbackEnded) {
          playbackEnded = false
          endedCountdown = null
        }
      }

      override fun onBufferingChanged(buffering: Boolean) {
        isBuffering = buffering
      }

      override fun onEnded() {
        if (currentSleepOption == VideoSleepOption.EndOfVideo) {
          sleepOption = VideoSleepOption.Off
          sleepRemainingSeconds = null
          playbackEnded = true
          endedCountdown = null
          controlsVisible = true
        } else if (!currentLooping) {
          playbackEnded = true
          endedCountdown = 5
          controlsVisible = true
        }
      }

      override fun onVideoSizeChanged(width: Int, height: Int) {
        resolutionBadge = formatResolutionBadge(width, height)
      }

      override fun onTracksChanged(
        videoTrackCount: Int,
        audioTracksList: List<UnifiedTrackOption>,
        subtitleTracksList: List<UnifiedTrackOption>,
        selectedAudioIdVal: String?,
        selectedSubtitleIdVal: String?
      ) {
        audioTracks = audioTracksList
        subtitleTracks = subtitleTracksList
        if (selectedAudioIdVal != null) selectedAudioId = selectedAudioIdVal
        if (selectedSubtitleIdVal != null) selectedSubtitleId = selectedSubtitleIdVal
      }

      override fun onError(message: String) {
        val currentPos = (activeEngine?.currentPositionMs ?: lastKnownPosMs).coerceAtLeast(0L)
        val wasPlaying = activeEngine?.isPlaying == true || isPlaying
        when (val decision = VideoEngineSelector.decideOnError(currentEngineType, currentTriedVlcFallback, message)) {
          is FallbackDecision.FallbackToVlc -> {
            switchToEngine(
              targetType = VideoEngineType.LIBVLC,
              resumeAtMs = currentPos,
              autoPlay = wasPlaying,
              notice = null
            )
          }
          is FallbackDecision.ShowError -> {
            isBuffering = false
            isPlaying = false
            playbackError = decision.message
            controlsVisible = true
          }
        }
      }
    }

    val previous = activeEngine
    val nextEngine = if (activeEngineType == VideoEngineType.LIBVLC) {
      VlcVideoEngine(context, spec, listener)
    } else {
      ExoVideoEngine(context, spec, listener)
    }
    activeEngine = nextEngine
    previous?.release()
  }

  // Detect ExoPlayer playing audio with no decodable video track (e.g., unsupported codec)
  LaunchedEffect(activeEngine, isPlaying, audioOnlyMode, isBuffering, playbackError) {
    val engine = activeEngine ?: return@LaunchedEffect
    if (engine.engineType != VideoEngineType.EXOPLAYER) return@LaunchedEffect
    if (currentTriedVlcFallback || currentAudioOnlyMode || playbackError != null) return@LaunchedEffect
    if (isPlaying && !isBuffering && engine.isReadyWithAudioOnly && !engine.hasRenderableVideoTrack) {
      delay(1400L)
      if (activeEngine === engine &&
        !currentTriedVlcFallback &&
        !currentAudioOnlyMode &&
        engine.isReadyWithAudioOnly &&
        !engine.hasRenderableVideoTrack &&
        engine.videoHeight == 0
      ) {
        val decision = VideoEngineSelector.decideOnNoVideoDecoded(
          currentEngine = engine.engineType,
          alreadyTriedFallback = currentTriedVlcFallback,
          audioOnlyMode = currentAudioOnlyMode
        )
        if (decision is FallbackDecision.FallbackToVlc) {
          switchToEngine(
            targetType = VideoEngineType.LIBVLC,
            resumeAtMs = engine.currentPositionMs.coerceAtLeast(lastKnownPosMs),
            autoPlay = engine.isPlaying,
            notice = null
          )
        }
      }
    }
  }

  // Auto-dismiss transient engine switch banner
  LaunchedEffect(engineNoticeBanner) {
    if (engineNoticeBanner != null) {
      delay(2800L)
      engineNoticeBanner = null
    }
  }

  // Playback ended 5s auto-replay countdown
  LaunchedEffect(playbackEnded, endedCountdown) {
    val count = endedCountdown ?: return@LaunchedEffect
    if (!playbackEnded) return@LaunchedEffect
    if (count <= 0) {
      replayVideo()
    } else {
      delay(1000L)
      if (playbackEnded && endedCountdown == count) {
        endedCountdown = count - 1
      }
    }
  }

  // Sleep timer countdown
  LaunchedEffect(sleepOption) {
    when (val opt = sleepOption) {
      is VideoSleepOption.Minutes -> {
        var remaining = opt.minutes * 60
        sleepRemainingSeconds = remaining
        while (remaining > 0) {
          delay(1000L)
          remaining--
          sleepRemainingSeconds = remaining
        }
        activeEngine?.pause()
        sleepOption = VideoSleepOption.Off
        sleepRemainingSeconds = null
        controlsVisible = true
      }
      else -> sleepRemainingSeconds = null
    }
  }

  // Poll playback position smoothly without rubber-banding during seeks
  LaunchedEffect(activeEngine) {
    val engine = activeEngine ?: return@LaunchedEffect
    while (true) {
      val actualPos = engine.currentPositionMs.coerceAtLeast(0L)
      bufferedMs = engine.bufferedPositionMs.coerceAtLeast(actualPos)
      val dur = engine.durationMs
      if (dur > 0L) {
        durationMs = dur
        lastKnownDurMs = dur
      }
      if (actualPos > 0L) {
        lastKnownPosMs = actualPos
      }

      if (!currentIsScrubbing) {
        val pending = pendingSeekTargetMs
        if (pending != null) {
          val elapsed = System.currentTimeMillis() - pendingSeekSetAtMs
          if (abs(actualPos - pending) < 850L || elapsed > 1800L) {
            pendingSeekTargetMs = null
            positionMs = actualPos
          }
        } else {
          if (actualPos >= positionMs || positionMs - actualPos > 1500L) {
            positionMs = actualPos
          }
        }
      }
      delay(140L)
    }
  }

  val anySheetOpen = showSpeedDialog || showSubtitleSheet || showAudioTrackSheet ||
    showSleepSheet || showMoreSheet || showAddBookmarkDialog || showBookmarksSheet

  // Auto-hide controls after 3 seconds of inactivity while playing
  LaunchedEffect(controlsVisible, isPlaying, isScrubbing, dragMode, interactionTick, anySheetOpen, isLocked, playbackEnded, playbackError) {
    if (controlsVisible && isPlaying && !isScrubbing && dragMode == DragGestureMode.NONE &&
      !anySheetOpen && !isLocked && !playbackEnded && playbackError == null
    ) {
      delay(3000L)
      controlsVisible = false
    }
  }

  // Clear double-tap visual indicator & reset accumulator
  LaunchedEffect(doubleTapTick) {
    if (doubleTapAccumSec != 0) {
      delay(750L)
      doubleTapAccumSec = 0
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

  // Apply persisted brightness when enabled
  LaunchedEffect(activity) {
    if (rememberLastBrightness && lastBrightness in 0.02f..1.0f) {
      activity?.window?.let { win ->
        val attrs = win.attributes
        attrs.screenBrightness = lastBrightness.coerceIn(0.02f, 1.0f)
        win.attributes = attrs
      }
    }
  }

  // Keep screen awake while in video player when enabled
  DisposableEffect(keepScreenAwake, activity) {
    val window = activity?.window
    if (keepScreenAwake) {
      window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  // Handle back press gracefully
  BackHandler {
    when {
      isLocked -> {
        controlsVisible = true
        interactionTick++
      }
      targetZoomScale > 1.05f -> resetZoom()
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
      val pos = (activeEngine?.currentPositionMs ?: lastKnownPosMs).coerceAtLeast(0L)
      val dur = (activeEngine?.durationMs?.takeIf { it > 0L } ?: lastKnownDurMs).coerceAtLeast(0L)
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
      activeEngine?.release()
      activeEngine = null
    }
  }

  val aspectLabel = aspectMode.label
  val sleepSummary = when (val opt = sleepOption) {
    VideoSleepOption.Off -> "Off"
    VideoSleepOption.EndOfVideo -> "End of video"
    is VideoSleepOption.Minutes -> sleepRemainingSeconds?.let {
      FormatUtils.formatDurationMs(it * 1000L)
    } ?: "${opt.minutes}m"
  }
  val subtitleSummary = when {
    !subtitlesEnabled -> "Off"
    else -> subtitleTracks.firstOrNull { it.id == selectedSubtitleId }?.label
      ?: subtitleFileNames.firstOrNull()?.substringAfterLast('/')?.substringBeforeLast('.')
      ?: "On"
  }
  val audioTrackSummary = audioTracks.firstOrNull { it.id == selectedAudioId }?.label ?: "Default"

  val hudEnter = fadeIn(tween(150)) + scaleIn(
    initialScale = 0.86f,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f)
  )
  val hudExit = fadeOut(tween(140)) + scaleOut(
    targetScale = 0.90f,
    animationSpec = tween(140)
  )

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = (1f - exitProgress * 0.55f).coerceIn(0.45f, 1f)))
      .graphicsLayer {
        translationY = exitOffsetY
        val exitScale = (1f - exitProgress * 0.08f).coerceIn(0.90f, 1f)
        scaleX = exitScale
        scaleY = exitScale
      }
      .onSizeChanged { containerSize = it }
      // Two-finger pinch-to-zoom detector (non-intrusive to single-finger gestures)
      .pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount >= 2 && !currentIsLocked && currentPinchToZoom) {
              val zoomChange = event.calculateZoom()
              val panChange = event.calculatePan()
              if (zoomChange != 1f || panChange != Offset.Zero) {
                holdBoostJob?.cancel()
                if (isHoldBoosting) {
                  isHoldBoosting = false
                  activeEngine?.setPlaybackSpeed(currentBaseSpeed.coerceIn(0.5f, 3.0f))
                }
                val newScale = (targetZoomScale * zoomChange).coerceIn(1f, 2.5f)
                val maxX = (currentContainerSize.width * (newScale - 1f)) / 2f
                val maxY = (currentContainerSize.height * (newScale - 1f)) / 2f
                targetZoomScale = newScale
                targetZoomOffsetX = if (newScale > 1.01f) {
                  (targetZoomOffsetX + panChange.x).coerceIn(-maxX, maxX)
                } else 0f
                targetZoomOffsetY = if (newScale > 1.01f) {
                  (targetZoomOffsetY + panChange.y).coerceIn(-maxY, maxY)
                } else 0f
                event.changes.forEach { it.consume() }
              }
            }
          } while (event.changes.any { it.pressed })
        }
      }
      // Tap / double-tap / long-press hold-to-speed gesture detector
      .pointerInput(Unit) {
        detectTapGestures(
          onPress = {
            holdBoostJob?.cancel()
            suppressTapFromBoost = false
            val job = scope.launch {
              delay(320L)
              if (!currentIsLocked && dragMode == DragGestureMode.NONE) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                suppressTapFromBoost = true
                isHoldBoosting = true
                activeEngine?.setPlaybackSpeed(currentHoldBoost.coerceIn(1.5f, 3.0f))
              }
            }
            holdBoostJob = job
            try {
              tryAwaitRelease()
            } finally {
              job.cancel()
              if (holdBoostJob === job) holdBoostJob = null
              if (isHoldBoosting) {
                isHoldBoosting = false
                activeEngine?.setPlaybackSpeed(currentBaseSpeed.coerceIn(0.5f, 3.0f))
              }
            }
          },
          onTap = {
            if (suppressTapFromBoost || isHoldBoosting) {
              suppressTapFromBoost = false
            } else if (!playbackEnded && playbackError == null) {
              controlsVisible = !controlsVisible
              interactionTick++
            }
          },
          onDoubleTap = { offset ->
            if (playbackError != null) return@detectTapGestures
            if (currentIsLocked) {
              controlsVisible = true
              interactionTick++
              return@detectTapGestures
            }
            val w = currentContainerSize.width.toFloat().coerceAtLeast(1f)
            val ratio = offset.x / w
            val skipSec = currentSeekSkipSeconds
            val skipMs = skipSec * 1000L
            val eng = activeEngine
            when {
              ratio < 0.35f -> {
                val basePos = if (doubleTapAccumSec < 0) currentPositionMs else (eng?.currentPositionMs ?: currentPositionMs).coerceAtLeast(0L)
                val target = (basePos - skipMs).coerceAtLeast(0L)
                commitSeek(target)
                doubleTapAccumSec = if (doubleTapAccumSec < 0) doubleTapAccumSec - skipSec else -skipSec
                doubleTapTick++
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              ratio > 0.65f -> {
                val maxDur = eng?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
                val basePos = if (doubleTapAccumSec > 0) currentPositionMs else (eng?.currentPositionMs ?: currentPositionMs).coerceAtLeast(0L)
                val target = (basePos + skipMs).coerceAtMost(maxDur)
                commitSeek(target)
                doubleTapAccumSec = if (doubleTapAccumSec > 0) doubleTapAccumSec + skipSec else skipSec
                doubleTapTick++
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              targetZoomScale > 1.05f -> resetZoom()
              else -> {
                if (eng?.isPlaying == true) eng.pause() else eng?.play()
                controlsVisible = true
                interactionTick++
              }
            }
          }
        )
      }
      // Brightness / Volume / Horizontal Seek / Portrait Swipe-Down-to-Exit drag gestures
      .pointerInput(Unit) {
        var lockedAxis = DragGestureMode.NONE
        var startX = 0f
        var startY = 0f
        var accumX = 0f
        var accumY = 0f
        var initialSeekPos = 0L
        var currentBrightness = brightnessLevel
        var currentVolume = volumeFloat
        var hitBoundaryHaptic = false
        var crossedExitThreshold = false

        detectDragGestures(
          onDragStart = { startOffset ->
            if (currentIsLocked) return@detectDragGestures
            lockedAxis = DragGestureMode.NONE
            startX = startOffset.x
            startY = startOffset.y
            accumX = 0f
            accumY = 0f
            hitBoundaryHaptic = false
            crossedExitThreshold = false
            initialSeekPos = (activeEngine?.currentPositionMs ?: currentPositionMs).coerceAtLeast(0L)
            currentBrightness = readInitialBrightness(context, activity)
            brightnessLevel = currentBrightness
            currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
            volumeFloat = currentVolume
          },
          onDragEnd = {
            when (lockedAxis) {
              DragGestureMode.BRIGHTNESS -> {
                if (currentRememberLastBrightness) {
                  currentOnBrightnessChanged(brightnessLevel.coerceIn(0.02f, 1.0f))
                }
              }
              DragGestureMode.SEEK -> {
                if (currentDurationMs > 0L) commitSeek(seekTargetMs)
              }
              DragGestureMode.SWIPE_EXIT -> {
                if (rawExitOffsetY >= exitThresholdPx) {
                  onBack()
                } else {
                  rawExitOffsetY = 0f
                }
              }
              else -> Unit
            }
            lockedAxis = DragGestureMode.NONE
            dragMode = DragGestureMode.NONE
            interactionTick++
          },
          onDragCancel = {
            rawExitOffsetY = 0f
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
              holdBoostJob?.cancel()
              if (isHoldBoosting) {
                isHoldBoosting = false
                activeEngine?.setPlaybackSpeed(currentBaseSpeed.coerceIn(0.5f, 3.0f))
              }
              val isCenterOrTop = (startX in (w * 0.30f)..(w * 0.70f)) || startY < h * 0.22f
              lockedAxis = when {
                abs(accumX) > abs(accumY) -> if (currentHorizontalSwipeSeek) DragGestureMode.SEEK else DragGestureMode.NONE
                currentIsPortrait && isCenterOrTop && accumY > 0f -> if (currentSwipeDownToClose) DragGestureMode.SWIPE_EXIT else DragGestureMode.NONE
                startX < w / 2f -> if (currentSwipeBrightnessVolume) DragGestureMode.BRIGHTNESS else DragGestureMode.NONE
                else -> if (currentSwipeBrightnessVolume) DragGestureMode.VOLUME else DragGestureMode.NONE
              }
              if (lockedAxis != DragGestureMode.NONE) {
                dragMode = lockedAxis
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
            }

            when (lockedAxis) {
              DragGestureMode.BRIGHTNESS -> {
                val delta = -dragAmount.y / (h * 0.65f)
                val next = (currentBrightness + delta).coerceIn(0.02f, 1.0f)
                if ((next == 0.02f || next == 1.0f) && !hitBoundaryHaptic) {
                  hitBoundaryHaptic = true
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else if (next in 0.05f..0.95f) {
                  hitBoundaryHaptic = false
                }
                currentBrightness = next
                brightnessLevel = next
                activity?.window?.let { win ->
                  val attrs = win.attributes
                  attrs.screenBrightness = next
                  win.attributes = attrs
                }
              }
              DragGestureMode.VOLUME -> {
                val delta = -dragAmount.y / (h * 0.65f)
                val next = (currentVolume + delta).coerceIn(0f, 1f)
                if ((next == 0f || next == 1f) && !hitBoundaryHaptic) {
                  hitBoundaryHaptic = true
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else if (next in 0.05f..0.95f) {
                  hitBoundaryHaptic = false
                }
                currentVolume = next
                volumeFloat = next
                val targetStep = (next * maxVolume).roundToInt().coerceIn(0, maxVolume)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                if (targetStep > 0 && isMuted) {
                  isMuted = false
                  activeEngine?.setMuted(false)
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
              DragGestureMode.SWIPE_EXIT -> {
                val newOffset = accumY.coerceAtLeast(0f)
                rawExitOffsetY = newOffset
                val passed = newOffset >= exitThresholdPx
                if (passed != crossedExitThreshold) {
                  crossedExitThreshold = passed
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
              }
              DragGestureMode.NONE -> Unit
            }
          }
        )
      }
  ) {
    // Video surface wrapped in pure black clipToBounds + pinch-to-zoom layer
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black)
        .clipToBounds()
    ) {
      val engine = activeEngine
      if (engine != null) {
        key(engine) {
          AndroidView(
            factory = { ctx -> engine.createVideoView(ctx) },
            update = { engine.setAspectMode(aspectMode) },
            onRelease = { engine.detachVideoView() },
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer {
                scaleX = animatedZoomScale
                scaleY = animatedZoomScale
                translationX = animatedZoomOffsetX
                translationY = animatedZoomOffsetY
              }
          )
        }
      }
    }

    // Audio-Only mode overlay (pure dark surface, keeps audio playing cleanly)
    if (audioOnlyMode) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(Color(0xFF101318), Color(0xFF060709), Color.Black)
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
              .size(184.dp)
              .clip(RoundedCornerShape(20.dp))
          )
          VideoBadgePill(
            text = "Audio-Only Mode",
            textColor = Color.White,
            containerColor = VideoControlStyle.SubtleFill,
            leadingIcon = Icons.Default.Headphones
          )
          Text(
            text = itemTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
          )
        }
      }
    }

    // Double-tap seek feedback on left/right edges
    AnimatedVisibility(
      visible = doubleTapAccumSec < 0,
      enter = fadeIn(tween(110)),
      exit = fadeOut(tween(220)),
      modifier = Modifier.align(Alignment.CenterStart)
    ) {
      DoubleTapSeekRipple(accumulatedSeconds = doubleTapAccumSec, tick = doubleTapTick)
    }
    AnimatedVisibility(
      visible = doubleTapAccumSec > 0,
      enter = fadeIn(tween(110)),
      exit = fadeOut(tween(220)),
      modifier = Modifier.align(Alignment.CenterEnd)
    ) {
      DoubleTapSeekRipple(accumulatedSeconds = doubleTapAccumSec, tick = doubleTapTick)
    }

    // Subtle buffering spinner when controls are hidden
    if (isBuffering && !controlsVisible && !playbackEnded && playbackError == null) {
      Surface(
        color = VideoControlStyle.HudBg,
        shape = CircleShape,
        modifier = Modifier
          .align(Alignment.Center)
          .size(62.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 3.dp,
            modifier = Modifier.size(28.dp)
          )
        }
      }
    }

    // Edge-hugging Gesture HUDs
    AnimatedVisibility(
      visible = dragMode == DragGestureMode.BRIGHTNESS,
      enter = hudEnter,
      exit = hudExit,
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .padding(end = 20.dp)
    ) {
      val pct = (brightnessLevel * 100).roundToInt()
      CompactVerticalHudPill(
        icon = if (brightnessLevel < 0.35f) Icons.Default.BrightnessLow else Icons.Default.BrightnessHigh,
        contentDescription = "Brightness $pct%",
        fraction = brightnessLevel,
        percentText = "$pct"
      )
    }

    AnimatedVisibility(
      visible = dragMode == DragGestureMode.VOLUME,
      enter = hudEnter,
      exit = hudExit,
      modifier = Modifier
        .align(Alignment.CenterStart)
        .padding(start = 20.dp)
    ) {
      val pct = (volumeFloat * 100).roundToInt()
      CompactVerticalHudPill(
        icon = if (pct == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
        contentDescription = "Volume $pct%",
        fraction = volumeFloat,
        percentText = "$pct"
      )
    }

    AnimatedVisibility(
      visible = dragMode == DragGestureMode.SEEK,
      enter = hudEnter,
      exit = hudExit,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 64.dp)
    ) {
      FloatingSeekPill(targetMs = seekTargetMs, deltaMs = seekDeltaMs)
    }

    // Release-to-close pill during swipe down exit
    AnimatedVisibility(
      visible = dragMode == DragGestureMode.SWIPE_EXIT,
      enter = hudEnter,
      exit = hudExit,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 20.dp)
    ) {
      val ready = rawExitOffsetY >= exitThresholdPx
      Surface(
        color = if (ready) VideoControlStyle.AccentSurface else VideoControlStyle.HudBg,
        shape = CircleShape
      ) {
        val pillTint = if (ready) VideoControlStyle.OnAccentSurface else Color.White
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
          Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = pillTint,
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = if (ready) "Release to close" else "Pull down to close",
            color = pillTint,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }

    // Hold-to-speed boost pill at top center
    AnimatedVisibility(
      visible = isHoldBoosting,
      enter = hudEnter,
      exit = hudExit,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 20.dp)
    ) {
      Surface(
        color = VideoControlStyle.HudBg,
        shape = CircleShape
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
          Icon(
            imageVector = Icons.Default.FastForward,
            contentDescription = "Fast playback active",
            tint = Color.White,
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = "${formatSpeedLabel(holdSpeedBoost)} speed",
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }

    // Zoom reset pill when pinched in
    AnimatedVisibility(
      visible = targetZoomScale > 1.05f && !isLocked && !isHoldBoosting && dragMode != DragGestureMode.SWIPE_EXIT,
      enter = hudEnter,
      exit = hudExit,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = if (controlsVisible) 68.dp else 18.dp)
    ) {
      Surface(
        onClick = { resetZoom() },
        color = VideoControlStyle.HudBg,
        shape = CircleShape,
        modifier = Modifier
          .clip(CircleShape)
          .testTag("video_zoom_reset_btn")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .height(48.dp)
            .padding(horizontal = 16.dp)
        ) {
          Icon(Icons.Default.ZoomOutMap, contentDescription = "Reset zoom", tint = Color.White, modifier = Modifier.size(16.dp))
          Text(
            text = "${String.format(Locale.US, "%.1f", targetZoomScale)}× • Reset",
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }

    // Locked controls overlay (shows only clean unlock pill)
    AnimatedVisibility(
      visible = isLocked && controlsVisible,
      enter = hudEnter,
      exit = hudExit,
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
        color = VideoControlStyle.HudBg,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
          .clip(RoundedCornerShape(24.dp))
          .testTag("video_unlock_btn")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .height(48.dp)
            .padding(horizontal = 16.dp)
        ) {
          Icon(Icons.Default.Lock, contentDescription = "Unlock controls", tint = Color.White, modifier = Modifier.size(19.dp))
          Spacer(Modifier.width(8.dp))
          Text("Tap to Unlock", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
      }
    }

    // Transient neutral notice pill (if ever triggered)
    AnimatedVisibility(
      visible = engineNoticeBanner != null && playbackError == null,
      enter = hudEnter,
      exit = hudExit,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 68.dp)
    ) {
      Surface(
        color = VideoControlStyle.HudBg,
        shape = CircleShape
      ) {
        Text(
          text = engineNoticeBanner.orEmpty(),
          color = Color.White,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Medium,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
      }
    }

    // Playback Error overlay (never leave a silent black screen!)
    AnimatedVisibility(
      visible = playbackError != null,
      enter = fadeIn(tween(200)),
      exit = fadeOut(tween(180))
    ) {
      val engineSummary = if (triedVlcFallback && initialEngineType == VideoEngineType.EXOPLAYER) {
        "Tried: ExoPlayer & VLC"
      } else {
        "Engine: ${activeEngineType.displayName}"
      }
      VideoPlaybackErrorOverlay(
        errorMessage = playbackError.orEmpty(),
        engineSummary = engineSummary,
        onRetry = { retryPlayback() },
        onOpenExternal = { openExternalVideo() },
        onClose = onBack
      )
    }

    // Playback Ended overlay with 5s replay countdown
    AnimatedVisibility(
      visible = playbackEnded && playbackError == null,
      enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.96f),
      exit = fadeOut(tween(180))
    ) {
      VideoEndedOverlay(
        title = itemTitle,
        countdownSeconds = endedCountdown,
        onReplay = { replayVideo() },
        onCancelCountdown = { endedCountdown = null },
        onClose = onBack
      )
    }

    // Minimal Material 3 Expressive video overlay: borderless icons, smooth scrims, cookie play/pause, thick wavy seekbar
    AnimatedVisibility(
      visible = !isLocked && controlsVisible && !playbackEnded && playbackError == null,
      enter = fadeIn(tween(170)),
      exit = fadeOut(tween(210)),
      modifier = Modifier.fillMaxSize()
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Top overlay: clean borderless Back | Title & Creator | optional resolution & timer | CC | More (NO engine badge!)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .background(
              Brush.verticalGradient(
                listOf(
                  Color.Black.copy(alpha = 0.80f),
                  Color.Black.copy(alpha = 0.36f),
                  Color.Transparent
                )
              )
            )
            .then(if (fullscreen) Modifier else Modifier.statusBarsPadding())
            .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            FrostedTopIconButton(
              icon = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              onClick = {
                if (fullscreen || isLandscape) {
                  fullscreen = false
                  isLandscape = false
                } else {
                  onBack()
                }
              }
            )
            Column(
              modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
            ) {
              Text(
                text = itemTitle,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              val activeSleepSec = sleepRemainingSeconds?.takeIf { it > 0 }
              if (creator.isNotBlank() || activeSleepSec != null) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  if (creator.isNotBlank()) {
                    Text(
                      text = creator,
                      color = VideoControlStyle.TextSecondary,
                      style = MaterialTheme.typography.bodySmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false)
                    )
                  }
                  if (activeSleepSec != null) {
                    VideoBadgePill(
                      text = FormatUtils.formatDurationMs(activeSleepSec * 1000L),
                      leadingIcon = Icons.Default.Bedtime
                    )
                  }
                }
              }
            }
            resolutionBadge?.let { badge ->
              VideoBadgePill(
                text = badge,
                textColor = Color.White,
                containerColor = VideoControlStyle.SubtleFill,
                modifier = Modifier.padding(end = 2.dp)
              )
            }
            if (subtitleFileNames.isNotEmpty() || subtitleTracks.isNotEmpty()) {
              FrostedTopIconButton(
                icon = Icons.Default.ClosedCaption,
                contentDescription = if (subtitlesEnabled) "Subtitles on" else "Subtitles",
                highlighted = subtitlesEnabled,
                onClick = { showSubtitleSheet = true }
              )
            }
            FrostedTopIconButton(
              icon = Icons.Default.MoreVert,
              contentDescription = "More options",
              onClick = { showMoreSheet = true },
              modifier = Modifier.testTag("video_top_more_btn")
            )
          }
        }

        // Center Material 3 Expressive transport: squircle Rewind | animated Cookie Play/Pause | squircle Forward
        Row(
          modifier = Modifier.align(Alignment.Center),
          horizontalArrangement = Arrangement.spacedBy(26.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          val skipMs = currentSeekSkipSeconds * 1000L
          val squircleShape = remember { RoundedCornerShape(18.dp) }
          val playCookieDepth by animateFloatAsState(
            targetValue = if (isPlaying) 0.082f else 0.0f,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
            label = "video_play_cookie_depth"
          )
          val playShape = remember(playCookieDepth) {
            ExpressiveCookieShape(lobes = 9, depthFraction = playCookieDepth)
          }

          Surface(
            onClick = {
              commitSeek((positionMs - skipMs).coerceAtLeast(0L))
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              interactionTick++
            },
            color = VideoControlStyle.SquircleFill,
            shape = squircleShape,
            modifier = Modifier
              .size(52.dp)
              .clip(squircleShape)
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (currentSeekSkipSeconds == 10) {
                Icon(
                  imageVector = Icons.Default.Replay10,
                  contentDescription = "Rewind 10 seconds",
                  tint = Color.White,
                  modifier = Modifier.size(26.dp)
                )
              } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Icon(
                    imageVector = Icons.Default.FastForward,
                    contentDescription = "Rewind $currentSeekSkipSeconds seconds",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp).graphicsLayer { scaleX = -1f }
                  )
                  Text(
                    text = "-${currentSeekSkipSeconds}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                  )
                }
              }
            }
          }

          Surface(
            onClick = {
              val eng = activeEngine
              if (eng?.isPlaying == true) {
                eng.pause()
              } else {
                onPauseBackgroundAudio()
                eng?.play()
              }
              interactionTick++
            },
            color = VideoControlStyle.AccentSurface,
            shape = playShape,
            modifier = Modifier
              .size(78.dp)
              .clip(playShape)
              .testTag("video_play_pause_btn")
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (isBuffering) {
                CircularProgressIndicator(
                  color = VideoControlStyle.OnAccentSurface,
                  strokeWidth = 3.dp,
                  modifier = Modifier.size(32.dp)
                )
              } else {
                Icon(
                  imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                  contentDescription = if (isPlaying) "Pause" else "Play",
                  tint = VideoControlStyle.OnAccentSurface,
                  modifier = Modifier.size(38.dp)
                )
              }
            }
          }

          Surface(
            onClick = {
              val maxDur = activeEngine?.durationMs?.takeIf { it > 0L } ?: Long.MAX_VALUE
              commitSeek((positionMs + skipMs).coerceAtMost(maxDur))
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              interactionTick++
            },
            color = VideoControlStyle.SquircleFill,
            shape = squircleShape,
            modifier = Modifier
              .size(52.dp)
              .clip(squircleShape)
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (currentSeekSkipSeconds == 10) {
                Icon(
                  imageVector = Icons.Default.Forward10,
                  contentDescription = "Forward 10 seconds",
                  tint = Color.White,
                  modifier = Modifier.size(26.dp)
                )
              } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Icon(
                    imageVector = Icons.Default.FastForward,
                    contentDescription = "Forward $currentSeekSkipSeconds seconds",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                  )
                  Text(
                    text = "+${currentSeekSkipSeconds}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                  )
                }
              }
            }
          }
        }

        // Bottom overlay: thick wavy seekbar + clean borderless quick-action row
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .background(
              Brush.verticalGradient(
                listOf(
                  Color.Transparent,
                  Color.Black.copy(alpha = 0.56f),
                  Color.Black.copy(alpha = 0.86f)
                )
              )
            )
            .then(if (fullscreen) Modifier else Modifier.navigationBarsPadding())
            .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
          val sliderValue = if (isScrubbing) scrubPositionMs else positionMs
          val safeDuration = durationMs.coerceAtLeast(1L)
          val remainingMs = (durationMs - sliderValue).coerceAtLeast(0L)

          // Row 1: Current Time | Thick Wavy Expressive Seek Bar | Total / Remaining Duration
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(
              text = FormatUtils.formatDurationMs(sliderValue),
              color = Color.White,
              style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
            ExpressiveWavySeekBar(
              positionMs = sliderValue,
              bufferedMs = bufferedMs,
              durationMs = safeDuration,
              isPlaying = isPlaying,
              isScrubbing = isScrubbing,
              scrubStartMs = scrubStartPosMs,
              bookmarkPositionsMs = bookmarkPositionsMs,
              activeColor = Color.White,
              bufferedColor = Color.White.copy(alpha = 0.42f),
              inactiveColor = Color.White.copy(alpha = 0.24f),
              thumbColor = Color.White,
              bookmarkColor = Color(0xFFFFD54F),
              bookmarkStrokeColor = Color.Black.copy(alpha = 0.65f),
              previewBgColor = VideoControlStyle.HudBg,
              previewTextColor = Color.White,
              previewDeltaColor = VideoControlStyle.TextSecondary,
              restingTrackHeight = 6.dp,
              scrubbingTrackHeight = 8.dp,
              waveAmplitude = 3.2.dp,
              waveLength = 30.dp,
              onScrubStart = { startTarget ->
                isScrubbing = true
                scrubStartPosMs = positionMs
                scrubPositionMs = startTarget
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                interactionTick++
              },
              onScrubChange = { target ->
                scrubPositionMs = target
                interactionTick++
              },
              onScrubFinished = { target ->
                isScrubbing = false
                commitSeek(target)
                interactionTick++
              },
              semanticsLabel = "Video seek bar",
              modifier = Modifier
                .weight(1f)
                .testTag("video_seek_slider")
            )
            Box(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                  showRemainingTime = !showRemainingTime
                  interactionTick++
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
              contentAlignment = Alignment.CenterEnd
            ) {
              Text(
                text = if (showRemainingTime && durationMs > 0L) {
                  "-${FormatUtils.formatDurationMs(remainingMs)}"
                } else {
                  FormatUtils.formatDurationMs(durationMs)
                },
                color = VideoControlStyle.IconSecondary,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Medium,
                maxLines = 1
              )
            }
          }

          Spacer(Modifier.height(2.dp))

          // Row 2: Compact, balanced Material 3 controls (fits portrait & landscape cleanly; secondary tools live in top More menu)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              PlayerControlChip(
                icon = Icons.Default.Speed,
                label = formatSpeedLabel(speed),
                active = abs(speed - 1.0f) > 0.04f,
                contentDescription = "Playback speed",
                onClick = { showSpeedDialog = true }
              )
              CompactVideoIconToggle(
                icon = Icons.Default.AspectRatio,
                active = aspectMode != VideoAspectMode.FIT,
                contentDescription = "Aspect ratio $aspectLabel",
                onClick = { cycleAspectRatio() }
              )
              CompactVideoIconToggle(
                icon = if (isLooping) Icons.Default.RepeatOne else Icons.Default.Repeat,
                active = isLooping,
                contentDescription = if (isLooping) "Disable loop" else "Enable loop",
                onClick = {
                  isLooping = !isLooping
                  activeEngine?.setLooping(isLooping)
                  interactionTick++
                }
              )
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              CompactVideoIconToggle(
                icon = Icons.Default.LockOpen,
                active = false,
                contentDescription = "Lock controls",
                onClick = {
                  isLocked = true
                  controlsVisible = true
                  interactionTick++
                },
                modifier = Modifier.testTag("video_lock_btn")
              )
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                CompactVideoIconToggle(
                  icon = Icons.Default.PictureInPictureAlt,
                  active = false,
                  contentDescription = "Picture-in-Picture",
                  onClick = { enterPip() },
                  modifier = Modifier.testTag("video_pip_btn")
                )
              }
              CompactVideoIconToggle(
                icon = Icons.Default.ScreenRotation,
                active = isLandscape,
                contentDescription = if (isLandscape) "Switch to portrait" else "Rotate to landscape",
                onClick = {
                  isLandscape = !isLandscape
                  interactionTick++
                },
                modifier = Modifier.testTag("video_rotate_btn")
              )
            }
          }
        }
      }
    }

    if (showSpeedDialog) {
      VideoSpeedDialog(
        currentSpeed = speed,
        holdSpeedBoost = holdSpeedBoost,
        onSelectSpeed = { spd ->
          speed = spd
          activeEngine?.setPlaybackSpeed(spd)
        },
        onSelectHoldBoost = onHoldSpeedBoostChange,
        onDismiss = { showSpeedDialog = false }
      )
    }

    if (showSubtitleSheet) {
      VideoSubtitlePickerSheet(
        subtitlesEnabled = subtitlesEnabled,
        tracks = subtitleTracks,
        selectedTrackId = selectedSubtitleId,
        onDisableSubtitles = { applySubtitleEnabled(false) },
        onSelectTrack = { track -> applySubtitleEnabled(true, track) },
        onDismiss = { showSubtitleSheet = false }
      )
    }

    if (showAudioTrackSheet) {
      VideoAudioTrackSheet(
        tracks = audioTracks,
        selectedTrackId = selectedAudioId,
        onSelectTrack = { track -> applyAudioTrack(track) },
        onDismiss = { showAudioTrackSheet = false }
      )
    }

    if (showSleepSheet) {
      VideoSleepTimerSheet(
        activeOption = sleepOption,
        remainingSeconds = sleepRemainingSeconds,
        onSelect = { opt ->
          sleepOption = opt
          interactionTick++
        },
        onDismiss = { showSleepSheet = false }
      )
    }

    if (showMoreSheet) {
      VideoMoreOptionsSheet(
        speedLabel = formatSpeedLabel(speed),
        aspectLabel = aspectLabel,
        subtitlesSummary = subtitleSummary,
        hasSubtitles = subtitleFileNames.isNotEmpty() || subtitleTracks.isNotEmpty(),
        audioTrackSummary = audioTrackSummary,
        hasMultipleAudioTracks = audioTracks.size > 1,
        sleepSummary = sleepSummary,
        audioOnlyMode = audioOnlyMode,
        canPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null,
        isMuted = isMuted,
        isFullscreen = fullscreen,
        isLandscape = isLandscape,
        bookmarksCount = videoBookmarks.size,
        onOpenSpeed = { showSpeedDialog = true },
        onCycleAspect = { cycleAspectRatio() },
        onOpenSubtitles = { showSubtitleSheet = true },
        onOpenAudioTracks = { showAudioTrackSheet = true },
        onOpenSleepTimer = { showSleepSheet = true },
        onToggleAudioOnly = { audioOnlyMode = !audioOnlyMode; interactionTick++ },
        onToggleMute = {
          isMuted = !isMuted
          activeEngine?.setMuted(isMuted)
          interactionTick++
        },
        onToggleFullscreen = {
          fullscreen = !fullscreen
          interactionTick++
        },
        onToggleRotate = {
          isLandscape = !isLandscape
          interactionTick++
        },
        onLockControls = {
          isLocked = true
          controlsVisible = true
          interactionTick++
        },
        onOpenBookmarks = {
          if (videoBookmarks.isEmpty()) showAddBookmarkDialog = true
          else showBookmarksSheet = true
          interactionTick++
        },
        onEnterPip = { enterPip() },
        onOpenExternal = { openExternalVideo() },
        onShare = { shareVideo() },
        onDismiss = { showMoreSheet = false }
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
