package com.example.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "favorites")
data class FavoriteEntity(
  @PrimaryKey val identifier: String,
  val title: String,
  val creator: String,
  val mediaType: String,
  val date: String,
  val primaryFormat: String,
  val thumbnailUrl: String,
  val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "collections")
data class CollectionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val description: String = "",
  val coverUrl: String? = null,
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "collection_items",
  primaryKeys = ["collectionId", "identifier"],
  foreignKeys = [
    ForeignKey(
      entity = CollectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["collectionId"],
      onDelete = ForeignKey.CASCADE
    )
  ],
  indices = [Index("collectionId"), Index("identifier")]
)
data class CollectionItemEntity(
  val collectionId: Long,
  val identifier: String,
  val title: String,
  val creator: String,
  val mediaType: String,
  val date: String,
  val primaryFormat: String,
  val thumbnailUrl: String,
  val sortOrder: Int = 0,
  val addedAt: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "bookmarks",
  indices = [Index("identifier")]
)
data class BookmarkEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val identifier: String,
  val itemTitle: String,
  val fileName: String,
  val positionLabel: String,
  val pageOrChapter: Int,
  val scrollOffset: Int,
  val note: String = "",
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "reading_progress",
  primaryKeys = ["identifier", "fileName"]
)
data class ReadingProgressEntity(
  val identifier: String,
  val itemTitle: String,
  val fileName: String,
  val format: String,
  val currentPageOrChapter: Int,
  val totalPagesOrChapters: Int,
  val scrollOffset: Int,
  val progressPercent: Float,
  val thumbnailUrl: String,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "listening_progress",
  primaryKeys = ["identifier", "fileName"]
)
data class ListeningProgressEntity(
  val identifier: String,
  val itemTitle: String,
  val fileName: String,
  val creator: String,
  val positionMs: Long,
  val durationMs: Long,
  val mediaKind: String, // "audio" or "video"
  val thumbnailUrl: String,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "viewed_history")
data class ViewedHistoryEntity(
  @PrimaryKey val identifier: String,
  val title: String,
  val creator: String,
  val mediaType: String,
  val date: String,
  val primaryFormat: String,
  val thumbnailUrl: String,
  val viewedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
  @PrimaryKey val query: String,
  val mediaTypeId: String = "all",
  val searchedAt: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "download_tasks",
  indices = [Index("identifier"), Index("state")]
)
data class DownloadTaskEntity(
  @PrimaryKey val id: String,
  val identifier: String,
  val itemTitle: String,
  val fileName: String,
  val format: String,
  val downloadUrl: String,
  val localFilePath: String,
  val safUri: String? = null,
  val thumbnailUrl: String,
  val totalBytes: Long = 0L,
  val downloadedBytes: Long = 0L,
  val speedBytesPerSec: Long = 0L,
  val etaSeconds: Long = 0L,
  val supportsRange: Boolean = true,
  val state: String, // DownloadState.id
  val errorMessage: String? = null,
  val workRequestId: String? = null,
  val etag: String? = null,
  val lastModified: String? = null,
  val expectedMd5: String? = null,
  val expectedSha1: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "collection_files",
  primaryKeys = ["collectionId", "identifier", "fileName"],
  foreignKeys = [
    ForeignKey(
      entity = CollectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["collectionId"],
      onDelete = ForeignKey.CASCADE
    )
  ],
  indices = [Index("collectionId"), Index("identifier")]
)
data class CollectionFileEntity(
  val collectionId: Long,
  val identifier: String,
  val itemTitle: String,
  val fileName: String,
  val displayTitle: String,
  val format: String,
  val sizeBytes: Long,
  val lengthSeconds: Double? = null,
  val thumbnailUrl: String,
  val addedAt: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "opened_files",
  primaryKeys = ["identifier", "fileName"],
  indices = [Index("identifier")]
)
data class OpenedFileEntity(
  val identifier: String,
  val fileName: String,
  val openedAt: Long = System.currentTimeMillis()
)
