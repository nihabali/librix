package com.example.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Bedtime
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
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.FormatUtils
import com.example.media.AudioTrackItem
import com.example.media.PlaybackUiState
import com.example.ui.components.SheetScrollContainer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

internal fun formatSpeedLabel(speed: Float): String {
  val rounded = (speed * 100f).roundToInt() / 100f
  return when {
    abs(rounded - rounded.toInt()) < 0.005f -> "${rounded.toInt()}×"
    abs(rounded * 10f - (rounded * 10f).roundToInt()) < 0.05f ->
      String.format(Locale.US, "%.1f×", rounded)
    else -> String.format(Locale.US, "%.2f×", rounded)
  }
}

internal fun formatPitchLabel(pitch: Float): String {
  val clean = String.format(Locale.US, "%.2f", pitch).trimEnd('0').trimEnd('.')
  return "${clean}×"
}

@Composable
private fun SheetHeader(
  title: String,
  subtitle: String? = null,
  trailing: (@Composable () -> Unit)? = null
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 22.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
      )
      if (!subtitle.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    if (trailing != null) {
      Spacer(Modifier.width(12.dp))
      trailing()
    }
  }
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
  val rowStepPx = with(LocalDensity.current) { 74.dp.toPx() }
  val context = LocalContext.current

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    SheetScrollContainer { sheetScrollModifier ->
      Column(
        modifier = sheetScrollModifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(bottom = 16.dp)
      ) {
        SheetHeader(
          title = "Up Next",
          subtitle = if (reorderUnlocked) {
            "Drag handles to reorder ${playlist.size} tracks"
          } else {
            "${playlist.size} track${if (playlist.size == 1) "" else "s"} in queue"
          },
          trailing = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Surface(
                onClick = { reorderUnlocked = !reorderUnlocked },
                shape = CircleShape,
                color = if (reorderUnlocked) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (reorderUnlocked) BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)) else null,
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("queue_reorder_lock_btn")
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(
                    imageVector = if (reorderUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                    contentDescription = if (reorderUnlocked) "Lock queue order" else "Unlock queue reorder",
                    tint = if (reorderUnlocked) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = if (reorderUnlocked) "Done" else "Reorder",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (reorderUnlocked) accentColor else MaterialTheme.colorScheme.onSurface
                  )
                }
              }
              IconButton(
                onClick = onStopAndClear,
                modifier = Modifier.testTag("queue_stop_clear_btn")
              ) {
                Icon(
                  imageVector = Icons.Default.Stop,
                  contentDescription = "Stop and clear queue",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        )

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
          modifier = Modifier.padding(horizontal = 22.dp)
        )
        Spacer(Modifier.height(10.dp))

        LazyColumn(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp, max = 400.dp)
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
            val thumbRequest = remember(track.thumbnailUrl, context) {
              if (track.thumbnailUrl.isNotBlank()) {
                ImageRequest.Builder(context)
                  .data(track.thumbnailUrl)
                  .size(120)
                  .crossfade(false)
                  .build()
              } else null
            }

            Surface(
              color = when {
                isDragging -> MaterialTheme.colorScheme.secondaryContainer
                active -> accentColor.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.surfaceContainer
              },
              border = if (active) BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)) else null,
              shape = RoundedCornerShape(16.dp),
              shadowElevation = elevation,
              modifier = Modifier
                .fillMaxWidth()
                .zIndex(if (isDragging) 1f else 0f)
                .graphicsLayer {
                  translationY = if (isDragging) dragOffsetY else 0f
                  scaleX = if (isDragging) 1.02f else 1f
                  scaleY = if (isDragging) 1.02f else 1f
                }
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                  onClick = { onJumpTo(idx) },
                  onLongClick = { menuExpanded = true }
                )
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                    modifier = Modifier
                      .size(44.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(
                        if (active) accentColor.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                      ),
                    contentAlignment = Alignment.Center
                  ) {
                    if (thumbRequest != null) {
                      AsyncImage(
                        model = thumbRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                      )
                    }
                    if (active) {
                      Box(
                        modifier = Modifier
                          .matchParentSize()
                          .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                      ) {
                        Icon(
                          imageVector = Icons.Default.GraphicEq,
                          contentDescription = "Now playing",
                          tint = Color.White,
                          modifier = Modifier.size(20.dp)
                        )
                      }
                    } else if (thumbRequest == null) {
                      Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                  }
                }

                Spacer(Modifier.width(12.dp))

                Column(
                  modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
                ) {
                  Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) accentColor else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Spacer(Modifier.height(2.dp))
                  Text(
                    text = if (active) {
                      "Playing now • Track ${idx + 1}"
                    } else {
                      "${idx + 1} • ${track.creator.ifBlank { track.fileName.substringAfterLast('/') }}"
                    },
                    style = MaterialTheme.typography.bodySmall,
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
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AudioSpeedAndBoostSheet(
  currentSpeed: Float,
  currentPitch: Float,
  onSelectSpeed: (Float) -> Unit,
  onSelectPitch: (Float) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
  accentColor: Color = MaterialTheme.colorScheme.primary
) {
  val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
  val pitches = listOf(0.75f, 0.9f, 1.0f, 1.1f, 1.25f)
  val canReset = abs(currentSpeed - 1.0f) > 0.02f || abs(currentPitch - 1.0f) > 0.02f

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    SheetScrollContainer { sheetScrollModifier ->
      Column(
        modifier = sheetScrollModifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 22.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(
              text = "Speed & Pitch",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold
            )
            Text(
              text = "Adjust tempo and tone without stopping playback",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          if (canReset) {
            TextButton(
              onClick = onReset,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("audio_speed_pitch_reset_btn")
            ) {
              Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Reset")
            }
          }
        }

        // Playback speed card
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(22.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "Playback Speed",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
              )
              Surface(
                color = accentColor.copy(alpha = 0.14f),
                shape = CircleShape
              ) {
                Text(
                  text = formatSpeedLabel(currentSpeed),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = accentColor,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
              }
            }
            Slider(
              value = currentSpeed.coerceIn(0.5f, 3.0f),
              onValueChange = { raw ->
                val snapped = (round(raw * 20f) / 20f).coerceIn(0.5f, 3.0f)
                onSelectSpeed(snapped)
              },
              valueRange = 0.5f..3.0f,
              colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor
              ),
              modifier = Modifier.testTag("audio_speed_slider")
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              speeds.forEach { spd ->
                val selected = abs(currentSpeed - spd) < 0.03f
                FilterChip(
                  selected = selected,
                  onClick = { onSelectSpeed(spd) },
                  label = { Text(formatSpeedLabel(spd)) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accentColor.copy(alpha = 0.16f),
                    selectedLabelColor = accentColor
                  ),
                  modifier = Modifier.heightIn(min = 48.dp)
                )
              }
            }
          }
        }

        // Voice pitch card
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(22.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text(
                  text = "Voice Pitch",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  text = "Fine-tune vocal tone (0.75×–1.25×)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              Surface(
                color = accentColor.copy(alpha = 0.14f),
                shape = CircleShape
              ) {
                Text(
                  text = formatPitchLabel(currentPitch),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = accentColor,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
              }
            }
            Slider(
              value = currentPitch.coerceIn(0.75f, 1.25f),
              onValueChange = { raw ->
                val snapped = (round(raw * 20f) / 20f).coerceIn(0.75f, 1.25f)
                onSelectPitch(snapped)
              },
              valueRange = 0.75f..1.25f,
              colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor
              ),
              modifier = Modifier.testTag("audio_pitch_slider")
            )
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              pitches.forEach { pt ->
                val selected = abs(currentPitch - pt) < 0.03f
                FilterChip(
                  selected = selected,
                  onClick = { onSelectPitch(pt) },
                  label = { Text(formatPitchLabel(pt)) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accentColor.copy(alpha = 0.16f),
                    selectedLabelColor = accentColor
                  ),
                  modifier = Modifier.heightIn(min = 48.dp)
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
  onDismiss: () -> Unit,
  accentColor: Color = MaterialTheme.colorScheme.primary
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    SheetScrollContainer { sheetScrollModifier ->
      Column(
        modifier = sheetScrollModifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 22.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Column {
          Text(
            text = "Audio Tools",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "Precision seek, sound processing, and sharing",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        // Quick seek strip
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedButton(
            onClick = onSkipBack10,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
          ) {
            Icon(Icons.Default.Replay10, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("-${skipSeconds}s", maxLines = 1)
          }
          OutlinedButton(
            onClick = onSkipForward30,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
          ) {
            Icon(Icons.Default.Forward30, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("+${skipSeconds}s", maxLines = 1)
          }
          OutlinedButton(
            onClick = { onDismiss(); onOpenJumpToTime() },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
          ) {
            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Jump", maxLines = 1)
          }
        }

        // Sound & Effects card
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(22.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Text(
              text = "SOUND & EFFECTS",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = accentColor
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.ContentCut,
                  contentDescription = null,
                  tint = if (state.skipSilenceEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp)
                )
                Column {
                  Text(
                    text = "Skip Silence",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                  )
                  Text(
                    text = "Trim long pauses in audiobooks and lectures",
                    style = MaterialTheme.typography.bodySmall,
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

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = if (state.loudnessBoostDb > 0) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                  )
                  Column {
                    Text(
                      text = "Loudness Boost",
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold
                    )
                    Text(
                      text = if (state.loudnessSupported) "Lift quiet archival recordings" else "Not supported on this device",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                  color = if (state.loudnessBoostDb > 0) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                  shape = CircleShape
                ) {
                  Text(
                    text = if (state.loudnessBoostDb > 0) "+${state.loudnessBoostDb} dB" else "Off",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.loudnessBoostDb > 0) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
                colors = SliderDefaults.colors(
                  thumbColor = accentColor,
                  activeTrackColor = accentColor
                ),
                modifier = Modifier.testTag("audio_loudness_slider")
              )
            }
          }
        }

        // A-B Repeat Loop card
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Repeat,
                contentDescription = null,
                tint = if (state.abPointAMs != null) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
              )
              Column {
                Text(
                  text = "A–B Repeat Loop",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold
                )
                val statusText = when {
                  state.abPointAMs != null && state.abPointBMs != null ->
                    "${FormatUtils.formatDurationMs(state.abPointAMs)} → ${FormatUtils.formatDurationMs(state.abPointBMs)}"
                  state.abPointAMs != null -> "A: ${FormatUtils.formatDurationMs(state.abPointAMs)} • Tap B"
                  else -> "Loop any segment"
                }
                Text(
                  text = statusText,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
              if (state.abPointAMs == null) {
                TextButton(onClick = onSetAbA, modifier = Modifier.heightIn(min = 48.dp)) { Text("Set A") }
              } else if (state.abPointBMs == null) {
                TextButton(onClick = onSetAbB, modifier = Modifier.heightIn(min = 48.dp)) { Text("Set B") }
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
            accentColor = accentColor,
            onClick = { onDismiss(); onOpenBookmarks() },
            modifier = Modifier.weight(1f)
          )
          if (canDownload) {
            AudioToolTile(
              icon = Icons.Default.Download,
              label = "Download",
              accentColor = accentColor,
              onClick = { onDismiss(); onDownloadCurrent() },
              modifier = Modifier.weight(1f)
            )
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          AudioToolTile(
            icon = Icons.Default.Share,
            label = "Share",
            accentColor = accentColor,
            onClick = { onDismiss(); onShareCurrent() },
            modifier = Modifier.weight(1f)
          )
          AudioToolTile(
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            label = "Open Externally",
            accentColor = accentColor,
            onClick = { onDismiss(); onOpenExternal() },
            modifier = Modifier.weight(1f)
          )
        }

        Spacer(Modifier.height(10.dp))
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioSleepTimerDialog(
  sleepTimerRemainingSec: Int?,
  sleepAtEndOfTrack: Boolean,
  defaultMinutes: Int = 30,
  onSelectMinutes: (Int?) -> Unit,
  onSelectEndOfTrack: () -> Unit,
  onDismiss: () -> Unit,
  accentColor: Color = MaterialTheme.colorScheme.primary
) {
  val minuteOptions = listOf(15, 30, 45, 60, 90)
  val isOff = sleepTimerRemainingSec == null && !sleepAtEndOfTrack
  val subtitle = when {
    sleepAtEndOfTrack -> "Stops when the current track finishes"
    sleepTimerRemainingSec != null && sleepTimerRemainingSec > 0 ->
      "Pauses in ${FormatUtils.formatDurationMs(sleepTimerRemainingSec * 1000L)}"
    else -> "Automatically pause playback later"
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    SheetScrollContainer { sheetScrollModifier ->
      Column(
        modifier = sheetScrollModifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 22.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.padding(bottom = 4.dp)
        ) {
          Surface(
            color = accentColor.copy(alpha = 0.14f),
            shape = CircleShape
          ) {
            Icon(
              imageVector = Icons.Default.Bedtime,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.padding(10.dp).size(20.dp)
            )
          }
          Column {
            Text(
              text = "Sleep Timer",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold
            )
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = if (isOff) MaterialTheme.colorScheme.onSurfaceVariant else accentColor
            )
          }
        }

        SleepOptionRow(
          label = "Off",
          selected = isOff,
          accentColor = accentColor,
          onClick = {
            onSelectMinutes(null)
            onDismiss()
          }
        )
        SleepOptionRow(
          label = "End of current track",
          selected = sleepAtEndOfTrack,
          accentColor = accentColor,
          onClick = {
            onSelectEndOfTrack()
            onDismiss()
          },
          modifier = Modifier.testTag("audio_sleep_end_of_track_btn")
        )
        HorizontalDivider(
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
          modifier = Modifier.padding(vertical = 2.dp)
        )
        minuteOptions.forEach { min ->
          val isDefault = min == defaultMinutes
          SleepOptionRow(
            label = if (isDefault) "$min minutes (Default)" else "$min minutes",
            selected = false,
            highlighted = isDefault,
            accentColor = accentColor,
            onClick = {
              onSelectMinutes(min)
              onDismiss()
            }
          )
        }
        Spacer(Modifier.height(10.dp))
      }
    }
  }
}

@Composable
private fun SleepOptionRow(
  label: String,
  selected: Boolean,
  highlighted: Boolean = false,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    onClick = onClick,
    color = when {
      selected -> accentColor.copy(alpha = 0.14f)
      highlighted -> MaterialTheme.colorScheme.surfaceContainerHigh
      else -> MaterialTheme.colorScheme.surfaceContainer
    },
    border = if (selected) BorderStroke(1.25.dp, accentColor.copy(alpha = 0.65f)) else null,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 50.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (selected || highlighted) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface
      )
      if (selected) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = "Selected",
          modifier = Modifier.size(20.dp),
          tint = accentColor
        )
      }
    }
  }
}

@Composable
private fun AudioToolTile(
  icon: ImageVector,
  label: String,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    onClick = onClick,
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(18.dp),
    modifier = modifier.heightIn(min = 52.dp)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = accentColor)
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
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
    shape = RoundedCornerShape(24.dp),
    title = { Text("Jump to Time", fontWeight = FontWeight.Bold) },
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
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
      )
    },
    confirmButton = {
      Button(
        onClick = { parsedMs?.let(onJump); onDismiss() },
        enabled = parsedMs != null,
        modifier = Modifier.heightIn(min = 48.dp)
      ) { Text("Go") }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp)
      ) { Text("Cancel") }
    }
  )
}
