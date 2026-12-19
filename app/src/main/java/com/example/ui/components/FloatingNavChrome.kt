package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

data class FloatingNavItem(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector
)

/**
 * Clean, solid Material 3 floating pill bottom navigation bar.
 * Uses a critically-smoothed indicator pill centered cleanly behind the icon (no liquid/bouncy wobble),
 * crisp color transitions, optional icon-only mode (showLabels = false), and 1:1 horizontal drag switching.
 */
@Composable
fun FloatingBottomNavBar(
  items: List<FloatingNavItem>,
  selectedRoute: String?,
  onSelect: (FloatingNavItem) -> Unit,
  showLabels: Boolean = true,
  modifier: Modifier = Modifier
) {
  val selectedIndex = remember(items, selectedRoute) {
    items.indexOfFirst { it.route == selectedRoute }.takeIf { it >= 0 }
  }
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  val barHeight by animateDpAsState(
    targetValue = if (showLabels) 64.dp else 56.dp,
    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
    label = "nav_bar_height"
  )
  val indicatorWidth = if (showLabels) 60.dp else 56.dp
  val indicatorHeight = if (showLabels) 32.dp else 40.dp
  val indicatorTopOffset = if (showLabels) 8.dp else 8.dp

  Box(
    modifier = modifier.fillMaxWidth(),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      shape = CircleShape,
      tonalElevation = 3.dp,
      shadowElevation = 6.dp,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      border = BorderStroke(
        width = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
      ),
      modifier = Modifier
        .widthIn(max = 460.dp)
        .fillMaxWidth()
        .height(barHeight)
    ) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight()
          .padding(horizontal = 8.dp)
      ) {
        val density = LocalDensity.current
        val count = items.size.coerceAtLeast(1)
        val tabWidth = maxWidth / count
        val tabWidthPx = with(density) { tabWidth.toPx() }.coerceAtLeast(1f)
        val indicatorWidthPx = with(density) { indicatorWidth.toPx() }.coerceAtMost(tabWidthPx)
        val centerPadPx = ((tabWidthPx - indicatorWidthPx) / 2f).coerceAtLeast(0f)
        val maxTabOffsetPx = (tabWidthPx * (count - 1)).coerceAtLeast(0f)

        val currentTabIndex = selectedIndex ?: 0
        val targetOffsetPx = currentTabIndex * tabWidthPx

        val indicatorOffset = remember { Animatable(targetOffsetPx) }
        var isDragging by remember { mutableStateOf(false) }
        var lastDragTabIndex by remember { mutableIntStateOf(currentTabIndex) }

        LaunchedEffect(targetOffsetPx, isDragging) {
          if (!isDragging) {
            indicatorOffset.animateTo(
              targetValue = targetOffsetPx,
              animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
          }
        }

        val activeIndex = if (isDragging) {
          (indicatorOffset.value / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
        } else {
          selectedIndex
        }

        if (selectedIndex != null || isDragging) {
          Box(
            modifier = Modifier
              .offset {
                IntOffset(
                  x = (indicatorOffset.value + centerPadPx).roundToInt(),
                  y = with(density) { indicatorTopOffset.roundToPx() }
                )
              }
              .width(indicatorWidth)
              .height(indicatorHeight)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.secondaryContainer)
          )
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .pointerInput(items, tabWidthPx, maxTabOffsetPx) {
              if (items.size <= 1) return@pointerInput
              detectHorizontalDragGestures(
                onDragStart = { startOffset ->
                  isDragging = true
                  val snappedStart = (startOffset.x - tabWidthPx / 2f).coerceIn(0f, maxTabOffsetPx)
                  lastDragTabIndex = (snappedStart / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
                  scope.launch {
                    indicatorOffset.snapTo(snappedStart)
                  }
                },
                onHorizontalDrag = { change, dragAmount ->
                  change.consume()
                  val next = (indicatorOffset.value + dragAmount).coerceIn(0f, maxTabOffsetPx)
                  val hoverIdx = (next / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
                  if (hoverIdx != lastDragTabIndex) {
                    lastDragTabIndex = hoverIdx
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  }
                  scope.launch {
                    indicatorOffset.snapTo(next)
                  }
                },
                onDragEnd = {
                  val nearest = (indicatorOffset.value / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
                  scope.launch {
                    indicatorOffset.animateTo(
                      targetValue = nearest * tabWidthPx,
                      animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    )
                    isDragging = false
                  }
                  onSelect(items[nearest])
                },
                onDragCancel = {
                  isDragging = false
                }
              )
            },
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically
        ) {
          items.forEachIndexed { idx, item ->
            val selected = activeIndex == idx
            val iconColor by animateColorAsState(
              targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
              animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
              label = "nav_icon_color"
            )
            val labelColor by animateColorAsState(
              targetValue = if (selected) MaterialTheme.colorScheme.onSurface
              else MaterialTheme.colorScheme.onSurfaceVariant,
              animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
              label = "nav_label_color"
            )

            val interaction = remember { MutableInteractionSource() }
            Box(
              contentAlignment = Alignment.TopCenter,
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(CircleShape)
                .clickable(
                  interactionSource = interaction,
                  indication = ripple(bounded = false, radius = 32.dp)
                ) { onSelect(item) }
                .testTag("nav_${item.route}")
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top,
                modifier = Modifier
                  .fillMaxHeight()
                  .padding(top = indicatorTopOffset)
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .width(indicatorWidth)
                    .height(indicatorHeight)
                ) {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                    tint = iconColor,
                    modifier = Modifier.size(if (showLabels) 22.dp else 24.dp)
                  )
                }
                if (showLabels) {
                  Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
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
