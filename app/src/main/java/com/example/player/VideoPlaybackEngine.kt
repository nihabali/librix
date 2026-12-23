package com.example.player

import android.content.Context
import android.view.View
import androidx.media3.common.TrackGroup
import com.example.core.FormatUtils
import com.example.domain.model.VideoAspectMode

enum class VideoEngineType(val badge: String, val displayName: String) {
  EXOPLAYER("EXO", "ExoPlayer"),
  LIBVLC("VLC", "VLC")
}

data class UnifiedTrackOption(
  val id: String,
  val label: String,
  val subtitle: String? = null,
  val exoTrackGroup: TrackGroup? = null,
  val exoTrackIndex: Int = 0,
  val vlcTrackId: Int? = null
)

sealed interface FallbackDecision {
  data class FallbackToVlc(val reason: String) : FallbackDecision
  data class ShowError(val message: String) : FallbackDecision
}

/**
 * Pure engine selection & fallback policy (unit-tested independently of Android views).
 */
object VideoEngineSelector {

  fun initialEngineFor(fileNameOrUrl: String): VideoEngineType {
    return if (FormatUtils.prefersLibVlc(fileNameOrUrl)) {
      VideoEngineType.LIBVLC
    } else {
      VideoEngineType.EXOPLAYER
    }
  }

  fun canFallbackToVlc(
    currentEngine: VideoEngineType,
    alreadyTriedFallback: Boolean
  ): Boolean {
    return currentEngine == VideoEngineType.EXOPLAYER && !alreadyTriedFallback
  }

  fun decideOnError(
    currentEngine: VideoEngineType,
    alreadyTriedFallback: Boolean,
    errorMessage: String
  ): FallbackDecision {
    return if (canFallbackToVlc(currentEngine, alreadyTriedFallback)) {
      FallbackDecision.FallbackToVlc("Switching to VLC engine…")
    } else {
      FallbackDecision.ShowError(errorMessage.ifBlank { "Unable to play this video." })
    }
  }

  fun decideOnNoVideoDecoded(
    currentEngine: VideoEngineType,
    alreadyTriedFallback: Boolean,
    audioOnlyMode: Boolean
  ): FallbackDecision? {
    if (audioOnlyMode) return null
    return if (canFallbackToVlc(currentEngine, alreadyTriedFallback)) {
      FallbackDecision.FallbackToVlc("Video codec unsupported — switched to VLC")
    } else {
      null
    }
  }
}

interface VideoEngineListener {
  fun onIsPlayingChanged(isPlaying: Boolean)
  fun onBufferingChanged(isBuffering: Boolean)
  fun onEnded()
  fun onVideoSizeChanged(width: Int, height: Int)
  fun onTracksChanged(
    videoTrackCount: Int,
    audioTracks: List<UnifiedTrackOption>,
    subtitleTracks: List<UnifiedTrackOption>,
    selectedAudioId: String?,
    selectedSubtitleId: String?
  )
  fun onError(message: String)
}

data class VideoSubtitleSource(
  val urlOrPath: String,
  val isLocal: Boolean,
  val label: String,
  val mimeType: String
)

data class VideoMediaSpec(
  val urlOrPath: String,
  val isLocal: Boolean,
  val fileName: String,
  val subtitleSources: List<VideoSubtitleSource>,
  val startPositionMs: Long,
  val autoPlay: Boolean,
  val playbackSpeed: Float,
  val isMuted: Boolean,
  val isLooping: Boolean,
  val subtitlesEnabled: Boolean,
  val aspectMode: VideoAspectMode
)

/**
 * Common interface implemented by both Media3 ExoPlayer and libVLC engines so
 * [com.example.ui.screens.VideoPlayerScreen] keeps one UI and full feature parity.
 */
interface VideoPlaybackEngine {
  val engineType: VideoEngineType
  val currentPositionMs: Long
  val durationMs: Long
  val bufferedPositionMs: Long
  val isPlaying: Boolean
  val isBuffering: Boolean
  val videoWidth: Int
  val videoHeight: Int
  val hasRenderableVideoTrack: Boolean
  val isReadyWithAudioOnly: Boolean
  val playbackSpeed: Float
  val isMuted: Boolean
  val isLooping: Boolean
  val subtitlesEnabled: Boolean
  val audioTracks: List<UnifiedTrackOption>
  val subtitleTracks: List<UnifiedTrackOption>
  val selectedAudioTrackId: String?
  val selectedSubtitleTrackId: String?

  fun createVideoView(context: Context): View
  fun detachVideoView()
  fun play()
  fun pause()
  fun seekTo(positionMs: Long)
  fun setPlaybackSpeed(speed: Float)
  fun setMuted(muted: Boolean)
  fun setLooping(looping: Boolean)
  fun setAspectMode(mode: VideoAspectMode)
  fun setSubtitlesEnabled(enabled: Boolean)
  fun selectSubtitleTrack(track: UnifiedTrackOption)
  fun selectAudioTrack(track: UnifiedTrackOption)
  fun release()
}
