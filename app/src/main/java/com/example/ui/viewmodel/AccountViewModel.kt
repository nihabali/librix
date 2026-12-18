package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.authentication.ArchiveAuthManager
import com.example.core.AppResult
import com.example.domain.model.ArchiveItem
import com.example.domain.model.UserAccount
import com.example.repository.ArchiveRepository
import com.example.repository.LibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
  val isSigningIn: Boolean = false,
  val errorMessage: String? = null,
  val statusMessage: String? = null,
  val iaFavorites: AppResult<List<ArchiveItem>>? = null,
  val iaUploads: AppResult<List<ArchiveItem>>? = null
)

class AccountViewModel(
  private val authManager: ArchiveAuthManager,
  private val archiveRepository: ArchiveRepository,
  private val libraryRepository: LibraryRepository
) : ViewModel() {

  val account: StateFlow<UserAccount> = authManager.account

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
          _uiState.update { it.copy(isSigningIn = false, statusMessage = "Signed in as ${acct.screenName.ifBlank { email }}") }
          refreshAccountContent()
        },
        onFailure = { err ->
          _uiState.update { it.copy(isSigningIn = false, errorMessage = err.message ?: "Sign-in failed.") }
        }
      )
    }
  }

  fun completeWebViewSignIn(cookieString: String): Boolean {
    val result = authManager.importWebViewSessionCookies(cookieString)
    return result.fold(
      onSuccess = { acct ->
        _uiState.update { it.copy(errorMessage = null, statusMessage = "Signed in as ${acct.screenName}") }
        refreshAccountContent()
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
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    viewModelScope.launch {
      when (val res = libraryRepository.syncSupportedAccountFavorites()) {
        is AppResult.Success -> _uiState.update {
          it.copy(statusMessage = "Synced ${res.data} new favorites from Internet Archive.")
        }
        is AppResult.Error -> _uiState.update {
          it.copy(errorMessage = res.message)
        }
        is AppResult.Loading -> Unit
      }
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
