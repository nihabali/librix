package com.example.player

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * In-process loopback HTTP/1.1 streaming relay that routes libVLC network
 * requests through the app's configured [OkHttpClient].
 *
 * This gives libVLC transparent access to:
 * - Archive.org login cookies (scoped strictly to HTTPS *.archive.org hops via OkHttp network interceptor)
 * - HTTP proxy + Basic authentication and SOCKS5 proxy settings
 * - SmartDNS / DNS-over-HTTPS resolution and IPv4-first ordering
 * - HTTP Range seeking (206 Partial Content / 416)
 *
 * Security invariants:
 * - Binds strictly to 127.0.0.1 on an ephemeral port (never exposed to LAN).
 * - Requires an unguessable 192-bit random per-session token validated in constant time.
 * - Acts only as a pinned relay for explicitly registered http/https URLs (never an open proxy).
 * - Rejects non-loopback peers, unsupported methods, and oversized request headers.
 */
class LoopbackMediaProxy(
  private val clientProvider: () -> OkHttpClient
) : Closeable {

  private val closed = AtomicBoolean(false)
  private val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
  private val sessionTokenBytes = generateTokenBytes()
  private val registeredTargets = ConcurrentHashMap<String, String>()
  private val activeCalls = ConcurrentHashMap.newKeySet<Call>()
  private val executor: ExecutorService = Executors.newCachedThreadPool { runnable ->
    Thread(runnable, "librix-vlc-relay").apply { isDaemon = true }
  }
  private val acceptThread = Thread(::acceptLoop, "librix-vlc-relay-accept").apply {
    isDaemon = true
    start()
  }

  val port: Int
    get() = serverSocket.localPort

  /**
   * Registers a single remote http/https [targetUrl] and returns the pinned
   * localhost URL that libVLC can stream from. Returns null if the URL is invalid
   * or the proxy is closed.
   */
  fun register(targetUrl: String, extensionHint: String = "bin"): String? {
    if (closed.get()) return null
    val trimmed = targetUrl.trim()
    val scheme = runCatching { URI(trimmed).scheme?.lowercase(Locale.US) }.getOrNull()
    if (scheme != "https" && scheme != "http") return null

    val safeExt = extensionHint
      .lowercase(Locale.US)
      .filter { it in 'a'..'z' || it in '0'..'9' }
      .take(8)
      .ifBlank { "bin" }
    val slotId = randomHex(12)
    registeredTargets[slotId] = trimmed
    val tokenHex = bytesToHex(sessionTokenBytes)
    return "http://127.0.0.1:$port/$tokenHex/$slotId/media.$safeExt"
  }

  internal fun resolveRegisteredUrl(rawPath: String): String? {
    val cleanPath = rawPath.substringBefore('?').substringBefore('#')
    val parts = cleanPath.split('/').filter { it.isNotEmpty() }
    // Expected: /<tokenHex>/<slotId>/media.<ext>
    if (parts.size != 3) return null
    val providedTokenBytes = parts[0].toByteArray(StandardCharsets.US_ASCII)
    val expectedTokenBytes = bytesToHex(sessionTokenBytes).toByteArray(StandardCharsets.US_ASCII)
    if (!MessageDigest.isEqual(providedTokenBytes, expectedTokenBytes)) return null
    return registeredTargets[parts[1]]
  }

  private fun acceptLoop() {
    while (!closed.get()) {
      val socket = try {
        serverSocket.accept()
      } catch (_: SocketException) {
        break
      } catch (_: IOException) {
        if (closed.get()) break else continue
      }

      val peer = socket.inetAddress
      if (peer == null || !peer.isLoopbackAddress) {
        runCatching { socket.close() }
        continue
      }

      if (closed.get()) {
        runCatching { socket.close() }
        break
      }

      executor.execute { handleClient(socket) }
    }
  }

  private fun handleClient(socket: Socket) {
    socket.use { sock ->
      runCatching {
        sock.soTimeout = CLIENT_READ_TIMEOUT_MS
        sock.tcpNoDelay = true
        val input = BufferedInputStream(sock.getInputStream())
        val output = BufferedOutputStream(sock.getOutputStream())

        val requestLine = readAsciiLine(input, MAX_LINE_BYTES) ?: return@use
        val tokens = requestLine.split(' ')
        if (tokens.size < 2) {
          writeSimpleResponse(output, 400, "Bad Request")
          return@use
        }
        val method = tokens[0].uppercase(Locale.US)
        val rawPath = tokens[1]
        if (method != "GET" && method != "HEAD") {
          writeSimpleResponse(output, 405, "Method Not Allowed")
          return@use
        }

        var headerBytes = 0
        val headers = HashMap<String, String>()
        while (true) {
          val line = readAsciiLine(input, MAX_LINE_BYTES) ?: break
          if (line.isEmpty()) break
          headerBytes += line.length + 2
          if (headerBytes > MAX_HEADER_BYTES) {
            writeSimpleResponse(output, 431, "Request Header Fields Too Large")
            return@use
          }
          val colon = line.indexOf(':')
          if (colon > 0) {
            val name = line.substring(0, colon).trim().lowercase(Locale.US)
            val value = line.substring(colon + 1).trim()
            headers[name] = value
          }
        }

        val targetUrl = resolveRegisteredUrl(rawPath)
        if (targetUrl == null) {
          writeSimpleResponse(output, 403, "Forbidden")
          return@use
        }

        val reqBuilder = Request.Builder()
          .url(targetUrl)
          // Request uncompressed bytes so Content-Length / Content-Range match libVLC byte offsets
          .header("Accept-Encoding", "identity")
          .method(method, null)

        headers["range"]?.let { reqBuilder.header("Range", it) }
        headers["if-range"]?.let { reqBuilder.header("If-Range", it) }

        val call = clientProvider().newCall(reqBuilder.build())
        activeCalls.add(call)
        try {
          call.execute().use { upstream ->
            val statusMessage = upstream.message.ifBlank { defaultReasonPhrase(upstream.code) }
            val respHeaders = StringBuilder()
            respHeaders.append("HTTP/1.1 ${upstream.code} $statusMessage\r\n")
            respHeaders.append("Connection: close\r\n")
            upstream.header("Content-Type")?.let {
              respHeaders.append("Content-Type: ${sanitizeHeaderValue(it)}\r\n")
            }
            val contentLength = upstream.body?.contentLength() ?: -1L
            val lengthHeader = upstream.header("Content-Length")
            when {
              !lengthHeader.isNullOrBlank() ->
                respHeaders.append("Content-Length: ${sanitizeHeaderValue(lengthHeader)}\r\n")
              contentLength >= 0L ->
                respHeaders.append("Content-Length: $contentLength\r\n")
            }
            upstream.header("Content-Range")?.let {
              respHeaders.append("Content-Range: ${sanitizeHeaderValue(it)}\r\n")
            }
            val acceptRanges = upstream.header("Accept-Ranges")
            if (!acceptRanges.isNullOrBlank()) {
              respHeaders.append("Accept-Ranges: ${sanitizeHeaderValue(acceptRanges)}\r\n")
            } else {
              respHeaders.append("Accept-Ranges: bytes\r\n")
            }
            upstream.header("ETag")?.let {
              respHeaders.append("ETag: ${sanitizeHeaderValue(it)}\r\n")
            }
            upstream.header("Last-Modified")?.let {
              respHeaders.append("Last-Modified: ${sanitizeHeaderValue(it)}\r\n")
            }
            respHeaders.append("\r\n")
            output.write(respHeaders.toString().toByteArray(StandardCharsets.ISO_8859_1))
            output.flush()

            if (method == "GET") {
              val bodyStream = upstream.body?.byteStream()
              if (bodyStream != null) {
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                while (!closed.get()) {
                  val read = bodyStream.read(buffer)
                  if (read < 0) break
                  if (read > 0) {
                    output.write(buffer, 0, read)
                  }
                }
                output.flush()
              }
            }
          }
        } finally {
          activeCalls.remove(call)
        }
      }
    }
  }

  private fun writeSimpleResponse(output: BufferedOutputStream, code: Int, reason: String) {
    val body = "$code $reason\n".toByteArray(StandardCharsets.US_ASCII)
    val header = "HTTP/1.1 $code $reason\r\n" +
      "Content-Type: text/plain; charset=utf-8\r\n" +
      "Content-Length: ${body.size}\r\n" +
      "Connection: close\r\n\r\n"
    output.write(header.toByteArray(StandardCharsets.US_ASCII))
    output.write(body)
    output.flush()
  }

  private fun readAsciiLine(input: BufferedInputStream, maxBytes: Int): String? {
    val out = ByteArrayOutputStream()
    while (out.size() < maxBytes) {
      val b = input.read()
      if (b < 0) return if (out.size() == 0) null else out.toString(StandardCharsets.ISO_8859_1.name())
      if (b == '\n'.code) break
      if (b != '\r'.code) out.write(b)
    }
    return out.toString(StandardCharsets.ISO_8859_1.name())
  }

  private fun sanitizeHeaderValue(value: String): String =
    value.replace("\r", "").replace("\n", "")

  private fun defaultReasonPhrase(code: Int): String = when (code) {
    200 -> "OK"
    206 -> "Partial Content"
    304 -> "Not Modified"
    401 -> "Unauthorized"
    403 -> "Forbidden"
    404 -> "Not Found"
    416 -> "Range Not Satisfiable"
    else -> "Status"
  }

  override fun close() {
    if (!closed.compareAndSet(false, true)) return
    registeredTargets.clear()
    activeCalls.forEach { call -> runCatching { call.cancel() } }
    activeCalls.clear()
    runCatching { serverSocket.close() }
    runCatching { executor.shutdownNow() }
    runCatching { acceptThread.interrupt() }
  }

  companion object {
    private const val CLIENT_READ_TIMEOUT_MS = 30_000
    private const val MAX_LINE_BYTES = 4096
    private const val MAX_HEADER_BYTES = 16_384
    private const val STREAM_BUFFER_BYTES = 64 * 1024
    private val secureRandom = SecureRandom()

    private fun generateTokenBytes(): ByteArray = ByteArray(24).also { secureRandom.nextBytes(it) }

    private fun randomHex(byteCount: Int): String =
      bytesToHex(ByteArray(byteCount).also { secureRandom.nextBytes(it) })

    private fun bytesToHex(bytes: ByteArray): String {
      val chars = "0123456789abcdef"
      val out = CharArray(bytes.size * 2)
      for (i in bytes.indices) {
        val v = bytes[i].toInt() and 0xFF
        out[i * 2] = chars[v ushr 4]
        out[i * 2 + 1] = chars[v and 0x0F]
      }
      return String(out)
    }
  }
}
