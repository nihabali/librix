package com.example.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.core.FormatUtils
import com.example.media.AudioTrackItem
import com.example.media.PlaybackUiState
import com.example.ui.components.SheetScrollContainer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

internal fun formatSpeedLabel(speed: Float): String {
  return if (speed % 1f == 0f) {
    String.format(Locale.US, "%.0f×", speed)
  } else {
    String.format(Locale.US, "%.2g×", speed)
  }
}

internal fun formatPitchLabel(pitch: Float): String {
  val clean = String.format(Locale.US, "%.2f", pitch).trimEnd('0').trimEnd('.')
  return "${clean}×"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun AudioQueueSheet(
  playlist: List<AudioTrackItem>,
  currentIndex: Int,
  accentColor: Color,
  canDownload: Boolean,
  onJumpTo: (Int) -> Unit,
  onPlayNext: (Int) -> Unit,
  onMoveItem: (from: Int, to: Int) -> Unit,
  onRemoveItem: (Int) -> Unit,
  onDownloadTrack: (AudioTrackItem) -> Unit,
  onShareTrack: (AudioTrackItem) -> Unit,
  onStopAndClear: () -> Unit,
  onDismiss: () -> Unit
) {
  var reorderUnlocked by remember { mutableStateOf(false) }
  var draggedIndex by remember { mutableIntStateOf(-1) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  val rowStepPx = with(LocalDensity.current) { 72.dp.toPx() }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(bottom = 18.dp)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text(
            text = "Up Next (${playlist.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = if (reorderUnlocked) "Drag handles to reorder tracks" else "Locked • Tap Reorder to edit",
            style = MaterialTheme.typography.labelSmall,
            color = if (reorderUnlocked) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Surface(
            onClick = { reorderUnlocked = !reorderUnlocked },
            shape = CircleShape,
            color = if (reorderUnlocked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (reorderUnlocked) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
            modifier = Modifier
              .height(48.dp)
              .testTag("queue_reorder_lock_btn")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(
                imageVector = if (reorderUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                contentDescription = if (reorderUnlocked) "Lock queue order" else "Unlock queue reorder",
                tint = if (reorderUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
              )
              Text(
                text = if (reorderUnlocked) "Done" else "Reorder",
                style = MaterialTheme.typography.labelMedium,
                color = if (reorderUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
              )
            }
          }
          IconButton(
            onClick = onStopAndClear,
            modifier = Modifier.testTag("queue_stop_clear_btn")
          ) {
            Icon(Icons.Default.Stop, contentDescription = "Stop and clear queue")
          }
        }
      }

      Spacer(Modifier.height(6.dp))

      LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(380.dp)
      ) {
        itemsIndexed(
          items = playlist,
          key = { idx, t -> "${t.identifier}::${t.fileName}::$idx" },
          contentType = { _, _ -> "queue_track" }
        ) { idx, track ->
          val active = idx == currentIndex
          val isDragging = idx == draggedIndex
          var menuExpanded by remember { mutableStateOf(false) }
          val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "queue_drag_elev")

          Surface(
            color = when {
              isDragging -> MaterialTheme.colorScheme.secondaryContainer
              active -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
              else -> MaterialTheme.colorScheme.surfaceContainerLow
            },
            shape = RoundedCornerShape(14.dp),
            shadowElevation = elevation,
            modifier = Modifier
              .fillMaxWidth()
              .zIndex(if (isDragging) 1f else 0f)
              .graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
              }
              .clip(RoundedCornerShape(14.dp))
              .combinedClickable(
                onClick = { onJumpTo(idx) },
                onLongClick = { menuExpanded = true }
              )
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (reorderUnlocked) {
                Box(
                  modifier = Modifier
                    .size(48.dp)
                    .pointerInput(idx, playlist.size) {
                      detectVerticalDragGestures(
                        onDragStart = {
                          draggedIndex = idx
                          dragOffsetY = 0f
                        },
                        onVerticalDrag = { change, dragAmount ->
                          change.consume()
                          dragOffsetY += dragAmount
                          val curDrag = draggedIndex
                          if (curDrag >= 0) {
                            if (dragOffsetY > rowStepPx * 0.7f && curDrag < playlist.lastIndex) {
                              onMoveItem(curDrag, curDrag + 1)
                              draggedIndex = curDrag + 1
                              dragOffsetY -= rowStepPx
                            } else if (dragOffsetY < -rowStepPx * 0.7f && curDrag > 0) {
                              onMoveItem(curDrag, curDrag - 1)
                              draggedIndex = curDrag - 1
                              dragOffsetY += rowStepPx
                            }
                          }
                        },
                        onDragEnd = {
                          draggedIndex = -1
                          dragOffsetY = 0f
                        },
                        onDragCancel = {
                          draggedIndex = -1
                          dragOffsetY = 0f
                        }
                      )
                    },
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.DragHandle,
                    contentDescription = "Drag to reorder track",
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                  )
                }
              } else {
                Box(
                  modifier = Modifier.width(30.dp),
                  contentAlignment = Alignment.Center
                ) {
                  if (active) {
                    Icon(
                      imageVector = Icons.Default.GraphicEq,
                      contentDescription = "Playing",
                      tint = accentColor,
                      modifier = Modifier.size(18.dp)
                    )
                  } else {
                    Text(
                      text = "${idx + 1}",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
              }

              Column(
                modifier = Modifier
                  .weight(1f)
                  .padding(horizontal = 4.dp)
              ) {
                Text(
                  text = track.title,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                  color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = if (active) "Now playing" else track.creator.ifBlank { track.fileName.substringAfterLast('/') },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }

              Box {
                IconButton(
                  onClick = { menuExpanded = true },
                  modifier = Modifier.testTag("queue_track_menu_$idx")
                ) {
                  Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Track options",
                    modifier = Modifier.size(20.dp)
                  )
                }
                DropdownMenu(
                  expanded = menuExpanded,
                  onDismissRequest = { menuExpanded = false }
                ) {
                  DropdownMenuItem(
                    text = { Text("Play now") },
                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                    onClick = {
                      menuExpanded = false
                      onJumpTo(idx)
                    }
                  )
                  if (!active) {
                    DropdownMenuItem(
                      text = { Text("Play next") },
                      leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null) },
                      onClick = {
                        menuExpanded = false
                        onPlayNext(idx)
                      }
                    )
                  }
                  if (idx > 0) {
                    DropdownMenuItem(
                      text = { Text("Move up") },
                      leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                      onClick = {
                        menuExpanded = false
                        onMoveItem(idx, idx - 1)
                      }
                    )
                  }
                  if (idx < playlist.lastIndex) {
                    DropdownMenuItem(
                      text = { Text("Move down") },
                      leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                      onClick = {
                        menuExpanded = false
                        onMoveItem(idx, idx + 1)
                      }
                    )
                  }
                  if (canDownload) {
                    DropdownMenuItem(
                      text = { Text("Download track") },
                      leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                      onClick = {
                        menuExpanded = false
                        onDownloadTrack(track)
                      }
                    )
                  }
                  DropdownMenuItem(
                    text = { Text("Share") },
                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                    onClick = {
                      menuExpanded = false
                      onShareTrack(track)
                    }
                  )
                  if (playlist.size > 1) {
                    HorizontalDivider()
                    DropdownMenuItem(
                      text = { Text("Remove from queue") },
                      leadingIcon = { Icon(Icons.Default.RemoveCircleOutline, contentDescription = null) },
                      onClick = {
                        menuExpanded = false
                        onRemoveItem(idx)
                      }
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioSpeedAndBoostSheet(
  currentSpeed: Float,
  currentPitch: Float,
  onSelectSpeed: (Float) -> Unit,
  onSelectPitch: (Float) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit
) {
  val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
  val pitches = listOf(0.75f, 0.9f, 1.0f, 1.1f, 1.25f)
  val canReset = abs(currentSpeed - 1.0f) > 0.02f || abs(currentPitch - 1.0f) > 0.02f

  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Speed & Pitch", style = MaterialTheme.typography.titleLarge)
        if (canReset) {
          TextButton(
            onClick = onReset,
            modifier = Modifier.testTag("audio_speed_pitch_reset_btn")
          ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Reset")
          }
        }
      }

      // Speed section
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Playback Speed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
              text = formatSpeedLabel(currentSpeed),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary
            )
          }
          Slider(
            value = currentSpeed.coerceIn(0.5f, 3.0f),
            onValueChange = { raw ->
              val snapped = (round(raw * 20f) / 20f).coerceIn(0.5f, 3.0f)
              onSelectSpeed(snapped)
            },
            valueRange = 0.5f..3.0f,
            modifier = Modifier.testTag("audio_speed_slider")
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            speeds.forEach { spd ->
              FilterChip(
                selected = abs(currentSpeed - spd) < 0.04f,
                onClick = { onSelectSpeed(spd) },
                label = { Text(formatSpeedLabel(spd)) }
              )
            }
          }
        }
      }

      // Pitch section
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Text("Voice Pitch", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
              Text(
                text = "Fine-tune tone (0.75×–1.25×)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Text(
              text = formatPitchLabel(currentPitch),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary
            )
          }
          Slider(
            value = currentPitch.coerceIn(0.75f, 1.25f),
            onValueChange = { raw ->
              val snapped = (round(raw * 20f) / 20f).coerceIn(0.75f, 1.25f)
              onSelectPitch(snapped)
            },
            valueRange = 0.75f..1.25f,
            modifier = Modifier.testTag("audio_pitch_slider")
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            pitches.forEach { pt ->
              FilterChip(
                selected = abs(currentPitch - pt) < 0.03f,
                onClick = { onSelectPitch(pt) },
                label = { Text(formatPitchLabel(pt)) }
              )
            }
          }
        }
      }

      Spacer(Modifier.height(10.dp))
    }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioMoreActionsSheet(
  state: PlaybackUiState,
  bookmarksCount: Int,
  canDownload: Boolean,
  skipSeconds: Int = 15,
  onSkipBack10: () -> Unit,
  onSkipForward30: () -> Unit,
  onToggleSkipSilence: (Boolean) -> Unit,
  onChangeLoudnessBoostDb: (Int) -> Unit,
  onSetAbA: () -> Unit,
  onSetAbB: () -> Unit,
  onClearAb: () -> Unit,
  onOpenBookmarks: () -> Unit,
  onOpenJumpToTime: () -> Unit,
  onDownloadCurrent: () -> Unit,
  onShareCurrent: () -> Unit,
  onOpenExternal: () -> Unit,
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
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text("Audio Tools", style = MaterialTheme.typography.titleLarge)

      // Quick jump row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedButton(onClick = onSkipBack10, modifier = Modifier.weight(1f)) {
          Icon(Icons.Default.Replay10, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("-${skipSeconds}s", maxLines = 1)
        }
        OutlinedButton(onClick = onSkipForward30, modifier = Modifier.weight(1f)) {
          Icon(Icons.Default.Forward30, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("+${skipSeconds}s", maxLines = 1)
        }
        OutlinedButton(onClick = { onDismiss(); onOpenJumpToTime() }, modifier = Modifier.weight(1f)) {
          Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Jump", maxLines = 1)
        }
      }

      // Sound & Effects section
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = "Sound & Effects",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              modifier = Modifier.weight(1f).padding(end = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Icon(
                imageVector = Icons.Default.ContentCut,
                contentDescription = null,
                tint = if (state.skipSilenceEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
              )
              Column {
                Text(
                  text = "Skip Silence",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium
                )
                Text(
                  text = "Trim long pauses in audiobooks & talks",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            Switch(
              checked = state.skipSilenceEnabled,
              onCheckedChange = onToggleSkipSilence,
              modifier = Modifier.testTag("audio_skip_silence_switch")
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                  contentDescription = null,
                  tint = if (state.loudnessBoostDb > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp)
                )
                Column {
                  Text(
                    text = "Audio Boost",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                  )
                  Text(
                    text = if (state.loudnessSupported) "Boost quiet archive recordings" else "Not supported on this device",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
              Surface(
                color = if (state.loudnessBoostDb > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CircleShape
              ) {
                Text(
                  text = if (state.loudnessBoostDb > 0) "+${state.loudnessBoostDb} dB" else "Off",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = if (state.loudnessBoostDb > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
              }
            }
            Slider(
              value = state.loudnessBoostDb.toFloat().coerceIn(0f, 15f),
              onValueChange = { value ->
                onChangeLoudnessBoostDb(round(value).toInt().coerceIn(0, 15))
              },
              valueRange = 0f..15f,
              steps = 14,
              enabled = state.loudnessSupported,
              modifier = Modifier.testTag("audio_loudness_slider")
            )
          }
        }
      }

      // A-B Loop control strip
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(Icons.Default.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Column {
              Text("A–B Repeat Loop", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
              val statusText = when {
                state.abPointAMs != null && state.abPointBMs != null ->
                  "${FormatUtils.formatDurationMs(state.abPointAMs)} → ${FormatUtils.formatDurationMs(state.abPointBMs)}"
                state.abPointAMs != null -> "A: ${FormatUtils.formatDurationMs(state.abPointAMs)} • Tap B"
                else -> "Repeat any section"
              }
              Text(statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.abPointAMs == null) {
              TextButton(onClick = onSetAbA) { Text("Set A") }
            } else if (state.abPointBMs == null) {
              TextButton(onClick = onSetAbB) { Text("Set B") }
            }
            if (state.abPointAMs != null) {
              IconButton(onClick = onClearAb) {
                Icon(Icons.Default.Close, contentDescription = "Clear A-B loop", modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }

      // Utility actions grid
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AudioToolTile(
          icon = Icons.Default.Bookmark,
          label = if (bookmarksCount > 0) "Marks ($bookmarksCount)" else "Bookmarks",
          onClick = { onDismiss(); onOpenBookmarks() },
          modifier = Modifier.weight(1f)
        )
        if (canDownload) {
          AudioToolTile(
            icon = Icons.Default.Download,
            label = "Download",
            onClick = { onDismiss(); onDownloadCurrent() },
            modifier = Modifier.weight(1f)
          )
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AudioToolTile(
          icon = Icons.Default.Share,
          label = "Share",
          onClick = { onDismiss(); onShareCurrent() },
          modifier = Modifier.weight(1f)
        )
        AudioToolTile(
          icon = Icons.AutoMirrored.Filled.OpenInNew,
          label = "Open Externally",
          onClick = { onDismiss(); onOpenExternal() },
          modifier = Modifier.weight(1f)
        )
      }

      Spacer(Modifier.height(10.dp))
    }
    }
  }
}

@Composable
internal fun AudioSleepTimerDialog(
  sleepTimerRemainingSec: Int?,
  sleepAtEndOfTrack: Boolean,
  defaultMinutes: Int = 30,
  onSelectMinutes: (Int?) -> Unit,
  onSelectEndOfTrack: () -> Unit,
  onDismiss: () -> Unit
) {
  val minuteOptions = listOf(15, 30, 45, 60, 90)
  val isOff = sleepTimerRemainingSec == null && !sleepAtEndOfTrack

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Sleep Timer") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        SleepOptionRow(
          label = "Off",
          selected = isOff,
          onClick = {
            onSelectMinutes(null)
            onDismiss()
          }
        )
        SleepOptionRow(
          label = "End of current track",
          selected = sleepAtEndOfTrack,
          onClick = {
            onSelectEndOfTrack()
            onDismiss()
          },
          modifier = Modifier.testTag("audio_sleep_end_of_track_btn")
        )
        minuteOptions.forEach { min ->
          val isDefault = min == defaultMinutes
          OutlinedButton(
            onClick = {
              onSelectMinutes(min)
              onDismiss()
            },
            border = if (isDefault) BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary) else null,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = if (isDefault) "$min minutes (Default)" else "$min minutes",
              fontWeight = if (isDefault) FontWeight.SemiBold else FontWeight.Normal
            )
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
  )
}

@Composable
private fun SleepOptionRow(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  OutlinedButton(
    onClick = onClick,
    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
        text = label,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
      )
      if (selected) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = "Selected",
          modifier = Modifier.size(18.dp),
          tint = MaterialTheme.colorScheme.primary
        )
      }
    }
  }
}

@Composable
private fun AudioToolTile(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    onClick = onClick,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
      Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
internal fun JumpToTimeDialog(
  durationMs: Long,
  onJump: (Long) -> Unit,
  onDismiss: () -> Unit
) {
  var input by remember { mutableStateOf("") }
  val trimmed = input.trim()
  val parsedMs = remember(trimmed, durationMs) {
    if (trimmed.isEmpty()) return@remember null
    val rawParts = trimmed.split(":")
    if (rawParts.size !in 1..3 || rawParts.any { it.isEmpty() || it.toLongOrNull() == null }) {
      return@remember null
    }
    val parts = rawParts.map { it.toLong() }
    if (parts.any { it < 0L }) return@remember null
    if (parts.size >= 2 && (parts.last() >= 60L || (parts.size == 3 && parts[1] >= 60L))) {
      return@remember null
    }
    val secs = when (parts.size) {
      1 -> parts[0]
      2 -> parts[0] * 60 + parts[1]
      3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
      else -> null
    }
    secs?.let { (it * 1000L).coerceIn(0L, durationMs.coerceAtLeast(0L)) }
  }
  val isInvalid = trimmed.isNotEmpty() && parsedMs == null
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Jump to Time") },
    text = {
      OutlinedTextField(
        value = input,
        onValueChange = { input = it },
        label = { Text("mm:ss or seconds") },
        placeholder = { Text("e.g. 12:30 or 90") },
        isError = isInvalid,
        supportingText = if (isInvalid) {
          { Text("Use seconds (90), mm:ss (12:30), or hh:mm:ss (1:05:20)") }
        } else {
          { Text("Format: seconds, mm:ss, or hh:mm:ss") }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
    },
    confirmButton = {
      Button(
        onClick = { parsedMs?.let(onJump); onDismiss() },
        enabled = parsedMs != null
      ) { Text("Go") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}
