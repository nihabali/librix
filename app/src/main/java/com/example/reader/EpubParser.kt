package com.example.reader

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.net.URLDecoder
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import kotlin.coroutines.coroutineContext

sealed class EpubLoadException(message: String, cause: Throwable? = null) : Exception(message, cause) {
  class InvalidZip(
    message: String = "This EPUB file is incomplete or not a valid ZIP archive.",
    cause: Throwable? = null
  ) : EpubLoadException(message, cause)

  class DrmProtected(
    message: String = "This EPUB is DRM-encrypted and cannot be opened in Librix. Please read it with an authorized reader app."
  ) : EpubLoadException(message)

  class CorruptArchive(
    message: String = "This EPUB archive is corrupted or missing required book metadata.",
    cause: Throwable? = null
  ) : EpubLoadException(message, cause)

  class RestrictedAccess(
    val httpCode: Int = 403,
    message: String = "This book is restricted or borrow-only on Internet Archive (HTTP $httpCode). Sign in or borrow it on archive.org."
  ) : EpubLoadException(message)

  class NoChapters(
    message: String = "No readable chapters were found inside this EPUB."
  ) : EpubLoadException(message)
}

data class EpubBlock(
  val text: String,
  val isHeading: Boolean = false,
  val isQuote: Boolean = false
)

data class EpubChapter(
  val index: Int,
  val title: String,
  val href: String,
  val blocks: List<EpubBlock>,
  val normalizedPath: String = href.substringBefore('#').trimStart('/')
) {
  val hasText: Boolean get() = blocks.isNotEmpty()

  val estimatedMinutes: Int by lazy {
    val words = blocks.sumOf { b ->
      var count = 0
      var inWord = false
      for (ch in b.text) {
        if (ch.isWhitespace()) {
          inWord = false
        } else if (!inWord) {
          inWord = true
          count++
        }
      }
      count
    }
    ((words + 199) / 200).coerceAtLeast(1)
  }
}

data class EpubBook(
  val title: String,
  val creator: String,
  val chapters: List<EpubChapter>,
  val opfDir: String = "",
  val coverPath: String? = null
)

object EpubParser {

  private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024 // 8 MB safety cap per XHTML entry
  private val SKIP_TAGS = setOf("script", "style", "head", "title", "noscript", "svg")
  private val BLOCK_BREAK_TAGS = setOf(
    "div", "section", "article", "header", "footer", "nav", "aside", "main",
    "tr", "td", "th", "dt", "dd", "figure", "figcaption", "table", "tbody", "thead"
  )
  private val HEADING_TAGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")

  suspend fun parse(
    epubFile: File,
    onProgress: (percent: Int, message: String) -> Unit = { _, _ -> }
  ): Result<EpubBook> = withContext(Dispatchers.IO) {
    runCatching {
      onProgress(5, "Opening EPUB archive…")
      if (!EpubArchiveServer.isValidZipFile(epubFile)) {
        throw EpubLoadException.InvalidZip()
      }

      val zip = try {
        ZipFile(epubFile)
      } catch (ze: ZipException) {
        throw EpubLoadException.InvalidZip(cause = ze)
      } catch (t: Throwable) {
        throw EpubLoadException.CorruptArchive(
          message = "Unable to open this EPUB archive. The file may be damaged.",
          cause = t
        )
      }

      zip.use { archive ->
        val entriesIndex = try {
          buildEntriesIndex(archive)
        } catch (t: Throwable) {
          throw EpubLoadException.CorruptArchive(cause = t)
        }

        if (entriesIndex.isEmpty()) {
          throw EpubLoadException.CorruptArchive("This EPUB archive is empty or damaged.")
        }

        if (EpubArchiveServer.detectDrm(archive, entriesIndex)) {
          throw EpubLoadException.DrmProtected()
        }

        val containerXml = readEntryText(archive, entriesIndex, "META-INF/container.xml")
        val opfPath = containerXml?.let { runCatching { extractOpfPath(it) }.getOrNull() }
          ?: entriesIndex.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
          ?: throw EpubLoadException.CorruptArchive("Invalid EPUB: missing OPF package descriptor.")

        val normalizedOpfPath = normalizeZipPath(opfPath)
        val opfDir = normalizedOpfPath.substringBeforeLast('/', "")
        val opfXml = readEntryText(archive, entriesIndex, normalizedOpfPath)
          ?: throw EpubLoadException.CorruptArchive("Invalid EPUB: unable to read book package file.")

        onProgress(12, "Reading book metadata…")
        val opf = parseOpf(opfXml)
        val ncxTitles = parseNcxTitles(archive, entriesIndex, opf, opfDir)
        val navTitles = if (ncxTitles.isEmpty() || opf.navHref != null) {
          parseNavTitles(archive, entriesIndex, opf, opfDir)
        } else {
          emptyMap()
        }
        val tocTitles = ncxTitles + navTitles

        val spineTargets = if (opf.spineIds.isNotEmpty()) {
          opf.spineIds.mapNotNull { idRef -> opf.manifest[idRef] }
        } else {
          // Fallback for malformed OPFs: include XHTML/HTML entries sorted by path
          entriesIndex.keys
            .filter {
              it.endsWith(".xhtml", ignoreCase = true) ||
                it.endsWith(".html", ignoreCase = true) ||
                it.endsWith(".htm", ignoreCase = true) ||
                it.endsWith(".xht", ignoreCase = true)
            }
            .sorted()
        }

        val total = spineTargets.size.coerceAtLeast(1)
        val chapters = mutableListOf<EpubChapter>()

        spineTargets.forEachIndexed { idx, rawHref ->
          coroutineContext.ensureActive()
          val cleanHref = rawHref.substringBefore('#').trim()
          if (cleanHref.isBlank()) return@forEachIndexed

          val fullPath = if (opfDir.isBlank() || cleanHref.startsWith("/")) {
            cleanHref
          } else {
            "$opfDir/$cleanHref"
          }
          val normalizedPath = normalizeZipPath(fullPath)
          val resolvedEntryPath = findEntryPath(entriesIndex, normalizedPath)
            ?: findEntryPath(entriesIndex, normalizeZipPath(cleanHref))
            ?: return@forEachIndexed

          val xhtml = readEntryText(archive, entriesIndex, resolvedEntryPath)
            ?: return@forEachIndexed

          // Always keep the spine item even if it contains only images/SVGs/dividers (no text).
          val blocks = parseXhtmlBlocks(xhtml)
          val hasVisualMedia = hasImageOrSvg(xhtml)

          val fallbackTitle = blocks.firstOrNull { it.isHeading }?.text?.take(72)
            ?: deriveFallbackTitle(cleanHref, chapters.size + 1, hasVisualMedia)
          val chapterTitle = tocTitles[normalizeZipPath(cleanHref)]
            ?: tocTitles[resolvedEntryPath]
            ?: tocTitles[normalizedPath]
            ?: tocTitles[cleanHref.substringAfterLast('/')]
            ?: fallbackTitle

          chapters.add(
            EpubChapter(
              index = chapters.size,
              title = chapterTitle,
              href = rawHref,
              blocks = blocks,
              normalizedPath = resolvedEntryPath
            )
          )

          if (idx == 0 || idx == total - 1 || idx % 2 == 0) {
            val pct = 15 + ((idx + 1) * 80 / total)
            onProgress(pct.coerceIn(15, 96), "Indexing chapter ${idx + 1} of $total…")
          }
        }

        if (chapters.isEmpty()) {
          throw EpubLoadException.NoChapters()
        }

        val coverPath = opf.coverHref?.let { rawCover ->
          val full = if (opfDir.isBlank() || rawCover.startsWith("/")) rawCover else "$opfDir/$rawCover"
          findEntryPath(entriesIndex, normalizeZipPath(full))
            ?: findEntryPath(entriesIndex, normalizeZipPath(rawCover))
        }

        onProgress(100, "Ready")
        EpubBook(
          title = opf.title.ifBlank { epubFile.nameWithoutExtension },
          creator = opf.creator.ifBlank { "Internet Archive" },
          chapters = chapters,
          opfDir = opfDir,
          coverPath = coverPath
        )
      }
    }
  }

  /**
   * Matches a chapter href (raw, relative, percent-encoded, or fragment-suffixed) to a spine index.
   */
  fun resolveChapterIndexByHref(
    chapters: List<EpubChapter>,
    rawHref: String,
    baseZipPath: String = ""
  ): Int? {
    val clean = rawHref.substringBefore('#').substringBefore('?').trim()
    if (clean.isEmpty() || chapters.isEmpty()) return null
    val decoded = safeUrlDecode(clean)
    val normRaw = normalizeZipPath(decoded)
    val normResolved = if (baseZipPath.isNotBlank()) {
      EpubArchiveServer.resolveRelativePath(baseZipPath, decoded)
    } else {
      null
    }

    // 1. Exact normalized zip path match
    if (normResolved != null) {
      chapters.indexOfFirst {
        it.normalizedPath.equals(normResolved, ignoreCase = true)
      }.takeIf { it >= 0 }?.let { return it }
    }
    chapters.indexOfFirst {
      it.normalizedPath.equals(normRaw, ignoreCase = true) ||
        normalizeZipPath(it.href.substringBefore('#')).equals(normRaw, ignoreCase = true)
    }.takeIf { it >= 0 }?.let { return it }

    // 2. Suffix match (e.g. "ch1.xhtml" matching "OEBPS/ch1.xhtml")
    val suffixTarget = "/${normRaw.lowercase()}"
    chapters.indexOfFirst {
      it.normalizedPath.lowercase().endsWith(suffixTarget) ||
        normalizeZipPath(it.href.substringBefore('#')).equals(normRaw, ignoreCase = true)
    }.takeIf { it >= 0 }?.let { return it }

    // 3. Unique basename fallback
    val base = normRaw.substringAfterLast('/')
    if (base.isNotEmpty()) {
      val matches = chapters.filter {
        it.normalizedPath.substringAfterLast('/').equals(base, ignoreCase = true) ||
          it.href.substringBefore('#').substringAfterLast('/').equals(base, ignoreCase = true)
      }
      if (matches.size == 1) return matches.first().index
    }
    return null
  }

  private fun hasImageOrSvg(xhtml: String): Boolean {
    return indexOfIgnoreCase(xhtml, "<img", 0) >= 0 ||
      indexOfIgnoreCase(xhtml, "<svg", 0) >= 0 ||
      indexOfIgnoreCase(xhtml, "<image", 0) >= 0
  }

  private fun deriveFallbackTitle(href: String, fallbackNum: Int, hasVisualMedia: Boolean): String {
    val stem = href.substringAfterLast('/').substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim()
    return when {
      stem.contains("cover", ignoreCase = true) -> "Cover"
      hasVisualMedia && stem.equals("title", ignoreCase = true) -> "Title Page"
      hasVisualMedia -> "Page $fallbackNum"
      else -> "Chapter $fallbackNum"
    }
  }

  private data class OpfInfo(
    val title: String,
    val creator: String,
    val manifest: Map<String, String>,
    val spineIds: List<String>,
    val tocId: String?,
    val navHref: String?,
    val coverHref: String?
  )

  private fun buildEntriesIndex(zip: ZipFile): Map<String, ZipEntry> {
    val map = LinkedHashMap<String, ZipEntry>()
    val e = zip.entries()
    while (e.hasMoreElements()) {
      val entry = e.nextElement()
      if (!entry.isDirectory) {
        val norm = normalizeZipPath(entry.name.replace('\\', '/'))
        map[norm] = entry
      }
    }
    return map
  }

  private fun extractOpfPath(containerXml: String): String? {
    val parser = newParser(containerXml)
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG &&
        parser.name.substringAfter(':').equals("rootfile", ignoreCase = true)
      ) {
        val fullPath = parser.getAttributeValue(null, "full-path")
        if (!fullPath.isNullOrBlank()) {
          return safeUrlDecode(fullPath.trim())
        }
      }
      event = parser.next()
    }
    return null
  }

  private fun parseOpf(opfXml: String): OpfInfo {
    var title = ""
    var creator = ""
    val manifest = mutableMapOf<String, String>()
    val spine = mutableListOf<String>()
    var tocId: String? = null
    var navHref: String? = null
    var coverId: String? = null
    var coverHref: String? = null

    runCatching {
      val parser = newParser(opfXml)
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          when (parser.name.substringAfter(':').lowercase()) {
            "title" -> if (title.isBlank()) title = parser.safeNextText()
            "creator" -> if (creator.isBlank()) creator = parser.safeNextText()
            "meta" -> {
              if (parser.getAttributeValue(null, "name").equals("cover", ignoreCase = true)) {
                val content = parser.getAttributeValue(null, "content")?.trim()
                if (!content.isNullOrBlank()) coverId = content
              }
            }
            "item" -> {
              val id = parser.getAttributeValue(null, "id")
              val href = parser.getAttributeValue(null, "href")
              val properties = parser.getAttributeValue(null, "properties").orEmpty()
              if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
                val decoded = safeUrlDecode(href.trim())
                manifest[id] = decoded
                val props = properties.split(' ')
                if (props.any { it.equals("nav", ignoreCase = true) }) {
                  navHref = decoded
                }
                if (props.any { it.equals("cover-image", ignoreCase = true) }) {
                  coverHref = decoded
                }
              }
            }
            "spine" -> tocId = parser.getAttributeValue(null, "toc")
            "itemref" -> {
              val idRef = parser.getAttributeValue(null, "idref")
              if (!idRef.isNullOrBlank()) spine.add(idRef)
            }
          }
        }
        event = parser.next()
      }
    }
    if (coverHref == null && coverId != null) {
      coverHref = manifest[coverId]
    }
    return OpfInfo(title.trim(), creator.trim(), manifest, spine, tocId, navHref, coverHref)
  }

  private fun parseNcxTitles(
    zip: ZipFile,
    entriesIndex: Map<String, ZipEntry>,
    opf: OpfInfo,
    opfDir: String
  ): Map<String, String> {
    val ncxHref = opf.tocId?.let { opf.manifest[it] }
      ?: opf.manifest.values.firstOrNull { it.endsWith(".ncx", ignoreCase = true) }
      ?: return emptyMap()
    val fullNcxPath = normalizeZipPath(if (opfDir.isBlank()) ncxHref else "$opfDir/$ncxHref")
    val ncxXml = readEntryText(zip, entriesIndex, fullNcxPath) ?: return emptyMap()

    val map = mutableMapOf<String, String>()
    runCatching {
      val parser = newParser(ncxXml)
      var currentLabel = ""
      var inNavLabel = false

      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            when (parser.name.substringAfter(':').lowercase()) {
              "navlabel" -> {
                inNavLabel = true
                currentLabel = ""
              }
              "text" -> if (inNavLabel) currentLabel = parser.safeNextText().trim()
              "content" -> {
                val src = parser.getAttributeValue(null, "src")?.substringBefore('#')
                if (!src.isNullOrBlank() && currentLabel.isNotBlank()) {
                  val decoded = safeUrlDecode(src)
                  val norm = normalizeZipPath(decoded)
                  map[norm] = currentLabel
                  map.putIfAbsent(norm.substringAfterLast('/'), currentLabel)
                }
              }
            }
          }
          XmlPullParser.END_TAG -> {
            if (parser.name.substringAfter(':').equals("navlabel", ignoreCase = true)) {
              inNavLabel = false
            }
          }
        }
        event = parser.next()
      }
    }
    return map
  }

  private fun parseNavTitles(
    zip: ZipFile,
    entriesIndex: Map<String, ZipEntry>,
    opf: OpfInfo,
    opfDir: String
  ): Map<String, String> {
    val navHref = opf.navHref ?: return emptyMap()
    val fullNavPath = normalizeZipPath(if (opfDir.isBlank()) navHref else "$opfDir/$navHref")
    val navDir = fullNavPath.substringBeforeLast('/', "")
    val navHtml = readEntryText(zip, entriesIndex, fullNavPath) ?: return emptyMap()

    val map = mutableMapOf<String, String>()
    // Linear scan for <a ... href="...">label</a> inside EPUB3 nav.xhtml
    val len = navHtml.length
    var i = 0
    while (i < len) {
      val lt = navHtml.indexOf('<', i)
      if (lt == -1) break
      if (lt + 2 < len && (navHtml[lt + 1] == 'a' || navHtml[lt + 1] == 'A') &&
        (navHtml[lt + 2].isWhitespace() || navHtml[lt + 2] == '>')
      ) {
        val gt = navHtml.indexOf('>', lt + 2)
        if (gt == -1) break
        val tagAttrs = navHtml.substring(lt + 2, gt)
        val closeIdx = indexOfIgnoreCase(navHtml, "</a>", gt + 1)
        if (closeIdx == -1) break
        val href = extractAttrValue(tagAttrs, "href")?.substringBefore('#')?.trim()
        val label = stripTagsAndDecodeLinear(navHtml.substring(gt + 1, closeIdx))
          .replace('\n', ' ')
          .trim()
        if (!href.isNullOrBlank() && label.isNotBlank()) {
          val decoded = safeUrlDecode(href)
          val norm = normalizeZipPath(if (navDir.isBlank()) decoded else "$navDir/$decoded")
          map.putIfAbsent(norm, label)
          map.putIfAbsent(normalizeZipPath(decoded), label)
          map.putIfAbsent(norm.substringAfterLast('/'), label)
        }
        i = closeIdx + 4
      } else {
        i = lt + 1
      }
    }
    return map
  }

  /**
   * Strictly O(N) single-pass HTML/XHTML block extractor.
   * Never uses backtracking DOT_MATCHES_ALL regexes, so large or malformed
   * Archive.org / ABBYY OCR / Gutenberg chapters parse instantaneously without hanging.
   */
  internal fun parseXhtmlBlocks(xhtml: String): List<EpubBlock> {
    val len = xhtml.length
    if (len == 0) return emptyList()

    val blocks = mutableListOf<EpubBlock>()
    val buf = StringBuilder(256)
    var currentIsHeading = false
    var currentIsQuote = false
    var skipTag: String? = null
    var i = 0

    fun flushBlock() {
      if (buf.isEmpty()) return
      val cleaned = normalizeBlockText(decodeEntitiesLinear(buf.toString()))
      buf.setLength(0)
      if (cleaned.isNotEmpty()) {
        blocks.add(
          EpubBlock(
            text = cleaned,
            isHeading = currentIsHeading,
            isQuote = currentIsQuote
          )
        )
      }
    }

    while (i < len) {
      val lt = xhtml.indexOf('<', i)
      if (lt == -1) {
        if (skipTag == null) {
          buf.append(xhtml, i, len)
        }
        break
      }
      if (skipTag == null && lt > i) {
        buf.append(xhtml, i, lt)
      }

      // Skip XML/HTML comments <!-- ... -->
      if (lt + 3 < len && xhtml[lt + 1] == '!' && xhtml[lt + 2] == '-' && xhtml[lt + 3] == '-') {
        val commentEnd = xhtml.indexOf("-->", lt + 4)
        i = if (commentEnd == -1) len else commentEnd + 3
        continue
      }

      // Skip CDATA <![CDATA[ ... ]]>
      if (lt + 8 < len && xhtml.regionMatches(lt, "<![CDATA[", 0, 9, ignoreCase = false)) {
        val cdataEnd = xhtml.indexOf("]]>", lt + 9)
        if (skipTag == null) {
          val end = if (cdataEnd == -1) len else cdataEnd
          buf.append(xhtml, lt + 9, end)
        }
        i = if (cdataEnd == -1) len else cdataEnd + 3
        continue
      }

      // Skip processing instructions / doctype <?...?> or <!...>
      if (lt + 1 < len && (xhtml[lt + 1] == '?' || xhtml[lt + 1] == '!')) {
        val gt = findTagClose(xhtml, lt + 2)
        i = if (gt == -1) len else gt + 1
        continue
      }

      val gt = findTagClose(xhtml, lt + 1)
      if (gt == -1) {
        // Malformed trailing '<' — treat remainder as plain text if not skipping
        if (skipTag == null) buf.append(xhtml, lt, len)
        break
      }

      val isClosing = lt + 1 < gt && xhtml[lt + 1] == '/'
      val nameStart = if (isClosing) lt + 2 else lt + 1
      var nameEnd = nameStart
      while (nameEnd < gt && !xhtml[nameEnd].isWhitespace() && xhtml[nameEnd] != '/') {
        nameEnd++
      }
      val rawTagName = xhtml.substring(nameStart, nameEnd).substringAfter(':').lowercase()
      val isSelfClosing = !isClosing && gt > lt && xhtml[gt - 1] == '/'

      if (skipTag != null) {
        if (isClosing && rawTagName == skipTag) {
          skipTag = null
        }
        i = gt + 1
        continue
      }

      if (rawTagName in SKIP_TAGS) {
        if (!isClosing && !isSelfClosing) {
          skipTag = rawTagName
        }
        i = gt + 1
        continue
      }

      when {
        rawTagName == "br" -> buf.append('\n')
        rawTagName == "hr" -> {
          flushBlock()
          currentIsHeading = false
          currentIsQuote = false
        }
        rawTagName in HEADING_TAGS -> {
          flushBlock()
          if (!isClosing && !isSelfClosing) {
            currentIsHeading = true
            currentIsQuote = false
          } else {
            currentIsHeading = false
            currentIsQuote = false
          }
        }
        rawTagName == "blockquote" -> {
          flushBlock()
          currentIsQuote = !isClosing && !isSelfClosing
          currentIsHeading = false
        }
        rawTagName == "p" || rawTagName == "li" || rawTagName == "pre" -> {
          flushBlock()
          if (!isClosing && !isSelfClosing) {
            currentIsHeading = false
          }
        }
        rawTagName in BLOCK_BREAK_TAGS -> {
          flushBlock()
          if (isClosing) {
            currentIsHeading = false
            currentIsQuote = false
          }
        }
      }

      i = gt + 1
    }

    flushBlock()
    return blocks
  }

  private fun findTagClose(text: String, start: Int): Int {
    var quoteChar: Char? = null
    val len = text.length
    var idx = start
    while (idx < len) {
      val ch = text[idx]
      if (quoteChar != null) {
        if (ch == quoteChar) quoteChar = null
      } else {
        when (ch) {
          '"', '\'' -> quoteChar = ch
          '>' -> return idx
        }
      }
      idx++
    }
    return -1
  }

  private fun stripTagsAndDecodeLinear(fragment: String): String {
    val out = StringBuilder(fragment.length)
    var i = 0
    val len = fragment.length
    while (i < len) {
      val lt = fragment.indexOf('<', i)
      if (lt == -1) {
        out.append(fragment, i, len)
        break
      }
      out.append(fragment, i, lt)
      val gt = findTagClose(fragment, lt + 1)
      if (gt == -1) break
      i = gt + 1
    }
    return decodeEntitiesLinear(out.toString())
  }

  private fun normalizeBlockText(raw: String): String {
    if (raw.isEmpty()) return ""
    val out = StringBuilder(raw.length)
    var pendingSpace = false
    var pendingNewline = false
    var hasOutput = false

    for (ch in raw) {
      when {
        ch == '\n' || ch == '\r' -> {
          if (hasOutput) {
            pendingNewline = true
            pendingSpace = false
          }
        }
        ch == ' ' || ch == '\t' || ch == '\u000B' || ch == '\u000C' || ch == '\u00A0' -> {
          if (hasOutput && !pendingNewline) {
            pendingSpace = true
          }
        }
        else -> {
          if (pendingNewline) {
            out.append('\n')
            pendingNewline = false
          } else if (pendingSpace) {
            out.append(' ')
            pendingSpace = false
          }
          out.append(ch)
          hasOutput = true
        }
      }
    }
    return out.toString().trim()
  }

  internal fun decodeEntitiesLinear(input: String): String {
    if (!input.contains('&')) return input
    val len = input.length
    val out = StringBuilder(len)
    var i = 0
    while (i < len) {
      val amp = input.indexOf('&', i)
      if (amp == -1) {
        out.append(input, i, len)
        break
      }
      out.append(input, i, amp)
      val semi = input.indexOf(';', amp + 1)
      if (semi == -1 || semi - amp > 12) {
        out.append('&')
        i = amp + 1
        continue
      }
      val entity = input.substring(amp + 1, semi)
      val decoded = resolveEntity(entity)
      if (decoded != null) {
        out.append(decoded)
        i = semi + 1
      } else {
        out.append('&')
        i = amp + 1
      }
    }
    return out.toString()
  }

  private fun resolveEntity(entity: String): String? {
    return when (entity) {
      "amp" -> "&"
      "lt" -> "<"
      "gt" -> ">"
      "quot" -> "\""
      "apos" -> "'"
      "nbsp" -> " "
      "mdash" -> "—"
      "ndash" -> "–"
      "hellip" -> "…"
      "lsquo" -> "‘"
      "rsquo" -> "’"
      "ldquo" -> "“"
      "rdquo" -> "”"
      "copy" -> "©"
      "reg" -> "®"
      "trade" -> "™"
      "middot" -> "·"
      "bull" -> "•"
      else -> when {
        entity.startsWith("#x", ignoreCase = true) -> {
          val cp = entity.substring(2).toIntOrNull(16) ?: return null
          codePointToString(cp)
        }
        entity.startsWith("#") -> {
          val cp = entity.substring(1).toIntOrNull(10) ?: return null
          codePointToString(cp)
        }
        else -> null
      }
    }
  }

  private fun codePointToString(cp: Int): String? {
    return if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else null
  }

  private fun extractAttrValue(attrs: String, name: String): String? {
    val idx = indexOfIgnoreCase(attrs, "$name=", 0)
    if (idx == -1) return null
    var pos = idx + name.length + 1
    while (pos < attrs.length && attrs[pos].isWhitespace()) pos++
    if (pos >= attrs.length) return null
    val quote = attrs[pos]
    return if (quote == '"' || quote == '\'') {
      val end = attrs.indexOf(quote, pos + 1)
      if (end == -1) null else attrs.substring(pos + 1, end)
    } else {
      var end = pos
      while (end < attrs.length && !attrs[end].isWhitespace()) end++
      attrs.substring(pos, end)
    }
  }

  private fun indexOfIgnoreCase(haystack: String, needle: String, startIndex: Int): Int {
    val limit = haystack.length - needle.length
    if (limit < startIndex) return -1
    for (i in startIndex..limit) {
      if (haystack.regionMatches(i, needle, 0, needle.length, ignoreCase = true)) {
        return i
      }
    }
    return -1
  }

  private fun findEntryPath(entriesIndex: Map<String, ZipEntry>, path: String): String? {
    val normalized = normalizeZipPath(path.replace('\\', '/'))
    val decoded = normalizeZipPath(safeUrlDecode(normalized))
    if (entriesIndex.containsKey(normalized)) return normalized
    if (entriesIndex.containsKey(decoded)) return decoded
    return entriesIndex.keys.firstOrNull {
      it.equals(normalized, ignoreCase = true) ||
        it.equals(decoded, ignoreCase = true)
    }
  }

  private fun readEntryText(
    zip: ZipFile,
    entriesIndex: Map<String, ZipEntry>,
    path: String
  ): String? {
    val resolvedKey = findEntryPath(entriesIndex, path) ?: return null
    val entry = entriesIndex[resolvedKey] ?: return null
    val ext = resolvedKey.substringAfterLast('.', "")

    val bytes = runCatching {
      zip.getInputStream(entry).use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (total < MAX_ENTRY_BYTES) {
          val read = input.read(buffer, 0, minOf(buffer.size, MAX_ENTRY_BYTES - total))
          if (read <= 0) break
          out.write(buffer, 0, read)
          total += read
        }
        out.toByteArray()
      }
    }.getOrNull() ?: return null

    return EpubArchiveServer.decodeBytesWithEncoding(bytes, ext).text
  }

  private fun safeUrlDecode(raw: String): String {
    return runCatching {
      URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
    }.getOrDefault(raw)
  }

  private fun normalizeZipPath(path: String): String {
    val segments = mutableListOf<String>()
    for (seg in path.replace('\\', '/').split('/')) {
      when {
        seg.isBlank() || seg == "." -> Unit
        seg == ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
        else -> segments.add(seg)
      }
    }
    return segments.joinToString("/")
  }

  private fun newParser(xml: String): XmlPullParser {
    val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
    return factory.newPullParser().apply { setInput(StringReader(xml)) }
  }

  private fun XmlPullParser.safeNextText(): String {
    return runCatching { nextText() }.getOrDefault("")
  }
}
