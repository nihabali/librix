package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
  version = 2,
  exportSchema = true
)
abstract class LibrixDatabase : RoomDatabase() {
  abstract fun favoriteDao(): FavoriteDao
  abstract fun collectionDao(): CollectionDao
  abstract fun bookmarkDao(): BookmarkDao
  abstract fun progressDao(): ProgressDao
  abstract fun historyDao(): HistoryDao
  abstract fun downloadDao(): DownloadDao

  companion object {
    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE download_tasks ADD COLUMN etag TEXT")
        db.execSQL("ALTER TABLE download_tasks ADD COLUMN lastModified TEXT")
        db.execSQL("ALTER TABLE download_tasks ADD COLUMN expectedMd5 TEXT")
        db.execSQL("ALTER TABLE download_tasks ADD COLUMN expectedSha1 TEXT")
      }
    }

    /**
     * Future schema migration scaffold:
     * 1. Bump `version` in `@Database(...)` (e.g., 2 -> 3).
     * 2. Add `val MIGRATION_2_3 = object : Migration(2, 3) { override fun migrate(db: SupportSQLiteDatabase) { ... } }`.
     * 3. Append `MIGRATION_2_3` to [MIGRATIONS] below.
     * 4. Build to generate `app/schemas/com.example.database.LibrixDatabase/3.json` and commit it.
     * Never enable `fallbackToDestructiveMigration()` so user library data is preserved across upgrades.
     */
    val MIGRATIONS: Array<Migration> = arrayOf(
      MIGRATION_1_2
    )

    @Volatile
    private var INSTANCE: LibrixDatabase? = null

    fun getInstance(context: Context): LibrixDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          LibrixDatabase::class.java,
          "librix_library.db"
        )
          .addMigrations(*MIGRATIONS)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
