package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
  var showAppearanceSheet by remember { mutableStateOf(false) }
  var bookmarkMsg by remember { mutableStateOf<String?>(null) }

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
          containerColor = bgColor,
          titleContentColor = textColor,
          navigationIconContentColor = textColor,
          actionIconContentColor = textColor
        ),
        title = {
          Column {
            Text(loadedBook?.title ?: itemTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (loadedBook != null) {
              Text(
                text = "Chapter ${chapterIndex + 1} / ${loadedBook.chapters.size}",
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.72f)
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
          IconButton(onClick = { showTocSheet = true }) {
            Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Table of Contents")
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
              bookmarkMsg = "Saved bookmark: ${ch.title}"
            }
          }) {
            Icon(Icons.Default.BookmarkAdd, contentDescription = "Bookmark Chapter")
          }
        }
      )
    },
    bottomBar = {
      if (loadedBook != null && loadedBook.chapters.isNotEmpty()) {
        BottomAppBar(containerColor = bgColor) {
          Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
              progress = { (chapterIndex + 1).toFloat() / loadedBook.chapters.size.toFloat() },
              modifier = Modifier.fillMaxWidth()
            )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              IconButton(
                onClick = { if (chapterIndex > 0) chapterIndex-- },
                enabled = chapterIndex > 0
              ) {
                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous chapter", tint = textColor)
              }
              Text(
                text = loadedBook.chapters[chapterIndex].title,
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
              )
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
    when {
      isLoading -> LoadingStateView("Opening EPUB book…", modifier = Modifier.padding(innerPadding))
      errorMsg != null -> ErrorStateView(message = errorMsg.orEmpty(), onRetry = onBack, modifier = Modifier.padding(innerPadding))
      loadedBook != null -> {
        val chapter = loadedBook.chapters[chapterIndex]
        val listState = rememberLazyListState()
        LaunchedEffect(chapterIndex) {
          listState.scrollToItem(0)
        }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .padding(innerPadding)
        ) {
          if (bookmarkMsg != null) {
            LaunchedEffect(bookmarkMsg) {
              kotlinx.coroutines.delay(1800L)
              bookmarkMsg = null
            }
            Text(
              text = bookmarkMsg.orEmpty(),
              color = MaterialTheme.colorScheme.primary,
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
          }

          SelectionContainer {
            LazyColumn(
              state = listState,
              contentPadding = PaddingValues(horizontal = 22.dp, vertical = 18.dp),
              verticalArrangement = Arrangement.spacedBy(preferences.readerParagraphSpacingDp.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              item {
                Text(
                  text = chapter.title,
                  fontFamily = activeFont,
                  fontSize = (preferences.readerFontSizeSp + 6).sp,
                  fontWeight = FontWeight.SemiBold,
                  color = textColor
                )
                Spacer(Modifier.height(8.dp))
              }
              items(chapter.blocks) { block ->
                Text(
                  text = block.text,
                  fontFamily = activeFont,
                  fontSize = if (block.isHeading) (preferences.readerFontSizeSp + 3).sp else preferences.readerFontSizeSp.sp,
                  lineHeight = (preferences.readerFontSizeSp * preferences.readerLineSpacing).sp,
                  fontWeight = if (block.isHeading) FontWeight.SemiBold else FontWeight.Normal,
                  fontStyle = if (block.isQuote) FontStyle.Italic else FontStyle.Normal,
                  color = if (block.isQuote) textColor.copy(alpha = 0.85f) else textColor,
                  modifier = if (block.isQuote) Modifier.padding(start = 14.dp) else Modifier
                )
              }
            }
          }
        }
      }
    }

    if (showTocSheet && loadedBook != null) {
      ModalBottomSheet(onDismissRequest = { showTocSheet = false }) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text("Table of Contents", style = MaterialTheme.typography.titleLarge)
          Spacer(Modifier.height(10.dp))
          LazyColumn(modifier = Modifier.height(360.dp)) {
            items(loadedBook.chapters, key = { it.index }) { ch ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    chapterIndex = ch.index
                    showTocSheet = false
                  }
                  .padding(vertical = 12.dp, horizontal = 6.dp),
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
