package com.example.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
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
  val durationMs: Long = 0L,
  val speed: Float = 1.0f,
  val repeatMode: Int = Player.REPEAT_MODE_OFF,
  val shuffleEnabled: Boolean = false,
  val playlist: List<AudioTrackItem> = emptyList(),
  val currentIndex: Int = 0,
  val sleepTimerRemainingSec: Int? = null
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
        syncStateFromPlayer(mc)
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        syncStateFromPlayer(mc)
      }

      override fun onRepeatModeChanged(repeatMode: Int) {
        _state.update { it.copy(repeatMode = repeatMode) }
      }

      override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
      }
    })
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
            speed = prefs.defaultPlaybackSpeed
          )
        }
        mc.setMediaItems(mediaItems, startIdx, savedPos)
        mc.setPlaybackSpeed(prefs.defaultPlaybackSpeed)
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
    mc.seekTo(positionMs.coerceAtLeast(0L))
    _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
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

  fun setPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.5f, 2.5f)
    controller?.setPlaybackSpeed(clamped)
    _state.update { it.copy(speed = clamped) }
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
      _state.update { it.copy(sleepTimerRemainingSec = null) }
      return
    }
    sleepTimerJob = scope.launch {
      var remaining = minutes * 60
      while (remaining > 0) {
        _state.update { it.copy(sleepTimerRemainingSec = remaining) }
        delay(1000L)
        remaining--
      }
      _state.update { it.copy(sleepTimerRemainingSec = null) }
      controller?.pause()
      persistProgress()
    }
  }

  fun stopAndClear() {
    persistProgress()
    stopTicker()
    sleepTimerJob?.cancel()
    controller?.stop()
    controller?.clearMediaItems()
    _state.value = PlaybackUiState()
  }

  private fun syncStateFromPlayer(mc: MediaController) {
    val tracks = _state.value.playlist
    val idx = mc.currentMediaItemIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
    val currentTrack = tracks.getOrNull(idx)
    _state.update {
      it.copy(
        hasActiveMedia = mc.mediaItemCount > 0,
        isPlaying = mc.isPlaying,
        currentIndex = idx,
        trackTitle = currentTrack?.title ?: it.trackTitle,
        fileName = currentTrack?.fileName ?: it.fileName,
        positionMs = mc.currentPosition.coerceAtLeast(0L),
        durationMs = mc.duration.coerceAtLeast(0L),
        repeatMode = mc.repeatMode,
        shuffleEnabled = mc.shuffleModeEnabled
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
          _state.update {
            it.copy(
              positionMs = mc.currentPosition.coerceAtLeast(0L),
              durationMs = mc.duration.coerceAtLeast(0L),
              isPlaying = mc.isPlaying
            )
          }
          ticks++
          if (ticks % 5 == 0 && mc.isPlaying) {
            persistProgress()
          }
        }
        delay(1000L)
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
