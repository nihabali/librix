package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.authentication.ArchiveAuthManager
import com.example.core.AppResult
import com.example.database.DownloadTaskEntity
import com.example.domain.model.ArchiveFile
import com.example.domain.model.ArchiveItem
import com.example.domain.model.CollectionSummary
import com.example.domain.model.ItemMetadata
import com.example.download.DownloadManagerController
import com.example.repository.ArchiveRepository
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ItemDetailsViewModel(
  private val identifier: String,
  private val archiveRepository: ArchiveRepository,
  private val libraryRepository: LibraryRepository,
  private val downloadManager: DownloadManagerController,
  private val authManager: ArchiveAuthManager? = null,
  private val settingsDataStore: SettingsDataStore? = null
) : ViewModel() {

  private val _metadataState = MutableStateFlow<AppResult<ItemMetadata>>(AppResult.Loading)
  val metadataState: StateFlow<AppResult<ItemMetadata>> = _metadataState.asStateFlow()

  val isFavorite: StateFlow<Boolean> = libraryRepository.observeIsFavorite(identifier)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  val collections: StateFlow<List<CollectionSummary>> = libraryRepository.collections
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val isSignedIn: StateFlow<Boolean> = (authManager?.account?.map { it.isSignedIn }
    ?: MutableStateFlow(false))
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), authManager?.account?.value?.isSignedIn == true)

  val itemDownloads: StateFlow<Map<String, DownloadTaskEntity>> = libraryRepository.allDownloads
    .map { list -> list.filter { it.identifier == identifier }.associateBy { it.fileName } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

  init {
    loadMetadata()
  }

  fun loadMetadata() {
    _metadataState.value = AppResult.Loading
    viewModelScope.launch {
      val result = archiveRepository.getItemMetadata(identifier)
      _metadataState.value = result
      if (result is AppResult.Success && settingsDataStore?.getCurrent()?.saveViewingHistory != false) {
        val m = result.data
        libraryRepository.recordViewed(
          ArchiveItem(
            identifier = m.identifier,
            title = m.title,
            creator = m.creator,
            mediaType = m.mediaType,
            date = m.publicationDate,
            description = m.description,
            downloads = m.downloads ?: 0L,
            primaryFormat = m.files.firstOrNull()?.format ?: m.mediaType,
            collection = m.collections,
            subjects = m.subjects,
            language = m.language,
            thumbnailUrl = m.thumbnailUrl,
            isRestricted = m.isRestricted
          )
        )
      }
    }
  }

  fun toggleFavorite() {
    val meta = (_metadataState.value as? AppResult.Success)?.data ?: return
    viewModelScope.launch {
      libraryRepository.toggleFavorite(meta.toArchiveItem())
    }
  }

  fun addToCollection(collectionId: Long) {
    val meta = (_metadataState.value as? AppResult.Success)?.data ?: return
    viewModelScope.launch {
      libraryRepository.addItemToCollection(collectionId, meta.toArchiveItem())
    }
  }

  fun createCollectionAndAdd(name: String, description: String) {
    val meta = (_metadataState.value as? AppResult.Success)?.data ?: return
    viewModelScope.launch {
      val id = libraryRepository.createCollection(name, description, meta.thumbnailUrl)
      libraryRepository.addItemToCollection(id, meta.toArchiveItem())
    }
  }

  fun startDownload(file: ArchiveFile) {
    val meta = (_metadataState.value as? AppResult.Success)?.data ?: return
    if (meta.isDark) return
    if ((meta.isRestricted || file.isPrivate) && !isSignedIn.value) return
    viewModelScope.launch {
      downloadManager.enqueueDownload(
        identifier = meta.identifier,
        itemTitle = meta.title,
        file = file,
        thumbnailUrl = meta.thumbnailUrl
      )
    }
  }

  private fun ItemMetadata.toArchiveItem(): ArchiveItem = ArchiveItem(
    identifier = identifier,
    title = title,
    creator = creator,
    mediaType = mediaType,
    date = publicationDate,
    description = description,
    downloads = downloads ?: 0L,
    primaryFormat = files.firstOrNull()?.format ?: mediaType,
    collection = collections,
    subjects = subjects,
    language = language,
    thumbnailUrl = thumbnailUrl,
    isRestricted = isRestricted
  )
}
