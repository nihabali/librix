package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class FloatingNavItem(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector
)

/**
 * Modern floating pill bottom navigation bar with a liquid-glass sliding indicator
 * that smoothly glides and softly bounces between tabs.
 */
@Composable
fun FloatingBottomNavBar(
  items: List<FloatingNavItem>,
  selectedRoute: String?,
  onSelect: (FloatingNavItem) -> Unit,
  modifier: Modifier = Modifier
) {
  val selectedIndex = remember(items, selectedRoute) {
    items.indexOfFirst { it.route == selectedRoute }.takeIf { it >= 0 }
  }
  val primary = MaterialTheme.colorScheme.primary
  val primaryContainer = MaterialTheme.colorScheme.primaryContainer
  val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh

  val glassBorderBrush = remember(MaterialTheme.colorScheme.outlineVariant) {
    Brush.verticalGradient(
      colors = listOf(
        Color.White.copy(alpha = 0.30f),
        Color.White.copy(alpha = 0.08f)
      )
    )
  }

  Surface(
    shape = RoundedCornerShape(30.dp),
    tonalElevation = 6.dp,
    shadowElevation = 8.dp,
    color = surfaceColor.copy(alpha = 0.90f),
    border = BorderStroke(1.dp, glassBorderBrush),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 64.dp)
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .height(64.dp)
        .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
      val tabWidth = if (items.isNotEmpty()) maxWidth / items.size else maxWidth

      if (selectedIndex != null) {
        val indicatorOffsetX by animateDpAsState(
          targetValue = tabWidth * selectedIndex,
          animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 320f
          ),
          label = "nav_liquid_slide"
        )
        val indicatorBrush = Brush.verticalGradient(
          colors = listOf(
            primaryContainer.copy(alpha = 0.92f),
            primary.copy(alpha = 0.18f)
          )
        )
        Box(
          modifier = Modifier
            .offset(x = indicatorOffsetX)
            .width(tabWidth)
            .fillMaxHeight()
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(indicatorBrush)
            .border(
              width = 0.8.dp,
              brush = Brush.verticalGradient(
                listOf(
                  Color.White.copy(alpha = 0.42f),
                  primary.copy(alpha = 0.22f)
                )
              ),
              shape = RoundedCornerShape(22.dp)
            )
        )
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
      ) {
        items.forEach { item ->
          val selected = item.route == selectedRoute
          val contentColor by animateColorAsState(
            targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "nav_content_color"
          )
          val iconScale by animateFloatAsState(
            targetValue = if (selected) 1.10f else 1.0f,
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
              .clip(RoundedCornerShape(22.dp))
              .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(bounded = true)
              ) { onSelect(item) }
              .padding(horizontal = 4.dp)
              .testTag("nav_${item.route}")
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.label,
                tint = contentColor,
                modifier = Modifier
                  .size(22.dp)
                  .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                  }
              )
              Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }
  }
}
