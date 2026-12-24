package com.example.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.example.core.FormatUtils
import com.example.database.ListeningProgressEntity
import com.example.domain.model.ArchiveFile
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AudioTrackItem(
  val identifier: String,
  val itemTitle: String,
  val creator: String,
  val fileName: String,
  val title: String,
  val uri: String,
  val thumbnailUrl: String
)

data class PlaybackUiState(
  val hasActiveMedia: Boolean = false,
  val identifier: String = "",
  val itemTitle: String = "",
  val trackTitle: String = "",
  val fileName: String = "",
  val creator: String = "",
  val thumbnailUrl: String = "",
  val isPlaying: Boolean = false,
  val positionMs: Long = 0L,
  val bufferedMs: Long = 0L,
  val durationMs: Long = 0L,
  val speed: Float = 1.0f,
  val pitch: Float = 1.0f,
  val skipSilenceEnabled: Boolean = false,
  val loudnessBoostDb: Int = 0,
  val loudnessSupported: Boolean = true,
  val isHoldBoosting: Boolean = false,
  val holdBoostSpeed: Float = 2.0f,
  val repeatMode: Int = Player.REPEAT_MODE_OFF,
  val shuffleEnabled: Boolean = false,
  val playlist: List<AudioTrackItem> = emptyList(),
  val currentIndex: Int = 0,
  val sleepTimerRemainingSec: Int? = null,
  val sleepAtEndOfTrack: Boolean = false,
  val abPointAMs: Long? = null,
  val abPointBMs: Long? = null
)

class MediaPlaybackController(
  private val context: Context,
  private val libraryRepository: LibraryRepository,
  private val settingsDataStore: SettingsDataStore
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var controller: MediaController? = null
  private var tickerJob: Job? = null
  private var sleepTimerJob: Job? = null

  private val _state = MutableStateFlow(PlaybackUiState())
  val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

  private fun ensureConnected(onReady: (MediaController) -> Unit) {
    val existing = controller
    if (existing != null && existing.isConnected) {
      onReady(existing)
      return
    }
    val token = SessionToken(context, ComponentName(context, LibrixPlaybackService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    controllerFuture = future
    future.addListener({
      runCatching {
        val mc = future.get()
        controller = mc
        attachListener(mc)
        syncAudioEffectsFromService(mc)
        onReady(mc)
      }
    }, MoreExecutors.directExecutor())
  }

  private fun attachListener(mc: MediaController) {
    mc.addListener(object : Player.Listener {
      override fun onIsPlayingChanged(isPlaying: Boolean) {
        syncStateFromPlayer(mc)
        if (isPlaying) startTicker() else stopTicker()
      }

      override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && _state.value.sleepAtEndOfTrack) {
          mc.pause()
          _state.update { it.copy(sleepAtEndOfTrack = false, sleepTimerRemainingSec = null) }
          persistProgress()
        }
        syncStateFromPlayer(mc)
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED && _state.value.sleepAtEndOfTrack) {
          _state.update { it.copy(sleepAtEndOfTrack = false, sleepTimerRemainingSec = null) }
          persistProgress()
        }
        syncStateFromPlayer(mc)
      }

      override fun onRepeatModeChanged(repeatMode: Int) {
        _state.update { it.copy(repeatMode = repeatMode) }
      }

      override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
      }

      override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        if (!_state.value.isHoldBoosting) {
          _state.update {
            it.copy(
              speed = playbackParameters.speed.coerceIn(0.5f, 3.0f),
              pitch = playbackParameters.pitch.coerceIn(0.75f, 1.25f)
            )
          }
        }
      }
    })
  }

  private var skipSilenceOverriddenByApp: Boolean = false

  private fun syncAudioEffectsFromService(mc: MediaController) {
    val cmd = SessionCommand(LibrixPlaybackService.ACTION_GET_AUDIO_EFFECTS, Bundle.EMPTY)
    val future = mc.sendCustomCommand(cmd, Bundle.EMPTY)
    future.addListener({
      runCatching {
        val result = future.get()
        if (result.resultCode == SessionResult.RESULT_SUCCESS) {
          val extras = result.extras
          _state.update {
            it.copy(
              skipSilenceEnabled = if (skipSilenceOverriddenByApp) {
                it.skipSilenceEnabled
              } else {
                extras.getBoolean(LibrixPlaybackService.EXTRA_ENABLED, it.skipSilenceEnabled)
              },
              loudnessBoostDb = (extras.getInt(LibrixPlaybackService.EXTRA_GAIN_MB, it.loudnessBoostDb * 100) / 100)
                .coerceIn(0, 15),
              loudnessSupported = extras.getBoolean(LibrixPlaybackService.EXTRA_SUPPORTED, true)
            )
          }
        }
      }
    }, MoreExecutors.directExecutor())
  }

  fun playArchiveAudio(
    identifier: String,
    itemTitle: String,
    creator: String,
    thumbnailUrl: String,
    audioFiles: List<ArchiveFile>,
    startFileName: String? = null,
    localFilesMap: Map<String, File> = emptyMap()
  ) {
    if (audioFiles.isEmpty()) return
    val tracks = audioFiles.map { f ->
      val local = localFilesMap[f.name]
      val uriStr = if (local != null && local.exists()) {
        Uri.fromFile(local).toString()
      } else {
        FormatUtils.downloadUrlFor(identifier, f.name)
      }
      AudioTrackItem(
        identifier = identifier,
        itemTitle = itemTitle,
        creator = creator,
        fileName = f.name,
        title = f.title ?: f.name.substringAfterLast('/'),
        uri = uriStr,
        thumbnailUrl = thumbnailUrl
      )
    }
    val startIdx = startFileName?.let { target ->
      tracks.indexOfFirst { it.fileName == target }.takeIf { it >= 0 }
    } ?: 0

    scope.launch {
      val prefs = settingsDataStore.getCurrent()
      val savedPos = if (prefs.autoResumeMedia) {
        libraryRepository.getListeningProgress(identifier, tracks[startIdx].fileName)?.positionMs ?: 0L
      } else 0L

      ensureConnected { mc ->
        val mediaItems = tracks.map { t ->
          MediaItem.Builder()
            .setMediaId("${t.identifier}::${t.fileName}")
            .setUri(t.uri)
            .setMediaMetadata(
              MediaMetadata.Builder()
                .setTitle(t.title)
                .setArtist(t.creator)
                .setAlbumTitle(t.itemTitle)
                .setArtworkUri(Uri.parse(t.thumbnailUrl))
                .build()
            )
            .build()
        }
        val currentPitch = _state.value.pitch.coerceIn(0.75f, 1.25f)
        _state.update {
          it.copy(
            hasActiveMedia = true,
            identifier = identifier,
            itemTitle = itemTitle,
            creator = creator,
            thumbnailUrl = thumbnailUrl,
            playlist = tracks,
            currentIndex = startIdx,
            trackTitle = tracks[startIdx].title,
            fileName = tracks[startIdx].fileName,
            speed = prefs.defaultPlaybackSpeed,
            bufferedMs = 0L
          )
        }
        mc.setMediaItems(mediaItems, startIdx, savedPos)
        mc.setPlaybackParameters(PlaybackParameters(prefs.defaultPlaybackSpeed, currentPitch))
        setSkipSilence(prefs.audioSkipSilenceDefault)
        mc.prepare()
        mc.play()
        startTicker()
      }
    }
  }

  fun togglePlayPause() {
    val mc = controller ?: return
    if (mc.isPlaying) {
      mc.pause()
      persistProgress()
    } else {
      mc.play()
    }
  }

  fun pause() {
    val mc = controller ?: return
    if (mc.isPlaying) {
      mc.pause()
      persistProgress()
    }
  }

  fun seekTo(positionMs: Long) {
    val mc = controller ?: return
    val clamped = positionMs.coerceAtLeast(0L)
    mc.seekTo(clamped)
    _state.update { it.copy(positionMs = clamped) }
  }

  fun skipNext() {
    controller?.seekToNextMediaItem()
  }

  fun skipPrevious() {
    controller?.seekToPreviousMediaItem()
  }

  fun jumpToIndex(index: Int) {
    val mc = controller ?: return
    if (index in 0 until mc.mediaItemCount) {
      mc.seekTo(index, 0L)
      mc.play()
    }
  }

  fun moveQueueItem(fromIndex: Int, toIndex: Int) {
    val mc = controller ?: return
    val tracks = _state.value.playlist
    if (fromIndex == toIndex || fromIndex !in tracks.indices || toIndex !in tracks.indices) return
    val mutable = tracks.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    mc.moveMediaItem(fromIndex, toIndex)
    val newCurrentIdx = mc.currentMediaItemIndex.coerceIn(0, (mutable.size - 1).coerceAtLeast(0))
    _state.update {
      it.copy(
        playlist = mutable,
        currentIndex = newCurrentIdx,
        trackTitle = mutable.getOrNull(newCurrentIdx)?.title ?: it.trackTitle,
        fileName = mutable.getOrNull(newCurrentIdx)?.fileName ?: it.fileName
      )
    }
  }

  fun playNext(index: Int) {
    val tracks = _state.value.playlist
    val cur = _state.value.currentIndex
    if (index !in tracks.indices || index == cur) return
    val target = if (index < cur) cur else (cur + 1).coerceAtMost(tracks.lastIndex)
    if (index != target) {
      moveQueueItem(index, target)
    }
  }

  fun removeQueueItem(index: Int) {
    val mc = controller ?: return
    val tracks = _state.value.playlist
    if (index !in tracks.indices) return
    if (tracks.size == 1) {
      stopAndClear()
      return
    }
    val mutable = tracks.toMutableList()
    mutable.removeAt(index)
    mc.removeMediaItem(index)
    val newCurrentIdx = mc.currentMediaItemIndex.coerceIn(0, (mutable.size - 1).coerceAtLeast(0))
    _state.update {
      it.copy(
        playlist = mutable,
        currentIndex = newCurrentIdx,
        trackTitle = mutable.getOrNull(newCurrentIdx)?.title ?: it.trackTitle,
        fileName = mutable.getOrNull(newCurrentIdx)?.fileName ?: it.fileName
      )
    }
  }

  fun setPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.5f, 3.0f)
    val pitch = _state.value.pitch.coerceIn(0.75f, 1.25f)
    controller?.setPlaybackParameters(PlaybackParameters(clamped, pitch))
    _state.update { it.copy(speed = clamped, isHoldBoosting = false) }
  }

  fun setPlaybackPitch(pitch: Float) {
    val clamped = pitch.coerceIn(0.75f, 1.25f)
    val speed = _state.value.speed.coerceIn(0.5f, 3.0f)
    controller?.setPlaybackParameters(PlaybackParameters(speed, clamped))
    _state.update { it.copy(pitch = clamped) }
  }

  fun resetSpeedAndPitch() {
    controller?.setPlaybackParameters(PlaybackParameters(1.0f, 1.0f))
    _state.update { it.copy(speed = 1.0f, pitch = 1.0f, isHoldBoosting = false) }
  }

  fun setSkipSilence(enabled: Boolean) {
    skipSilenceOverriddenByApp = true
    _state.update { it.copy(skipSilenceEnabled = enabled) }
    val mc = controller ?: return
    if (!mc.isConnected) return
    val args = Bundle().apply { putBoolean(LibrixPlaybackService.EXTRA_ENABLED, enabled) }
    val cmd = SessionCommand(LibrixPlaybackService.ACTION_SET_SKIP_SILENCE, Bundle.EMPTY)
    mc.sendCustomCommand(cmd, args)
  }

  fun setLoudnessBoostDb(db: Int) {
    val clampedDb = db.coerceIn(0, 15)
    _state.update { it.copy(loudnessBoostDb = clampedDb) }
    val mc = controller ?: return
    if (!mc.isConnected) return
    val args = Bundle().apply { putInt(LibrixPlaybackService.EXTRA_GAIN_MB, clampedDb * 100) }
    val cmd = SessionCommand(LibrixPlaybackService.ACTION_SET_LOUDNESS_BOOST, Bundle.EMPTY)
    val future = mc.sendCustomCommand(cmd, args)
    future.addListener({
      runCatching {
        val result = future.get()
        if (result.resultCode == SessionResult.RESULT_SUCCESS) {
          val supported = result.extras.getBoolean(LibrixPlaybackService.EXTRA_SUPPORTED, true)
          val actualDb = (result.extras.getInt(LibrixPlaybackService.EXTRA_GAIN_MB, clampedDb * 100) / 100)
            .coerceIn(0, 15)
          _state.update {
            it.copy(
              loudnessSupported = supported,
              loudnessBoostDb = if (supported) actualDb else 0
            )
          }
        }
      }
    }, MoreExecutors.directExecutor())
  }

  fun startHoldSpeedBoost(boostSpeed: Float) {
    val mc = controller ?: return
    val clamped = boostSpeed.coerceIn(1.5f, 3.0f)
    val pitch = _state.value.pitch.coerceIn(0.75f, 1.25f)
    mc.setPlaybackParameters(PlaybackParameters(clamped, pitch))
    _state.update { it.copy(isHoldBoosting = true, holdBoostSpeed = clamped) }
  }

  fun stopHoldSpeedBoost() {
    val mc = controller ?: return
    val base = _state.value.speed.coerceIn(0.5f, 3.0f)
    val pitch = _state.value.pitch.coerceIn(0.75f, 1.25f)
    mc.setPlaybackParameters(PlaybackParameters(base, pitch))
    _state.update { it.copy(isHoldBoosting = false) }
  }

  fun setAbPointA() {
    val pos = controller?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
    _state.update { it.copy(abPointAMs = pos, abPointBMs = null) }
  }

  fun setAbPointB() {
    val pointA = _state.value.abPointAMs ?: return
    val pos = controller?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
    if (pos > pointA + 500L) {
      _state.update { it.copy(abPointBMs = pos) }
    }
  }

  fun clearAbLoop() {
    _state.update { it.copy(abPointAMs = null, abPointBMs = null) }
  }

  fun cycleRepeatMode() {
    val mc = controller ?: return
    val next = when (mc.repeatMode) {
      Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
      Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
      else -> Player.REPEAT_MODE_OFF
    }
    mc.repeatMode = next
  }

  fun toggleShuffle() {
    val mc = controller ?: return
    mc.shuffleModeEnabled = !mc.shuffleModeEnabled
  }

  fun setSleepTimer(minutes: Int?) {
    sleepTimerJob?.cancel()
    if (minutes == null || minutes <= 0) {
      _state.update { it.copy(sleepTimerRemainingSec = null, sleepAtEndOfTrack = false) }
      return
    }
    _state.update { it.copy(sleepAtEndOfTrack = false) }
    sleepTimerJob = scope.launch {
      var remaining = minutes * 60
      while (remaining > 0) {
        _state.update { it.copy(sleepTimerRemainingSec = remaining) }
        delay(1000L)
        remaining--
      }
      _state.update { it.copy(sleepTimerRemainingSec = null, sleepAtEndOfTrack = false) }
      controller?.pause()
      persistProgress()
    }
  }

  fun setSleepAtEndOfTrack() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    _state.update { it.copy(sleepTimerRemainingSec = null, sleepAtEndOfTrack = true) }
  }

  fun stopAndClear() {
    val prev = _state.value
    persistProgress()
    stopTicker()
    sleepTimerJob?.cancel()
    controller?.stop()
    controller?.clearMediaItems()
    _state.value = PlaybackUiState(
      pitch = prev.pitch,
      skipSilenceEnabled = prev.skipSilenceEnabled,
      loudnessBoostDb = prev.loudnessBoostDb,
      loudnessSupported = prev.loudnessSupported
    )
  }

  private fun syncStateFromPlayer(mc: MediaController) {
    val tracks = _state.value.playlist
    val idx = mc.currentMediaItemIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
    val currentTrack = tracks.getOrNull(idx)
    val trackChanged = currentTrack?.fileName != _state.value.fileName
    _state.update {
      it.copy(
        hasActiveMedia = mc.mediaItemCount > 0,
        isPlaying = mc.isPlaying,
        currentIndex = idx,
        trackTitle = currentTrack?.title ?: it.trackTitle,
        fileName = currentTrack?.fileName ?: it.fileName,
        positionMs = mc.currentPosition.coerceAtLeast(0L),
        bufferedMs = mc.bufferedPosition.coerceAtLeast(0L),
        durationMs = mc.duration.coerceAtLeast(0L),
        repeatMode = mc.repeatMode,
        shuffleEnabled = mc.shuffleModeEnabled,
        abPointAMs = if (trackChanged) null else it.abPointAMs,
        abPointBMs = if (trackChanged) null else it.abPointBMs
      )
    }
  }

  private fun startTicker() {
    tickerJob?.cancel()
    tickerJob = scope.launch {
      var ticks = 0
      while (true) {
        val mc = controller
        if (mc != null && mc.isConnected) {
          val pos = mc.currentPosition.coerceAtLeast(0L)
          val buf = mc.bufferedPosition.coerceAtLeast(0L)
          val a = _state.value.abPointAMs
          val b = _state.value.abPointBMs
          if (a != null && b != null && b > a && pos >= b && mc.isPlaying) {
            mc.seekTo(a)
          }
          _state.update {
            it.copy(
              positionMs = pos,
              bufferedMs = buf,
              durationMs = mc.duration.coerceAtLeast(0L),
              isPlaying = mc.isPlaying
            )
          }
          ticks++
          if (ticks % 20 == 0 && mc.isPlaying) {
            persistProgress()
          }
        }
        delay(250L)
      }
    }
  }

  private fun stopTicker() {
    tickerJob?.cancel()
    tickerJob = null
  }

  private fun persistProgress() {
    val s = _state.value
    if (!s.hasActiveMedia || s.identifier.isBlank() || s.fileName.isBlank()) return
    scope.launch(Dispatchers.IO) {
      libraryRepository.saveListeningProgress(
        ListeningProgressEntity(
          identifier = s.identifier,
          itemTitle = s.itemTitle,
          fileName = s.fileName,
          creator = s.creator,
          positionMs = s.positionMs,
          durationMs = s.durationMs,
          mediaKind = "audio",
          thumbnailUrl = s.thumbnailUrl
        )
      )
    }
  }
}
