package com.example.reader

import android.util.Base64
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.StringReader
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Thread-safe, strictly sandboxed virtual-host server that serves files directly
 * from an EPUB zip archive at https://epub.local/... for Android WebView.
 *
 * Security model:
 * - Only https://epub.local/ requests are served; all external requests are blocked.
 * - Path traversal (..), null bytes, and escaping paths are rejected.
 * - Book scripts (<script>), inline event handlers (on*=), javascript:/vbscript: URLs,
 *   and untrusted meta http-equiv directives (refresh/CSP) are stripped from HTML/XHTML.
 * - Every document response includes a strict Content-Security-Policy with script-src 'none'.
 *   The app's own injected scripts run exclusively via WebView.evaluateJavascript().
 */
class EpubArchiveServer(
  epubFile: File,
  private val fontLoader: (String) -> InputStream? = { null }
) : Closeable {

  private val zipLock = Any()
  private val zip: ZipFile = ZipFile(epubFile)
  private val entriesIndex: Map<String, ZipEntry>
  private val lowerCaseIndex: Map<String, ZipEntry>
  private val fileNameIndex: Map<String, ZipEntry>

  init {
    val exact = LinkedHashMap<String, ZipEntry>()
    val lower = LinkedHashMap<String, ZipEntry>()
    val byName = LinkedHashMap<String, ZipEntry>()
    val enumeration = zip.entries()
    while (enumeration.hasMoreElements()) {
      val entry = enumeration.nextElement()
      if (!entry.isDirectory) {
        val norm = normalizeZipPath(entry.name)
        if (norm != null) {
          exact[norm] = entry
          lower.putIfAbsent(norm.lowercase(Locale.ROOT), entry)
          val baseName = norm.substringAfterLast('/')
          if (baseName.isNotEmpty()) {
            byName.putIfAbsent(baseName.lowercase(Locale.ROOT), entry)
          }
        }
      }
    }
    entriesIndex = exact
    lowerCaseIndex = lower
    fileNameIndex = byName
  }

  /**
   * Handles a WebView request URL. Returns a 403 empty response for anything outside
   * https://epub.local, or a 404/sanitized resource response for internal EPUB files.
   */
  fun intercept(scheme: String?, host: String?, rawPath: String?): WebResourceResponse {
    if (!isAllowedVirtualHost(scheme, host)) {
      return blockedResponse()
    }
    val cleanPath = sanitizeRequestPath(rawPath) ?: return notFoundResponse()

    if (cleanPath.startsWith(EPUB_FONT_PREFIX)) {
      val fontName = cleanPath.removePrefix(EPUB_FONT_PREFIX)
      if (!ALLOWED_APP_FONTS.contains(fontName)) {
        return notFoundResponse()
      }
      val stream = runCatching { fontLoader(fontName) }.getOrNull() ?: return notFoundResponse()
      return WebResourceResponse(
        "font/ttf",
        null,
        200,
        "OK",
        RESOURCE_HEADERS,
        stream
      )
    }

    val resolved = resolveEntry(cleanPath) ?: return notFoundResponse()
    val bytes = readEntryBytes(resolved.second, MAX_RESOURCE_BYTES) ?: return notFoundResponse()
    val ext = resolved.first.substringAfterLast('.', "").lowercase(Locale.ROOT)

    return if (ext in DOCUMENT_EXTENSIONS) {
      val decoded = decodeBytesWithEncoding(bytes, ext)
      val sanitized = sanitizeHtmlOrXhtml(decoded.text)
      val mimeType = if (shouldServeAsXhtml(sanitized)) "application/xhtml+xml" else "text/html"
      WebResourceResponse(
        mimeType,
        "UTF-8",
        200,
        "OK",
        DOCUMENT_HEADERS,
        ByteArrayInputStream(sanitized.toByteArray(Charsets.UTF_8))
      )
    } else if (ext == "css") {
      val decoded = decodeBytesWithEncoding(bytes, ext)
      val safeCss = sanitizeCss(decoded.text)
      WebResourceResponse(
        "text/css",
        "UTF-8",
        200,
        "OK",
        RESOURCE_HEADERS,
        ByteArrayInputStream(safeCss.toByteArray(Charsets.UTF_8))
      )
    } else {
      val mime = mimeTypeForExtension(ext)
      val encoding = if (mime.startsWith("text/") || mime == "application/xml" || mime == "image/svg+xml") {
        decodeBytesWithEncoding(bytes, ext).charsetName
      } else {
        null
      }
      WebResourceResponse(
        mime,
        encoding,
        200,
        "OK",
        if (mime == "image/svg+xml") SVG_HEADERS else RESOURCE_HEADERS,
        ByteArrayInputStream(bytes)
      )
    }
  }

  /**
   * Loads raw image/SVG bytes for the native Compose zoomable viewer.
   * Only accepts https://epub.local/... URLs or safe data:image/... URIs.
   */
  fun readImageByUrl(url: String): ImagePayload? {
    val trimmed = url.trim()
    if (trimmed.startsWith("data:image/", ignoreCase = true)) {
      val commaIdx = trimmed.indexOf(',')
      if (commaIdx <= 0) return null
      val header = trimmed.substring(5, commaIdx).lowercase(Locale.ROOT)
      val isBase64 = header.endsWith(";base64")
      val mime = header.substringBefore(';').ifBlank { "image/png" }
      val rawData = trimmed.substring(commaIdx + 1)
      if (rawData.length > MAX_DATA_URI_CHARS) return null
      val bytes = runCatching {
        if (isBase64) Base64.decode(rawData, Base64.DEFAULT)
        else URLDecoder.decode(rawData.replace("+", "%2B"), "UTF-8").toByteArray(Charsets.UTF_8)
      }.getOrNull() ?: return null
      return ImagePayload(bytes = bytes, mimeType = mime)
    }

    val prefix = "$EPUB_VIRTUAL_ORIGIN/"
    if (!trimmed.startsWith(prefix, ignoreCase = true)) return null
    val pathPart = trimmed.substring(prefix.length).substringBefore('#').substringBefore('?')
    val cleanPath = sanitizeRequestPath(pathPart) ?: return null
    val resolved = resolveEntry(cleanPath) ?: return null
    val bytes = readEntryBytes(resolved.second, MAX_RESOURCE_BYTES) ?: return null
    val ext = resolved.first.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val mime = mimeTypeForExtension(ext)
    if (!mime.startsWith("image/")) return null
    return ImagePayload(bytes = bytes, mimeType = mime)
  }

  fun readEntryTextByPath(path: String): String? {
    val resolved = resolveEntry(path) ?: return null
    val bytes = readEntryBytes(resolved.second, MAX_RESOURCE_BYTES) ?: return null
    return decodeBytesWithEncoding(bytes, resolved.first.substringAfterLast('.', "")).text
  }

  private fun resolveEntry(rawPath: String): Pair<String, ZipEntry>? {
    val normalized = normalizeZipPath(rawPath) ?: return null
    entriesIndex[normalized]?.let { return normalized to it }

    val decoded = safeUrlDecode(normalized)
    val normalizedDecoded = normalizeZipPath(decoded)
    if (normalizedDecoded != null) {
      entriesIndex[normalizedDecoded]?.let { return normalizedDecoded to it }
      lowerCaseIndex[normalizedDecoded.lowercase(Locale.ROOT)]?.let { entry ->
        return normalizeZipPath(entry.name).orEmpty().ifBlank { normalizedDecoded } to entry
      }
    }

    lowerCaseIndex[normalized.lowercase(Locale.ROOT)]?.let { entry ->
      return normalizeZipPath(entry.name).orEmpty().ifBlank { normalized } to entry
    }

    // Never fall back to basename for path traversal attempts; only for plain relative references
    if (!rawPath.contains("..")) {
      val base = (normalizedDecoded ?: normalized).substringAfterLast('/').lowercase(Locale.ROOT)
      if (base.isNotEmpty() && entriesIndex.keys.count { it.substringAfterLast('/').equals(base, ignoreCase = true) } == 1) {
        fileNameIndex[base]?.let { entry ->
          return normalizeZipPath(entry.name).orEmpty().ifBlank { base } to entry
        }
      }
    }
    return null
  }

  private fun readEntryBytes(entry: ZipEntry, maxBytes: Int): ByteArray? {
    return runCatching {
      synchronized(zipLock) {
        zip.getInputStream(entry).use { input ->
          val out = ByteArrayOutputStream()
          val buffer = ByteArray(16 * 1024)
          var total = 0
          while (total < maxBytes) {
            val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
          }
          out.toByteArray()
        }
      }
    }.getOrNull()
  }

  override fun close() {
    synchronized(zipLock) {
      runCatching { zip.close() }
    }
  }

  data class DecodedText(val text: String, val charsetName: String)
  data class ImagePayload(val bytes: ByteArray, val mimeType: String) {
    val isSvg: Boolean get() = mimeType.equals("image/svg+xml", ignoreCase = true)
  }

  companion object {
    const val EPUB_VIRTUAL_HOST = "epub.local"
    const val EPUB_VIRTUAL_ORIGIN = "https://epub.local"
    const val EPUB_FONT_PREFIX = "__librix_fonts__/"

    private const val MAX_RESOURCE_BYTES = 24 * 1024 * 1024 // 24 MB cap per entry
    private const val MAX_DATA_URI_CHARS = 4 * 1024 * 1024
    private const val STRICT_XML_CHECK_MAX_CHARS = 2 * 1024 * 1024

    val ALLOWED_APP_FONTS = setOf(
      "instrument_serif.ttf",
      "plus_jakarta_sans.ttf",
      "jetbrains_mono.ttf"
    )

    private val DOCUMENT_EXTENSIONS = setOf("xhtml", "html", "htm", "xht")
    private val FONT_EXTENSIONS = setOf("ttf", "otf", "woff", "woff2", "eot")
    private val URL_ATTR_NAMES = setOf("href", "src", "xlink:href", "action", "formaction", "data", "poster")
    private val BENIGN_FONT_ALGORITHMS = setOf(
      "http://www.idpf.org/2008/embedding",
      "http://ns.adobe.com/pdf/enc#rc"
    )

    const val STRICT_DOCUMENT_CSP =
      "default-src 'self' https://epub.local data: blob:; " +
        "script-src 'none'; " +
        "style-src 'self' https://epub.local 'unsafe-inline' data:; " +
        "img-src 'self' https://epub.local data: blob:; " +
        "font-src 'self' https://epub.local data:; " +
        "media-src 'self' https://epub.local data: blob:; " +
        "object-src 'none'; " +
        "frame-src 'none'; " +
        "connect-src 'none'; " +
        "form-action 'none'; " +
        "base-uri 'self' https://epub.local;"

    val DOCUMENT_HEADERS: Map<String, String> = mapOf(
      "Content-Security-Policy" to STRICT_DOCUMENT_CSP,
      "X-Content-Type-Options" to "nosniff",
      "Referrer-Policy" to "no-referrer",
      "Cache-Control" to "no-store"
    )

    val SVG_HEADERS: Map<String, String> = mapOf(
      "Content-Security-Policy" to "default-src 'self' https://epub.local data:; script-src 'none'; style-src 'unsafe-inline' data:;",
      "X-Content-Type-Options" to "nosniff",
      "Referrer-Policy" to "no-referrer"
    )

    val RESOURCE_HEADERS: Map<String, String> = mapOf(
      "X-Content-Type-Options" to "nosniff",
      "Referrer-Policy" to "no-referrer"
    )

    fun isAllowedVirtualHost(scheme: String?, host: String?): Boolean {
      return scheme.equals("https", ignoreCase = true) &&
        host.equals(EPUB_VIRTUAL_HOST, ignoreCase = true)
    }

    fun isSafeImageUrl(url: String?): Boolean {
      if (url.isNullOrBlank()) return false
      val trimmed = url.trim()
      return trimmed.startsWith("$EPUB_VIRTUAL_ORIGIN/", ignoreCase = true) ||
        trimmed.startsWith("data:image/", ignoreCase = true)
    }

    fun urlForChapterPath(normalizedZipPath: String): String {
      val clean = normalizedZipPath.trimStart('/')
      val encoded = clean.split('/').joinToString("/") { segment ->
        java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
      }
      return "$EPUB_VIRTUAL_ORIGIN/$encoded"
    }

    fun blockedResponse(): WebResourceResponse = WebResourceResponse(
      "text/plain",
      "UTF-8",
      403,
      "Blocked",
      mapOf("X-Content-Type-Options" to "nosniff"),
      ByteArrayInputStream(ByteArray(0))
    )

    fun notFoundResponse(): WebResourceResponse = WebResourceResponse(
      "text/plain",
      "UTF-8",
      404,
      "Not Found",
      mapOf("X-Content-Type-Options" to "nosniff"),
      ByteArrayInputStream(ByteArray(0))
    )

    fun isValidZipFile(file: File): Boolean {
      if (!file.exists() || !file.isFile || file.length() < 22L) return false
      val header = ByteArray(4)
      val read = runCatching {
        FileInputStream(file).use { it.read(header) }
      }.getOrDefault(0)
      if (read < 4) return false
      val isPk = header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
      if (!isPk) return false
      val sig = (header[2].toInt() and 0xFF) to (header[3].toInt() and 0xFF)
      return sig == (0x03 to 0x04) || sig == (0x05 to 0x06) || sig == (0x07 to 0x08)
    }

    /**
     * Detects real content DRM (Adobe ADEPT, FairPlay, LCP, or encrypted content entries)
     * while ignoring benign IDPF / Adobe font obfuscation in META-INF/encryption.xml.
     */
    fun detectDrm(zip: ZipFile, entriesIndex: Map<String, ZipEntry>): Boolean {
      if (entriesIndex.keys.any {
          it.equals("META-INF/rights.xml", ignoreCase = true) ||
            it.equals("META-INF/license.lcpl", ignoreCase = true)
        }
      ) {
        return true
      }

      val encEntry = entriesIndex.entries.firstOrNull {
        it.key.equals("META-INF/encryption.xml", ignoreCase = true)
      }?.value ?: return false

      val encXml = runCatching {
        zip.getInputStream(encEntry).use { input ->
          val bytes = input.readBytes()
          decodeBytesWithEncoding(bytes, "xml").text
        }
      }.getOrNull() ?: return false

      return hasNonFontEncryption(encXml)
    }

    internal fun hasNonFontEncryption(encryptionXml: String): Boolean {
      var foundEncryptedContent = false
      runCatching {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser().apply { setInput(StringReader(encryptionXml)) }
        var inEncryptedData = false
        var currentAlg = ""
        var currentUri = ""
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
          when (event) {
            XmlPullParser.START_TAG -> {
              when (parser.name.substringAfter(':').lowercase(Locale.ROOT)) {
                "encrypteddata" -> {
                  inEncryptedData = true
                  currentAlg = ""
                  currentUri = ""
                }
                "encryptionmethod" -> if (inEncryptedData) {
                  currentAlg = parser.getAttributeValue(null, "Algorithm").orEmpty().trim()
                }
                "cipherreference" -> if (inEncryptedData) {
                  currentUri = parser.getAttributeValue(null, "URI").orEmpty().trim()
                }
              }
            }
            XmlPullParser.END_TAG -> {
              if (parser.name.substringAfter(':').equals("encrypteddata", ignoreCase = true)) {
                val algLower = currentAlg.lowercase(Locale.ROOT)
                val uriExt = currentUri.substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
                val isBenignFont = algLower in BENIGN_FONT_ALGORITHMS ||
                  (uriExt in FONT_EXTENSIONS && algLower.isNotEmpty())
                if (!isBenignFont) {
                  foundEncryptedContent = true
                  return@runCatching
                }
                inEncryptedData = false
              }
            }
          }
          event = parser.next()
        }
      }
      return foundEncryptedContent
    }

    /**
     * Detects text encoding using BOM, XML prolog, HTML meta charset, CSS @charset,
     * strict UTF-8 validation, and Windows-1252 / ISO-8859-1 fallback.
     */
    fun decodeBytesWithEncoding(bytes: ByteArray, extOrHint: String = ""): DecodedText {
      if (bytes.isEmpty()) return DecodedText("", "UTF-8")

      // 1. Byte Order Mark (BOM)
      if (bytes.size >= 4) {
        if (bytes[0] == 0x00.toByte() && bytes[1] == 0x00.toByte() && bytes[2] == 0xFE.toByte() && bytes[3] == 0xFF.toByte()) {
          return DecodedText(String(bytes, 4, bytes.size - 4, Charset.forName("UTF-32BE")), "UTF-32BE")
        }
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() && bytes[2] == 0x00.toByte() && bytes[3] == 0x00.toByte()) {
          return DecodedText(String(bytes, 4, bytes.size - 4, Charset.forName("UTF-32LE")), "UTF-32LE")
        }
      }
      if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return DecodedText(String(bytes, 3, bytes.size - 3, Charsets.UTF_8), "UTF-8")
      }
      if (bytes.size >= 2) {
        if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
          return DecodedText(String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE), "UTF-16BE")
        }
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
          return DecodedText(String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE), "UTF-16LE")
        }
      }

      // 2. Inspect ASCII prefix for declared charset
      val prefixLen = minOf(bytes.size, 2048)
      val asciiPrefix = String(bytes, 0, prefixLen, Charsets.ISO_8859_1)
      val declared = sniffDeclaredCharset(asciiPrefix, extOrHint)
      if (declared != null) {
        val cs = resolveCharsetSafely(declared)
        if (cs != null) {
          val text = String(bytes, cs)
          return DecodedText(text, cs.name())
        }
      }

      // 3. Strict UTF-8 check; if invalid byte sequences appear, fall back to Windows-1252 / ISO-8859-1
      val strictUtf8 = runCatching {
        val decoder = Charsets.UTF_8.newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
        decoder.decode(ByteBuffer.wrap(bytes)).toString()
      }.getOrNull()
      if (strictUtf8 != null) {
        return DecodedText(strictUtf8, "UTF-8")
      }

      val fallback = resolveCharsetSafely("windows-1252") ?: Charsets.ISO_8859_1
      return DecodedText(String(bytes, fallback), fallback.name())
    }

    private fun sniffDeclaredCharset(prefix: String, ext: String): String? {
      val lower = prefix.lowercase(Locale.ROOT)
      if (ext == "css") {
        val atIdx = lower.indexOf("@charset")
        if (atIdx >= 0) {
          return extractQuotedToken(prefix, atIdx + 8)
        }
        return null
      }
      // XML prolog: <?xml version="1.0" encoding="ISO-8859-1"?>
      val xmlStart = lower.indexOf("<?xml")
      if (xmlStart >= 0) {
        val xmlEnd = lower.indexOf("?>", xmlStart + 5)
        if (xmlEnd > xmlStart) {
          val decl = prefix.substring(xmlStart, xmlEnd)
          extractAttrValue(decl, "encoding")?.let { return it.trim() }
        }
      }
      // HTML meta tags: <meta charset="..."> or <meta http-equiv="content-type" content="text/html; charset=...">
      var pos = 0
      while (pos < lower.length) {
        val metaIdx = lower.indexOf("<meta", pos)
        if (metaIdx < 0) break
        val gt = lower.indexOf('>', metaIdx + 5)
        if (gt < 0) break
        val tag = prefix.substring(metaIdx + 5, gt)
        extractAttrValue(tag, "charset")?.let { return it.trim() }
        val httpEquiv = extractAttrValue(tag, "http-equiv")
        if (httpEquiv.equals("content-type", ignoreCase = true)) {
          val content = extractAttrValue(tag, "content").orEmpty()
          val csIdx = content.lowercase(Locale.ROOT).indexOf("charset=")
          if (csIdx >= 0) {
            val raw = content.substring(csIdx + 8).trim().trim('"', '\'').substringBefore(';').trim()
            if (raw.isNotEmpty()) return raw
          }
        }
        pos = gt + 1
      }
      return null
    }

    private fun resolveCharsetSafely(name: String): Charset? {
      val cleaned = name.trim().trim('"', '\'').uppercase(Locale.ROOT)
      if (cleaned.isEmpty()) return null
      val alias = when (cleaned) {
        "UTF8" -> "UTF-8"
        "LATIN1", "LATIN-1", "ISO8859-1", "ISO88591" -> "ISO-8859-1"
        "WIN-1252", "WIN1252", "CP1252", "WINDOWS1252" -> "windows-1252"
        "CP1251", "WIN1251" -> "windows-1251"
        "SHIFT-JIS", "SJIS", "SHIFT_JIS" -> "Shift_JIS"
        else -> cleaned
      }
      return runCatching { Charset.forName(alias) }.getOrNull()
    }

    private fun extractQuotedToken(text: String, start: Int): String? {
      var i = start
      while (i < text.length && text[i].isWhitespace()) i++
      if (i >= text.length) return null
      val q = text[i]
      if (q != '"' && q != '\'') return null
      val end = text.indexOf(q, i + 1)
      return if (end > i) text.substring(i + 1, end).trim() else null
    }

    /**
     * Single-pass O(N) sanitizer for untrusted EPUB XHTML/HTML documents.
     * Strips <script>, inline on*= event handlers, javascript:/vbscript: URLs,
     * and untrusted <meta http-equiv="refresh|content-security-policy"> tags.
     */
    internal fun sanitizeHtmlOrXhtml(raw: String): String {
      val len = raw.length
      if (len == 0) return raw
      val out = StringBuilder(len + 256)
      var i = 0
      var skippingScript = false

      while (i < len) {
        val lt = raw.indexOf('<', i)
        if (lt == -1) {
          if (!skippingScript) out.append(raw, i, len)
          break
        }
        if (!skippingScript && lt > i) {
          out.append(raw, i, lt)
        }

        // Comments <!-- ... -->
        if (lt + 3 < len && raw[lt + 1] == '!' && raw[lt + 2] == '-' && raw[lt + 3] == '-') {
          val end = raw.indexOf("-->", lt + 4)
          if (!skippingScript) {
            out.append(raw, lt, if (end == -1) len else end + 3)
          }
          i = if (end == -1) len else end + 3
          continue
        }

        // CDATA
        if (lt + 8 < len && raw.regionMatches(lt, "<![CDATA[", 0, 9, ignoreCase = false)) {
          val end = raw.indexOf("]]>", lt + 9)
          if (!skippingScript) {
            out.append(raw, lt, if (end == -1) len else end + 3)
          }
          i = if (end == -1) len else end + 3
          continue
        }

        val gt = findTagClose(raw, lt + 1)
        if (gt == -1) {
          if (!skippingScript) out.append(raw, lt, len)
          break
        }

        // Processing instruction / DOCTYPE
        if (lt + 1 < gt && (raw[lt + 1] == '?' || raw[lt + 1] == '!')) {
          if (!skippingScript) {
            val pi = raw.substring(lt, gt + 1)
            if (pi.startsWith("<?xml", ignoreCase = true)) {
              out.append(rewriteXmlEncodingToUtf8(pi))
            } else {
              out.append(pi)
            }
          }
          i = gt + 1
          continue
        }

        val isClosing = lt + 1 < gt && raw[lt + 1] == '/'
        val nameStart = if (isClosing) lt + 2 else lt + 1
        var nameEnd = nameStart
        while (nameEnd < gt && !raw[nameEnd].isWhitespace() && raw[nameEnd] != '/') nameEnd++
        val tagNameRaw = raw.substring(nameStart, nameEnd)
        val tagLocal = tagNameRaw.substringAfter(':').lowercase(Locale.ROOT)
        val isSelfClosing = !isClosing && gt > lt && raw[gt - 1] == '/'

        if (skippingScript) {
          if (isClosing && tagLocal == "script") {
            skippingScript = false
          }
          i = gt + 1
          continue
        }

        if (tagLocal == "script") {
          if (!isClosing && !isSelfClosing) {
            skippingScript = true
          }
          i = gt + 1
          continue
        }

        if (!isClosing && tagLocal == "meta") {
          val attrSlice = raw.substring(nameEnd, if (isSelfClosing) gt - 1 else gt)
          val httpEquiv = extractAttrValue(attrSlice, "http-equiv")?.lowercase(Locale.ROOT)
          if (httpEquiv == "refresh" || httpEquiv == "content-security-policy" || httpEquiv == "content-type") {
            i = gt + 1
            continue
          }
          if (extractAttrValue(attrSlice, "charset") != null) {
            // Re-served as UTF-8
            out.append("<meta charset=\"utf-8\"")
            out.append(if (isSelfClosing) " />" else ">")
            i = gt + 1
            continue
          }
        }

        if (isClosing) {
          out.append(raw, lt, gt + 1)
        } else {
          val attrEnd = if (isSelfClosing) gt - 1 else gt
          val attrs = if (nameEnd < attrEnd) raw.substring(nameEnd, attrEnd) else ""
          val cleanAttrs = sanitizeTagAttributes(attrs)
          out.append('<').append(tagNameRaw).append(cleanAttrs)
          if (isSelfClosing) out.append(" />") else out.append('>')
        }
        i = gt + 1
      }
      return out.toString()
    }

    private fun rewriteXmlEncodingToUtf8(pi: String): String {
      val encIdx = indexOfIgnoreCase(pi, "encoding", 0)
      if (encIdx < 0) return pi
      val eq = pi.indexOf('=', encIdx + 8)
      if (eq < 0) return pi
      var pos = eq + 1
      while (pos < pi.length && pi[pos].isWhitespace()) pos++
      if (pos >= pi.length) return pi
      val q = pi[pos]
      if (q != '"' && q != '\'') return pi
      val end = pi.indexOf(q, pos + 1)
      if (end < 0) return pi
      return pi.substring(0, pos + 1) + "UTF-8" + pi.substring(end)
    }

    private fun sanitizeTagAttributes(attrs: String): String {
      if (attrs.isBlank()) return attrs
      val out = StringBuilder(attrs.length)
      val len = attrs.length
      var i = 0
      while (i < len) {
        while (i < len && attrs[i].isWhitespace()) {
          out.append(attrs[i])
          i++
        }
        if (i >= len) break
        val nameStart = i
        while (i < len && !attrs[i].isWhitespace() && attrs[i] != '=' && attrs[i] != '/') i++
        val name = attrs.substring(nameStart, i)
        if (name.isEmpty()) {
          out.append(attrs[i])
          i++
          continue
        }
        val nameLower = name.lowercase(Locale.ROOT)
        while (i < len && attrs[i].isWhitespace()) i++
        if (i < len && attrs[i] == '=') {
          i++ // skip '='
          while (i < len && attrs[i].isWhitespace()) i++
          val valueStart: Int
          val valueEnd: Int
          val quote: Char?
          if (i < len && (attrs[i] == '"' || attrs[i] == '\'')) {
            quote = attrs[i]
            valueStart = i + 1
            val closing = attrs.indexOf(quote, valueStart)
            valueEnd = if (closing == -1) len else closing
            i = if (closing == -1) len else closing + 1
          } else {
            quote = null
            valueStart = i
            while (i < len && !attrs[i].isWhitespace() && attrs[i] != '/') i++
            valueEnd = i
          }
          val rawValue = attrs.substring(valueStart, valueEnd)

          // Drop all inline event handlers (onclick, onload, onerror, etc.)
          if (nameLower.startsWith("on") && nameLower.length > 2) {
            continue
          }
          // Neutralize javascript:/vbscript:/file: URL attributes
          if (nameLower in URL_ATTR_NAMES && isDangerousScheme(rawValue)) {
            out.append(name).append("=\"#\"")
            continue
          }
          // Drop inline CSS expression()/javascript:
          val finalVal = if (nameLower == "style") sanitizeCss(rawValue) else rawValue
          out.append(name).append('=')
          if (quote != null) {
            out.append(quote).append(finalVal).append(quote)
          } else {
            out.append(finalVal)
          }
        } else {
          if (!(nameLower.startsWith("on") && nameLower.length > 2)) {
            out.append(name)
          }
        }
      }
      return out.toString()
    }

    internal fun sanitizeCss(css: String): String {
      if (css.isEmpty()) return css
      var cleaned = css
      if (indexOfIgnoreCase(cleaned, "@charset", 0) >= 0) {
        cleaned = cleaned.replace(Regex("""@charset\s+[^;]+;?""", RegexOption.IGNORE_CASE), "")
      }
      if (indexOfIgnoreCase(cleaned, "expression(", 0) >= 0) {
        cleaned = cleaned.replace(Regex("""expression\s*\([^)]*\)""", RegexOption.IGNORE_CASE), "none")
      }
      if (indexOfIgnoreCase(cleaned, "javascript:", 0) >= 0 || indexOfIgnoreCase(cleaned, "vbscript:", 0) >= 0) {
        cleaned = cleaned.replace(Regex("""(javascript|vbscript)\s*:""", RegexOption.IGNORE_CASE), "blocked:")
      }
      return cleaned
    }

    private fun isDangerousScheme(value: String): Boolean {
      val compact = buildString(value.length) {
        for (ch in value) {
          if (!ch.isWhitespace() && ch.code >= 0x20) append(ch.lowercaseChar())
        }
      }
      return compact.startsWith("javascript:") ||
        compact.startsWith("vbscript:") ||
        compact.startsWith("file:") ||
        compact.startsWith("content:")
    }

    private fun shouldServeAsXhtml(sanitized: String): Boolean {
      if (sanitized.length > STRICT_XML_CHECK_MAX_CHARS) return false
      val hasXmlMarker = sanitized.contains("xmlns=\"http://www.w3.org/1999/xhtml\"", ignoreCase = true) ||
        sanitized.contains("xmlns='http://www.w3.org/1999/xhtml'", ignoreCase = true) ||
        sanitized.trimStart().startsWith("<?xml", ignoreCase = true)
      if (!hasXmlMarker) return false
      return runCatching {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser().apply { setInput(StringReader(sanitized)) }
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
          event = parser.next()
        }
        true
      }.getOrDefault(false)
    }

    fun sanitizeRequestPath(rawPath: String?): String? {
      if (rawPath.isNullOrBlank()) return null
      val withoutQueryOrHash = rawPath.substringBefore('#').substringBefore('?')
      if (withoutQueryOrHash.contains('\u0000')) return null
      val decoded = safeUrlDecode(withoutQueryOrHash)
      if (decoded.contains('\u0000')) return null
      return normalizeZipPath(decoded)
    }

    fun normalizeZipPath(rawPath: String): String? {
      val replaced = rawPath.replace('\\', '/')
      if (replaced.contains('\u0000')) return null
      val segments = mutableListOf<String>()
      var depth = 0
      for (seg in replaced.split('/')) {
        when {
          seg.isEmpty() || seg == "." -> Unit
          seg == ".." -> {
            if (depth == 0) {
              // Attempted escape above archive root — reject cleanly
              return null
            }
            segments.removeAt(segments.lastIndex)
            depth--
          }
          else -> {
            segments.add(seg)
            depth++
          }
        }
      }
      if (segments.isEmpty()) return null
      return segments.joinToString("/")
    }

    fun resolveRelativePath(baseZipPath: String, rawHref: String): String? {
      val clean = rawHref.substringBefore('#').substringBefore('?').trim()
      if (clean.isEmpty()) return baseZipPath
      val decoded = safeUrlDecode(clean)
      val combined = if (decoded.startsWith("/")) {
        decoded
      } else {
        val dir = baseZipPath.substringBeforeLast('/', "")
        if (dir.isEmpty()) decoded else "$dir/$decoded"
      }
      return normalizeZipPath(combined)
    }

    fun safeUrlDecode(raw: String): String {
      return runCatching {
        URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
      }.getOrDefault(raw)
    }

    fun mimeTypeForExtension(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
      "xhtml", "xht" -> "application/xhtml+xml"
      "html", "htm" -> "text/html"
      "css" -> "text/css"
      "svg", "svgz" -> "image/svg+xml"
      "png" -> "image/png"
      "jpg", "jpeg", "jpe" -> "image/jpeg"
      "gif" -> "image/gif"
      "webp" -> "image/webp"
      "avif" -> "image/avif"
      "bmp" -> "image/bmp"
      "ico" -> "image/x-icon"
      "ttf" -> "font/ttf"
      "otf" -> "font/otf"
      "woff" -> "font/woff"
      "woff2" -> "font/woff2"
      "xml", "opf" -> "application/xml"
      "ncx" -> "application/x-dtbncx+xml"
      "smil" -> "application/smil+xml"
      "mp3" -> "audio/mpeg"
      "m4a" -> "audio/mp4"
      "ogg", "oga" -> "audio/ogg"
      "wav" -> "audio/wav"
      "mp4", "m4v" -> "video/mp4"
      "webm" -> "video/webm"
      "txt" -> "text/plain"
      "json" -> "application/json"
      else -> "application/octet-stream"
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

    private fun extractAttrValue(attrs: String, name: String): String? {
      val idx = indexOfIgnoreCase(attrs, "$name=", 0)
      if (idx == -1) return null
      // Ensure attribute name boundary
      if (idx > 0 && !attrs[idx - 1].isWhitespace() && attrs[idx - 1] != '/') return null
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
  }
}
