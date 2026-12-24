package com.example

import com.example.reader.AnnotationTool
import com.example.reader.BookAnnotations
import com.example.reader.DrawingStroke
import com.example.reader.EpubArchiveServer
import com.example.reader.EpubBlock
import com.example.reader.EpubChapter
import com.example.reader.EpubLoadException
import com.example.reader.EpubParser
import com.example.reader.HighlightStyle
import com.example.reader.NormalizedPoint
import com.example.reader.ReaderAnnotationStore
import com.example.reader.TextSpanHighlight
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EpubWebViewReaderTest {

  private fun createTempEpub(entries: Map<String, ByteArray>): File {
    val file = File.createTempFile("librix_test_", ".epub")
    file.deleteOnExit()
    ZipOutputStream(FileOutputStream(file)).use { zip ->
      entries.forEach { (name, data) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(data)
        zip.closeEntry()
      }
    }
    return file
  }

  private fun containerXml(opfPath: String = "OEBPS/content.opf") =
    """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/></rootfiles></container>"""
      .toByteArray(Charsets.UTF_8)

  @Test
  fun `image-only and SVG cover EPUB keeps every spine chapter`() = runTest {
    val opf = """
      <?xml version="1.0"?>
      <package xmlns="http://www.idpf.org/2007/opf">
        <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
          <dc:title>Illustrated Atlas</dc:title>
          <dc:creator>Cartographer</dc:creator>
        </metadata>
        <manifest>
          <item id="cover" href="cover.xhtml" media-type="application/xhtml+xml"/>
          <item id="p1" href="page%201.xhtml" media-type="application/xhtml+xml"/>
          <item id="img1" href="images/map+1.png" media-type="image/png"/>
        </manifest>
        <spine>
          <itemref idref="cover"/>
          <itemref idref="p1"/>
        </spine>
      </package>
    """.trimIndent().toByteArray(Charsets.UTF_8)

    val svgCover = """<html xmlns="http://www.w3.org/1999/xhtml"><body><svg viewBox="0 0 100 100"><rect width="100" height="100"/></svg></body></html>"""
      .toByteArray(Charsets.UTF_8)
    val imgPage = """<html xmlns="http://www.w3.org/1999/xhtml"><body><img src="images/map+1.png" alt="Map"/></body></html>"""
      .toByteArray(Charsets.UTF_8)

    val epub = createTempEpub(
      mapOf(
        "META-INF/container.xml" to containerXml(),
        "OEBPS/content.opf" to opf,
        "OEBPS/cover.xhtml" to svgCover,
        "OEBPS/page 1.xhtml" to imgPage,
        "OEBPS/images/map+1.png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
      )
    )

    val res = EpubParser.parse(epub)
    assertTrue("Image-only EPUB must succeed, got ${res.exceptionOrNull()}", res.isSuccess)
    val book = res.getOrThrow()
    assertEquals(2, book.chapters.size)
    assertEquals("Cover", book.chapters[0].title)
    assertEquals("OEBPS/page 1.xhtml", book.chapters[1].normalizedPath)
    assertFalse(book.chapters[0].hasText)
    assertFalse(book.chapters[1].hasText)

    EpubArchiveServer(epub).use { server ->
      // Percent-encoded space and literal '+' must resolve properly
      val pageResp = server.intercept("https", "epub.local", "/OEBPS/page%201.xhtml")
      assertEquals(200, pageResp.statusCode)
      assertTrue(pageResp.responseHeaders["Content-Security-Policy"]?.contains("script-src 'none'") == true)

      val imgResp = server.intercept("https", "epub.local", "/OEBPS/images/map+1.png")
      assertEquals(200, imgResp.statusCode)
      assertEquals("image/png", imgResp.mimeType)

      // External host MUST be blocked
      val extResp = server.intercept("https", "evil.example", "/tracker.png")
      assertEquals(403, extResp.statusCode)

      // Path traversal MUST be rejected
      val traversal = server.intercept("https", "epub.local", "/OEBPS/../../etc/passwd")
      assertEquals(404, traversal.statusCode)
      assertNull(EpubArchiveServer.sanitizeRequestPath("/../secret.txt"))
    }
    epub.delete()
  }

  @Test
  fun `sanitizer strips scripts, inline handlers, javascript URLs, and untrusted meta refresh`() {
    val dirty = """
      <html xmlns="http://www.w3.org/1999/xhtml">
        <head>
          <meta http-equiv="refresh" content="0;url=https://evil.example"/>
          <meta http-equiv="Content-Security-Policy" content="script-src *"/>
          <script>alert('xss')</script>
        </head>
        <body onload="steal()">
          <p onclick="bad()">Safe <b>text</b></p>
          <a href="javascript:alert(1)">Bad link</a>
          <a href="#fn1">Footnote</a>
          <img src="pic.png" onerror="boom()"/>
          <script src="https://evil.example/a.js"/>
        </body>
      </html>
    """.trimIndent()

    val clean = EpubArchiveServer.sanitizeHtmlOrXhtml(dirty)
    assertFalse(clean.contains("<script", ignoreCase = true))
    assertFalse(clean.contains("alert(", ignoreCase = true))
    assertFalse(clean.contains("onload=", ignoreCase = true))
    assertFalse(clean.contains("onclick=", ignoreCase = true))
    assertFalse(clean.contains("onerror=", ignoreCase = true))
    assertFalse(clean.contains("javascript:", ignoreCase = true))
    assertFalse(clean.contains("http-equiv=\"refresh\"", ignoreCase = true))
    assertFalse(clean.contains("http-equiv=\"Content-Security-Policy\"", ignoreCase = true))
    assertTrue(clean.contains("Safe <b>text</b>"))
    assertTrue(clean.contains("href=\"#fn1\""))
    assertTrue(clean.contains("src=\"pic.png\""))
  }

  @Test
  fun `non-UTF-8 windows-1252 and UTF-16LE chapters decode properly`() {
    val win1252Bytes = "<?xml version=\"1.0\" encoding=\"windows-1252\"?><p>Café — “quoted”</p>"
      .toByteArray(Charset.forName("windows-1252"))
    val decoded1252 = EpubArchiveServer.decodeBytesWithEncoding(win1252Bytes, "xhtml")
    assertTrue("Expected Café in decoded text, got: ${decoded1252.text}", decoded1252.text.contains("Café"))
    assertTrue(decoded1252.text.contains("“quoted”"))

    val bomUtf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
      "<p>বাংলা বই</p>".toByteArray(Charsets.UTF_16LE)
    val decoded16 = EpubArchiveServer.decodeBytesWithEncoding(bomUtf16Le, "xhtml")
    assertEquals("UTF-16LE", decoded16.charsetName)
    assertTrue(decoded16.text.contains("বাংলা বই"))
  }

  @Test
  fun `invalid zip throws InvalidZip while DRM throws DrmProtected and font obfuscation passes`() = runTest {
    val notAZip = File.createTempFile("librix_bad_", ".epub")
    notAZip.deleteOnExit()
    notAZip.writeText("<html><body>403 Forbidden</body></html>")
    val badRes = EpubParser.parse(notAZip)
    assertTrue(badRes.exceptionOrNull() is EpubLoadException.InvalidZip)
    notAZip.delete()

    val basicOpf = """
      <package xmlns="http://www.idpf.org/2007/opf">
        <metadata><dc:title xmlns:dc="http://purl.org/dc/elements/1.1/">DRM Test</dc:title></metadata>
        <manifest><item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/></manifest>
        <spine><itemref idref="c1"/></spine>
      </package>
    """.trimIndent().toByteArray(Charsets.UTF_8)
    val ch1 = """<html><body><p>Hello</p></body></html>""".toByteArray(Charsets.UTF_8)

    // Real DRM (rights.xml)
    val drmRightsEpub = createTempEpub(
      mapOf(
        "META-INF/container.xml" to containerXml(),
        "META-INF/rights.xml" to "<rights/>".toByteArray(),
        "OEBPS/content.opf" to basicOpf,
        "OEBPS/ch1.xhtml" to ch1
      )
    )
    assertTrue(EpubParser.parse(drmRightsEpub).exceptionOrNull() is EpubLoadException.DrmProtected)
    drmRightsEpub.delete()

    // Real DRM (encrypted XHTML entry)
    val encContentXml = """
      <encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
        <enc:EncryptedData>
          <enc:EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes128-cbc"/>
          <enc:CipherData><enc:CipherReference URI="OEBPS/ch1.xhtml"/></enc:CipherData>
        </enc:EncryptedData>
      </encryption>
    """.trimIndent().toByteArray()
    val drmEncEpub = createTempEpub(
      mapOf(
        "META-INF/container.xml" to containerXml(),
        "META-INF/encryption.xml" to encContentXml,
        "OEBPS/content.opf" to basicOpf,
        "OEBPS/ch1.xhtml" to ch1
      )
    )
    assertTrue(EpubParser.parse(drmEncEpub).exceptionOrNull() is EpubLoadException.DrmProtected)
    drmEncEpub.delete()

    // Benign IDPF font obfuscation MUST succeed
    val encFontXml = """
      <encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
        <enc:EncryptedData>
          <enc:EncryptionMethod Algorithm="http://www.idpf.org/2008/embedding"/>
          <enc:CipherData><enc:CipherReference URI="OEBPS/fonts/body.otf"/></enc:CipherData>
        </enc:EncryptedData>
      </encryption>
    """.trimIndent().toByteArray()
    val fontObfEpub = createTempEpub(
      mapOf(
        "META-INF/container.xml" to containerXml(),
        "META-INF/encryption.xml" to encFontXml,
        "OEBPS/content.opf" to basicOpf,
        "OEBPS/ch1.xhtml" to ch1
      )
    )
    assertTrue(EpubParser.parse(fontObfEpub).isSuccess)
    fontObfEpub.delete()
  }

  @Test
  fun `annotations and bookmarks migrate cleanly by chapterHref when indexes shift`() {
    val newSpine = listOf(
      EpubChapter(0, "Cover", "cover.xhtml", emptyList(), "OEBPS/cover.xhtml"),
      EpubChapter(1, "Intro", "intro.xhtml", listOf(EpubBlock("Welcome")), "OEBPS/intro.xhtml"),
      EpubChapter(2, "Chapter 1", "ch1.xhtml", listOf(EpubBlock("Main text")), "OEBPS/ch1.xhtml")
    )

    val oldAnnotations = BookAnnotations(
      strokes = listOf(
        DrawingStroke(
          id = "st1",
          pageOrChapter = 0, // was index 0 before cover/intro were kept!
          tool = AnnotationTool.PEN,
          colorArgb = 0xFF1F2937L,
          strokeWidthFraction = 0.01f,
          alpha = 1f,
          points = listOf(NormalizedPoint(0.2f, 0.3f)),
          chapterHref = "OEBPS/ch1.xhtml"
        )
      ),
      textHighlights = listOf(
        TextSpanHighlight(
          id = "hl1",
          pageOrChapter = 0,
          blockIndex = 0,
          startOffset = 0,
          endOffset = 9,
          selectedText = "Main text",
          colorArgb = 0xFFFDE047L,
          style = HighlightStyle.BACKGROUND,
          chapterHref = "OEBPS/ch1.xhtml"
        )
      ),
      lastChapterHref = "OEBPS/ch1.xhtml",
      bookmarkHrefs = mapOf(
        ReaderAnnotationStore.bookmarkKey(0, "Chapter 1") to "OEBPS/ch1.xhtml"
      )
    )

    val json = ReaderAnnotationStore.serialize(oldAnnotations)
    val roundTripped = ReaderAnnotationStore.deserialize(json)
    assertEquals("OEBPS/ch1.xhtml", roundTripped.lastChapterHref)

    val (migrated, changed) = ReaderAnnotationStore.migrateToChapters(roundTripped, newSpine)
    assertTrue(changed)
    assertEquals(2, migrated.strokes.first().pageOrChapter)
    assertEquals(2, migrated.textHighlights.first().pageOrChapter)

    val resolvedBmIdx = ReaderAnnotationStore.resolveBookmarkChapterIndex(
      bookmarkId = 99L,
      pageOrChapter = 0,
      positionLabel = "Chapter 1",
      annotations = migrated,
      chapters = newSpine
    )
    assertEquals(2, resolvedBmIdx)
  }

  @Test
  fun `EpubArchiveServer serves MIME types correctly and sanitizes CSS`() {
    assertEquals("application/xhtml+xml", EpubArchiveServer.mimeTypeForExtension("xhtml"))
    assertEquals("image/svg+xml", EpubArchiveServer.mimeTypeForExtension("svg"))
    assertEquals("font/woff2", EpubArchiveServer.mimeTypeForExtension("woff2"))
    assertEquals("text/css", EpubArchiveServer.mimeTypeForExtension("css"))

    val dirtyCss = "@charset \"ISO-8859-1\"; body { width: expression(alert(1)); background: url(javascript:x); }"
    val cleanCss = EpubArchiveServer.sanitizeCss(dirtyCss)
    assertFalse(cleanCss.contains("expression(", ignoreCase = true))
    assertFalse(cleanCss.contains("javascript:", ignoreCase = true))
    assertFalse(cleanCss.contains("@charset", ignoreCase = true))
  }
}
