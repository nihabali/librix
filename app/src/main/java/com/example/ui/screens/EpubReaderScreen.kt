package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.HighlightColor
import com.example.core.ReaderHighlight
import com.example.core.ReaderHighlightsStore
import com.example.database.ReadingProgressEntity
import com.example.domain.model.AppPreferences
import com.example.domain.model.ReaderTheme
import com.example.domain.model.ReadingFontFamily
import com.example.reader.EpubBook
import com.example.reader.EpubParser
import com.example.reader.PdfDocumentEngine
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.theme.InstrumentSerifFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PlusJakartaSansFamily
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpubReaderScreen(
  identifier: String,
  itemTitle: String,
  fileName: String,
  localFilePath: String?,
  thumbnailUrl: String,
  preferences: AppPreferences,
  settingsDataStore: SettingsDataStore,
  libraryRepository: LibraryRepository,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var isLoading by remember { mutableStateOf(true) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var book by remember { mutableStateOf<EpubBook?>(null) }
  var chapterIndex by remember { mutableIntStateOf(0) }
  var showTocSheet by remember { mutableStateOf(false) }
  var tocTab by remember { mutableIntStateOf(0) }
  var showAppearanceSheet by remember { mutableStateOf(false) }
  var toastMsg by remember { mutableStateOf<String?>(null) }
  var highlightTarget by remember { mutableStateOf<Pair<Int, String>?>(null) }

  val itemBookmarks by libraryRepository.observeBookmarksForItem(identifier)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val epubBookmarks = remember(itemBookmarks, fileName) {
    itemBookmarks.filter { it.fileName == fileName }.sortedBy { it.pageOrChapter }
  }

  val allHighlights = remember(preferences.readerHighlightsJson, identifier, fileName) {
    ReaderHighlightsStore.highlightsFor(preferences.readerHighlightsJson, identifier, fileName)
      .sortedWith(compareBy({ it.pageOrChapter }, { it.blockIndex }))
  }
  val chapterHighlightsMap = remember(allHighlights, chapterIndex) {
    allHighlights.filter { it.pageOrChapter == chapterIndex }.associateBy { it.blockIndex }
  }

  LaunchedEffect(identifier, fileName) {
    isLoading = true
    errorMsg = null
    val saved = libraryRepository.getReadingProgress(identifier, fileName)
    val fileRes = PdfDocumentEngine.resolveOrCacheRemoteFile(context, identifier, fileName, localFilePath)
    fileRes.fold(
      onSuccess = { f ->
        EpubParser.parse(f).fold(
          onSuccess = { parsed ->
            book = parsed
            chapterIndex = (saved?.currentPageOrChapter ?: 0)
              .coerceIn(0, (parsed.chapters.size - 1).coerceAtLeast(0))
            isLoading = false
          },
          onFailure = { err ->
            errorMsg = err.message ?: "Unable to parse EPUB book."
            isLoading = false
          }
        )
      },
      onFailure = { err ->
        errorMsg = err.message ?: "Unable to download EPUB."
        isLoading = false
      }
    )
  }

  val loadedBook = book
  LaunchedEffect(chapterIndex, loadedBook) {
    if (loadedBook != null && loadedBook.chapters.isNotEmpty()) {
      libraryRepository.saveReadingProgress(
        ReadingProgressEntity(
          identifier = identifier,
          itemTitle = itemTitle,
          fileName = fileName,
          format = "EPUB",
          currentPageOrChapter = chapterIndex,
          totalPagesOrChapters = loadedBook.chapters.size,
          scrollOffset = 0,
          progressPercent = ((chapterIndex + 1).toFloat() / loadedBook.chapters.size.toFloat()).coerceIn(0f, 1f),
          thumbnailUrl = thumbnailUrl
        )
      )
    }
  }

  val bgColor = Color(preferences.readerTheme.bgHex)
  val textColor = Color(preferences.readerTheme.textHex)
  val activeFont = when (preferences.readerFontFamily) {
    ReadingFontFamily.SERIF -> InstrumentSerifFamily
    ReadingFontFamily.SANS -> PlusJakartaSansFamily
    ReadingFontFamily.MONO -> JetBrainsMonoFamily
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = bgColor,
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = bgColor.copy(alpha = 0.96f),
          titleContentColor = textColor,
          navigationIconContentColor = textColor,
          actionIconContentColor = textColor
        ),
        title = {
          Column {
            Text(loadedBook?.title ?: itemTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            if (loadedBook != null) {
              Text(
                text = "Chapter ${chapterIndex + 1} / ${loadedBook.chapters.size} • Tap text to highlight",
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(onClick = { showTocSheet = true }, modifier = Modifier.testTag("epub_toc_btn")) {
            Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Chapters, Bookmarks & Highlights")
          }
          IconButton(onClick = { showAppearanceSheet = true }) {
            Icon(Icons.Default.FormatSize, contentDescription = "Typography and Theme")
          }
          IconButton(onClick = {
            val ch = loadedBook?.chapters?.getOrNull(chapterIndex) ?: return@IconButton
            scope.launch {
              libraryRepository.addBookmark(
                identifier = identifier,
                itemTitle = itemTitle,
                fileName = fileName,
                positionLabel = ch.title,
                pageOrChapter = chapterIndex
              )
              toastMsg = "Bookmarked: ${ch.title}"
            }
          }) {
            Icon(Icons.Default.BookmarkAdd, contentDescription = "Bookmark Chapter")
          }
        }
      )
    },
    bottomBar = {
      if (loadedBook != null && loadedBook.chapters.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
          color = bgColor.copy(alpha = 0.96f),
          border = BorderStroke(1.dp, textColor.copy(alpha = 0.10f)),
          shadowElevation = 6.dp
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            LinearProgressIndicator(
              progress = { (chapterIndex + 1).toFloat() / loadedBook.chapters.size.toFloat() },
              modifier = Modifier.fillMaxWidth().height(3.dp)
            )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              IconButton(
                onClick = { if (chapterIndex > 0) chapterIndex-- },
                enabled = chapterIndex > 0
              ) {
                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous chapter", tint = textColor)
              }
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
              ) {
                Text(
                  text = loadedBook.chapters[chapterIndex].title,
                  style = MaterialTheme.typography.labelLarge,
                  color = textColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "${(((chapterIndex + 1).toFloat() / loadedBook.chapters.size.toFloat()) * 100).toInt()}% completed",
                  style = MaterialTheme.typography.labelSmall,
                  color = textColor.copy(alpha = 0.62f)
                )
              }
              IconButton(
                onClick = { if (chapterIndex < loadedBook.chapters.lastIndex) chapterIndex++ },
                enabled = chapterIndex < loadedBook.chapters.lastIndex
              ) {
                Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next chapter", tint = textColor)
              }
            }
          }
        }
      }
    }
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(bgColor)
        .padding(innerPadding)
    ) {
      when {
        isLoading -> LoadingStateView("Opening EPUB book…")
        errorMsg != null -> ErrorStateView(message = errorMsg.orEmpty(), onRetry = onBack)
        loadedBook != null -> {
          val chapter = loadedBook.chapters[chapterIndex]
          val listState = rememberLazyListState()
          LaunchedEffect(chapterIndex) {
            listState.scrollToItem(0)
          }

          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(preferences.readerParagraphSpacingDp.dp),
            modifier = Modifier.fillMaxSize()
          ) {
            item(key = "chapter_title_${chapterIndex}") {
              Text(
                text = chapter.title,
                fontFamily = activeFont,
                fontSize = (preferences.readerFontSizeSp + 6).sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor
              )
              Spacer(Modifier.height(8.dp))
            }
            itemsIndexed(chapter.blocks, key = { idx, _ -> "${chapterIndex}_$idx" }) { idx, block ->
              val hl = chapterHighlightsMap[idx]
              val hlBg = hl?.highlightColor?.color?.copy(alpha = if (preferences.readerTheme == ReaderTheme.DARK) 0.30f else 0.42f)
                ?: Color.Transparent
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .background(hlBg)
                  .clickable { highlightTarget = idx to block.text }
                  .padding(horizontal = if (hl != null) 8.dp else 0.dp, vertical = if (hl != null) 6.dp else 0.dp)
              ) {
                Text(
                  text = block.text,
                  fontFamily = activeFont,
                  fontSize = if (block.isHeading) (preferences.readerFontSizeSp + 3).sp else preferences.readerFontSizeSp.sp,
                  lineHeight = (preferences.readerFontSizeSp * preferences.readerLineSpacing).sp,
                  fontWeight = if (block.isHeading) FontWeight.SemiBold else FontWeight.Normal,
                  fontStyle = if (block.isQuote) FontStyle.Italic else FontStyle.Normal,
                  color = if (block.isQuote) textColor.copy(alpha = 0.85f) else textColor,
                  modifier = if (block.isQuote) Modifier.padding(start = 12.dp) else Modifier
                )
                if (hl != null && hl.note.isNotBlank()) {
                  Spacer(Modifier.height(4.dp))
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Highlight, contentDescription = null, modifier = Modifier.size(13.dp), tint = textColor.copy(alpha = 0.75f))
                    Text(
                      text = hl.note,
                      style = MaterialTheme.typography.labelSmall,
                      color = textColor.copy(alpha = 0.78f),
                      fontStyle = FontStyle.Italic
                    )
                  }
                }
              }
            }
          }
        }
      }

      AnimatedVisibility(
        visible = toastMsg != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 12.dp)
      ) {
        LaunchedEffect(toastMsg) {
          if (toastMsg != null) {
            delay(1800L)
            toastMsg = null
          }
        }
        Surface(color = Color.Black.copy(alpha = 0.80f), shape = RoundedCornerShape(99.dp)) {
          Text(
            text = toastMsg.orEmpty(),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
          )
        }
      }
    }

    // Highlight picker dialog when tapping any paragraph
    highlightTarget?.let { (bIdx, blockText) ->
      val existing = chapterHighlightsMap[bIdx]
      var chosenColor by remember(bIdx) { mutableStateOf(existing?.highlightColor ?: HighlightColor.YELLOW) }
      var note by remember(bIdx) { mutableStateOf(existing?.note ?: "") }
      AlertDialog(
        onDismissRequest = { highlightTarget = null },
        title = { Text(if (existing != null) "Edit Highlight" else "Highlight Passage") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              text = "\"${blockText.take(120)}${if (blockText.length > 120) "…" else ""}\"",
              style = MaterialTheme.typography.bodySmall,
              fontStyle = FontStyle.Italic,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              HighlightColor.entries.forEach { hc ->
                val selected = chosenColor == hc
                Box(
                  modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(hc.color)
                    .border(
                      width = if (selected) 3.dp else 1.dp,
                      color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Black.copy(alpha = 0.2f),
                      shape = CircleShape
                    )
                    .clickable { chosenColor = hc }
                )
              }
            }
            OutlinedTextField(
              value = note,
              onValueChange = { note = it },
              label = { Text("Note (optional)") },
              maxLines = 3,
              modifier = Modifier.fillMaxWidth()
            )
          }
        },
        confirmButton = {
          Button(onClick = {
            scope.launch {
              val h = ReaderHighlight(
                id = existing?.id ?: UUID.randomUUID().toString(),
                pageOrChapter = chapterIndex,
                blockIndex = bIdx,
                snippet = blockText.take(140),
                colorId = chosenColor.id,
                note = note.trim()
              )
              val nextJson = ReaderHighlightsStore.addHighlight(preferences.readerHighlightsJson, identifier, fileName, h)
              settingsDataStore.setReaderHighlightsJson(nextJson)
              toastMsg = "Highlight saved"
            }
            highlightTarget = null
          }) {
            Text("Save")
          }
        },
        dismissButton = {
          Row {
            if (existing != null) {
              TextButton(onClick = {
                scope.launch {
                  val nextJson = ReaderHighlightsStore.removeHighlight(preferences.readerHighlightsJson, identifier, fileName, existing.id)
                  settingsDataStore.setReaderHighlightsJson(nextJson)
                  toastMsg = "Highlight removed"
                }
                highlightTarget = null
              }) { Text("Remove") }
            }
            TextButton(onClick = { highlightTarget = null }) { Text("Cancel") }
          }
        }
      )
    }

    if (showTocSheet && loadedBook != null) {
      ModalBottomSheet(onDismissRequest = { showTocSheet = false }) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
          TabRow(selectedTabIndex = tocTab) {
            Tab(selected = tocTab == 0, onClick = { tocTab = 0 }, text = { Text("Chapters") })
            Tab(selected = tocTab == 1, onClick = { tocTab = 1 }, text = { Text("Marks (${epubBookmarks.size})") })
            Tab(selected = tocTab == 2, onClick = { tocTab = 2 }, text = { Text("Notes (${allHighlights.size})") })
          }
          Spacer(Modifier.height(10.dp))

          when (tocTab) {
            0 -> LazyColumn(modifier = Modifier.height(340.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
              items(loadedBook.chapters, key = { it.index }, contentType = { "epub_chapter" }) { ch ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                      chapterIndex = ch.index
                      showTocSheet = false
                    }
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = "${ch.index + 1}. ${ch.title}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (ch.index == chapterIndex) FontWeight.Bold else FontWeight.Normal,
                    color = if (ch.index == chapterIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                  )
                }
              }
            }
            1 -> if (epubBookmarks.isEmpty()) {
              Text("No bookmarks yet.", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
              LazyColumn(
                modifier = Modifier.height(340.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                items(epubBookmarks, key = { it.id }, contentType = { "epub_bookmark" }) { bm ->
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        chapterIndex = bm.pageOrChapter.coerceIn(0, loadedBook.chapters.lastIndex)
                        showTocSheet = false
                      }
                  ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                      Spacer(Modifier.width(10.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(bm.positionLabel, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Chapter ${bm.pageOrChapter + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                      }
                      IconButton(onClick = { scope.launch { libraryRepository.deleteBookmark(bm.id) } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(18.dp))
                      }
                    }
                  }
                }
              }
            }
            2 -> if (allHighlights.isEmpty()) {
              Text("Tap any paragraph in the book to highlight it with a color and note.", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
              LazyColumn(
                modifier = Modifier.height(340.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                items(allHighlights, key = { it.id }, contentType = { "epub_highlight" }) { h ->
                  Surface(
                    color = h.highlightColor.color.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        chapterIndex = h.pageOrChapter.coerceIn(0, loadedBook.chapters.lastIndex)
                        showTocSheet = false
                      }
                  ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                      Box(
                        modifier = Modifier
                          .size(12.dp)
                          .clip(CircleShape)
                          .background(h.highlightColor.color)
                      )
                      Spacer(Modifier.width(10.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text("Chapter ${h.pageOrChapter + 1}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        Text(h.snippet, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (h.note.isNotBlank()) {
                          Text("Note: ${h.note}", style = MaterialTheme.typography.labelSmall, fontStyle = FontStyle.Italic)
                        }
                      }
                      IconButton(onClick = {
                        scope.launch {
                          val nextJson = ReaderHighlightsStore.removeHighlight(preferences.readerHighlightsJson, identifier, fileName, h.id)
                          settingsDataStore.setReaderHighlightsJson(nextJson)
                        }
                      }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete highlight", modifier = Modifier.size(18.dp))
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

    if (showAppearanceSheet) {
      ModalBottomSheet(onDismissRequest = { showAppearanceSheet = false }) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text("Reader Appearance", style = MaterialTheme.typography.titleLarge)

          Text("Reading Theme", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReaderTheme.entries.forEach { rt ->
              FilterChip(
                selected = preferences.readerTheme == rt,
                onClick = { scope.launch { settingsDataStore.setReaderTheme(rt) } },
                label = { Text(rt.label) }
              )
            }
          }

          Text("Font Family", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReadingFontFamily.entries.forEach { ff ->
              FilterChip(
                selected = preferences.readerFontFamily == ff,
                onClick = { scope.launch { settingsDataStore.setReaderFontFamily(ff) } },
                label = { Text(ff.label) }
              )
            }
          }

          Text("Font Size: ${preferences.readerFontSizeSp} sp", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = preferences.readerFontSizeSp.toFloat(),
            onValueChange = { scope.launch { settingsDataStore.setReaderFontSize(it.toInt()) } },
            valueRange = 13f..30f
          )

          Text("Line Spacing: ${String.format("%.2f", preferences.readerLineSpacing)}x", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = preferences.readerLineSpacing,
            onValueChange = { scope.launch { settingsDataStore.setReaderLineSpacing(it) } },
            valueRange = 1.2f..2.1f
          )

          Text("Paragraph Spacing: ${preferences.readerParagraphSpacingDp} dp", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = preferences.readerParagraphSpacingDp.toFloat(),
            onValueChange = { scope.launch { settingsDataStore.setReaderParagraphSpacing(it.toInt()) } },
            valueRange = 4f..24f
          )
          Spacer(Modifier.height(12.dp))
        }
      }
    }
  }
}
