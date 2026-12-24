package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
  bottomContentPadding: Dp = 16.dp,
  modifier: Modifier = Modifier
) {
  val metaState by viewModel.metadataState.collectAsStateWithLifecycle()
  val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
  val collections by viewModel.collections.collectAsStateWithLifecycle()
  val isSignedIn by viewModel.isSignedIn.collectAsStateWithLifecycle()
  val downloadsMap by viewModel.itemDownloads.collectAsStateWithLifecycle()
  val openedFiles by viewModel.openedFiles.collectAsStateWithLifecycle()
  val lastOpenedFileName by viewModel.lastOpenedFileName.collectAsStateWithLifecycle()
  val filesSheetState by viewModel.filesSheetState.collectAsStateWithLifecycle()
  val liveStatsMap by DownloadRuntimeRegistry.stats.collectAsStateWithLifecycle()

  var showCollectionDialog by remember { mutableStateOf(false) }
  var collectFileTarget by remember { mutableStateOf<ArchiveFile?>(null) }
  var actionSheetFile by remember { mutableStateOf<ArchiveFile?>(null) }
  var infoDialogFile by remember { mutableStateOf<ArchiveFile?>(null) }
  var showDownloadPicker by remember { mutableStateOf(false) }
  var showReadPicker by remember { mutableStateOf(false) }
  var previewImageFile by remember { mutableStateOf<ArchiveFile?>(null) }
  var showInlineFileSearch by remember { mutableStateOf(false) }
  var showReviewsSheet by remember { mutableStateOf(false) }
  var initialReviewIndex by remember { mutableStateOf<Int?>(null) }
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
        val readableEpubs = remember(meta.files) { meta.files.filter { it.isEpub } }
        val readablePdfs = remember(meta.files) { meta.files.filter { it.isPdf } }
        val audioFiles = remember(meta.files) { meta.files.filter { it.isAudio } }
        val videoFiles = remember(meta.files) { meta.files.filter { it.isVideo } }
        val subtitleFiles = remember(meta.files) { meta.files.filter { it.isSubtitle } }
        val hasPrivateFiles = remember(meta.files) { meta.files.any { it.isPrivate } }
        val isCdlLendingBook = remember(meta.isRestricted, meta.collections) {
          meta.isRestricted && meta.collections.any {
            it.equals("inlibrary", ignoreCase = true) || it.equals("printdisabled", ignoreCase = true)
          }
        }
        val canAccessRestricted = !meta.isDark && (!meta.isRestricted || isSignedIn)
        val downloadableFiles = remember(meta.files, isSignedIn) {
          meta.files.filter { (!it.isPrivate || isSignedIn) && it.sizeBytes >= 0 }
        }

        val localFilesMap: Map<String, File> = remember(downloadsMap) {
          downloadsMap.mapNotNull { (name, task) ->
            val f = File(task.localFilePath)
            if (task.state == DownloadState.COMPLETED.id && f.exists()) name to f else null
          }.toMap()
        }

        val inlineFilteringActive = showInlineFileSearch && fileQuery.isNotBlank()
        val inlineMatches by produceState(
          initialValue = remember(meta.files) { meta.files.take(5) },
          key1 = meta.files,
          key2 = inlineFilteringActive,
          key3 = fileQuery
        ) {
          if (!inlineFilteringActive) {
            value = meta.files.take(5)
          } else {
            val q = fileQuery.trim()
            value = withContext(Dispatchers.Default) {
              meta.files.filter { f ->
                f.name.contains(q, ignoreCase = true) ||
                  (f.title?.contains(q, ignoreCase = true) == true) ||
                  f.format.contains(q, ignoreCase = true)
              }
            }
          }
        }
        val visibleInlineFiles = if (inlineFilteringActive) inlineMatches.take(8) else meta.files.take(5)

        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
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
                                viewModel.markFileOpened(epub.name)
                                onOpenEpub(meta.identifier, meta.title, epub.name, localFilesMap[epub.name]?.absolutePath, meta.thumbnailUrl)
                              } else if (pdf != null) {
                                viewModel.markFileOpened(pdf.name)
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
                            viewModel.markFileOpened(firstVideo.name)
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
                          onClick = {
                            val firstAudio = audioFiles.first()
                            viewModel.markFileOpened(firstAudio.name)
                            onPlayAudio(meta, firstAudio, localFilesMap)
                          },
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

          // Community Reviews & Comments (compact peeking horizontal preview + full bottom sheet)
          item(key = "reviews_preview_section") {
            ReviewsPreviewSection(
              reviews = meta.reviews,
              avgRating = meta.avgRating,
              totalReviewCount = meta.reviewCount,
              onOpenAll = { index ->
                initialReviewIndex = index
                showReviewsSheet = true
              }
            )
          }

          // Available Files (compact top 5 preview, inline search top 8, full ModalBottomSheet for 2,000+ files)
          item(key = "available_files_header") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "Available Files (${meta.files.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (meta.files.size > 5) {
                  IconButton(
                    onClick = {
                      showInlineFileSearch = !showInlineFileSearch
                      if (!showInlineFileSearch) fileQuery = ""
                    },
                    modifier = Modifier.testTag("details_inline_file_search_btn")
                  ) {
                    Icon(
                      imageVector = if (showInlineFileSearch) Icons.Default.Close else Icons.Default.Search,
                      contentDescription = if (showInlineFileSearch) "Close file search" else "Search files"
                    )
                  }
                }
                if (downloadsMap.isNotEmpty()) {
                  TextButton(onClick = onOpenDownloads) { Text("Downloads") }
                }
              }
            }
          }

          if (meta.files.size > 5) {
            item(key = "available_files_inline_search") {
              AnimatedVisibility(
                visible = showInlineFileSearch,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
              ) {
                OutlinedTextField(
                  value = fileQuery,
                  onValueChange = { fileQuery = it },
                  placeholder = { Text("Filter ${meta.files.size} files by name or format…") },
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
          }

          if (meta.files.isEmpty()) {
            item(key = "available_files_empty") {
              Text(
                text = "No publicly downloadable files listed for this item.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            items(
              items = visibleInlineFiles,
              key = { it.name },
              contentType = { "file_row" }
            ) { file ->
              val dlTask = downloadsMap[file.name]
              val isOpened = openedFiles.containsKey(file.name)
              val isLastOpened = file.name == lastOpenedFileName
              FileRowCard(
                identifier = meta.identifier,
                itemThumbnailUrl = meta.thumbnailUrl,
                file = file,
                localFile = localFilesMap[file.name],
                downloadTask = dlTask,
                liveStats = dlTask?.let { liveStatsMap[it.id] },
                isRestricted = meta.isRestricted || meta.isDark,
                canAccessRestricted = canAccessRestricted && (!file.isPrivate || isSignedIn),
                isOpened = isOpened,
                isLastOpened = isLastOpened,
                onDownload = { startDownloadWithPermission(file) },
                onPauseDownload = viewModel::pauseDownload,
                onResumeDownload = viewModel::resumeDownload,
                onRetryDownload = viewModel::retryDownload,
                onCancelDownload = viewModel::cancelDownload,
                onOpenOrPlay = {
                  viewModel.markFileOpened(file.name)
                  val localFile = localFilesMap[file.name]
                  when {
                    file.isEpub -> onOpenEpub(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
                    file.isPdf -> onOpenPdf(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
                    file.isAudio -> onPlayAudio(meta, file, localFilesMap)
                    file.isVideo -> onWatchVideo(meta, file, subtitleFiles, localFile)
                    file.isImage -> previewImageFile = file
                  }
                },
                onMoreActions = { actionSheetFile = file }
              )
            }

            if (inlineFilteringActive && inlineMatches.isEmpty()) {
              item(key = "available_files_no_match") {
                Text(
                  text = "No files match \"$fileQuery\".",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(vertical = 8.dp)
                )
              }
            }

            if (meta.files.size > 5) {
              item(key = "available_files_browse_all_btn") {
                val btnLabel = if (inlineFilteringActive) {
                  "View all ${inlineMatches.size} matches"
                } else {
                  "Browse all ${meta.files.size} files"
                }
                OutlinedButton(
                  onClick = { viewModel.openFilesSheet(if (showInlineFileSearch) fileQuery else "") },
                  enabled = !inlineFilteringActive || inlineMatches.isNotEmpty(),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("details_toggle_files_btn")
                ) {
                  Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(btnLabel)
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
                      viewModel.markFileOpened(f.name)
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

        // Searchable Download format picker dialog
        if (showDownloadPicker) {
          SearchableDownloadFormatDialog(
            downloadableFiles = downloadableFiles,
            onSelectFile = { f ->
              showDownloadPicker = false
              startDownloadWithPermission(f)
            },
            onDismiss = { showDownloadPicker = false }
          )
        }

        // Full Browse Files ModalBottomSheet (keeps state & scroll position across file opens!)
        if (filesSheetState.isOpen) {
          ItemFilesSheet(
            identifier = meta.identifier,
            itemThumbnailUrl = meta.thumbnailUrl,
            files = meta.files,
            localFilesMap = localFilesMap,
            downloadsMap = downloadsMap,
            liveStatsMap = liveStatsMap,
            openedFiles = openedFiles,
            lastOpenedFileName = lastOpenedFileName,
            isRestricted = meta.isRestricted || meta.isDark,
            canAccessRestricted = canAccessRestricted,
            isSignedIn = isSignedIn,
            uiState = filesSheetState,
            onQueryChange = viewModel::updateFilesSheetQuery,
            onCategoryChange = viewModel::updateFilesSheetCategory,
            onSortChange = viewModel::updateFilesSheetSort,
            onSaveScroll = viewModel::saveFilesSheetScroll,
            onDownload = { f -> startDownloadWithPermission(f) },
            onPauseDownload = viewModel::pauseDownload,
            onResumeDownload = viewModel::resumeDownload,
            onRetryDownload = viewModel::retryDownload,
            onCancelDownload = viewModel::cancelDownload,
            onOpenOrPlay = { file ->
              viewModel.markFileOpened(file.name)
              val localFile = localFilesMap[file.name]
              when {
                file.isEpub -> onOpenEpub(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
                file.isPdf -> onOpenPdf(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
                file.isAudio -> onPlayAudio(meta, file, localFilesMap)
                file.isVideo -> onWatchVideo(meta, file, subtitleFiles, localFile)
                file.isImage -> previewImageFile = file
              }
            },
            onMoreActions = { file -> actionSheetFile = file },
            onClearOpenedMarks = { viewModel.clearOpenedFiles() },
            onDismiss = { viewModel.closeFilesSheet() }
          )
        }
      }
    }

    // 3-dot per-file actions bottom sheet
    actionSheetFile?.let { file ->
      val meta = (metaState as? AppResult.Success)?.data
      if (meta != null) {
        val sheetLocalFilesMap: Map<String, File> = downloadsMap.mapNotNull { (name, task) ->
          val f = File(task.localFilePath)
          if (task.state == DownloadState.COMPLETED.id && f.exists()) name to f else null
        }.toMap()
        val sheetSubtitleFiles = meta.files.filter { it.isSubtitle }
        val localFile = sheetLocalFilesMap[file.name]
        val isDownloaded = downloadsMap[file.name]?.state == DownloadState.COMPLETED.id
        val fileAccessible = !meta.isDark && (!meta.isRestricted || isSignedIn) && (!file.isPrivate || isSignedIn)
        val isOpened = openedFiles.containsKey(file.name)
        val isLastOpened = file.name == lastOpenedFileName
        FileActionsBottomSheet(
          identifier = meta.identifier,
          file = file,
          itemThumbnailUrl = meta.thumbnailUrl,
          localFile = localFile,
          downloadTask = downloadsMap[file.name],
          isDownloaded = isDownloaded,
          canAccessRestricted = fileAccessible,
          isOpened = isOpened,
          isLastOpened = isLastOpened,
          onOpenOrPlay = {
            viewModel.markFileOpened(file.name)
            when {
              file.isEpub -> onOpenEpub(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
              file.isPdf -> onOpenPdf(meta.identifier, meta.title, file.name, localFile?.absolutePath, meta.thumbnailUrl)
              file.isAudio -> onPlayAudio(meta, file, sheetLocalFilesMap)
              file.isVideo -> onWatchVideo(meta, file, sheetSubtitleFiles, localFile)
              file.isImage -> previewImageFile = file
            }
          },
          onDownload = { startDownloadWithPermission(file) },
          onPauseDownload = viewModel::pauseDownload,
          onResumeDownload = viewModel::resumeDownload,
          onRetryDownload = viewModel::retryDownload,
          onCancelDownload = viewModel::cancelDownload,
          onOpenDownloads = {
            viewModel.closeFilesSheet()
            onOpenDownloads()
          },
          onSaveToCollection = { collectFileTarget = file },
          onShareLink = {
            onShare(
              file.title?.takeIf { it.isNotBlank() } ?: file.name.substringAfterLast('/'),
              FormatUtils.downloadUrlFor(meta.identifier, file.name)
            )
          },
          onOpenInAnotherApp = {
            openArchiveFileExternally(context, meta.identifier, file, localFile).onFailure {
              Toast.makeText(context, "No compatible app found to open this file.", Toast.LENGTH_SHORT).show()
            }
          },
          onShowInfo = { infoDialogFile = file },
          onToggleOpened = {
            if (isOpened) viewModel.markFileUnopened(file.name)
            else viewModel.markFileOpened(file.name)
          },
          onDismiss = { actionSheetFile = null }
        )
      }
    }

    // Complete file details / info dialog
    infoDialogFile?.let { file ->
      val meta = (metaState as? AppResult.Success)?.data
      if (meta != null) {
        val isDownloaded = downloadsMap[file.name]?.state == DownloadState.COMPLETED.id
        FileInfoDialog(
          identifier = meta.identifier,
          file = file,
          isDownloaded = isDownloaded,
          openedAtMs = openedFiles[file.name],
          onCopyLink = {
            copyTextWithFeedback(
              context,
              "File link",
              FormatUtils.downloadUrlFor(meta.identifier, file.name),
              "Direct link copied"
            )
          },
          onShareLink = {
            onShare(
              file.title?.takeIf { it.isNotBlank() } ?: file.name.substringAfterLast('/'),
              FormatUtils.downloadUrlFor(meta.identifier, file.name)
            )
          },
          onDismiss = { infoDialogFile = null }
        )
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

    if (showReviewsSheet) {
      val meta = (metaState as? AppResult.Success)?.data
      if (meta != null) {
        ItemReviewsSheet(
          reviews = meta.reviews,
          avgRating = meta.avgRating,
          totalReviewCount = meta.reviewCount,
          initialReviewIndex = initialReviewIndex,
          onDismiss = {
            showReviewsSheet = false
            initialReviewIndex = null
          }
        )
      }
    }

    if (showCollectionDialog) {
      AddToCollectionDialog(
        title = "Add to Local Collection",
        collections = collections,
        onDismiss = { showCollectionDialog = false },
        onSelectCollection = { id ->
          viewModel.addToCollection(id)
          showCollectionDialog = false
          Toast.makeText(context, "Saved item to collection", Toast.LENGTH_SHORT).show()
        },
        onCreateNew = { name, desc ->
          viewModel.createCollectionAndAdd(name, desc)
          showCollectionDialog = false
          Toast.makeText(context, "Created collection & saved item", Toast.LENGTH_SHORT).show()
        }
      )
    }

    collectFileTarget?.let { targetFile ->
      AddToCollectionDialog(
        title = "Save File to Collection",
        subtitle = targetFile.title?.takeIf { it.isNotBlank() } ?: targetFile.name.substringAfterLast('/'),
        collections = collections,
        onDismiss = { collectFileTarget = null },
        onSelectCollection = { id ->
          viewModel.addFileToCollection(id, targetFile)
          collectFileTarget = null
          Toast.makeText(context, "Saved file to collection", Toast.LENGTH_SHORT).show()
        },
        onCreateNew = { name, desc ->
          viewModel.createCollectionAndAddFile(name, desc, targetFile)
          collectFileTarget = null
          Toast.makeText(context, "Created collection & saved file", Toast.LENGTH_SHORT).show()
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FileRowCard(
  identifier: String = "",
  itemThumbnailUrl: String = "",
  file: ArchiveFile,
  localFile: File? = null,
  downloadTask: DownloadTaskEntity?,
  liveStats: DownloadLiveStats? = null,
  isRestricted: Boolean,
  canAccessRestricted: Boolean = !isRestricted,
  isOpened: Boolean = false,
  isLastOpened: Boolean = false,
  onDownload: () -> Unit,
  onPauseDownload: ((String) -> Unit)? = null,
  onResumeDownload: ((String) -> Unit)? = null,
  onRetryDownload: ((String) -> Unit)? = null,
  onCancelDownload: ((String) -> Unit)? = null,
  onOpenOrPlay: () -> Unit,
  onMoreActions: (() -> Unit)? = null
) {
  val showLockBadge = file.isPrivate || isRestricted
  val dlState = downloadTask?.let { DownloadState.fromId(it.state) }
  val isDownloaded = dlState == DownloadState.COMPLETED
  val showInlineDownloadControls = downloadTask != null &&
    (dlState == DownloadState.DOWNLOADING ||
      dlState == DownloadState.QUEUED ||
      dlState == DownloadState.PAUSED ||
      dlState == DownloadState.FAILED)
  val canPreview = canAccessRestricted && file.isStreamableOrReadable
  val displayName = remember(file.title, file.name) {
    file.title?.takeIf { it.isNotBlank() } ?: file.name.substringAfterLast('/')
  }
  val extBadge = remember(file.name, file.format) {
    val ext = FormatUtils.fileExtensionOf(file.name)
    if (ext.isNotEmpty() && ext.length <= 5) ext.uppercase(java.util.Locale.US)
    else file.format.trim().take(8).uppercase(java.util.Locale.US)
  }

  val containerColor = when {
    isLastOpened -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    isOpened -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f)
    else -> MaterialTheme.colorScheme.surfaceContainerLow
  }
  val contentAlpha = when {
    isLastOpened -> 0.92f
    isOpened -> 0.65f
    else -> 1f
  }

  Card(
    onClick = { if (canPreview) onOpenOrPlay() },
    enabled = canPreview,
    colors = CardDefaults.cardColors(
      containerColor = containerColor,
      disabledContainerColor = containerColor
    ),
    shape = RoundedCornerShape(14.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min)
    ) {
      // Sleek Material 3 left accent bar for the most recently opened file (no boxy full border)
      if (isLastOpened) {
        Box(
          modifier = Modifier
            .padding(start = 5.dp, top = 10.dp, bottom = 10.dp)
            .width(3.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary)
        )
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .padding(
            start = if (isLastOpened) 8.dp else 10.dp,
            end = 2.dp,
            top = 8.dp,
            bottom = 8.dp
          )
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          ArchiveFileThumbnail(
            identifier = identifier,
            file = file,
            itemThumbnailUrl = itemThumbnailUrl,
            localFile = localFile,
            isOpened = isOpened,
            isLastOpened = isLastOpened
          )
          Spacer(Modifier.width(10.dp))
          Column(
            modifier = Modifier
              .weight(1f)
              .alpha(contentAlpha)
          ) {
            Text(
              text = displayName,
              style = MaterialTheme.typography.titleSmall,
              color = if (isOpened && !isLastOpened) {
                MaterialTheme.colorScheme.onSurfaceVariant
              } else {
                MaterialTheme.colorScheme.onSurface
              },
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = buildString {
                if (extBadge.isNotBlank()) append(extBadge) else append(file.format)
                if (file.sizeBytes > 0) append(" • ${FormatUtils.formatBytes(file.sizeBytes)}")
                file.lengthSeconds?.let { append(" • ${FormatUtils.formatDurationMs((it * 1000).toLong())}") }
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (showLockBadge || isDownloaded || isLastOpened || isOpened) {
              Spacer(Modifier.height(4.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                if (isLastOpened) {
                  FileMiniBadge(
                    text = "Recent",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = Icons.Default.History
                  )
                } else if (isOpened) {
                  FileMiniBadge(
                    text = "Opened",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                if (isDownloaded) {
                  FileMiniBadge(
                    text = "Downloaded",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    icon = Icons.Default.CheckCircle
                  )
                }
                if (showLockBadge) {
                  FileMiniBadge(
                    text = "Restricted",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    icon = Icons.Default.Lock
                  )
                }
              }
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (canAccessRestricted) {
              if (file.isStreamableOrReadable) {
                IconButton(onClick = onOpenOrPlay) {
                  Icon(
                    imageVector = when {
                      file.isPdf || file.isEpub -> Icons.AutoMirrored.Filled.MenuBook
                      file.isImage -> Icons.Default.Image
                      else -> Icons.Default.PlayArrow
                    },
                    contentDescription = "Open ${file.name}",
                    modifier = Modifier.size(22.dp)
                  )
                }
              } else if (!isDownloaded && !showInlineDownloadControls) {
                IconButton(onClick = onDownload) {
                  Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "Download ${file.name}",
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
            if (onMoreActions != null) {
              IconButton(
                onClick = onMoreActions,
                modifier = Modifier.testTag("file_more_btn_${file.name.substringAfterLast('/')}")
              ) {
                Icon(
                  imageVector = Icons.Default.MoreVert,
                  contentDescription = "More options for ${file.name}",
                  modifier = Modifier.size(20.dp)
                )
              }
            }
          }
        }

        // Inline active / paused / failed download strip with essential Pause, Resume, Retry & Cancel controls
        if (showInlineDownloadControls && downloadTask != null) {
          val dlTotal = liveStats?.totalBytes?.takeIf { it > 0L } ?: downloadTask.totalBytes
          val dlDone = liveStats?.downloadedBytes ?: downloadTask.downloadedBytes
          val dlSpeed = liveStats?.speedBytesPerSec ?: downloadTask.speedBytesPerSec
          val progress = if (dlTotal > 0L) (dlDone.toFloat() / dlTotal.toFloat()).coerceIn(0f, 1f) else null
          val statusLabel = when (dlState) {
            DownloadState.QUEUED -> "Queued…"
            DownloadState.DOWNLOADING -> buildString {
              if (progress != null) append("${(progress * 100).toInt()}%")
              else append("Downloading…")
              if (dlTotal > 0L) append(" • ${FormatUtils.formatBytes(dlDone)} / ${FormatUtils.formatBytes(dlTotal)}")
              else if (dlDone > 0L) append(" • ${FormatUtils.formatBytes(dlDone)}")
              if (dlSpeed > 0L) append(" • ${FormatUtils.formatSpeed(dlSpeed)}")
            }
            DownloadState.PAUSED -> buildString {
              append("Paused")
              if (dlTotal > 0L) append(" • ${FormatUtils.formatBytes(dlDone)} / ${FormatUtils.formatBytes(dlTotal)}")
              else if (dlDone > 0L) append(" • ${FormatUtils.formatBytes(dlDone)}")
            }
            DownloadState.FAILED -> "Download failed"
            else -> ""
          }
          Spacer(Modifier.height(6.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (dlState == DownloadState.FAILED) {
                  MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                } else {
                  MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                }
              )
              .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(
              modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (dlState == DownloadState.FAILED) {
                  MaterialTheme.colorScheme.onErrorContainer
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              if (dlState == DownloadState.DOWNLOADING || dlState == DownloadState.QUEUED) {
                if (progress != null) {
                  LinearProgressIndicator(
                    progress = { progress },
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(4.dp)
                  )
                } else {
                  LinearProgressIndicator(
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(4.dp)
                  )
                }
              } else if (dlState == DownloadState.PAUSED && progress != null) {
                LinearProgressIndicator(
                  progress = { progress },
                  color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                  trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                  strokeCap = StrokeCap.Round,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                )
              }
            }
            when (dlState) {
              DownloadState.DOWNLOADING, DownloadState.QUEUED -> {
                if (onPauseDownload != null) {
                  IconButton(
                    onClick = { onPauseDownload(downloadTask.id) },
                    modifier = Modifier.testTag("file_dl_pause_${file.name.substringAfterLast('/')}")
                  ) {
                    Icon(
                      imageVector = Icons.Default.Pause,
                      contentDescription = "Pause download",
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
              }
              DownloadState.PAUSED -> {
                if (onResumeDownload != null) {
                  IconButton(
                    onClick = { onResumeDownload(downloadTask.id) },
                    modifier = Modifier.testTag("file_dl_resume_${file.name.substringAfterLast('/')}")
                  ) {
                    Icon(
                      imageVector = Icons.Default.PlayArrow,
                      contentDescription = "Resume download",
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
              }
              DownloadState.FAILED -> {
                if (onRetryDownload != null) {
                  IconButton(
                    onClick = { onRetryDownload(downloadTask.id) },
                    modifier = Modifier.testTag("file_dl_retry_${file.name.substringAfterLast('/')}")
                  ) {
                    Icon(
                      imageVector = Icons.Default.Refresh,
                      contentDescription = "Retry download",
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
              }
              else -> Unit
            }
            if (onCancelDownload != null) {
              IconButton(
                onClick = { onCancelDownload(downloadTask.id) },
                modifier = Modifier.testTag("file_dl_cancel_${file.name.substringAfterLast('/')}")
              ) {
                Icon(
                  imageVector = Icons.Default.Close,
                  contentDescription = "Cancel download",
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

@Composable
internal fun AddToCollectionDialog(
  title: String = "Add to Local Collection",
  subtitle: String? = null,
  collections: List<com.example.domain.model.CollectionSummary>,
  onDismiss: () -> Unit,
  onSelectCollection: (Long) -> Unit,
  onCreateNew: (String, String) -> Unit
) {
  var newName by remember { mutableStateOf("") }
  var newDesc by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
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
