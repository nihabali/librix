package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import com.example.ui.components.safelyDestroyWebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.domain.model.WaybackSnapshot
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.viewmodel.WaybackViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaybackScreen(
  viewModel: WaybackViewModel,
  onOpenArchivedUrl: (archivedUrl: String, title: String) -> Unit,
  bottomContentPadding: Dp = 108.dp,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var calendarMode by remember { mutableStateOf(false) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = { Text("Wayback Machine") },
        actions = {
          if (uiState.snapshots.isNotEmpty()) {
            IconButton(onClick = { calendarMode = !calendarMode }) {
              Icon(
                imageVector = if (calendarMode) Icons.Default.Timeline else Icons.Default.CalendarMonth,
                contentDescription = if (calendarMode) "Timeline view" else "Calendar view"
              )
            }
          }
        }
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        OutlinedTextField(
          value = uiState.urlInput,
          onValueChange = { viewModel.onUrlChange(it) },
          placeholder = { Text("Enter URL (e.g. archive.org)") },
          singleLine = true,
          isError = uiState.validationError != null,
          supportingText = uiState.validationError?.let { msg -> { Text(msg) } },
          leadingIcon = { Icon(Icons.Default.Public, contentDescription = null) },
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { viewModel.searchWayback() }),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("wayback_url_input")
        )
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = { viewModel.searchWayback() },
          modifier = Modifier.testTag("wayback_search_btn")
        ) {
          Icon(Icons.Default.Search, contentDescription = "Search Wayback")
        }
      }

      when {
        uiState.isLoading -> LoadingStateView("Querying Wayback Availability & CDX archive…")
        uiState.errorMessage != null && uiState.snapshots.isEmpty() && uiState.availability?.available != true -> {
          ErrorStateView(
            message = uiState.errorMessage.orEmpty(),
            onRetry = { viewModel.searchWayback() }
          )
        }
        !uiState.hasSearched -> {
          EmptyStateView(
            icon = Icons.Default.History,
            title = "Explore Web History",
            subtitle = "Search any website URL to inspect closest available Wayback captures, historical CDX snapshots by year, and open archived pages.",
            modifier = Modifier.padding(bottom = bottomContentPadding)
          )
        }
        uiState.availability?.available != true && uiState.snapshots.isEmpty() -> {
          EmptyStateView(
            icon = Icons.Default.Public,
            title = "No captures found",
            subtitle = "The Wayback Machine has no archived snapshots recorded for ${uiState.normalizedUrl ?: uiState.urlInput}.",
            modifier = Modifier.padding(bottom = bottomContentPadding)
          )
        }
        else -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            uiState.availability?.takeIf { it.available && it.archivedUrl != null }?.let { avail ->
              item {
                Card(
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                  shape = RoundedCornerShape(16.dp)
                ) {
                  Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                      text = "Closest Available Snapshot",
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                      text = avail.timestamp?.let { FormatUtils.formatWaybackTimestamp(it) }.orEmpty(),
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                      text = avail.originalUrl,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                      onClick = {
                        avail.archivedUrl?.let { url ->
                          onOpenArchivedUrl(url, avail.originalUrl)
                        }
                      }
                    ) {
                      Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Open Archived Website")
                    }
                  }
                }
              }
            }

            if (uiState.availableYears.isNotEmpty()) {
              item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    text = "Years (${uiState.snapshots.size} captures)",
                    style = MaterialTheme.typography.titleMedium
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                      items = uiState.availableYears,
                      key = { it },
                      contentType = { "year_chip" }
                    ) { yr ->
                      FilterChip(
                        selected = uiState.selectedYear == yr,
                        onClick = { viewModel.selectYear(yr) },
                        label = { Text(yr.toString()) }
                      )
                    }
                  }
                }
              }
            }

            if (calendarMode) {
              val byMonth = uiState.filteredSnapshots.groupBy { "${it.year}-${it.month.toString().padStart(2, '0')}" }
              byMonth.forEach { (monthKey, monthSnaps) ->
                item(key = "cal_$monthKey") {
                  Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(14.dp)
                  ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                      Text(
                        text = "$monthKey (${monthSnaps.size} captures)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                      )
                      Spacer(Modifier.height(8.dp))
                      monthSnaps.forEach { snap ->
                        SnapshotRow(
                          snapshot = snap,
                          onOpen = { onOpenArchivedUrl(snap.archivedUrl, snap.originalUrl) }
                        )
                      }
                    }
                  }
                }
              }
            } else {
              items(
                items = uiState.filteredSnapshots,
                key = { "${it.timestamp}_${it.digest}" },
                contentType = { "snapshot_card" }
              ) { snap ->
                Card(
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  SnapshotRow(
                    snapshot = snap,
                    onOpen = { onOpenArchivedUrl(snap.archivedUrl, snap.originalUrl) },
                    modifier = Modifier.padding(12.dp)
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

@Composable
private fun SnapshotRow(
  snapshot: WaybackSnapshot,
  onOpen: () -> Unit,
  modifier: Modifier = Modifier
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = FormatUtils.formatWaybackTimestamp(snapshot.timestamp),
        style = MaterialTheme.typography.titleSmall
      )
      Text(
        text = "${snapshot.mimeType} • HTTP ${snapshot.statusCode}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    OutlinedButton(onClick = onOpen) {
      Text("Open")
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaybackWebViewScreen(
  archivedUrl: String,
  title: String,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val initialUrl = remember(archivedUrl) { normalizeWaybackHttpsUrl(archivedUrl) }
  var isLoading by remember { mutableStateOf(initialUrl != null) }
  var currentUrl by remember { mutableStateOf(initialUrl ?: archivedUrl) }
  var errorMsg by remember {
    mutableStateOf(
      if (initialUrl == null) "Only HTTPS pages on web.archive.org can be opened here." else null
    )
  }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var rendererGeneration by remember { mutableIntStateOf(0) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(currentUrl, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close archived page")
          }
        },
        actions = {
          IconButton(onClick = {
            val active = webViewRef
            if (active != null) {
              errorMsg = null
              isLoading = true
              active.reload()
            } else if (initialUrl != null) {
              errorMsg = null
              isLoading = true
              rendererGeneration += 1
            }
          }) {
            Icon(Icons.Default.Refresh, contentDescription = "Reload")
          }
        }
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      if (isLoading) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
      errorMsg?.let { msg ->
        Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
          Text(
            text = msg,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(10.dp)
          )
        }
      }
      if (initialUrl != null) {
        key(rendererGeneration) {
          AndroidView(
            factory = { ctx ->
              WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                  settings.safeBrowsingEnabled = true
                }

                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(false)
                cookieManager.setAcceptThirdPartyCookies(this, false)

                webViewClient = object : WebViewClient() {
                  override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                  ): Boolean {
                    val targetUri = request?.url ?: return true
                    if (isAllowedWaybackUri(targetUri)) {
                      return false
                    }
                    val scheme = targetUri.scheme?.lowercase()
                    if (scheme == "http" || scheme == "https") {
                      runCatching {
                        ctx.startActivity(
                          Intent(Intent.ACTION_VIEW, targetUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                      }
                    }
                    return true
                  }

                  override fun onPageFinished(view: WebView?, url: String?) {
                    isLoading = false
                    if (!url.isNullOrBlank()) currentUrl = url
                  }

                  override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                  ) {
                    if (request?.isForMainFrame == true) {
                      isLoading = false
                      errorMsg = "Some archived resources could not be loaded from Wayback."
                    }
                  }

                  override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                  ): Boolean {
                    if (webViewRef === view) {
                      webViewRef = null
                    }
                    safelyDestroyWebView(view)
                    isLoading = false
                    errorMsg = "The page renderer stopped unexpectedly. Tap Reload to try again."
                    return true
                  }
                }

                cookieManager.removeAllCookies {
                  cookieManager.flush()
                  post {
                    if (webViewRef === this@apply) {
                      loadUrl(initialUrl)
                    }
                  }
                }
                webViewRef = this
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
}

private fun isAllowedWaybackUri(uri: Uri): Boolean {
  val scheme = uri.scheme?.lowercase() ?: return false
  if (scheme != "https") return false
  if (!uri.userInfo.isNullOrEmpty()) return false
  val port = uri.port
  if (port != -1 && port != 443) return false
  val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
  return host == "web.archive.org"
}

private fun normalizeWaybackHttpsUrl(raw: String): String? {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return null
  val parsed = Uri.parse(trimmed)
  val scheme = parsed.scheme?.lowercase() ?: return null
  val host = parsed.host?.lowercase()?.trimEnd('.') ?: return null
  if (host != "web.archive.org" || !parsed.userInfo.isNullOrEmpty()) return null
  val candidate = when (scheme) {
    "https" -> parsed
    "http" -> parsed.buildUpon().scheme("https").build()
    else -> return null
  }
  return if (isAllowedWaybackUri(candidate)) candidate.toString() else null
}
