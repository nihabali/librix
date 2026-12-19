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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
  val isRefreshing: Boolean = false,
  val isLoadingSecondary: Boolean = false,
  val topCollections: List<ArchiveItem> = emptyList(),
  val topCollectionsPage: Int = 0,
  val isLoadingMoreCollections: Boolean = false,
  val canLoadMoreCollections: Boolean = true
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

  private var feedJob: Job? = null
  private var topColJob: Job? = null

  init {
    loadFeed(MediaTypeFilter.ALL, forceRefresh = false)
    loadMoreTopCollections(forceRefresh = false)
  }

  fun selectCategory(category: MediaTypeFilter) {
    if (_uiState.value.selectedCategory == category && _uiState.value.feedState is AppResult.Success) return
    _uiState.update { it.copy(selectedCategory = category, feedState = AppResult.Loading) }
    loadFeed(category, forceRefresh = false)
  }

  fun refresh() {
    _uiState.update {
      it.copy(
        isRefreshing = true,
        topCollections = emptyList(),
        topCollectionsPage = 0,
        canLoadMoreCollections = true
      )
    }
    loadFeed(_uiState.value.selectedCategory, forceRefresh = true)
    loadMoreTopCollections(forceRefresh = true)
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

  fun loadMoreTopCollections(forceRefresh: Boolean = false) {
    val snap = _uiState.value
    if (!forceRefresh && (snap.isLoadingMoreCollections || !snap.canLoadMoreCollections)) return
    val nextPage = if (forceRefresh) 1 else snap.topCollectionsPage + 1

    topColJob?.cancel()
    _uiState.update { it.copy(isLoadingMoreCollections = true) }
    topColJob = viewModelScope.launch {
      when (val res = archiveRepository.fetchTopCollections(page = nextPage, rows = 12, bypassCache = forceRefresh)) {
        is AppResult.Success -> {
          _uiState.update { cur ->
            val base = if (forceRefresh) emptyList() else cur.topCollections
            val merged = (base + res.data.items).distinctBy { it.identifier }
            cur.copy(
              topCollections = merged,
              topCollectionsPage = nextPage,
              isLoadingMoreCollections = false,
              canLoadMoreCollections = res.data.items.isNotEmpty() && merged.size < res.data.numFound
            )
          }
        }
        is AppResult.Error -> {
          _uiState.update { it.copy(isLoadingMoreCollections = false) }
        }
        is AppResult.Loading -> Unit
      }
    }
  }

  private fun loadFeed(category: MediaTypeFilter, forceRefresh: Boolean) {
    feedJob?.cancel()
    feedJob = viewModelScope.launch {
      if (_uiState.value.feedState !is AppResult.Success && !forceRefresh) {
        _uiState.update { it.copy(feedState = AppResult.Loading) }
      }
      // Step 1: fast above-the-fold sections (3 parallel requests)
      val essential = archiveRepository.fetchHomeEssentialFeed(category, forceRefresh = forceRefresh)
      _uiState.update {
        it.copy(
          feedState = essential,
          isRefreshing = false,
          isLoadingSecondary = essential is AppResult.Success
        )
      }

      // Step 2: yield briefly for first frame smoothness, then stream in secondary carousels
      if (essential is AppResult.Success) {
        delay(120L)
        val secondary = archiveRepository.fetchHomeSecondaryFeed(category, forceRefresh = forceRefresh)
        _uiState.update { cur ->
          if (cur.selectedCategory != category) return@update cur
          val currentFeed = cur.feedState
          if (currentFeed is AppResult.Success) {
            cur.copy(
              feedState = AppResult.Success(
                currentFeed.data.copy(
                  popularBooks = secondary.popularBooks,
                  popularAudio = secondary.popularAudio,
                  popularMovies = secondary.popularMovies,
                  softwareAndGames = secondary.softwareAndGames,
                  historicalImages = secondary.historicalImages
                )
              ),
              isLoadingSecondary = false
            )
          } else {
            cur.copy(isLoadingSecondary = false)
          }
        }
      }
    }
  }
}
