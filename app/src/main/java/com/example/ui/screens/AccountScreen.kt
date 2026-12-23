package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import com.example.ui.components.safelyDestroyWebView
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.core.AppResult
import com.example.core.ExternalLinksConfig
import com.example.core.FormatUtils
import com.example.domain.model.AppPreferences
import com.example.domain.model.ViewMode
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.viewmodel.AccountViewModel
import java.text.DateFormat
import java.util.Date

private enum class ProfileTab(val label: String) {
  FAVORITES("Favorites"),
  UPLOADS("Uploads"),
  COLLECTIONS("Collections"),
  HISTORY("History")
}

private enum class HistorySubTab(val label: String) {
  MEDIA("Watch & Audio"),
  READING("Reading & Viewed"),
  SEARCH("Searches")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
  viewModel: AccountViewModel,
  preferences: AppPreferences,
  onBack: () -> Unit,
  onOpenItem: (String) -> Unit,
  onOpenBrowserUrl: (String) -> Unit,
  onOpenCollection: (Long) -> Unit = {},
  onOpenUpload: () -> Unit = {},
  onOpenWayback: () -> Unit = {},
  onRunSearch: (String, String) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier
) {
  val account by viewModel.account.collectAsStateWithLifecycle()
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val localFavorites by viewModel.localFavorites.collectAsStateWithLifecycle()
  val collections by viewModel.collections.collectAsStateWithLifecycle()
  val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
  val recentlyViewed by viewModel.recentlyViewed.collectAsStateWithLifecycle()
  val readingProgress by viewModel.readingProgress.collectAsStateWithLifecycle()
  val listeningProgress by viewModel.listeningProgress.collectAsStateWithLifecycle()

  var emailInput by remember { mutableStateOf("") }
  var passwordInput by remember { mutableStateOf("") }
  var showBrowserSignIn by remember { mutableStateOf(false) }
  var showSyncConfirm by remember { mutableStateOf(false) }
  var selectedTab by remember { mutableIntStateOf(0) }
  var selectedHistoryTab by remember { mutableIntStateOf(0) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text(if (account.isSignedIn) "Profile" else "Account", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          if (account.isSignedIn) {
            IconButton(onClick = { viewModel.refreshAccountContent() }) {
              Icon(Icons.Default.Refresh, contentDescription = "Refresh profile")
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
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      uiState.errorMessage?.let { err ->
        item {
          Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
            Text(
              text = err,
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.fillMaxWidth().padding(14.dp)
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
              modifier = Modifier.fillMaxWidth().padding(14.dp)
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
            Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                Icons.Default.AccountCircle,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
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
                Text("Browser Handoff Sign-In", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }

              OutlinedButton(
                onClick = { onOpenBrowserUrl(ExternalLinksConfig.INTERNET_ARCHIVE_REGISTER) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("account_create_btn")
              ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create an Internet Archive Account", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      } else {
        // Profile Header Card with Avatar, Sync Profile, Edit Profile & Public Page
        item {
          val avatarUrl = remember(account.username) {
            "https://archive.org/services/img/@${account.username}"
          }
          val displayInitial = (account.screenName.ifBlank { account.username }.firstOrNull() ?: 'L').uppercaseChar()

          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                SubcomposeAsyncImage(
                  model = avatarUrl,
                  contentDescription = "${account.screenName} profile picture",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                  loading = {
                    ProfileInitialFallback(initial = displayInitial)
                  },
                  error = {
                    ProfileInitialFallback(initial = displayInitial)
                  }
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = account.screenName.ifBlank { account.username },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "@${account.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  if (account.email.isNotBlank()) {
                    Text(
                      text = account.email,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
                IconButton(
                  onClick = { onOpenBrowserUrl("https://archive.org/details/@${account.username}") },
                  modifier = Modifier.testTag("account_web_profile_icon_btn")
                ) {
                  Icon(
                    imageVector = Icons.Default.OpenInBrowser,
                    contentDescription = "Open public web profile",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                  )
                }
              }

              // Compact single-row profile actions
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Button(
                  onClick = { showSyncConfirm = true },
                  enabled = !uiState.isSyncing,
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                  modifier = Modifier.weight(1f).testTag("sync_profile_btn")
                ) {
                  if (uiState.isSyncing) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(16.dp),
                      strokeWidth = 2.dp,
                      color = MaterialTheme.colorScheme.onPrimary
                    )
                  } else {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                  }
                  Spacer(Modifier.width(4.dp))
                  Text("Sync Profile", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                  onClick = { onOpenBrowserUrl("https://archive.org/account/") },
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                  modifier = Modifier.weight(1f).testTag("edit_profile_btn")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Edit Profile", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }

              if (preferences.lastSyncTimestamp > 0L) {
                Text(
                  text = "Last synced: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(preferences.lastSyncTimestamp))}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }

        // Compact Material 3 Expressive Quick Actions (2-column grid, no horizontal swipe)
        item {
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Surface(
              onClick = onOpenUpload,
              shape = RoundedCornerShape(18.dp),
              color = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              tonalElevation = 1.dp,
              modifier = Modifier
                .weight(1f)
                .testTag("account_upload_btn")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Box(
                  modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.CloudUpload,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Upload Item",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "Publish to Archive",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }

            Surface(
              onClick = onOpenWayback,
              shape = RoundedCornerShape(18.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor = MaterialTheme.colorScheme.onSurface,
              tonalElevation = 1.dp,
              modifier = Modifier
                .weight(1f)
                .testTag("account_wayback_btn")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Box(
                  modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.Public,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Save Webpage",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "Wayback snapshot",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }
          }
        }

        // Scrollable Profile Tabs
        item {
          PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 0.dp
          ) {
            ProfileTab.entries.forEachIndexed { idx, tab ->
              Tab(
                selected = selectedTab == idx,
                onClick = { selectedTab = idx },
                text = { Text(tab.label, maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("profile_tab_${tab.name.lowercase()}")
              )
            }
          }
        }

        when (ProfileTab.entries[selectedTab]) {
          ProfileTab.FAVORITES -> {
            item {
              Text("Internet Archive Favorites", style = MaterialTheme.typography.titleMedium)
            }
            when (val favs = uiState.iaFavorites) {
              is AppResult.Loading -> item {
                LoadingStateView(
                  message = "Loading Internet Archive favorites…",
                  viewMode = ViewMode.LIST,
                  cardCornerRadiusDp = preferences.cardCornerRadiusDp,
                  itemSpacingDp = preferences.itemSpacingDp
                )
              }
              is AppResult.Error -> item {
                ErrorStateView(favs.message, onRetry = { viewModel.refreshAccountContent() })
              }
              is AppResult.Success -> {
                if (favs.data.isEmpty()) {
                  item {
                    EmptyProfileNote("No public favorites found on your Internet Archive profile.")
                  }
                } else {
                  items(favs.data, key = { "ia_fav_${it.identifier}" }, contentType = { "profile_item" }) { item ->
                    ProfileCompactItemRow(
                      title = item.title,
                      subtitle = item.creator.ifBlank { item.mediaType },
                      thumbnailUrl = item.thumbnailUrl,
                      mediaType = item.mediaType,
                      onClick = { onOpenItem(item.identifier) }
                    )
                  }
                }
              }
              null -> Unit
            }

            if (localFavorites.isNotEmpty()) {
              item {
                Spacer(Modifier.height(4.dp))
                Text("Saved Offline / Local Favorites (${localFavorites.size})", style = MaterialTheme.typography.titleMedium)
              }
              items(localFavorites, key = { "local_fav_${it.identifier}" }, contentType = { "profile_item" }) { fav ->
                ProfileCompactItemRow(
                  title = fav.title,
                  subtitle = fav.creator.ifBlank { fav.primaryFormat },
                  thumbnailUrl = fav.thumbnailUrl,
                  mediaType = fav.mediaType,
                  onClick = { onOpenItem(fav.identifier) }
                )
              }
            }
          }

          ProfileTab.UPLOADS -> {
            when (val ups = uiState.iaUploads) {
              is AppResult.Loading -> item {
                LoadingStateView(
                  message = "Loading your uploads…",
                  viewMode = ViewMode.LIST,
                  cardCornerRadiusDp = preferences.cardCornerRadiusDp,
                  itemSpacingDp = preferences.itemSpacingDp
                )
              }
              is AppResult.Error -> item {
                ErrorStateView(ups.message, onRetry = { viewModel.refreshAccountContent() })
              }
              is AppResult.Success -> {
                if (ups.data.isEmpty()) {
                  item { EmptyProfileNote("No public uploads found for this account.") }
                } else {
                  items(ups.data, key = { "ia_up_${it.identifier}" }, contentType = { "profile_item" }) { item ->
                    ProfileCompactItemRow(
                      title = item.title,
                      subtitle = item.date.ifBlank { item.mediaType },
                      thumbnailUrl = item.thumbnailUrl,
                      mediaType = item.mediaType,
                      onClick = { onOpenItem(item.identifier) }
                    )
                  }
                }
              }
              null -> Unit
            }
          }

          ProfileTab.COLLECTIONS -> {
            if (collections.isEmpty()) {
              item {
                EmptyProfileNote("No local collections yet. Use \"Collect\" on any item to organize your library.")
              }
            } else {
              items(collections, key = { "col_${it.id}" }, contentType = { "collection_card" }) { col ->
                Card(
                  onClick = { onOpenCollection(col.id) },
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Box(
                      modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(
                        Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                      )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = col.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = "${col.itemCount} item${if (col.itemCount == 1) "" else "s"}" +
                          if (col.description.isNotBlank()) " • ${col.description}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }
                }
              }
            }
          }

          ProfileTab.HISTORY -> {
            item {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                  count = HistorySubTab.entries.size,
                  key = { idx -> HistorySubTab.entries[idx].name },
                  contentType = { "history_tab_chip" }
                ) { idx ->
                  val sub = HistorySubTab.entries[idx]
                  FilterChip(
                    selected = selectedHistoryTab == idx,
                    onClick = { selectedHistoryTab = idx },
                    label = { Text(sub.label, maxLines = 1, softWrap = false) }
                  )
                }
              }
            }

            when (HistorySubTab.entries[selectedHistoryTab]) {
              HistorySubTab.MEDIA -> {
                if (listeningProgress.isEmpty()) {
                  item { EmptyProfileNote("No watch or audio playback history yet.") }
                } else {
                  items(listeningProgress, key = { "media_${it.identifier}_${it.fileName}" }, contentType = { "media_history_card" }) { entry ->
                    val ratio = if (entry.durationMs > 0) (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0f
                    Card(
                      onClick = { onOpenItem(entry.identifier) },
                      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                      shape = RoundedCornerShape(12.dp)
                    ) {
                      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                          ArchiveThumbnail(
                            url = entry.thumbnailUrl,
                            mediaType = if (entry.mediaKind == "video") "movies" else "audio",
                            contentDescription = entry.itemTitle,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                          )
                          Spacer(Modifier.width(10.dp))
                          Column(modifier = Modifier.weight(1f)) {
                            Text(
                              text = entry.itemTitle,
                              style = MaterialTheme.typography.titleSmall,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis
                            )
                            Text(
                              text = "${if (entry.mediaKind == "video") "Video" else "Audio"} • ${FormatUtils.formatDurationMs(entry.positionMs)} / ${FormatUtils.formatDurationMs(entry.durationMs)}",
                              style = MaterialTheme.typography.bodySmall,
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis
                            )
                          }
                          Icon(Icons.Default.PlayCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        if (ratio > 0f) {
                          LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(99.dp))
                          )
                        }
                      }
                    }
                  }
                }
              }

              HistorySubTab.READING -> {
                if (readingProgress.isNotEmpty()) {
                  item { Text("Reading Progress", style = MaterialTheme.typography.titleSmall) }
                  items(readingProgress, key = { "read_${it.identifier}_${it.fileName}" }, contentType = { "reading_history_card" }) { r ->
                    Card(
                      onClick = { onOpenItem(r.identifier) },
                      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                      shape = RoundedCornerShape(12.dp)
                    ) {
                      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                          ArchiveThumbnail(
                            url = r.thumbnailUrl,
                            mediaType = "texts",
                            contentDescription = r.itemTitle,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                          )
                          Spacer(Modifier.width(10.dp))
                          Column(modifier = Modifier.weight(1f)) {
                            Text(r.itemTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                              "${r.format} • ${(r.progressPercent * 100).toInt()}% read",
                              style = MaterialTheme.typography.bodySmall,
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis
                            )
                          }
                          Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        LinearProgressIndicator(
                          progress = { r.progressPercent.coerceIn(0f, 1f) },
                          modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(99.dp))
                        )
                      }
                    }
                  }
                }

                item {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("Recently Viewed", style = MaterialTheme.typography.titleSmall)
                    if (recentlyViewed.isNotEmpty()) {
                      TextButton(onClick = { viewModel.clearViewedHistory() }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", maxLines = 1, softWrap = false)
                      }
                    }
                  }
                }
                if (recentlyViewed.isEmpty()) {
                  item { EmptyProfileNote("No recently viewed items yet.") }
                } else {
                  items(recentlyViewed, key = { "viewed_${it.identifier}" }, contentType = { "profile_item" }) { v ->
                    ProfileCompactItemRow(
                      title = v.title,
                      subtitle = v.creator.ifBlank { v.mediaType },
                      thumbnailUrl = v.thumbnailUrl,
                      mediaType = v.mediaType,
                      onClick = { onOpenItem(v.identifier) }
                    )
                  }
                }
              }

              HistorySubTab.SEARCH -> {
                item {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("Search History", style = MaterialTheme.typography.titleSmall)
                    if (searchHistory.isNotEmpty()) {
                      TextButton(onClick = { viewModel.clearSearchHistory() }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", maxLines = 1, softWrap = false)
                      }
                    }
                  }
                }
                if (searchHistory.isEmpty()) {
                  item { EmptyProfileNote("No search history recorded yet.") }
                } else {
                  items(searchHistory, key = { "sh_${it.query}_${it.searchedAt}" }, contentType = { "search_history_card" }) { sh ->
                    Card(
                      onClick = { onRunSearch(sh.query, sh.mediaTypeId) },
                      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                      shape = RoundedCornerShape(12.dp)
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Icon(
                          Icons.Default.History,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                          text = sh.query,
                          style = MaterialTheme.typography.bodyMedium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.weight(1f)
                        )
                        Icon(
                          Icons.Default.Search,
                          contentDescription = "Search again",
                          tint = MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(18.dp)
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    if (showSyncConfirm) {
      AlertDialog(
        onDismissRequest = { showSyncConfirm = false },
        title = { Text("Sync Profile?") },
        text = {
          Text(
            "Librix performs a two-way sync of your Internet Archive favorites:\n" +
              "• Pulls remote Archive.org favorites into your offline Favorites.\n" +
              "• Pushes your local Favorites and items inside local Collections to your Archive.org favorites.\n\n" +
              "Note: Archive.org does not provide a public API for private named folders, so your folder names remain safely on-device and in Backup/Restore."
          )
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

@Composable
private fun ProfileInitialFallback(initial: Char) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.primary),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = initial.toString(),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onPrimary
    )
  }
}

@Composable
private fun ProfileCompactItemRow(
  title: String,
  subtitle: String,
  thumbnailUrl: String,
  mediaType: String,
  onClick: () -> Unit
) {
  Card(
    onClick = onClick,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(12.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      ArchiveThumbnail(
        url = thumbnailUrl,
        mediaType = mediaType,
        contentDescription = title,
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
      )
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotBlank()) {
          Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyProfileNote(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(vertical = 8.dp)
  )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BrowserSignInPane(
  onBack: () -> Unit,
  onSessionCaptured: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val sessionCaptured = remember { AtomicBoolean(false) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var rendererGeneration by remember { mutableIntStateOf(0) }
  var rendererError by remember { mutableStateOf<String?>(null) }

  fun clearWebViewSessionData(view: WebView?) {
    val cookieManager = CookieManager.getInstance()
    cookieManager.removeAllCookies(null)
    cookieManager.flush()
    view?.stopLoading()
    view?.clearCache(true)
    view?.clearHistory()
    view?.clearFormData()
  }

  fun captureOnceIfReady(cookies: String, view: WebView?) {
    if (!hasArchiveSessionCookies(cookies)) return
    if (sessionCaptured.compareAndSet(false, true)) {
      onSessionCaptured(cookies)
      clearWebViewSessionData(view)
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      clearWebViewSessionData(webViewRef)
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      TextButton(onClick = onBack) { Text("Cancel") }
      Text("Sign in at archive.org", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Button(onClick = {
        val cookies = CookieManager.getInstance().getCookie("https://archive.org").orEmpty()
        captureOnceIfReady(cookies, webViewRef)
      }) { Text("Complete") }
    }
    val currentError = rendererError
    if (currentError != null) {
      Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text(
            text = currentError,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          Button(
            onClick = {
              rendererError = null
              rendererGeneration += 1
            }
          ) {
            Text("Retry")
          }
        }
      }
    } else {
      key(rendererGeneration) {
        AndroidView(
          factory = { ctx ->
            WebView(ctx).apply {
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              settings.allowFileAccess = false
              settings.allowContentAccess = false
              settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                settings.safeBrowsingEnabled = true
              }
              val cookieManager = CookieManager.getInstance()
              cookieManager.setAcceptCookie(true)
              cookieManager.setAcceptThirdPartyCookies(this, false)
              webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                  view: WebView?,
                  request: WebResourceRequest?
                ): Boolean {
                  val url = request?.url?.toString().orEmpty()
                  return !FormatUtils.isAllowedArchiveDownloadUrl(url)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                  if (!url.isNullOrBlank() && !FormatUtils.isAllowedArchiveDownloadUrl(url)) return
                  val cookies = CookieManager.getInstance().getCookie("https://archive.org").orEmpty()
                  captureOnceIfReady(cookies, view)
                }

                override fun onRenderProcessGone(
                  view: WebView?,
                  detail: RenderProcessGoneDetail?
                ): Boolean {
                  if (webViewRef === view) {
                    webViewRef = null
                  }
                  safelyDestroyWebView(view)
                  rendererError = "The sign-in page stopped unexpectedly. Tap Retry to continue."
                  return true
                }
              }
              webViewRef = this
              loadUrl(ExternalLinksConfig.INTERNET_ARCHIVE_LOGIN)
            }
          },
          onRelease = { wv ->
            if (webViewRef === wv) {
              webViewRef = null
            }
            safelyDestroyWebView(wv)
          },
          modifier = Modifier.fillMaxSize()
        )
      }
    }
  }
}

private fun hasArchiveSessionCookies(cookieString: String): Boolean {
  val pairs = cookieString.split(";").map { it.trim() }
  val hasUser = pairs.any { it.startsWith("logged-in-user=") && it.substringAfter("logged-in-user=").isNotBlank() }
  val hasSig = pairs.any { it.startsWith("logged-in-sig=") && it.substringAfter("logged-in-sig=").isNotBlank() }
  return hasUser && hasSig
}
