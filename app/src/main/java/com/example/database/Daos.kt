package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
  @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
  fun observeAll(): Flow<List<FavoriteEntity>>

  @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
  suspend fun getAllSnapshot(): List<FavoriteEntity>

  @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE identifier = :identifier)")
  fun observeIsFavorite(identifier: String): Flow<Boolean>

  @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE identifier = :identifier)")
  suspend fun isFavorite(identifier: String): Boolean

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: FavoriteEntity)

  @Query("DELETE FROM favorites WHERE identifier = :identifier")
  suspend fun deleteByIdentifier(identifier: String)
}

@Dao
interface CollectionDao {
  @Query("SELECT * FROM collections ORDER BY createdAt DESC")
  fun observeCollections(): Flow<List<CollectionEntity>>

  @Query("SELECT * FROM collections ORDER BY createdAt DESC")
  suspend fun getCollectionsSnapshot(): List<CollectionEntity>

  @Query("SELECT * FROM collections WHERE id = :id")
  fun observeCollection(id: Long): Flow<CollectionEntity?>

  @Query("SELECT * FROM collections WHERE id = :id LIMIT 1")
  suspend fun getCollectionById(id: Long): CollectionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCollection(entity: CollectionEntity): Long

  @Update
  suspend fun updateCollection(entity: CollectionEntity)

  @Query("DELETE FROM collections WHERE id = :id")
  suspend fun deleteCollection(id: Long)

  @Query("SELECT * FROM collection_items WHERE collectionId = :collectionId ORDER BY sortOrder ASC, addedAt DESC")
  fun observeItemsInCollection(collectionId: Long): Flow<List<CollectionItemEntity>>

  @Query("SELECT * FROM collection_items ORDER BY sortOrder ASC")
  fun observeAllCollectionItems(): Flow<List<CollectionItemEntity>>

  @Query("SELECT * FROM collection_items ORDER BY sortOrder ASC")
  suspend fun getAllCollectionItemsSnapshot(): List<CollectionItemEntity>

  @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM collection_items WHERE collectionId = :collectionId")
  suspend fun getNextSortOrder(collectionId: Long): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCollectionItem(item: CollectionItemEntity)

  @Query("DELETE FROM collection_items WHERE collectionId = :collectionId AND identifier = :identifier")
  suspend fun removeItemFromCollection(collectionId: Long, identifier: String)

  @Query("UPDATE collection_items SET sortOrder = :sortOrder WHERE collectionId = :collectionId AND identifier = :identifier")
  suspend fun updateItemOrder(collectionId: Long, identifier: String, sortOrder: Int)

  @Query("SELECT * FROM collection_files WHERE collectionId = :collectionId ORDER BY addedAt DESC")
  fun observeFilesInCollection(collectionId: Long): Flow<List<CollectionFileEntity>>

  @Query("SELECT * FROM collection_files ORDER BY addedAt DESC")
  fun observeAllCollectionFiles(): Flow<List<CollectionFileEntity>>

  @Query("SELECT * FROM collection_files ORDER BY addedAt DESC")
  suspend fun getAllCollectionFilesSnapshot(): List<CollectionFileEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCollectionFile(file: CollectionFileEntity)

  @Query("DELETE FROM collection_files WHERE collectionId = :collectionId AND identifier = :identifier AND fileName = :fileName")
  suspend fun removeFileFromCollection(collectionId: Long, identifier: String, fileName: String)
}

@Dao
interface BookmarkDao {
  @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<BookmarkEntity>>

  @Query("SELECT * FROM bookmarks WHERE identifier = :identifier ORDER BY createdAt DESC")
  fun observeForItem(identifier: String): Flow<List<BookmarkEntity>>

  @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
  suspend fun getAllSnapshot(): List<BookmarkEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: BookmarkEntity): Long

  @Query("DELETE FROM bookmarks WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface ProgressDao {
  @Query("SELECT * FROM reading_progress ORDER BY updatedAt DESC")
  fun observeAllReading(): Flow<List<ReadingProgressEntity>>

  @Query("SELECT * FROM reading_progress ORDER BY updatedAt DESC")
  suspend fun getAllReadingSnapshot(): List<ReadingProgressEntity>

  @Query("SELECT * FROM reading_progress WHERE identifier = :identifier AND fileName = :fileName LIMIT 1")
  suspend fun getReadingProgress(identifier: String, fileName: String): ReadingProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertReading(entity: ReadingProgressEntity)

  @Query("SELECT * FROM listening_progress ORDER BY updatedAt DESC")
  fun observeAllListening(): Flow<List<ListeningProgressEntity>>

  @Query("SELECT * FROM listening_progress ORDER BY updatedAt DESC")
  suspend fun getAllListeningSnapshot(): List<ListeningProgressEntity>

  @Query("SELECT * FROM listening_progress WHERE identifier = :identifier AND fileName = :fileName LIMIT 1")
  suspend fun getListeningProgress(identifier: String, fileName: String): ListeningProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertListening(entity: ListeningProgressEntity)
}

@Dao
interface HistoryDao {
  @Query("SELECT * FROM viewed_history ORDER BY viewedAt DESC LIMIT 100")
  fun observeRecentlyViewed(): Flow<List<ViewedHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertViewed(entity: ViewedHistoryEntity)

  @Query("DELETE FROM viewed_history")
  suspend fun clearViewedHistory()

  @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 30")
  fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

  @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 30")
  suspend fun getSearchHistorySnapshot(): List<SearchHistoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSearch(entity: SearchHistoryEntity)

  @Query("DELETE FROM search_history WHERE query = :query")
  suspend fun deleteSearch(query: String)

  @Query("DELETE FROM search_history")
  suspend fun clearSearchHistory()

  @Query("SELECT * FROM opened_files WHERE identifier = :identifier ORDER BY openedAt DESC")
  fun observeOpenedFilesForItem(identifier: String): Flow<List<OpenedFileEntity>>

  @Query("SELECT * FROM opened_files ORDER BY openedAt DESC")
  suspend fun getAllOpenedFilesSnapshot(): List<OpenedFileEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertOpenedFile(entity: OpenedFileEntity)

  @Query("DELETE FROM opened_files WHERE identifier = :identifier AND fileName = :fileName")
  suspend fun deleteOpenedFile(identifier: String, fileName: String)

  @Query("DELETE FROM opened_files WHERE identifier = :identifier")
  suspend fun clearOpenedFilesForItem(identifier: String)
}

@Dao
interface DownloadDao {
  @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<DownloadTaskEntity>>

  @Query("SELECT * FROM download_tasks WHERE state = 'completed' ORDER BY updatedAt DESC")
  fun observeCompleted(): Flow<List<DownloadTaskEntity>>

  @Query("SELECT * FROM download_tasks WHERE state != 'completed' ORDER BY createdAt DESC")
  fun observeActive(): Flow<List<DownloadTaskEntity>>

  @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
  suspend fun getAllSnapshot(): List<DownloadTaskEntity>

  @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): DownloadTaskEntity?

  @Query("SELECT * FROM download_tasks WHERE identifier = :identifier AND fileName = :fileName LIMIT 1")
  suspend fun getByItemAndFile(identifier: String, fileName: String): DownloadTaskEntity?

  @Query("SELECT * FROM download_tasks WHERE state IN ('queued', 'downloading')")
  suspend fun getIncompleteTasks(): List<DownloadTaskEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: DownloadTaskEntity)

  @Query(
    """
    UPDATE download_tasks
    SET downloadedBytes = :downloadedBytes,
        totalBytes = CASE WHEN :totalBytes > 0 THEN :totalBytes ELSE totalBytes END,
        supportsRange = :supportsRange,
        speedBytesPerSec = :speedBytesPerSec,
        etaSeconds = :etaSeconds,
        updatedAt = :updatedAt
    WHERE id = :id
    """
  )
  suspend fun updateProgress(
    id: String,
    downloadedBytes: Long,
    totalBytes: Long,
    supportsRange: Boolean,
    speedBytesPerSec: Long,
    etaSeconds: Long,
    updatedAt: Long
  )

  @Query(
    """
    UPDATE download_tasks
    SET etag = :etag,
        lastModified = :lastModified,
        totalBytes = CASE WHEN :totalBytes > 0 THEN :totalBytes ELSE totalBytes END,
        supportsRange = :supportsRange,
        updatedAt = :updatedAt
    WHERE id = :id
    """
  )
  suspend fun updateValidators(
    id: String,
    etag: String?,
    lastModified: String?,
    totalBytes: Long,
    supportsRange: Boolean,
    updatedAt: Long
  )

  @Query(
    """
    UPDATE download_tasks
    SET expectedMd5 = COALESCE(:md5, expectedMd5),
        expectedSha1 = COALESCE(:sha1, expectedSha1)
    WHERE id = :id
    """
  )
  suspend fun updateExpectedChecksums(id: String, md5: String?, sha1: String?)

  @Query("DELETE FROM download_tasks WHERE id = :id")
  suspend fun deleteById(id: String)
}
