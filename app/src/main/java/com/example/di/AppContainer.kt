package com.example.di

import android.content.Context
import com.example.authentication.ArchiveAuthManager
import com.example.database.LibrixDatabase
import com.example.download.DownloadManagerController
import com.example.media.MediaPlaybackController
import com.example.network.NetworkModule
import com.example.network.PersistentFeedCache
import com.example.repository.ArchiveRepository
import com.example.repository.BackupRepository
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.sync.ArchiveVaultSyncManager
import com.example.sync.CloudSyncCoordinator

class AppContainer(context: Context) {
  val appContext: Context = context.applicationContext
  val database: LibrixDatabase = LibrixDatabase.getInstance(appContext)
  val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)
  val authManager: ArchiveAuthManager = ArchiveAuthManager(appContext, NetworkModule.okHttpClient)

  val feedCache: PersistentFeedCache = PersistentFeedCache(appContext.cacheDir)

  val archiveRepository: ArchiveRepository = ArchiveRepository(
    api = NetworkModule.archiveApiService,
    waybackCdxApi = NetworkModule.waybackCdxService,
    authManager = authManager,
    diskCache = feedCache
  )

  val vaultSyncManager: ArchiveVaultSyncManager = ArchiveVaultSyncManager(
    context = appContext,
    okHttpClient = NetworkModule.okHttpClient,
    authManager = authManager,
    collectionDao = database.collectionDao(),
    favoriteDao = database.favoriteDao(),
    settingsDataStore = settingsDataStore
  )

  lateinit var cloudSyncCoordinator: CloudSyncCoordinator
    private set

  val libraryRepository: LibraryRepository = LibraryRepository(
    favoriteDao = database.favoriteDao(),
    collectionDao = database.collectionDao(),
    bookmarkDao = database.bookmarkDao(),
    progressDao = database.progressDao(),
    historyDao = database.historyDao(),
    downloadDao = database.downloadDao(),
    archiveRepository = archiveRepository,
    settingsDataStore = settingsDataStore,
    vaultSyncManager = vaultSyncManager,
    onSyncableDataChanged = {
      if (::cloudSyncCoordinator.isInitialized) {
        cloudSyncCoordinator.notifyLocalDataChanged()
      }
    }
  )

  init {
    cloudSyncCoordinator = CloudSyncCoordinator(
      context = appContext,
      authManager = authManager,
      settingsDataStore = settingsDataStore,
      vaultSyncManager = vaultSyncManager,
      publicFavSyncProvider = { { libraryRepository.syncSupportedAccountFavorites() } }
    )
  }

  val downloadManager: DownloadManagerController = DownloadManagerController(
    context = appContext,
    downloadDao = database.downloadDao(),
    settingsDataStore = settingsDataStore
  )

  val mediaController: MediaPlaybackController = MediaPlaybackController(
    context = appContext,
    libraryRepository = libraryRepository,
    settingsDataStore = settingsDataStore
  )

  val backupRepository: BackupRepository = BackupRepository(
    context = appContext,
    favoriteDao = database.favoriteDao(),
    collectionDao = database.collectionDao(),
    bookmarkDao = database.bookmarkDao(),
    progressDao = database.progressDao(),
    historyDao = database.historyDao(),
    downloadDao = database.downloadDao(),
    settingsDataStore = settingsDataStore
  )
}
