package com.example.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.LibrixApplication

/**
 * WorkManager worker that executes encrypted Librix cloud vault sync in the background
 * according to the user's Auto Sync interval and Wi-Fi constraints.
 */
class CloudSyncWorker(
  appContext: Context,
  workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? LibrixApplication ?: return Result.failure()
    val container = app.container
    if (!container.authManager.account.value.isSignedIn) {
      return Result.success()
    }
    val prefs = container.settingsDataStore.getCurrent()
    if (!prefs.autoSyncEnabled && !inputData.getBoolean(KEY_FORCE_RUN, false)) {
      return Result.success()
    }
    val result = container.cloudSyncCoordinator.runSyncNow()
    return if (result.isSuccess) Result.success() else Result.retry()
  }

  companion object {
    const val KEY_FORCE_RUN = "force_run"
    const val UNIQUE_PERIODIC_WORK = "librix_periodic_cloud_sync"
    const val UNIQUE_ONESHOT_WORK = "librix_oneshot_cloud_sync"
  }
}
