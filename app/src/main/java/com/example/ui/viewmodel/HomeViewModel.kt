package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppResult
import com.example.domain.model.ArchiveItem
import com.example.domain.model.CollectionSummary
import com.example.domain.model.MediaTypeFilter
import com.example.domain.model.ViewMode
import com.example.repository.ArchiveRepository
import com.example.repository.HomeFeedData
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
  val selectedCategory: MediaTypeFilter = MediaTypeFilter.ALL,
  val feedState: AppResult<HomeFeedData> = AppResult.Loading,
  val isRefreshing: Boolean = false
)

class HomeViewModel(
  private val archiveRepository: ArchiveRepository,
  private val libraryRepository: LibraryRepository,
  private val settingsDataStore: SettingsDataStore
) : ViewModel() {

  private val _uiState = MutableStateFlow(HomeUiState())
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  val favoriteIds: StateFlow<Set<String>> = libraryRepository.favorites
    .map { list -> list.map { it.identifier }.toSet() }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

  val collections: StateFlow<List<CollectionSummary>> = libraryRepository.collections
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  init {
    loadFeed(MediaTypeFilter.ALL, forceRefresh = false)
  }

  fun selectCategory(category: MediaTypeFilter) {
    if (_uiState.value.selectedCategory == category && _uiState.value.feedState is AppResult.Success) return
    _uiState.update { it.copy(selectedCategory = category, feedState = AppResult.Loading) }
    loadFeed(category, forceRefresh = false)
  }

  fun refresh() {
    _uiState.update { it.copy(isRefreshing = true) }
    loadFeed(_uiState.value.selectedCategory, forceRefresh = true)
  }

  fun setViewMode(mode: ViewMode) {
    viewModelScope.launch {
      settingsDataStore.setViewMode(mode)
    }
  }

  fun toggleFavorite(item: ArchiveItem) {
    viewModelScope.launch {
      libraryRepository.toggleFavorite(item)
    }
  }

  fun addToCollection(collectionId: Long, item: ArchiveItem) {
    viewModelScope.launch {
      libraryRepository.addItemToCollection(collectionId, item)
    }
  }

  fun createCollectionAndAdd(name: String, description: String, item: ArchiveItem) {
    viewModelScope.launch {
      val id = libraryRepository.createCollection(name, description, item.thumbnailUrl)
      libraryRepository.addItemToCollection(id, item)
    }
  }

  private fun loadFeed(category: MediaTypeFilter, forceRefresh: Boolean) {
    viewModelScope.launch {
      if (_uiState.value.feedState !is AppResult.Success && !forceRefresh) {
        _uiState.update { it.copy(feedState = AppResult.Loading) }
      }
      val result = archiveRepository.fetchHomeFeed(category, forceRefresh = forceRefresh)
      _uiState.update { it.copy(feedState = result, isRefreshing = false) }
    }
  }
}
