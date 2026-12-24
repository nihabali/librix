package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppPreferences
import com.example.domain.model.ProxyMode
import com.example.ui.viewmodel.ProxyTestState

@Composable
internal fun SettingsSectionCard(
  title: String,
  content: @Composable () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      content()
    }
  }
}

@Composable
internal fun SettingSwitchRow(
  title: String,
  subtitle: String? = null,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  switchTestTag: String? = null
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
      if (!subtitle.isNullOrBlank()) {
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    Spacer(Modifier.width(8.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
    )
  }
}

/**
 * Compact proxy configuration card:
 * - Collapsed summary card when a proxy is saved (live status dot, latency ms, Test, Edit, Off).
 * - Expanded form when editing or adding a new proxy, with Save & Test that auto-collapses.
 */
@Composable
internal fun SettingsProxyCard(
  prefs: AppPreferences,
  proxyTestState: ProxyTestState,
  onSaveAndTest: (ProxyMode, String, String, String, String) -> Unit,
  onTestSaved: () -> Unit,
  onDisableProxy: () -> Unit
) {
  val hasSavedProxy = prefs.proxyMode != ProxyMode.NONE && prefs.proxyHost.isNotBlank()
  var isEditing by remember(hasSavedProxy) { mutableStateOf(!hasSavedProxy) }

  var proxyMode by remember(prefs.proxyMode) { mutableStateOf(prefs.proxyMode) }
  var proxyHost by remember(prefs.proxyHost) { mutableStateOf(prefs.proxyHost) }
  var proxyPort by remember(prefs.proxyPort) { mutableStateOf(prefs.proxyPort.toString()) }
  var proxyUser by remember(prefs.proxyUsername) { mutableStateOf(prefs.proxyUsername) }
  var proxyPass by remember(prefs.proxyPassword) { mutableStateOf(prefs.proxyPassword) }

  SettingsSectionCard(title = "Custom Proxy") {
    AnimatedContent(
      targetState = hasSavedProxy && !isEditing,
      transitionSpec = { fadeIn() togetherWith fadeOut() },
      label = "proxy_card_state"
    ) { showCompact ->
      if (showCompact) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          val dotColor = when (proxyTestState) {
            is ProxyTestState.Success -> MaterialTheme.colorScheme.primary
            is ProxyTestState.Error -> MaterialTheme.colorScheme.error
            is ProxyTestState.Testing -> MaterialTheme.colorScheme.tertiary
            ProxyTestState.Idle -> MaterialTheme.colorScheme.outline
          }
          val statusLabel = when (proxyTestState) {
            is ProxyTestState.Success -> "Connected • ${proxyTestState.latencyMs} ms"
            is ProxyTestState.Error -> "Failed: ${proxyTestState.message}"
            is ProxyTestState.Testing -> "Testing connection…"
            ProxyTestState.Idle -> "Saved • Tap Test to verify"
          }

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primaryContainer
                ) {
                  Text(
                    text = prefs.proxyMode.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                  )
                }
                Text(
                  text = "${prefs.proxyHost}:${prefs.proxyPort}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f)
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  if (proxyTestState is ProxyTestState.Testing) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
                  } else {
                    Box(
                      modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                    )
                  }
                  Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (proxyTestState is ProxyTestState.Error) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                OutlinedButton(
                  onClick = onTestSaved,
                  enabled = proxyTestState !is ProxyTestState.Testing,
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).testTag("test_proxy_btn")
                ) {
                  Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Test", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                  onClick = { isEditing = true },
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).testTag("edit_proxy_btn")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Edit", maxLines = 1, softWrap = false)
                }
                IconButton(
                  onClick = onDisableProxy,
                  modifier = Modifier.testTag("disable_proxy_btn")
                ) {
                  Icon(
                    Icons.Default.PowerSettingsNew,
                    contentDescription = "Disable proxy",
                    tint = MaterialTheme.colorScheme.error
                  )
                }
              }
            }
          }
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Configure HTTP/HTTPS or SOCKS5 proxy if your ISP restricts Internet Archive traffic.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(
              items = ProxyMode.entries,
              key = { it.id },
              contentType = { "proxy_mode_chip" }
            ) { mode ->
              FilterChip(
                selected = proxyMode == mode,
                onClick = { proxyMode = mode },
                shape = CircleShape,
                label = { Text(mode.label, maxLines = 1, softWrap = false) }
              )
            }
          }
          if (proxyMode != ProxyMode.NONE) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = proxyHost,
                onValueChange = { proxyHost = it },
                label = { Text("Host / IP") },
                singleLine = true,
                modifier = Modifier.weight(1.7f)
              )
              OutlinedTextField(
                value = proxyPort,
                onValueChange = { proxyPort = it.filter(Char::isDigit).take(5) },
                label = { Text("Port") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = proxyUser,
                onValueChange = { proxyUser = it },
                label = { Text("User (Optional)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = proxyPass,
                onValueChange = { proxyPass = it },
                label = { Text("Pass (Optional)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f)
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (hasSavedProxy) {
              TextButton(
                onClick = {
                  proxyMode = prefs.proxyMode
                  proxyHost = prefs.proxyHost
                  proxyPort = prefs.proxyPort.toString()
                  proxyUser = prefs.proxyUsername
                  proxyPass = prefs.proxyPassword
                  isEditing = false
                },
                modifier = Modifier.weight(0.6f)
              ) {
                Text("Cancel")
              }
            }
            Button(
              onClick = {
                onSaveAndTest(proxyMode, proxyHost, proxyPort, proxyUser, proxyPass)
                if (proxyMode != ProxyMode.NONE && proxyHost.isNotBlank()) {
                  isEditing = false
                }
              },
              enabled = proxyMode == ProxyMode.NONE || proxyHost.isNotBlank(),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("save_proxy_btn")
            ) {
              Text(
                if (proxyMode == ProxyMode.NONE) "Disable Proxy" else "Save & Test",
                maxLines = 1,
                softWrap = false
              )
            }
          }
        }
      }
    }
  }
}
