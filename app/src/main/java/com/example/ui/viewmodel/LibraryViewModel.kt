package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.database.BookmarkEntity
import com.example.database.CollectionEntity
import com.example.database.CollectionFileEntity
import com.example.database.CollectionItemEntity
import com.example.database.DownloadTaskEntity
import com.example.database.FavoriteEntity
import com.example.database.ListeningProgressEntity
import com.example.database.ReadingProgressEntity
import com.example.database.ViewedHistoryEntity
import com.example.domain.model.CollectionSummary
import com.example.download.DownloadManagerController
import com.example.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
  private val libraryRepository: LibraryRepository,
  private val downloadManager: DownloadManagerController
) : ViewModel() {

  val favorites: StateFlow<List<FavoriteEntity>> = libraryRepository.favorites
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val collections: StateFlow<List<CollectionSummary>> = libraryRepository.collections
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val bookmarks: StateFlow<List<BookmarkEntity>> = libraryRepository.bookmarks
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val readingProgress: StateFlow<List<ReadingProgressEntity>> = libraryRepository.readingProgress
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val listeningProgress: StateFlow<List<ListeningProgressEntity>> = libraryRepository.listeningProgress
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentlyViewed: StateFlow<List<ViewedHistoryEntity>> = libraryRepository.recentlyViewed
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val activeDownloads: StateFlow<List<DownloadTaskEntity>> = libraryRepository.activeDownloads
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val allDownloads: StateFlow<List<DownloadTaskEntity>> = libraryRepository.allDownloads
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val completedDownloads: StateFlow<List<DownloadTaskEntity>> = libraryRepository.completedDownloads
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  fun observeCollection(id: Long): Flow<CollectionEntity?> = libraryRepository.observeCollection(id)
  fun observeCollectionItems(id: Long): Flow<List<CollectionItemEntity>> = libraryRepository.observeCollectionItems(id)
  fun observeCollectionFiles(id: Long): Flow<List<CollectionFileEntity>> = libraryRepository.observeCollectionFiles(id)

  fun createCollection(name: String, description: String) {
    viewModelScope.launch { libraryRepository.createCollection(name, description) }
  }

  fun renameCollection(entity: CollectionEntity, newName: String, newDesc: String) {
    viewModelScope.launch {
      libraryRepository.updateCollection(
        entity.copy(name = newName, description = newDesc)
      )
    }
  }

  fun deleteCollection(id: Long) {
    viewModelScope.launch { libraryRepository.deleteCollection(id) }
  }

  fun removeFromCollection(collectionId: Long, identifier: String) {
    viewModelScope.launch { libraryRepository.removeItemFromCollection(collectionId, identifier) }
  }

  fun removeFileFromCollection(collectionId: Long, identifier: String, fileName: String) {
    viewModelScope.launch { libraryRepository.removeFileFromCollection(collectionId, identifier, fileName) }
  }

  fun reorderCollectionItems(collectionId: Long, orderedIdentifiers: List<String>) {
    viewModelScope.launch { libraryRepository.moveCollectionItem(collectionId, orderedIdentifiers) }
  }

  fun removeFavorite(identifier: String) {
    viewModelScope.launch {
      val fav = favorites.value.firstOrNull { it.identifier == identifier } ?: return@launch
      libraryRepository.toggleFavorite(
        com.example.domain.model.ArchiveItem(
          identifier = fav.identifier,
          title = fav.title,
          creator = fav.creator,
          mediaType = fav.mediaType,
          date = fav.date,
          description = "",
          downloads = 0L,
          primaryFormat = fav.primaryFormat,
          collection = emptyList(),
          subjects = emptyList(),
          language = "",
          thumbnailUrl = fav.thumbnailUrl
        )
      )
    }
  }

  fun deleteBookmark(id: Long) {
    viewModelScope.launch { libraryRepository.deleteBookmark(id) }
  }

  fun clearViewedHistory() {
    viewModelScope.launch { libraryRepository.clearViewedHistory() }
  }

  fun pauseDownload(id: String) = viewModelScope.launch { downloadManager.pauseDownload(id) }
  fun resumeDownload(id: String) = viewModelScope.launch { downloadManager.resumeDownload(id) }
  fun cancelDownload(id: String) = viewModelScope.launch { downloadManager.cancelDownload(id) }
  fun retryDownload(id: String) = viewModelScope.launch { downloadManager.retryDownload(id) }
  fun deleteDownload(id: String) = viewModelScope.launch { downloadManager.deleteDownload(id) }
  fun pauseAllDownloads() = viewModelScope.launch { downloadManager.pauseAllActive(activeDownloads.value) }
  fun resumeAllDownloads() = viewModelScope.launch { downloadManager.resumeAllPaused(activeDownloads.value) }
  fun retryAllFailedDownloads() = viewModelScope.launch { downloadManager.retryAllFailed(activeDownloads.value) }
  fun openDownloadExternally(task: DownloadTaskEntity) = downloadManager.openExternalFile(task)
  fun shareDownloadFile(task: DownloadTaskEntity) = downloadManager.shareDownloadFile(task)
}
