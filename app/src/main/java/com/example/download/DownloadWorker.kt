package com.example.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.core.FormatUtils
import com.example.database.LibrixDatabase
import com.example.domain.model.DownloadCategory
import com.example.domain.model.DownloadState
import com.example.network.NetworkModule
import com.example.network.ProxyConfig
import com.example.settings.SettingsDataStore
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request

class DownloadWorker(
  appContext: Context,
  params: WorkerParameters
) : CoroutineWorker(appContext, params) {

  private val db = LibrixDatabase.getInstance(appContext)
  private val downloadDao = db.downloadDao()
  private val settings = SettingsDataStore(appContext)
  private val notificationManager =
    appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
    val taskId = inputData.getString(KEY_TASK_ID) ?: return@withContext Result.failure()
    val task = downloadDao.getById(taskId) ?: return@withContext Result.failure()
    val prefs = settings.getCurrent()

    // Ensure proxy settings are active inside background worker process
    NetworkModule.init(
      applicationContext,
      ProxyConfig(
        mode = prefs.proxyMode,
        host = prefs.proxyHost,
        port = prefs.proxyPort,
        username = prefs.proxyUsername,
        password = prefs.proxyPassword
      )
    )

    ensureChannel()
    if (prefs.downloadNotifications) {
      runCatching {
        setForeground(createForegroundInfo(taskId, task.fileName, 0, task.downloadedBytes, task.totalBytes, taskId.hashCode()))
      }
    }

    val targetFile = File(task.localFilePath)
    targetFile.parentFile?.mkdirs()

    var existingBytes = if (targetFile.exists()) targetFile.length() else 0L
    if (task.totalBytes > 0 && existingBytes > task.totalBytes) {
      targetFile.delete()
      existingBytes = 0L
    }

    return@withContext try {
      downloadDao.upsert(
        task.copy(
          state = DownloadState.DOWNLOADING.id,
          errorMessage = null,
          updatedAt = System.currentTimeMillis()
        )
      )

      // Try multi-threaded Range download when threads > 1, fresh file, and known large size (> 2 MB)
      val threads = prefs.downloadThreads.coerceIn(1, 4)
      val categoryHint = DownloadCategory.classify(task.fileName.substringAfterLast('/'), task.format)
      val destHint = when {
        !prefs.downloadTreeUri.isNullOrBlank() -> "Custom Folder (${categoryHint.folderName})"
        prefs.saveToPublicDownloads -> "Downloads/Librix/${categoryHint.folderName}"
        else -> "App Private Storage"
      }
      val startedAtMs = System.currentTimeMillis()
      var finalTotalBytes = task.totalBytes
      var supportsRange = task.supportsRange

      DownloadRuntimeRegistry.update(
        DownloadLiveStats(
          taskId = taskId,
          activeThreads = 1,
          maxThreads = threads,
          supportsRange = supportsRange,
          retryAttempt = runAttemptCount,
          maxRetries = prefs.downloadMaxRetries,
          destinationHint = destHint,
          categoryLabel = categoryHint.label,
          startedAtMs = startedAtMs
        )
      )

      val usedParallel = if (threads > 1 && existingBytes == 0L) {
        val probe = probeRemoteFile(task.downloadUrl)
        if (probe != null && probe.supportsRange && probe.contentLength > 2L * 1024L * 1024L) {
          finalTotalBytes = probe.contentLength
          supportsRange = true
          downloadParallel(
            taskId = taskId,
            url = task.downloadUrl,
            targetFile = targetFile,
            totalBytes = probe.contentLength,
            threads = threads,
            fileName = task.fileName,
            notifications = prefs.downloadNotifications
          )
        } else {
          false
        }
      } else {
        false
      }

      if (!usedParallel) {
        val requestBuilder = Request.Builder().url(task.downloadUrl)
        if (existingBytes > 0L) {
          requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        NetworkModule.downloadOkHttpClient.newCall(requestBuilder.build()).execute().use { response ->
          if (!response.isSuccessful && response.code != 206) {
            val msg = when (response.code) {
              401, 403 -> "File access restricted on Internet Archive (HTTP ${response.code})."
              404 -> "File not found on Internet Archive (HTTP 404)."
              416 -> {
                targetFile.delete()
                "Server range mismatch; retry download."
              }
              else -> "Download failed with HTTP ${response.code}."
            }
            downloadDao.upsert(
              task.copy(
                state = DownloadState.FAILED.id,
                errorMessage = msg,
                speedBytesPerSec = 0L,
                etaSeconds = 0L,
                updatedAt = System.currentTimeMillis()
              )
            )
            return@withContext if (prefs.autoRetryDownloads && response.code >= 500 && runAttemptCount < prefs.downloadMaxRetries) {
              Result.retry()
            } else {
              Result.failure()
            }
          }

          val isPartial = response.code == 206
          val acceptRanges = response.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
          supportsRange = isPartial || acceptRanges

          if (!isPartial && existingBytes > 0L) {
            targetFile.delete()
            existingBytes = 0L
          }

          val body = response.body ?: throw IllegalStateException("Empty download response.")
          val contentLength = body.contentLength()
          finalTotalBytes = when {
            isPartial && contentLength > 0L -> existingBytes + contentLength
            contentLength > 0L -> contentLength
            task.totalBytes > 0L -> task.totalBytes
            else -> 0L
          }

          RandomAccessFile(targetFile, "rw").use { fileOut ->
            if (isPartial) fileOut.seek(existingBytes) else fileOut.setLength(0L)

            val buffer = ByteArray(32 * 1024)
            var downloaded = existingBytes
            var lastUiUpdateMs = System.currentTimeMillis()
            var bytesSinceTick = 0L

            body.byteStream().use { input ->
              while (true) {
                if (isStopped) {
                  val current = downloadDao.getById(taskId)
                  val targetState = if (current?.state == DownloadState.CANCELLED.id) {
                    DownloadState.CANCELLED.id
                  } else {
                    DownloadState.PAUSED.id
                  }
                  downloadDao.upsert(
                    task.copy(
                      downloadedBytes = downloaded,
                      totalBytes = finalTotalBytes,
                      supportsRange = supportsRange,
                      speedBytesPerSec = 0L,
                      etaSeconds = 0L,
                      state = targetState,
                      updatedAt = System.currentTimeMillis()
                    )
                  )
                  if (prefs.downloadNotifications && targetState == DownloadState.PAUSED.id) {
                    postPausedNotification(taskId, task.fileName, downloaded, finalTotalBytes, taskId.hashCode())
                  }
                  return@withContext Result.success()
                }

                val read = input.read(buffer)
                if (read == -1) break
                fileOut.write(buffer, 0, read)
                downloaded += read
                bytesSinceTick += read

                val now = System.currentTimeMillis()
                val elapsedMs = now - lastUiUpdateMs
                if (elapsedMs >= 500L) {
                  val speed = (bytesSinceTick * 1000L) / elapsedMs.coerceAtLeast(1L)
                  val remaining = if (finalTotalBytes > downloaded && speed > 0L) {
                    (finalTotalBytes - downloaded) / speed
                  } else 0L

                  downloadDao.upsert(
                    task.copy(
                      downloadedBytes = downloaded,
                      totalBytes = finalTotalBytes,
                      supportsRange = supportsRange,
                      speedBytesPerSec = speed,
                      etaSeconds = remaining,
                      state = DownloadState.DOWNLOADING.id,
                      updatedAt = now
                    )
                  )
                  DownloadRuntimeRegistry.update(
                    DownloadLiveStats(
                      taskId = taskId,
                      activeThreads = 1,
                      maxThreads = threads,
                      supportsRange = supportsRange,
                      retryAttempt = runAttemptCount,
                      maxRetries = prefs.downloadMaxRetries,
                      speedBytesPerSec = speed,
                      etaSeconds = remaining,
                      destinationHint = destHint,
                      categoryLabel = categoryHint.label,
                      startedAtMs = startedAtMs
                    )
                  )

                  if (prefs.downloadNotifications) {
                    val pct = if (finalTotalBytes > 0L) ((downloaded * 100) / finalTotalBytes).toInt() else -1
                    runCatching {
                      setForeground(createForegroundInfo(taskId, task.fileName, pct, downloaded, finalTotalBytes, taskId.hashCode()))
                    }
                  }

                  lastUiUpdateMs = now
                  bytesSinceTick = 0L
                }
              }
            }
          }
        }
      }

      // Export outside app private storage:
      // 1) Custom SAF folder selected by user (with categorized subfolder), OR
      // 2) Public Downloads/Librix/<Category> via MediaStore (Android 10+)
      val shortName = FormatUtils.sanitizeFileName(task.fileName.substringAfterLast('/'))
      val category = DownloadCategory.classify(shortName, task.format)
      val mimeType = guessMimeType(shortName)

      val exportedUri: String? = when {
        !prefs.downloadTreeUri.isNullOrBlank() -> {
          copyToUserTreeUri(Uri.parse(prefs.downloadTreeUri), targetFile, shortName, category.folderName, mimeType)
        }
        prefs.saveToPublicDownloads -> {
          exportToPublicDownloads(targetFile, shortName, category.folderName, mimeType)
        }
        else -> null
      }

      val finalBytes = targetFile.length()
      downloadDao.upsert(
        task.copy(
          downloadedBytes = finalBytes,
          totalBytes = if (finalTotalBytes > 0L) finalTotalBytes else finalBytes,
          safUri = exportedUri,
          supportsRange = supportsRange,
          speedBytesPerSec = 0L,
          etaSeconds = 0L,
          state = DownloadState.COMPLETED.id,
          errorMessage = null,
          updatedAt = System.currentTimeMillis()
        )
      )
      DownloadRuntimeRegistry.remove(taskId)
      if (prefs.downloadNotifications) {
        notificationManager.cancel(taskId.hashCode() + 20000)
        postCompletionNotification(task.fileName, taskId.hashCode())
      }
      Result.success()
    } catch (ce: CancellationException) {
      val current = downloadDao.getById(taskId)
      if (current != null && current.state == DownloadState.DOWNLOADING.id) {
        downloadDao.upsert(
          current.copy(
            downloadedBytes = if (targetFile.exists()) targetFile.length() else current.downloadedBytes,
            speedBytesPerSec = 0L,
            etaSeconds = 0L,
            state = DownloadState.PAUSED.id,
            updatedAt = System.currentTimeMillis()
          )
        )
      }
      throw ce
    } catch (t: Throwable) {
      val current = downloadDao.getById(taskId) ?: task
      downloadDao.upsert(
        current.copy(
          downloadedBytes = if (targetFile.exists()) targetFile.length() else current.downloadedBytes,
          speedBytesPerSec = 0L,
          etaSeconds = 0L,
          state = DownloadState.FAILED.id,
          errorMessage = t.message ?: "Network error while downloading.",
          updatedAt = System.currentTimeMillis()
        )
      )
      if (prefs.autoRetryDownloads && runAttemptCount < prefs.downloadMaxRetries) {
        Result.retry()
      } else {
        Result.failure()
      }
    }
  }

  private data class ProbeResult(val contentLength: Long, val supportsRange: Boolean)

  private fun probeRemoteFile(url: String): ProbeResult? {
    return runCatching {
      val headReq = Request.Builder().url(url).head().build()
      NetworkModule.downloadOkHttpClient.newCall(headReq).execute().use { res ->
        if (!res.isSuccessful) return@runCatching null
        val len = res.header("Content-Length")?.toLongOrNull() ?: -1L
        val accepts = res.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
        ProbeResult(len, accepts)
      }
    }.getOrNull()
  }

  private suspend fun downloadParallel(
    taskId: String,
    url: String,
    targetFile: File,
    totalBytes: Long,
    threads: Int,
    fileName: String,
    notifications: Boolean
  ): Boolean = coroutineScope {
    val chunkSize = totalBytes / threads
    val partFiles = (0 until threads).map { idx ->
      File(targetFile.parentFile, "${targetFile.name}.part$idx")
    }
    val progressBytes = java.util.concurrent.atomic.AtomicLongArray(threads)
    val startMs = System.currentTimeMillis()
    var lastTickMs = startMs

    val jobs = (0 until threads).map { idx ->
      val start = idx * chunkSize
      val end = if (idx == threads - 1) totalBytes - 1 else (start + chunkSize - 1)
      val part = partFiles[idx]
      async(Dispatchers.IO) {
        val req = Request.Builder()
          .url(url)
          .header("Range", "bytes=$start-$end")
          .build()
        NetworkModule.downloadOkHttpClient.newCall(req).execute().use { res ->
          if (res.code != 206) throw IllegalStateException("Range rejected")
          val body = res.body ?: throw IllegalStateException("Empty chunk")
          part.outputStream().use { out ->
            val buf = ByteArray(32 * 1024)
            var written = 0L
            body.byteStream().use { input ->
              while (true) {
                if (isStopped) throw CancellationException("Download stopped")
                val r = input.read(buf)
                if (r == -1) break
                out.write(buf, 0, r)
                written += r
                progressBytes.set(idx, written)

                val now = System.currentTimeMillis()
                if (idx == 0 && now - lastTickMs >= 550L) {
                  lastTickMs = now
                  var totalDownloaded = 0L
                  for (i in 0 until threads) totalDownloaded += progressBytes.get(i)
                  val elapsedSec = ((now - startMs) / 1000.0).coerceAtLeast(0.5)
                  val speed = (totalDownloaded / elapsedSec).toLong()
                  val eta = if (speed > 0L) (totalBytes - totalDownloaded).coerceAtLeast(0L) / speed else 0L
                  val current = downloadDao.getById(taskId)
                  if (current != null) {
                    downloadDao.upsert(
                      current.copy(
                        downloadedBytes = totalDownloaded,
                        totalBytes = totalBytes,
                        supportsRange = true,
                        speedBytesPerSec = speed,
                        etaSeconds = eta,
                        state = DownloadState.DOWNLOADING.id,
                        updatedAt = now
                      )
                    )
                  }
                  var activeCount = 0
                  val perChunk = totalBytes / threads
                  for (i in 0 until threads) {
                    if (progressBytes.get(i) < perChunk) activeCount++
                  }
                  DownloadRuntimeRegistry.update(
                    DownloadLiveStats(
                      taskId = taskId,
                      activeThreads = activeCount.coerceAtLeast(1),
                      maxThreads = threads,
                      supportsRange = true,
                      retryAttempt = runAttemptCount,
                      speedBytesPerSec = speed,
                      etaSeconds = eta,
                      categoryLabel = DownloadCategory.classify(fileName.substringAfterLast('/'), "").label,
                      startedAtMs = startMs
                    )
                  )
                  if (notifications) {
                    val pct = ((totalDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                    runCatching {
                      setForeground(createForegroundInfo(taskId, fileName, pct, totalDownloaded, totalBytes, taskId.hashCode()))
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    val ok = runCatching {
      jobs.awaitAll()
      targetFile.outputStream().use { out ->
        partFiles.forEach { part ->
          FileInputStream(part).use { it.copyTo(out) }
          part.delete()
        }
      }
      true
    }.getOrElse { err ->
      partFiles.forEach { it.delete() }
      if (err is CancellationException) throw err
      false
    }
    ok
  }

  private fun guessMimeType(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
  }

  private fun exportToPublicDownloads(
    sourceFile: File,
    displayName: String,
    categoryFolder: String,
    mimeType: String
  ): String? {
    return runCatching {
      val subPath = if (categoryFolder.isNotBlank()) "Librix/$categoryFolder" else "Librix"
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, displayName)
          put(MediaStore.Downloads.MIME_TYPE, mimeType)
          put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subPath")
          put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = applicationContext.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
        resolver.openOutputStream(uri)?.use { out ->
          FileInputStream(sourceFile).use { input -> input.copyTo(out) }
        }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri.toString()
      } else {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), subPath)
        dir.mkdirs()
        val dest = File(dir, displayName)
        FileInputStream(sourceFile).use { input ->
          dest.outputStream().use { out -> input.copyTo(out) }
        }
        Uri.fromFile(dest).toString()
      }
    }.getOrNull()
  }

  private fun copyToUserTreeUri(
    treeUri: Uri,
    sourceFile: File,
    displayName: String,
    categoryFolder: String,
    mimeType: String
  ): String? {
    return runCatching {
      val resolver = applicationContext.contentResolver
      val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
      val createdUri = DocumentsContract.createDocument(
        resolver,
        parentDocUri,
        mimeType,
        if (categoryFolder.isNotBlank()) "${categoryFolder}_$displayName" else displayName
      ) ?: return@runCatching null

      resolver.openOutputStream(createdUri)?.use { out ->
        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
      }
      createdUri.toString()
    }.getOrNull()
  }

  private fun ensureChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        applicationContext.getString(R.string.download_channel_name),
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = applicationContext.getString(R.string.download_channel_description)
      }
      notificationManager.createNotificationChannel(channel)
    }
  }

  private fun openAppPendingIntent(requestCode: Int): PendingIntent {
    val intent = Intent(applicationContext, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
      applicationContext,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  private fun actionPendingIntent(action: String, taskId: String, requestCode: Int): PendingIntent {
    val intent = Intent(applicationContext, DownloadActionReceiver::class.java).apply {
      this.action = action
      putExtra(DownloadActionReceiver.EXTRA_TASK_ID, taskId)
    }
    return PendingIntent.getBroadcast(
      applicationContext,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  private fun createForegroundInfo(
    taskId: String,
    fileName: String,
    progressPercent: Int,
    downloadedBytes: Long,
    totalBytes: Long,
    notificationId: Int
  ): ForegroundInfo {
    val shortName = fileName.substringAfterLast('/')
    val detailText = if (totalBytes > 0L) {
      val remaining = (totalBytes - downloadedBytes).coerceAtLeast(0L)
      "${FormatUtils.formatBytes(downloadedBytes)} / ${FormatUtils.formatBytes(totalBytes)} (${FormatUtils.formatBytes(remaining)} left)"
    } else if (downloadedBytes > 0L) {
      "${FormatUtils.formatBytes(downloadedBytes)} downloaded"
    } else {
      "Preparing download…"
    }

    val pauseIntent = actionPendingIntent(DownloadActionReceiver.ACTION_PAUSE, taskId, notificationId + 1)
    val cancelIntent = actionPendingIntent(DownloadActionReceiver.ACTION_CANCEL, taskId, notificationId + 2)

    val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
      .setContentTitle(shortName)
      .setContentText(if (progressPercent >= 0) "$progressPercent% • $detailText" else detailText)
      .setSmallIcon(android.R.drawable.stat_sys_download)
      .setContentIntent(openAppPendingIntent(notificationId))
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .addAction(android.R.drawable.ic_media_pause, "Pause", pauseIntent)
      .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)

    if (progressPercent >= 0) {
      builder.setProgress(100, progressPercent, false)
    } else {
      builder.setProgress(0, 0, true)
    }

    val notification = builder.build()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
      ForegroundInfo(notificationId, notification)
    }
  }

  private fun postPausedNotification(
    taskId: String,
    fileName: String,
    downloadedBytes: Long,
    totalBytes: Long,
    notificationId: Int
  ) {
    val shortName = fileName.substringAfterLast('/')
    val pct = if (totalBytes > 0L) ((downloadedBytes * 100) / totalBytes).toInt() else 0
    val text = if (totalBytes > 0L) {
      "Paused at $pct% (${FormatUtils.formatBytes(downloadedBytes)} / ${FormatUtils.formatBytes(totalBytes)})"
    } else {
      "Paused (${FormatUtils.formatBytes(downloadedBytes)})"
    }
    val resumeIntent = actionPendingIntent(DownloadActionReceiver.ACTION_RESUME, taskId, notificationId + 3)
    val cancelIntent = actionPendingIntent(DownloadActionReceiver.ACTION_CANCEL, taskId, notificationId + 4)

    val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
      .setContentTitle(shortName)
      .setContentText(text)
      .setSmallIcon(android.R.drawable.stat_sys_download_done)
      .setContentIntent(openAppPendingIntent(notificationId + 20000))
      .setProgress(100, pct, false)
      .setAutoCancel(true)
      .addAction(android.R.drawable.ic_media_play, "Resume", resumeIntent)
      .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
      .build()
    notificationManager.notify(notificationId + 20000, notification)
  }

  private fun postCompletionNotification(fileName: String, notificationId: Int) {
    val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
      .setContentTitle("Download complete")
      .setContentText(fileName.substringAfterLast('/'))
      .setSmallIcon(android.R.drawable.stat_sys_download_done)
      .setContentIntent(openAppPendingIntent(notificationId + 10000))
      .setAutoCancel(true)
      .build()
    notificationManager.notify(notificationId + 10000, notification)
  }

  companion object {
    const val KEY_TASK_ID = "task_id"
    const val CHANNEL_ID = "librix_downloads_channel"
  }
}
