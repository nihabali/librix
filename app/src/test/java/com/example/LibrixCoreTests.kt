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
  fun `parseItemMetadata extracts files and excludes private files`() {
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
          {"name": "secret.pdf", "format": "PDF", "size": "512", "private": "true"}
        ]
      }
    """.trimIndent()

    val meta = ArchiveResponseParser.parseItemMetadata("sample_audio", json)
    assertEquals("Sample Audio", meta.title)
    assertEquals(1, meta.files.size)
    assertTrue(meta.files.first().isAudio)
    assertEquals(200.0, meta.files.first().lengthSeconds ?: 0.0, 0.1)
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
}
