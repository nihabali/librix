package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppUpdateChecker
import com.example.core.AppUpdateInfo
import com.example.core.FormatUtils
import kotlinx.coroutines.launch

@Composable
fun AppUpdateDialog(
  info: AppUpdateInfo,
  onDismiss: () -> Unit,
  onSkipVersion: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var isDownloading by remember { mutableStateOf(false) }
  var progress by remember { mutableFloatStateOf(0f) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = { if (!isDownloading) onDismiss() },
    title = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.layout.Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
          Text(
            text = "Update Available",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
          )
          androidx.compose.material3.Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = if (info.isPrerelease) {
              MaterialTheme.colorScheme.tertiaryContainer
            } else {
              MaterialTheme.colorScheme.primaryContainer
            }
          ) {
            Text(
              text = if (info.isPrerelease) "Beta" else "Stable",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = if (info.isPrerelease) {
                MaterialTheme.colorScheme.onTertiaryContainer
              } else {
                MaterialTheme.colorScheme.onPrimaryContainer
              },
              modifier = androidx.compose.ui.Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
          }
        }
        Text(
          text = "v${info.versionName}",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary
        )
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.verticalScroll(rememberScrollState())
      ) {
        Text(
          text = info.releaseTitle,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold
        )
        if (info.apkSizeBytes > 0L) {
          Text(
            text = "Package: ${info.apkFileName ?: "APK"} (${FormatUtils.formatBytes(info.apkSizeBytes)})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Text(
          text = info.releaseNotes.take(900),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isDownloading) {
          Spacer(Modifier.height(4.dp))
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth()
          )
          Text(
            text = "Downloading update… ${(progress * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
          )
        }
        errorMsg?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
        if (info.apkDownloadUrl != null && !AppUpdateChecker.canRequestInstalls(context)) {
          OutlinedButton(
            onClick = { AppUpdateChecker.openInstallPermissionSettings(context) },
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Allow Install Unknown Apps")
          }
        }
      }
    },
    confirmButton = {
      if (info.apkDownloadUrl != null) {
        Button(
          enabled = !isDownloading,
          onClick = {
            if (!AppUpdateChecker.canRequestInstalls(context)) {
              AppUpdateChecker.openInstallPermissionSettings(context)
              errorMsg = "Please grant 'Install unknown apps' permission, then tap Download again."
              return@Button
            }
            isDownloading = true
            errorMsg = null
            scope.launch {
              AppUpdateChecker.downloadAndInstallApk(context, info) { p ->
                progress = p
              }.onSuccess {
                isDownloading = false
                onDismiss()
              }.onFailure { err ->
                isDownloading = false
                errorMsg = err.message ?: "Failed to download update."
              }
            }
          },
          modifier = Modifier.testTag("update_download_btn")
        ) {
          Text(if (isDownloading) "Downloading…" else "Download & Install")
        }
      } else {
        Button(onClick = {
          runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releasePageUrl)))
          }
          onDismiss()
        }) {
          Text("Open Release Page")
        }
      }
    },
    dismissButton = {
      if (!isDownloading) {
        if (onSkipVersion != null) {
          TextButton(onClick = onSkipVersion) { Text("Skip") }
        } else {
          TextButton(onClick = onDismiss) { Text("Later") }
        }
      }
    }
  )
}
