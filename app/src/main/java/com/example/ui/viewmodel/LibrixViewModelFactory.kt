package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.di.AppContainer

class LibrixViewModelFactory(
  private val container: AppContainer,
  private val identifierArg: String? = null
) : ViewModelProvider.Factory {

  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    return when {
      modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
        archiveRepository = container.archiveRepository,
        libraryRepository = container.libraryRepository,
        settingsDataStore = container.settingsDataStore
      ) as T
      modelClass.isAssignableFrom(ExploreViewModel::class.java) -> ExploreViewModel(
        archiveRepository = container.archiveRepository
      ) as T
      modelClass.isAssignableFrom(SearchViewModel::class.java) -> SearchViewModel(
        archiveRepository = container.archiveRepository,
        libraryRepository = container.libraryRepository,
        settingsDataStore = container.settingsDataStore
      ) as T
      modelClass.isAssignableFrom(ItemDetailsViewModel::class.java) -> ItemDetailsViewModel(
        identifier = identifierArg.orEmpty(),
        archiveRepository = container.archiveRepository,
        libraryRepository = container.libraryRepository,
        downloadManager = container.downloadManager,
        authManager = container.authManager,
        settingsDataStore = container.settingsDataStore
      ) as T
      modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(
        libraryRepository = container.libraryRepository,
        downloadManager = container.downloadManager
      ) as T
      modelClass.isAssignableFrom(WaybackViewModel::class.java) -> WaybackViewModel(
        archiveRepository = container.archiveRepository
      ) as T
      modelClass.isAssignableFrom(AccountViewModel::class.java) -> AccountViewModel(
        authManager = container.authManager,
        archiveRepository = container.archiveRepository,
        libraryRepository = container.libraryRepository,
        cloudSyncCoordinator = container.cloudSyncCoordinator
      ) as T
      modelClass.isAssignableFrom(BackupViewModel::class.java) -> BackupViewModel(
        backupRepository = container.backupRepository
      ) as T
      modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
        context = container.appContext,
        settingsDataStore = container.settingsDataStore,
        libraryRepository = container.libraryRepository,
        authManager = container.authManager,
        cloudSyncCoordinator = container.cloudSyncCoordinator
      ) as T
      else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
