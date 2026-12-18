package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    FavoriteEntity::class,
    CollectionEntity::class,
    CollectionItemEntity::class,
    BookmarkEntity::class,
    ReadingProgressEntity::class,
    ListeningProgressEntity::class,
    ViewedHistoryEntity::class,
    SearchHistoryEntity::class,
    DownloadTaskEntity::class
  ],
  version = 1,
  exportSchema = false
)
abstract class LibrixDatabase : RoomDatabase() {
  abstract fun favoriteDao(): FavoriteDao
  abstract fun collectionDao(): CollectionDao
  abstract fun bookmarkDao(): BookmarkDao
  abstract fun progressDao(): ProgressDao
  abstract fun historyDao(): HistoryDao
  abstract fun downloadDao(): DownloadDao

  companion object {
    @Volatile
    private var INSTANCE: LibrixDatabase? = null

    fun getInstance(context: Context): LibrixDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          LibrixDatabase::class.java,
          "librix_library.db"
        ).build().also { INSTANCE = it }
      }
    }
  }
}
