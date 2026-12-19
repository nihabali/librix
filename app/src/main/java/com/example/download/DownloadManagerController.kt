package com.example.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.core.FormatUtils
import com.example.database.DownloadDao
import com.example.database.DownloadTaskEntity
import com.example.domain.model.ArchiveFile
import com.example.domain.model.DownloadState
import com.example.settings.SettingsDataStore
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DownloadManagerController(
  private val context: Context,
  private val downloadDao: DownloadDao,
  private val settingsDataStore: SettingsDataStore
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val workManager: WorkManager by lazy {
    val appCtx = context.applicationContext
    if (!WorkManager.isInitialized()) {
      runCatching {
        WorkManager.initialize(appCtx, Configuration.Builder().build())
      }
    }
    WorkManager.getInstance(appCtx)
  }

  init {
    scope.launch {
      runCatching {
        val incomplete = downloadDao.getIncompleteTasks()
        incomplete.forEach { task ->
          val file = File(task.localFilePath)
          if (task.state == DownloadState.DOWNLOADING.id) {
            downloadDao.upsert(
              task.copy(
                downloadedBytes = if (file.exists()) file.length() else task.downloadedBytes,
                state = DownloadState.PAUSED.id,
                speedBytesPerSec = 0L,
                etaSeconds = 0L
              )
            )
          }
        }
      }
    }
  }

  suspend fun enqueueDownload(
    identifier: String,
    itemTitle: String,
    file: ArchiveFile,
    thumbnailUrl: String
  ): DownloadTaskEntity {
    val existing = downloadDao.getByItemAndFile(identifier, file.name)
    if (existing != null && existing.state == DownloadState.COMPLETED.id && File(existing.localFilePath).exists()) {
      return existing
    }

    val downloadsDir = File(context.filesDir, "downloads/$identifier").apply { mkdirs() }
    val safeName = FormatUtils.sanitizeFileName(file.name.substringAfterLast('/'))
    val targetFile = File(downloadsDir, safeName)
    val taskId = existing?.id ?: "${identifier}_${safeName}".hashCode().toString()
    val url = FormatUtils.downloadUrlFor(identifier, file.name)

    val entity = DownloadTaskEntity(
      id = taskId,
      identifier = identifier,
      itemTitle = itemTitle,
      fileName = file.name,
      format = file.format,
      downloadUrl = url,
      localFilePath = targetFile.absolutePath,
      thumbnailUrl = thumbnailUrl,
      totalBytes = file.sizeBytes,
      downloadedBytes = if (targetFile.exists()) targetFile.length() else 0L,
      state = DownloadState.QUEUED.id,
      createdAt = existing?.createdAt ?: System.currentTimeMillis(),
      updatedAt = System.currentTimeMillis()
    )
    downloadDao.upsert(entity)
    scheduleWork(entity)
    return entity
  }

  suspend fun pauseDownload(taskId: String) {
    val task = downloadDao.getById(taskId) ?: return
    task.workRequestId?.let { uuidStr ->
      runCatching { workManager.cancelWorkById(UUID.fromString(uuidStr)) }
    }
    workManager.cancelUniqueWork("librix_dl_$taskId")
    val bytes = File(task.localFilePath).let { if (it.exists()) it.length() else task.downloadedBytes }
    downloadDao.upsert(
      task.copy(
        state = DownloadState.PAUSED.id,
        downloadedBytes = bytes,
        speedBytesPerSec = 0L,
        etaSeconds = 0L,
        updatedAt = System.currentTimeMillis()
      )
    )
  }

  suspend fun resumeDownload(taskId: String) {
    val task = downloadDao.getById(taskId) ?: return
    val updated = task.copy(
      state = DownloadState.QUEUED.id,
      errorMessage = null,
      updatedAt = System.currentTimeMillis()
    )
    downloadDao.upsert(updated)
    scheduleWork(updated)
  }

  suspend fun retryDownload(taskId: String) = resumeDownload(taskId)

  suspend fun pauseAllActive(tasks: List<DownloadTaskEntity>) {
    tasks.filter {
      val s = DownloadState.fromId(it.state)
      s == DownloadState.DOWNLOADING || s == DownloadState.QUEUED
    }.forEach { pauseDownload(it.id) }
  }

  suspend fun resumeAllPaused(tasks: List<DownloadTaskEntity>) {
    tasks.filter { DownloadState.fromId(it.state) == DownloadState.PAUSED }
      .forEach { resumeDownload(it.id) }
  }

  suspend fun retryAllFailed(tasks: List<DownloadTaskEntity>) {
    tasks.filter {
      val s = DownloadState.fromId(it.state)
      s == DownloadState.FAILED || s == DownloadState.CANCELLED
    }.forEach { resumeDownload(it.id) }
  }

  suspend fun cancelDownload(taskId: String) {
    val task = downloadDao.getById(taskId) ?: return
    downloadDao.upsert(
      task.copy(
        state = DownloadState.CANCELLED.id,
        speedBytesPerSec = 0L,
        etaSeconds = 0L,
        updatedAt = System.currentTimeMillis()
      )
    )
    task.workRequestId?.let { uuidStr ->
      runCatching { workManager.cancelWorkById(UUID.fromString(uuidStr)) }
    }
    workManager.cancelUniqueWork("librix_dl_$taskId")
    File(task.localFilePath).delete()
  }

  suspend fun deleteDownload(taskId: String) {
    val task = downloadDao.getById(taskId) ?: return
    task.workRequestId?.let { uuidStr ->
      runCatching { workManager.cancelWorkById(UUID.fromString(uuidStr)) }
    }
    workManager.cancelUniqueWork("librix_dl_$taskId")
    File(task.localFilePath).delete()
    downloadDao.deleteById(taskId)
  }

  fun openExternalFile(task: DownloadTaskEntity): Result<Unit> {
    val file = File(task.localFilePath)
    if (!file.exists()) {
      return Result.failure(IllegalStateException("Downloaded file is missing from local storage."))
    }
    return runCatching {
      val uri: Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
      )
      val ext = file.extension.lowercase()
      val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
      val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(
        Intent.createChooser(intent, "Open with…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
  }

  fun shareDownloadFile(task: DownloadTaskEntity): Result<Unit> {
    val file = File(task.localFilePath)
    if (!file.exists()) {
      return Result.failure(IllegalStateException("Downloaded file is missing from local storage."))
    }
    return runCatching {
      val uri: Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
      )
      val ext = file.extension.lowercase()
      val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, task.fileName.substringAfterLast('/'))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(
        Intent.createChooser(intent, "Share file").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
  }

  private suspend fun scheduleWork(task: DownloadTaskEntity) {
    val prefs = settingsDataStore.getCurrent()
    val netType = if (prefs.wifiOnlyDownloads) NetworkType.UNMETERED else NetworkType.CONNECTED
    val constraints = Constraints.Builder()
      .setRequiredNetworkType(netType)
      .build()

    val retryDelaySec = prefs.downloadRetryDelaySec.coerceIn(10, 300).toLong()
    val request = OneTimeWorkRequestBuilder<DownloadWorker>()
      .setConstraints(constraints)
      .setBackoffCriteria(BackoffPolicy.LINEAR, retryDelaySec, TimeUnit.SECONDS)
      .setInputData(workDataOf(DownloadWorker.KEY_TASK_ID to task.id))
      .addTag("librix_download")
      .build()

    downloadDao.upsert(task.copy(workRequestId = request.id.toString()))
    workManager.enqueueUniqueWork(
      "librix_dl_${task.id}",
      ExistingWorkPolicy.REPLACE,
      request
    )
  }
}
