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
import android.os.StatFs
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
import com.example.database.DownloadTaskEntity
import com.example.database.LibrixDatabase
import com.example.domain.model.DownloadCategory
import com.example.domain.model.DownloadState
import com.example.network.NetworkModule
import com.example.network.ProxyConfig
import com.example.settings.SettingsDataStore
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray

class DownloadWorker(
  appContext: Context,
  params: WorkerParameters
) : CoroutineWorker(appContext, params) {

  private class InsufficientStorageException(message: String) : Exception(message)
  private class RemoteFileChangedException(message: String) : Exception(message)

  private val db = LibrixDatabase.getInstance(appContext)
  private val downloadDao = db.downloadDao()
  private val settings = SettingsDataStore(appContext)
  private val notificationManager =
    appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
    val taskId = inputData.getString(KEY_TASK_ID) ?: return@withContext Result.failure()
    val initialTask = downloadDao.getById(taskId) ?: return@withContext Result.failure()
    var currentTask: DownloadTaskEntity = initialTask
    val prefs = settings.getCurrent()

    // Ensure proxy settings are active without rebuilding all clients when unchanged
    val proxyConfig = ProxyConfig(
      mode = prefs.proxyMode,
      host = prefs.proxyHost,
      port = prefs.proxyPort,
      username = prefs.proxyUsername,
      password = prefs.proxyPassword
    )
    if (NetworkModule.isInitialized()) {
      NetworkModule.applyProxy(proxyConfig)
    } else {
      NetworkModule.init(applicationContext, proxy = proxyConfig)
    }

    ensureChannel()
    if (prefs.downloadNotifications) {
      runCatching {
        setForeground(createForegroundInfo(taskId, initialTask.fileName, 0, initialTask.downloadedBytes, initialTask.totalBytes, taskId.hashCode()))
      }
    }

    val targetFile = File(initialTask.localFilePath)
    if (!isAllowedDownloadTarget(targetFile)) {
      downloadDao.upsert(
        initialTask.copy(
          state = DownloadState.FAILED.id,
          errorMessage = "Invalid download destination path.",
          speedBytesPerSec = 0L,
          etaSeconds = 0L,
          updatedAt = System.currentTimeMillis()
        )
      )
      DownloadRuntimeRegistry.remove(taskId)
      return@withContext Result.failure()
    }
    val parentDir = targetFile.parentFile ?: run {
      DownloadRuntimeRegistry.remove(taskId)
      return@withContext Result.failure()
    }
    parentDir.mkdirs()

    var existingBytes = if (targetFile.exists()) targetFile.length() else 0L
    if (initialTask.totalBytes > 0 && existingBytes > initialTask.totalBytes) {
      targetFile.delete()
      existingBytes = 0L
    }

    val savedBytesBeforeStart = DownloadIntegrityHelper.savedDownloadedBytes(targetFile)

    // Pre-flight disk space check when total size is already known
    if (initialTask.totalBytes > 0L) {
      val remaining = (initialTask.totalBytes - savedBytesBeforeStart).coerceAtLeast(0L)
      val spaceCheck = checkDiskSpace(parentDir, remaining)
      if (spaceCheck is StorageCheckResult.Insufficient) {
        downloadDao.upsert(
          initialTask.copy(
            downloadedBytes = savedBytesBeforeStart,
            state = DownloadState.FAILED.id,
            errorMessage = spaceCheck.message(),
            speedBytesPerSec = 0L,
            etaSeconds = 0L,
            updatedAt = System.currentTimeMillis()
          )
        )
        DownloadRuntimeRegistry.remove(taskId)
        return@withContext Result.failure()
      }
    }

    return@withContext try {
      currentTask = currentTask.copy(
        state = DownloadState.DOWNLOADING.id,
        downloadedBytes = savedBytesBeforeStart,
        errorMessage = null,
        updatedAt = System.currentTimeMillis()
      )
      downloadDao.upsert(currentTask)

      val threads = prefs.downloadThreads.coerceIn(1, 4)
      val categoryHint = DownloadCategory.classify(currentTask.fileName.substringAfterLast('/'), currentTask.format)
      val destHint = when {
        !prefs.downloadTreeUri.isNullOrBlank() -> "Custom Folder (${categoryHint.folderName})"
        prefs.saveToPublicDownloads -> "Downloads/Librix/${categoryHint.folderName}"
        else -> "App Private Storage"
      }
      val startedAtMs = System.currentTimeMillis()
      var finalTotalBytes = currentTask.totalBytes
      var supportsRange = currentTask.supportsRange
      var savedEtag = currentTask.etag
      var savedLastModified = currentTask.lastModified
      var restartedForChange = false

      DownloadRuntimeRegistry.update(
        DownloadLiveStats(
          taskId = taskId,
          downloadedBytes = savedBytesBeforeStart,
          totalBytes = finalTotalBytes,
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

      while (true) {
        try {
          val resumableMeta = DownloadIntegrityHelper.readPartsMeta(targetFile)
          val usedParallel = if (resumableMeta != null && existingBytes == 0L) {
            // Resume existing parallel parts even if settings thread count changed while paused
            finalTotalBytes = resumableMeta.totalBytes
            supportsRange = true
            savedEtag = resumableMeta.etag ?: savedEtag
            savedLastModified = resumableMeta.lastModified ?: savedLastModified
            val partAlreadyDone = DownloadIntegrityHelper.savedDownloadedBytes(targetFile)
            val spaceForParallel = checkDiskSpace(parentDir, (finalTotalBytes - partAlreadyDone).coerceAtLeast(0L) + finalTotalBytes)
            if (spaceForParallel is StorageCheckResult.Insufficient) {
              // Not enough room to merge parts alongside target; verify single-stream space
              val baseCheck = checkDiskSpace(parentDir, finalTotalBytes)
              if (baseCheck is StorageCheckResult.Insufficient) {
                throw InsufficientStorageException(baseCheck.message())
              }
              DownloadIntegrityHelper.deletePartArtifacts(targetFile)
              false
            } else {
              downloadParallel(
                taskId = taskId,
                url = currentTask.downloadUrl,
                targetFile = targetFile,
                totalBytes = resumableMeta.totalBytes,
                threads = resumableMeta.threads,
                fileName = currentTask.fileName,
                destHint = destHint,
                categoryLabel = categoryHint.label,
                maxRetries = prefs.downloadMaxRetries,
                notifications = prefs.downloadNotifications,
                initialEtag = savedEtag,
                initialLastModified = savedLastModified
              )
            }
          } else if (threads > 1 && existingBytes == 0L) {
            val probe = probeRemoteFile(currentTask.downloadUrl)
            if (probe != null && probe.contentLength > 0L) {
              val singleCheck = checkDiskSpace(parentDir, probe.contentLength)
              if (singleCheck is StorageCheckResult.Insufficient) {
                throw InsufficientStorageException(singleCheck.message())
              }
            }
            val canFitMerge = probe != null &&
              checkDiskSpace(parentDir, probe.contentLength * 2L) is StorageCheckResult.Enough
            if (probe != null && probe.supportsRange && probe.contentLength > 2L * 1024L * 1024L && canFitMerge) {
              finalTotalBytes = probe.contentLength
              supportsRange = true
              savedEtag = probe.etag
              savedLastModified = probe.lastModified
              currentTask = currentTask.copy(
                totalBytes = finalTotalBytes,
                supportsRange = true,
                etag = savedEtag,
                lastModified = savedLastModified
              )
              downloadDao.updateValidators(
                id = taskId,
                etag = savedEtag,
                lastModified = savedLastModified,
                totalBytes = finalTotalBytes,
                supportsRange = true,
                updatedAt = System.currentTimeMillis()
              )
              downloadParallel(
                taskId = taskId,
                url = currentTask.downloadUrl,
                targetFile = targetFile,
                totalBytes = probe.contentLength,
                threads = threads,
                fileName = currentTask.fileName,
                destHint = destHint,
                categoryLabel = categoryHint.label,
                maxRetries = prefs.downloadMaxRetries,
                notifications = prefs.downloadNotifications,
                initialEtag = savedEtag,
                initialLastModified = savedLastModified
              )
            } else {
              false
            }
          } else {
            false
          }

          if (!usedParallel) {
            val requestBuilder = Request.Builder().url(currentTask.downloadUrl)
            if (existingBytes > 0L) {
              requestBuilder.header("Range", "bytes=$existingBytes-")
              DownloadIntegrityHelper.selectIfRangeValidator(savedEtag, savedLastModified)?.let { validator ->
                requestBuilder.header("If-Range", validator)
              }
            }

            val singleResult = NetworkModule.downloadOkHttpClient.newCall(requestBuilder.build()).execute().use { response ->
              if (!response.isSuccessful && response.code != 206) {
                if (response.code == 416 && !restartedForChange) {
                  throw RemoteFileChangedException("Server range mismatch; restarting from zero.")
                }
                val msg = when (response.code) {
                  401, 403 -> "Sign in or check account permissions on archive.org (HTTP ${response.code})."
                  404 -> "File not found on Internet Archive (HTTP 404)."
                  416 -> {
                    DownloadIntegrityHelper.deletePartArtifacts(targetFile)
                    targetFile.delete()
                    "Server range mismatch; retry download."
                  }
                  else -> "Download failed with HTTP ${response.code}."
                }
                val permanent = response.code in listOf(401, 403, 404, 416)
                if (permanent) {
                  DownloadIntegrityHelper.deletePartArtifacts(targetFile)
                }
                currentTask = currentTask.copy(
                  downloadedBytes = if (targetFile.exists()) targetFile.length() else 0L,
                  state = DownloadState.FAILED.id,
                  errorMessage = msg,
                  speedBytesPerSec = 0L,
                  etaSeconds = 0L,
                  updatedAt = System.currentTimeMillis()
                )
                downloadDao.upsert(currentTask)
                DownloadRuntimeRegistry.remove(taskId)
                return@withContext if (prefs.autoRetryDownloads && response.code >= 500 && runAttemptCount < prefs.downloadMaxRetries) {
                  Result.retry()
                } else {
                  Result.failure()
                }
              }

              val isPartial = response.code == 206
              val responseEtag = response.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
              val responseLastModified = response.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }
              val responseContentRange = response.header("Content-Range")
              val acceptRanges = response.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
              supportsRange = isPartial || acceptRanges

              if (isPartial && existingBytes > 0L) {
                val changed = DownloadIntegrityHelper.isRemoteChanged(
                  savedEtag = savedEtag,
                  savedLastModified = savedLastModified,
                  responseEtag = responseEtag,
                  responseLastModified = responseLastModified,
                  expectedTotalBytes = currentTask.totalBytes,
                  responseContentRange = responseContentRange
                )
                if (changed) {
                  if (!restartedForChange) {
                    throw RemoteFileChangedException("Remote file changed since pause; restarting from zero.")
                  }
                  targetFile.delete()
                  existingBytes = 0L
                }
              } else if (!isPartial && existingBytes > 0L) {
                // Server returned 200 OK (e.g. If-Range validator changed or Range not supported) -> restart from 0
                targetFile.delete()
                existingBytes = 0L
              }

              val body = response.body ?: throw IllegalStateException("Empty download response.")
              val contentLength = body.contentLength()
              val rangeTotal = DownloadIntegrityHelper.parseContentRangeTotal(responseContentRange)
              finalTotalBytes = when {
                isPartial && rangeTotal != null -> rangeTotal
                isPartial && contentLength > 0L -> existingBytes + contentLength
                contentLength > 0L -> contentLength
                currentTask.totalBytes > 0L && isPartial -> currentTask.totalBytes
                else -> 0L
              }

              // Re-check disk space now that Content-Length is known
              if (finalTotalBytes > 0L) {
                val remaining = (finalTotalBytes - existingBytes).coerceAtLeast(0L)
                val check = checkDiskSpace(parentDir, remaining)
                if (check is StorageCheckResult.Insufficient) {
                  throw InsufficientStorageException(check.message())
                }
              }

              savedEtag = responseEtag ?: if (isPartial) savedEtag else null
              savedLastModified = responseLastModified ?: if (isPartial) savedLastModified else null
              currentTask = currentTask.copy(
                totalBytes = finalTotalBytes,
                supportsRange = supportsRange,
                etag = savedEtag,
                lastModified = savedLastModified
              )
              downloadDao.updateValidators(
                id = taskId,
                etag = savedEtag,
                lastModified = savedLastModified,
                totalBytes = finalTotalBytes,
                supportsRange = supportsRange,
                updatedAt = System.currentTimeMillis()
              )

              RandomAccessFile(targetFile, "rw").use { fileOut ->
                if (isPartial) fileOut.seek(existingBytes) else fileOut.setLength(0L)

                val buffer = ByteArray(32 * 1024)
                var downloaded = existingBytes
                var lastUiUpdateMs = System.currentTimeMillis()
                var lastDbUpdateMs = lastUiUpdateMs
                var lastNotifUpdateMs = lastUiUpdateMs
                var bytesSinceTick = 0L

                body.byteStream().use { input ->
                  while (true) {
                    if (isStopped) {
                      val latest = downloadDao.getById(taskId)
                      val isCancelled = latest?.state == DownloadState.CANCELLED.id
                      if (isCancelled) {
                        DownloadIntegrityHelper.deletePartArtifacts(targetFile)
                        targetFile.delete()
                      }
                      val targetState = if (isCancelled) DownloadState.CANCELLED.id else DownloadState.PAUSED.id
                      downloadDao.upsert(
                        currentTask.copy(
                          downloadedBytes = if (isCancelled) 0L else downloaded,
                          totalBytes = finalTotalBytes,
                          supportsRange = supportsRange,
                          speedBytesPerSec = 0L,
                          etaSeconds = 0L,
                          etag = if (isCancelled) null else savedEtag,
                          lastModified = if (isCancelled) null else savedLastModified,
                          state = targetState,
                          updatedAt = System.currentTimeMillis()
                        )
                      )
                      DownloadRuntimeRegistry.remove(taskId)
                      if (prefs.downloadNotifications && targetState == DownloadState.PAUSED.id) {
                        postPausedNotification(taskId, currentTask.fileName, downloaded, finalTotalBytes, taskId.hashCode())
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
                    if (elapsedMs >= DownloadIntegrityHelper.PROGRESS_UI_TICK_MS) {
                      val speed = (bytesSinceTick * 1000L) / elapsedMs.coerceAtLeast(1L)
                      val remaining = if (finalTotalBytes > downloaded && speed > 0L) {
                        (finalTotalBytes - downloaded) / speed
                      } else 0L

                      DownloadRuntimeRegistry.update(
                        DownloadLiveStats(
                          taskId = taskId,
                          downloadedBytes = downloaded,
                          totalBytes = finalTotalBytes,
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

                      // Throttle Room progress persistence to once per 3 seconds via partial UPDATE
                      if (now - lastDbUpdateMs >= DownloadIntegrityHelper.PROGRESS_DB_THROTTLE_MS) {
                        downloadDao.updateProgress(
                          id = taskId,
                          downloadedBytes = downloaded,
                          totalBytes = finalTotalBytes,
                          supportsRange = supportsRange,
                          speedBytesPerSec = speed,
                          etaSeconds = remaining,
                          updatedAt = now
                        )
                        lastDbUpdateMs = now
                      }

                      if (prefs.downloadNotifications && now - lastNotifUpdateMs >= 1_000L) {
                        val pct = if (finalTotalBytes > 0L) ((downloaded * 100) / finalTotalBytes).toInt() else -1
                        runCatching {
                          setForeground(createForegroundInfo(taskId, currentTask.fileName, pct, downloaded, finalTotalBytes, taskId.hashCode()))
                        }
                        lastNotifUpdateMs = now
                      }

                      lastUiUpdateMs = now
                      bytesSinceTick = 0L
                    }
                  }
                }
                // Flush final bytes to disk
                fileOut.fd.sync()
              }
              true
            }
            if (!singleResult) return@withContext Result.failure()
          }
          break
        } catch (changed: RemoteFileChangedException) {
          if (restartedForChange) throw changed
          restartedForChange = true
          DownloadIntegrityHelper.deletePartArtifacts(targetFile)
          targetFile.delete()
          existingBytes = 0L
          savedEtag = null
          savedLastModified = null
          currentTask = currentTask.copy(
            downloadedBytes = 0L,
            etag = null,
            lastModified = null,
            updatedAt = System.currentTimeMillis()
          )
          downloadDao.updateValidators(
            id = taskId,
            etag = null,
            lastModified = null,
            totalBytes = currentTask.totalBytes,
            supportsRange = supportsRange,
            updatedAt = System.currentTimeMillis()
          )
          downloadDao.updateProgress(
            id = taskId,
            downloadedBytes = 0L,
            totalBytes = currentTask.totalBytes,
            supportsRange = supportsRange,
            speedBytesPerSec = 0L,
            etaSeconds = 0L,
            updatedAt = System.currentTimeMillis()
          )
          DownloadRuntimeRegistry.update(
            DownloadLiveStats(
              taskId = taskId,
              downloadedBytes = 0L,
              totalBytes = currentTask.totalBytes,
              activeThreads = 1,
              maxThreads = threads,
              supportsRange = supportsRange,
              retryAttempt = runAttemptCount,
              maxRetries = prefs.downloadMaxRetries,
              destinationHint = destHint,
              categoryLabel = categoryHint.label,
              statusMessage = "Remote file changed — restarting…",
              startedAtMs = startedAtMs
            )
          )
        }
      }

      // Post-download integrity verification (SHA-1 or MD5 from metadata when available)
      val finalBytes = targetFile.length()
      DownloadRuntimeRegistry.update(
        DownloadLiveStats(
          taskId = taskId,
          downloadedBytes = finalBytes,
          totalBytes = if (finalTotalBytes > 0L) finalTotalBytes else finalBytes,
          activeThreads = 0,
          maxThreads = threads,
          supportsRange = supportsRange,
          retryAttempt = runAttemptCount,
          maxRetries = prefs.downloadMaxRetries,
          destinationHint = destHint,
          categoryLabel = categoryHint.label,
          statusMessage = "Verifying file integrity…",
          startedAtMs = startedAtMs
        )
      )

      var expectedMd5 = currentTask.expectedMd5
      var expectedSha1 = currentTask.expectedSha1
      if (expectedMd5.isNullOrBlank() && expectedSha1.isNullOrBlank()) {
        val fetched = fetchFileChecksums(currentTask.identifier, currentTask.fileName)
        if (fetched != null) {
          expectedMd5 = fetched.first
          expectedSha1 = fetched.second
          downloadDao.updateExpectedChecksums(taskId, expectedMd5, expectedSha1)
        }
      }

      when (val checksumResult = DownloadIntegrityHelper.verifyFileChecksum(targetFile, expectedMd5, expectedSha1, shouldStop = { isStopped })) {
        is ChecksumResult.Mismatch -> {
          DownloadIntegrityHelper.deletePartArtifacts(targetFile)
          targetFile.delete()
          downloadDao.upsert(
            currentTask.copy(
              downloadedBytes = 0L,
              totalBytes = if (finalTotalBytes > 0L) finalTotalBytes else finalBytes,
              speedBytesPerSec = 0L,
              etaSeconds = 0L,
              etag = null,
              lastModified = null,
              expectedMd5 = expectedMd5,
              expectedSha1 = expectedSha1,
              state = DownloadState.FAILED.id,
              errorMessage = "Verification failed (${checksumResult.algorithm} mismatch). Corrupted file deleted.",
              updatedAt = System.currentTimeMillis()
            )
          )
          DownloadRuntimeRegistry.remove(taskId)
          return@withContext Result.failure()
        }
        ChecksumResult.Cancelled -> {
          downloadDao.upsert(
            currentTask.copy(
              downloadedBytes = finalBytes,
              totalBytes = if (finalTotalBytes > 0L) finalTotalBytes else finalBytes,
              speedBytesPerSec = 0L,
              etaSeconds = 0L,
              state = DownloadState.PAUSED.id,
              updatedAt = System.currentTimeMillis()
            )
          )
          DownloadRuntimeRegistry.remove(taskId)
          return@withContext Result.success()
        }
        is ChecksumResult.Verified, ChecksumResult.Skipped -> Unit
      }

      // Export outside app private storage:
      // 1) Custom SAF folder selected by user (with categorized subfolder), OR
      // 2) Public Downloads/Librix/<Category> via MediaStore (Android 10+)
      val shortName = FormatUtils.sanitizeFileName(currentTask.fileName.substringAfterLast('/'))
      val category = DownloadCategory.classify(shortName, currentTask.format)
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

      downloadDao.upsert(
        currentTask.copy(
          downloadedBytes = finalBytes,
          totalBytes = if (finalTotalBytes > 0L) finalTotalBytes else finalBytes,
          safUri = exportedUri,
          supportsRange = supportsRange,
          speedBytesPerSec = 0L,
          etaSeconds = 0L,
          expectedMd5 = expectedMd5,
          expectedSha1 = expectedSha1,
          state = DownloadState.COMPLETED.id,
          errorMessage = null,
          updatedAt = System.currentTimeMillis()
        )
      )
      DownloadRuntimeRegistry.remove(taskId)
      if (prefs.downloadNotifications) {
        notificationManager.cancel(taskId.hashCode() + 20000)
        postCompletionNotification(currentTask.fileName, taskId.hashCode())
      }
      Result.success()
    } catch (storageEx: InsufficientStorageException) {
      val current = downloadDao.getById(taskId) ?: currentTask
      downloadDao.upsert(
        current.copy(
          downloadedBytes = DownloadIntegrityHelper.savedDownloadedBytes(targetFile),
          speedBytesPerSec = 0L,
          etaSeconds = 0L,
          state = DownloadState.FAILED.id,
          errorMessage = storageEx.message ?: "Not enough storage space.",
          updatedAt = System.currentTimeMillis()
        )
      )
      DownloadRuntimeRegistry.remove(taskId)
      Result.failure()
    } catch (ce: CancellationException) {
      val current = downloadDao.getById(taskId)
      if (current != null && current.state == DownloadState.CANCELLED.id) {
        DownloadIntegrityHelper.deletePartArtifacts(targetFile)
        targetFile.delete()
      } else if (current != null && current.state == DownloadState.DOWNLOADING.id) {
        // Keep .partN files & .parts.meta consistently on pause so resuming picks up every chunk
        val saved = DownloadIntegrityHelper.savedDownloadedBytes(targetFile)
        downloadDao.upsert(
          current.copy(
            downloadedBytes = saved.takeIf { it > 0L } ?: current.downloadedBytes,
            speedBytesPerSec = 0L,
            etaSeconds = 0L,
            state = DownloadState.PAUSED.id,
            updatedAt = System.currentTimeMillis()
          )
        )
      }
      DownloadRuntimeRegistry.remove(taskId)
      throw ce
    } catch (t: Throwable) {
      val current = downloadDao.getById(taskId) ?: currentTask
      val willRetry = prefs.autoRetryDownloads && runAttemptCount < prefs.downloadMaxRetries
      if (!willRetry) {
        // Permanent failure: keep single-stream partial file if resumable, or clean up parallel parts consistently
        DownloadIntegrityHelper.deletePartArtifacts(targetFile)
      }
      val saved = DownloadIntegrityHelper.savedDownloadedBytes(targetFile)
      downloadDao.upsert(
        current.copy(
          downloadedBytes = saved,
          speedBytesPerSec = 0L,
          etaSeconds = 0L,
          state = DownloadState.FAILED.id,
          errorMessage = t.message ?: "Network error while downloading.",
          updatedAt = System.currentTimeMillis()
        )
      )
      DownloadRuntimeRegistry.remove(taskId)
      if (willRetry) Result.retry() else Result.failure()
    }
  }

  private fun checkDiskSpace(dir: File, requiredBytes: Long): StorageCheckResult {
    return runCatching {
      val target = if (dir.exists()) dir else (dir.parentFile ?: applicationContext.filesDir)
      val stat = StatFs(target.absolutePath)
      DownloadIntegrityHelper.checkStorageSpace(requiredBytes, stat.availableBytes)
    }.getOrElse { StorageCheckResult.Enough }
  }

  private data class ProbeResult(
    val contentLength: Long,
    val supportsRange: Boolean,
    val etag: String?,
    val lastModified: String?
  )

  private fun probeRemoteFile(url: String): ProbeResult? {
    return runCatching {
      val headReq = Request.Builder().url(url).head().build()
      NetworkModule.downloadOkHttpClient.newCall(headReq).execute().use { res ->
        if (!res.isSuccessful) return@runCatching null
        val len = res.header("Content-Length")?.toLongOrNull() ?: -1L
        val accepts = res.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
        val etag = res.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
        val lastModified = res.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }
        ProbeResult(len, accepts, etag, lastModified)
      }
    }.getOrNull()
  }

  private fun fetchFileChecksums(identifier: String, fileName: String): Pair<String?, String?>? {
    return runCatching {
      val encodedId = URLEncoder.encode(identifier, "UTF-8").replace("+", "%20")
      val url = "https://archive.org/metadata/$encodedId/files"
      if (!FormatUtils.isAllowedArchiveDownloadUrl(url)) return@runCatching null
      val client = NetworkModule.okHttpClient.newBuilder()
        .callTimeout(15, TimeUnit.SECONDS)
        .build()
      val req = Request.Builder().url(url).get().build()
      client.newCall(req).execute().use { res ->
        if (!res.isSuccessful) return@runCatching null
        val raw = res.body?.string() ?: return@runCatching null
        val array = org.json.JSONObject(raw).optJSONArray("result") ?: JSONArray()
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          if (obj.optString("name") == fileName) {
            val md5 = obj.optString("md5").takeIf { it.isNotBlank() }
            val sha1 = obj.optString("sha1").takeIf { it.isNotBlank() }
            if (md5 != null || sha1 != null) return@runCatching (md5 to sha1)
            return@runCatching null
          }
        }
        null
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
    destHint: String,
    categoryLabel: String,
    maxRetries: Int,
    notifications: Boolean,
    initialEtag: String?,
    initialLastModified: String?
  ): Boolean = coroutineScope {
    val partFiles = (0 until threads).map { idx ->
      DownloadIntegrityHelper.partFile(targetFile, idx)
    }
    val mergeTemp = DownloadIntegrityHelper.mergeTempFile(targetFile)
    if (partFiles.any { !isAllowedDownloadTarget(it) } || !isAllowedDownloadTarget(mergeTemp)) {
      return@coroutineScope false
    }

    val effectiveEtagRef = AtomicReference(initialEtag)
    val effectiveLastModifiedRef = AtomicReference(initialLastModified)
    DownloadIntegrityHelper.writePartsMeta(
      targetFile,
      ParallelPartsMeta(
        totalBytes = totalBytes,
        threads = threads,
        etag = effectiveEtagRef.get(),
        lastModified = effectiveLastModifiedRef.get()
      )
    )

    val progressBytes = AtomicLongArray(threads)
    val startMs = System.currentTimeMillis()
    val lastUiTickMs = AtomicLong(startMs)
    val lastDbWriteMs = AtomicLong(startMs)
    val lastNotifMs = AtomicLong(startMs)

    // Pre-seed progress from existing .partN files when resuming
    var preExistingTotal = 0L
    for (idx in 0 until threads) {
      val (start, end) = DownloadIntegrityHelper.expectedPartRange(totalBytes, threads, idx)
      val expectedLen = end - start + 1
      val part = partFiles[idx]
      var len = if (part.exists() && part.isFile) part.length() else 0L
      if (len > expectedLen) {
        part.delete()
        len = 0L
      }
      progressBytes.set(idx, len)
      preExistingTotal += len
    }
    val bytesAtRunStart = preExistingTotal

    val ifRangeValidator = DownloadIntegrityHelper.selectIfRangeValidator(
      effectiveEtagRef.get(),
      effectiveLastModifiedRef.get()
    )

    val jobs = (0 until threads).map { idx ->
      val (chunkStart, chunkEnd) = DownloadIntegrityHelper.expectedPartRange(totalBytes, threads, idx)
      val expectedLen = chunkEnd - chunkStart + 1
      val part = partFiles[idx]
      val existingLen = progressBytes.get(idx)

      async(Dispatchers.IO) {
        if (existingLen >= expectedLen) return@async

        val reqBuilder = Request.Builder()
          .url(url)
          .header("Range", "bytes=${chunkStart + existingLen}-$chunkEnd")
        if (existingLen > 0L && ifRangeValidator != null) {
          reqBuilder.header("If-Range", ifRangeValidator)
        }

        NetworkModule.downloadOkHttpClient.newCall(reqBuilder.build()).execute().use { res ->
          if (res.code == 200 || res.code == 416) {
            throw RemoteFileChangedException("Range rejected or remote file changed (HTTP ${res.code})")
          }
          if (res.code == 401 || res.code == 403) {
            throw IllegalStateException("Sign in or check account permissions on archive.org (HTTP ${res.code}).")
          }
          if (res.code != 206) {
            throw IllegalStateException("Chunk request failed with HTTP ${res.code}")
          }

          val resEtag = res.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
          val resLastModified = res.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }
          val resContentRange = res.header("Content-Range")
          if (DownloadIntegrityHelper.isRemoteChanged(
              savedEtag = effectiveEtagRef.get(),
              savedLastModified = effectiveLastModifiedRef.get(),
              responseEtag = resEtag,
              responseLastModified = resLastModified,
              expectedTotalBytes = totalBytes,
              responseContentRange = resContentRange
            )
          ) {
            throw RemoteFileChangedException("Remote file validator changed mid-resume")
          }
          if (resEtag != null) effectiveEtagRef.compareAndSet(null, resEtag)
          if (resLastModified != null) effectiveLastModifiedRef.compareAndSet(null, resLastModified)

          val body = res.body ?: throw IllegalStateException("Empty chunk")
          RandomAccessFile(part, "rw").use { out ->
            out.seek(existingLen)
            val buf = ByteArray(32 * 1024)
            var written = existingLen
            body.byteStream().use { input ->
              while (true) {
                if (isStopped) throw CancellationException("Download stopped")
                val r = input.read(buf)
                if (r == -1) break
                out.write(buf, 0, r)
                written += r
                progressBytes.set(idx, written)

                val now = System.currentTimeMillis()
                val prevUi = lastUiTickMs.get()
                if (now - prevUi >= DownloadIntegrityHelper.PROGRESS_UI_TICK_MS &&
                  lastUiTickMs.compareAndSet(prevUi, now)
                ) {
                  var totalDownloaded = 0L
                  var activeCount = 0
                  for (i in 0 until threads) {
                    val (s, e) = DownloadIntegrityHelper.expectedPartRange(totalBytes, threads, i)
                    val len = progressBytes.get(i)
                    totalDownloaded += len
                    if (len < (e - s + 1)) activeCount++
                  }
                  val elapsedSec = ((now - startMs) / 1000.0).coerceAtLeast(0.5)
                  val speed = ((totalDownloaded - bytesAtRunStart).coerceAtLeast(0L) / elapsedSec).toLong()
                  val eta = if (speed > 0L) (totalBytes - totalDownloaded).coerceAtLeast(0L) / speed else 0L

                  DownloadRuntimeRegistry.update(
                    DownloadLiveStats(
                      taskId = taskId,
                      downloadedBytes = totalDownloaded,
                      totalBytes = totalBytes,
                      activeThreads = activeCount.coerceAtLeast(1),
                      maxThreads = threads,
                      supportsRange = true,
                      retryAttempt = runAttemptCount,
                      maxRetries = maxRetries,
                      speedBytesPerSec = speed,
                      etaSeconds = eta,
                      destinationHint = destHint,
                      categoryLabel = categoryLabel,
                      startedAtMs = startMs
                    )
                  )

                  val prevDb = lastDbWriteMs.get()
                  if (now - prevDb >= DownloadIntegrityHelper.PROGRESS_DB_THROTTLE_MS &&
                    lastDbWriteMs.compareAndSet(prevDb, now)
                  ) {
                    downloadDao.updateProgress(
                      id = taskId,
                      downloadedBytes = totalDownloaded,
                      totalBytes = totalBytes,
                      supportsRange = true,
                      speedBytesPerSec = speed,
                      etaSeconds = eta,
                      updatedAt = now
                    )
                  }

                  val prevNotif = lastNotifMs.get()
                  if (notifications && now - prevNotif >= 1_000L && lastNotifMs.compareAndSet(prevNotif, now)) {
                    val pct = ((totalDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                    runCatching {
                      setForeground(createForegroundInfo(taskId, fileName, pct, totalDownloaded, totalBytes, taskId.hashCode()))
                    }
                  }
                }
              }
            }
            out.fd.sync()
          }
        }
      }
    }

    try {
      jobs.awaitAll()
      // Verify all chunks are exact expected size before merging
      for (idx in 0 until threads) {
        val (s, e) = DownloadIntegrityHelper.expectedPartRange(totalBytes, threads, idx)
        val expectedLen = e - s + 1
        if (!partFiles[idx].exists() || partFiles[idx].length() != expectedLen) {
          throw IllegalStateException("Incomplete chunk $idx before merge")
        }
      }
      DownloadRuntimeRegistry.update(
        DownloadLiveStats(
          taskId = taskId,
          downloadedBytes = totalBytes,
          totalBytes = totalBytes,
          activeThreads = 0,
          maxThreads = threads,
          supportsRange = true,
          retryAttempt = runAttemptCount,
          maxRetries = maxRetries,
          destinationHint = destHint,
          categoryLabel = categoryLabel,
          statusMessage = "Merging downloaded parts…",
          startedAtMs = startMs
        )
      )
      val merged = DownloadIntegrityHelper.atomicMergeParts(
        partFiles = partFiles,
        tempFile = mergeTemp,
        targetFile = targetFile,
        expectedTotalBytes = totalBytes
      )
      if (!merged) {
        throw IllegalStateException("Failed to merge downloaded parts.")
      }
      DownloadIntegrityHelper.deletePartArtifacts(targetFile)
      true
    } catch (ce: CancellationException) {
      // Keep .partN and .parts.meta intact so pause/stop can resume cleanly
      throw ce
    } catch (changed: RemoteFileChangedException) {
      DownloadIntegrityHelper.deletePartArtifacts(targetFile)
      throw changed
    } catch (err: Throwable) {
      // Keep .partN and .parts.meta on transient failure so retry resumes cleanly;
      // permanent failure cleanup is handled by caller.
      throw err
    }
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
        if (!FormatUtils.isFileInsideDirectory(dest, dir)) return@runCatching null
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

  private fun isAllowedDownloadTarget(file: File): Boolean {
    val internalDir = File(applicationContext.filesDir, "downloads")
    if (FormatUtils.isFileInsideDirectory(file, internalDir)) return true
    val externalDir = applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
    return externalDir != null && FormatUtils.isFileInsideDirectory(file, externalDir)
  }

  companion object {
    const val KEY_TASK_ID = "task_id"
    const val CHANNEL_ID = "librix_downloads_channel"
  }
}
