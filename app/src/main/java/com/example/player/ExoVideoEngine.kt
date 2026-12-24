package com.example.player

import android.content.Context
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.example.domain.model.VideoAspectMode
import com.example.network.NetworkModule
import java.io.File
import java.util.Locale

@OptIn(UnstableApi::class)
class ExoVideoEngine(
  context: Context,
  private val spec: VideoMediaSpec,
  private val listener: VideoEngineListener
) : VideoPlaybackEngine {

  override val engineType: VideoEngineType = VideoEngineType.EXOPLAYER

  private val appContext = context.applicationContext
  private var released = false
  private var playerView: PlayerView? = null

  private val okHttpFactory = OkHttpDataSource.Factory(NetworkModule.downloadOkHttpClient)
  private val dataSourceFactory = DefaultDataSource.Factory(appContext, okHttpFactory)
  private val extractorsFactory = DefaultExtractorsFactory()
    .setConstantBitrateSeekingEnabled(true)
    .setTsExtractorFlags(
      DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
    )
  private val renderersFactory = DefaultRenderersFactory(appContext)
    .setEnableDecoderFallback(true)

  private val player: ExoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
    .setAudioAttributes(
      AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build(),
      true
    )
    .setHandleAudioBecomingNoisy(true)
    .build()

  private var _hasRenderableVideoTrack = false
  private var _hasAudioTrack = false
  private var _videoWidth = 0
  private var _videoHeight = 0
  private var _isBuffering = true
  private var _subtitlesEnabled = spec.subtitlesEnabled
  private var _audioTracks: List<UnifiedTrackOption> = emptyList()
  private var _subtitleTracks: List<UnifiedTrackOption> = emptyList()
  private var _selectedAudioTrackId: String? = null
  private var _selectedSubtitleTrackId: String? = null
  private var _aspectMode: VideoAspectMode = spec.aspectMode

  override val currentPositionMs: Long
    get() = if (released) 0L else player.currentPosition.coerceAtLeast(0L)

  override val durationMs: Long
    get() = if (released) 0L else player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L

  override val bufferedPositionMs: Long
    get() = if (released) 0L else player.bufferedPosition.coerceAtLeast(0L)

  override val isPlaying: Boolean
    get() = !released && player.isPlaying

  override val isBuffering: Boolean
    get() = _isBuffering

  override val videoWidth: Int
    get() = _videoWidth

  override val videoHeight: Int
    get() = _videoHeight

  override val hasRenderableVideoTrack: Boolean
    get() = _hasRenderableVideoTrack || (_videoWidth > 0 && _videoHeight > 0)

  override val isReadyWithAudioOnly: Boolean
    get() = !released &&
      player.playbackState == Player.STATE_READY &&
      _hasAudioTrack &&
      !hasRenderableVideoTrack

  override val playbackSpeed: Float
    get() = if (released) 1.0f else player.playbackParameters.speed

  override val isMuted: Boolean
    get() = !released && player.volume == 0f

  override val isLooping: Boolean
    get() = !released && player.repeatMode == Player.REPEAT_MODE_ONE

  override val subtitlesEnabled: Boolean
    get() = _subtitlesEnabled

  override val audioTracks: List<UnifiedTrackOption>
    get() = _audioTracks

  override val subtitleTracks: List<UnifiedTrackOption>
    get() = _subtitleTracks

  override val selectedAudioTrackId: String?
    get() = _selectedAudioTrackId

  override val selectedSubtitleTrackId: String?
    get() = _selectedSubtitleTrackId

  private val playerListener = object : Player.Listener {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
      if (!released) listener.onIsPlayingChanged(isPlaying)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
      if (released) return
      val buffering = playbackState == Player.STATE_BUFFERING
      if (buffering != _isBuffering) {
        _isBuffering = buffering
        listener.onBufferingChanged(buffering)
      }
      if (playbackState == Player.STATE_ENDED) {
        listener.onEnded()
      }
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
      if (released) return
      _videoWidth = videoSize.width
      _videoHeight = videoSize.height
      listener.onVideoSizeChanged(videoSize.width, videoSize.height)
    }

    override fun onTracksChanged(tracks: Tracks) {
      if (released) return
      updateTracks(tracks)
    }

    override fun onPlayerError(error: PlaybackException) {
      if (released) return
      _isBuffering = false
      listener.onBufferingChanged(false)
      listener.onError(formatExoError(error))
    }
  }

  init {
    player.addListener(playerListener)
    player.repeatMode = if (spec.isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    player.volume = if (spec.isMuted) 0f else 1f
    player.setPlaybackSpeed(spec.playbackSpeed.coerceIn(0.25f, 4.0f))
    applySubtitleDisabled(!spec.subtitlesEnabled)

    val mainUri = if (spec.isLocal) Uri.fromFile(File(spec.urlOrPath)) else Uri.parse(spec.urlOrPath)
    val subConfigs = spec.subtitleSources.map { sub ->
      val subUri = if (sub.isLocal) Uri.fromFile(File(sub.urlOrPath)) else Uri.parse(sub.urlOrPath)
      MediaItem.SubtitleConfiguration.Builder(subUri)
        .setMimeType(sub.mimeType)
        .setLabel(sub.label)
        .setLanguage(guessLanguageCode(sub.label))
        .setSelectionFlags(if (spec.subtitlesEnabled) C.SELECTION_FLAG_DEFAULT else 0)
        .build()
    }
    val mediaItem = MediaItem.Builder()
      .setUri(mainUri)
      .setSubtitleConfigurations(subConfigs)
      .build()

    player.setMediaItem(mediaItem, spec.startPositionMs.coerceAtLeast(0L))
    player.playWhenReady = spec.autoPlay
    player.prepare()
  }

  override fun createVideoView(context: Context): View {
    val view = PlayerView(context).apply {
      useController = false
      layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
      )
      resizeMode = _aspectMode.toExoResizeMode()
      setShutterBackgroundColor(android.graphics.Color.BLACK)
      subtitleView?.apply {
        setStyle(
          CaptionStyleCompat(
            android.graphics.Color.WHITE,
            android.graphics.Color.argb(150, 0, 0, 0),
            android.graphics.Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
            android.graphics.Color.BLACK,
            null
          )
        )
        setFractionalTextSize(0.052f)
      }
      this.player = this@ExoVideoEngine.player
    }
    playerView = view
    return view
  }

  override fun detachVideoView() {
    playerView?.player = null
    playerView = null
  }

  override fun play() {
    if (!released) player.play()
  }

  override fun pause() {
    if (!released) player.pause()
  }

  override fun seekTo(positionMs: Long) {
    if (!released) {
      val clamped = if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else positionMs.coerceAtLeast(0L)
      player.seekTo(clamped)
    }
  }

  override fun setPlaybackSpeed(speed: Float) {
    if (!released) player.setPlaybackSpeed(speed.coerceIn(0.25f, 4.0f))
  }

  override fun setMuted(muted: Boolean) {
    if (!released) player.volume = if (muted) 0f else 1f
  }

  override fun setLooping(looping: Boolean) {
    if (!released) {
      player.repeatMode = if (looping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
  }

  override fun setAspectMode(mode: VideoAspectMode) {
    _aspectMode = mode
    playerView?.resizeMode = mode.toExoResizeMode()
  }

  override fun setSubtitlesEnabled(enabled: Boolean) {
    _subtitlesEnabled = enabled
    if (released) return
    applySubtitleDisabled(!enabled)
    if (enabled && _selectedSubtitleTrackId == null) {
      _subtitleTracks.firstOrNull()?.let { selectSubtitleTrack(it) }
    }
  }

  private fun applySubtitleDisabled(disabled: Boolean) {
    player.trackSelectionParameters = player.trackSelectionParameters
      .buildUpon()
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)
      .build()
  }

  override fun selectSubtitleTrack(track: UnifiedTrackOption) {
    if (released) return
    val group = track.exoTrackGroup ?: return
    _subtitlesEnabled = true
    _selectedSubtitleTrackId = track.id
    player.trackSelectionParameters = player.trackSelectionParameters
      .buildUpon()
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
      .setOverrideForType(TrackSelectionOverride(group, listOf(track.exoTrackIndex)))
      .build()
  }

  override fun selectAudioTrack(track: UnifiedTrackOption) {
    if (released) return
    val group = track.exoTrackGroup ?: return
    _selectedAudioTrackId = track.id
    player.trackSelectionParameters = player.trackSelectionParameters
      .buildUpon()
      .setOverrideForType(TrackSelectionOverride(group, listOf(track.exoTrackIndex)))
      .build()
  }

  override fun release() {
    if (released) return
    released = true
    detachVideoView()
    player.removeListener(playerListener)
    player.release()
  }

  private fun updateTracks(tracks: Tracks) {
    var videoCount = 0
    var audioCount = 0
    val newAudio = mutableListOf<UnifiedTrackOption>()
    val newSubs = mutableListOf<UnifiedTrackOption>()
    var selAudio: String? = null
    var selSub: String? = null

    tracks.groups.forEachIndexed { gIdx, group ->
      when (group.type) {
        C.TRACK_TYPE_VIDEO -> {
          for (tIdx in 0 until group.length) {
            if (group.isTrackSupported(tIdx)) videoCount++
          }
        }
        C.TRACK_TYPE_AUDIO -> {
          for (tIdx in 0 until group.length) {
            if (!group.isTrackSupported(tIdx)) continue
            audioCount++
            val fmt = group.getTrackFormat(tIdx)
            val id = "exo_a_${gIdx}_$tIdx"
            val label = formatTrackLabel(fmt, "Audio ${newAudio.size + 1}")
            val details = buildList {
              if (fmt.channelCount > 0) add("${fmt.channelCount}ch")
              if (fmt.sampleRate > 0) add("${fmt.sampleRate / 1000} kHz")
              fmt.sampleMimeType?.substringAfterLast('/')?.uppercase(Locale.US)?.let { add(it) }
            }.joinToString(" • ").ifBlank { null }
            newAudio.add(
              UnifiedTrackOption(
                id = id,
                label = label,
                subtitle = details,
                exoTrackGroup = group.mediaTrackGroup,
                exoTrackIndex = tIdx
              )
            )
            if (group.isTrackSelected(tIdx)) selAudio = id
          }
        }
        C.TRACK_TYPE_TEXT -> {
          for (tIdx in 0 until group.length) {
            if (!group.isTrackSupported(tIdx)) continue
            val fmt = group.getTrackFormat(tIdx)
            val id = "exo_s_${gIdx}_$tIdx"
            val label = formatTrackLabel(fmt, "Subtitle ${newSubs.size + 1}")
            val details = fmt.sampleMimeType?.substringAfterLast('/')?.uppercase(Locale.US)
            newSubs.add(
              UnifiedTrackOption(
                id = id,
                label = label,
                subtitle = details,
                exoTrackGroup = group.mediaTrackGroup,
                exoTrackIndex = tIdx
              )
            )
            if (group.isTrackSelected(tIdx)) selSub = id
          }
        }
      }
    }

    _hasRenderableVideoTrack = videoCount > 0
    _hasAudioTrack = audioCount > 0
    _audioTracks = newAudio
    _subtitleTracks = newSubs
    _selectedAudioTrackId = selAudio ?: _selectedAudioTrackId
    _selectedSubtitleTrackId = selSub ?: _selectedSubtitleTrackId

    listener.onTracksChanged(
      videoTrackCount = videoCount,
      audioTracks = newAudio,
      subtitleTracks = newSubs,
      selectedAudioId = _selectedAudioTrackId,
      selectedSubtitleId = _selectedSubtitleTrackId
    )
  }

  private fun formatTrackLabel(format: Format, fallback: String): String {
    val label = format.label?.trim()
    val lang = format.language?.trim()?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
    val langDisplay = lang?.let {
      Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH).takeIf { d -> d.isNotBlank() } ?: it
    }
    return when {
      !label.isNullOrBlank() && !langDisplay.isNullOrBlank() && !label.contains(langDisplay, ignoreCase = true) ->
        "$label ($langDisplay)"
      !label.isNullOrBlank() -> label
      !langDisplay.isNullOrBlank() -> langDisplay
      else -> fallback
    }
  }

  private fun guessLanguageCode(fileName: String): String? {
    val lower = fileName.lowercase(Locale.US)
    return when {
      lower.contains(".en.") || lower.contains("_en") || lower.contains("english") -> "en"
      lower.contains(".bn.") || lower.contains("_bn") || lower.contains("bengali") -> "bn"
      lower.contains(".es.") || lower.contains("_es") || lower.contains("spanish") -> "es"
      lower.contains(".fr.") || lower.contains("_fr") || lower.contains("french") -> "fr"
      lower.contains(".de.") || lower.contains("_de") || lower.contains("german") -> "de"
      lower.contains(".hi.") || lower.contains("_hi") || lower.contains("hindi") -> "hi"
      else -> null
    }
  }

  private fun formatExoError(error: PlaybackException): String {
    val cause = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
    return when (error.errorCode) {
      PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
      PlaybackException.ERROR_CODE_DECODING_FAILED,
      PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
      PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
        "Unsupported video or audio format on ExoPlayer."
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
        "Network connection failed while streaming this video."
      PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
        cause ?: "The server rejected the video request."
      PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
        "Video file was not found."
      PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
      PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
        "Unable to read this video container format."
      else -> cause ?: error.errorCodeName.replace('_', ' ').lowercase(Locale.US)
        .replaceFirstChar { it.uppercase(Locale.US) }
    }
  }

  private fun VideoAspectMode.toExoResizeMode(): Int = when (this) {
    VideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    VideoAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    VideoAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
  }
}
