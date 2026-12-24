package com.example.network

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.FormatUtils
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source

data class ArchiveUploadRequest(
  val fileUri: Uri,
  val identifier: String,
  val title: String,
  val mediaType: String,
  val description: String,
  val subjects: String,
  val creator: String,
  val accessKey: String,
  val secretKey: String
)

/**
 * Streams a user-selected document/media file directly to Internet Archive's official
 * S3-compatible endpoint (https://s3.us.archive.org/{identifier}/{filename}) using LOW auth.
 */
object ArchiveUploadManager {

  fun resolveDisplayName(context: Context, uri: Uri): String {
    val queried = runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
      }
    }.getOrNull()
    val raw = queried ?: uri.lastPathSegment?.substringAfterLast('/') ?: "upload_file"
    return FormatUtils.sanitizeFileName(raw)
  }

  fun resolveFileSize(context: Context, uri: Uri): Long {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
      } ?: -1L
    }.getOrDefault(-1L)
  }

  fun slugifyIdentifier(raw: String): String {
    val cleaned = raw.lowercase()
      .replace(Regex("[^a-z0-9._-]+"), "-")
      .trim('-', '_', '.')
    return cleaned.take(64).ifBlank { "librix-upload-${System.currentTimeMillis() / 1000}" }
  }

  suspend fun uploadFile(
    context: Context,
    request: ArchiveUploadRequest,
    onProgress: (uploadedBytes: Long, totalBytes: Long) -> Unit
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanId = slugifyIdentifier(request.identifier)
      val fileName = resolveDisplayName(context, request.fileUri)
      val totalBytes = resolveFileSize(context, request.fileUri)
      val mimeType = context.contentResolver.getType(request.fileUri) ?: "application/octet-stream"

      val body = object : RequestBody() {
        override fun contentType() = mimeType.toMediaTypeOrNull()
        override fun contentLength(): Long = if (totalBytes > 0L) totalBytes else -1L
        override fun writeTo(sink: BufferedSink) {
          val stream = context.contentResolver.openInputStream(request.fileUri)
            ?: throw IOException("Unable to read the selected file.")
          stream.source().use { source ->
            var uploaded = 0L
            var read: Long
            val buffer = okio.Buffer()
            while (source.read(buffer, 16 * 1024L).also { read = it } != -1L) {
              sink.write(buffer, read)
              uploaded += read
              onProgress(uploaded, totalBytes)
            }
          }
        }
      }

      val httpReq = try {
        buildUploadRequest(request, cleanId, fileName, body)
      } catch (e: IllegalArgumentException) {
        throw IOException("Invalid upload metadata or S3 key format. Please check your entries and try again.", e)
      }

      try {
        NetworkModule.downloadOkHttpClient.newCall(httpReq).execute().use { response ->
          if (!response.isSuccessful) {
            val errBody = response.body?.string().orEmpty().take(240)
            throw IOException(
              if (response.code == 403 || response.code == 401) {
                "Invalid S3 Access/Secret keys (HTTP ${response.code}). Check archive.org/account/s3.php."
              } else {
                "Upload failed (HTTP ${response.code}). ${errBody.ifBlank { "" }}".trim()
              }
            )
          }
          cleanId
        }
      } catch (io: IOException) {
        val msg = io.message?.takeIf { it.isNotBlank() }
          ?: "Network error while uploading. Please check your connection and try again."
        throw IOException(msg, io)
      }
    }
  }

  internal fun encodeMetaHeaderValue(value: String): String {
    return "uri(" + URLEncoder.encode(value, "UTF-8").replace("+", "%20") + ")"
  }

  internal fun buildUploadRequest(
    request: ArchiveUploadRequest,
    cleanId: String,
    fileName: String,
    body: RequestBody
  ): Request {
    val cleanTitle = request.title
      .replace(Regex("[\\r\\n]+"), " ")
      .trim()
      .ifBlank { fileName }
    val cleanAccess = request.accessKey.replace(Regex("[\\r\\n]+"), "").trim()
    val cleanSecret = request.secretKey.replace(Regex("[\\r\\n]+"), "").trim()
    val cleanMediaType = request.mediaType.replace(Regex("[\\r\\n]+"), "").trim().ifBlank { "data" }

    val url = "https://s3.us.archive.org/$cleanId/$fileName"
    return Request.Builder()
      .url(url)
      .header("Authorization", "LOW $cleanAccess:$cleanSecret")
      .header("x-archive-auto-make-bucket", "1")
      .header("x-archive-meta-mediatype", cleanMediaType)
      .header("x-archive-meta-title", encodeMetaHeaderValue(cleanTitle))
      .apply {
        if (request.description.isNotBlank()) {
          header("x-archive-meta-description", encodeMetaHeaderValue(request.description.trim()))
        }
        if (request.creator.isNotBlank()) {
          header("x-archive-meta-creator", encodeMetaHeaderValue(request.creator.trim()))
        }
        if (request.subjects.isNotBlank()) {
          header("x-archive-meta-subject", encodeMetaHeaderValue(request.subjects.trim()))
        }
      }
      .put(body)
      .build()
  }
}
