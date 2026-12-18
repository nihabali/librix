package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppResult
import com.example.core.FormatUtils
import com.example.database.DownloadTaskEntity
import com.example.domain.model.ArchiveFile
import com.example.domain.model.DownloadState
import com.example.domain.model.ItemMetadata
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.mediaTypeDisplayLabel
import com.example.ui.viewmodel.ItemDetailsViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemDetailsScreen(
  viewModel: ItemDetailsViewModel,
  onBack: () -> Unit,
  onOpenPdf: (identifier: String, title: String, fileName: String, localPath: String?, thumb: String) -> Unit,
  onOpenEpub: (identifier: String, title: String, fileName: String, localPath: String?, thumb: String) -> Unit,
  onPlayAudio: (ItemMetadata, ArchiveFile, Map<String, File>) -> Unit,
  onWatchVideo: (ItemMetadata, ArchiveFile, List<ArchiveFile>, File?) -> Unit,
  onShare: (String, String) -> Unit,
  onOpenOnWeb: (String) -> Unit,
  onOpenDownloads: () -> Unit,
  modifier: Modifier = Modifier
) {
  val metaState by viewModel.metadataState.collectAsStateWithLifecycle()
  val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
  val collections by viewModel.collections.collectAsStateWithLifecycle()
  val downloadsMap by viewModel.itemDownloads.collectAsStateWithLifecycle()

  var showCollectionDialog by remember { mutableStateOf(false) }
  var showDownloadPicker by remember { mutableStateOf(false) }
  var showReadPicker by remember { mutableStateOf(false) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text("Item Details", maxLines = 1) },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("details_back_btn")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(onClick = { viewModel.toggleFavorite() }) {
            Icon(
              imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
              contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
              tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
          }
          IconButton(onClick = { showCollectionDialog = true }) {
            Icon(Icons.Default.CollectionsBookmark, contentDescription = "Add to Collection")
          }
        }
      )
    }
  ) { innerPadding ->
    when (val res = metaState) {
      is AppResult.Loading -> LoadingStateView(
        message = "Loading metadata from Internet Archive…",
        modifier = Modifier.padding(innerPadding)
      )
      is AppResult.Error -> ErrorStateView(
        message = res.message,
        onRetry = { viewModel.loadMetadata() },
        modifier = Modifier.padding(innerPadding)
      )
      is AppResult.Success -> {
        val meta = res.data
        val readableEpubs = meta.files.filter { it.isEpub }
        val readablePdfs = meta.files.filter { it.isPdf }
        val audioFiles = meta.files.filter { it.isAudio }
        val videoFiles = meta.files.filter { it.isVideo }
        val subtitleFiles = meta.files.filter { it.isSubtitle }
        val downloadableFiles = meta.files.filter { !it.isPrivate && it.sizeBytes >= 0 }

        val localFilesMap: Map<String, File> = downloadsMap.mapNotNull { (name, task) ->
          val f = File(task.localFilePath)
          if (task.state == DownloadState.COMPLETED.id && f.exists()) name to f else null
        }.toMap()

        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          // Header Card
          item {
            Row(modifier = Modifier.fillMaxWidth()) {
              ArchiveThumbnail(
                url = meta.thumbnailUrl,
                mediaType = meta.mediaType,
                contentDescription = meta.title,
                modifier = Modifier
                  .width(120.dp)
                  .height(164.dp)
                  .clip(RoundedCornerShape(14.dp))
              )
              Spacer(Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f)) {
                Surface(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = RoundedCornerShape(6.dp)
                ) {
                  Text(
                    text = mediaTypeDisplayLabel(meta.mediaType),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                  )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                  text = meta.title,
                  style = MaterialTheme.typography.titleLarge,
                  maxLines = 4,
                  overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = meta.creator,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (meta.publicationDate.isNotBlank()) {
                  Spacer(Modifier.height(4.dp))
                  Text(
                    text = "Published: ${meta.publicationDate}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                if (meta.downloads != null) {
                  Text(
                    text = "${meta.downloads} views",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
          }

          // Restricted / Dark Warning
          if (meta.isRestricted || meta.isDark) {
            item {
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                  )
                  Spacer(Modifier.width(10.dp))
                  Text(
                    text = if (meta.isDark) {
                      "This item is currently unavailable (dark) on Internet Archive."
                    } else {
                      "This item is borrow-restricted on Internet Archive. Open on Internet Archive to check borrowing availability."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                  )
                }
              }
            }
          }

          // Context-aware primary actions
          item {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              if (!meta.isRestricted && !meta.isDark) {
                if (readableEpubs.isNotEmpty() || readablePdfs.isNotEmpty()) {
                  Button(
                    onClick = {
                      val totalReadable = readableEpubs.size + readablePdfs.size
                      if (totalReadable == 1) {
                        val epub = readableEpubs.firstOrNull()
                        val pdf = readablePdfs.firstOrNull()
                        if (epub != null) {
                          onOpenEpub(meta.identifier, meta.title, epub.name, localFilesMap[epub.name]?.absolutePath, meta.thumbnailUrl)
                        } else if (pdf != null) {
                          onOpenPdf(meta.identifier, meta.title, pdf.name, localFilesMap[pdf.name]?.absolutePath, meta.thumbnailUrl)
                        }
                      } else {
                        showReadPicker = true
                      }
                    },
                    modifier = Modifier.testTag("details_read_btn")
                  ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Read")
                  }
                }

                if (audioFiles.isNotEmpty()) {
                  Button(
                    onClick = { onPlayAudio(meta, audioFiles.first(), localFilesMap) },
                    modifier = Modifier.testTag("details_play_audio_btn")
                  ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play Audio")
                  }
                }

                if (videoFiles.isNotEmpty()) {
                  Button(
                    onClick = {
                      val firstVideo = videoFiles.first()
                      onWatchVideo(meta, firstVideo, subtitleFiles, localFilesMap[firstVideo.name])
                    },
                    modifier = Modifier.testTag("details_watch_video_btn")
                  ) {
                    Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Watch")
                  }
                }

                if (downloadableFiles.isNotEmpty()) {
                  FilledTonalButton(
                    onClick = { showDownloadPicker = true },
                    modifier = Modifier.testTag("details_download_btn")
                  ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download")
                  }
                }
              }

              OutlinedButton(onClick = { showCollectionDialog = true }) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add to Collection")
              }

              OutlinedButton(onClick = { onShare(meta.title, FormatUtils.detailsUrlFor(meta.identifier)) }) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share")
              }

              OutlinedButton(onClick = { onOpenOnWeb(FormatUtils.detailsUrlFor(meta.identifier)) }) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Internet Archive")
              }
            }
          }

          // Description
          if (meta.description.isNotBlank()) {
            item {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Description", style = MaterialTheme.typography.titleMedium)
                Text(
                  text = meta.description,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface
                )
              }
            }
          }

          // Metadata Table
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              shape = RoundedCornerShape(14.dp)
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Text("Archival Metadata", style = MaterialTheme.typography.titleMedium)
                MetaRow("Identifier", meta.identifier)
                if (meta.publisher.isNotBlank()) MetaRow("Publisher", meta.publisher)
                if (meta.language.isNotBlank()) MetaRow("Language", meta.language)
                if (meta.collections.isNotEmpty()) MetaRow("Collections", meta.collections.joinToString(", "))
                if (meta.itemSizeBytes != null) MetaRow("Total Size", FormatUtils.formatBytes(meta.itemSizeBytes))
                meta.rights?.let { MetaRow("Rights", it) }
                meta.licenseUrl?.let { MetaRow("License", it) }
              }
            }
          }

          // Subjects
          if (meta.subjects.isNotEmpty()) {
            item {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Subjects", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  meta.subjects.take(20).forEach { subj ->
                    AssistChip(onClick = {}, label = { Text(subj) })
                  }
                }
              }
            }
          }

          // Available Files
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "Available Files (${meta.files.size})",
                style = MaterialTheme.typography.titleMedium
              )
              if (downloadsMap.isNotEmpty()) {
                TextButton(onClick = onOpenDownloads) { Text("Download Manager") }
              }
            }
          }

          if (meta.files.isEmpty()) {
            item {
              Text(
                text = "No publicly downloadable files listed for this item.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            items(meta.files, key = { it.name }) { file ->
              val dlTask = downloadsMap[file.name]
              FileRowCard(
                file = file,
                downloadTask = dlTask,
                isRestricted = meta.isRestricted || meta.isDark,
                onDownload = { viewModel.startDownload(file) },
                onOpenOrPlay = {
                  val localFile = localFilesMap[file.name]
                  when {
                    file.isEpub -> onOpenEpub(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
                    file.isPdf -> onOpenPdf(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
                    file.isAudio -> onPlayAudio(meta, file, localFilesMap)
                    file.isVideo -> onWatchVideo(meta, file, subtitleFiles, localFile)
                  }
                }
              )
            }
          }
        }

        // Read format picker dialog
        if (showReadPicker) {
          val readable = readableEpubs + readablePdfs
          AlertDialog(
            onDismissRequest = { showReadPicker = false },
            title = { Text("Choose Reading Format") },
            text = {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                readable.forEach { f ->
                  OutlinedButton(
                    onClick = {
                      showReadPicker = false
                      val local = localFilesMap[f.name]?.absolutePath
                      if (f.isEpub) {
                        onOpenEpub(meta.identifier, meta.title, f.name, local, meta.thumbnailUrl)
                      } else {
                        onOpenPdf(meta.identifier, meta.title, f.name, local, meta.thumbnailUrl)
                      }
                    },
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = "${f.format} — ${f.name.substringAfterLast('/')} (${FormatUtils.formatBytes(f.sizeBytes)})",
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            },
            confirmButton = {
              TextButton(onClick = { showReadPicker = false }) { Text("Cancel") }
            }
          )
        }

        // Download format picker dialog
        if (showDownloadPicker) {
          AlertDialog(
            onDismissRequest = { showDownloadPicker = false },
            title = { Text("Download Format") },
            text = {
              LazyColumn(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                items(downloadableFiles, key = { it.name }) { f ->
                  OutlinedButton(
                    onClick = {
                      showDownloadPicker = false
                      viewModel.startDownload(f)
                    },
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                      Text(
                        text = f.name.substringAfterLast('/'),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = "${f.format} • ${FormatUtils.formatBytes(f.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                  }
                }
              }
            },
            confirmButton = {
              TextButton(onClick = { showDownloadPicker = false }) { Text("Close") }
            }
          )
        }
      }
    }

    if (showCollectionDialog) {
      AddToCollectionDialog(
        collections = collections,
        onDismiss = { showCollectionDialog = false },
        onSelectCollection = { id ->
          viewModel.addToCollection(id)
          showCollectionDialog = false
        },
        onCreateNew = { name, desc ->
          viewModel.createCollectionAndAdd(name, desc)
          showCollectionDialog = false
        }
      )
    }
  }
}

@Composable
private fun MetaRow(label: String, value: String) {
  Column {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(100.dp)
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.weight(1f)
      )
    }
    Spacer(Modifier.height(4.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  }
}

@Composable
private fun FileRowCard(
  file: ArchiveFile,
  downloadTask: DownloadTaskEntity?,
  isRestricted: Boolean,
  onDownload: () -> Unit,
  onOpenOrPlay: () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(12.dp)
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = file.title ?: file.name.substringAfterLast('/'),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = buildString {
              append(file.format)
              if (file.sizeBytes > 0) append(" • ${FormatUtils.formatBytes(file.sizeBytes)}")
              file.lengthSeconds?.let { append(" • ${FormatUtils.formatDurationMs((it * 1000).toLong())}") }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        if (!isRestricted) {
          if (file.isStreamableOrReadable) {
            IconButton(onClick = onOpenOrPlay) {
              Icon(
                imageVector = if (file.isPdf || file.isEpub) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow,
                contentDescription = "Open ${file.name}"
              )
            }
          }
          if (downloadTask?.state == DownloadState.COMPLETED.id) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = "Downloaded",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 12.dp)
            )
          } else {
            IconButton(onClick = onDownload) {
              Icon(Icons.Default.Download, contentDescription = "Download ${file.name}")
            }
          }
        }
      }
      if (downloadTask != null && downloadTask.state == DownloadState.DOWNLOADING.id && downloadTask.totalBytes > 0) {
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
          progress = { (downloadTask.downloadedBytes.toFloat() / downloadTask.totalBytes.toFloat()).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }
}

@Composable
private fun AddToCollectionDialog(
  collections: List<com.example.domain.model.CollectionSummary>,
  onDismiss: () -> Unit,
  onSelectCollection: (Long) -> Unit,
  onCreateNew: (String, String) -> Unit
) {
  var newName by remember { mutableStateOf("") }
  var newDesc by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add to Local Collection") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (collections.isNotEmpty()) {
          Text("Existing Collections", style = MaterialTheme.typography.labelLarge)
          collections.forEach { col ->
            OutlinedButton(
              onClick = { onSelectCollection(col.id) },
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("${col.name} (${col.itemCount})", fontWeight = FontWeight.Medium)
            }
          }
          HorizontalDivider()
        }
        Text("Or Create New Collection", style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
          value = newName,
          onValueChange = { newName = it },
          label = { Text("Collection Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = newDesc,
          onValueChange = { newDesc = it },
          label = { Text("Description (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { if (newName.isNotBlank()) onCreateNew(newName, newDesc) },
        enabled = newName.isNotBlank()
      ) { Text("Create & Add") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}
