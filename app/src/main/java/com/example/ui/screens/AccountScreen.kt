package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppResult
import com.example.core.ExternalLinksConfig
import com.example.domain.model.AppPreferences
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.viewmodel.AccountViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
  viewModel: AccountViewModel,
  preferences: AppPreferences,
  onBack: () -> Unit,
  onOpenItem: (String) -> Unit,
  onOpenBrowserUrl: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val account by viewModel.account.collectAsStateWithLifecycle()
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  var emailInput by remember { mutableStateOf("") }
  var passwordInput by remember { mutableStateOf("") }
  var showBrowserSignIn by remember { mutableStateOf(false) }
  var showSyncConfirm by remember { mutableStateOf(false) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text("Internet Archive Account") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          if (account.isSignedIn) {
            IconButton(onClick = { viewModel.refreshAccountContent() }) {
              Icon(Icons.Default.Refresh, contentDescription = "Refresh account data")
            }
            IconButton(onClick = { viewModel.signOut() }) {
              Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
            }
          }
        }
      )
    }
  ) { innerPadding ->
    if (showBrowserSignIn) {
      BrowserSignInPane(
        onBack = { showBrowserSignIn = false },
        onSessionCaptured = { cookies ->
          if (viewModel.completeWebViewSignIn(cookies)) {
            showBrowserSignIn = false
          }
        },
        modifier = Modifier.padding(innerPadding)
      )
      return@Scaffold
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      uiState.errorMessage?.let { err ->
        item {
          Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
            Text(
              text = err,
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(14.dp)
            )
          }
        }
      }

      uiState.statusMessage?.let { msg ->
        item {
          Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
            Text(
              text = msg,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(14.dp)
            )
          }
        }
      }

      if (!account.isSignedIn) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(16.dp)
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column {
                  Text("Guest Mode Active", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "Browse, search, read, play, download, and manage local collections privately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
          }
        }

        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(16.dp)
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("Sign In to Internet Archive", style = MaterialTheme.typography.titleLarge)
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                  "Passwords are never saved. Session tokens are encrypted via Android Keystore.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }

              OutlinedTextField(
                value = emailInput,
                onValueChange = { emailInput = it },
                label = { Text("Internet Archive Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("account_email_input")
              )
              OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("account_password_input")
              )

              Button(
                onClick = { viewModel.signIn(emailInput, passwordInput) },
                enabled = !uiState.isSigningIn && emailInput.isNotBlank() && passwordInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("account_signin_btn")
              ) {
                if (uiState.isSigningIn) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                  Spacer(Modifier.width(8.dp))
                }
                Text("Sign In")
              }

              OutlinedButton(
                onClick = { showBrowserSignIn = true },
                modifier = Modifier.fillMaxWidth()
              ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Browser Handoff Sign-In (archive.org)")
              }

              OutlinedButton(
                onClick = { onOpenBrowserUrl(ExternalLinksConfig.INTERNET_ARCHIVE_REGISTER) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("account_create_btn")
              ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create an Internet Archive Account")
              }
            }
          }
        }
      } else {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(16.dp)
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(account.screenName, style = MaterialTheme.typography.titleLarge)
              Text(
                "@${account.username} • ${account.email}",
                style = MaterialTheme.typography.bodySmall
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { showSyncConfirm = true },
                  enabled = preferences.manualSyncEnabled
                ) {
                  Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Sync IA Favorites")
                }
                OutlinedButton(onClick = {
                  onOpenBrowserUrl("https://archive.org/details/@${account.username}")
                }) {
                  Text("My Profile")
                }
              }
              if (!preferences.manualSyncEnabled) {
                Text(
                  "Cloud sync is disabled by default. Enable Manual Sync in Settings to import supported IA favorites.",
                  style = MaterialTheme.typography.bodySmall
                )
              }
            }
          }
        }

        item {
          Text("Internet Archive Favorites", style = MaterialTheme.typography.titleMedium)
        }
        when (val favs = uiState.iaFavorites) {
          is AppResult.Loading -> item { LoadingStateView("Loading Internet Archive favorites…") }
          is AppResult.Error -> item { ErrorStateView(favs.message, onRetry = { viewModel.refreshAccountContent() }) }
          is AppResult.Success -> {
            if (favs.data.isEmpty()) {
              item {
                Text("No favorites found on your Internet Archive profile.", style = MaterialTheme.typography.bodyMedium)
              }
            } else {
              items(favs.data, key = { "ia_fav_${it.identifier}" }) { item ->
                Card(
                  onClick = { onOpenItem(item.identifier) },
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    ArchiveThumbnail(
                      url = item.thumbnailUrl,
                      mediaType = item.mediaType,
                      contentDescription = item.title,
                      modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
          null -> Unit
        }

        item {
          Text("My Uploads", style = MaterialTheme.typography.titleMedium)
        }
        when (val ups = uiState.iaUploads) {
          is AppResult.Loading -> item { LoadingStateView("Loading your uploads…") }
          is AppResult.Error -> item { ErrorStateView(ups.message) }
          is AppResult.Success -> {
            if (ups.data.isEmpty()) {
              item {
                Text("No public uploads found for this account.", style = MaterialTheme.typography.bodyMedium)
              }
            } else {
              items(ups.data, key = { "ia_up_${it.identifier}" }) { item ->
                Card(
                  onClick = { onOpenItem(item.identifier) },
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    ArchiveThumbnail(
                      url = item.thumbnailUrl,
                      mediaType = item.mediaType,
                      contentDescription = item.title,
                      modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
          null -> Unit
        }
      }
    }

    if (showSyncConfirm) {
      AlertDialog(
        onDismissRequest = { showSyncConfirm = false },
        title = { Text("Sync Internet Archive Favorites?") },
        text = {
          Text("Librix will fetch your supported Internet Archive favorites into your local Favorites list. Private local collections remain strictly on your device.")
        },
        confirmButton = {
          Button(onClick = {
            showSyncConfirm = false
            viewModel.runManualSync()
          }) { Text("Sync Now") }
        },
        dismissButton = {
          TextButton(onClick = { showSyncConfirm = false }) { Text("Cancel") }
        }
      )
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BrowserSignInPane(
  onBack: () -> Unit,
  onSessionCaptured: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  Column(modifier = modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      TextButton(onClick = onBack) { Text("Cancel") }
      Text("Sign in at archive.org", style = MaterialTheme.typography.titleSmall)
      Button(onClick = {
        val cookies = CookieManager.getInstance().getCookie("https://archive.org").orEmpty()
        onSessionCaptured(cookies)
      }) { Text("Complete") }
    }
    AndroidView(
      factory = { ctx ->
        WebView(ctx).apply {
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          CookieManager.getInstance().setAcceptCookie(true)
          webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
              val cookies = CookieManager.getInstance().getCookie("https://archive.org").orEmpty()
              if (cookies.contains("logged-in-user=") && cookies.contains("logged-in-sig=")) {
                onSessionCaptured(cookies)
              }
            }
          }
          loadUrl(ExternalLinksConfig.INTERNET_ARCHIVE_LOGIN)
        }
      },
      modifier = Modifier.fillMaxSize()
    )
  }
}
