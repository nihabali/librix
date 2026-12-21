package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.FormatUtils
import com.example.database.FavoriteEntity
import com.example.database.LibrixDatabase
import com.example.domain.model.MediaTypeFilter
import com.example.domain.model.SearchFieldScope
import com.example.domain.model.SearchFilter
import com.example.network.ArchiveResponseParser
import com.example.reader.EpubParser
import com.example.repository.ArchiveRepository
import com.example.repository.BackupExportOptions
import com.example.repository.BackupRepository
import com.example.repository.DuplicateHandling
import com.example.settings.SettingsDataStore
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LibrixCoreTests {

  @Test
  fun `parseSearchResponse excludes restricted items and parses polymorphic fields`() {
    val json = """
      {
        "response": {
          "numFound": 2,
          "start": 0,
          "docs": [
            {
              "identifier": "public_book_1",
              "title": "Public Domain Odyssey",
              "creator": ["Homer", "Samuel Butler"],
              "mediatype": "texts",
              "date": "1900-01-01T00:00:00Z",
              "format": ["EPUB", "Text PDF", "Metadata"],
              "downloads": 1200,
              "access-restricted-item": "false"
            },
            {
              "identifier": "restricted_book_2",
              "title": "Borrowed Book",
              "creator": "Someone",
              "mediatype": "texts",
              "access-restricted-item": "true"
            }
          ]
        }
      }
    """.trimIndent()

    val parsed = ArchiveResponseParser.parseSearchResponse(json, excludeRestricted = true)
    assertEquals(1, parsed.items.size)
    val item = parsed.items.first()
    assertEquals("public_book_1", item.identifier)
    assertEquals("Homer, Samuel Butler", item.creator)
    assertEquals("EPUB", item.primaryFormat)
    assertEquals("1900-01-01", item.date)
  }

  @Test
  fun `parseItemMetadata extracts files and preserves private flag`() {
    val json = """
      {
        "is_dark": false,
        "item_size": 2048,
        "metadata": {
          "identifier": "sample_audio",
          "title": "Sample Audio",
          "creator": "LibriVox",
          "mediatype": "audio",
          "downloads": 500
        },
        "files": [
          {"name": "chapter1.mp3", "format": "VBR MP3", "size": "1024", "length": "03:20"},
          {"name": "secret.pdf", "format": "PDF", "size": "512", "private": "true"},
          {"name": "sample_audio_meta.xml", "format": "Metadata", "size": "128"}
        ]
      }
    """.trimIndent()

    val meta = ArchiveResponseParser.parseItemMetadata("sample_audio", json)
    assertEquals("Sample Audio", meta.title)
    assertEquals(2, meta.files.size)
    val audio = meta.files.first { it.name == "chapter1.mp3" }
    assertTrue(audio.isAudio)
    assertEquals(false, audio.isPrivate)
    assertEquals(200.0, audio.lengthSeconds ?: 0.0, 0.1)
    val secret = meta.files.first { it.name == "secret.pdf" }
    assertTrue(secret.isPrivate)
  }

  @Test
  fun `parseWaybackAvailability and CDX parse correctly`() {
    val availJson = """
      {
        "url": "https://archive.org",
        "archived_snapshots": {
          "closest": {
            "available": true,
            "url": "http://web.archive.org/web/20230101000000/https://archive.org/",
            "timestamp": "20230101000000",
            "status": "200"
          }
        }
      }
    """.trimIndent()
    val avail = ArchiveResponseParser.parseWaybackAvailability("https://archive.org", availJson)
    assertTrue(avail.available)
    assertEquals("20230101000000", avail.timestamp)

    val cdxJson = """
      [
        ["urlkey","timestamp","original","mimetype","statuscode","digest","length"],
        ["org,archive)/","20220501120000","https://archive.org/","text/html","200","ABC","1234"],
        ["org,archive)/","20240102153000","https://archive.org/","text/html","200","DEF","2345"]
      ]
    """.trimIndent()
    val snaps = ArchiveResponseParser.parseWaybackCdx(cdxJson)
    assertEquals(2, snaps.size)
    assertEquals(2024, snaps.first().year)
  }

  @Test
  fun `buildLuceneQuery formats scope, media type, year range, and public filter`() {
    val filter = SearchFilter(
      query = "Moby Dick",
      scope = SearchFieldScope.TITLE,
      mediaType = MediaTypeFilter.BOOKS,
      yearFrom = "1851",
      yearTo = "1920",
      publicOnly = true
    )
    val context = ApplicationProvider.getApplicationContext<Context>()
    val auth = com.example.authentication.ArchiveAuthManager(context, com.example.network.NetworkModule.okHttpClient)
    val repo = ArchiveRepository(
      com.example.network.NetworkModule.archiveApiService,
      com.example.network.NetworkModule.waybackCdxService,
      auth
    )
    val q = repo.buildLuceneQuery(filter)
    assertTrue(q.contains("title:(\"Moby Dick\")"))
    assertTrue(q.contains("mediatype:texts"))
    assertTrue(q.contains("year:[1851 TO 1920]"))
    assertTrue(q.contains("-access-restricted-item:true"))
  }

  @Test
  fun `epub parser extracts chapters and metadata from valid epub archive`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val epubFile = File(context.cacheDir, "test_sample.epub")
    ZipOutputStream(FileOutputStream(epubFile)).use { zip ->
      zip.putNextEntry(ZipEntry("META-INF/container.xml"))
      zip.write(
        """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
          .toByteArray()
      )
      zip.closeEntry()

      zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
      zip.write(
        """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Test Codex</dc:title><dc:creator>Archivist</dc:creator></metadata><manifest><item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="ch1"/></spine></package>"""
          .toByteArray()
      )
      zip.closeEntry()

      zip.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
      zip.write(
        """<html><body><h1>Chapter One</h1><p>Hello from Librix Archive Reader.</p></body></html>"""
          .toByteArray()
      )
      zip.closeEntry()
    }

    val result = EpubParser.parse(epubFile)
    assertTrue(result.isSuccess)
    val book = result.getOrThrow()
    assertEquals("Test Codex", book.title)
    assertEquals(1, book.chapters.size)
    assertEquals("Chapter One", book.chapters.first().title)
    assertTrue(book.chapters.first().blocks.any { it.text.contains("Librix Archive Reader") })
  }

  @Test
  fun `room library and zip backup export restore roundtrip`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, LibrixDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val settings = SettingsDataStore(context)
    val backupRepo = BackupRepository(
      context,
      db.favoriteDao(),
      db.collectionDao(),
      db.bookmarkDao(),
      db.progressDao(),
      db.historyDao(),
      db.downloadDao(),
      settings
    )

    db.favoriteDao().upsert(
      FavoriteEntity(
        identifier = "odyssey_1",
        title = "The Odyssey",
        creator = "Homer",
        mediaType = "texts",
        date = "1900",
        primaryFormat = "EPUB",
        thumbnailUrl = "https://archive.org/services/img/odyssey_1"
      )
    )

    val backupFile = File(context.cacheDir, "roundtrip_backup.zip")
    val uri = Uri.fromFile(backupFile)
    val exportRes = backupRepo.exportBackupToUri(uri, BackupExportOptions(includeSearchHistory = true, includePreferences = false))
    assertTrue(exportRes.isSuccess)

    // Clear favorite then inspect & restore
    db.favoriteDao().deleteByIdentifier("odyssey_1")
    assertTrue(db.favoriteDao().observeAll().first().isEmpty())

    val preview = backupRepo.inspectBackupUri(uri).getOrThrow()
    assertEquals(1, preview.favoritesCount)
    assertEquals(0, preview.duplicateFavoritesCount)

    val restoreRes = backupRepo.restoreBackupFromUri(uri, preview, DuplicateHandling.SKIP_EXISTING)
    assertTrue(restoreRes.isSuccess)
    assertEquals(1, db.favoriteDao().observeAll().first().size)
    db.close()
  }

  @Test
  fun `url validation rejects invalid urls and normalizes domain`() {
    assertNull(FormatUtils.normalizeAndValidateWebUrl("not a url"))
    assertEquals("https://archive.org", FormatUtils.normalizeAndValidateWebUrl("archive.org"))
    assertFalse(FormatUtils.formatBytes(2048).isBlank())
  }

  @Test
  fun `archive download url allowlist and filename sanitization are strict`() {
    assertTrue(FormatUtils.isAllowedArchiveDownloadUrl("https://archive.org/download/item/book.pdf"))
    assertTrue(FormatUtils.isAllowedArchiveDownloadUrl("https://ia800100.us.archive.org/0/items/item/book.pdf"))
    assertFalse(FormatUtils.isAllowedArchiveDownloadUrl("http://archive.org/download/item/book.pdf"))
    assertFalse(FormatUtils.isAllowedArchiveDownloadUrl("https://evilarchive.org/download/item/book.pdf"))
    assertFalse(FormatUtils.isAllowedArchiveDownloadUrl("https://archive.org@evil.com/book.pdf"))
    assertFalse(FormatUtils.isAllowedArchiveDownloadUrl("https://archive.org:8443/book.pdf"))
    assertFalse(FormatUtils.isAllowedArchiveDownloadUrl("file:///etc/passwd"))

    assertEquals("book.pdf", FormatUtils.sanitizeFileName("../dir/book.pdf"))
    assertEquals("a_b.pdf", FormatUtils.sanitizeFileName("a..b.pdf"))
    assertEquals("archive_file", FormatUtils.sanitizeFileName(".."))
  }

  @Test
  fun `backup restore ignores untrusted localFilePath skips bad urls and rejects unsafe zip entries`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val downloadsDir = File(context.filesDir, "downloads").apply { mkdirs() }
    val outsideDir = File(context.filesDir, "downloads_evil").apply { mkdirs() }
    assertTrue(FormatUtils.isFileInsideDirectory(File(downloadsDir, "safe.pdf"), downloadsDir))
    assertFalse(FormatUtils.isFileInsideDirectory(File(outsideDir, "evil.pdf"), downloadsDir))
    assertFalse(FormatUtils.isFileInsideDirectory(File(downloadsDir, "../escape.pdf"), downloadsDir))

    val db = Room.inMemoryDatabaseBuilder(context, LibrixDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val backupRepo = BackupRepository(
      context,
      db.favoriteDao(),
      db.collectionDao(),
      db.bookmarkDao(),
      db.progressDao(),
      db.historyDao(),
      db.downloadDao(),
      SettingsDataStore(context)
    )

    // 1. Unsafe ZIP entry rejected on inspect
    val badZip = File(context.cacheDir, "bad_entry_backup.zip")
    ZipOutputStream(FileOutputStream(badZip)).use { zip ->
      zip.putNextEntry(ZipEntry("../evil.txt"))
      zip.write("nope".toByteArray())
      zip.closeEntry()
    }
    assertTrue(backupRepo.inspectBackupUri(Uri.fromFile(badZip)).isFailure)

    val absZip = File(context.cacheDir, "abs_entry_backup.zip")
    ZipOutputStream(FileOutputStream(absZip)).use { zip ->
      zip.putNextEntry(ZipEntry("/etc/passwd"))
      zip.write("nope".toByteArray())
      zip.closeEntry()
    }
    assertTrue(backupRepo.inspectBackupUri(Uri.fromFile(absZip)).isFailure)

    // 2. Valid ZIP with tampered localFilePath & mixed downloadUrls
    val manifest = """
      {
        "backupVersion": 1,
        "exportedAt": 1700000000000,
        "downloads": [
          {
            "id": "good1",
            "identifier": "odyssey_1",
            "itemTitle": "Odyssey",
            "fileName": "../../my book.pdf",
            "format": "PDF",
            "downloadUrl": "https://ia800100.us.archive.org/download/odyssey_1/book.pdf",
            "localFilePath": "/data/data/com.librix.archive/databases/librix.db",
            "state": "completed"
          },
          {
            "id": "bad1",
            "identifier": "evil",
            "itemTitle": "Evil",
            "fileName": "evil.pdf",
            "format": "PDF",
            "downloadUrl": "http://evil.example.com/evil.pdf",
            "localFilePath": "/etc/passwd",
            "state": "completed"
          }
        ]
      }
    """.trimIndent()
    val tamperedZip = File(context.cacheDir, "tampered_backup.zip")
    ZipOutputStream(FileOutputStream(tamperedZip)).use { zip ->
      zip.putNextEntry(ZipEntry("librix_backup_manifest.json"))
      zip.write(manifest.toByteArray(Charsets.UTF_8))
      zip.closeEntry()
    }
    val uri = Uri.fromFile(tamperedZip)
    val preview = backupRepo.inspectBackupUri(uri).getOrThrow()
    val restoreRes = backupRepo.restoreBackupFromUri(uri, preview, DuplicateHandling.OVERWRITE_EXISTING)
    assertTrue(restoreRes.isSuccess)

    val allTasks = db.downloadDao().getAllSnapshot()
    assertEquals(1, allTasks.size)
    val restored = allTasks.first()
    assertEquals("good1", restored.id)
    assertEquals(File(downloadsDir, "my_book.pdf").canonicalPath, restored.localFilePath)
    assertEquals("paused", restored.state)
    assertNull(db.downloadDao().getById("bad1"))
    db.close()
  }

  @Test
  fun `semver comparison handles prereleases numerically and lexically`() {
    val checker = com.example.core.AppUpdateChecker
    // Requested cases
    assertTrue(checker.isNewerVersion("1.0.0-beta.10", "1.0.0-beta.2"))
    assertFalse(checker.isNewerVersion("1.0.0-beta.2", "1.0.0-beta.10"))
    assertFalse(checker.isNewerVersion("1.0.0-beta.1", "1.0.0"))
    assertTrue(checker.isNewerVersion("1.0.0", "1.0.0-beta.1"))
    assertTrue(checker.isNewerVersion("1.0.1", "1.0.0"))
    assertFalse(checker.isNewerVersion("1.0.0", "1.0.1"))

    // Additional SemVer 2.0.0 edge cases
    assertTrue(checker.isNewerVersion("1.0.0-alpha.1", "1.0.0-alpha"))
    assertTrue(checker.isNewerVersion("1.0.0-beta", "1.0.0-alpha"))
    assertTrue(checker.isNewerVersion("1.0.0-alpha", "1.0.0-1"))
    assertFalse(checker.isNewerVersion("1.0.0+build.2", "1.0.0+build.1"))
    assertFalse(checker.isNewerVersion("v1.0.0", "1.0.0"))
    assertTrue(checker.isNewerVersion("v1.2.0", "1.1.9"))
  }

  @Test
  fun `apk selector prefers earliest Build SUPPORTED_ABIS index regardless of asset order`() {
    val checker = com.example.core.AppUpdateChecker
    val assets = listOf(
      com.example.core.AppUpdateChecker.ApkAssetCandidate("Librix-v1.0.0-universal.apk", "https://github.com/a/u.apk", 30L),
      com.example.core.AppUpdateChecker.ApkAssetCandidate("Librix-v1.0.0-armeabi-v7a.apk", "https://github.com/a/v7.apk", 18L),
      com.example.core.AppUpdateChecker.ApkAssetCandidate("Librix-v1.0.0-arm64-v8a.apk", "https://github.com/a/v8.apk", 20L)
    )
    val selected = checker.selectBestApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
    assertEquals("Librix-v1.0.0-arm64-v8a.apk", selected?.name)

    val fallbackUniversal = checker.selectBestApkAsset(
      listOf(
        com.example.core.AppUpdateChecker.ApkAssetCandidate("Librix-v1.0.0-x86.apk", "https://github.com/a/x86.apk", 22L),
        com.example.core.AppUpdateChecker.ApkAssetCandidate("Librix-v1.0.0-universal.apk", "https://github.com/a/u.apk", 30L)
      ),
      listOf("arm64-v8a")
    )
    assertEquals("Librix-v1.0.0-universal.apk", fallbackUniversal?.name)
  }

  @Test
  fun `sha256sums parser and file digest verification work accurately`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val checker = com.example.core.AppUpdateChecker
    val sampleFile = File(context.cacheDir, "sample_update.apk")
    sampleFile.writeText("librix-test-apk-bytes")
    val digest = checker.computeFileSha256Hex(sampleFile)
    val sums = """
      0000000000000000000000000000000000000000000000000000000000000000  other.apk
      ${digest.uppercase()} *Librix-v1.0.0-arm64-v8a.apk
    """.trimIndent()
    assertEquals(digest, checker.parseExpectedSha256(sums, "Librix-v1.0.0-arm64-v8a.apk"))
    assertNull(checker.parseExpectedSha256(sums, "missing.apk"))
    sampleFile.delete()
  }

  @Test
  fun `upload request encodes Bengali title and metadata headers safely`() {
    val uploadReq = com.example.network.ArchiveUploadRequest(
      fileUri = Uri.parse("content://example/book.pdf"),
      identifier = "bengali-test-book",
      title = "আমার সোনার\nবাংলা বই",
      mediaType = "texts",
      description = "প্রথম লাইন\nদ্বিতীয় লাইন",
      subjects = "বাংলা; সাহিত্য",
      creator = "রবীন্দ্রনাথ ঠাকুর",
      accessKey = "test-access",
      secretKey = "test-secret"
    )
    val dummyBody = okhttp3.RequestBody.create(null, ByteArray(0))
    val httpReq = com.example.network.ArchiveUploadManager.buildUploadRequest(
      request = uploadReq,
      cleanId = "bengali-test-book",
      fileName = "book.pdf",
      body = dummyBody
    )

    val titleHeader = httpReq.header("x-archive-meta-title")
    val descHeader = httpReq.header("x-archive-meta-description")
    val creatorHeader = httpReq.header("x-archive-meta-creator")
    val subjectHeader = httpReq.header("x-archive-meta-subject")

    assertNotNull(titleHeader)
    assertTrue(titleHeader!!.startsWith("uri(") && titleHeader.endsWith(")"))
    assertEquals(
      "uri(" + java.net.URLEncoder.encode("আমার সোনার বাংলা বই", "UTF-8").replace("+", "%20") + ")",
      titleHeader
    )
    assertTrue(descHeader!!.startsWith("uri(") && descHeader.endsWith(")"))
    assertTrue(creatorHeader!!.startsWith("uri(") && creatorHeader.endsWith(")"))
    assertTrue(subjectHeader!!.startsWith("uri(") && subjectHeader.endsWith(")"))
  }

  @Test
  fun `download storage check enforces buffer and reports clear error`() {
    val helper = com.example.download.DownloadIntegrityHelper
    val buffer = 8L * 1024L * 1024L
    assertTrue(
      helper.checkStorageSpace(requiredBytes = 10L * 1024L * 1024L, availableBytes = 20L * 1024L * 1024L, bufferBytes = buffer)
        is com.example.download.StorageCheckResult.Enough
    )
    val fail = helper.checkStorageSpace(requiredBytes = 10L * 1024L * 1024L, availableBytes = 12L * 1024L * 1024L, bufferBytes = buffer)
    assertTrue(fail is com.example.download.StorageCheckResult.Insufficient)
    assertTrue((fail as com.example.download.StorageCheckResult.Insufficient).message().contains("Not enough storage space"))
  }

  @Test
  fun `if-range validator prefers strong etag and detects remote changes`() {
    val helper = com.example.download.DownloadIntegrityHelper
    assertEquals("\"abc123\"", helper.selectIfRangeValidator("\"abc123\"", "Wed, 21 Oct 2015 07:28:00 GMT"))
    assertEquals("Wed, 21 Oct 2015 07:28:00 GMT", helper.selectIfRangeValidator("W/\"weak\"", "Wed, 21 Oct 2015 07:28:00 GMT"))
    assertNull(helper.selectIfRangeValidator("W/\"weak\"", null))

    assertEquals(12345L, helper.parseContentRangeTotal("bytes 100-999/12345"))
    assertNull(helper.parseContentRangeTotal("bytes 0-99/*"))

    assertFalse(helper.isRemoteChanged("\"v1\"", null, "\"v1\"", null, 1000L, "bytes 100-999/1000"))
    assertTrue(helper.isRemoteChanged("\"v1\"", null, "\"v2\"", null, 1000L, "bytes 100-999/1000"))
    assertTrue(helper.isRemoteChanged(null, "Mon, 01 Jan 2024 00:00:00 GMT", null, "Tue, 02 Jan 2024 00:00:00 GMT", 1000L, "bytes 100-999/1000"))
    assertTrue(helper.isRemoteChanged("\"v1\"", null, "\"v1\"", null, 1000L, "bytes 100-999/2048"))
  }

  @Test
  fun `parallel parts metadata tracks saved bytes merges atomically and cleans up`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val helper = com.example.download.DownloadIntegrityHelper
    val dir = File(context.cacheDir, "dl_parts_test").apply { deleteRecursively(); mkdirs() }
    val target = File(dir, "book.pdf")
    val part0 = helper.partFile(target, 0)
    val part1 = helper.partFile(target, 1)
    val payload0 = "hello ".toByteArray()
    val payload1 = "world!".toByteArray()
    val total = (payload0.size + payload1.size).toLong()

    helper.writePartsMeta(
      target,
      com.example.download.ParallelPartsMeta(totalBytes = total, threads = 2, etag = "\"e1\"", lastModified = null)
    )
    part0.writeBytes(payload0)
    part1.writeBytes(payload1.copyOf(3))
    assertEquals(payload0.size + 3L, helper.savedDownloadedBytes(target))
    assertEquals("\"e1\"", helper.readPartsMeta(target)?.etag)

    part1.writeBytes(payload1)
    val merged = helper.atomicMergeParts(listOf(part0, part1), helper.mergeTempFile(target), target, total)
    assertTrue(merged)
    assertEquals("hello world!", target.readText())
    assertFalse(helper.mergeTempFile(target).exists())

    helper.deletePartArtifacts(target)
    assertFalse(part0.exists())
    assertFalse(part1.exists())
    assertFalse(helper.partsMetaFile(target).exists())
    dir.deleteRecursively()
  }

  @Test
  fun `checksum verifier validates sha1 and md5 and catches mismatches`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val helper = com.example.download.DownloadIntegrityHelper
    val file = File(context.cacheDir, "checksum_test.bin")
    val content = "librix-integrity-check".toByteArray()
    file.writeBytes(content)

    val sha1 = java.security.MessageDigest.getInstance("SHA-1").digest(content).joinToString("") { "%02x".format(it) }
    val md5 = java.security.MessageDigest.getInstance("MD5").digest(content).joinToString("") { "%02x".format(it) }

    assertTrue(helper.verifyFileChecksum(file, md5, sha1) is com.example.download.ChecksumResult.Verified)
    assertTrue(helper.verifyFileChecksum(file, md5, null) is com.example.download.ChecksumResult.Verified)
    assertTrue(helper.verifyFileChecksum(file, null, null) is com.example.download.ChecksumResult.Skipped)
    assertTrue(
      helper.verifyFileChecksum(file, "00000000000000000000000000000000", null)
        is com.example.download.ChecksumResult.Mismatch
    )
    assertTrue(
      helper.verifyFileChecksum(file, md5, "0000000000000000000000000000000000000000")
        is com.example.download.ChecksumResult.Mismatch
    )
    file.delete()
  }

  @Test
  fun `ArchiveResponseParser handles edge cases, sha1, dark items, and user bookmarks`() {
    // 1. Search with excludeRestricted = false includes restricted items and applies safe defaults
    val searchJson = """
      {
        "response": {
          "numFound": 1,
          "start": 5,
          "docs": [
            {
              "identifier": "restricted_edge_item",
              "access-restricted-item": "true",
              "format": "Metadata"
            }
          ]
        }
      }
    """.trimIndent()
    val unfiltered = ArchiveResponseParser.parseSearchResponse(searchJson, excludeRestricted = false)
    assertEquals(1, unfiltered.items.size)
    assertEquals(5, unfiltered.start)
    assertTrue(unfiltered.items.first().isRestricted)
    assertEquals("restricted_edge_item", unfiltered.items.first().identifier)

    // 2. Metadata parses sha1, md5, hh:mm:ss length, dark flag, reviews, subjects
    val metaJson = """
      {
        "is_dark": true,
        "metadata": {
          "identifier": "dark_item",
          "title": "Dark Archive",
          "subject": ["history", "maps"],
          "collection": "americana"
        },
        "files": [
          {
            "name": "lecture.mp4",
            "format": "MPEG4",
            "size": "4096",
            "length": "01:02:03",
            "md5": "d41d8cd98f00b204e9800998ecf8427e",
            "sha1": "da39a3ee5e6b4b0d3255bfef95601890afd80709"
          }
        ],
        "reviews": [
          {"reviewer": "reader1", "reviewtitle": "Great", "reviewbody": "Useful scan", "stars": 5, "reviewdate": "2024-03-01"}
        ]
      }
    """.trimIndent()
    val meta = ArchiveResponseParser.parseItemMetadata("dark_item", metaJson)
    assertTrue(meta.isDark)
    assertEquals(listOf("history", "maps"), meta.subjects)
    assertEquals(listOf("americana"), meta.collections)
    assertEquals(1, meta.files.size)
    assertEquals("d41d8cd98f00b204e9800998ecf8427e", meta.files.first().md5)
    assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", meta.files.first().sha1)
    assertEquals(3723.0, meta.files.first().lengthSeconds ?: 0.0, 0.1)
    assertEquals(1, meta.reviews.size)
    assertEquals("Great", meta.reviews.first().title)

    // 3. Wayback availability missing snapshot & malformed CDX skipped safely
    val unavailable = ArchiveResponseParser.parseWaybackAvailability("https://example.org", "{}")
    assertFalse(unavailable.available)
    assertTrue(ArchiveResponseParser.parseWaybackCdx("""[["header"]]""").isEmpty())

    // 4. User bookmarks list parses object & array forms and skips blank identifiers
    val bookmarksJson = """
      {
        "bookmarks": [
          {"identifier": "fav_book_1", "title": "Favorite Book", "mediatype": "texts"},
          {"identifier": "   ", "title": "Invalid"}
        ]
      }
    """.trimIndent()
    val bookmarks = ArchiveResponseParser.parseUserBookmarksIdentifiers(bookmarksJson)
    assertEquals(1, bookmarks.size)
    assertEquals("fav_book_1", bookmarks.first().identifier)
    assertEquals("Favorite Book", bookmarks.first().title)
    assertEquals(1, ArchiveResponseParser.parseUserBookmarksIdentifiers("""[{"identifier":"arr_item"}]""").size)
  }

  @Test
  fun `ArchiveDeepLinkParser parses item, search, and wayback links accurately`() {
    val parser = com.example.core.ArchiveDeepLinkParser

    assertNull(parser.parse(null))
    assertNull(parser.parse(Uri.parse("ftp://archive.org/details/book1")))
    assertNull(parser.parse(Uri.parse("https://evil.example.com/details/book1")))
    assertNull(parser.parse(Uri.parse("https://archive.org/details/@someuser")))
    assertNull(parser.parse(Uri.parse("https://archive.org/about")))

    assertEquals(
      com.example.core.ArchiveDeepLink.ItemDetails("odyssey_1"),
      parser.parse(Uri.parse("https://archive.org/details/odyssey_1"))
    )
    assertEquals(
      com.example.core.ArchiveDeepLink.ItemDetails("track_42"),
      parser.parse(Uri.parse("https://www.archive.org/download/track_42/audio.mp3"))
    )
    assertEquals(
      com.example.core.ArchiveDeepLink.ItemDetails("film_99"),
      parser.parse(Uri.parse("http://archive.org/embed/film_99"))
    )
    assertEquals(
      com.example.core.ArchiveDeepLink.SearchQuery("bengali literature"),
      parser.parse(Uri.parse("https://archive.org/search?query=bengali%20literature"))
    )
    assertEquals(
      com.example.core.ArchiveDeepLink.SearchQuery("astronomy"),
      parser.parse(Uri.parse("https://archive.org/search?q=astronomy"))
    )

    val wayback = parser.parse(Uri.parse("https://web.archive.org/web/20230501120000/https://example.org/page"))
    assertTrue(wayback is com.example.core.ArchiveDeepLink.WaybackUrl)
    val wb = wayback as com.example.core.ArchiveDeepLink.WaybackUrl
    assertEquals("https://web.archive.org/web/20230501120000/https://example.org/page", wb.archivedUrl)
    assertTrue(wb.title.contains("example.org"))

    val waybackMinimal = parser.parse(Uri.parse("https://web.archive.org/web/20230501120000"))
    assertEquals("Archived Webpage", (waybackMinimal as? com.example.core.ArchiveDeepLink.WaybackUrl)?.title)
  }

  @Test
  fun `FormatUtils sanitizeFileName handles traversal, special chars, length cap, and blank names`() {
    assertEquals("report_2025.pdf", FormatUtils.sanitizeFileName("report_2025.pdf"))
    assertEquals("secret.txt", FormatUtils.sanitizeFileName("..\\..\\Windows\\secret.txt"))
    assertEquals("my_file__1_.pdf", FormatUtils.sanitizeFileName("my file (1).pdf"))
    assertEquals("hidden.cfg", FormatUtils.sanitizeFileName(".hidden.cfg"))
    assertEquals("a_b.tar.gz", FormatUtils.sanitizeFileName("a...b.tar.gz"))
    assertEquals("archive_file", FormatUtils.sanitizeFileName(""))
    assertEquals("archive_file", FormatUtils.sanitizeFileName("   "))
    assertEquals("archive_file", FormatUtils.sanitizeFileName("..."))
    assertEquals("archive_file", FormatUtils.sanitizeFileName("---___---"))
    assertEquals("archive_file", FormatUtils.sanitizeFileName("///\\\\"))
    assertEquals(120, FormatUtils.sanitizeFileName("a".repeat(200) + ".pdf").length)
  }

  @Test
  fun `EpubParser parses deeply nested unclosed HTML in linear time without hanging`() {
    val unclosedDivs = "<div>".repeat(800) +
      "<script>alert('bad')</script><style>.x{color:red}</style><head><title>Ignored</title></head>" +
      "<h1>Chapter &amp; Verse</h1>" +
      "<p>Hello &#x09AC;&#x09BE;&#x0982;&#x09B2;&#x09BE; &mdash; <i>italic</i> word &ldquo;quote&rdquo;." +
      "<p>Second unclosed paragraph with<br/>line break" +
      "<blockquote>A classic line</blockquote>"
    val startMs = System.currentTimeMillis()
    val blocks = com.example.reader.EpubParser.parseXhtmlBlocks(unclosedDivs)
    val elapsedMs = System.currentTimeMillis() - startMs

    assertTrue("Expected fast linear parse, took ${elapsedMs}ms", elapsedMs < 1000L)
    assertTrue(blocks.any { it.isHeading && it.text == "Chapter & Verse" })
    assertTrue(blocks.any { it.text.contains("বাংলা") && it.text.contains("—") && it.text.contains("“quote”") })
    assertTrue(blocks.any { it.text.contains("Second unclosed paragraph with\nline break") })
    assertTrue(blocks.any { it.isQuote && it.text == "A classic line" })
    assertFalse(blocks.any { it.text.contains("alert") || it.text.contains("Ignored") })
  }

  @Test
  fun `ReaderAnnotationStore persists strokes and inline text highlights accurately`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = com.example.reader.ReaderAnnotationStore
    val original = com.example.reader.BookAnnotations(
      strokes = listOf(
        com.example.reader.DrawingStroke(
          id = "s1",
          pageOrChapter = 2,
          tool = com.example.reader.AnnotationTool.HIGHLIGHTER,
          colorArgb = 0xFFFDE047L,
          strokeWidthFraction = 0.015f,
          alpha = 0.34f,
          points = listOf(
            com.example.reader.NormalizedPoint(0.1f, 0.2f),
            com.example.reader.NormalizedPoint(0.8f, 0.22f)
          )
        )
      ),
      textHighlights = listOf(
        com.example.reader.TextSpanHighlight(
          id = "h1",
          pageOrChapter = 1,
          blockIndex = 3,
          startOffset = 5,
          endOffset = 18,
          selectedText = "important line",
          colorArgb = 0xFF4ADE80L,
          style = com.example.reader.HighlightStyle.UNDERLINE,
          note = "Exam note"
        )
      )
    )
    assertTrue(store.saveSync(context.filesDir, "test_book", "sample.epub", original))
    val loaded = store.loadSync(context.filesDir, "test_book", "sample.epub")

    assertEquals(1, loaded.strokes.size)
    assertEquals("s1", loaded.strokes[0].id)
    assertEquals(com.example.reader.AnnotationTool.HIGHLIGHTER, loaded.strokes[0].tool)
    assertEquals(2, loaded.strokes[0].points.size)
    assertEquals(1, loaded.textHighlights.size)
    assertEquals(com.example.reader.HighlightStyle.UNDERLINE, loaded.textHighlights[0].style)
    assertEquals("Exam note", loaded.textHighlights[0].note)

    store.fileFor(context.filesDir, "test_book", "sample.epub").delete()
  }

  @Test
  fun `ArchiveResponseParser parseItemReviews handles wrapper, array, string stars, and createdate`() {
    val wrappedJson = """
      {
        "reviews": [
          {
            "reviewer": "alice",
            "reviewtitle": "<b>Superb</b>",
            "reviewbody": "Must read",
            "stars": "4.5",
            "createdate": "2025-01-15 10:20:30"
          },
          {
            "reviewer": "bob",
            "reviewtitle": "Good scan",
            "reviewbody": "Clean pages",
            "stars": 5,
            "reviewdate": "2025-02-01"
          }
        ]
      }
    """.trimIndent()
    val parsed = ArchiveResponseParser.parseItemReviews(wrappedJson)
    assertEquals(2, parsed.size)
    assertEquals("bob", parsed[0].reviewer)
    assertEquals(5, parsed[0].stars)
    assertEquals("alice", parsed[1].reviewer)
    assertEquals("Superb", parsed[1].title)
    assertEquals(4, parsed[1].stars)
    assertEquals("2025-01-15", parsed[1].date)

    val arrayJson = """[{"reviewer":"c","reviewbody":"Nice","stars":"3"}]"""
    assertEquals(1, ArchiveResponseParser.parseItemReviews(arrayJson).size)
  }

  @Test
  fun `FormatUtils isArchiveHost allows only archive org and subdomains`() {
    assertTrue(FormatUtils.isArchiveHost("archive.org"))
    assertTrue(FormatUtils.isArchiveHost("ARCHIVE.ORG."))
    assertTrue(FormatUtils.isArchiveHost("ia801234.us.archive.org"))
    assertTrue(FormatUtils.isArchiveHost("web.archive.org"))
    assertFalse(FormatUtils.isArchiveHost("evilarchive.org"))
    assertFalse(FormatUtils.isArchiveHost("archive.org.evil.com"))
    assertFalse(FormatUtils.isArchiveHost("api.github.com"))
    assertFalse(FormatUtils.isArchiveHost(""))
  }

  @Test
  fun `ArchiveCookieInterceptor scopes cookies to HTTPS archive org hosts only`() {
    val interceptor = com.example.network.NetworkModule.ArchiveCookieInterceptor {
      { "logged-in-user=test%40example.com; logged-in-sig=abc" }
    }

    fun execute(url: String, existingCookie: String? = null): okhttp3.Request {
      var seen: okhttp3.Request? = null
      val reqBuilder = okhttp3.Request.Builder().url(url)
      if (existingCookie != null) reqBuilder.header("Cookie", existingCookie)
      val req = reqBuilder.build()
      val client = okhttp3.OkHttpClient.Builder()
        .addInterceptor(interceptor)
        .addInterceptor { chain ->
          seen = chain.request()
          okhttp3.Response.Builder()
            .request(chain.request())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(okhttp3.ResponseBody.create(null, ""))
            .build()
        }
        .build()
      client.newCall(req).execute().close()
      return seen!!
    }

    assertEquals(
      "logged-in-user=test%40example.com; logged-in-sig=abc",
      execute("https://archive.org/metadata/sample").header("Cookie")
    )
    assertEquals(
      "logged-in-user=test%40example.com; logged-in-sig=abc",
      execute("https://ia801234.us.archive.org/1/items/sample/file.mp4").header("Cookie")
    )
    assertEquals(
      "custom=1",
      execute("https://archive.org/metadata/sample", existingCookie = "custom=1").header("Cookie")
    )
    assertNull(execute("http://archive.org/metadata/sample").header("Cookie"))
    assertNull(execute("https://archive.org:8443/metadata/sample").header("Cookie"))
    assertNull(execute("https://api.github.com/repos/nihabali/librix").header("Cookie"))
    assertNull(execute("https://evilarchive.org/metadata/sample").header("Cookie"))
  }
}
