package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.player.UnifiedTrackOption
import com.example.ui.components.SheetScrollContainer
import kotlin.math.abs

internal typealias VideoTrackOption = UnifiedTrackOption

internal sealed interface VideoSleepOption {
  data object Off : VideoSleepOption
  data class Minutes(val minutes: Int) : VideoSleepOption
  data object EndOfVideo : VideoSleepOption
}

internal fun formatResolutionBadge(width: Int, height: Int): String? {
  val shortSide = minOf(width, height).takeIf { it > 0 } ?: height.takeIf { it > 0 } ?: return null
  return when {
    shortSide >= 2160 -> "4K"
    shortSide >= 1440 -> "1440p"
    shortSide >= 1080 -> "1080p"
    shortSide >= 720 -> "720p"
    shortSide >= 480 -> "480p"
    shortSide >= 360 -> "360p"
    else -> "${shortSide}p"
  }
}

@Composable
internal fun FrostedTopIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color = Color.White,
  highlighted: Boolean = false
) {
  Surface(
    onClick = onClick,
    color = if (highlighted) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.36f),
    shape = CircleShape,
    border = BorderStroke(
      width = 1.dp,
      color = if (highlighted) Color.White.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.12f)
    ),
    modifier = modifier.size(48.dp)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.fillMaxSize()
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(20.dp)
      )
    }
  }
}

@Composable
internal fun PlayerControlChip(
  icon: ImageVector,
  label: String,
  contentDescription: String,
  active: Boolean = false,
  onClick: () -> Unit
) {
  val tint = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.94f)
  Surface(
    onClick = onClick,
    color = if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent,
    shape = RoundedCornerShape(99.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier
        .height(48.dp)
        .padding(horizontal = 10.dp)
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
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        softWrap = false
      )
    }
  }
}

@Composable
internal fun CompactVerticalHudPill(
  icon: ImageVector,
  contentDescription: String,
  fraction: Float,
  percentText: String
) {
  val clamped by animateFloatAsState(
    targetValue = fraction.coerceIn(0f, 1f),
    animationSpec = spring(dampingRatio = 0.85f, stiffness = 900f),
    label = "hud_bar_fraction"
  )
  Surface(
    color = Color.Black.copy(alpha = 0.68f),
    shape = RoundedCornerShape(99.dp),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .width(42.dp)
        .padding(vertical = 12.dp, horizontal = 4.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = Color.White,
        modifier = Modifier.size(17.dp)
      )
      Box(
        modifier = Modifier
          .width(5.dp)
          .height(84.dp)
          .clip(CircleShape)
          .background(Color.White.copy(alpha = 0.22f)),
        contentAlignment = Alignment.BottomCenter
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height((84f * clamped).dp)
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(
                listOf(Color.White, Color.White.copy(alpha = 0.82f))
              )
            )
        )
      }
      Text(
        text = percentText,
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false
      )
    }
  }
}

@Composable
internal fun FloatingSeekPill(
  targetMs: Long,
  deltaMs: Long,
  modifier: Modifier = Modifier
) {
  val sign = if (deltaMs >= 0L) "+" else "-"
  Surface(
    color = Color.Black.copy(alpha = 0.78f),
    shape = CircleShape,
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
    modifier = modifier
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(7.dp),
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
      Icon(
        imageVector = if (deltaMs >= 0L) Icons.Default.FastForward else Icons.Default.FastRewind,
        contentDescription = "Seeking",
        tint = Color.White,
        modifier = Modifier.size(16.dp)
      )
      Text(
        text = FormatUtils.formatDurationMs(targetMs),
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false
      )
      if (deltaMs != 0L) {
        Text(
          text = "$sign${FormatUtils.formatDurationMs(abs(deltaMs))}",
          color = Color.White.copy(alpha = 0.74f),
          style = MaterialTheme.typography.labelSmall,
          maxLines = 1,
          softWrap = false
        )
      }
    }
  }
}

@Composable
internal fun DoubleTapSeekRipple(
  accumulatedSeconds: Int,
  tick: Int,
  modifier: Modifier = Modifier
) {
  val isForward = accumulatedSeconds >= 0
  val absSec = abs(accumulatedSeconds)
  val pulse by animateFloatAsState(
    targetValue = if (tick % 2 == 0) 1f else 1.09f,
    animationSpec = spring(dampingRatio = 0.5f, stiffness = 600f),
    label = "double_tap_pulse"
  )
  Box(
    modifier = modifier
      .fillMaxWidth(0.36f)
      .fillMaxHeight()
      .background(
        Brush.horizontalGradient(
          colors = if (isForward) {
            listOf(Color.Transparent, Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.24f))
          } else {
            listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.14f), Color.Transparent)
          }
        )
      ),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.graphicsLayer {
        scaleX = pulse
        scaleY = pulse
      }
    ) {
      Surface(
        color = Color.Black.copy(alpha = 0.50f),
        shape = CircleShape,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
      ) {
        Icon(
          imageVector = if (isForward) Icons.Default.FastForward else Icons.Default.FastRewind,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier
            .padding(12.dp)
            .size(28.dp)
        )
      }
      Text(
        text = if (isForward) "+${absSec}s" else "-${absSec}s",
        color = Color.White,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

@Composable
internal fun VideoEndedOverlay(
  title: String,
  countdownSeconds: Int?,
  onReplay: () -> Unit,
  onCancelCountdown: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(
            Color.Black.copy(alpha = 0.72f),
            Color.Black.copy(alpha = 0.86f)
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
      Box(contentAlignment = Alignment.Center) {
        if (countdownSeconds != null) {
          val progress by animateFloatAsState(
            targetValue = (countdownSeconds / 5f).coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 280),
            label = "ended_countdown_ring"
          )
          CircularProgressIndicator(
            progress = { progress },
            color = MaterialTheme.colorScheme.primary,
            trackColor = Color.White.copy(alpha = 0.18f),
            strokeWidth = 4.dp,
            modifier = Modifier.size(76.dp)
          )
        }
        Surface(
          onClick = onReplay,
          color = Color.White.copy(alpha = 0.16f),
          shape = CircleShape,
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
          modifier = Modifier
            .size(64.dp)
            .testTag("video_replay_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Replay,
              contentDescription = "Replay video",
              tint = Color.White,
              modifier = Modifier.size(30.dp)
            )
          }
        }
      }
      Text(
        text = "Playback Finished",
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        text = title,
        color = Color.White.copy(alpha = 0.72f),
        style = MaterialTheme.typography.bodySmall,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
      )
      if (countdownSeconds != null) {
        Text(
          text = "Replaying in ${countdownSeconds}s…",
          color = MaterialTheme.colorScheme.primary,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Medium
        )
      }
      Spacer(Modifier.height(4.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (countdownSeconds != null) {
          OutlinedButton(
            onClick = onCancelCountdown,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Cancel")
          }
        } else {
          OutlinedButton(
            onClick = onClose,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Close")
          }
        }
        Button(
          onClick = onReplay,
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Replay")
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoPlaybackErrorOverlay(
  errorMessage: String,
  engineSummary: String,
  onRetry: () -> Unit,
  onOpenExternal: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(
            Color.Black.copy(alpha = 0.84f),
            Color.Black.copy(alpha = 0.94f)
          )
        )
      ),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .padding(horizontal = 28.dp)
    ) {
      Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.24f),
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
      ) {
        Icon(
          imageVector = Icons.Default.ErrorOutline,
          contentDescription = "Playback error",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier
            .padding(14.dp)
            .size(34.dp)
        )
      }
      Text(
        text = "Unable to Play Video",
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
      )
      Text(
        text = errorMessage,
        color = Color.White.copy(alpha = 0.80f),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis
      )
      Surface(
        color = Color.White.copy(alpha = 0.10f),
        shape = RoundedCornerShape(99.dp)
      ) {
        Text(
          text = engineSummary,
          color = Color.White.copy(alpha = 0.72f),
          style = MaterialTheme.typography.labelSmall,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
      }
      Spacer(Modifier.height(4.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        OutlinedButton(
          onClick = onOpenExternal,
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("video_error_open_external_btn")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(Modifier.width(6.dp))
          Text("Open in another app", maxLines = 1)
        }
        Button(
          onClick = onRetry,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("video_retry_btn")
        ) {
          Icon(
            imageVector = Icons.Default.Replay,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(Modifier.width(6.dp))
          Text("Retry", maxLines = 1)
        }
      }
      Text(
        text = "External apps cannot receive Librix login cookies, proxy, or SmartDNS settings.",
        color = Color.White.copy(alpha = 0.50f),
        style = MaterialTheme.typography.labelSmall,
        textAlign = TextAlign.Center
      )
      TextButton(
        onClick = onClose,
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("Close", color = Color.White.copy(alpha = 0.72f))
      }
    }
  }
}

@Composable
internal fun VideoSpeedDialog(
  currentSpeed: Float,
  holdSpeedBoost: Float,
  onSelectSpeed: (Float) -> Unit,
  onSelectHoldBoost: (Float) -> Unit,
  onDismiss: () -> Unit
) {
  val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)
  val boostOptions = listOf(1.5f, 2.0f, 2.5f, 3.0f)
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Playback Speed") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          speeds.forEach { spd ->
            FilterChip(
              selected = abs(currentSpeed - spd) < 0.04f,
              onClick = { onSelectSpeed(spd) },
              label = { Text(formatSpeedLabel(spd)) }
            )
          }
        }
        HorizontalDivider()
        Text(
          text = "Long-Press Boost Speed",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold
        )
        Text(
          text = "Hold anywhere on the video to play faster. Release to return to normal speed.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          boostOptions.forEach { boost ->
            FilterChip(
              selected = abs(holdSpeedBoost - boost) < 0.04f,
              onClick = { onSelectHoldBoost(boost) },
              label = { Text(formatSpeedLabel(boost)) },
              modifier = Modifier.testTag("video_hold_boost_$boost")
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp)
      ) { Text("Done") }
    }
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoSubtitlePickerSheet(
  subtitlesEnabled: Boolean,
  tracks: List<VideoTrackOption>,
  selectedTrackId: String?,
  onDisableSubtitles: () -> Unit,
  onSelectTrack: (VideoTrackOption) -> Unit,
  onDismiss: () -> Unit
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        text = "Subtitles",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 8.dp)
      )
      SelectableSheetRow(
        title = "Off",
        subtitle = "Hide captions",
        selected = !subtitlesEnabled,
        onClick = {
          onDisableSubtitles()
          onDismiss()
        }
      )
      tracks.forEach { track ->
        SelectableSheetRow(
          title = track.label,
          subtitle = track.subtitle,
          selected = subtitlesEnabled && selectedTrackId == track.id,
          onClick = {
            onSelectTrack(track)
            onDismiss()
          }
        )
      }
      if (tracks.isEmpty()) {
        Text(
          text = "No subtitle tracks detected for this video.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 12.dp)
        )
      }
      Spacer(Modifier.height(12.dp))
    }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoAudioTrackSheet(
  tracks: List<VideoTrackOption>,
  selectedTrackId: String?,
  onSelectTrack: (VideoTrackOption) -> Unit,
  onDismiss: () -> Unit
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        text = "Audio Track",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 8.dp)
      )
      tracks.forEach { track ->
        SelectableSheetRow(
          title = track.label,
          subtitle = track.subtitle,
          selected = selectedTrackId == track.id,
          onClick = {
            onSelectTrack(track)
            onDismiss()
          }
        )
      }
      Spacer(Modifier.height(12.dp))
    }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoSleepTimerSheet(
  activeOption: VideoSleepOption,
  remainingSeconds: Int?,
  onSelect: (VideoSleepOption) -> Unit,
  onDismiss: () -> Unit
) {
  val options = listOf(
    VideoSleepOption.Off to "Off",
    VideoSleepOption.Minutes(15) to "15 minutes",
    VideoSleepOption.Minutes(30) to "30 minutes",
    VideoSleepOption.Minutes(45) to "45 minutes",
    VideoSleepOption.Minutes(60) to "60 minutes",
    VideoSleepOption.EndOfVideo to "End of video"
  )
  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        text = "Sleep Timer",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold
      )
      if (remainingSeconds != null && remainingSeconds > 0) {
        Text(
          text = "Stops in ${FormatUtils.formatDurationMs(remainingSeconds * 1000L)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(bottom = 4.dp)
        )
      } else {
        Spacer(Modifier.height(4.dp))
      }
      options.forEach { (option, label) ->
        SelectableSheetRow(
          title = label,
          selected = activeOption == option,
          onClick = {
            onSelect(option)
            onDismiss()
          }
        )
      }
      Spacer(Modifier.height(12.dp))
    }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoMoreOptionsSheet(
  speedLabel: String,
  aspectLabel: String,
  subtitlesSummary: String,
  hasSubtitles: Boolean,
  audioTrackSummary: String,
  hasMultipleAudioTracks: Boolean,
  sleepSummary: String,
  audioOnlyMode: Boolean,
  canPip: Boolean,
  onOpenSpeed: () -> Unit,
  onCycleAspect: () -> Unit,
  onOpenSubtitles: () -> Unit,
  onOpenAudioTracks: () -> Unit,
  onOpenSleepTimer: () -> Unit,
  onToggleAudioOnly: () -> Unit,
  onEnterPip: () -> Unit,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onDismiss: () -> Unit
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        text = "Playback Options",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 6.dp)
      )
      SheetActionRow(
        icon = Icons.Default.Speed,
        title = "Playback Speed & Boost",
        trailing = speedLabel,
        onClick = { onDismiss(); onOpenSpeed() }
      )
      SheetActionRow(
        icon = Icons.Default.AspectRatio,
        title = "Aspect Ratio",
        trailing = aspectLabel,
        onClick = { onCycleAspect() }
      )
      if (hasSubtitles) {
        SheetActionRow(
          icon = Icons.Default.ClosedCaption,
          title = "Subtitles",
          trailing = subtitlesSummary,
          onClick = { onDismiss(); onOpenSubtitles() }
        )
      }
      if (hasMultipleAudioTracks) {
        SheetActionRow(
          icon = Icons.Default.Audiotrack,
          title = "Audio Track",
          trailing = audioTrackSummary,
          onClick = { onDismiss(); onOpenAudioTracks() }
        )
      }
      SheetActionRow(
        icon = Icons.Default.Bedtime,
        title = "Sleep Timer",
        trailing = sleepSummary,
        onClick = { onDismiss(); onOpenSleepTimer() }
      )
      SheetActionRow(
        icon = if (audioOnlyMode) Icons.Default.Videocam else Icons.Default.Headphones,
        title = if (audioOnlyMode) "Switch to Video" else "Audio-Only Mode",
        trailing = if (audioOnlyMode) "On" else "Off",
        onClick = { onToggleAudioOnly(); onDismiss() }
      )
      HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
      if (canPip) {
        SheetActionRow(
          icon = Icons.Default.PictureInPictureAlt,
          title = "Picture-in-Picture",
          onClick = { onDismiss(); onEnterPip() }
        )
      }
      SheetActionRow(
        icon = Icons.AutoMirrored.Filled.OpenInNew,
        title = "Open in another app",
        onClick = { onDismiss(); onOpenExternal() }
      )
      SheetActionRow(
        icon = Icons.Default.Share,
        title = "Share video",
        onClick = { onDismiss(); onShare() }
      )
      Spacer(Modifier.height(12.dp))
    }
    }
  }
}

@Composable
private fun SelectableSheetRow(
  title: String,
  subtitle: String? = null,
  selected: Boolean,
  onClick: () -> Unit
) {
  Surface(
    onClick = onClick,
    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
    shape = RoundedCornerShape(14.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(if (subtitle != null) 58.dp else 48.dp)
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      if (selected) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = "Selected",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp)
        )
      }
    }
  }
}

@Composable
private fun SheetActionRow(
  icon: ImageVector,
  title: String,
  trailing: String? = null,
  onClick: () -> Unit
) {
  Surface(
    onClick = onClick,
    color = Color.Transparent,
    shape = RoundedCornerShape(14.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(50.dp)
        .padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp)
      )
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f)
      )
      if (!trailing.isNullOrBlank()) {
        Text(
          text = trailing,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1
        )
      }
    }
  }
}
