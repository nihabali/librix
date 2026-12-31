package com.example.repository

import com.example.core.AppResult
import com.example.core.FormatUtils
import com.example.database.BookmarkDao
import com.example.database.BookmarkEntity
import com.example.database.CollectionDao
import com.example.database.CollectionEntity
import com.example.database.CollectionFileEntity
import com.example.database.CollectionItemEntity
import com.example.database.DownloadDao
import com.example.database.DownloadTaskEntity
import com.example.database.FavoriteDao
import com.example.database.FavoriteEntity
import com.example.database.HistoryDao
import com.example.database.ListeningProgressEntity
import com.example.database.OpenedFileEntity
import com.example.database.ProgressDao
import com.example.database.ReadingProgressEntity
import com.example.database.SearchHistoryEntity
import com.example.database.ViewedHistoryEntity
import com.example.domain.model.ArchiveFile
import com.example.domain.model.ArchiveItem
import com.example.domain.model.CollectionSummary
import com.example.settings.SettingsDataStore
import com.example.sync.ArchiveVaultSyncManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class LibraryRepository(
  private val favoriteDao: FavoriteDao,
  private val collectionDao: CollectionDao,
  private val bookmarkDao: BookmarkDao,
  private val progressDao: ProgressDao,
  private val historyDao: HistoryDao,
  private val downloadDao: DownloadDao,
  private val archiveRepository: ArchiveRepository,
  private val settingsDataStore: SettingsDataStore,
  private val vaultSyncManager: ArchiveVaultSyncManager? = null,
  private val onSyncableDataChanged: (() -> Unit)? = null
) {

  val favorites: Flow<List<FavoriteEntity>> = favoriteDao.observeAll()
  val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
  val readingProgress: Flow<List<ReadingProgressEntity>> = progressDao.observeAllReading()
  val listeningProgress: Flow<List<ListeningProgressEntity>> = progressDao.observeAllListening()
  val recentlyViewed: Flow<List<ViewedHistoryEntity>> = historyDao.observeRecentlyViewed()
  val searchHistory: Flow<List<SearchHistoryEntity>> = historyDao.observeSearchHistory()
  val allDownloads: Flow<List<DownloadTaskEntity>> = downloadDao.observeAll()
  val activeDownloads: Flow<List<DownloadTaskEntity>> = downloadDao.observeActive()
  val completedDownloads: Flow<List<DownloadTaskEntity>> = downloadDao.observeCompleted()

  val collections: Flow<List<CollectionSummary>> = combine(
    collectionDao.observeCollections(),
    collectionDao.observeAllCollectionItems(),
    collectionDao.observeAllCollectionFiles()
  ) { cols, items, files ->
    val groupedItems = items.groupBy { it.collectionId }
    val groupedFiles = files.groupBy { it.collectionId }
    cols.map { c ->
      val itemList = groupedItems[c.id].orEmpty()
      val fileList = groupedFiles[c.id].orEmpty()
      CollectionSummary(
        id = c.id,
        name = c.name,
        description = c.description,
        coverUrl = c.coverUrl ?: itemList.firstOrNull()?.thumbnailUrl ?: fileList.firstOrNull()?.thumbnailUrl,
        itemCount = itemList.size + fileList.size,
        createdAt = c.createdAt
      )
    }
  }

  fun observeIsFavorite(identifier: String): Flow<Boolean> =
    favoriteDao.observeIsFavorite(identifier)

  fun observeBookmarksForItem(identifier: String): Flow<List<BookmarkEntity>> =
    bookmarkDao.observeForItem(identifier)

  fun observeCollection(id: Long): Flow<CollectionEntity?> =
    collectionDao.observeCollection(id)

  fun observeCollectionItems(collectionId: Long): Flow<List<CollectionItemEntity>> =
    collectionDao.observeItemsInCollection(collectionId)

  fun observeCollectionFiles(collectionId: Long): Flow<List<CollectionFileEntity>> =
    collectionDao.observeFilesInCollection(collectionId)

  fun observeOpenedFilesForItem(identifier: String): Flow<List<OpenedFileEntity>> =
    historyDao.observeOpenedFilesForItem(identifier)

  suspend fun toggleFavorite(item: ArchiveItem): Boolean {
    val exists = favoriteDao.isFavorite(item.identifier)
    if (exists) {
      favoriteDao.deleteByIdentifier(item.identifier)
      vaultSyncManager?.markFavoriteDeleted(item.identifier)
      onSyncableDataChanged?.invoke()
      return false
    } else {
      favoriteDao.upsert(
        FavoriteEntity(
          identifier = item.identifier,
          title = item.title,
          creator = item.creator,
          mediaType = item.mediaType,
          date = item.date,
          primaryFormat = item.primaryFormat,
          thumbnailUrl = item.thumbnailUrl
        )
      )
      vaultSyncManager?.clearFavoriteDeleted(item.identifier)
      onSyncableDataChanged?.invoke()
      return true
    }
  }

  suspend fun createCollection(name: String, description: String = "", coverUrl: String? = null): Long {
    val cleanName = name.trim().ifBlank { "Untitled Collection" }
    val id = collectionDao.insertCollection(
      CollectionEntity(name = cleanName, description = description.trim(), coverUrl = coverUrl)
    )
    vaultSyncManager?.clearCollectionDeleted(cleanName)
    onSyncableDataChanged?.invoke()
    return id
  }

  suspend fun updateCollection(entity: CollectionEntity) {
    val cleanName = entity.name.trim()
    val previous = collectionDao.getCollectionById(entity.id)
    collectionDao.updateCollection(entity.copy(name = cleanName))
    if (previous != null && !previous.name.equals(cleanName, ignoreCase = true)) {
      vaultSyncManager?.markCollectionDeleted(previous.name)
    }
    vaultSyncManager?.clearCollectionDeleted(cleanName)
    onSyncableDataChanged?.invoke()
  }

  suspend fun deleteCollection(id: Long) {
    val existing = collectionDao.getCollectionById(id)
    collectionDao.deleteCollection(id)
    if (existing != null) {
      vaultSyncManager?.markCollectionDeleted(existing.name)
    }
    onSyncableDataChanged?.invoke()
  }

  suspend fun addItemToCollection(collectionId: Long, item: ArchiveItem) {
    val nextOrder = collectionDao.getNextSortOrder(collectionId)
    collectionDao.upsertCollectionItem(
      CollectionItemEntity(
        collectionId = collectionId,
        identifier = item.identifier,
        title = item.title,
        creator = item.creator,
        mediaType = item.mediaType,
        date = item.date,
        primaryFormat = item.primaryFormat,
        thumbnailUrl = item.thumbnailUrl,
        sortOrder = nextOrder
      )
    )
    collectionDao.getCollectionById(collectionId)?.let { col ->
      vaultSyncManager?.clearCollectionItemDeleted(col.name, item.identifier)
    }
    onSyncableDataChanged?.invoke()
  }

  suspend fun removeItemFromCollection(collectionId: Long, identifier: String) {
    val col = collectionDao.getCollectionById(collectionId)
    collectionDao.removeItemFromCollection(collectionId, identifier)
    if (col != null) {
      vaultSyncManager?.markCollectionItemDeleted(col.name, identifier)
    }
    onSyncableDataChanged?.invoke()
  }

  suspend fun moveCollectionItem(collectionId: Long, orderedIdentifiers: List<String>) {
    orderedIdentifiers.forEachIndexed { idx, id ->
      collectionDao.updateItemOrder(collectionId, id, idx)
    }
    onSyncableDataChanged?.invoke()
  }

  suspend fun addFileToCollection(
    collectionId: Long,
    identifier: String,
    itemTitle: String,
    file: ArchiveFile,
    thumbnailUrl: String
  ) {
    collectionDao.upsertCollectionFile(
      CollectionFileEntity(
        collectionId = collectionId,
        identifier = identifier,
        itemTitle = itemTitle,
        fileName = file.name,
        displayTitle = file.title?.takeIf { it.isNotBlank() } ?: file.name.substringAfterLast('/'),
        format = file.format,
        sizeBytes = file.sizeBytes,
        lengthSeconds = file.lengthSeconds,
        thumbnailUrl = thumbnailUrl
      )
    )
    collectionDao.getCollectionById(collectionId)?.let { col ->
      vaultSyncManager?.clearCollectionFileDeleted(col.name, identifier, file.name)
    }
    onSyncableDataChanged?.invoke()
  }

  suspend fun removeFileFromCollection(collectionId: Long, identifier: String, fileName: String) {
    val col = collectionDao.getCollectionById(collectionId)
    collectionDao.removeFileFromCollection(collectionId, identifier, fileName)
    if (col != null) {
      vaultSyncManager?.markCollectionFileDeleted(col.name, identifier, fileName)
    }
    onSyncableDataChanged?.invoke()
  }

  suspend fun markFileOpened(identifier: String, fileName: String) {
    historyDao.upsertOpenedFile(
      OpenedFileEntity(
        identifier = identifier,
        fileName = fileName,
        openedAt = System.currentTimeMillis()
      )
    )
  }

  suspend fun markFileUnopened(identifier: String, fileName: String) {
    historyDao.deleteOpenedFile(identifier, fileName)
  }

  suspend fun clearOpenedFilesForItem(identifier: String) {
    historyDao.clearOpenedFilesForItem(identifier)
  }

  suspend fun addBookmark(
    identifier: String,
    itemTitle: String,
    fileName: String,
    positionLabel: String,
    pageOrChapter: Int,
    scrollOffset: Int = 0,
    note: String = ""
  ) {
    bookmarkDao.insert(
      BookmarkEntity(
        identifier = identifier,
        itemTitle = itemTitle,
        fileName = fileName,
        positionLabel = positionLabel,
        pageOrChapter = pageOrChapter,
        scrollOffset = scrollOffset,
        note = note
      )
    )
  }

  suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

  suspend fun saveReadingProgress(entity: ReadingProgressEntity) =
    progressDao.upsertReading(entity)

  suspend fun getReadingProgress(identifier: String, fileName: String): ReadingProgressEntity? =
    progressDao.getReadingProgress(identifier, fileName)

  suspend fun saveListeningProgress(entity: ListeningProgressEntity) =
    progressDao.upsertListening(entity)

  suspend fun getListeningProgress(identifier: String, fileName: String): ListeningProgressEntity? =
    progressDao.getListeningProgress(identifier, fileName)

  suspend fun recordViewed(item: ArchiveItem) {
    historyDao.upsertViewed(
      ViewedHistoryEntity(
        identifier = item.identifier,
        title = item.title,
        creator = item.creator,
        mediaType = item.mediaType,
        date = item.date,
        primaryFormat = item.primaryFormat,
        thumbnailUrl = item.thumbnailUrl,
        viewedAt = System.currentTimeMillis()
      )
    )
  }

  suspend fun clearViewedHistory() = historyDao.clearViewedHistory()

  suspend fun recordSearch(query: String, mediaTypeId: String) {
    val clean = query.trim()
    if (clean.isBlank()) return
    historyDao.upsertSearch(SearchHistoryEntity(query = clean, mediaTypeId = mediaTypeId))
  }

  suspend fun deleteSearchHistoryItem(query: String) = historyDao.deleteSearch(query)
  suspend fun clearSearchHistory() = historyDao.clearSearchHistory()

  /**
   * Explicit, user-initiated Sync Profile action triggered from the signed-in Profile screen.
   * Performs two-way sync of supported Internet Archive account favorites:
   * - Pulls remote IA favorites into local Favorites.
   * - Pushes locally-created favorites and local collection items up to IA favorites (if not yet there).
   * Note: Archive.org does not offer a public API for private named folders; those stay safe in local DB & Backup/Restore.
   */
  suspend fun syncSupportedAccountFavorites(): AppResult<Pair<Int, Int>> {
    return when (val result = archiveRepository.fetchAccountFavorites()) {
      is AppResult.Success -> {
        val remoteIds = result.data.map { it.identifier }.toSet()
        var pulled = 0
        result.data.forEach { item ->
          if (!favoriteDao.isFavorite(item.identifier)) {
            favoriteDao.upsert(
              FavoriteEntity(
                identifier = item.identifier,
                title = item.title,
                creator = item.creator,
                mediaType = item.mediaType,
                date = item.date,
                primaryFormat = item.primaryFormat,
                thumbnailUrl = FormatUtils.thumbnailUrlFor(item.identifier)
              )
            )
            pulled++
          }
        }

        // Collect all unique local favorite + local collection identifiers missing on Archive.org
        val localFavIds = favoriteDao.getAllSnapshot().map { it.identifier }
        val localColItemIds = collectionDao.getAllCollectionItemsSnapshot().map { it.identifier }
        val toPush = (localFavIds + localColItemIds)
          .distinct()
          .filter { it.isNotBlank() && it !in remoteIds }
          .take(30) // courteous rate cap per sync tap

        var pushed = 0
        toPush.forEach { id ->
          if (archiveRepository.pushFavoriteToAccount(id)) {
            pushed++
          }
        }
        settingsDataStore.setLastSyncTimestamp(System.currentTimeMillis())
        AppResult.Success(pulled to pushed)
      }
      is AppResult.Error -> result
      is AppResult.Loading -> AppResult.Loading
    }
  }
}
