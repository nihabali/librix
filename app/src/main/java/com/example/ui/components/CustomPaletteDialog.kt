package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun CustomPaletteDialog(
  initialPrimaryHex: Long,
  initialSecondaryHex: Long,
  onDismiss: () -> Unit,
  onApply: (primaryHex: Long, secondaryHex: Long) -> Unit
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var primaryHex by remember { mutableStateOf(initialPrimaryHex or 0xFF000000L) }
  var secondaryHex by remember { mutableStateOf(initialSecondaryHex or 0xFF000000L) }
  var primaryHexInput by remember { mutableStateOf(formatHex(initialPrimaryHex)) }
  var secondaryHexInput by remember { mutableStateOf(formatHex(initialSecondaryHex)) }

  val activeHex = if (selectedTab == 0) primaryHex else secondaryHex
  val activeRed = ((activeHex shr 16) and 0xFF).toInt()
  val activeGreen = ((activeHex shr 8) and 0xFF).toInt()
  val activeBlue = (activeHex and 0xFF).toInt()

  fun updateActiveColor(r: Int, g: Int, b: Int) {
    val hex = 0xFF000000L or ((r.coerceIn(0, 255).toLong()) shl 16) or
      ((g.coerceIn(0, 255).toLong()) shl 8) or (b.coerceIn(0, 255).toLong())
    if (selectedTab == 0) {
      primaryHex = hex
      primaryHexInput = formatHex(hex)
    } else {
      secondaryHex = hex
      secondaryHexInput = formatHex(hex)
    }
  }

  val primaryColor = Color(primaryHex)
  val secondaryColor = Color(secondaryHex)
  val onPrimary = if (primaryColor.luminance() > 0.45f) Color(0xFF111318) else Color.White
  val onSecondary = if (secondaryColor.luminance() > 0.45f) Color(0xFF111318) else Color.White

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Custom Color Palette") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Live preview banner
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              "Live Preview",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Surface(
                color = primaryColor,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
              ) {
                Text(
                  text = "Primary",
                  color = onPrimary,
                  style = MaterialTheme.typography.labelMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
              }
              Surface(
                color = secondaryColor,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
              ) {
                Text(
                  text = "Secondary",
                  color = onSecondary,
                  style = MaterialTheme.typography.labelMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
              }
            }
          }
        }

        TabRow(selectedTabIndex = selectedTab) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(primaryColor)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
                Spacer(Modifier.width(6.dp))
                Text("Primary", maxLines = 1, softWrap = false)
              }
            }
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(secondaryColor)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
                Spacer(Modifier.width(6.dp))
                Text("Secondary", maxLines = 1, softWrap = false)
              }
            }
          )
        }

        OutlinedTextField(
          value = if (selectedTab == 0) primaryHexInput else secondaryHexInput,
          onValueChange = { raw ->
            val cleaned = raw.uppercase().filter { it in "0123456789ABCDEF#" }.take(7)
            if (selectedTab == 0) primaryHexInput = cleaned else secondaryHexInput = cleaned
            parseHexColor(cleaned)?.let { parsed ->
              if (selectedTab == 0) primaryHex = parsed else secondaryHex = parsed
            }
          },
          label = { Text(if (selectedTab == 0) "Primary Hex (e.g. #3F51B5)" else "Secondary Hex (e.g. #00897B)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        RgbSliderRow(
          label = "R",
          value = activeRed,
          onValueChange = { updateActiveColor(it, activeGreen, activeBlue) }
        )
        RgbSliderRow(
          label = "G",
          value = activeGreen,
          onValueChange = { updateActiveColor(activeRed, it, activeBlue) }
        )
        RgbSliderRow(
          label = "B",
          value = activeBlue,
          onValueChange = { updateActiveColor(activeRed, activeGreen, it) }
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onApply(primaryHex, secondaryHex) },
        colors = ButtonDefaults.buttonColors(containerColor = primaryColor, contentColor = onPrimary)
      ) {
        Text("Apply")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    }
  )
}

@Composable
private fun RgbSliderRow(
  label: String,
  value: Int,
  onValueChange: (Int) -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      modifier = Modifier.width(18.dp)
    )
    Slider(
      value = value.toFloat(),
      onValueChange = { onValueChange(it.toInt()) },
      valueRange = 0f..255f,
      modifier = Modifier.weight(1f)
    )
    Text(
      text = value.toString(),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.width(30.dp)
    )
  }
}

private fun formatHex(colorLong: Long): String {
  val rgb = (colorLong and 0xFFFFFFL).toInt()
  return String.format("#%06X", rgb)
}

private fun parseHexColor(input: String): Long? {
  val hex = input.removePrefix("#").trim()
  if (hex.length != 6) return null
  return hex.toLongOrNull(16)?.let { 0xFF000000L or it }
}
