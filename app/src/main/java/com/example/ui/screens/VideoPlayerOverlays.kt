package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.example.ui.components.ExpressiveCookieShape
import com.example.ui.components.SheetScrollContainer
import kotlin.math.abs

internal typealias VideoTrackOption = UnifiedTrackOption

internal sealed interface VideoSleepOption {
  data object Off : VideoSleepOption
  data class Minutes(val minutes: Int) : VideoSleepOption
  data object EndOfVideo : VideoSleepOption
}

/**
 * Shared minimal Material 3 Expressive visual tokens for video overlays.
 * Uses borderless icons over smooth gradient scrims and soft translucent tonal
 * fills for active/HUD states — zero heavy pill borders or harsh shadows.
 */
internal object VideoControlStyle {
  val IconPrimary = Color.White
  val IconSecondary = Color.White.copy(alpha = 0.88f)
  val TextSecondary = Color.White.copy(alpha = 0.72f)
  val SubtleFill = Color.White.copy(alpha = 0.14f)
  val SubtleFillStrong = Color.White.copy(alpha = 0.24f)
  val HudBg = Color(0xCC121418)
  val AccentSurface = Color(0xFFF6F7FA)
  val OnAccentSurface = Color(0xFF14161A)
  val SheetBg = Color(0xFF14161A)
  val SheetCardBg = Color(0xFF21242B)
  val SheetBorder = Color.White.copy(alpha = 0.08f)
  val SquircleFill = Color.Black.copy(alpha = 0.44f)
  val ErrorTint = Color(0xFFEF5350)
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

/**
 * Minimal borderless circular icon button for the video overlay top bar.
 * Transparent at rest over the gradient scrim; gently highlighted when active.
 */
@Composable
internal fun FrostedTopIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color = VideoControlStyle.IconPrimary,
  highlighted: Boolean = false
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .size(48.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
  ) {
    Surface(
      color = if (highlighted) VideoControlStyle.SubtleFillStrong else Color.Transparent,
      shape = CircleShape,
      modifier = Modifier.size(36.dp)
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = contentDescription,
          tint = tint,
          modifier = Modifier.size(21.dp)
        )
      }
    }
  }
}

/**
 * Compact Material 3 quick-action pill for the video bottom control bar.
 * Keeps a full 48.dp touch target while drawing a sleek 32.dp translucent capsule
 * when active — never an oversized solid white slab.
 */
@Composable
internal fun PlayerControlChip(
  icon: ImageVector,
  label: String,
  contentDescription: String,
  active: Boolean = false,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val contentTint = if (active) Color.White else VideoControlStyle.IconSecondary
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
  ) {
    Surface(
      color = if (active) VideoControlStyle.SubtleFillStrong else Color.Transparent,
      shape = CircleShape
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
          .height(32.dp)
          .padding(horizontal = 10.dp)
      ) {
        Icon(
          imageVector = icon,
          contentDescription = contentDescription,
          tint = contentTint,
          modifier = Modifier.size(18.dp)
        )
        Text(
          text = label,
          color = contentTint,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
          maxLines = 1,
          softWrap = false
        )
      }
    }
  }
}

/**
 * Compact borderless icon-only action button for the video bottom control bar.
 * Reserves a full 48.dp touch target while keeping active fill refined to a 36.dp soft circle.
 */
@Composable
internal fun CompactVideoIconToggle(
  icon: ImageVector,
  contentDescription: String,
  active: Boolean = false,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val tint = if (active) Color.White else VideoControlStyle.IconSecondary
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .size(48.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
  ) {
    Surface(
      color = if (active) VideoControlStyle.SubtleFillStrong else Color.Transparent,
      shape = CircleShape,
      modifier = Modifier.size(36.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = contentDescription,
          tint = tint,
          modifier = Modifier.size(20.dp)
        )
        if (active) {
          Spacer(Modifier.height(2.dp))
          Box(
            modifier = Modifier
              .size(4.dp)
              .clip(CircleShape)
              .background(Color.White)
          )
        }
      }
    }
  }
}

/**
 * Restrained, borderless status badge for resolution (e.g., 1080p) and active sleep timers.
 */
@Composable
internal fun VideoBadgePill(
  text: String,
  modifier: Modifier = Modifier,
  textColor: Color = Color.White,
  containerColor: Color = VideoControlStyle.SubtleFill,
  leadingIcon: ImageVector? = null
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(8.dp),
    modifier = modifier
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
      if (leadingIcon != null) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          tint = textColor,
          modifier = Modifier.size(12.dp)
        )
      }
      Text(
        text = text,
        color = textColor,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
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
    color = VideoControlStyle.HudBg,
    shape = RoundedCornerShape(24.dp)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .width(46.dp)
        .padding(vertical = 14.dp, horizontal = 4.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = Color.White,
        modifier = Modifier.size(19.dp)
      )
      Box(
        modifier = Modifier
          .width(6.dp)
          .height(88.dp)
          .clip(CircleShape)
          .background(Color.White.copy(alpha = 0.22f)),
        contentAlignment = Alignment.BottomCenter
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height((88f * clamped).dp)
            .clip(CircleShape)
            .background(VideoControlStyle.AccentSurface)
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
    color = VideoControlStyle.HudBg,
    shape = CircleShape,
    modifier = modifier
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(7.dp),
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
      Icon(
        imageVector = if (deltaMs >= 0L) Icons.Default.FastForward else Icons.Default.FastRewind,
        contentDescription = "Seeking",
        tint = Color.White,
        modifier = Modifier.size(17.dp)
      )
      Text(
        text = FormatUtils.formatDurationMs(targetMs),
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false
      )
      if (deltaMs != 0L) {
        Text(
          text = "$sign${FormatUtils.formatDurationMs(abs(deltaMs))}",
          color = VideoControlStyle.TextSecondary,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Medium,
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
    targetValue = if (tick % 2 == 0) 1f else 1.08f,
    animationSpec = spring(dampingRatio = 0.55f, stiffness = 620f),
    label = "double_tap_pulse"
  )
  Box(
    modifier = modifier
      .fillMaxWidth(0.36f)
      .fillMaxHeight()
      .background(
        Brush.horizontalGradient(
          colors = if (isForward) {
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.22f), Color.Black.copy(alpha = 0.44f))
          } else {
            listOf(Color.Black.copy(alpha = 0.44f), Color.Black.copy(alpha = 0.22f), Color.Transparent)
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
      Icon(
        imageVector = if (isForward) Icons.Default.FastForward else Icons.Default.FastRewind,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(30.dp)
      )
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
            Color.Black.copy(alpha = 0.74f),
            Color.Black.copy(alpha = 0.88f)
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
            color = VideoControlStyle.AccentSurface,
            trackColor = Color.White.copy(alpha = 0.16f),
            strokeWidth = 3.5.dp,
            modifier = Modifier.size(94.dp)
          )
        }
        val cookieShape = ExpressiveCookieShape(lobes = 9, depthFraction = 0.08f)
        Surface(
          onClick = onReplay,
          color = VideoControlStyle.AccentSurface,
          shape = cookieShape,
          modifier = Modifier
            .size(76.dp)
            .clip(cookieShape)
            .testTag("video_replay_btn")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Replay,
              contentDescription = "Replay video",
              tint = VideoControlStyle.OnAccentSurface,
              modifier = Modifier.size(34.dp)
            )
          }
        }
      }
      Text(
        text = "Playback Finished",
        color = Color.White,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold
      )
      Text(
        text = title,
        color = VideoControlStyle.TextSecondary,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
      )
      if (countdownSeconds != null) {
        Text(
          text = "Replaying in ${countdownSeconds}s…",
          color = Color.White,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Medium
        )
      }
      Spacer(Modifier.height(6.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (countdownSeconds != null) {
          Button(
            onClick = onCancelCountdown,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = VideoControlStyle.SubtleFill,
              contentColor = Color.White
            ),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Cancel")
          }
        } else {
          Button(
            onClick = onClose,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = VideoControlStyle.SubtleFill,
              contentColor = Color.White
            ),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Close")
          }
        }
        Button(
          onClick = onReplay,
          shape = RoundedCornerShape(24.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = VideoControlStyle.AccentSurface,
            contentColor = VideoControlStyle.OnAccentSurface
          ),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Replay", fontWeight = FontWeight.Bold)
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
            Color.Black.copy(alpha = 0.95f)
          )
        )
      ),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(horizontal = 28.dp)
    ) {
      Surface(
        color = VideoControlStyle.ErrorTint.copy(alpha = 0.16f),
        shape = RoundedCornerShape(24.dp)
      ) {
        Icon(
          imageVector = Icons.Default.ErrorOutline,
          contentDescription = "Playback error",
          tint = VideoControlStyle.ErrorTint,
          modifier = Modifier
            .padding(16.dp)
            .size(34.dp)
        )
      }
      Text(
        text = "Unable to Play Video",
        color = Color.White,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
      )
      Text(
        text = errorMessage,
        color = Color.White.copy(alpha = 0.82f),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis
      )
      VideoBadgePill(
        text = engineSummary,
        textColor = VideoControlStyle.TextSecondary,
        containerColor = VideoControlStyle.SubtleFill
      )
      Spacer(Modifier.height(4.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Button(
          onClick = onOpenExternal,
          shape = RoundedCornerShape(24.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = VideoControlStyle.SubtleFill,
            contentColor = Color.White
          ),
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
          shape = RoundedCornerShape(24.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = VideoControlStyle.AccentSurface,
            contentColor = VideoControlStyle.OnAccentSurface
          ),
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
          Text("Retry", maxLines = 1, fontWeight = FontWeight.Bold)
        }
      }
      Text(
        text = "External apps cannot receive Librix login cookies, proxy, or SmartDNS settings.",
        color = Color.White.copy(alpha = 0.54f),
        style = MaterialTheme.typography.labelSmall,
        textAlign = TextAlign.Center
      )
      TextButton(
        onClick = onClose,
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("Close", color = VideoControlStyle.TextSecondary)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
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
    containerColor = VideoControlStyle.SheetBg,
    titleContentColor = Color.White,
    textContentColor = Color.White.copy(alpha = 0.86f),
    shape = RoundedCornerShape(28.dp),
    title = {
      Text(
        text = "Playback Speed",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          speeds.forEach { spd ->
            val selected = abs(currentSpeed - spd) < 0.04f
            FilterChip(
              selected = selected,
              onClick = { onSelectSpeed(spd) },
              shape = RoundedCornerShape(14.dp),
              label = {
                Text(
                  text = formatSpeedLabel(spd),
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
              },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = VideoControlStyle.SheetCardBg,
                labelColor = Color.White.copy(alpha = 0.88f),
                selectedContainerColor = VideoControlStyle.AccentSurface,
                selectedLabelColor = VideoControlStyle.OnAccentSurface
              ),
              border = null
            )
          }
        }
        HorizontalDivider(color = VideoControlStyle.SheetBorder)
        Text(
          text = "Long-Press Boost Speed",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = Color.White
        )
        Text(
          text = "Hold anywhere on the video to speed up playback. Release to return.",
          style = MaterialTheme.typography.bodySmall,
          color = VideoControlStyle.TextSecondary
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          boostOptions.forEach { boost ->
            val selected = abs(holdSpeedBoost - boost) < 0.04f
            FilterChip(
              selected = selected,
              onClick = { onSelectHoldBoost(boost) },
              shape = RoundedCornerShape(14.dp),
              label = {
                Text(
                  text = formatSpeedLabel(boost),
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
              },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = VideoControlStyle.SheetCardBg,
                labelColor = Color.White.copy(alpha = 0.88f),
                selectedContainerColor = VideoControlStyle.AccentSurface,
                selectedLabelColor = VideoControlStyle.OnAccentSurface
              ),
              border = null,
              modifier = Modifier.testTag("video_hold_boost_$boost")
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = VideoControlStyle.AccentSurface,
          contentColor = VideoControlStyle.OnAccentSurface
        ),
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("Done", fontWeight = FontWeight.Bold)
      }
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
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = VideoControlStyle.SheetBg,
    contentColor = Color.White,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    SheetScrollContainer { sheetScrollModifier ->
      Column(
        modifier = sheetScrollModifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = "Subtitles",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          modifier = Modifier.padding(bottom = 6.dp)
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
            color = VideoControlStyle.TextSecondary,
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
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = VideoControlStyle.SheetBg,
    contentColor = Color.White,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    SheetScrollContainer { sheetScrollModifier ->
      Column(
        modifier = sheetScrollModifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = "Audio Track",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          modifier = Modifier.padding(bottom = 6.dp)
        )
        if (tracks.isEmpty()) {
          Text(
            text = "Only the default audio stream is available for this video.",
            style = MaterialTheme.typography.bodySmall,
            color = VideoControlStyle.TextSecondary,
            modifier = Modifier.padding(vertical = 12.dp)
          )
        } else {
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
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = VideoControlStyle.SheetBg,
    contentColor = Color.White,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    SheetScrollContainer { sheetScrollModifier ->
      Column(
        modifier = sheetScrollModifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = "Sleep Timer",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = Color.White
        )
        if (remainingSeconds != null && remainingSeconds > 0) {
          Text(
            text = "Stops in ${FormatUtils.formatDurationMs(remainingSeconds * 1000L)}",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.85f),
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
  isMuted: Boolean = false,
  isFullscreen: Boolean = false,
  isLandscape: Boolean = false,
  bookmarksCount: Int = 0,
  @Suppress("UNUSED_PARAMETER") engineDisplayName: String = "",
  onOpenSpeed: () -> Unit,
  onCycleAspect: () -> Unit,
  onOpenSubtitles: () -> Unit,
  onOpenAudioTracks: () -> Unit,
  onOpenSleepTimer: () -> Unit,
  onToggleAudioOnly: () -> Unit,
  onToggleMute: () -> Unit = {},
  onToggleFullscreen: () -> Unit = {},
  onToggleRotate: () -> Unit = {},
  onLockControls: () -> Unit = {},
  onOpenBookmarks: () -> Unit = {},
  onEnterPip: () -> Unit,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onDismiss: () -> Unit
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = VideoControlStyle.SheetBg,
    contentColor = Color.White,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    SheetScrollContainer { sheetScrollModifier ->
      Column(
        modifier = sheetScrollModifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Text(
          text = "Playback Options",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          modifier = Modifier.padding(bottom = 8.dp)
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
          icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
          title = if (isMuted) "Unmute Audio" else "Mute Audio",
          trailing = if (isMuted) "Muted" else "On",
          onClick = { onToggleMute(); onDismiss() }
        )
        SheetActionRow(
          icon = Icons.Default.Bedtime,
          title = "Sleep Timer",
          trailing = sleepSummary,
          onClick = { onDismiss(); onOpenSleepTimer() }
        )
        SheetActionRow(
          icon = if (bookmarksCount > 0) Icons.Default.Bookmark else Icons.Default.BookmarkAdd,
          title = "Timestamp Bookmarks",
          trailing = if (bookmarksCount > 0) "$bookmarksCount" else "Add",
          onClick = { onDismiss(); onOpenBookmarks() }
        )
        SheetActionRow(
          icon = if (audioOnlyMode) Icons.Default.Videocam else Icons.Default.Headphones,
          title = if (audioOnlyMode) "Switch to Video" else "Audio-Only Mode",
          trailing = if (audioOnlyMode) "On" else "Off",
          onClick = { onToggleAudioOnly(); onDismiss() }
        )
        HorizontalDivider(
          color = VideoControlStyle.SheetBorder,
          modifier = Modifier.padding(vertical = 8.dp)
        )
        SheetActionRow(
          icon = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
          title = if (isFullscreen) "Exit Fullscreen" else "Fullscreen",
          onClick = { onToggleFullscreen(); onDismiss() }
        )
        SheetActionRow(
          icon = Icons.Default.ScreenRotation,
          title = if (isLandscape) "Portrait / Auto Rotate" else "Landscape Mode",
          trailing = if (isLandscape) "Landscape" else "Auto",
          onClick = { onToggleRotate(); onDismiss() }
        )
        SheetActionRow(
          icon = Icons.Default.LockOpen,
          title = "Lock Touch Controls",
          onClick = { onLockControls(); onDismiss() }
        )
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
    color = if (selected) VideoControlStyle.SheetCardBg else Color.Transparent,
    shape = RoundedCornerShape(16.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = if (subtitle != null) 58.dp else 50.dp)
        .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          color = Color.White,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = VideoControlStyle.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      if (selected) {
        Surface(
          color = VideoControlStyle.AccentSurface,
          shape = CircleShape,
          modifier = Modifier.size(24.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = "Selected",
              tint = VideoControlStyle.OnAccentSurface,
              modifier = Modifier.size(16.dp)
            )
          }
        }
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
    shape = RoundedCornerShape(16.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .padding(horizontal = 12.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Color.White.copy(alpha = 0.90f),
        modifier = Modifier.size(22.dp)
      )
      Text(
        text = title,
        color = Color.White,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f)
      )
      if (!trailing.isNullOrBlank()) {
        Text(
          text = trailing,
          style = MaterialTheme.typography.labelMedium,
          color = VideoControlStyle.TextSecondary,
          fontWeight = FontWeight.Medium,
          maxLines = 1
        )
      }
    }
  }
}
