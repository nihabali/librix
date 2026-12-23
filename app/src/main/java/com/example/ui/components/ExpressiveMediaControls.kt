package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Custom Material 3 Expressive scalloped "cookie" shape (soft organic polygon contour).
 * Built purely with smooth polar cosine interpolation for crisp rendering at any density.
 */
class ExpressiveCookieShape(
  private val lobes: Int = 9,
  private val depthFraction: Float = 0.072f,
  private val rotationOffsetRad: Float = (-PI / 2.0).toFloat()
) : Shape {
  override fun createOutline(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density
  ): Outline {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val maxRadius = minOf(size.width, size.height) / 2f
    val depth = depthFraction.coerceIn(0f, 0.2f)
    val safeLobes = lobes.coerceAtLeast(4)
    val steps = (safeLobes * 16).coerceAtLeast(96)
    val path = Path()

    for (i in 0..steps) {
      val t = i.toFloat() / steps.toFloat()
      val angle = t * (2f * PI.toFloat())
      val modulation = 1f - depth + depth * cos(safeLobes * angle)
      val r = maxRadius * modulation
      val x = cx + r * cos(angle + rotationOffsetRad)
      val y = cy + r * sin(angle + rotationOffsetRad)
      if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return Outline.Generic(path)
  }
}

/**
 * Material 3 Expressive thick wavy seek bar shared by the Audio and Video players.
 *
 * - Plays a smooth sinusoidal wave on the active progress segment while playing.
 * - Smoothly flattens to a crisp straight bar when paused or while scrubbing.
 * - Renders a signature vertical rounded-pill thumb with generous clearance.
 * - Supports buffered progress, optional A–B repeat segment, bookmark dots, and floating scrub preview.
 */
@Composable
fun ExpressiveWavySeekBar(
  positionMs: Long,
  bufferedMs: Long,
  durationMs: Long,
  isPlaying: Boolean,
  isScrubbing: Boolean,
  scrubStartMs: Long,
  bookmarkPositionsMs: List<Long>,
  activeColor: Color,
  bufferedColor: Color,
  inactiveColor: Color,
  thumbColor: Color,
  bookmarkColor: Color,
  bookmarkStrokeColor: Color,
  previewBgColor: Color,
  previewTextColor: Color,
  previewDeltaColor: Color,
  abPointAMs: Long? = null,
  abPointBMs: Long? = null,
  loopColor: Color = MaterialTheme.colorScheme.tertiary,
  restingTrackHeight: Dp = 6.dp,
  scrubbingTrackHeight: Dp = 8.dp,
  waveAmplitude: Dp = 3.2.dp,
  waveLength: Dp = 28.dp,
  onScrubStart: (Long) -> Unit,
  onScrubChange: (Long) -> Unit,
  onScrubFinished: (Long) -> Unit,
  semanticsLabel: String = "Playback seek bar",
  modifier: Modifier = Modifier
) {
  val safeDur = durationMs.coerceAtLeast(1L).toFloat()
  val fraction = (positionMs.toFloat() / safeDur).coerceIn(0f, 1f)
  val bufferedFraction = (bufferedMs.toFloat() / safeDur).coerceIn(fraction, 1f)

  val trackHeight by animateDpAsState(
    targetValue = if (isScrubbing) scrubbingTrackHeight else restingTrackHeight,
    animationSpec = spring(dampingRatio = 0.78f, stiffness = 560f),
    label = "expressive_seek_track_h"
  )
  val thumbWidth by animateDpAsState(
    targetValue = if (isScrubbing) 6.dp else 5.dp,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f),
    label = "expressive_seek_thumb_w"
  )
  val thumbHeight by animateDpAsState(
    targetValue = if (isScrubbing) 28.dp else 22.dp,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f),
    label = "expressive_seek_thumb_h"
  )
  val waveStrength by animateFloatAsState(
    targetValue = if (isPlaying && !isScrubbing && fraction > 0.01f) 1f else 0f,
    animationSpec = tween(durationMillis = 280),
    label = "expressive_seek_wave_amp"
  )

  val infiniteTransition = rememberInfiniteTransition(label = "expressive_wave_phase")
  val wavePhase by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = (2f * PI.toFloat()),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1500, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "wave_phase"
  )

  var lastScrubTarget by remember { mutableLongStateOf(positionMs) }
  val density = LocalDensity.current

  BoxWithConstraints(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .height(48.dp)
      .semantics {
        contentDescription =
          "$semanticsLabel at ${FormatUtils.formatDurationMs(positionMs)} of ${FormatUtils.formatDurationMs(durationMs)}"
      }
  ) {
    val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
    val pillWidthPx = with(density) { 126.dp.toPx() }
    val thumbX = widthPx * fraction
    val clampedPillX = (thumbX - pillWidthPx / 2f).coerceIn(0f, (widthPx - pillWidthPx).coerceAtLeast(0f))

    // Floating timestamp preview pill while scrubbing
    AnimatedVisibility(
      visible = isScrubbing,
      enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.86f, animationSpec = spring(stiffness = 700f)),
      exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.86f),
      modifier = Modifier
        .align(Alignment.CenterStart)
        .offset { IntOffset(clampedPillX.roundToInt(), (-42).dp.roundToPx()) }
    ) {
      val deltaMs = positionMs - scrubStartMs
      val sign = if (deltaMs >= 0L) "+" else "-"
      Surface(
        color = previewBgColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = FormatUtils.formatDurationMs(positionMs),
            color = previewTextColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
          )
          if (abs(deltaMs) >= 1000L) {
            Text(
              text = "$sign${FormatUtils.formatDurationMs(abs(deltaMs))}",
              color = previewDeltaColor,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(durationMs) {
          detectTapGestures { offset ->
            val pct = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            onScrubFinished((pct * safeDur).toLong())
          }
        }
        .pointerInput(durationMs) {
          detectHorizontalDragGestures(
            onDragStart = { offset ->
              val pct = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
              val target = (pct * safeDur).toLong()
              lastScrubTarget = target
              onScrubStart(target)
            },
            onDragEnd = { onScrubFinished(lastScrubTarget) },
            onDragCancel = { onScrubFinished(lastScrubTarget) },
            onHorizontalDrag = { change, _ ->
              change.consume()
              val pct = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
              val target = (pct * safeDur).toLong()
              lastScrubTarget = target
              onScrubChange(target)
            }
          )
        }
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val th = trackHeight.toPx()
        val cy = size.height / 2f
        val corner = CornerRadius(th / 2f, th / 2f)
        val tw = thumbWidth.toPx()
        val tHeight = thumbHeight.toPx()
        val gap = 4.dp.toPx()
        val rawThumbX = (size.width * fraction).coerceIn(tw / 2f, (size.width - tw / 2f).coerceAtLeast(tw / 2f))

        // Inactive right track (stops cleanly after the thumb gap)
        val rightStart = (rawThumbX + tw / 2f + gap).coerceAtMost(size.width)
        if (size.width - rightStart > 1f) {
          drawRoundRect(
            color = inactiveColor,
            topLeft = Offset(rightStart, cy - th / 2f),
            size = Size(size.width - rightStart, th),
            cornerRadius = corner
          )
        }

        // Buffered track segment
        val bufferedEnd = (size.width * bufferedFraction).coerceIn(rightStart, size.width)
        if (bufferedEnd - rightStart > 1f) {
          drawRoundRect(
            color = bufferedColor,
            topLeft = Offset(rightStart, cy - th / 2f),
            size = Size(bufferedEnd - rightStart, th),
            cornerRadius = corner
          )
        }

        // Active left track — Material 3 Expressive wavy path when playing, straight when paused/scrubbing
        val activeEnd = (rawThumbX - tw / 2f - gap).coerceAtLeast(0f)
        if (activeEnd > 1f) {
          val ampPx = waveAmplitude.toPx() * waveStrength
          if (ampPx > 0.25f) {
            val wavelengthPx = waveLength.toPx().coerceAtLeast(12f)
            val path = Path()
            val stepPx = 3.dp.toPx().coerceAtLeast(2f)
            val fadeZone = 10.dp.toPx()
            var x = 0f
            var started = false
            while (x <= activeEnd) {
              val edgeFade = minOf(x / fadeZone, (activeEnd - x) / fadeZone, 1f).coerceIn(0f, 1f)
              val y = cy + sin((x / wavelengthPx) * (2f * PI.toFloat()) - wavePhase) * ampPx * edgeFade
              if (!started) {
                path.moveTo(x, y)
                started = true
              } else {
                path.lineTo(x, y)
              }
              x += stepPx
            }
            path.lineTo(activeEnd, cy)
            drawPath(
              path = path,
              color = activeColor,
              style = Stroke(width = th, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
          } else {
            drawRoundRect(
              color = activeColor,
              topLeft = Offset(0f, cy - th / 2f),
              size = Size(activeEnd, th),
              cornerRadius = corner
            )
          }
        }

        // Optional A–B repeat loop range overlay
        if (abPointAMs != null && durationMs > 0L) {
          val fracA = (abPointAMs.toFloat() / safeDur).coerceIn(0f, 1f)
          val xA = size.width * fracA
          if (abPointBMs != null && abPointBMs > abPointAMs) {
            val fracB = (abPointBMs.toFloat() / safeDur).coerceIn(fracA, 1f)
            val xB = size.width * fracB
            drawRoundRect(
              color = loopColor.copy(alpha = 0.65f),
              topLeft = Offset(xA, cy - th / 2f - 2.dp.toPx()),
              size = Size((xB - xA).coerceAtLeast(3.dp.toPx()), th + 4.dp.toPx()),
              cornerRadius = CornerRadius(th, th)
            )
            drawCircle(color = loopColor, radius = 4.dp.toPx(), center = Offset(xA, cy))
            drawCircle(color = loopColor, radius = 4.dp.toPx(), center = Offset(xB, cy))
          } else {
            drawCircle(color = loopColor, radius = 4.5.dp.toPx(), center = Offset(xA, cy))
          }
        }

        // Bookmark marker dots
        if (durationMs > 0L && bookmarkPositionsMs.isNotEmpty()) {
          val dotR = 3.2.dp.toPx()
          bookmarkPositionsMs.forEach { bmMs ->
            val bmFrac = (bmMs.toFloat() / safeDur).coerceIn(0f, 1f)
            val bx = size.width * bmFrac
            drawCircle(color = bookmarkStrokeColor, radius = dotR + 1.2.dp.toPx(), center = Offset(bx, cy))
            drawCircle(color = bookmarkColor, radius = dotR, center = Offset(bx, cy))
          }
        }

        // Signature Material 3 Expressive vertical pill thumb
        drawRoundRect(
          color = thumbColor,
          topLeft = Offset(rawThumbX - tw / 2f, cy - tHeight / 2f),
          size = Size(tw, tHeight),
          cornerRadius = CornerRadius(tw / 2f, tw / 2f)
        )
      }
    }
  }
}
