package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppResult
import com.example.core.FormatUtils
import com.example.database.DownloadTaskEntity
import com.example.domain.model.ArchiveFile
import com.example.domain.model.ArchiveReview
import com.example.domain.model.DownloadState
import com.example.domain.model.ItemMetadata
import com.example.download.DownloadLiveStats
import com.example.download.DownloadRuntimeRegistry
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ImagePreviewDialog
import com.example.ui.components.ItemDetailsLoadingSkeleton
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
  val isSignedIn by viewModel.isSignedIn.collectAsStateWithLifecycle()
  val downloadsMap by viewModel.itemDownloads.collectAsStateWithLifecycle()
  val liveStatsMap by DownloadRuntimeRegistry.stats.collectAsStateWithLifecycle()

  var showCollectionDialog by remember { mutableStateOf(false) }
  var showDownloadPicker by remember { mutableStateOf(false) }
  var showReadPicker by remember { mutableStateOf(false) }
  var previewImageFile by remember { mutableStateOf<ArchiveFile?>(null) }
  var filesExpanded by remember { mutableStateOf(false) }
  var reviewsExpanded by remember { mutableStateOf(false) }
  var fileQuery by remember { mutableStateOf("") }
  var pendingDownloadFile by remember { mutableStateOf<ArchiveFile?>(null) }

  val context = LocalContext.current
  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) {
    pendingDownloadFile?.let { file ->
      viewModel.startDownload(file)
    }
    pendingDownloadFile = null
  }

  fun startDownloadWithPermission(file: ArchiveFile) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        pendingDownloadFile = file
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        return
      }
    }
    viewModel.startDownload(file)
  }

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
      is AppResult.Loading -> ItemDetailsLoadingSkeleton(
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
        val hasPrivateFiles = meta.files.any { it.isPrivate }
        val isCdlLendingBook = meta.isRestricted && meta.collections.any {
          it.equals("inlibrary", ignoreCase = true) || it.equals("printdisabled", ignoreCase = true)
        }
        val canAccessRestricted = !meta.isDark && (!meta.isRestricted || isSignedIn)
        val downloadableFiles = meta.files.filter { (!it.isPrivate || isSignedIn) && it.sizeBytes >= 0 }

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
              }
            }
          }

          // Stats Strip (Views, Favorites, Rating, Reviews)
          if (meta.downloads != null || meta.favoritesCount != null || meta.avgRating != null || meta.reviewCount > 0) {
            item {
              ItemStatsStripCard(
                views = meta.downloads,
                favorites = meta.favoritesCount,
                avgRating = meta.avgRating,
                reviewCount = meta.reviewCount
              )
            }
          }

          // Restricted / CDL / Account-gated / Dark Notice
          if (meta.isDark || meta.isRestricted || hasPrivateFiles) {
            item {
              val containerColor = if (meta.isDark) {
                MaterialTheme.colorScheme.errorContainer
              } else {
                MaterialTheme.colorScheme.secondaryContainer
              }
              val contentColor = if (meta.isDark) {
                MaterialTheme.colorScheme.onErrorContainer
              } else {
                MaterialTheme.colorScheme.onSecondaryContainer
              }
              Card(
                colors = CardDefaults.cardColors(containerColor = containerColor)
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = contentColor
                  )
                  Spacer(Modifier.width(10.dp))
                  Text(
                    text = when {
                      meta.isDark ->
                        "This item is currently unavailable (dark) on Internet Archive."
                      isCdlLendingBook ->
                        "Borrowable lending book (CDL): DRM-protected copies can be borrowed on archive.org in your browser. Any non-DRM login-gated files can be streamed or downloaded once signed in."
                      isSignedIn ->
                        "Account-gated files detected. Librix will attach your Internet Archive session when streaming or downloading."
                      else ->
                        "Some files require an Internet Archive account. Sign in to stream or download login-gated files, or open on archive.org in your browser."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor
                  )
                }
              }
            }
          }

          // Compact, balanced primary + secondary actions
          item {
            val hasPrimaryMedia = canAccessRestricted &&
              (readableEpubs.isNotEmpty() || readablePdfs.isNotEmpty() || audioFiles.isNotEmpty() || videoFiles.isNotEmpty())
            val hasDownload = canAccessRestricted && downloadableFiles.isNotEmpty()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              if (hasPrimaryMedia || hasDownload) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  if (canAccessRestricted) {
                    val primaryWeight = if (hasDownload) 1f else 1f
                    when {
                      readableEpubs.isNotEmpty() || readablePdfs.isNotEmpty() -> {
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
                          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                          modifier = Modifier.weight(primaryWeight).testTag("details_read_btn")
                        ) {
                          Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                          Spacer(Modifier.width(6.dp))
                          Text("Read", maxLines = 1)
                        }
                      }
                      videoFiles.isNotEmpty() -> {
                        Button(
                          onClick = {
                            val firstVideo = videoFiles.first()
                            onWatchVideo(meta, firstVideo, subtitleFiles, localFilesMap[firstVideo.name])
                          },
                          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                          modifier = Modifier.weight(primaryWeight).testTag("details_watch_video_btn")
                        ) {
                          Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                          Spacer(Modifier.width(6.dp))
                          Text("Watch", maxLines = 1)
                        }
                      }
                      audioFiles.isNotEmpty() -> {
                        Button(
                          onClick = { onPlayAudio(meta, audioFiles.first(), localFilesMap) },
                          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                          modifier = Modifier.weight(primaryWeight).testTag("details_play_audio_btn")
                        ) {
                          Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                          Spacer(Modifier.width(6.dp))
                          Text("Play", maxLines = 1)
                        }
                      }
                    }

                    if (hasDownload) {
                      FilledTonalButton(
                        onClick = { showDownloadPicker = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.weight(if (hasPrimaryMedia) 0.9f else 1f).testTag("details_download_btn")
                      ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download", maxLines = 1)
                      }
                    }
                  }
                }

                // If item contains secondary playable media alongside the primary one (e.g., book + audio)
                val showExtraAudio = (readableEpubs.isNotEmpty() || readablePdfs.isNotEmpty() || videoFiles.isNotEmpty()) && audioFiles.isNotEmpty()
                val showExtraVideo = (readableEpubs.isNotEmpty() || readablePdfs.isNotEmpty()) && videoFiles.isNotEmpty()
                if (canAccessRestricted && (showExtraAudio || showExtraVideo)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    if (showExtraAudio) {
                      FilledTonalButton(
                        onClick = { onPlayAudio(meta, audioFiles.first(), localFilesMap) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("details_play_audio_btn")
                      ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play Audio", maxLines = 1)
                      }
                    }
                    if (showExtraVideo) {
                      FilledTonalButton(
                        onClick = {
                          val firstVideo = videoFiles.first()
                          onWatchVideo(meta, firstVideo, subtitleFiles, localFilesMap[firstVideo.name])
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("details_watch_video_btn")
                      ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Watch Video", maxLines = 1)
                      }
                    }
                  }
                }
              }

              // Compact utility action strip
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = { showCollectionDialog = true },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  Icon(Icons.Default.BookmarkAdd, contentDescription = "Add to collection", modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Collect", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = { onShare(meta.title, FormatUtils.detailsUrlFor(meta.identifier)) },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  Icon(Icons.Default.Share, contentDescription = "Share item", modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Share", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = { onOpenOnWeb(FormatUtils.detailsUrlFor(meta.identifier)) },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  Icon(Icons.Default.OpenInBrowser, contentDescription = "Open on Internet Archive", modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Web", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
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

          // Community Reviews & Comments
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.ChatBubbleOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp)
                )
                Text(
                  text = "Reviews & Comments (${maxOf(meta.reviewCount, meta.reviews.size)})",
                  style = MaterialTheme.typography.titleMedium
                )
              }
              if (meta.avgRating != null && meta.avgRating > 0f) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Average rating",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = String.format(java.util.Locale.US, "%.1f / 5", meta.avgRating),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                  )
                }
              }
            }
          }

          if (meta.reviews.isEmpty()) {
            item {
              Text(
                text = "No community reviews yet on Internet Archive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            val visibleReviews = if (reviewsExpanded) meta.reviews else meta.reviews.take(5)
            itemsIndexed(
              items = visibleReviews,
              key = { idx, r -> "rev_${idx}_${r.reviewer}_${r.date}" },
              contentType = { _, _ -> "review_card" }
            ) { _, review ->
              ReviewCard(review = review)
            }
            if (meta.reviews.size > 5) {
              item {
                OutlinedButton(
                  onClick = { reviewsExpanded = !reviewsExpanded },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("details_toggle_reviews_btn")
                ) {
                  Icon(
                    imageVector = if (reviewsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(
                    if (reviewsExpanded) "Show fewer reviews"
                    else "View all ${meta.reviews.size} reviews"
                  )
                }
              }
            }
          }

          // Available Files (collapsed to first 5 by default)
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
                TextButton(onClick = onOpenDownloads) { Text("Downloads") }
              }
            }
          }

          if (filesExpanded && meta.files.size > 10) {
            item {
              OutlinedTextField(
                value = fileQuery,
                onValueChange = { fileQuery = it },
                placeholder = { Text("Filter ${meta.files.size} files…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                  if (fileQuery.isNotEmpty()) {
                    IconButton(onClick = { fileQuery = "" }) {
                      Icon(Icons.Default.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
                    }
                  }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("details_file_filter_input")
              )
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
            val filteredFiles = if (filesExpanded && fileQuery.isNotBlank()) {
              val q = fileQuery.trim()
              meta.files.filter { f ->
                f.name.contains(q, ignoreCase = true) ||
                  (f.title?.contains(q, ignoreCase = true) == true) ||
                  f.format.contains(q, ignoreCase = true)
              }
            } else {
              meta.files
            }
            val visibleFiles = if (filesExpanded) filteredFiles else filteredFiles.take(5)

            items(
              items = visibleFiles,
              key = { it.name },
              contentType = { "file_row" }
            ) { file ->
              val dlTask = downloadsMap[file.name]
              FileRowCard(
                file = file,
                downloadTask = dlTask,
                liveStats = dlTask?.let { liveStatsMap[it.id] },
                isRestricted = meta.isRestricted || meta.isDark,
                canAccessRestricted = canAccessRestricted && (!file.isPrivate || isSignedIn),
                onDownload = { startDownloadWithPermission(file) },
                onOpenOrPlay = {
                  val localFile = localFilesMap[file.name]
                  when {
                    file.isEpub -> onOpenEpub(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
                    file.isPdf -> onOpenPdf(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
                    file.isAudio -> onPlayAudio(meta, file, localFilesMap)
                    file.isVideo -> onWatchVideo(meta, file, subtitleFiles, localFile)
                    file.isImage -> previewImageFile = file
                  }
                }
              )
            }

            if (filesExpanded && filteredFiles.isEmpty()) {
              item {
                Text(
                  text = "No files match \"$fileQuery\".",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(vertical = 8.dp)
                )
              }
            }

            if (meta.files.size > 5) {
              item {
                OutlinedButton(
                  onClick = {
                    filesExpanded = !filesExpanded
                    if (!filesExpanded) fileQuery = ""
                  },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("details_toggle_files_btn")
                ) {
                  Icon(
                    imageVector = if (filesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(
                    if (filesExpanded) "Show fewer files"
                    else "View all ${meta.files.size} files"
                  )
                }
              }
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
                items(
                  items = downloadableFiles,
                  key = { it.name },
                  contentType = { "download_option" }
                ) { f ->
                  OutlinedButton(
                    onClick = {
                      showDownloadPicker = false
                      startDownloadWithPermission(f)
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

    previewImageFile?.let { imgFile ->
      val meta = (metaState as? AppResult.Success)?.data
      if (meta != null) {
        val localTask = downloadsMap[imgFile.name]
        val localFile = localTask?.takeIf { it.state == DownloadState.COMPLETED.id }?.let { File(it.localFilePath) }
        val model: Any = if (localFile != null && localFile.exists()) {
          localFile
        } else {
          FormatUtils.downloadUrlFor(meta.identifier, imgFile.name)
        }
        ImagePreviewDialog(
          title = imgFile.title ?: imgFile.name.substringAfterLast('/'),
          subtitle = buildString {
            append(imgFile.format)
            if (imgFile.sizeBytes > 0) append(" • ${FormatUtils.formatBytes(imgFile.sizeBytes)}")
          },
          imageModel = model,
          onDismiss = { previewImageFile = null },
          onDownload = if (localFile == null) {
            { startDownloadWithPermission(imgFile) }
          } else null,
          onShare = { onShare(imgFile.name.substringAfterLast('/'), FormatUtils.downloadUrlFor(meta.identifier, imgFile.name)) }
        )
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
private fun ItemStatsStripCard(
  views: Long?,
  favorites: Long?,
  avgRating: Float?,
  reviewCount: Int
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("details_stats_strip")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically
    ) {
      StatBadge(
        icon = Icons.Default.Visibility,
        label = "Views",
        value = if (views != null) FormatUtils.formatCompactCount(views) else "—",
        tint = MaterialTheme.colorScheme.primary
      )
      StatBadge(
        icon = Icons.Default.Favorite,
        label = "Favorites",
        value = if (favorites != null) FormatUtils.formatCompactCount(favorites) else "—",
        tint = MaterialTheme.colorScheme.primary
      )
      StatBadge(
        icon = Icons.Default.Star,
        label = "Rating",
        value = if (avgRating != null && avgRating > 0f) String.format(java.util.Locale.US, "%.1f", avgRating) else "—",
        tint = MaterialTheme.colorScheme.tertiary
      )
      StatBadge(
        icon = Icons.Default.ChatBubbleOutline,
        label = "Reviews",
        value = FormatUtils.formatCompactCount(reviewCount.toLong()),
        tint = MaterialTheme.colorScheme.secondary
      )
    }
  }
}

@Composable
private fun StatBadge(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  value: String,
  tint: androidx.compose.ui.graphics.Color
) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
      )
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1
    )
  }
}

@Composable
private fun ReviewCard(review: ArchiveReview) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = review.reviewer,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        if (review.date.isNotBlank()) {
          Spacer(Modifier.width(8.dp))
          Text(
            text = review.date,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
          )
        }
      }
      if (review.stars > 0) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(1.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          for (s in 1..5) {
            Icon(
              imageVector = if (s <= review.stars) Icons.Default.Star else Icons.Default.StarOutline,
              contentDescription = null,
              tint = if (s <= review.stars) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant,
              modifier = Modifier.size(14.dp)
            )
          }
        }
      }
      if (review.title.isNotBlank()) {
        Text(
          text = review.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold
        )
      }
      if (review.body.isNotBlank()) {
        Text(
          text = review.body,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
    }
  }
}

@Composable
private fun FileRowCard(
  file: ArchiveFile,
  downloadTask: DownloadTaskEntity?,
  liveStats: DownloadLiveStats? = null,
  isRestricted: Boolean,
  canAccessRestricted: Boolean = !isRestricted,
  onDownload: () -> Unit,
  onOpenOrPlay: () -> Unit
) {
  val showLockBadge = file.isPrivate || isRestricted
  val canPreview = canAccessRestricted && file.isStreamableOrReadable
  Card(
    onClick = { if (canPreview) onOpenOrPlay() },
    enabled = canPreview,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ),
    shape = RoundedCornerShape(12.dp)
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = file.title ?: file.name.substringAfterLast('/'),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = buildString {
              append(file.format)
              if (file.sizeBytes > 0) append(" • ${FormatUtils.formatBytes(file.sizeBytes)}")
              file.lengthSeconds?.let { append(" • ${FormatUtils.formatDurationMs((it * 1000).toLong())}") }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (showLockBadge) {
            Spacer(Modifier.height(4.dp))
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(6.dp)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Lock,
                  contentDescription = "Account or restricted file",
                  tint = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.size(11.dp)
                )
                Text(
                  text = "Account / Restricted",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  maxLines = 1
                )
              }
            }
          }
        }
        if (canAccessRestricted) {
          if (file.isStreamableOrReadable) {
            IconButton(onClick = onOpenOrPlay) {
              Icon(
                imageVector = when {
                  file.isPdf || file.isEpub -> Icons.AutoMirrored.Filled.MenuBook
                  file.isImage -> Icons.Default.Image
                  else -> Icons.Default.PlayArrow
                },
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
      val dlTotal = liveStats?.totalBytes?.takeIf { it > 0L } ?: downloadTask?.totalBytes ?: 0L
      val dlDone = liveStats?.downloadedBytes ?: downloadTask?.downloadedBytes ?: 0L
      if (downloadTask != null && downloadTask.state == DownloadState.DOWNLOADING.id && dlTotal > 0) {
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
          progress = { (dlDone.toFloat() / dlTotal.toFloat()).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }
}

@Composable
internal fun AddToCollectionDialog(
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
