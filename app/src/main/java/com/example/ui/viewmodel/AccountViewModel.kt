package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.authentication.ArchiveAuthManager
import com.example.core.AppResult
import com.example.database.FavoriteEntity
import com.example.database.ListeningProgressEntity
import com.example.database.ReadingProgressEntity
import com.example.database.SearchHistoryEntity
import com.example.database.ViewedHistoryEntity
import com.example.domain.model.ArchiveItem
import com.example.domain.model.CollectionSummary
import com.example.domain.model.UserAccount
import com.example.repository.ArchiveRepository
import com.example.repository.LibraryRepository
import com.example.sync.CloudSyncCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
  val isSigningIn: Boolean = false,
  val isSyncing: Boolean = false,
  val errorMessage: String? = null,
  val statusMessage: String? = null,
  val iaFavorites: AppResult<List<ArchiveItem>>? = null,
  val iaUploads: AppResult<List<ArchiveItem>>? = null
)

class AccountViewModel(
  private val authManager: ArchiveAuthManager,
  private val archiveRepository: ArchiveRepository,
  private val libraryRepository: LibraryRepository,
  private val cloudSyncCoordinator: CloudSyncCoordinator? = null
) : ViewModel() {

  val account: StateFlow<UserAccount> = authManager.account

  val localFavorites: StateFlow<List<FavoriteEntity>> = libraryRepository.favorites
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val collections: StateFlow<List<CollectionSummary>> = libraryRepository.collections
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val searchHistory: StateFlow<List<SearchHistoryEntity>> = libraryRepository.searchHistory
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentlyViewed: StateFlow<List<ViewedHistoryEntity>> = libraryRepository.recentlyViewed
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val readingProgress: StateFlow<List<ReadingProgressEntity>> = libraryRepository.readingProgress
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val listeningProgress: StateFlow<List<ListeningProgressEntity>> = libraryRepository.listeningProgress
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _uiState = MutableStateFlow(AccountUiState())
  val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

  init {
    if (account.value.isSignedIn) {
      refreshAccountContent()
    }
  }

  fun signIn(email: String, password: String) {
    _uiState.update { it.copy(isSigningIn = true, errorMessage = null, statusMessage = null) }
    viewModelScope.launch {
      val result = authManager.signInWithCredentials(email, password)
      result.fold(
        onSuccess = { acct ->
          _uiState.update {
            it.copy(
              isSigningIn = false,
              statusMessage = "Signed in as ${acct.screenName.ifBlank { email }}. Checking encrypted cloud vault…"
            )
          }
          refreshAccountContent()
          cloudSyncCoordinator?.notifyAccountSignedIn()
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isSigningIn = false,
              errorMessage = err.message ?: "Sign-in failed."
            )
          }
        }
      )
    }
  }

  fun completeWebViewSignIn(cookieString: String): Boolean {
    val result = authManager.importWebViewSessionCookies(cookieString)
    return result.fold(
      onSuccess = { acct ->
        _uiState.update {
          it.copy(
            errorMessage = null,
            statusMessage = "Signed in as ${acct.screenName}. Checking encrypted cloud vault…"
          )
        }
        refreshAccountContent()
        cloudSyncCoordinator?.notifyAccountSignedIn()
        true
      },
      onFailure = { err ->
        _uiState.update { it.copy(errorMessage = err.message) }
        false
      }
    )
  }

  fun refreshAccountContent() {
    val current = account.value
    if (!current.isSignedIn) return
    _uiState.update { it.copy(iaFavorites = AppResult.Loading, iaUploads = AppResult.Loading) }
    viewModelScope.launch {
      val favs = archiveRepository.fetchAccountFavorites()
      val uploads = archiveRepository.fetchAccountUploads(current.email.ifBlank { current.username })
      _uiState.update { it.copy(iaFavorites = favs, iaUploads = uploads) }
    }
  }

  fun runManualSync() {
    _uiState.update { it.copy(isSyncing = true, statusMessage = null, errorMessage = null) }
    viewModelScope.launch {
      val coordinator = cloudSyncCoordinator
      if (coordinator != null) {
        coordinator.runSyncNow(forceUpload = false).fold(
          onSuccess = { summary ->
            _uiState.update {
              it.copy(
                isSyncing = false,
                statusMessage = "Sync complete: ${summary.toShortLabel()}"
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                isSyncing = false,
                errorMessage = err.message ?: "Sync failed."
              )
            }
          }
        )
      } else {
        when (val res = libraryRepository.syncSupportedAccountFavorites()) {
          is AppResult.Success -> {
            val (pulled, pushed) = res.data
            _uiState.update {
              it.copy(
                isSyncing = false,
                statusMessage = when {
                  pulled == 0 && pushed == 0 -> "Already in sync with your Internet Archive favorites."
                  else -> "Synced: $pulled pulled from Archive.org, $pushed pushed to your favorites."
                }
              )
            }
          }
          is AppResult.Error -> _uiState.update {
            it.copy(isSyncing = false, errorMessage = res.message)
          }
          is AppResult.Loading -> Unit
        }
      }
      refreshAccountContent()
    }
  }

  fun clearSearchHistory() {
    viewModelScope.launch {
      libraryRepository.clearSearchHistory()
      _uiState.update { it.copy(statusMessage = "Search history cleared.") }
    }
  }

  fun clearViewedHistory() {
    viewModelScope.launch {
      libraryRepository.clearViewedHistory()
      _uiState.update { it.copy(statusMessage = "Viewed history cleared.") }
    }
  }

  fun signOut() {
    authManager.signOut()
    _uiState.value = AccountUiState(statusMessage = "Signed out securely.")
  }

  fun clearMessages() {
    _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
  }
}
