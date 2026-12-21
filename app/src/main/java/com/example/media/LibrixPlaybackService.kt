package com.example.media

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.network.NetworkModule
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

class LibrixPlaybackService : MediaSessionService() {

  companion object {
    const val ACTION_SET_SKIP_SILENCE = "com.librix.archive.SET_SKIP_SILENCE"
    const val ACTION_SET_LOUDNESS_BOOST = "com.librix.archive.SET_LOUDNESS_BOOST"
    const val ACTION_GET_AUDIO_EFFECTS = "com.librix.archive.GET_AUDIO_EFFECTS"

    const val EXTRA_ENABLED = "extra_enabled"
    const val EXTRA_GAIN_MB = "extra_gain_mb"
    const val EXTRA_SUPPORTED = "extra_supported"
    const val MAX_LOUDNESS_GAIN_MB = 1500
  }

  private var mediaSession: MediaSession? = null
  private var exoPlayer: ExoPlayer? = null
  private var loudnessEnhancer: LoudnessEnhancer? = null
  private var loudnessGainMb: Int = 0
  private var loudnessSupported: Boolean = true
  private var skipSilenceEnabled: Boolean = false

  @OptIn(UnstableApi::class)
  override fun onCreate() {
    super.onCreate()
    val audioAttributes = AudioAttributes.Builder()
      .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
      .setUsage(C.USAGE_MEDIA)
      .build()

    val okHttpDataSourceFactory = OkHttpDataSource.Factory(
      okhttp3.Call.Factory { request -> NetworkModule.downloadOkHttpClient.newCall(request) }
    )
    val dataSourceFactory = DefaultDataSource.Factory(this, okHttpDataSourceFactory)

    val player = ExoPlayer.Builder(this)
      .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
      .setAudioAttributes(audioAttributes, true)
      .setHandleAudioBecomingNoisy(true)
      .setWakeMode(C.WAKE_MODE_NETWORK)
      .build()

    player.addListener(object : Player.Listener {
      override fun onAudioSessionIdChanged(audioSessionId: Int) {
        attachLoudnessEnhancer(audioSessionId)
      }
    })
    exoPlayer = player

    val launchIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      this,
      0,
      launchIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val sessionCallback = object : MediaSession.Callback {
      override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
      ): MediaSession.ConnectionResult {
        val base = super.onConnect(session, controller)
        val commands = base.availableSessionCommands.buildUpon()
          .add(SessionCommand(ACTION_SET_SKIP_SILENCE, Bundle.EMPTY))
          .add(SessionCommand(ACTION_SET_LOUDNESS_BOOST, Bundle.EMPTY))
          .add(SessionCommand(ACTION_GET_AUDIO_EFFECTS, Bundle.EMPTY))
          .build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
          .setAvailableSessionCommands(commands)
          .setAvailablePlayerCommands(base.availablePlayerCommands)
          .build()
      }

      override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle
      ): ListenableFuture<SessionResult> {
        return when (customCommand.customAction) {
          ACTION_SET_SKIP_SILENCE -> {
            val enabled = args.getBoolean(EXTRA_ENABLED, false)
            skipSilenceEnabled = enabled
            exoPlayer?.skipSilenceEnabled = enabled
            Futures.immediateFuture(
              SessionResult(SessionResult.RESULT_SUCCESS, buildEffectsBundle())
            )
          }

          ACTION_SET_LOUDNESS_BOOST -> {
            val gainMb = args.getInt(EXTRA_GAIN_MB, 0).coerceIn(0, MAX_LOUDNESS_GAIN_MB)
            loudnessGainMb = gainMb
            applyLoudnessGain(gainMb)
            Futures.immediateFuture(
              SessionResult(SessionResult.RESULT_SUCCESS, buildEffectsBundle())
            )
          }

          ACTION_GET_AUDIO_EFFECTS -> {
            Futures.immediateFuture(
              SessionResult(SessionResult.RESULT_SUCCESS, buildEffectsBundle())
            )
          }

          else -> super.onCustomCommand(session, controller, customCommand, args)
        }
      }
    }

    mediaSession = MediaSession.Builder(this, player)
      .setSessionActivity(pendingIntent)
      .setCallback(sessionCallback)
      .build()
  }

  private fun buildEffectsBundle(): Bundle {
    return Bundle().apply {
      putBoolean(EXTRA_ENABLED, skipSilenceEnabled)
      putInt(EXTRA_GAIN_MB, loudnessGainMb)
      putBoolean(EXTRA_SUPPORTED, loudnessSupported)
    }
  }

  @OptIn(UnstableApi::class)
  private fun attachLoudnessEnhancer(audioSessionId: Int) {
    releaseLoudnessEnhancer()
    if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) {
      return
    }
    try {
      val enhancer = LoudnessEnhancer(audioSessionId)
      enhancer.setTargetGain(loudnessGainMb)
      enhancer.enabled = loudnessGainMb > 0
      loudnessEnhancer = enhancer
      loudnessSupported = true
    } catch (_: Throwable) {
      loudnessEnhancer = null
      loudnessSupported = false
      loudnessGainMb = 0
    }
  }

  @OptIn(UnstableApi::class)
  private fun applyLoudnessGain(gainMb: Int) {
    val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
    val existing = loudnessEnhancer
    if (existing != null) {
      try {
        existing.setTargetGain(clamped)
        existing.enabled = clamped > 0
        loudnessSupported = true
        return
      } catch (_: Throwable) {
        releaseLoudnessEnhancer()
      }
    }
    val sessionId = exoPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
    if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) {
      // Audio session may not be initialized yet; keep requested gain to apply once active.
      return
    }
    attachLoudnessEnhancer(sessionId)
  }

  private fun releaseLoudnessEnhancer() {
    try {
      loudnessEnhancer?.release()
    } catch (_: Throwable) {
      // Ignore cleanup errors on OEM audio HALs.
    } finally {
      loudnessEnhancer = null
    }
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  override fun onTaskRemoved(rootIntent: Intent?) {
    val player = mediaSession?.player
    if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
      stopSelf()
    }
  }

  override fun onDestroy() {
    releaseLoudnessEnhancer()
    mediaSession?.run {
      player.release()
      release()
      mediaSession = null
    }
    exoPlayer = null
    super.onDestroy()
  }
}
