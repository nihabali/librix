package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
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
            subtitle = "Search any website URL to inspect closest available Wayback captures, historical CDX snapshots by year, and open archived pages."
          )
        }
        uiState.availability?.available != true && uiState.snapshots.isEmpty() -> {
          EmptyStateView(
            icon = Icons.Default.Public,
            title = "No captures found",
            subtitle = "The Wayback Machine has no archived snapshots recorded for ${uiState.normalizedUrl ?: uiState.urlInput}."
          )
        }
        else -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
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
                        onOpenArchivedUrl(avail.archivedUrl!!, avail.originalUrl)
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
                    items(uiState.availableYears) { yr ->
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
              items(uiState.filteredSnapshots, key = { "${it.timestamp}_${it.digest}" }) { snap ->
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
  var isLoading by remember { mutableStateOf(true) }
  var currentUrl by remember { mutableStateOf(archivedUrl) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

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
          IconButton(onClick = { webViewRef?.reload() }) {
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
      AndroidView(
        factory = { ctx ->
          WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webViewClient = object : WebViewClient() {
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
            }
            loadUrl(archivedUrl)
            webViewRef = this
          }
        },
        modifier = Modifier.fillMaxSize()
      )
    }
  }
}
