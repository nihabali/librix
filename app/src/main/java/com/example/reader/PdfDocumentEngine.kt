package com.example.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.core.FormatUtils
import com.example.network.NetworkModule
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request

class PdfDocumentEngine : AutoCloseable {
  private var pfd: ParcelFileDescriptor? = null
  private var renderer: PdfRenderer? = null
  private val mutex = Mutex()

  val pageCount: Int
    get() = renderer?.pageCount ?: 0

  suspend fun open(file: File): Result<Int> = withContext(Dispatchers.IO) {
    mutex.withLock {
      runCatching {
        closeInternal()
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val pdfRenderer = PdfRenderer(descriptor)
        pfd = descriptor
        renderer = pdfRenderer
        pdfRenderer.pageCount
      }
    }
  }

  suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
    mutex.withLock {
      val r = renderer ?: return@withLock null
      if (pageIndex < 0 || pageIndex >= r.pageCount) return@withLock null
      runCatching {
        r.openPage(pageIndex).use { page ->
          val width = targetWidthPx.coerceIn(360, 2200)
          val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
          val height = (width * aspect).toInt().coerceAtLeast(1)
          val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
          bitmap.eraseColor(Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          bitmap
        }
      }.getOrNull()
    }
  }

  private fun closeInternal() {
    runCatching { renderer?.close() }
    runCatching { pfd?.close() }
    renderer = null
    pfd = null
  }

  override fun close() {
    closeInternal()
  }

  companion object {
    suspend fun resolveOrCacheRemoteFile(
      context: Context,
      identifier: String,
      fileName: String,
      localFilePath: String?,
      onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
      if (!localFilePath.isNullOrBlank()) {
        val local = File(localFilePath)
        if (local.exists() && local.length() > 0L) {
          onProgress(100, local.length(), local.length())
          return@withContext Result.success(local)
        }
      }
      val safeId = FormatUtils.sanitizeFileName(identifier)
      val cacheDir = File(context.cacheDir, "reader_cache/$safeId").apply { mkdirs() }
      val safeName = FormatUtils.sanitizeFileName(fileName.substringAfterLast('/'))
      val cached = File(cacheDir, safeName)
      if (cached.exists() && cached.length() > 0L) {
        onProgress(100, cached.length(), cached.length())
        return@withContext Result.success(cached)
      }
      val tmp = File(cacheDir, "$safeName.part")
      if (tmp.exists()) tmp.delete()

      runCatching {
        val url = FormatUtils.downloadUrlFor(identifier, fileName)
        if (!FormatUtils.isAllowedArchiveDownloadUrl(url)) {
          throw SecurityException("Blocked non-archive download URL.")
        }
        val req = Request.Builder().url(url).build()
        NetworkModule.downloadOkHttpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) {
            val msg = if (resp.code == 401 || resp.code == 403) {
              "Sign in or check account permissions on archive.org (HTTP ${resp.code})."
            } else {
              "Unable to fetch file from Internet Archive (HTTP ${resp.code})"
            }
            throw IllegalStateException(msg)
          }
          val body = resp.body ?: throw IllegalStateException("Empty file stream.")
          val totalBytes = body.contentLength()
          var downloaded = 0L
          var lastReportedPct = -1
          val buffer = ByteArray(32 * 1024)

          FileOutputStream(tmp).use { out ->
            body.byteStream().use { input ->
              while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
                downloaded += read
                if (totalBytes > 0L) {
                  val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                  if (pct != lastReportedPct) {
                    lastReportedPct = pct
                    onProgress(pct, downloaded, totalBytes)
                  }
                } else {
                  onProgress(-1, downloaded, -1L)
                }
              }
            }
          }
          if (tmp.length() <= 0L) {
            tmp.delete()
            throw IllegalStateException("Downloaded file is empty.")
          }
          if (!tmp.renameTo(cached)) {
            tmp.copyTo(cached, overwrite = true)
            tmp.delete()
          }
          onProgress(100, cached.length(), cached.length())
          cached
        }
      }.onFailure {
        if (tmp.exists()) tmp.delete()
      }
    }
  }
}
