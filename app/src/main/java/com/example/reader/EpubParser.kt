package com.example.reader

import java.io.File
import java.io.StringReader
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class EpubBlock(
  val text: String,
  val isHeading: Boolean = false,
  val isQuote: Boolean = false
)

data class EpubChapter(
  val index: Int,
  val title: String,
  val href: String,
  val blocks: List<EpubBlock>
)

data class EpubBook(
  val title: String,
  val creator: String,
  val chapters: List<EpubChapter>
)

object EpubParser {

  suspend fun parse(epubFile: File): Result<EpubBook> = withContext(Dispatchers.IO) {
    runCatching {
      ZipFile(epubFile).use { zip ->
        val containerXml = zip.readEntryText("META-INF/container.xml")
          ?: throw IllegalArgumentException("Invalid EPUB: missing container.xml")
        val opfPath = extractOpfPath(containerXml)
          ?: throw IllegalArgumentException("Invalid EPUB: missing OPF rootfile")
        val opfDir = opfPath.substringBeforeLast('/', "")
        val opfXml = zip.readEntryText(opfPath)
          ?: throw IllegalArgumentException("Invalid EPUB: missing OPF package")

        val opf = parseOpf(opfXml)
        val ncxTitles = parseNcxTitles(zip, opf, opfDir)

        val chapters = opf.spineIds.mapIndexedNotNull { idx, idRef ->
          val rawHref = opf.manifest[idRef] ?: return@mapIndexedNotNull null
          val fullPath = if (opfDir.isBlank()) rawHref else "$opfDir/$rawHref"
          val normalizedPath = normalizeZipPath(fullPath)
          val xhtml = zip.readEntryText(normalizedPath) ?: return@mapIndexedNotNull null
          val blocks = parseXhtmlBlocks(xhtml)
          if (blocks.isEmpty()) return@mapIndexedNotNull null
          val fallbackTitle = blocks.firstOrNull { it.isHeading }?.text?.take(60)
            ?: "Chapter ${idx + 1}"
          val chapterTitle = ncxTitles[normalizeZipPath(rawHref)]
            ?: ncxTitles[normalizedPath]
            ?: fallbackTitle
          EpubChapter(
            index = idx,
            title = chapterTitle,
            href = rawHref,
            blocks = blocks
          )
        }.mapIndexed { cleanIdx, ch -> ch.copy(index = cleanIdx) }

        if (chapters.isEmpty()) {
          throw IllegalStateException("No readable chapters found inside EPUB.")
        }

        EpubBook(
          title = opf.title.ifBlank { epubFile.nameWithoutExtension },
          creator = opf.creator.ifBlank { "Internet Archive" },
          chapters = chapters
        )
      }
    }
  }

  private data class OpfInfo(
    val title: String,
    val creator: String,
    val manifest: Map<String, String>,
    val spineIds: List<String>,
    val tocId: String?
  )

  private fun extractOpfPath(containerXml: String): String? {
    val parser = newParser(containerXml)
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && parser.name.equals("rootfile", ignoreCase = true)) {
        val fullPath = parser.getAttributeValue(null, "full-path")
        if (!fullPath.isNullOrBlank()) return fullPath
      }
      event = parser.next()
    }
    return null
  }

  private fun parseOpf(opfXml: String): OpfInfo {
    val parser = newParser(opfXml)
    var title = ""
    var creator = ""
    val manifest = mutableMapOf<String, String>()
    val spine = mutableListOf<String>()
    var tocId: String? = null

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG) {
        when (parser.name.substringAfter(':').lowercase()) {
          "title" -> if (title.isBlank()) title = parser.safeNextText()
          "creator" -> if (creator.isBlank()) creator = parser.safeNextText()
          "item" -> {
            val id = parser.getAttributeValue(null, "id")
            val href = parser.getAttributeValue(null, "href")
            if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
              manifest[id] = java.net.URLDecoder.decode(href, "UTF-8")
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
    return OpfInfo(title.trim(), creator.trim(), manifest, spine, tocId)
  }

  private fun parseNcxTitles(zip: ZipFile, opf: OpfInfo, opfDir: String): Map<String, String> {
    val ncxHref = opf.tocId?.let { opf.manifest[it] }
      ?: opf.manifest.values.firstOrNull { it.endsWith(".ncx", ignoreCase = true) }
      ?: return emptyMap()
    val fullNcxPath = normalizeZipPath(if (opfDir.isBlank()) ncxHref else "$opfDir/$ncxHref")
    val ncxXml = zip.readEntryText(fullNcxPath) ?: return emptyMap()

    val map = mutableMapOf<String, String>()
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
                val decoded = runCatching { java.net.URLDecoder.decode(src, "UTF-8") }.getOrDefault(src)
                map[normalizeZipPath(decoded)] = currentLabel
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
    return map
  }

  private fun parseXhtmlBlocks(xhtml: String): List<EpubBlock> {
    val cleaned = xhtml
      .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
      .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
      .replace(Regex("<head[^>]*>.*?</head>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")

    val blocks = mutableListOf<EpubBlock>()
    val blockRegex = Regex("<(h[1-6]|p|blockquote|li|div)[^>]*>(.*?)</\\1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    val matches = blockRegex.findAll(cleaned)
    for (m in matches) {
      val tag = m.groupValues[1].lowercase()
      val innerHtml = m.groupValues[2]
      // Skip outer container divs that contain nested paragraphs
      if (tag == "div" && innerHtml.contains("<p", ignoreCase = true)) continue
      val text = innerHtml
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .decodeEntities()
        .replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
        .replace(Regex("\\n "), "\n")
        .trim()
      if (text.isNotBlank()) {
        blocks.add(
          EpubBlock(
            text = text,
            isHeading = tag.startsWith("h"),
            isQuote = tag == "blockquote"
          )
        )
      }
    }
    if (blocks.isEmpty()) {
      val fallback = cleaned.replace(Regex("<[^>]+>"), " ").decodeEntities().replace(Regex("\\s+"), " ").trim()
      if (fallback.isNotBlank()) {
        blocks.add(EpubBlock(text = fallback))
      }
    }
    return blocks
  }

  private fun String.decodeEntities(): String =
    this.replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&apos;", "'")
      .replace("&nbsp;", " ")
      .replace("&mdash;", "—")
      .replace("&ndash;", "–")
      .replace("&hellip;", "…")
      .replace(Regex("&#(\\d+);")) { match ->
        match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
      }

  private fun ZipFile.readEntryText(path: String): String? {
    val entry = getEntry(path) ?: entries().asSequence().firstOrNull {
      it.name.equals(path, ignoreCase = true)
    } ?: return null
    return getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
  }

  private fun normalizeZipPath(path: String): String {
    val segments = mutableListOf<String>()
    for (seg in path.split('/')) {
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
