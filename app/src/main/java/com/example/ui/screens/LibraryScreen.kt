package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import android.widget.Toast
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.platform.LocalContext
import com.example.database.CollectionFileEntity
import com.example.domain.model.ArchiveFile
import com.example.domain.model.DownloadState
import java.io.File
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.database.DownloadTaskEntity
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.EmptyStateView
import com.example.ui.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  viewModel: LibraryViewModel,
  isSignedIn: Boolean = false,
  onOpenItem: (String) -> Unit,
  onOpenCollection: (Long) -> Unit,
  onOpenDownloads: () -> Unit,
  onOpenUpload: () -> Unit,
  onOpenAccount: () -> Unit = {},
  onOpenSettings: () -> Unit,
  onOpenDownloadedTask: (DownloadTaskEntity) -> Unit,
  onResumeReading: (identifier: String, title: String, fileName: String, format: String, thumb: String) -> Unit,
  bottomContentPadding: Dp = 108.dp,
  fabBottomPadding: Dp = 92.dp,
  modifier: Modifier = Modifier
) {
  val collections by viewModel.collections.collectAsStateWithLifecycle()
  val favorites by viewModel.favorites.collectAsStateWithLifecycle()
  val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
  val readingHistory by viewModel.readingProgress.collectAsStateWithLifecycle()
  val listeningHistory by viewModel.listeningProgress.collectAsStateWithLifecycle()
  val recentlyViewed by viewModel.recentlyViewed.collectAsStateWithLifecycle()
  val completedDownloads by viewModel.completedDownloads.collectAsStateWithLifecycle()
  val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(0) }
  var showCreateCollection by remember { mutableStateOf(false) }
  var showSignInPrompt by remember { mutableStateOf(false) }

  val tabs = listOf("Collections", "Downloads", "Favorites", "Bookmarks", "History")

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = { Text("Personal Library", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        actions = {
          IconButton(onClick = onOpenDownloads, modifier = Modifier.testTag("lib_downloads_btn")) {
            Icon(Icons.Default.Download, contentDescription = "Download Manager")
          }
          IconButton(
            onClick = {
              if (isSignedIn) onOpenUpload() else showSignInPrompt = true
            },
            modifier = Modifier.testTag("lib_upload_btn")
          ) {
            Icon(
              imageVector = Icons.Default.CloudUpload,
              contentDescription = "Upload to Archive.org",
              tint = if (isSignedIn) {
                MaterialTheme.colorScheme.onSurface
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              }
            )
          }
          IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("lib_settings_btn")) {
            Icon(Icons.Default.Settings, contentDescription = "Settings")
          }
        }
      )
    },
    floatingActionButton = {
      if (selectedTab == 0) {
        FloatingActionButton(
          onClick = { showCreateCollection = true },
          elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
          modifier = Modifier
            .padding(bottom = fabBottomPadding)
            .testTag("create_collection_fab")
        ) {
          Icon(Icons.Default.Add, contentDescription = "Create Collection")
        }
      }
    }
  ) { innerPadding ->
    if (showSignInPrompt) {
      AlertDialog(
        onDismissRequest = { showSignInPrompt = false },
        icon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
        title = { Text("Sign in required") },
        text = { Text("Sign in to upload files to Internet Archive.") },
        confirmButton = {
          Button(
            onClick = {
              showSignInPrompt = false
              onOpenAccount()
            },
            modifier = Modifier.testTag("lib_upload_signin_btn")
          ) {
            Text("Sign In")
          }
        },
        dismissButton = {
          TextButton(onClick = { showSignInPrompt = false }) {
            Text("Cancel")
          }
        }
      )
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      PrimaryScrollableTabRow(selectedTabIndex = selectedTab) {
        tabs.forEachIndexed { idx, title ->
          Tab(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            text = { Text(title, maxLines = 1, softWrap = false) }
          )
        }
      }

      when (selectedTab) {
        0 -> {
          if (collections.isEmpty()) {
            EmptyStateView(
              icon = Icons.Default.CollectionsBookmark,
              title = "No local collections yet",
              subtitle = "Create personal shelves like My Books, Research, or Music.",
              actionLabel = "Create Collection",
              onAction = { showCreateCollection = true },
              modifier = Modifier.padding(bottom = bottomContentPadding)
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              items(collections, key = { it.id }, contentType = { "collection_card" }) { col ->
                Card(
                  onClick = { onOpenCollection(col.id) },
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    ArchiveThumbnail(
                      url = col.coverUrl.orEmpty(),
                      mediaType = "collection",
                      contentDescription = col.name,
                      modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(col.name, style = MaterialTheme.typography.titleMedium)
                      if (col.description.isNotBlank()) {
                        Text(
                          col.description,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                      }
                      Text(
                        "${col.itemCount} items",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                      )
                    }
                    IconButton(onClick = { viewModel.deleteCollection(col.id) }) {
                      Icon(Icons.Default.DeleteOutline, contentDescription = "Delete collection")
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          var selectedDlCategory by remember { mutableStateOf(com.example.domain.model.DownloadCategory.ALL) }
          val filteredDl = remember(completedDownloads, selectedDlCategory) {
            if (selectedDlCategory == com.example.domain.model.DownloadCategory.ALL) completedDownloads
            else completedDownloads.filter {
              com.example.domain.model.DownloadCategory.classify(it.fileName, it.format) == selectedDlCategory
            }
          }
          LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            item {
              Card(
                onClick = onOpenDownloads,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(14.dp)
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Download Queue & Manager", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      "${activeDownloads.size} active • ${completedDownloads.size} offline files",
                      style = MaterialTheme.typography.bodySmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  Icon(Icons.Default.Download, contentDescription = null)
                }
              }
            }
            if (completedDownloads.isNotEmpty()) {
              item {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(
                    items = com.example.domain.model.DownloadCategory.entries,
                    key = { it.name },
                    contentType = { "category_chip" }
                  ) { cat ->
                    val count = if (cat == com.example.domain.model.DownloadCategory.ALL) completedDownloads.size
                    else completedDownloads.count { com.example.domain.model.DownloadCategory.classify(it.fileName, it.format) == cat }
                    if (cat == com.example.domain.model.DownloadCategory.ALL || count > 0) {
                      androidx.compose.material3.FilterChip(
                        selected = selectedDlCategory == cat,
                        onClick = { selectedDlCategory = cat },
                        label = { Text("${cat.label} ($count)", maxLines = 1, softWrap = false) }
                      )
                    }
                  }
                }
              }
            }
            if (filteredDl.isEmpty()) {
              item {
                EmptyStateView(
                  icon = Icons.Default.Download,
                  title = "No offline files yet",
                  subtitle = "Downloaded books, images, videos, audio, ZIP archives, and APKs appear organized here."
                )
              }
            } else {
              items(filteredDl, key = { it.id }, contentType = { "download_task_card" }) { task ->
                DownloadTaskCard(
                  task = task,
                  onPause = {},
                  onResume = {},
                  onRetry = {},
                  onCancel = {},
                  onDelete = { viewModel.deleteDownload(task.id) },
                  onOpen = { onOpenDownloadedTask(task) },
                  onOpenExternal = { viewModel.openDownloadExternally(task) },
                  onShareFile = { viewModel.shareDownloadFile(task) }
                )
              }
            }
          }
        }

        2 -> {
          if (favorites.isEmpty()) {
            EmptyStateView(
              icon = Icons.Default.Favorite,
              title = "No favorites saved",
              subtitle = "Tap the heart button on any Internet Archive item to save it locally.",
              modifier = Modifier.padding(bottom = bottomContentPadding)
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              items(favorites, key = { it.identifier }, contentType = { "favorite_card" }) { fav ->
                Card(
                  onClick = { onOpenItem(fav.identifier) },
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    ArchiveThumbnail(
                      url = fav.thumbnailUrl,
                      mediaType = fav.mediaType,
                      contentDescription = fav.title,
                      modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(fav.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                      Text(fav.creator, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { viewModel.removeFavorite(fav.identifier) }) {
                      Icon(Icons.Default.DeleteOutline, contentDescription = "Remove favorite")
                    }
                  }
                }
              }
            }
          }
        }

        3 -> {
          if (bookmarks.isEmpty()) {
            EmptyStateView(
              icon = Icons.Default.Bookmark,
              title = "No bookmarks yet",
              subtitle = "Bookmark pages or chapters while reading PDF or EPUB books.",
              modifier = Modifier.padding(bottom = bottomContentPadding)
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              items(bookmarks, key = { it.id }, contentType = { "bookmark_card" }) { bm ->
                Card(
                  onClick = {
                    val fmt = if (bm.fileName.endsWith(".epub", true)) "EPUB" else "PDF"
                    onResumeReading(bm.identifier, bm.itemTitle, bm.fileName, fmt, FormatUtils.thumbnailUrlFor(bm.identifier))
                  },
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(bm.itemTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text(bm.positionLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                      if (bm.note.isNotBlank()) Text(bm.note, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                      Icon(Icons.Default.DeleteOutline, contentDescription = "Delete bookmark")
                    }
                  }
                }
              }
            }
          }
        }

        4 -> {
          LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            if (readingHistory.isNotEmpty()) {
              item { Text("Reading Progress", style = MaterialTheme.typography.titleMedium) }
              items(readingHistory, key = { "read_${it.identifier}_${it.fileName}" }, contentType = { "reading_progress_card" }) { r ->
                Card(
                  onClick = { onResumeReading(r.identifier, r.itemTitle, r.fileName, r.format, r.thumbnailUrl) },
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(r.itemTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                      Text(
                        "${r.format} • ${(r.progressPercent * 100).toInt()}% (${r.currentPageOrChapter + 1}/${r.totalPagesOrChapters})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                      )
                    }
                  }
                }
              }
            }

            if (listeningHistory.isNotEmpty()) {
              item { Text("Listening & Watching History", style = MaterialTheme.typography.titleMedium) }
              items(listeningHistory, key = { "listen_${it.identifier}_${it.fileName}" }, contentType = { "listening_progress_card" }) { l ->
                Card(
                  onClick = { onOpenItem(l.identifier) },
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(l.itemTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                      Text(
                        "${l.mediaKind.uppercase()} • ${FormatUtils.formatDurationMs(l.positionMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                  }
                }
              }
            }

            if (recentlyViewed.isNotEmpty()) {
              item {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Recently Viewed", style = MaterialTheme.typography.titleMedium)
                  TextButton(onClick = { viewModel.clearViewedHistory() }) { Text("Clear") }
                }
              }
              items(recentlyViewed, key = { "view_${it.identifier}" }, contentType = { "viewed_row" }) { v ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenItem(v.identifier) }
                    .padding(vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  ArchiveThumbnail(
                    url = v.thumbnailUrl,
                    mediaType = v.mediaType,
                    contentDescription = v.title,
                    modifier = Modifier
                      .size(48.dp)
                      .clip(RoundedCornerShape(8.dp))
                  )
                  Spacer(Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(v.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(v.creator, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
              }
            }

            if (readingHistory.isEmpty() && listeningHistory.isEmpty() && recentlyViewed.isEmpty()) {
              item {
                EmptyStateView(
                  icon = Icons.Default.History,
                  title = "No history yet",
                  subtitle = "Items you open, read, or play appear here."
                )
              }
            }
          }
        }
      }
    }

    if (showCreateCollection) {
      var name by remember { mutableStateOf("") }
      var desc by remember { mutableStateOf("") }
      AlertDialog(
        onDismissRequest = { showCreateCollection = false },
        title = { Text("New Local Collection") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
          }
        },
        confirmButton = {
          Button(
            onClick = {
              viewModel.createCollection(name, desc)
              showCreateCollection = false
            },
            enabled = name.isNotBlank()
          ) { Text("Create") }
        },
        dismissButton = {
          TextButton(onClick = { showCreateCollection = false }) { Text("Cancel") }
        }
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionDetailScreen(
  collectionId: Long,
  viewModel: LibraryViewModel,
  onBack: () -> Unit,
  onOpenItem: (String) -> Unit,
  onOpenSavedFile: ((CollectionFileEntity, File?) -> Unit)? = null,
  onShareFile: ((String, String) -> Unit)? = null,
  bottomContentPadding: Dp = 16.dp,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val collection by viewModel.observeCollection(collectionId).collectAsStateWithLifecycle(initialValue = null)
  val items by viewModel.observeCollectionItems(collectionId).collectAsStateWithLifecycle(initialValue = emptyList())
  val savedFiles by viewModel.observeCollectionFiles(collectionId).collectAsStateWithLifecycle(initialValue = emptyList())
  val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
  var showEditDialog by remember { mutableStateOf(false) }
  var selectedFileForInfo by remember { mutableStateOf<CollectionFileEntity?>(null) }
  var selectedFileForMenu by remember { mutableStateOf<CollectionFileEntity?>(null) }

  val downloadsByKey = remember(allDownloads) {
    allDownloads.associateBy { "${it.identifier}|${it.fileName}" }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text(collection?.name ?: "Collection") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          collection?.let {
            IconButton(onClick = { showEditDialog = true }) {
              Icon(Icons.Default.Edit, contentDescription = "Edit collection")
            }
          }
        }
      )
    }
  ) { innerPadding ->
    if (items.isEmpty() && savedFiles.isEmpty()) {
      EmptyStateView(
        icon = Icons.Default.CollectionsBookmark,
        title = "Collection is empty",
        subtitle = "Open any item or tap the 3-dot menu on a file to save it here.",
        modifier = Modifier
          .padding(innerPadding)
          .padding(bottom = bottomContentPadding)
      )
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        collection?.description?.takeIf { it.isNotBlank() }?.let { desc ->
          item {
            Text(
              text = desc,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        if (savedFiles.isNotEmpty()) {
          item(key = "col_saved_files_header") {
            Text(
              text = "Saved Files (${savedFiles.size})",
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.padding(top = 4.dp)
            )
          }
          items(
            items = savedFiles,
            key = { "file_${it.identifier}|${it.fileName}" },
            contentType = { "collection_file_card" }
          ) { savedFile ->
            val archiveFile = remember(savedFile) {
              ArchiveFile(
                name = savedFile.fileName,
                format = savedFile.format,
                sizeBytes = savedFile.sizeBytes,
                source = "collection",
                title = savedFile.displayTitle,
                track = null,
                lengthSeconds = savedFile.lengthSeconds,
                md5 = null
              )
            }
            val dlTask = downloadsByKey["${savedFile.identifier}|${savedFile.fileName}"]
            val localFile = dlTask
              ?.takeIf { it.state == DownloadState.COMPLETED.id }
              ?.let { File(it.localFilePath) }
              ?.takeIf { it.exists() }
            Card(
              onClick = {
                if (onOpenSavedFile != null && archiveFile.isStreamableOrReadable) {
                  onOpenSavedFile(savedFile, localFile)
                } else {
                  onOpenItem(savedFile.identifier)
                }
              },
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              shape = RoundedCornerShape(12.dp)
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                ArchiveFileThumbnail(
                  identifier = savedFile.identifier,
                  file = archiveFile,
                  itemThumbnailUrl = savedFile.thumbnailUrl,
                  localFile = localFile
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = savedFile.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = buildString {
                      append(savedFile.format)
                      if (savedFile.sizeBytes > 0) append(" • ${FormatUtils.formatBytes(savedFile.sizeBytes)}")
                      append(" • ${savedFile.itemTitle}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                IconButton(onClick = { selectedFileForMenu = savedFile }) {
                  Icon(Icons.Default.MoreVert, contentDescription = "More options for ${savedFile.displayTitle}")
                }
              }
            }
          }
        }
        if (items.isNotEmpty()) {
          if (savedFiles.isNotEmpty()) {
            item(key = "col_saved_items_header") {
              Text(
                text = "Saved Items (${items.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
              )
            }
          }
          items(
            count = items.size,
            key = { items[it].identifier },
            contentType = { "collection_item_card" }
          ) { index ->
            val item = items[index]
            Card(
              onClick = { onOpenItem(item.identifier) },
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              shape = RoundedCornerShape(12.dp)
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                ArchiveThumbnail(
                  url = item.thumbnailUrl,
                  mediaType = item.mediaType,
                  contentDescription = item.title,
                  modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                  Text(item.creator, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (index > 0) {
                  IconButton(onClick = {
                    val reordered = items.map { it.identifier }.toMutableList()
                    val moved = reordered.removeAt(index)
                    reordered.add(index - 1, moved)
                    viewModel.reorderCollectionItems(collectionId, reordered)
                  }) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                  }
                }
                if (index < items.lastIndex) {
                  IconButton(onClick = {
                    val reordered = items.map { it.identifier }.toMutableList()
                    val moved = reordered.removeAt(index)
                    reordered.add(index + 1, moved)
                    viewModel.reorderCollectionItems(collectionId, reordered)
                  }) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                  }
                }
                IconButton(onClick = { viewModel.removeFromCollection(collectionId, item.identifier) }) {
                  Icon(Icons.Default.DeleteOutline, contentDescription = "Remove from collection")
                }
              }
            }
          }
        }
      }
    }

    selectedFileForMenu?.let { savedFile ->
      val archiveFile = ArchiveFile(
        name = savedFile.fileName,
        format = savedFile.format,
        sizeBytes = savedFile.sizeBytes,
        source = "collection",
        title = savedFile.displayTitle,
        track = null,
        lengthSeconds = savedFile.lengthSeconds,
        md5 = null
      )
      val dlTask = downloadsByKey["${savedFile.identifier}|${savedFile.fileName}"]
      val localFile = dlTask
        ?.takeIf { it.state == DownloadState.COMPLETED.id }
        ?.let { File(it.localFilePath) }
        ?.takeIf { it.exists() }
      AlertDialog(
        onDismissRequest = { selectedFileForMenu = null },
        title = {
          Text(
            text = savedFile.displayTitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (onOpenSavedFile != null && archiveFile.isStreamableOrReadable) {
              TextButton(
                onClick = {
                  selectedFileForMenu = null
                  onOpenSavedFile(savedFile, localFile)
                },
                modifier = Modifier.fillMaxWidth()
              ) { Text("Open / Play file", modifier = Modifier.fillMaxWidth()) }
            }
            TextButton(
              onClick = {
                selectedFileForMenu = null
                onOpenItem(savedFile.identifier)
              },
              modifier = Modifier.fillMaxWidth()
            ) { Text("Open parent item", modifier = Modifier.fillMaxWidth()) }
            TextButton(
              onClick = {
                selectedFileForMenu = null
                selectedFileForInfo = savedFile
              },
              modifier = Modifier.fillMaxWidth()
            ) { Text("File info", modifier = Modifier.fillMaxWidth()) }
            TextButton(
              onClick = {
                selectedFileForMenu = null
                val url = FormatUtils.downloadUrlFor(savedFile.identifier, savedFile.fileName)
                if (onShareFile != null) onShareFile(savedFile.displayTitle, url)
                else copyTextWithFeedback(context, "File link", url, "Direct link copied")
              },
              modifier = Modifier.fillMaxWidth()
            ) { Text("Share file link", modifier = Modifier.fillMaxWidth()) }
            TextButton(
              onClick = {
                selectedFileForMenu = null
                openArchiveFileExternally(context, savedFile.identifier, archiveFile, localFile).onFailure {
                  Toast.makeText(context, "No compatible app found to open this file.", Toast.LENGTH_SHORT).show()
                }
              },
              modifier = Modifier.fillMaxWidth()
            ) { Text("Open in another app", modifier = Modifier.fillMaxWidth()) }
            TextButton(
              onClick = {
                selectedFileForMenu = null
                viewModel.removeFileFromCollection(collectionId, savedFile.identifier, savedFile.fileName)
              },
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                "Remove from collection",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
        },
        confirmButton = {
          TextButton(onClick = { selectedFileForMenu = null }) { Text("Close") }
        }
      )
    }

    selectedFileForInfo?.let { savedFile ->
      val archiveFile = ArchiveFile(
        name = savedFile.fileName,
        format = savedFile.format,
        sizeBytes = savedFile.sizeBytes,
        source = "Internet Archive",
        title = savedFile.displayTitle,
        track = null,
        lengthSeconds = savedFile.lengthSeconds,
        md5 = null
      )
      val dlTask = downloadsByKey["${savedFile.identifier}|${savedFile.fileName}"]
      val isDownloaded = dlTask?.state == DownloadState.COMPLETED.id
      val url = FormatUtils.downloadUrlFor(savedFile.identifier, savedFile.fileName)
      FileInfoDialog(
        identifier = savedFile.identifier,
        file = archiveFile,
        isDownloaded = isDownloaded,
        openedAtMs = null,
        onCopyLink = { copyTextWithFeedback(context, "File link", url, "Direct link copied") },
        onShareLink = {
          if (onShareFile != null) onShareFile(savedFile.displayTitle, url)
          else copyTextWithFeedback(context, "File link", url, "Direct link copied")
        },
        onDismiss = { selectedFileForInfo = null }
      )
    }

    val current = collection
    if (showEditDialog && current != null) {
      var name by remember(current) { mutableStateOf(current.name) }
      var desc by remember(current) { mutableStateOf(current.description) }
      AlertDialog(
        onDismissRequest = { showEditDialog = false },
        title = { Text("Rename & Edit Collection") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
          }
        },
        confirmButton = {
          Button(
            onClick = {
              viewModel.renameCollection(current, name, desc)
              showEditDialog = false
            },
            enabled = name.isNotBlank()
          ) { Text("Save") }
        },
        dismissButton = {
          TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
        }
      )
    }
  }
}
