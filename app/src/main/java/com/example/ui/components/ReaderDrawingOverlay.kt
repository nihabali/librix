package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.reader.AnnotationTool
import com.example.reader.DrawingStroke
import com.example.reader.NormalizedPoint
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

val ANNOTATION_PALETTE_COLORS: List<Long> = listOf(
  0xFFFDE047L, // Highlighter Yellow
  0xFF4ADE80L, // Mint Green
  0xFF38BDF8L, // Sky Blue
  0xFFF472B6L, // Rose Pink
  0xFFEF4444L, // Crimson Red
  0xFF1F2937L, // Charcoal Ink
  0xFFFFFFFFL  // White Ink (dark themes)
)

/**
 * Transparent drawing canvas layered directly over a PDF page or EPUB chapter container.
 * Coordinates are stored normalized (0f..1f) so strokes stay aligned across zoom,
 * font scaling, and orientation changes.
 *
 * Touch input is consumed ONLY while a drawing or eraser tool is active so reading,
 * scrolling, and text selection remain completely unobstructed in READ mode.
 */
@Composable
fun ReaderDrawingOverlay(
  pageOrChapter: Int,
  strokes: List<DrawingStroke>,
  activeTool: AnnotationTool,
  activeColorArgb: Long,
  activeStrokeWidthFraction: Float,
  onStrokeCompleted: (DrawingStroke) -> Unit,
  onEraseStrokeIds: (Set<String>) -> Unit,
  modifier: Modifier = Modifier,
  chapterHref: String = "",
  verticalScrollOffsetPx: Float = 0f,
  virtualContentHeightPx: Float = 0f
) {
  val livePoints = remember(pageOrChapter) { mutableStateListOf<NormalizedPoint>() }
  val currentTool by rememberUpdatedState(activeTool)
  val currentColor by rememberUpdatedState(activeColorArgb)
  val currentWidth by rememberUpdatedState(activeStrokeWidthFraction)
  val currentStrokes by rememberUpdatedState(strokes)
  val currentOnComplete by rememberUpdatedState(onStrokeCompleted)
  val currentOnErase by rememberUpdatedState(onEraseStrokeIds)
  val currentChapterHref by rememberUpdatedState(chapterHref)
  val currentScrollY by rememberUpdatedState(verticalScrollOffsetPx)
  val currentVirtualH by rememberUpdatedState(virtualContentHeightPx)

  val gestureModifier = if (activeTool.isDrawingTool) {
    Modifier.pointerInput(pageOrChapter, activeTool) {
      detectDragGestures(
        onDragStart = { offset ->
          val w = size.width.toFloat().coerceAtLeast(1f)
          val viewH = size.height.toFloat().coerceAtLeast(1f)
          val effH = if (currentVirtualH > 1f) currentVirtualH else viewH
          val effScroll = if (currentVirtualH > 1f) currentScrollY.coerceAtLeast(0f) else 0f
          val nx = (offset.x / w).coerceIn(0f, 1f)
          val ny = ((offset.y + effScroll) / effH).coerceIn(0f, 1f)
          if (currentTool == AnnotationTool.ERASER) {
            val hits = findHitStrokeIds(currentStrokes, nx, ny, threshold = 0.032f, aspectY = (effH / w).coerceIn(1f, 8f))
            if (hits.isNotEmpty()) currentOnErase(hits)
          } else {
            livePoints.clear()
            livePoints.add(NormalizedPoint(nx, ny))
          }
        },
        onDrag = { change, _ ->
          change.consume()
          val w = size.width.toFloat().coerceAtLeast(1f)
          val viewH = size.height.toFloat().coerceAtLeast(1f)
          val effH = if (currentVirtualH > 1f) currentVirtualH else viewH
          val effScroll = if (currentVirtualH > 1f) currentScrollY.coerceAtLeast(0f) else 0f
          val nx = (change.position.x / w).coerceIn(0f, 1f)
          val ny = ((change.position.y + effScroll) / effH).coerceIn(0f, 1f)
          if (currentTool == AnnotationTool.ERASER) {
            val hits = findHitStrokeIds(currentStrokes, nx, ny, threshold = 0.032f, aspectY = (effH / w).coerceIn(1f, 8f))
            if (hits.isNotEmpty()) currentOnErase(hits)
          } else {
            val last = livePoints.lastOrNull()
            if (last == null || hypot(nx - last.x, (ny - last.y) * (effH / w).coerceAtLeast(1f)) > 0.002f) {
              livePoints.add(NormalizedPoint(nx, ny))
            }
          }
        },
        onDragEnd = {
          if (currentTool != AnnotationTool.ERASER && livePoints.isNotEmpty()) {
            val pointsCopy = livePoints.toList()
            val (widthMult, alphaVal) = toolWidthAndAlpha(currentTool)
            currentOnComplete(
              DrawingStroke(
                id = UUID.randomUUID().toString(),
                pageOrChapter = pageOrChapter,
                tool = currentTool,
                colorArgb = currentColor,
                strokeWidthFraction = (currentWidth * widthMult).coerceIn(0.002f, 0.12f),
                alpha = alphaVal,
                points = pointsCopy,
                chapterHref = currentChapterHref
              )
            )
          }
          livePoints.clear()
        },
        onDragCancel = {
          livePoints.clear()
        }
      )
    }
  } else {
    Modifier
  }

  Canvas(
    modifier = modifier.then(gestureModifier)
  ) {
    val effH = if (virtualContentHeightPx > 1f) virtualContentHeightPx else size.height
    val effScroll = if (virtualContentHeightPx > 1f) verticalScrollOffsetPx.coerceAtLeast(0f) else 0f
    for (stroke in strokes) {
      drawNormalizedStroke(stroke, effH, effScroll)
    }
    if (livePoints.isNotEmpty() && activeTool != AnnotationTool.ERASER && activeTool.isDrawingTool) {
      val (widthMult, alphaVal) = toolWidthAndAlpha(activeTool)
      drawNormalizedStroke(
        DrawingStroke(
          id = "live",
          pageOrChapter = pageOrChapter,
          tool = activeTool,
          colorArgb = activeColorArgb,
          strokeWidthFraction = (activeStrokeWidthFraction * widthMult).coerceIn(0.002f, 0.12f),
          alpha = alphaVal,
          points = livePoints,
          chapterHref = chapterHref
        ),
        effH,
        effScroll
      )
    }
  }
}

private fun toolWidthAndAlpha(tool: AnnotationTool): Pair<Float, Float> = when (tool) {
  AnnotationTool.PEN -> 1.0f to 0.96f
  AnnotationTool.PENCIL -> 0.65f to 0.58f
  AnnotationTool.HIGHLIGHTER -> 3.6f to 0.34f
  else -> 1.0f to 1.0f
}

private fun DrawScope.drawNormalizedStroke(
  stroke: DrawingStroke,
  virtualHeight: Float,
  scrollOffsetY: Float
) {
  val pts = stroke.points
  if (pts.isEmpty()) return

  val w = size.width
  val h = virtualHeight.coerceAtLeast(size.height)
  val strokePx = (stroke.strokeWidthFraction * min(w, size.height)).coerceAtLeast(
    if (stroke.tool == AnnotationTool.HIGHLIGHTER) 12f else 2f
  )
  val color = Color(stroke.colorArgb.toInt()).copy(alpha = stroke.alpha)
  val cap = if (stroke.tool == AnnotationTool.HIGHLIGHTER) StrokeCap.Square else StrokeCap.Round
  val blend = BlendMode.SrcOver

  if (pts.size == 1) {
    val p = pts[0]
    val py = p.y * h - scrollOffsetY
    if (py < -strokePx || py > size.height + strokePx) return
    drawCircle(
      color = color,
      radius = strokePx / 2f,
      center = Offset(p.x * w, py),
      blendMode = blend
    )
    return
  }

  val path = Path().apply {
    val first = pts[0]
    moveTo(first.x * w, first.y * h - scrollOffsetY)
    for (i in 1 until pts.size) {
      val prev = pts[i - 1]
      val curr = pts[i]
      val px = prev.x * w
      val py = prev.y * h - scrollOffsetY
      val cx = curr.x * w
      val cy = curr.y * h - scrollOffsetY
      val midX = (px + cx) / 2f
      val midY = (py + cy) / 2f
      quadraticTo(px, py, midX, midY)
    }
    val last = pts.last()
    lineTo(last.x * w, last.y * h - scrollOffsetY)
  }

  drawPath(
    path = path,
    color = color,
    style = Stroke(
      width = strokePx,
      cap = cap,
      join = StrokeJoin.Round
    ),
    blendMode = blend
  )
}

private fun findHitStrokeIds(
  strokes: List<DrawingStroke>,
  nx: Float,
  ny: Float,
  threshold: Float,
  aspectY: Float = 1f
): Set<String> {
  val hits = mutableSetOf<String>()
  val scaledNy = ny * aspectY
  for (stroke in strokes) {
    val pts = stroke.points
    if (pts.size == 1) {
      if (hypot(nx - pts[0].x, scaledNy - pts[0].y * aspectY) <= threshold) {
        hits.add(stroke.id)
      }
      continue
    }
    for (i in 0 until pts.size - 1) {
      if (pointToSegmentDistance(
          nx, scaledNy,
          pts[i].x, pts[i].y * aspectY,
          pts[i + 1].x, pts[i + 1].y * aspectY
        ) <= threshold
      ) {
        hits.add(stroke.id)
        break
      }
    }
  }
  return hits
}

private fun pointToSegmentDistance(
  px: Float,
  py: Float,
  x1: Float,
  y1: Float,
  x2: Float,
  y2: Float
): Float {
  val dx = x2 - x1
  val dy = y2 - y1
  if (dx == 0f && dy == 0f) return hypot(px - x1, py - y1)
  val t = (((px - x1) * dx + (py - y1) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
  val projX = x1 + t * dx
  val projY = y1 + t * dy
  return hypot(px - projX, py - projY)
}

/**
 * Compact floating annotation toolbar shared by both EPUB and PDF readers.
 */
@Composable
fun ReaderAnnotationToolbar(
  activeTool: AnnotationTool,
  activeColorArgb: Long,
  strokeWidthFraction: Float,
  canUndo: Boolean,
  hasStrokes: Boolean,
  onToolSelected: (AnnotationTool) -> Unit,
  onColorSelected: (Long) -> Unit,
  onWidthChanged: (Float) -> Unit,
  onUndo: () -> Unit,
  onClearPage: () -> Unit,
  onDone: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    shadowElevation = 8.dp,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        LazyRow(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          items(AnnotationTool.entries, key = { it.id }, contentType = { "tool_chip" }) { tool ->
            val selected = activeTool == tool
            val icon = when (tool) {
              AnnotationTool.READ -> Icons.Default.TouchApp
              AnnotationTool.PEN -> Icons.Default.Create
              AnnotationTool.PENCIL -> Icons.Default.Draw
              AnnotationTool.HIGHLIGHTER -> Icons.Default.BorderColor
              AnnotationTool.ERASER -> Icons.Default.AutoFixHigh
            }
            Surface(
              color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
              shape = RoundedCornerShape(14.dp),
              border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
              modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onToolSelected(tool) }
                .testTag("annotation_tool_${tool.id}")
                .semantics { contentDescription = "${tool.label} tool" }
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = icon,
                  contentDescription = tool.label,
                  tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(22.dp)
                )
              }
            }
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onUndo,
            enabled = canUndo,
            modifier = Modifier.testTag("annotation_undo_btn")
          ) {
            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke", modifier = Modifier.size(20.dp))
          }
          IconButton(
            onClick = onClearPage,
            enabled = hasStrokes,
            modifier = Modifier.testTag("annotation_clear_btn")
          ) {
            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear drawings on page", modifier = Modifier.size(20.dp))
          }
          IconButton(
            onClick = onDone,
            modifier = Modifier.testTag("annotation_done_btn")
          ) {
            Icon(Icons.Default.Check, contentDescription = "Done annotating", tint = MaterialTheme.colorScheme.primary)
          }
        }
      }

      if (activeTool != AnnotationTool.READ && activeTool != AnnotationTool.ERASER) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            items(ANNOTATION_PALETTE_COLORS, key = { it }, contentType = { "color_swatch" }) { colorHex ->
              val selected = activeColorArgb == colorHex
              Box(
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable { onColorSelected(colorHex) }
                  .semantics { contentDescription = "Select drawing color" },
                contentAlignment = Alignment.Center
              ) {
                Box(
                  modifier = Modifier
                    .size(if (selected) 28.dp else 22.dp)
                    .clip(CircleShape)
                    .background(Color(colorHex.toInt()))
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.5f),
                      shape = CircleShape
                    )
                )
              }
            }
          }
          Text(
            text = "${(strokeWidthFraction * 1000).toInt().coerceAtLeast(1)}pt",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Slider(
            value = strokeWidthFraction,
            onValueChange = onWidthChanged,
            valueRange = 0.004f..0.022f,
            modifier = Modifier.width(88.dp)
          )
        }
      } else {
        Spacer(Modifier.height(2.dp))
        Text(
          text = when (activeTool) {
            AnnotationTool.READ -> "Read mode: scroll, zoom, or tap text to highlight"
            AnnotationTool.ERASER -> "Eraser mode: drag across any stroke to erase it"
            else -> ""
          },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp)
        )
      }
    }
  }
}
