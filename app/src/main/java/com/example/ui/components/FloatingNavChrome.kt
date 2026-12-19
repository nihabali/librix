package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

data class FloatingNavItem(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector
)

/**
 * Solid Material 3 fully-rounded floating pill navigation bar.
 * Supports smooth spring tap transitions, optional icon-only mode (showLabels = false),
 * and horizontal finger-dragging of the active pill across tabs.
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
  val barHeight by animateDpAsState(
    targetValue = if (showLabels) 66.dp else 56.dp,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "nav_bar_height"
  )

  Surface(
    shape = CircleShape,
    tonalElevation = 3.dp,
    shadowElevation = 6.dp,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .height(barHeight)
        .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
      val density = LocalDensity.current
      val count = items.size.coerceAtLeast(1)
      val tabWidth = maxWidth / count
      val tabWidthPx = with(density) { tabWidth.toPx() }.coerceAtLeast(1f)
      val maxOffsetPx = (tabWidthPx * (count - 1)).coerceAtLeast(0f)

      var dragOffsetPx by remember(items.size) { mutableStateOf<Float?>(null) }

      val targetIndex = selectedIndex ?: 0
      val settledOffsetPx = targetIndex * tabWidthPx
      val animatedOffsetPx by animateFloatAsState(
        targetValue = dragOffsetPx ?: settledOffsetPx,
        animationSpec = if (dragOffsetPx != null) {
          spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        } else {
          spring(dampingRatio = 0.78f, stiffness = 380f)
        },
        label = "nav_pill_slide"
      )

      val activeIndex = if (dragOffsetPx != null) {
        ((dragOffsetPx ?: 0f) / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
      } else {
        selectedIndex
      }

      if (selectedIndex != null || dragOffsetPx != null) {
        Box(
          modifier = Modifier
            .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
            .width(tabWidth)
            .fillMaxHeight()
            .padding(horizontal = 2.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
        )
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight()
          .pointerInput(items, selectedIndex, tabWidthPx, maxOffsetPx) {
            if (items.size <= 1) return@pointerInput
            detectHorizontalDragGestures(
              onDragStart = { startOffset ->
                val initial = (startOffset.x - tabWidthPx / 2f).coerceIn(0f, maxOffsetPx)
                dragOffsetPx = initial
              },
              onHorizontalDrag = { change, dragAmount ->
                change.consume()
                val current = dragOffsetPx ?: settledOffsetPx
                dragOffsetPx = (current + dragAmount).coerceIn(0f, maxOffsetPx)
              },
              onDragEnd = {
                val finalOffset = dragOffsetPx ?: settledOffsetPx
                val nearest = (finalOffset / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
                dragOffsetPx = null
                onSelect(items[nearest])
              },
              onDragCancel = {
                dragOffsetPx = null
              }
            )
          },
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
      ) {
        items.forEachIndexed { idx, item ->
          val selected = activeIndex == idx
          val contentColor by animateColorAsState(
            targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "nav_content_color"
          )
          val iconScale by animateFloatAsState(
            targetValue = if (selected) 1.08f else 1.0f,
            animationSpec = spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessMedium
            ),
            label = "nav_icon_scale"
          )

          val interaction = remember { MutableInteractionSource() }
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
              .clip(CircleShape)
              .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true)
              ) { onSelect(item) }
              .padding(horizontal = 4.dp)
              .testTag("nav_${item.route}")
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.label,
                tint = contentColor,
                modifier = Modifier
                  .size(if (showLabels) 22.dp else 24.dp)
                  .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                  }
              )
              if (showLabels) {
                Text(
                  text = item.label,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                  color = contentColor,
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
