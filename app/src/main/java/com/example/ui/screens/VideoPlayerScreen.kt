package com.example.ui.screens

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.core.FormatUtils
import com.example.database.ListeningProgressEntity
import com.example.repository.LibraryRepository
import java.io.File
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
@kotlin.OptIn(ExperimentalMaterial3Api::class)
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
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var fullscreen by remember { mutableStateOf(false) }
  var speed by remember { mutableFloatStateOf(defaultSpeed) }
  var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
  var showSpeedDialog by remember { mutableStateOf(false) }
  var subtitlesEnabled by remember { mutableStateOf(subtitleFileNames.isNotEmpty()) }

  val mediaUri = remember(identifier, fileName, localFilePath) {
    val local = localFilePath?.let { File(it) }
    if (local != null && local.exists()) Uri.fromFile(local)
    else Uri.parse(FormatUtils.downloadUrlFor(identifier, fileName))
  }

  val player = remember {
    ExoPlayer.Builder(context).build()
  }

  LaunchedEffect(mediaUri, subtitlesEnabled) {
    val savedPos = if (autoResume) {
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

    player.setMediaItem(item, savedPos)
    player.setPlaybackSpeed(speed)
    player.prepare()
    player.playWhenReady = true
  }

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
      player.release()
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Black,
    topBar = {
      if (!fullscreen) {
        TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Black,
            titleContentColor = Color.White,
            navigationIconContentColor = Color.White,
            actionIconContentColor = Color.White
          ),
          title = {
            Text(itemTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
          },
          navigationIcon = {
            IconButton(onClick = onBack) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
          },
          actions = {
            if (subtitleFileNames.isNotEmpty()) {
              IconButton(onClick = { subtitlesEnabled = !subtitlesEnabled }) {
                Icon(
                  Icons.Default.ClosedCaption,
                  contentDescription = "Toggle subtitles",
                  tint = if (subtitlesEnabled) MaterialTheme.colorScheme.primary else Color.White
                )
              }
            }
            IconButton(onClick = {
              resizeMode = when (resizeMode) {
                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
              }
            }) {
              Icon(Icons.Default.AspectRatio, contentDescription = "Aspect ratio")
            }
            IconButton(onClick = { showSpeedDialog = true }) {
              Icon(Icons.Default.Speed, contentDescription = "Playback speed")
            }
            IconButton(onClick = { fullscreen = true }) {
              Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen")
            }
          }
        )
      }
    }
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black)
        .padding(innerPadding)
    ) {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            this.player = player
            this.resizeMode = resizeMode
            layoutParams = ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT
            )
            useController = true
          }
        },
        update = { view ->
          view.resizeMode = resizeMode
        },
        modifier = Modifier.fillMaxSize()
      )

      if (fullscreen) {
        IconButton(
          onClick = { fullscreen = false },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(12.dp)
        ) {
          Icon(Icons.Default.FullscreenExit, contentDescription = "Exit fullscreen", tint = Color.White)
        }
      }
    }

    if (showSpeedDialog) {
      val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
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
              ) { Text("${spd}x") }
            }
          }
        },
        confirmButton = { TextButton(onClick = { showSpeedDialog = false }) { Text("Close") } }
      )
    }
  }
}
