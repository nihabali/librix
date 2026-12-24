package com.example

import com.example.domain.model.ArchiveFile
import com.example.ui.screens.FileCategoryFilter
import com.example.ui.screens.FileSortOption
import com.example.ui.screens.buildFileIndex
import com.example.ui.screens.filterIndexedFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemFilesFilterTest {

  private fun generateLargeFileList(count: Int): List<ArchiveFile> {
    val templates = listOf(
      Triple("chapter_%04d.pdf", "Text PDF", 1_500_000L),
      Triple("book_%04d.epub", "EPUB", 800_000L),
      Triple("track_%04d.mp3", "VBR MP3", 4_200_000L),
      Triple("clip_%04d.mp4", "h.264", 12_000_000L),
      Triple("scan_%04d.jpg", "JPEG", 350_000L),
      Triple("meta_%04d.xml", "Metadata", 12_000L)
    )
    return List(count) { idx ->
      val (pattern, format, baseSize) = templates[idx % templates.size]
      ArchiveFile(
        name = pattern.format(idx),
        format = format,
        sizeBytes = baseSize + (idx * 17L),
        source = "original",
        title = if (idx % 3 == 0) "Archive Entry $idx" else null,
        track = null,
        lengthSeconds = null,
        md5 = null
      )
    }
  }

  @Test
  fun largeFileList_indexFilterAndSort_areAccurateAndFast() {
    val files = generateLargeFileList(2_400)
    val startIndex = System.nanoTime()
    val indexed = buildFileIndex(files)
    val indexMs = (System.nanoTime() - startIndex) / 1_000_000L

    assertEquals(2_400, indexed.size)

    val startFilter = System.nanoTime()
    val pdfs = filterIndexedFiles(indexed, query = "", category = FileCategoryFilter.PDF, sortOption = FileSortOption.SIZE_DESC)
    val mp3Match = filterIndexedFiles(indexed, query = "track_012", category = FileCategoryFilter.AUDIO, sortOption = FileSortOption.NAME_ASC)
    val titleMatch = filterIndexedFiles(indexed, query = "entry 1200", category = FileCategoryFilter.ALL, sortOption = FileSortOption.FORMAT)
    val filterMs = (System.nanoTime() - startFilter) / 1_000_000L

    assertEquals(400, pdfs.size)
    assertTrue(pdfs.first().sizeBytes >= pdfs.last().sizeBytes)
    assertTrue(mp3Match.isNotEmpty())
    assertTrue(mp3Match.all { it.name.contains("track_012") && it.isAudio })
    assertEquals(1, titleMatch.size)
    assertEquals(1200, titleMatch.first().title?.substringAfterLast(' ')?.toInt())

    // Ensure indexing + 3 filter/sort passes over 2,400 files complete quickly
    assertTrue("Expected fast index/filter (<1000ms), got index=${indexMs}ms filter=${filterMs}ms", indexMs + filterMs < 1_000L)
  }
}
