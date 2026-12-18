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
      localFilePath: String?
    ): Result<File> = withContext(Dispatchers.IO) {
      if (!localFilePath.isNullOrBlank()) {
        val local = File(localFilePath)
        if (local.exists() && local.length() > 0L) return@withContext Result.success(local)
      }
      val cacheDir = File(context.cacheDir, "reader_cache/$identifier").apply { mkdirs() }
      val safeName = FormatUtils.sanitizeFileName(fileName.substringAfterLast('/'))
      val cached = File(cacheDir, safeName)
      if (cached.exists() && cached.length() > 0L) {
        return@withContext Result.success(cached)
      }
      runCatching {
        val url = FormatUtils.downloadUrlFor(identifier, fileName)
        val req = Request.Builder().url(url).build()
        NetworkModule.downloadOkHttpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) {
            throw IllegalStateException("Unable to fetch file from Internet Archive (HTTP ${resp.code})")
          }
          val body = resp.body ?: throw IllegalStateException("Empty file stream.")
          val tmp = File(cacheDir, "$safeName.part")
          FileOutputStream(tmp).use { out ->
            body.byteStream().use { input -> input.copyTo(out) }
          }
          if (!tmp.renameTo(cached)) {
            tmp.copyTo(cached, overwrite = true)
            tmp.delete()
          }
          cached
        }
      }
    }
  }
}
