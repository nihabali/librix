package com.example.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.example.core.FormatUtils
import com.example.domain.model.VideoAspectMode
import com.example.network.NetworkModule
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * libVLC 3.x playback engine behind [VideoPlaybackEngine].
 *
 * Remote HTTP/HTTPS playback and external subtitles are routed through a pinned
 * [LoopbackMediaProxy] backed by [NetworkModule.downloadOkHttpClient], so libVLC
 * transparently inherits:
 * - Archive.org login cookies (scoped strictly to HTTPS *.archive.org hops)
 * - HTTP proxy + Basic authentication and SOCKS5 proxy settings
 * - SmartDNS / DoH resolution and IPv4-first ordering
 */
class VlcVideoEngine(
  context: Context,
  private val spec: VideoMediaSpec,
  private val listener: VideoEngineListener
) : VideoPlaybackEngine {

  override val engineType: VideoEngineType = VideoEngineType.LIBVLC

  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private val released = AtomicBoolean(false)

  private val loopbackProxy: LoopbackMediaProxy? =
    if (!spec.isLocal || spec.subtitleSources.any { !it.isLocal }) {
      LoopbackMediaProxy { NetworkModule.downloadOkHttpClient }
    } else {
      null
    }

  private val libVlc: LibVLC = LibVLC(
    appContext,
    arrayListOf(
      "--no-drop-late-frames",
      "--no-skip-frames",
      "--network-caching=1500",
      "--file-caching=600",
      "--live-caching=1500",
      "--no-stats",
      "--android-display-chroma", "RV32"
    )
  )

  private val mediaPlayer: MediaPlayer = MediaPlayer(libVlc)
  private var videoLayout: VLCVideoLayout? = null
  private var layoutChangeListener: View.OnLayoutChangeListener? = null
  private var attachStateListener: View.OnAttachStateChangeListener? = null
  @Volatile private var attached = false
  @Volatile private var mediaPrepared = false

  @Volatile private var _isPlaying = false
  @Volatile private var _isBuffering = true
  @Volatile private var _videoWidth = 0
  @Volatile private var _videoHeight = 0
  @Volatile private var _durationMs = 0L
  @Volatile private var _currentPosMs = spec.startPositionMs.coerceAtLeast(0L)
  @Volatile private var _playbackSpeed = spec.playbackSpeed.coerceIn(0.25f, 4.0f)
  @Volatile private var _isMuted = spec.isMuted
  @Volatile private var _isLooping = spec.isLooping
  @Volatile private var _subtitlesEnabled = spec.subtitlesEnabled
  @Volatile private var _aspectMode = spec.aspectMode
  @Volatile private var _lastSpuTrackId: Int? = null
  @Volatile private var _audioTracks: List<UnifiedTrackOption> = emptyList()
  @Volatile private var _subtitleTracks: List<UnifiedTrackOption> = emptyList()
  @Volatile private var _selectedAudioTrackId: String? = null
  @Volatile private var _selectedSubtitleTrackId: String? = null
  @Volatile private var _videoTrackCount = 0
  @Volatile private var pendingStartSeekMs: Long = spec.startPositionMs.coerceAtLeast(0L)
  @Volatile private var pendingAutoPauseAfterLoad: Boolean = !spec.autoPlay
  @Volatile private var hasEverStarted = false

  private val voutListener = MediaPlayer.EventListener { event ->
    if (released.get()) return@EventListener
    when (event.type) {
      MediaPlayer.Event.Opening -> {
        postMain {
          _isBuffering = true
          listener.onBufferingChanged(true)
        }
      }
      MediaPlayer.Event.Buffering -> {
        val buffering = event.buffering < 100f
        if (buffering != _isBuffering) {
          _isBuffering = buffering
          postMain { listener.onBufferingChanged(buffering) }
        }
      }
      MediaPlayer.Event.Playing -> {
        hasEverStarted = true
        _isPlaying = true
        _isBuffering = false
        val seekTarget = pendingStartSeekMs
        if (seekTarget > 0L) {
          pendingStartSeekMs = 0L
          runCatching { mediaPlayer.time = seekTarget }
        }
        runCatching {
          mediaPlayer.rate = _playbackSpeed
          mediaPlayer.volume = if (_isMuted) 0 else 100
        }
        if (pendingAutoPauseAfterLoad) {
          pendingAutoPauseAfterLoad = false
          runCatching { mediaPlayer.pause() }
        }
        postMain {
          listener.onBufferingChanged(false)
          listener.onIsPlayingChanged(_isPlaying)
          refreshTracksAndSize()
        }
      }
      MediaPlayer.Event.Paused -> {
        _isPlaying = false
        postMain { listener.onIsPlayingChanged(false) }
      }
      MediaPlayer.Event.Stopped -> {
        _isPlaying = false
        postMain { listener.onIsPlayingChanged(false) }
      }
      MediaPlayer.Event.TimeChanged -> {
        if (event.timeChanged >= 0L) _currentPosMs = event.timeChanged
      }
      MediaPlayer.Event.LengthChanged -> {
        if (event.lengthChanged > 0L) _durationMs = event.lengthChanged
      }
      MediaPlayer.Event.Vout -> {
        postMain { refreshTracksAndSize() }
      }
      MediaPlayer.Event.ESAdded,
      MediaPlayer.Event.ESDeleted,
      MediaPlayer.Event.ESSelected -> {
        postMain { refreshTracksAndSize() }
      }
      MediaPlayer.Event.EndReached -> {
        _isPlaying = false
        if (_isLooping && !released.get()) {
          postMain {
            // Re-prepare playback cleanly from start on loop toggle
            val media = buildMedia()
            if (media != null) {
              mediaPlayer.media = media
              media.release()
              mediaPlayer.play()
            }
          }
        } else {
          postMain {
            listener.onIsPlayingChanged(false)
            listener.onEnded()
          }
        }
      }
      MediaPlayer.Event.EncounteredError -> {
        _isPlaying = false
        _isBuffering = false
        postMain {
          listener.onBufferingChanged(false)
          listener.onIsPlayingChanged(false)
          listener.onError("VLC could not play this video stream or file.")
        }
      }
    }
  }

  override val currentPositionMs: Long
    get() {
      if (released.get()) return _currentPosMs
      val live = runCatching { mediaPlayer.time }.getOrDefault(-1L)
      return if (live >= 0L) {
        _currentPosMs = live
        live
      } else {
        _currentPosMs
      }
    }

  override val durationMs: Long
    get() {
      if (released.get()) return _durationMs
      val live = runCatching { mediaPlayer.length }.getOrDefault(-1L)
      return if (live > 0L) {
        _durationMs = live
        live
      } else {
        _durationMs
      }
    }

  override val bufferedPositionMs: Long
    get() = currentPositionMs

  override val isPlaying: Boolean
    get() = !released.get() && _isPlaying

  override val isBuffering: Boolean
    get() = _isBuffering

  override val videoWidth: Int
    get() = _videoWidth

  override val videoHeight: Int
    get() = _videoHeight

  override val hasRenderableVideoTrack: Boolean
    get() = _videoTrackCount > 0 || (_videoWidth > 0 && _videoHeight > 0)

  override val isReadyWithAudioOnly: Boolean
    get() = hasEverStarted && _audioTracks.isNotEmpty() && !hasRenderableVideoTrack

  override val playbackSpeed: Float
    get() = _playbackSpeed

  override val isMuted: Boolean
    get() = _isMuted

  override val isLooping: Boolean
    get() = _isLooping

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

  init {
    mediaPlayer.setEventListener(voutListener)
    mediaPlayer.rate = _playbackSpeed
    mediaPlayer.volume = if (_isMuted) 0 else 100
  }

  private fun buildMedia(): Media? {
    val uri = if (spec.isLocal) {
      Uri.fromFile(File(spec.urlOrPath))
    } else {
      val ext = FormatUtils.fileExtensionOf(spec.fileName).ifBlank {
        FormatUtils.fileExtensionOf(spec.urlOrPath)
      }.ifBlank { "mp4" }
      val relayUrl = loopbackProxy?.register(spec.urlOrPath, ext) ?: return null
      Uri.parse(relayUrl)
    }

    return Media(libVlc, uri).apply {
      setHWDecoderEnabled(true, false)
      spec.subtitleSources.forEach { sub ->
        val subUri = if (sub.isLocal) {
          Uri.fromFile(File(sub.urlOrPath))
        } else {
          val subExt = FormatUtils.fileExtensionOf(sub.label).ifBlank { "srt" }
          loopbackProxy?.register(sub.urlOrPath, subExt)?.let { Uri.parse(it) }
        }
        if (subUri != null) {
          addSlave(IMedia.Slave(IMedia.Slave.Type.Subtitle, 4, subUri.toString()))
        }
      }
    }
  }

  private fun attachAndStartIfReady(layout: VLCVideoLayout) {
    if (released.get() || videoLayout !== layout) return
    if (!layout.isAttachedToWindow || layout.width <= 0 || layout.height <= 0) return

    if (!attached) {
      runCatching {
        mediaPlayer.attachViews(layout, null, true, false)
        attached = true
        val targetScale = _aspectMode.toVlcScaleType()
        if (mediaPlayer.videoScale != targetScale) {
          mediaPlayer.videoScale = targetScale
        }
      }
    }

    if (attached && !mediaPrepared) {
      val media = buildMedia()
      if (media == null) {
        listener.onError("Unable to initialize VLC stream relay.")
        return
      }
      mediaPrepared = true
      mediaPlayer.media = media
      media.release()
      mediaPlayer.play()
    } else if (attached && !hasEverStarted && !pendingAutoPauseAfterLoad) {
      runCatching {
        if (!mediaPlayer.isPlaying) {
          mediaPlayer.play()
        }
      }
    }
  }

  override fun createVideoView(context: Context): View {
    detachVideoView()
    val layout = VLCVideoLayout(context).apply {
      layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
      )
      setBackgroundColor(android.graphics.Color.BLACK)
    }
    videoLayout = layout

    val onLayoutChange = View.OnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
      val w = right - left
      val h = bottom - top
      if (w > 0 && h > 0 && !released.get() && videoLayout === v) {
        v.post { attachAndStartIfReady(layout) }
      }
    }
    val onAttachChange = object : View.OnAttachStateChangeListener {
      override fun onViewAttachedToWindow(v: View) {
        if (v.width > 0 && v.height > 0 && !released.get() && videoLayout === v) {
          v.post { attachAndStartIfReady(layout) }
        }
      }

      override fun onViewDetachedFromWindow(v: View) = Unit
    }
    layoutChangeListener = onLayoutChange
    attachStateListener = onAttachChange
    layout.addOnLayoutChangeListener(onLayoutChange)
    layout.addOnAttachStateChangeListener(onAttachChange)

    if (!released.get() && layout.isAttachedToWindow && layout.width > 0 && layout.height > 0) {
      attachAndStartIfReady(layout)
    }
    return layout
  }

  override fun detachVideoView() {
    val layout = videoLayout
    layoutChangeListener?.let { listener ->
      runCatching { layout?.removeOnLayoutChangeListener(listener) }
    }
    attachStateListener?.let { listener ->
      runCatching { layout?.removeOnAttachStateChangeListener(listener) }
    }
    layoutChangeListener = null
    attachStateListener = null
    if (attached) {
      attached = false
      runCatching { mediaPlayer.detachViews() }
    }
    videoLayout = null
  }

  override fun play() {
    if (released.get()) return
    pendingAutoPauseAfterLoad = false
    if (!attached || !mediaPrepared) {
      videoLayout?.let { postMain { attachAndStartIfReady(it) } }
      return
    }
    runCatching {
      if (!mediaPlayer.isPlaying) {
        if (mediaPlayer.playerState == IMedia.State.Ended) {
          val media = buildMedia()
          if (media != null) {
            mediaPlayer.media = media
            media.release()
          }
        }
        mediaPlayer.play()
      }
    }
  }

  override fun pause() {
    if (released.get()) return
    pendingAutoPauseAfterLoad = true
    runCatching { mediaPlayer.pause() }
  }

  override fun seekTo(positionMs: Long) {
    if (released.get()) return
    val clamped = if (_durationMs > 0L) positionMs.coerceIn(0L, _durationMs) else positionMs.coerceAtLeast(0L)
    _currentPosMs = clamped
    if (!hasEverStarted) {
      pendingStartSeekMs = clamped
    } else {
      runCatching { mediaPlayer.time = clamped }
    }
  }

  override fun setPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.25f, 4.0f)
    _playbackSpeed = clamped
    if (!released.get()) {
      runCatching { mediaPlayer.rate = clamped }
    }
  }

  override fun setMuted(muted: Boolean) {
    _isMuted = muted
    if (!released.get()) {
      runCatching { mediaPlayer.volume = if (muted) 0 else 100 }
    }
  }

  override fun setLooping(looping: Boolean) {
    _isLooping = looping
  }

  override fun setAspectMode(mode: VideoAspectMode) {
    _aspectMode = mode
    val layout = videoLayout
    if (!released.get() && attached && layout != null && layout.width > 0 && layout.height > 0) {
      val targetScale = mode.toVlcScaleType()
      runCatching {
        if (mediaPlayer.videoScale != targetScale) {
          mediaPlayer.videoScale = targetScale
        }
      }
    }
  }

  override fun setSubtitlesEnabled(enabled: Boolean) {
    _subtitlesEnabled = enabled
    if (released.get()) return
    if (!enabled) {
      val current = runCatching { mediaPlayer.spuTrack }.getOrDefault(-1)
      if (current >= 0) _lastSpuTrackId = current
      runCatching { mediaPlayer.spuTrack = -1 }
    } else {
      val target = _lastSpuTrackId
        ?: _subtitleTracks.firstOrNull()?.vlcTrackId
        ?: return
      runCatching { mediaPlayer.spuTrack = target }
      _selectedSubtitleTrackId = "vlc_s_$target"
    }
  }

  override fun selectSubtitleTrack(track: UnifiedTrackOption) {
    val trackId = track.vlcTrackId ?: return
    if (released.get()) return
    _subtitlesEnabled = true
    _lastSpuTrackId = trackId
    _selectedSubtitleTrackId = track.id
    runCatching { mediaPlayer.spuTrack = trackId }
  }

  override fun selectAudioTrack(track: UnifiedTrackOption) {
    val trackId = track.vlcTrackId ?: return
    if (released.get()) return
    _selectedAudioTrackId = track.id
    runCatching { mediaPlayer.audioTrack = trackId }
  }

  override fun release() {
    if (!released.compareAndSet(false, true)) return
    mediaPlayer.setEventListener(null)
    detachVideoView()
    val playerToClose = mediaPlayer
    val vlcToClose = libVlc
    val proxyToClose = loopbackProxy
    Thread({
      runCatching { proxyToClose?.close() }
      runCatching { playerToClose.stop() }
      runCatching { playerToClose.release() }
      runCatching { vlcToClose.release() }
    }, "librix-vlc-release").apply {
      isDaemon = true
      start()
    }
  }

  private fun refreshTracksAndSize() {
    if (released.get()) return
    val currentVideoTrack = runCatching { mediaPlayer.currentVideoTrack }.getOrNull()
    if (currentVideoTrack != null && currentVideoTrack.width > 0 && currentVideoTrack.height > 0) {
      if (currentVideoTrack.width != _videoWidth || currentVideoTrack.height != _videoHeight) {
        _videoWidth = currentVideoTrack.width
        _videoHeight = currentVideoTrack.height
        listener.onVideoSizeChanged(_videoWidth, _videoHeight)
      }
    }

    val vCount = runCatching { mediaPlayer.videoTracksCount }.getOrDefault(0).coerceAtLeast(0)
    _videoTrackCount = vCount

    val currentAudioId = runCatching { mediaPlayer.audioTrack }.getOrDefault(-1)
    val rawAudio = runCatching { mediaPlayer.audioTracks }.getOrNull().orEmpty()
    val newAudio = rawAudio
      .filter { it.id >= 0 }
      .map { desc ->
        UnifiedTrackOption(
          id = "vlc_a_${desc.id}",
          label = desc.name?.takeIf { it.isNotBlank() } ?: "Audio Track ${desc.id}",
          vlcTrackId = desc.id
        )
      }

    val currentSpuId = runCatching { mediaPlayer.spuTrack }.getOrDefault(-1)
    val rawSpu = runCatching { mediaPlayer.spuTracks }.getOrNull().orEmpty()
    val newSubs = rawSpu
      .filter { it.id >= 0 }
      .map { desc ->
        UnifiedTrackOption(
          id = "vlc_s_${desc.id}",
          label = desc.name?.takeIf { it.isNotBlank() } ?: "Subtitle ${desc.id}",
          vlcTrackId = desc.id
        )
      }

    if (!_subtitlesEnabled && currentSpuId >= 0) {
      _lastSpuTrackId = currentSpuId
      runCatching { mediaPlayer.spuTrack = -1 }
    } else if (_subtitlesEnabled && currentSpuId >= 0) {
      _lastSpuTrackId = currentSpuId
    }

    _audioTracks = newAudio
    _subtitleTracks = newSubs
    _selectedAudioTrackId = if (currentAudioId >= 0) "vlc_a_$currentAudioId" else newAudio.firstOrNull()?.id
    _selectedSubtitleTrackId = if (_subtitlesEnabled && currentSpuId >= 0) "vlc_s_$currentSpuId" else _selectedSubtitleTrackId

    listener.onTracksChanged(
      videoTrackCount = vCount,
      audioTracks = newAudio,
      subtitleTracks = newSubs,
      selectedAudioId = _selectedAudioTrackId,
      selectedSubtitleId = _selectedSubtitleTrackId
    )
  }

  private fun postMain(action: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      action()
    } else {
      mainHandler.post(action)
    }
  }

  private fun VideoAspectMode.toVlcScaleType(): MediaPlayer.ScaleType = when (this) {
    VideoAspectMode.FIT -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
    VideoAspectMode.FILL -> MediaPlayer.ScaleType.SURFACE_FILL
    VideoAspectMode.ZOOM -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
  }
}
