package com.example.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.core.FormatUtils
import com.example.database.LibrixDatabase
import com.example.domain.model.DownloadState
import com.example.network.NetworkModule
import com.example.settings.SettingsDataStore
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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

    val requestBuilder = Request.Builder().url(task.downloadUrl)
    if (existingBytes > 0L) {
      requestBuilder.header("Range", "bytes=$existingBytes-")
    }

    return@withContext try {
      downloadDao.upsert(
        task.copy(
          state = DownloadState.DOWNLOADING.id,
          errorMessage = null,
          updatedAt = System.currentTimeMillis()
        )
      )

      NetworkModule.downloadOkHttpClient.newCall(requestBuilder.build()).execute().use { response ->
        if (!response.isSuccessful && response.code != 206) {
          val msg = when (response.code) {
            401, 403 -> "File access restricted on Internet Archive (HTTP ${response.code})."
            404 -> "File not found on Internet Archive (HTTP 404)."
            416 -> {
              // Range not satisfiable; restart cleanly if file size already mismatched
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
          return@withContext if (prefs.autoRetryDownloads && response.code >= 500) Result.retry() else Result.failure()
        }

        val isPartial = response.code == 206
        val acceptRanges = response.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
        val supportsRange = isPartial || acceptRanges

        if (!isPartial && existingBytes > 0L) {
          // Server ignored Range header and sent full 200 stream
          targetFile.delete()
          existingBytes = 0L
        }

        val body = response.body ?: throw IllegalStateException("Empty download response.")
        val contentLength = body.contentLength()
        val totalBytes = when {
          isPartial && contentLength > 0L -> existingBytes + contentLength
          contentLength > 0L -> contentLength
          task.totalBytes > 0L -> task.totalBytes
          else -> 0L
        }

        val raf = RandomAccessFile(targetFile, "rw")
        raf.use { fileOut ->
          if (isPartial) {
            fileOut.seek(existingBytes)
          } else {
            fileOut.setLength(0L)
          }

          val buffer = ByteArray(16 * 1024)
          val stream = body.byteStream()
          var downloaded = existingBytes
          var lastUiUpdateMs = System.currentTimeMillis()
          var bytesSinceTick = 0L

          stream.use { input ->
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
                    totalBytes = totalBytes,
                    supportsRange = supportsRange,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    state = targetState,
                    updatedAt = System.currentTimeMillis()
                  )
                )
                if (prefs.downloadNotifications && targetState == DownloadState.PAUSED.id) {
                  postPausedNotification(taskId, task.fileName, downloaded, totalBytes, taskId.hashCode())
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
              if (elapsedMs >= 600L) {
                val speed = (bytesSinceTick * 1000L) / elapsedMs.coerceAtLeast(1L)
                val remaining = if (totalBytes > downloaded && speed > 0L) {
                  (totalBytes - downloaded) / speed
                } else 0L

                downloadDao.upsert(
                  task.copy(
                    downloadedBytes = downloaded,
                    totalBytes = totalBytes,
                    supportsRange = supportsRange,
                    speedBytesPerSec = speed,
                    etaSeconds = remaining,
                    state = DownloadState.DOWNLOADING.id,
                    updatedAt = now
                  )
                )

                if (prefs.downloadNotifications) {
                  val pct = if (totalBytes > 0L) ((downloaded * 100) / totalBytes).toInt() else -1
                  runCatching {
                    setForeground(createForegroundInfo(taskId, task.fileName, pct, downloaded, totalBytes, taskId.hashCode()))
                  }
                }

                lastUiUpdateMs = now
                bytesSinceTick = 0L
              }
            }
          }

          // Optional SAF export if user selected custom download folder
          val safUri = prefs.downloadTreeUri?.let { treeStr ->
            copyToUserTreeUri(Uri.parse(treeStr), targetFile, task.fileName)
          }

          val finalBytes = targetFile.length()
          downloadDao.upsert(
            task.copy(
              downloadedBytes = finalBytes,
              totalBytes = if (totalBytes > 0L) totalBytes else finalBytes,
              safUri = safUri,
              supportsRange = supportsRange,
              speedBytesPerSec = 0L,
              etaSeconds = 0L,
              state = DownloadState.COMPLETED.id,
              errorMessage = null,
              updatedAt = System.currentTimeMillis()
            )
          )
          if (prefs.downloadNotifications) {
            notificationManager.cancel(taskId.hashCode() + 20000)
            postCompletionNotification(task.fileName, taskId.hashCode())
          }
        }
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
      if (prefs.autoRetryDownloads && runAttemptCount < 2) Result.retry() else Result.failure()
    }
  }

  private fun copyToUserTreeUri(treeUri: Uri, sourceFile: File, displayName: String): String? {
    return runCatching {
      val resolver = applicationContext.contentResolver
      val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
      val createdUri = DocumentsContract.createDocument(
        resolver,
        parentDocUri,
        "application/octet-stream",
        FormatUtils.sanitizeFileName(displayName)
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
