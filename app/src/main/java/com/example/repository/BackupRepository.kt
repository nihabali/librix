package com.example.repository

import android.content.Context
import android.net.Uri
import android.os.Environment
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
import com.example.domain.model.AppPreferences
import com.example.domain.model.ColorPalettePreset
import com.example.domain.model.ReaderTheme
import com.example.domain.model.ReadingFontFamily
import com.example.domain.model.ThemeMode
import com.example.domain.model.ViewMode
import com.example.settings.SettingsDataStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupExportOptions(
  val includeSearchHistory: Boolean = true,
  val includePreferences: Boolean = true,
  val includeMediaFiles: Boolean = false
)

enum class DuplicateHandling {
  SKIP_EXISTING,
  OVERWRITE_EXISTING
}

data class BackupImportPreview(
  val backupVersion: Int,
  val exportedAt: Long,
  val favoritesCount: Int,
  val collectionsCount: Int,
  val collectionItemsCount: Int,
  val bookmarksCount: Int,
  val readingProgressCount: Int,
  val listeningProgressCount: Int,
  val searchHistoryCount: Int,
  val downloadTasksCount: Int,
  val includedMediaFilesCount: Int,
  val duplicateFavoritesCount: Int,
  val duplicateCollectionsCount: Int,
  val rawManifestJson: String
)

class BackupRepository(
  private val context: Context,
  private val favoriteDao: FavoriteDao,
  private val collectionDao: CollectionDao,
  private val bookmarkDao: BookmarkDao,
  private val progressDao: ProgressDao,
  private val historyDao: HistoryDao,
  private val downloadDao: DownloadDao,
  private val settingsDataStore: SettingsDataStore
) {

  companion object {
    const val CURRENT_BACKUP_VERSION = 1
    private const val MANIFEST_NAME = "librix_backup_manifest.json"
    private const val MAX_MANIFEST_BYTES = 5L * 1024L * 1024L // 5 MB
    private const val MAX_MEDIA_ENTRY_BYTES = 512L * 1024L * 1024L // 512 MB per file
    private const val MAX_TOTAL_EXTRACTED_BYTES = 1L * 1024L * 1024L * 1024L // 1 GB total
    private const val MAX_ZIP_ENTRIES = 5_000
    private const val COPY_BUFFER_SIZE = 16 * 1024

    internal fun isSafeZipEntryName(name: String): Boolean {
      if (name.isEmpty()) return false
      if (name.startsWith("/") || name.startsWith("\\")) return false
      if (name.contains("..") || name.contains("\\") || name.contains('\u0000')) return false
      return true
    }

    internal fun readStreamBounded(input: InputStream, maxBytes: Long): ByteArray {
      val out = ByteArrayOutputStream()
      val copied = copyStreamBounded(input, out, maxBytes)
      if (copied > maxBytes) {
        throw IllegalArgumentException("Backup manifest exceeds size limit.")
      }
      return out.toByteArray()
    }

    internal fun copyStreamBounded(
      input: InputStream,
      output: OutputStream,
      maxBytes: Long
    ): Long {
      val buffer = ByteArray(COPY_BUFFER_SIZE)
      var total = 0L
      while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) {
          throw IllegalArgumentException("Backup archive exceeds allowed extraction size limit.")
        }
        output.write(buffer, 0, read)
      }
      return total
    }

    private fun drainStreamBounded(input: InputStream, maxBytes: Long): Long {
      val buffer = ByteArray(COPY_BUFFER_SIZE)
      var total = 0L
      while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) {
          throw IllegalArgumentException("Backup archive exceeds allowed extraction size limit.")
        }
      }
      return total
    }
  }

  suspend fun exportBackupToUri(
    destinationUri: Uri,
    options: BackupExportOptions
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val manifest = buildManifestJson(options)
      val downloads = downloadDao.getAllSnapshot()

      context.contentResolver.openOutputStream(destinationUri)?.use { out ->
        ZipOutputStream(out).use { zip ->
          zip.putNextEntry(ZipEntry(MANIFEST_NAME))
          zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
          zip.closeEntry()

          if (options.includeMediaFiles) {
            val internalDownloadsDir = File(context.filesDir, "downloads")
            val externalDownloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            downloads.filter { it.state == "completed" }.forEach { task ->
              val file = File(task.localFilePath)
              val inAllowedDir = FormatUtils.isFileInsideDirectory(file, internalDownloadsDir) ||
                (externalDownloadsDir != null && FormatUtils.isFileInsideDirectory(file, externalDownloadsDir))
              if (inAllowedDir && file.exists() && file.isFile) {
                val safeName = FormatUtils.sanitizeFileName(file.name)
                val safeTaskId = FormatUtils.sanitizeFileName(task.id)
                val entryName = "media/${safeTaskId}_${safeName}"
                zip.putNextEntry(ZipEntry(entryName))
                FileInputStream(file).use { it.copyTo(zip) }
                zip.closeEntry()
              }
            }
          }
        }
      } ?: throw IllegalStateException("Unable to open destination file for backup.")

      "Backup exported successfully."
    }
  }

  suspend fun inspectBackupUri(sourceUri: Uri): Result<BackupImportPreview> =
    withContext(Dispatchers.IO) {
      runCatching {
        var manifestJsonStr: String? = null
        var mediaCount = 0
        var entryCount = 0
        var totalBytesRead = 0L

        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
              entryCount++
              if (entryCount > MAX_ZIP_ENTRIES) {
                throw IllegalArgumentException("Invalid backup: too many archive entries.")
              }
              val name = entry.name
              if (!isSafeZipEntryName(name)) {
                throw IllegalArgumentException("Invalid backup: unsafe entry path rejected.")
              }
              if (!entry.isDirectory) {
                val remaining = (MAX_TOTAL_EXTRACTED_BYTES - totalBytesRead).coerceAtLeast(0L)
                if (name == MANIFEST_NAME) {
                  val maxManifest = minOf(MAX_MANIFEST_BYTES, remaining)
                  val bytes = readStreamBounded(zis, maxManifest)
                  totalBytesRead += bytes.size
                  manifestJsonStr = bytes.toString(Charsets.UTF_8)
                } else if (name.startsWith("media/")) {
                  val maxEntry = minOf(MAX_MEDIA_ENTRY_BYTES, remaining)
                  totalBytesRead += drainStreamBounded(zis, maxEntry)
                  mediaCount++
                } else {
                  totalBytesRead += drainStreamBounded(zis, remaining)
                }
              }
              zis.closeEntry()
              entry = zis.nextEntry
            }
          }
        } ?: throw IllegalStateException("Unable to read selected backup file.")

        val raw = manifestJsonStr
          ?: throw IllegalArgumentException("Invalid Librix backup: missing manifest.")
        val root = JSONObject(raw)
        val version = root.optInt("backupVersion", -1)
        if (version <= 0 || version > CURRENT_BACKUP_VERSION) {
          throw IllegalArgumentException("Unsupported backup version: $version")
        }

        val favArr = root.optJSONArray("favorites") ?: JSONArray()
        val colArr = root.optJSONArray("collections") ?: JSONArray()
        val colItemArr = root.optJSONArray("collectionItems") ?: JSONArray()
        val bmArr = root.optJSONArray("bookmarks") ?: JSONArray()
        val readArr = root.optJSONArray("readingProgress") ?: JSONArray()
        val listenArr = root.optJSONArray("listeningProgress") ?: JSONArray()
        val searchArr = root.optJSONArray("searchHistory") ?: JSONArray()
        val dlArr = root.optJSONArray("downloads") ?: JSONArray()

        val existingFavIds = favoriteDao.getAllSnapshot().map { it.identifier }.toSet()
        val existingColNames = collectionDao.getCollectionsSnapshot().map { it.name.lowercase() }.toSet()

        var dupFavs = 0
        for (i in 0 until favArr.length()) {
          val id = favArr.optJSONObject(i)?.optString("identifier").orEmpty()
          if (id in existingFavIds) dupFavs++
        }
        var dupCols = 0
        for (i in 0 until colArr.length()) {
          val name = colArr.optJSONObject(i)?.optString("name").orEmpty().lowercase()
          if (name in existingColNames) dupCols++
        }

        BackupImportPreview(
          backupVersion = version,
          exportedAt = root.optLong("exportedAt", 0L),
          favoritesCount = favArr.length(),
          collectionsCount = colArr.length(),
          collectionItemsCount = colItemArr.length(),
          bookmarksCount = bmArr.length(),
          readingProgressCount = readArr.length(),
          listeningProgressCount = listenArr.length(),
          searchHistoryCount = searchArr.length(),
          downloadTasksCount = dlArr.length(),
          includedMediaFilesCount = mediaCount,
          duplicateFavoritesCount = dupFavs,
          duplicateCollectionsCount = dupCols,
          rawManifestJson = raw
        )
      }
    }

  suspend fun restoreBackupFromUri(
    sourceUri: Uri,
    preview: BackupImportPreview,
    duplicateHandling: DuplicateHandling
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      if (preview.rawManifestJson.toByteArray(Charsets.UTF_8).size > MAX_MANIFEST_BYTES) {
        throw IllegalArgumentException("Backup manifest exceeds size limit.")
      }
      val root = JSONObject(preview.rawManifestJson)
      val overwrite = duplicateHandling == DuplicateHandling.OVERWRITE_EXISTING

      // 1. Favorites
      val existingFavs = favoriteDao.getAllSnapshot().map { it.identifier }.toSet()
      val favArr = root.optJSONArray("favorites") ?: JSONArray()
      for (i in 0 until favArr.length()) {
        val o = favArr.optJSONObject(i) ?: continue
        val id = o.optString("identifier")
        if (id.isBlank()) continue
        if (!overwrite && id in existingFavs) continue
        favoriteDao.upsert(
          FavoriteEntity(
            identifier = id,
            title = o.optString("title", id),
            creator = o.optString("creator", ""),
            mediaType = o.optString("mediaType", "data"),
            date = o.optString("date", ""),
            primaryFormat = o.optString("primaryFormat", ""),
            thumbnailUrl = o.optString("thumbnailUrl", ""),
            addedAt = o.optLong("addedAt", System.currentTimeMillis())
          )
        )
      }

      // 2. Collections + mapping oldId -> newId
      val existingCols = collectionDao.getCollectionsSnapshot().associateBy { it.name.lowercase() }
      val colIdMap = mutableMapOf<Long, Long>()
      val colArr = root.optJSONArray("collections") ?: JSONArray()
      for (i in 0 until colArr.length()) {
        val o = colArr.optJSONObject(i) ?: continue
        val oldId = o.optLong("id", -1L)
        val name = o.optString("name").trim()
        if (name.isBlank()) continue
        val existing = existingCols[name.lowercase()]
        val targetId = if (existing != null) {
          if (overwrite) {
            collectionDao.updateCollection(
              existing.copy(
                description = o.optString("description", existing.description),
                coverUrl = o.optString("coverUrl").takeIf { it.isNotBlank() } ?: existing.coverUrl
              )
            )
          }
          existing.id
        } else {
          collectionDao.insertCollection(
            CollectionEntity(
              name = name,
              description = o.optString("description", ""),
              coverUrl = o.optString("coverUrl").takeIf { it.isNotBlank() },
              createdAt = o.optLong("createdAt", System.currentTimeMillis())
            )
          )
        }
        if (oldId > 0) colIdMap[oldId] = targetId
      }

      // 3. Collection Items
      val colItemArr = root.optJSONArray("collectionItems") ?: JSONArray()
      for (i in 0 until colItemArr.length()) {
        val o = colItemArr.optJSONObject(i) ?: continue
        val mappedColId = colIdMap[o.optLong("collectionId", -1L)] ?: continue
        val identifier = o.optString("identifier")
        if (identifier.isBlank()) continue
        collectionDao.upsertCollectionItem(
          CollectionItemEntity(
            collectionId = mappedColId,
            identifier = identifier,
            title = o.optString("title", identifier),
            creator = o.optString("creator", ""),
            mediaType = o.optString("mediaType", "data"),
            date = o.optString("date", ""),
            primaryFormat = o.optString("primaryFormat", ""),
            thumbnailUrl = o.optString("thumbnailUrl", ""),
            sortOrder = o.optInt("sortOrder", 0),
            addedAt = o.optLong("addedAt", System.currentTimeMillis())
          )
        )
      }

      // 3b. Saved individual collection files (optional in older backups)
      val colFileArr = root.optJSONArray("collectionFiles") ?: JSONArray()
      for (i in 0 until colFileArr.length()) {
        val o = colFileArr.optJSONObject(i) ?: continue
        val mappedColId = colIdMap[o.optLong("collectionId", -1L)] ?: continue
        val identifier = o.optString("identifier")
        val fileName = o.optString("fileName")
        if (identifier.isBlank() || fileName.isBlank()) continue
        collectionDao.upsertCollectionFile(
          CollectionFileEntity(
            collectionId = mappedColId,
            identifier = identifier,
            itemTitle = o.optString("itemTitle", identifier),
            fileName = fileName,
            displayTitle = o.optString("displayTitle", fileName.substringAfterLast('/')),
            format = o.optString("format", ""),
            sizeBytes = o.optLong("sizeBytes", 0L),
            lengthSeconds = if (o.has("lengthSeconds") && !o.isNull("lengthSeconds")) o.optDouble("lengthSeconds") else null,
            thumbnailUrl = o.optString("thumbnailUrl", ""),
            addedAt = o.optLong("addedAt", System.currentTimeMillis())
          )
        )
      }

      // 3c. Opened file markers (optional in older backups)
      val openedFileArr = root.optJSONArray("openedFiles") ?: JSONArray()
      for (i in 0 until openedFileArr.length()) {
        val o = openedFileArr.optJSONObject(i) ?: continue
        val identifier = o.optString("identifier")
        val fileName = o.optString("fileName")
        if (identifier.isBlank() || fileName.isBlank()) continue
        historyDao.upsertOpenedFile(
          OpenedFileEntity(
            identifier = identifier,
            fileName = fileName,
            openedAt = o.optLong("openedAt", System.currentTimeMillis())
          )
        )
      }

      // 4. Bookmarks
      val existingBookmarks = bookmarkDao.getAllSnapshot()
        .map { "${it.identifier}|${it.fileName}|${it.pageOrChapter}" }
        .toSet()
      val bmArr = root.optJSONArray("bookmarks") ?: JSONArray()
      for (i in 0 until bmArr.length()) {
        val o = bmArr.optJSONObject(i) ?: continue
        val key = "${o.optString("identifier")}|${o.optString("fileName")}|${o.optInt("pageOrChapter")}"
        if (!overwrite && key in existingBookmarks) continue
        bookmarkDao.insert(
          BookmarkEntity(
            identifier = o.optString("identifier"),
            itemTitle = o.optString("itemTitle"),
            fileName = o.optString("fileName"),
            positionLabel = o.optString("positionLabel"),
            pageOrChapter = o.optInt("pageOrChapter"),
            scrollOffset = o.optInt("scrollOffset"),
            note = o.optString("note", ""),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
          )
        )
      }

      // 5. Reading & Listening Progress
      val readArr = root.optJSONArray("readingProgress") ?: JSONArray()
      for (i in 0 until readArr.length()) {
        val o = readArr.optJSONObject(i) ?: continue
        val id = o.optString("identifier")
        val fn = o.optString("fileName")
        if (!overwrite && progressDao.getReadingProgress(id, fn) != null) continue
        progressDao.upsertReading(
          ReadingProgressEntity(
            identifier = id,
            itemTitle = o.optString("itemTitle"),
            fileName = fn,
            format = o.optString("format"),
            currentPageOrChapter = o.optInt("currentPageOrChapter"),
            totalPagesOrChapters = o.optInt("totalPagesOrChapters"),
            scrollOffset = o.optInt("scrollOffset"),
            progressPercent = o.optDouble("progressPercent", 0.0).toFloat(),
            thumbnailUrl = o.optString("thumbnailUrl", ""),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
          )
        )
      }

      val listenArr = root.optJSONArray("listeningProgress") ?: JSONArray()
      for (i in 0 until listenArr.length()) {
        val o = listenArr.optJSONObject(i) ?: continue
        val id = o.optString("identifier")
        val fn = o.optString("fileName")
        if (!overwrite && progressDao.getListeningProgress(id, fn) != null) continue
        progressDao.upsertListening(
          ListeningProgressEntity(
            identifier = id,
            itemTitle = o.optString("itemTitle"),
            fileName = fn,
            creator = o.optString("creator", ""),
            positionMs = o.optLong("positionMs"),
            durationMs = o.optLong("durationMs"),
            mediaKind = o.optString("mediaKind", "audio"),
            thumbnailUrl = o.optString("thumbnailUrl", ""),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
          )
        )
      }

      // 6. Search history
      val searchArr = root.optJSONArray("searchHistory") ?: JSONArray()
      for (i in 0 until searchArr.length()) {
        val o = searchArr.optJSONObject(i) ?: continue
        val q = o.optString("query")
        if (q.isNotBlank()) {
          historyDao.upsertSearch(
            SearchHistoryEntity(
              query = q,
              mediaTypeId = o.optString("mediaTypeId", "all"),
              searchedAt = o.optLong("searchedAt", System.currentTimeMillis())
            )
          )
        }
      }

      // Pre-validate download entries so untrusted URLs are skipped before media extraction
      val dlArr = root.optJSONArray("downloads") ?: JSONArray()
      val validTaskIds = mutableSetOf<String>()
      for (i in 0 until dlArr.length()) {
        val o = dlArr.optJSONObject(i) ?: continue
        val taskId = o.optString("id")
        val downloadUrl = o.optString("downloadUrl")
        if (taskId.isNotBlank() && FormatUtils.isAllowedArchiveDownloadUrl(downloadUrl)) {
          validTaskIds.add(taskId)
        }
      }

      // 7. Restore optional media files from ZIP (bounded, validated, written via temp file + rename)
      val restoredFilePaths = mutableMapOf<String, String>()
      val downloadsDir = File(context.filesDir, "downloads").apply { mkdirs() }
      if (preview.includedMediaFilesCount > 0 && validTaskIds.isNotEmpty()) {
        var entryCount = 0
        var totalExtractedBytes = 0L
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
              entryCount++
              if (entryCount > MAX_ZIP_ENTRIES) {
                throw IllegalArgumentException("Invalid backup: too many archive entries.")
              }
              val name = entry.name
              if (!isSafeZipEntryName(name)) {
                throw IllegalArgumentException("Invalid backup: unsafe entry path rejected.")
              }
              if (!entry.isDirectory && name.startsWith("media/")) {
                val baseName = name.removePrefix("media/").substringAfterLast('/')
                val safeName = FormatUtils.sanitizeFileName(baseName)
                val taskId = safeName.substringBefore("_")
                val outFile = File(downloadsDir, safeName)
                if (taskId in validTaskIds && FormatUtils.isFileInsideDirectory(outFile, downloadsDir)) {
                  val remaining = (MAX_TOTAL_EXTRACTED_BYTES - totalExtractedBytes).coerceAtLeast(0L)
                  val maxEntry = minOf(MAX_MEDIA_ENTRY_BYTES, remaining)
                  val tempFile = File.createTempFile("restore_", ".tmp", downloadsDir)
                  var renamed = false
                  try {
                    if (!FormatUtils.isFileInsideDirectory(tempFile, downloadsDir)) {
                      throw SecurityException("Invalid temporary restore destination.")
                    }
                    FileOutputStream(tempFile).use { fos ->
                      totalExtractedBytes += copyStreamBounded(zis, fos, maxEntry)
                      fos.fd.sync()
                    }
                    if (outFile.exists() && !outFile.delete()) {
                      throw IllegalStateException("Unable to replace existing download file.")
                    }
                    if (!tempFile.renameTo(outFile)) {
                      throw IllegalStateException("Unable to finalize restored media file.")
                    }
                    renamed = true
                    restoredFilePaths[taskId] = outFile.canonicalPath
                  } finally {
                    if (!renamed) tempFile.delete()
                  }
                }
              }
              zis.closeEntry()
              entry = zis.nextEntry
            }
          }
        }
      }

      // 8. Download Metadata (never trust localFilePath; only accept HTTPS archive.org downloadUrl)
      for (i in 0 until dlArr.length()) {
        val o = dlArr.optJSONObject(i) ?: continue
        val taskId = o.optString("id")
        if (taskId.isBlank()) continue
        val downloadUrl = o.optString("downloadUrl").trim()
        if (!FormatUtils.isAllowedArchiveDownloadUrl(downloadUrl)) continue
        if (!overwrite && downloadDao.getById(taskId) != null) continue
        val fileName = o.optString("fileName")
        val rebuiltFile = File(downloadsDir, FormatUtils.sanitizeFileName(fileName))
        val restoredPath = restoredFilePaths[taskId]
        val targetFile = if (restoredPath != null) File(restoredPath) else rebuiltFile
        if (!FormatUtils.isFileInsideDirectory(targetFile, downloadsDir)) continue
        val finalPath = targetFile.canonicalPath
        val fileExists = targetFile.exists() && targetFile.isFile
        val state = if (fileExists && o.optString("state") == "completed") "completed" else "paused"
        downloadDao.upsert(
          DownloadTaskEntity(
            id = taskId,
            identifier = o.optString("identifier"),
            itemTitle = o.optString("itemTitle"),
            fileName = fileName,
            format = o.optString("format"),
            downloadUrl = downloadUrl,
            localFilePath = finalPath,
            thumbnailUrl = o.optString("thumbnailUrl", ""),
            totalBytes = o.optLong("totalBytes", 0L),
            downloadedBytes = if (fileExists) targetFile.length() else 0L,
            state = state,
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = System.currentTimeMillis()
          )
        )
      }

      // 9. Preferences
      root.optJSONObject("preferences")?.let { p ->
        val restored = AppPreferences(
          themeMode = ThemeMode.fromId(p.optString("themeMode", "system")),
          dynamicColor = p.optBoolean("dynamicColor", false),
          pureBlackDarkMode = p.optBoolean("pureBlackDarkMode", false),
          monochromeMode = p.optBoolean("monochromeMode", false),
          colorPalette = ColorPalettePreset.fromId(p.optString("colorPalette", "indigo")),
          accentOverrideHex = if (p.has("accentOverrideHex")) p.optLong("accentOverrideHex") else null,
          customSecondaryHex = if (p.has("customSecondaryHex")) p.optLong("customSecondaryHex") else null,
          forceHighRefreshRate = p.optBoolean("forceHighRefreshRate", false),
          viewMode = ViewMode.fromId(p.optString("viewMode", "standard")),
          cardCornerRadiusDp = p.optInt("cardCornerRadiusDp", 16),
          cardDensityCompact = p.optBoolean("cardDensityCompact", false),
          itemSpacingDp = p.optInt("itemSpacingDp", 12),
          gridColumns = p.optInt("gridColumns", 2),
          largeThumbnails = p.optBoolean("largeThumbnails", true),
          uiTextScale = p.optDouble("uiTextScale", 1.0).toFloat(),
          readerFontSizeSp = p.optInt("readerFontSizeSp", 18),
          readerFontFamily = ReadingFontFamily.fromId(p.optString("readerFontFamily", "serif")),
          readerLineSpacing = p.optDouble("readerLineSpacing", 1.55).toFloat(),
          readerParagraphSpacingDp = p.optInt("readerParagraphSpacingDp", 12),
          readerTheme = ReaderTheme.fromId(p.optString("readerTheme", "light")),
          defaultPlaybackSpeed = p.optDouble("defaultPlaybackSpeed", 1.0).toFloat(),
          autoResumeMedia = p.optBoolean("autoResumeMedia", true),
          defaultSleepTimerMinutes = p.optInt("defaultSleepTimerMinutes", 30),
          maxConcurrentDownloads = p.optInt("maxConcurrentDownloads", 2),
          wifiOnlyDownloads = p.optBoolean("wifiOnlyDownloads", false),
          downloadNotifications = p.optBoolean("downloadNotifications", true),
          autoRetryDownloads = p.optBoolean("autoRetryDownloads", true)
        )
        settingsDataStore.restoreFromBackup(restored)
      }

      "Backup restored successfully."
    }
  }

  private suspend fun buildManifestJson(options: BackupExportOptions): JSONObject {
    val root = JSONObject()
    root.put("backupVersion", CURRENT_BACKUP_VERSION)
    root.put("exportedAt", System.currentTimeMillis())

    val favs = JSONArray()
    favoriteDao.getAllSnapshot().forEach { f ->
      favs.put(JSONObject().apply {
        put("identifier", f.identifier)
        put("title", f.title)
        put("creator", f.creator)
        put("mediaType", f.mediaType)
        put("date", f.date)
        put("primaryFormat", f.primaryFormat)
        put("thumbnailUrl", f.thumbnailUrl)
        put("addedAt", f.addedAt)
      })
    }
    root.put("favorites", favs)

    val cols = JSONArray()
    collectionDao.getCollectionsSnapshot().forEach { c ->
      cols.put(JSONObject().apply {
        put("id", c.id)
        put("name", c.name)
        put("description", c.description)
        put("coverUrl", c.coverUrl ?: "")
        put("createdAt", c.createdAt)
      })
    }
    root.put("collections", cols)

    val colItems = JSONArray()
    collectionDao.getAllCollectionItemsSnapshot().forEach { ci ->
      colItems.put(JSONObject().apply {
        put("collectionId", ci.collectionId)
        put("identifier", ci.identifier)
        put("title", ci.title)
        put("creator", ci.creator)
        put("mediaType", ci.mediaType)
        put("date", ci.date)
        put("primaryFormat", ci.primaryFormat)
        put("thumbnailUrl", ci.thumbnailUrl)
        put("sortOrder", ci.sortOrder)
        put("addedAt", ci.addedAt)
      })
    }
    root.put("collectionItems", colItems)

    val colFiles = JSONArray()
    collectionDao.getAllCollectionFilesSnapshot().forEach { cf ->
      colFiles.put(JSONObject().apply {
        put("collectionId", cf.collectionId)
        put("identifier", cf.identifier)
        put("itemTitle", cf.itemTitle)
        put("fileName", cf.fileName)
        put("displayTitle", cf.displayTitle)
        put("format", cf.format)
        put("sizeBytes", cf.sizeBytes)
        cf.lengthSeconds?.let { put("lengthSeconds", it) }
        put("thumbnailUrl", cf.thumbnailUrl)
        put("addedAt", cf.addedAt)
      })
    }
    root.put("collectionFiles", colFiles)

    val openedFiles = JSONArray()
    historyDao.getAllOpenedFilesSnapshot().forEach { of ->
      openedFiles.put(JSONObject().apply {
        put("identifier", of.identifier)
        put("fileName", of.fileName)
        put("openedAt", of.openedAt)
      })
    }
    root.put("openedFiles", openedFiles)

    val bms = JSONArray()
    bookmarkDao.getAllSnapshot().forEach { b ->
      bms.put(JSONObject().apply {
        put("identifier", b.identifier)
        put("itemTitle", b.itemTitle)
        put("fileName", b.fileName)
        put("positionLabel", b.positionLabel)
        put("pageOrChapter", b.pageOrChapter)
        put("scrollOffset", b.scrollOffset)
        put("note", b.note)
        put("createdAt", b.createdAt)
      })
    }
    root.put("bookmarks", bms)

    val reads = JSONArray()
    progressDao.getAllReadingSnapshot().forEach { r ->
      reads.put(JSONObject().apply {
        put("identifier", r.identifier)
        put("itemTitle", r.itemTitle)
        put("fileName", r.fileName)
        put("format", r.format)
        put("currentPageOrChapter", r.currentPageOrChapter)
        put("totalPagesOrChapters", r.totalPagesOrChapters)
        put("scrollOffset", r.scrollOffset)
        put("progressPercent", r.progressPercent)
        put("thumbnailUrl", r.thumbnailUrl)
        put("updatedAt", r.updatedAt)
      })
    }
    root.put("readingProgress", reads)

    val listens = JSONArray()
    progressDao.getAllListeningSnapshot().forEach { l ->
      listens.put(JSONObject().apply {
        put("identifier", l.identifier)
        put("itemTitle", l.itemTitle)
        put("fileName", l.fileName)
        put("creator", l.creator)
        put("positionMs", l.positionMs)
        put("durationMs", l.durationMs)
        put("mediaKind", l.mediaKind)
        put("thumbnailUrl", l.thumbnailUrl)
        put("updatedAt", l.updatedAt)
      })
    }
    root.put("listeningProgress", listens)

    val searches = JSONArray()
    if (options.includeSearchHistory) {
      historyDao.getSearchHistorySnapshot().forEach { s ->
        searches.put(JSONObject().apply {
          put("query", s.query)
          put("mediaTypeId", s.mediaTypeId)
          put("searchedAt", s.searchedAt)
        })
      }
    }
    root.put("searchHistory", searches)

    val dls = JSONArray()
    downloadDao.getAllSnapshot().forEach { d ->
      dls.put(JSONObject().apply {
        put("id", d.id)
        put("identifier", d.identifier)
        put("itemTitle", d.itemTitle)
        put("fileName", d.fileName)
        put("format", d.format)
        put("downloadUrl", d.downloadUrl)
        put("localFilePath", d.localFilePath)
        put("thumbnailUrl", d.thumbnailUrl)
        put("totalBytes", d.totalBytes)
        put("state", d.state)
        put("createdAt", d.createdAt)
      })
    }
    root.put("downloads", dls)

    if (options.includePreferences) {
      val prefs = settingsDataStore.getCurrent()
      root.put("preferences", JSONObject().apply {
        put("themeMode", prefs.themeMode.id)
        put("dynamicColor", prefs.dynamicColor)
        put("pureBlackDarkMode", prefs.pureBlackDarkMode)
        put("monochromeMode", prefs.monochromeMode)
        put("colorPalette", prefs.colorPalette.id)
        prefs.accentOverrideHex?.let { put("accentOverrideHex", it) }
        prefs.customSecondaryHex?.let { put("customSecondaryHex", it) }
        put("forceHighRefreshRate", prefs.forceHighRefreshRate)
        put("viewMode", prefs.viewMode.id)
        put("cardCornerRadiusDp", prefs.cardCornerRadiusDp)
        put("cardDensityCompact", prefs.cardDensityCompact)
        put("itemSpacingDp", prefs.itemSpacingDp)
        put("gridColumns", prefs.gridColumns)
        put("largeThumbnails", prefs.largeThumbnails)
        put("uiTextScale", prefs.uiTextScale)
        put("readerFontSizeSp", prefs.readerFontSizeSp)
        put("readerFontFamily", prefs.readerFontFamily.id)
        put("readerLineSpacing", prefs.readerLineSpacing)
        put("readerParagraphSpacingDp", prefs.readerParagraphSpacingDp)
        put("readerTheme", prefs.readerTheme.id)
        put("defaultPlaybackSpeed", prefs.defaultPlaybackSpeed)
        put("autoResumeMedia", prefs.autoResumeMedia)
        put("defaultSleepTimerMinutes", prefs.defaultSleepTimerMinutes)
        put("maxConcurrentDownloads", prefs.maxConcurrentDownloads)
        put("wifiOnlyDownloads", prefs.wifiOnlyDownloads)
        put("downloadNotifications", prefs.downloadNotifications)
        put("autoRetryDownloads", prefs.autoRetryDownloads)
      })
    }
    return root
  }
}
