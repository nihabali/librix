package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.database.DownloadTaskEntity
import com.example.domain.model.ArchiveFile
import com.example.download.DownloadLiveStats
import com.example.ui.components.SheetScrollContainer
import com.example.ui.viewmodel.FilesSheetUiState
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class FileCategoryFilter(val label: String) {
  ALL("All"),
  PDF("PDF"),
  EPUB("EPUB"),
  AUDIO("Audio"),
  VIDEO("Video"),
  IMAGES("Images"),
  OTHER("Other")
}

internal enum class FileSortOption(val label: String) {
  NAME_ASC("Name A–Z"),
  NAME_DESC("Name Z–A"),
  SIZE_DESC("Largest first"),
  SIZE_ASC("Smallest first"),
  FORMAT("Format")
}

internal data class IndexedArchiveFile(
  val file: ArchiveFile,
  val category: FileCategoryFilter,
  val displayNameLower: String,
  val nameLower: String,
  val formatLower: String,
  val titleLower: String
)

private fun categorizeFile(file: ArchiveFile): FileCategoryFilter = when {
  file.isPdf -> FileCategoryFilter.PDF
  file.isEpub -> FileCategoryFilter.EPUB
  file.isAudio -> FileCategoryFilter.AUDIO
  file.isVideo -> FileCategoryFilter.VIDEO
  file.isImage -> FileCategoryFilter.IMAGES
  else -> FileCategoryFilter.OTHER
}

internal fun buildFileIndex(files: List<ArchiveFile>): List<IndexedArchiveFile> {
  return files.map { file ->
    val display = file.title ?: file.name.substringAfterLast('/')
    IndexedArchiveFile(
      file = file,
      category = categorizeFile(file),
      displayNameLower = display.lowercase(Locale.ROOT),
      nameLower = file.name.lowercase(Locale.ROOT),
      formatLower = file.format.lowercase(Locale.ROOT),
      titleLower = file.title?.lowercase(Locale.ROOT).orEmpty()
    )
  }
}

internal fun filterIndexedFiles(
  indexed: List<IndexedArchiveFile>,
  query: String,
  category: FileCategoryFilter = FileCategoryFilter.ALL,
  sortOption: FileSortOption? = null
): List<ArchiveFile> {
  val q = query.trim().lowercase(Locale.ROOT)
  val filtered = ArrayList<IndexedArchiveFile>(if (q.isEmpty() && category == FileCategoryFilter.ALL) indexed.size else minOf(indexed.size, 64))
  for (entry in indexed) {
    if (category != FileCategoryFilter.ALL && entry.category != category) continue
    if (q.isNotEmpty() &&
      !entry.nameLower.contains(q) &&
      !entry.titleLower.contains(q) &&
      !entry.formatLower.contains(q)
    ) {
      continue
    }
    filtered.add(entry)
  }

  if (sortOption != null) {
    val comparator = when (sortOption) {
      FileSortOption.NAME_ASC -> compareBy<IndexedArchiveFile> { it.displayNameLower }.thenBy { it.nameLower }
      FileSortOption.NAME_DESC -> compareByDescending<IndexedArchiveFile> { it.displayNameLower }.thenByDescending { it.nameLower }
      FileSortOption.SIZE_DESC -> compareByDescending<IndexedArchiveFile> { it.file.sizeBytes }.thenBy { it.displayNameLower }
      FileSortOption.SIZE_ASC -> compareBy<IndexedArchiveFile> { it.file.sizeBytes }.thenBy { it.displayNameLower }
      FileSortOption.FORMAT -> compareBy<IndexedArchiveFile> { it.formatLower }.thenBy { it.displayNameLower }
    }
    filtered.sortWith(comparator)
  }

  return filtered.map { it.file }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ItemFilesSheet(
  identifier: String,
  itemThumbnailUrl: String,
  files: List<ArchiveFile>,
  localFilesMap: Map<String, File>,
  downloadsMap: Map<String, DownloadTaskEntity>,
  liveStatsMap: Map<String, DownloadLiveStats>,
  openedFiles: Map<String, Long>,
  lastOpenedFileName: String?,
  isRestricted: Boolean,
  canAccessRestricted: Boolean,
  isSignedIn: Boolean,
  uiState: FilesSheetUiState,
  onQueryChange: (String) -> Unit,
  onCategoryChange: (String) -> Unit,
  onSortChange: (String) -> Unit,
  onSaveScroll: (Int, Int) -> Unit,
  onDownload: (ArchiveFile) -> Unit,
  onPauseDownload: (String) -> Unit = {},
  onResumeDownload: (String) -> Unit = {},
  onRetryDownload: (String) -> Unit = {},
  onCancelDownload: (String) -> Unit = {},
  onOpenOrPlay: (ArchiveFile) -> Unit,
  onMoreActions: (ArchiveFile) -> Unit,
  onClearOpenedMarks: () -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val listState = rememberLazyListState(
    initialFirstVisibleItemIndex = uiState.firstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = uiState.firstVisibleItemScrollOffset
  )
  val scope = rememberCoroutineScope()

  val query = uiState.query
  val selectedCategory = remember(uiState.categoryName) {
    FileCategoryFilter.entries.firstOrNull { it.name == uiState.categoryName } ?: FileCategoryFilter.ALL
  }
  val sortOption = remember(uiState.sortOptionName) {
    FileSortOption.entries.firstOrNull { it.name == uiState.sortOptionName } ?: FileSortOption.NAME_ASC
  }
  var showSortMenu by remember { mutableStateOf(false) }

  // Keep scroll position continuously synced to ViewModel so returning from players/readers restores it exactly
  LaunchedEffect(listState) {
    snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
      .distinctUntilChanged()
      .collect { (idx, offset) ->
        if (idx > 0 || offset > 0) {
          onSaveScroll(idx, offset)
        }
      }
  }
  DisposableEffect(listState) {
    onDispose {
      onSaveScroll(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
    }
  }

  // Precompute lowercase searchable index & category counts off-main-thread for huge items
  val indexedFiles by produceState(
    initialValue = remember(files) { if (files.size <= 300) buildFileIndex(files) else emptyList() },
    key1 = files
  ) {
    value = if (files.size <= 300) {
      buildFileIndex(files)
    } else {
      withContext(Dispatchers.Default) { buildFileIndex(files) }
    }
  }

  val categoryCounts by remember(indexedFiles) {
    derivedStateOf {
      val map = LinkedHashMap<FileCategoryFilter, Int>()
      for (entry in indexedFiles) {
        map[entry.category] = (map[entry.category] ?: 0) + 1
      }
      map
    }
  }

  val availableCategoryChips by remember(categoryCounts) {
    derivedStateOf {
      buildList {
        add(FileCategoryFilter.ALL to files.size)
        for (cat in FileCategoryFilter.entries) {
          if (cat == FileCategoryFilter.ALL) continue
          val count = categoryCounts[cat] ?: 0
          if (count > 0) add(cat to count)
        }
      }
    }
  }

  val filteredFiles by produceState(
    initialValue = if (indexedFiles.isNotEmpty()) {
      filterIndexedFiles(indexedFiles, query, selectedCategory, sortOption)
    } else {
      files
    },
    key1 = indexedFiles,
    key2 = query,
    key3 = Pair(selectedCategory, sortOption)
  ) {
    if (indexedFiles.isEmpty()) {
      value = files
      return@produceState
    }
    if (indexedFiles.size > 300 && query.isNotBlank()) {
      delay(80L)
    }
    value = withContext(Dispatchers.Default) {
      filterIndexedFiles(indexedFiles, query, selectedCategory, sortOption)
    }
  }

  // Restore exact scroll position once filteredFiles finishes computing after returning from reader/player
  var restoredScrollOnce by remember { mutableStateOf(false) }
  LaunchedEffect(filteredFiles.size) {
    if (!restoredScrollOnce &&
      filteredFiles.isNotEmpty() &&
      (uiState.firstVisibleItemIndex > 0 || uiState.firstVisibleItemScrollOffset > 0)
    ) {
      val targetIdx = uiState.firstVisibleItemIndex.coerceIn(0, filteredFiles.lastIndex)
      listState.scrollToItem(targetIdx, uiState.firstVisibleItemScrollOffset)
      restoredScrollOnce = true
    } else if (filteredFiles.isNotEmpty()) {
      restoredScrollOnce = true
    }
  }

  val lastOpenedIndex = remember(filteredFiles, lastOpenedFileName) {
    if (lastOpenedFileName.isNullOrBlank()) -1
    else filteredFiles.indexOfFirst { it.name == lastOpenedFileName }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    modifier = Modifier.testTag("item_files_sheet")
  ) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .fillMaxHeight(0.88f)
    ) {
      // Sticky Header with count, sort menu, and close button
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Browse Files",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = buildString {
              append("Showing ${filteredFiles.size} of ${files.size} files")
              if (openedFiles.isNotEmpty()) append(" • ${openedFiles.size} opened")
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Box {
            IconButton(
              onClick = { showSortMenu = true },
              modifier = Modifier.testTag("files_sheet_sort_btn")
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Sort,
                contentDescription = "Sort files"
              )
            }
            DropdownMenu(
              expanded = showSortMenu,
              onDismissRequest = { showSortMenu = false }
            ) {
              FileSortOption.entries.forEach { option ->
                DropdownMenuItem(
                  text = { Text(option.label) },
                  trailingIcon = {
                    if (sortOption == option) {
                      Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  },
                  onClick = {
                    onSortChange(option.name)
                    showSortMenu = false
                  }
                )
              }
              if (openedFiles.isNotEmpty()) {
                HorizontalDivider()
                DropdownMenuItem(
                  text = { Text("Reset opened marks") },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Default.VisibilityOff,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp)
                    )
                  },
                  onClick = {
                    onClearOpenedMarks()
                    showSortMenu = false
                  }
                )
              }
            }
          }

          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("files_sheet_close_btn")
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Close files browser"
            )
          }
        }
      }

      // Search Input
      OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("Search ${files.size} files by name or format…") },
        leadingIcon = {
          Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
        },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Clear search",
                modifier = Modifier.size(18.dp)
              )
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 6.dp)
          .testTag("files_sheet_search_input")
      )

      // Category / Format Filter Chips + Jump to last opened
      LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        if (lastOpenedIndex >= 0) {
          item(key = "file_jump_last_opened") {
            AssistChip(
              onClick = {
                scope.launch {
                  listState.animateScrollToItem(lastOpenedIndex)
                }
              },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Default.History,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp)
                )
              },
              label = { Text("Recent", maxLines = 1) },
              modifier = Modifier.testTag("files_sheet_jump_last_btn")
            )
          }
        }
        items(
          items = availableCategoryChips,
          key = { (cat, _) -> "file_cat_${cat.name}" }
        ) { (category, count) ->
          val selected = selectedCategory == category
          FilterChip(
            selected = selected,
            onClick = {
              val next = if (selected && category != FileCategoryFilter.ALL) FileCategoryFilter.ALL else category
              onCategoryChange(next.name)
            },
            leadingIcon = if (selected) {
              {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = null,
                  modifier = Modifier.size(FilterChipDefaults.IconSize)
                )
              }
            } else null,
            label = { Text("${category.label} ($count)", maxLines = 1) },
            modifier = Modifier.testTag("files_cat_chip_${category.name.lowercase(Locale.ROOT)}")
          )
        }
      }

      HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier.padding(top = 4.dp)
      )

      // Files LazyColumn
      if (filteredFiles.isEmpty()) {
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(24.dp),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = "No files match your filter.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
              onClick = {
                onQueryChange("")
                onCategoryChange(FileCategoryFilter.ALL.name)
              }
            ) {
              Text("Reset filters")
            }
          }
        }
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .testTag("files_sheet_list"),
          contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = 16.dp
          ),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(
            items = filteredFiles,
            key = { it.name },
            contentType = { "file_row" }
          ) { file ->
            val dlTask = downloadsMap[file.name]
            val isOpened = openedFiles.containsKey(file.name)
            val isLastOpened = file.name == lastOpenedFileName
            FileRowCard(
              identifier = identifier,
              itemThumbnailUrl = itemThumbnailUrl,
              file = file,
              localFile = localFilesMap[file.name],
              downloadTask = dlTask,
              liveStats = dlTask?.let { liveStatsMap[it.id] },
              isRestricted = isRestricted,
              canAccessRestricted = canAccessRestricted && (!file.isPrivate || isSignedIn),
              isOpened = isOpened,
              isLastOpened = isLastOpened,
              onDownload = { onDownload(file) },
              onPauseDownload = onPauseDownload,
              onResumeDownload = onResumeDownload,
              onRetryDownload = onRetryDownload,
              onCancelDownload = onCancelDownload,
              onOpenOrPlay = {
                onSaveScroll(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                onOpenOrPlay(file)
              },
              onMoreActions = { onMoreActions(file) }
            )
          }
          item(key = "files_sheet_nav_spacer") {
            Spacer(modifier = Modifier.navigationBarsPadding())
          }
        }
      }
    }
    }
  }
}

@Composable
internal fun SearchableDownloadFormatDialog(
  downloadableFiles: List<ArchiveFile>,
  onSelectFile: (ArchiveFile) -> Unit,
  onDismiss: () -> Unit
) {
  var query by remember { mutableStateOf("") }
  val indexed by produceState(
    initialValue = remember(downloadableFiles) {
      if (downloadableFiles.size <= 300) buildFileIndex(downloadableFiles) else emptyList()
    },
    key1 = downloadableFiles
  ) {
    value = if (downloadableFiles.size <= 300) {
      buildFileIndex(downloadableFiles)
    } else {
      withContext(Dispatchers.Default) { buildFileIndex(downloadableFiles) }
    }
  }

  val filtered by remember(indexed, downloadableFiles, query) {
    derivedStateOf {
      if (query.isBlank()) {
        downloadableFiles
      } else if (indexed.isNotEmpty()) {
        filterIndexedFiles(indexed, query)
      } else {
        val q = query.trim().lowercase(Locale.ROOT)
        downloadableFiles.filter { f ->
          f.name.lowercase(Locale.ROOT).contains(q) ||
            f.format.lowercase(Locale.ROOT).contains(q) ||
            (f.title?.lowercase(Locale.ROOT)?.contains(q) == true)
        }
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (downloadableFiles.size > 8) "Download Format (${downloadableFiles.size})" else "Download Format"
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (downloadableFiles.size > 8) {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search filename or format…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
              if (query.isNotEmpty()) {
                IconButton(onClick = { query = "" }) {
                  Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("download_picker_search_input")
          )
        }

        if (filtered.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(120.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = "No formats match \"$query\".",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .height(300.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(
              items = filtered,
              key = { it.name },
              contentType = { "download_option" }
            ) { f ->
              OutlinedButton(
                onClick = { onSelectFile(f) },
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
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    }
  )
}
