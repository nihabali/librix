package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.database.ReadingProgressEntity
import com.example.domain.model.AppPreferences
import com.example.domain.model.ReadingFontFamily
import com.example.reader.AnnotationTool
import com.example.reader.BookAnnotations
import com.example.reader.EpubBlock
import com.example.reader.EpubBook
import com.example.reader.EpubParser
import com.example.reader.PdfDocumentEngine
import com.example.reader.ReaderAnnotationStore
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.ui.components.ANNOTATION_PALETTE_COLORS
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ReaderAnnotationToolbar
import com.example.ui.components.ReaderDrawingOverlay
import com.example.ui.theme.InstrumentSerifFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PlusJakartaSansFamily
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

  val activity = remember(context) {
    var ctx: Context = context
    while (ctx is ContextWrapper) {
      if (ctx is Activity) break
      ctx = ctx.baseContext
    }
    ctx as? Activity
  }
  DisposableEffect(preferences.keepScreenAwakeInReader, activity) {
    val window = activity?.window
    if (preferences.keepScreenAwakeInReader) {
      window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  var retryKey by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var loadingMessage by remember { mutableStateOf("Preparing EPUB book…") }
  var loadingPercent by remember { mutableIntStateOf(0) }
  var loadingBytes by remember { mutableLongStateOf(0L) }
  var loadingTotalBytes by remember { mutableLongStateOf(-1L) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  var book by remember { mutableStateOf<EpubBook?>(null) }
  var chapterIndex by remember { mutableIntStateOf(0) }
  var showTocSheet by remember { mutableStateOf(false) }
  var showAppearanceSheet by remember { mutableStateOf(false) }
  var showDrawToolbar by remember { mutableStateOf(false) }
  var toastMsg by remember { mutableStateOf<String?>(null) }
  var highlightTarget by remember { mutableStateOf<Pair<Int, String>?>(null) }

  // Advanced local reading customization
  var extraPaper by remember { mutableStateOf(EpubExtraPaperTheme.DEFAULT) }
  var marginDp by remember { mutableIntStateOf(20) }
  var justifyText by remember { mutableStateOf(true) }
  var dimAmount by remember { mutableFloatStateOf(0f) }

  // Annotation / drawing state persisted via ReaderAnnotationStore
  var annotations by remember { mutableStateOf(BookAnnotations()) }
  var activeTool by remember { mutableStateOf(AnnotationTool.READ) }
  var activeColorArgb by remember { mutableLongStateOf(ANNOTATION_PALETTE_COLORS[0]) }
  var strokeWidthFraction by remember { mutableFloatStateOf(0.008f) }

  fun persistAnnotations(next: BookAnnotations) {
    annotations = next
    scope.launch {
      ReaderAnnotationStore.save(context, identifier, fileName, next)
    }
  }

  val itemBookmarks by libraryRepository.observeBookmarksForItem(identifier)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val epubBookmarks = remember(itemBookmarks, fileName) {
    itemBookmarks.filter { it.fileName == fileName }.sortedBy { it.pageOrChapter }
  }

  val chapterHighlightsByBlock = remember(annotations.textHighlights, chapterIndex) {
    annotations.textHighlights
      .filter { it.pageOrChapter == chapterIndex }
      .groupBy { it.blockIndex }
  }
  val chapterStrokes = remember(annotations.strokes, chapterIndex) {
    annotations.strokes.filter { it.pageOrChapter == chapterIndex }
  }

  LaunchedEffect(identifier, fileName) {
    annotations = ReaderAnnotationStore.load(context, identifier, fileName)
  }

  LaunchedEffect(identifier, fileName, retryKey) {
    isLoading = true
    errorMsg = null
    loadingPercent = 0
    loadingBytes = 0L
    loadingTotalBytes = -1L
    loadingMessage = "Fetching EPUB from Internet Archive…"

    val saved = libraryRepository.getReadingProgress(identifier, fileName)
    val fileRes = PdfDocumentEngine.resolveOrCacheRemoteFile(
      context = context,
      identifier = identifier,
      fileName = fileName,
      localFilePath = localFilePath,
      onProgress = { pct, done, total ->
        loadingPercent = pct
        loadingBytes = done
        loadingTotalBytes = total
        loadingMessage = if (pct in 0..99) {
          "Downloading EPUB ($pct%)…"
        } else {
          "Downloading EPUB…"
        }
      }
    )

    fileRes.fold(
      onSuccess = { f ->
        loadingBytes = 0L
        loadingTotalBytes = -1L
        loadingPercent = 5
        loadingMessage = "Opening EPUB book…"
        EpubParser.parse(
          epubFile = f,
          onProgress = { pct, msg ->
            loadingPercent = pct
            loadingMessage = msg
          }
        ).fold(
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

  val bgColor = if (extraPaper == EpubExtraPaperTheme.DEFAULT) {
    Color(preferences.readerTheme.bgHex)
  } else {
    Color(extraPaper.bgHex)
  }
  val textColor = if (extraPaper == EpubExtraPaperTheme.DEFAULT) {
    Color(preferences.readerTheme.textHex)
  } else {
    Color(extraPaper.textHex)
  }
  val isDarkBg = bgColor.luminance() < 0.35f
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
              val estMin = loadedBook.chapters.getOrNull(chapterIndex)?.estimatedMinutes ?: 1
              Text(
                text = "Ch. ${chapterIndex + 1}/${loadedBook.chapters.size} • ~${estMin} min read",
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
          IconButton(
            onClick = {
              showDrawToolbar = !showDrawToolbar
              if (!showDrawToolbar) activeTool = AnnotationTool.READ
              else if (activeTool == AnnotationTool.READ) activeTool = AnnotationTool.PEN
            },
            modifier = Modifier.testTag("epub_draw_toggle_btn")
          ) {
            Icon(
              Icons.Default.Draw,
              contentDescription = "Draw, underline or highlight with pen",
              tint = if (showDrawToolbar) MaterialTheme.colorScheme.primary else textColor
            )
          }
          IconButton(onClick = { showTocSheet = true }, modifier = Modifier.testTag("epub_toc_btn")) {
            Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Chapters, Search & Notes")
          }
          IconButton(onClick = { showAppearanceSheet = true }, modifier = Modifier.testTag("epub_appearance_btn")) {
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
      if (loadedBook != null && loadedBook.chapters.isNotEmpty() && !showDrawToolbar) {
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
                  text = "${(((chapterIndex + 1).toFloat() / loadedBook.chapters.size.toFloat()) * 100).toInt()}% completed • Tap text to highlight",
                  style = MaterialTheme.typography.labelSmall,
                  color = textColor.copy(alpha = 0.62f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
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
        isLoading -> ReaderProgressCard(
          title = loadingMessage,
          progressPercent = loadingPercent,
          downloadedBytes = loadingBytes,
          totalBytes = loadingTotalBytes,
          modifier = Modifier.fillMaxSize()
        )
        errorMsg != null -> ErrorStateView(
          message = errorMsg.orEmpty(),
          onRetry = { retryKey++ }
        )
        loadedBook != null -> {
          val chapter = loadedBook.chapters[chapterIndex]
          val usePinnedScroll = chapter.blocks.size <= 250

          if (usePinnedScroll) {
            val scrollState = rememberScrollState()
            LaunchedEffect(chapterIndex) {
              scrollState.scrollTo(0)
            }
            Box(
              modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState, enabled = !activeTool.isDrawingTool)
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = marginDp.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(preferences.readerParagraphSpacingDp.dp)
              ) {
                Text(
                  text = chapter.title,
                  fontFamily = activeFont,
                  fontSize = (preferences.readerFontSizeSp + 6).sp,
                  fontWeight = FontWeight.SemiBold,
                  color = textColor
                )
                Spacer(Modifier.height(6.dp))
                chapter.blocks.forEachIndexed { idx, block ->
                  EpubBlockTextItem(
                    block = block,
                    highlights = chapterHighlightsByBlock[idx].orEmpty(),
                    activeFont = activeFont,
                    preferences = preferences,
                    textColor = textColor,
                    isDarkBg = isDarkBg,
                    justifyText = justifyText,
                    clickable = !activeTool.isDrawingTool,
                    onClick = { highlightTarget = idx to block.text }
                  )
                }
                Spacer(Modifier.height(72.dp))
              }

              ReaderDrawingOverlay(
                pageOrChapter = chapterIndex,
                strokes = chapterStrokes,
                activeTool = activeTool,
                activeColorArgb = activeColorArgb,
                activeStrokeWidthFraction = strokeWidthFraction,
                onStrokeCompleted = { stroke ->
                  persistAnnotations(annotations.copy(strokes = annotations.strokes + stroke))
                },
                onEraseStrokeIds = { eraseIds ->
                  persistAnnotations(
                    annotations.copy(strokes = annotations.strokes.filterNot { it.id in eraseIds })
                  )
                },
                modifier = Modifier.matchParentSize()
              )
            }
          } else {
            val listState = rememberLazyListState()
            LaunchedEffect(chapterIndex) { listState.scrollToItem(0) }
            Box(modifier = Modifier.fillMaxSize()) {
              LazyColumn(
                state = listState,
                userScrollEnabled = !activeTool.isDrawingTool,
                contentPadding = PaddingValues(horizontal = marginDp.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(preferences.readerParagraphSpacingDp.dp),
                modifier = Modifier.fillMaxSize()
              ) {
                item(key = "chapter_title_${chapterIndex}", contentType = "chapter_title") {
                  Text(
                    text = chapter.title,
                    fontFamily = activeFont,
                    fontSize = (preferences.readerFontSizeSp + 6).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                  )
                  Spacer(Modifier.height(6.dp))
                }
                itemsIndexed(
                  items = chapter.blocks,
                  key = { idx, _ -> "${chapterIndex}_$idx" },
                  contentType = { _, _ -> "epub_block" }
                ) { idx, block ->
                  EpubBlockTextItem(
                    block = block,
                    highlights = chapterHighlightsByBlock[idx].orEmpty(),
                    activeFont = activeFont,
                    preferences = preferences,
                    textColor = textColor,
                    isDarkBg = isDarkBg,
                    justifyText = justifyText,
                    clickable = !activeTool.isDrawingTool,
                    onClick = { highlightTarget = idx to block.text }
                  )
                }
              }

              ReaderDrawingOverlay(
                pageOrChapter = chapterIndex,
                strokes = chapterStrokes,
                activeTool = activeTool,
                activeColorArgb = activeColorArgb,
                activeStrokeWidthFraction = strokeWidthFraction,
                onStrokeCompleted = { stroke ->
                  persistAnnotations(annotations.copy(strokes = annotations.strokes + stroke))
                },
                onEraseStrokeIds = { eraseIds ->
                  persistAnnotations(
                    annotations.copy(strokes = annotations.strokes.filterNot { it.id in eraseIds })
                  )
                },
                modifier = Modifier.fillMaxSize()
              )
            }
          }
        }
      }

      if (dimAmount > 0.01f) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = dimAmount))
        )
      }

      if (showDrawToolbar && loadedBook != null) {
        ReaderAnnotationToolbar(
          activeTool = activeTool,
          activeColorArgb = activeColorArgb,
          strokeWidthFraction = strokeWidthFraction,
          canUndo = chapterStrokes.isNotEmpty(),
          hasStrokes = chapterStrokes.isNotEmpty(),
          onToolSelected = { activeTool = it },
          onColorSelected = { activeColorArgb = it },
          onWidthChanged = { strokeWidthFraction = it },
          onUndo = {
            val lastId = chapterStrokes.lastOrNull()?.id ?: return@ReaderAnnotationToolbar
            persistAnnotations(annotations.copy(strokes = annotations.strokes.filterNot { it.id == lastId }))
          },
          onClearPage = {
            persistAnnotations(annotations.copy(strokes = annotations.strokes.filterNot { it.pageOrChapter == chapterIndex }))
            toastMsg = "Cleared chapter drawings"
          },
          onDone = {
            activeTool = AnnotationTool.READ
            showDrawToolbar = false
          },
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 12.dp)
        )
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

    highlightTarget?.let { (bIdx, blockText) ->
      InlineTextHighlightDialog(
        chapterIndex = chapterIndex,
        blockIndex = bIdx,
        blockText = blockText,
        existingHighlights = chapterHighlightsByBlock[bIdx].orEmpty(),
        isDarkBg = isDarkBg,
        onSave = { hl ->
          persistAnnotations(annotations.copy(textHighlights = annotations.textHighlights + hl))
          toastMsg = "Text highlighted"
          highlightTarget = null
        },
        onDelete = { id ->
          persistAnnotations(annotations.copy(textHighlights = annotations.textHighlights.filterNot { it.id == id }))
          toastMsg = "Highlight removed"
        },
        onCopied = { toastMsg = "Copied to clipboard" },
        onDismiss = { highlightTarget = null }
      )
    }

    if (showTocSheet && loadedBook != null) {
      EpubTocAndSearchSheet(
        book = loadedBook,
        chapterIndex = chapterIndex,
        bookmarks = epubBookmarks,
        textHighlights = annotations.textHighlights.sortedWith(compareBy({ it.pageOrChapter }, { it.blockIndex })),
        drawingStrokeCount = annotations.strokes.size,
        onSelectChapter = { chapterIndex = it },
        onDeleteBookmark = { bmId -> scope.launch { libraryRepository.deleteBookmark(bmId) } },
        onDeleteHighlight = { hlId ->
          persistAnnotations(annotations.copy(textHighlights = annotations.textHighlights.filterNot { it.id == hlId }))
        },
        onClearAllDrawings = {
          persistAnnotations(annotations.copy(strokes = emptyList()))
          toastMsg = "All drawings cleared"
        },
        onDismiss = { showTocSheet = false }
      )
    }

    if (showAppearanceSheet) {
      EpubAppearanceSheet(
        preferences = preferences,
        extraPaper = extraPaper,
        marginDp = marginDp,
        justifyText = justifyText,
        dimAmount = dimAmount,
        onSelectTheme = { rt -> scope.launch { settingsDataStore.setReaderTheme(rt) } },
        onSelectExtraPaper = { extraPaper = it },
        onSelectFont = { ff -> scope.launch { settingsDataStore.setReaderFontFamily(ff) } },
        onFontSizeChange = { sz -> scope.launch { settingsDataStore.setReaderFontSize(sz) } },
        onLineSpacingChange = { ls -> scope.launch { settingsDataStore.setReaderLineSpacing(ls) } },
        onParagraphSpacingChange = { ps -> scope.launch { settingsDataStore.setReaderParagraphSpacing(ps) } },
        onMarginChange = { marginDp = it },
        onJustifyChange = { justifyText = it },
        onDimChange = { dimAmount = it },
        onDismiss = { showAppearanceSheet = false }
      )
    }
  }
}

@Composable
private fun EpubBlockTextItem(
  block: EpubBlock,
  highlights: List<com.example.reader.TextSpanHighlight>,
  activeFont: androidx.compose.ui.text.font.FontFamily,
  preferences: AppPreferences,
  textColor: Color,
  isDarkBg: Boolean,
  justifyText: Boolean,
  clickable: Boolean,
  onClick: () -> Unit
) {
  val annotated = remember(block.text, highlights, isDarkBg) {
    buildHighlightedAnnotatedString(block.text, highlights, isDarkBg)
  }
  val notes = remember(highlights) {
    highlights.mapNotNull { it.note.takeIf(String::isNotBlank) }
  }
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(6.dp))
      .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier)
      .then(if (block.isQuote) Modifier.padding(start = 12.dp) else Modifier)
  ) {
    Text(
      text = annotated,
      fontFamily = activeFont,
      fontSize = if (block.isHeading) (preferences.readerFontSizeSp + 3).sp else preferences.readerFontSizeSp.sp,
      lineHeight = (preferences.readerFontSizeSp * preferences.readerLineSpacing).sp,
      fontWeight = if (block.isHeading) FontWeight.SemiBold else FontWeight.Normal,
      fontStyle = if (block.isQuote) FontStyle.Italic else FontStyle.Normal,
      textAlign = if (justifyText && !block.isHeading) TextAlign.Justify else TextAlign.Start,
      color = if (block.isQuote) textColor.copy(alpha = 0.85f) else textColor
    )
    if (notes.isNotEmpty()) {
      Spacer(Modifier.height(3.dp))
      notes.forEach { noteText ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(
            Icons.Default.Highlight,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = textColor.copy(alpha = 0.7f)
          )
          Text(
            text = noteText,
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.75f),
            fontStyle = FontStyle.Italic
          )
        }
      }
    }
  }
}
