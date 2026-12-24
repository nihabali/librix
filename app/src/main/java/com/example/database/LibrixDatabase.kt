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
    DownloadTaskEntity::class,
    CollectionFileEntity::class,
    OpenedFileEntity::class
  ],
  version = 3,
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

    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `collection_files` (
            `collectionId` INTEGER NOT NULL,
            `identifier` TEXT NOT NULL,
            `itemTitle` TEXT NOT NULL,
            `fileName` TEXT NOT NULL,
            `displayTitle` TEXT NOT NULL,
            `format` TEXT NOT NULL,
            `sizeBytes` INTEGER NOT NULL,
            `lengthSeconds` REAL,
            `thumbnailUrl` TEXT NOT NULL,
            `addedAt` INTEGER NOT NULL,
            PRIMARY KEY(`collectionId`, `identifier`, `fileName`),
            FOREIGN KEY(`collectionId`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_files_collectionId` ON `collection_files` (`collectionId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_files_identifier` ON `collection_files` (`identifier`)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `opened_files` (
            `identifier` TEXT NOT NULL,
            `fileName` TEXT NOT NULL,
            `openedAt` INTEGER NOT NULL,
            PRIMARY KEY(`identifier`, `fileName`)
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_opened_files_identifier` ON `opened_files` (`identifier`)")
      }
    }

    /**
     * Future schema migration scaffold:
     * 1. Bump `version` in `@Database(...)` (e.g., 3 -> 4).
     * 2. Add `val MIGRATION_3_4 = object : Migration(3, 4) { override fun migrate(db: SupportSQLiteDatabase) { ... } }`.
     * 3. Append `MIGRATION_3_4` to [MIGRATIONS] below.
     * 4. Build to generate `app/schemas/com.example.database.LibrixDatabase/4.json` and commit it.
     * Never enable `fallbackToDestructiveMigration()` so user library data is preserved across upgrades.
     */
    val MIGRATIONS: Array<Migration> = arrayOf(
      MIGRATION_1_2,
      MIGRATION_2_3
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
