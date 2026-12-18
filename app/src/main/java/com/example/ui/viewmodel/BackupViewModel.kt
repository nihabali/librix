package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.repository.BackupExportOptions
import com.example.repository.BackupImportPreview
import com.example.repository.BackupRepository
import com.example.repository.DuplicateHandling
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupUiState(
  val exportOptions: BackupExportOptions = BackupExportOptions(),
  val isWorking: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val pendingImportUri: Uri? = null,
  val importPreview: BackupImportPreview? = null,
  val duplicateHandling: DuplicateHandling = DuplicateHandling.SKIP_EXISTING
)

class BackupViewModel(
  private val backupRepository: BackupRepository
) : ViewModel() {

  private val _uiState = MutableStateFlow(BackupUiState())
  val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

  fun updateExportOptions(transform: (BackupExportOptions) -> BackupExportOptions) {
    _uiState.update { it.copy(exportOptions = transform(it.exportOptions)) }
  }

  fun setDuplicateHandling(mode: DuplicateHandling) {
    _uiState.update { it.copy(duplicateHandling = mode) }
  }

  fun exportBackup(destinationUri: Uri) {
    _uiState.update { it.copy(isWorking = true, statusMessage = null, errorMessage = null) }
    viewModelScope.launch {
      backupRepository.exportBackupToUri(destinationUri, _uiState.value.exportOptions)
        .fold(
          onSuccess = { msg -> _uiState.update { it.copy(isWorking = false, statusMessage = msg) } },
          onFailure = { err -> _uiState.update { it.copy(isWorking = false, errorMessage = err.message ?: "Export failed.") } }
        )
    }
  }

  fun inspectImport(sourceUri: Uri) {
    _uiState.update { it.copy(isWorking = true, statusMessage = null, errorMessage = null) }
    viewModelScope.launch {
      backupRepository.inspectBackupUri(sourceUri).fold(
        onSuccess = { preview ->
          _uiState.update {
            it.copy(isWorking = false, pendingImportUri = sourceUri, importPreview = preview)
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(isWorking = false, errorMessage = err.message ?: "Invalid backup archive.")
          }
        }
      )
    }
  }

  fun confirmRestore() {
    val uri = _uiState.value.pendingImportUri ?: return
    val preview = _uiState.value.importPreview ?: return
    val mode = _uiState.value.duplicateHandling
    _uiState.update { it.copy(isWorking = true, statusMessage = null, errorMessage = null) }
    viewModelScope.launch {
      backupRepository.restoreBackupFromUri(uri, preview, mode).fold(
        onSuccess = { msg ->
          _uiState.update {
            it.copy(isWorking = false, statusMessage = msg, pendingImportUri = null, importPreview = null)
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(isWorking = false, errorMessage = err.message ?: "Restore failed.")
          }
        }
      )
    }
  }

  fun dismissImportPreview() {
    _uiState.update { it.copy(pendingImportUri = null, importPreview = null) }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }
}
