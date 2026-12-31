package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppPreferences
import com.example.domain.model.SyncInterval
import com.example.domain.model.UserAccount
import com.example.ui.viewmodel.SettingsViewModel
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CloudSyncSettingsContent(
  prefs: AppPreferences,
  account: UserAccount,
  isSyncing: Boolean,
  viewModel: SettingsViewModel,
  onOpenAccount: () -> Unit
) {
  var showPassphraseEditor by remember { mutableStateOf(false) }
  var passphraseInput by remember(prefs.syncCustomPassphrase) {
    mutableStateOf(prefs.syncCustomPassphrase)
  }
  var showPassphrase by remember { mutableStateOf(false) }
  val hasS3Keys = remember(account.isSignedIn, prefs.lastSyncTimestamp) {
    viewModel.hasSavedS3Keys()
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Live Sync Status Hero Card
    item {
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
          containerColor = if (account.isSignedIn) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
          } else {
            MaterialTheme.colorScheme.surfaceContainerLow
          }
        )
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Surface(
              shape = CircleShape,
              color = if (account.isSignedIn) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
              },
              modifier = Modifier.size(44.dp)
            ) {
              androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (account.isSignedIn) Icons.Default.CloudDone else Icons.Default.CloudOff,
                  contentDescription = null,
                  tint = if (account.isSignedIn) {
                    MaterialTheme.colorScheme.onPrimary
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                  modifier = Modifier.size(22.dp)
                )
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (account.isSignedIn) {
                  "Synced to @${account.username}"
                } else {
                  "Sign in to enable Cloud Sync"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = when {
                  isSyncing -> "Syncing encrypted vault…"
                  prefs.lastSyncTimestamp > 0L -> {
                    "Last synced " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                      .format(Date(prefs.lastSyncTimestamp))
                  }
                  account.isSignedIn -> "Not synced yet on this device"
                  else -> "Collections stay on-device until you sign in"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          if (account.isSignedIn) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              StatusPillChip(
                text = if (prefs.autoSyncEnabled) "Auto • ${prefs.syncInterval.shortLabel}" else "Manual",
                containerColor = if (prefs.autoSyncEnabled) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (prefs.autoSyncEnabled) {
                  MaterialTheme.colorScheme.onPrimary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                }
              )
              StatusPillChip(
                text = if (hasS3Keys) "S3 Keys Ready" else "Keys Auto-Fetch",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
              )
            }
          }

          if (prefs.lastSyncSummary.isNotBlank() && prefs.lastSyncError.isBlank()) {
            Text(
              text = prefs.lastSyncSummary,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          if (prefs.lastSyncError.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.errorContainer
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  Icons.Default.ErrorOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(18.dp)
                )
                Text(
                  text = prefs.lastSyncError,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer
                )
              }
            }
          }

          if (account.isSignedIn) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { viewModel.runSyncNow(forceUpload = false) },
                enabled = !isSyncing,
                modifier = Modifier
                  .weight(1f)
                  .testTag("settings_sync_now_btn")
              ) {
                if (isSyncing) {
                  CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                  )
                } else {
                  Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isSyncing) "Syncing…" else "Sync Now", maxLines = 1)
              }
            }
          } else {
            Button(
              onClick = onOpenAccount,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_sync_signin_btn")
            ) {
              Text("Sign in to Archive.org")
            }
          }
        }
      }
    }

    // Automatic Sync Schedule & Triggers
    item {
      SettingsSectionCard(title = "Automatic Sync") {
        SettingSwitchRow(
          title = "Enable Auto Sync",
          subtitle = "Keep your collections, saved files & favorites synced automatically across devices",
          checked = prefs.autoSyncEnabled,
          onCheckedChange = { viewModel.setAutoSyncEnabled(it) },
          switchTestTag = "auto_sync_master_switch"
        )

        AnimatedVisibility(visible = prefs.autoSyncEnabled) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingSwitchRow(
              title = "Sync on App Open",
              subtitle = "Automatically refresh when you open or return to Librix",
              checked = prefs.syncOnAppOpen,
              onCheckedChange = { viewModel.setSyncOnAppOpen(it) },
              switchTestTag = "sync_on_app_open_switch"
            )

            SettingSwitchRow(
              title = "Auto-Sync on Changes",
              subtitle = "Upload encrypted updates shortly after you edit a collection or favorite",
              checked = prefs.syncOnChanges,
              onCheckedChange = { viewModel.setSyncOnChanges(it) },
              switchTestTag = "sync_on_changes_switch"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Text("Background Sync Interval", style = MaterialTheme.typography.labelLarge)
            Text(
              text = "Choose how often Librix checks for updates in the background",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              SyncInterval.entries.forEach { interval ->
                FilterChip(
                  selected = prefs.syncInterval == interval,
                  onClick = { viewModel.setSyncInterval(interval) },
                  shape = CircleShape,
                  label = { Text(interval.label, maxLines = 1, softWrap = false) },
                  modifier = Modifier.testTag("sync_interval_chip_${interval.id}")
                )
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SettingSwitchRow(
              title = "Sync on Wi-Fi Only",
              subtitle = "Pause automatic background sync on metered mobile data",
              checked = prefs.syncWifiOnly,
              onCheckedChange = { viewModel.setSyncWifiOnly(it) },
              switchTestTag = "sync_wifi_only_switch"
            )
          }
        }
      }
    }

    // Scope & Public Favorites
    item {
      SettingsSectionCard(title = "What Gets Synced") {
        SettingSwitchRow(
          title = "Public Archive.org Favorites",
          subtitle = "Also sync favorites with your public Archive.org profile alongside your encrypted vault",
          checked = prefs.syncPublicFavorites,
          onCheckedChange = { viewModel.setSyncPublicFavorites(it) },
          switchTestTag = "sync_public_favorites_switch"
        )
      }
    }

    // Optional Zero-Knowledge Custom Passphrase
    item {
      SettingsSectionCard(title = "Vault Security") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(
              Icons.Default.Key,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp)
            )
            Column {
              Text(
                text = "Optional Custom Passphrase",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
              )
              Text(
                text = if (prefs.syncCustomPassphrase.isNotBlank()) {
                  "Active • Remember it when signing in on a new device"
                } else {
                  "Using your private S3 keys for automatic cross-device unlock"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
          TextButton(onClick = { showPassphraseEditor = !showPassphraseEditor }) {
            Text(if (showPassphraseEditor) "Hide" else "Configure")
          }
        }

        AnimatedVisibility(visible = showPassphraseEditor) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = passphraseInput,
              onValueChange = { passphraseInput = it },
              label = { Text("Extra Vault Passphrase (optional)") },
              singleLine = true,
              visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { showPassphrase = !showPassphrase }) {
                  Icon(
                    if (showPassphrase) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase"
                  )
                }
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("sync_passphrase_input")
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End
            ) {
              if (prefs.syncCustomPassphrase.isNotBlank()) {
                OutlinedButton(
                  onClick = {
                    passphraseInput = ""
                    viewModel.setSyncCustomPassphrase("")
                    showPassphraseEditor = false
                  }
                ) {
                  Text("Clear")
                }
                Spacer(Modifier.width(8.dp))
              }
              Button(
                onClick = {
                  viewModel.setSyncCustomPassphrase(passphraseInput)
                  showPassphraseEditor = false
                },
                modifier = Modifier.testTag("sync_passphrase_save_btn")
              ) {
                Text("Save")
              }
            }
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Top
        ) {
          Icon(
            Icons.Default.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
              .padding(top = 2.dp)
              .size(18.dp)
          )
          Text(
            text = "How your local collections stay private: Internet Archive does not offer owner-only private folders, so Librix encrypts your collection folders, items, saved individual files, and favorites on-device using AES-256-GCM before saving an unindexed vault file under your account. When you sign in on another phone, Librix automatically locates and restores the vault.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }

    item {
      Spacer(Modifier.height(16.dp))
    }
  }
}
