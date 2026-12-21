package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppResult
import com.example.database.SearchHistoryEntity
import com.example.domain.model.ArchiveItem
import com.example.domain.model.MediaTypeFilter
import com.example.domain.model.SearchFieldScope
import com.example.domain.model.SearchFilter
import com.example.domain.model.SortOption
import com.example.domain.model.ViewMode
import com.example.repository.ArchiveRepository
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
  val filter: SearchFilter = SearchFilter(),
  val suggestions: List<String> = emptyList(),
  val results: List<ArchiveItem> = emptyList(),
  val totalFound: Int = 0,
  val currentPage: Int = 1,
  val hasSearched: Boolean = false,
  val isLoading: Boolean = false,
  val isLoadingMore: Boolean = false,
  val errorMessage: String? = null,
  val canLoadMore: Boolean = false
)

class SearchViewModel(
  private val archiveRepository: ArchiveRepository,
  private val libraryRepository: LibraryRepository,
  private val settingsDataStore: SettingsDataStore
) : ViewModel() {

  private val _uiState = MutableStateFlow(SearchUiState())
  val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

  val searchHistory: StateFlow<List<SearchHistoryEntity>> = libraryRepository.searchHistory
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private var suggestionJob: Job? = null
  private var searchJob: Job? = null
  private var loadMoreJob: Job? = null

  init {
    viewModelScope.launch {
      val prefs = settingsDataStore.getCurrent()
      _uiState.update { state ->
        if (!state.hasSearched && state.filter.query.isBlank()) {
          state.copy(
            filter = state.filter.copy(
              scope = prefs.searchDefaultScope,
              publicOnly = prefs.searchDefaultPublicOnly
            )
          )
        } else {
          state
        }
      }
    }
  }

  fun onQueryChange(newQuery: String) {
    _uiState.update { it.copy(filter = it.filter.copy(query = newQuery)) }
    suggestionJob?.cancel()
    if (newQuery.trim().length < 2) {
      _uiState.update { it.copy(suggestions = emptyList()) }
      return
    }
    suggestionJob = viewModelScope.launch {
      delay(300L)
      val list = archiveRepository.fetchSuggestions(newQuery)
      _uiState.update { it.copy(suggestions = list) }
    }
  }

  fun updateFilter(transform: (SearchFilter) -> SearchFilter, executeNow: Boolean = false) {
    _uiState.update { it.copy(filter = transform(it.filter)) }
    if (executeNow && (_uiState.value.hasSearched || _uiState.value.filter.query.isNotBlank())) {
      executeSearch()
    }
  }

  fun setScope(scope: SearchFieldScope) = updateFilter({ it.copy(scope = scope) }, executeNow = true)
  fun setMediaType(type: MediaTypeFilter) = updateFilter({ it.copy(mediaType = type) }, executeNow = true)
  fun setSort(sort: SortOption) = updateFilter({ it.copy(sort = sort) }, executeNow = true)

  fun setSearchViewMode(mode: ViewMode) {
    viewModelScope.launch { settingsDataStore.setSearchViewMode(mode) }
  }

  fun executeSearch(overrideQuery: String? = null) {
    val activeFilter = if (overrideQuery != null) {
      _uiState.value.filter.copy(query = overrideQuery)
    } else {
      _uiState.value.filter
    }

    suggestionJob?.cancel()
    searchJob?.cancel()
    loadMoreJob?.cancel()
    _uiState.update {
      it.copy(
        filter = activeFilter,
        suggestions = emptyList(),
        isLoading = true,
        isLoadingMore = false,
        errorMessage = null,
        hasSearched = true,
        currentPage = 1
      )
    }

    searchJob = viewModelScope.launch {
      if (activeFilter.query.isNotBlank() && settingsDataStore.getCurrent().saveSearchHistory) {
        libraryRepository.recordSearch(activeFilter.query, activeFilter.mediaType.id)
      }
      val res = archiveRepository.search(activeFilter, page = 1, rows = 24)
      if (!isActive) return@launch
      when (res) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(
              results = res.data.items,
              totalFound = res.data.numFound,
              isLoading = false,
              canLoadMore = res.data.items.isNotEmpty() && res.data.items.size < res.data.numFound
            )
          }
        }
        is AppResult.Error -> {
          _uiState.update {
            it.copy(isLoading = false, errorMessage = res.message)
          }
        }
        is AppResult.Loading -> Unit
      }
    }
  }

  fun loadMore() {
    val state = _uiState.value
    if (state.isLoading || state.isLoadingMore || !state.canLoadMore) return
    val nextPage = state.currentPage + 1
    _uiState.update { it.copy(isLoadingMore = true) }

    loadMoreJob?.cancel()
    loadMoreJob = viewModelScope.launch {
      val res = archiveRepository.search(state.filter, page = nextPage, rows = 24)
      if (!isActive) return@launch
      when (res) {
        is AppResult.Success -> {
          val combined = (state.results + res.data.items).distinctBy { it.identifier }
          _uiState.update {
            it.copy(
              results = combined,
              currentPage = nextPage,
              isLoadingMore = false,
              canLoadMore = res.data.items.isNotEmpty() && combined.size < res.data.numFound
            )
          }
        }
        is AppResult.Error -> _uiState.update {
          it.copy(isLoadingMore = false, errorMessage = res.message)
        }
        is AppResult.Loading -> Unit
      }
    }
  }

  fun deleteHistoryQuery(query: String) {
    viewModelScope.launch { libraryRepository.deleteSearchHistoryItem(query) }
  }

  fun clearHistory() {
    viewModelScope.launch { libraryRepository.clearSearchHistory() }
  }

  fun clearFilters() {
    loadMoreJob?.cancel()
    viewModelScope.launch {
      val prefs = settingsDataStore.getCurrent()
      _uiState.update {
        it.copy(
          isLoadingMore = false,
          filter = SearchFilter(
            query = it.filter.query,
            scope = prefs.searchDefaultScope,
            publicOnly = prefs.searchDefaultPublicOnly
          )
        )
      }
    }
  }
}
