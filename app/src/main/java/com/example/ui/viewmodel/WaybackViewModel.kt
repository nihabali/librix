package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppResult
import com.example.core.FormatUtils
import com.example.domain.model.WaybackAvailability
import com.example.domain.model.WaybackSnapshot
import com.example.repository.ArchiveRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WaybackUiState(
  val urlInput: String = "",
  val normalizedUrl: String? = null,
  val validationError: String? = null,
  val isLoading: Boolean = false,
  val availability: WaybackAvailability? = null,
  val snapshots: List<WaybackSnapshot> = emptyList(),
  val selectedYear: Int? = null,
  val errorMessage: String? = null,
  val hasSearched: Boolean = false
) {
  val availableYears: List<Int>
    get() = snapshots.map { it.year }.filter { it > 1990 }.distinct().sortedDescending()

  val filteredSnapshots: List<WaybackSnapshot>
    get() = if (selectedYear == null) snapshots else snapshots.filter { it.year == selectedYear }
}

class WaybackViewModel(
  private val archiveRepository: ArchiveRepository
) : ViewModel() {

  private val _uiState = MutableStateFlow(WaybackUiState())
  val uiState: StateFlow<WaybackUiState> = _uiState.asStateFlow()

  fun onUrlChange(input: String) {
    _uiState.update { it.copy(urlInput = input, validationError = null) }
  }

  fun selectYear(year: Int?) {
    _uiState.update { it.copy(selectedYear = if (it.selectedYear == year) null else year) }
  }

  fun searchWayback() {
    val raw = _uiState.value.urlInput
    val normalized = FormatUtils.normalizeAndValidateWebUrl(raw)
    if (normalized == null) {
      _uiState.update {
        it.copy(validationError = "Enter a valid website URL (e.g. example.org or https://archive.org).")
      }
      return
    }

    _uiState.update {
      it.copy(
        normalizedUrl = normalized,
        validationError = null,
        isLoading = true,
        errorMessage = null,
        hasSearched = true,
        selectedYear = null
      )
    }

    viewModelScope.launch {
      val availRes = archiveRepository.checkWaybackAvailability(normalized)
      val cdxRes = archiveRepository.searchWaybackCdx(normalized)

      val avail = (availRes as? AppResult.Success)?.data
      val cdxList = (cdxRes as? AppResult.Success)?.data.orEmpty()
      val err = (cdxRes as? AppResult.Error)?.message ?: (availRes as? AppResult.Error)?.message

      _uiState.update {
        it.copy(
          isLoading = false,
          availability = avail,
          snapshots = cdxList,
          selectedYear = cdxList.firstOrNull()?.year,
          errorMessage = if (avail == null && cdxList.isEmpty()) err else null
        )
      }
    }
  }
}
