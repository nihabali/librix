package com.example.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.authentication.ArchiveAuthManager
import com.example.core.AppResult
import com.example.domain.model.AppPreferences
import com.example.settings.SettingsDataStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates all automatic and manual sync triggers:
 * - Periodic WorkManager background schedule (15m / 30m / 1h / 6h / daily / changes-only)
 * - Sync on app open (throttled to avoid rapid repeated checks)
 * - Debounced sync on local collection/favorite changes
 * - Auto-discovery & restore immediately after signing in to Internet Archive
 */
class CloudSyncCoordinator(
  private val context: Context,
  private val authManager: ArchiveAuthManager,
  private val settingsDataStore: SettingsDataStore,
  private val vaultSyncManager: ArchiveVaultSyncManager,
  private val publicFavSyncProvider: () -> (suspend () -> AppResult<Pair<Int, Int>>)
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var changeDebounceJob: Job? = null
  private var lastAppOpenSyncMs: Long = 0L

  private val _isSyncing = MutableStateFlow(false)
  val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

  private val workManager: WorkManager by lazy {
    if (!WorkManager.isInitialized()) {
      runCatching {
        WorkManager.initialize(context.applicationContext, Configuration.Builder().build())
      }
    }
    WorkManager.getInstance(context.applicationContext)
  }

  /**
   * Synchronizes the periodic WorkManager job with the user's current Auto Sync settings.
   */
  fun applySchedule(prefs: AppPreferences, signedIn: Boolean = authManager.account.value.isSignedIn) {
    val shouldSchedule = signedIn && prefs.autoSyncEnabled && prefs.syncInterval.minutes > 0L
    if (!shouldSchedule) {
      runCatching { workManager.cancelUniqueWork(CloudSyncWorker.UNIQUE_PERIODIC_WORK) }
      return
    }
    val networkType = if (prefs.syncWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
    val constraints = Constraints.Builder()
      .setRequiredNetworkType(networkType)
      .build()
    val request = PeriodicWorkRequestBuilder<CloudSyncWorker>(
      prefs.syncInterval.minutes,
      TimeUnit.MINUTES
    )
      .setConstraints(constraints)
      .setInitialDelay(prefs.syncInterval.minutes.coerceAtMost(15L), TimeUnit.MINUTES)
      .build()
    runCatching {
      workManager.enqueueUniquePeriodicWork(
        CloudSyncWorker.UNIQUE_PERIODIC_WORK,
        ExistingPeriodicWorkPolicy.UPDATE,
        request
      )
    }
  }

  /**
   * Runs a full two-way encrypted vault sync (plus optional public IA favorites sync) immediately.
   */
  suspend fun runSyncNow(forceUpload: Boolean = false): Result<VaultSyncSummary> {
    if (_isSyncing.value) {
      return Result.failure(IllegalStateException("A sync is already in progress."))
    }
    _isSyncing.value = true
    return try {
      vaultSyncManager.syncEncryptedVault(
        publicFavSyncAction = publicFavSyncProvider(),
        forceUpload = forceUpload
      )
    } finally {
      _isSyncing.value = false
    }
  }

  /**
   * Called whenever the user opens/enters the app. Throttled to once every 2 minutes.
   */
  fun notifyAppOpened() {
    scope.launch {
      if (!authManager.account.value.isSignedIn) return@launch
      val prefs = settingsDataStore.getCurrent()
      if (!prefs.autoSyncEnabled || !prefs.syncOnAppOpen) return@launch
      if (prefs.syncWifiOnly && !isOnUnmeteredNetwork()) return@launch
      val now = System.currentTimeMillis()
      if (now - lastAppOpenSyncMs < APP_OPEN_MIN_INTERVAL_MS) return@launch
      if (now - prefs.lastSyncTimestamp < APP_OPEN_MIN_INTERVAL_MS) return@launch
      lastAppOpenSyncMs = now
      runSyncNow()
    }
  }

  /**
   * Called right after a user creates, updates, or deletes a collection, item, file, or favorite.
   * Debounces rapid edits into a single efficient encrypted upload.
   */
  fun notifyLocalDataChanged() {
    changeDebounceJob?.cancel()
    changeDebounceJob = scope.launch {
      delay(CHANGE_DEBOUNCE_MS)
      if (!authManager.account.value.isSignedIn) return@launch
      val prefs = settingsDataStore.getCurrent()
      if (!prefs.autoSyncEnabled || !prefs.syncOnChanges) return@launch
      if (prefs.syncWifiOnly && !isOnUnmeteredNetwork()) return@launch
      runSyncNow()
    }
  }

  /**
   * Called immediately after a user signs in (via password or browser handoff) so their
   * encrypted vault is discovered and restored automatically without manual setup.
   */
  fun notifyAccountSignedIn() {
    scope.launch {
      val prefs = settingsDataStore.getCurrent()
      applySchedule(prefs, signedIn = true)
      runSyncNow()
    }
  }

  fun notifyAccountSignedOut() {
    changeDebounceJob?.cancel()
    runCatching { workManager.cancelUniqueWork(CloudSyncWorker.UNIQUE_PERIODIC_WORK) }
  }

  private fun isOnUnmeteredNetwork(): Boolean {
    return runCatching {
      val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
      val net = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(net) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)
  }

  companion object {
    private const val CHANGE_DEBOUNCE_MS = 6_000L
    private const val APP_OPEN_MIN_INTERVAL_MS = 2 * 60 * 1000L
  }
}
