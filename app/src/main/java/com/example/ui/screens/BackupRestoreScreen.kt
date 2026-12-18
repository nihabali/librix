package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.repository.DuplicateHandling
import com.example.ui.viewmodel.BackupViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
  viewModel: BackupViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val createBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/zip")
  ) { uri ->
    if (uri != null) viewModel.exportBackup(uri)
  }

  val openBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) viewModel.inspectImport(uri)
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text("Backup & Restore") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        }
      )
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      if (uiState.isWorking) {
        item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
      }

      uiState.statusMessage?.let { msg ->
        item {
          Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
            Text(
              text = msg,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(14.dp)
            )
          }
        }
      }

      uiState.errorMessage?.let { err ->
        item {
          Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
            Text(
              text = err,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(14.dp)
            )
          }
        }
      }

      // Export Section
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(16.dp)
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Export Local Backup (.zip)", style = MaterialTheme.typography.titleLarge)
            Text(
              "Exports collections, favorites, bookmarks, reading & listening progress, and download metadata as a versioned local ZIP archive.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ToggleRow(
              title = "Include Search History",
              checked = uiState.exportOptions.includeSearchHistory,
              onCheckedChange = { c -> viewModel.updateExportOptions { it.copy(includeSearchHistory = c) } }
            )
            ToggleRow(
              title = "Include App Preferences",
              checked = uiState.exportOptions.includePreferences,
              onCheckedChange = { c -> viewModel.updateExportOptions { it.copy(includePreferences = c) } }
            )
            ToggleRow(
              title = "Include Downloaded Media Files",
              subtitle = "May produce a large ZIP archive",
              checked = uiState.exportOptions.includeMediaFiles,
              onCheckedChange = { c -> viewModel.updateExportOptions { it.copy(includeMediaFiles = c) } }
            )

            Spacer(Modifier.height(4.dp))
            Button(
              onClick = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                createBackupLauncher.launch("librix_backup_$stamp.zip")
              },
              enabled = !uiState.isWorking,
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(Icons.Default.FileDownload, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Export Backup ZIP")
            }
          }
        }
      }

      // Restore Section
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(16.dp)
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Restore from Backup", style = MaterialTheme.typography.titleLarge)
            Text(
              "Select a Librix backup ZIP file to validate version compatibility, preview contents, and choose how duplicates are handled.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
              onClick = { openBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
              enabled = !uiState.isWorking,
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(Icons.Default.Restore, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Select Backup File")
            }
          }
        }
      }
    }

    val preview = uiState.importPreview
    if (preview != null) {
      AlertDialog(
        onDismissRequest = { viewModel.dismissImportPreview() },
        title = { Text("Backup Import Preview") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Backup Version: v${preview.backupVersion}", style = MaterialTheme.typography.labelLarge)
            Text("Favorites: ${preview.favoritesCount} (${preview.duplicateFavoritesCount} already exist)")
            Text("Collections: ${preview.collectionsCount} (${preview.duplicateCollectionsCount} already exist)")
            Text("Collection Items: ${preview.collectionItemsCount}")
            Text("Bookmarks: ${preview.bookmarksCount}")
            Text("Reading Progress: ${preview.readingProgressCount}")
            Text("Listening Progress: ${preview.listeningProgressCount}")
            Text("Download Metadata: ${preview.downloadTasksCount}")
            if (preview.includedMediaFilesCount > 0) {
              Text("Included Offline Files: ${preview.includedMediaFilesCount}")
            }
            Spacer(Modifier.height(6.dp))
            Text("Duplicate Handling", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = uiState.duplicateHandling == DuplicateHandling.SKIP_EXISTING,
                onClick = { viewModel.setDuplicateHandling(DuplicateHandling.SKIP_EXISTING) },
                label = { Text("Skip Existing") }
              )
              FilterChip(
                selected = uiState.duplicateHandling == DuplicateHandling.OVERWRITE_EXISTING,
                onClick = { viewModel.setDuplicateHandling(DuplicateHandling.OVERWRITE_EXISTING) },
                label = { Text("Overwrite") }
              )
            }
          }
        },
        confirmButton = {
          Button(onClick = { viewModel.confirmRestore() }) { Text("Confirm Restore") }
        },
        dismissButton = {
          TextButton(onClick = { viewModel.dismissImportPreview() }) { Text("Cancel") }
        }
      )
    }
  }
}

@Composable
private fun ToggleRow(
  title: String,
  subtitle: String? = null,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      if (!subtitle.isNullOrBlank()) {
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
