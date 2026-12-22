package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.HighlightColor
import com.example.core.ReaderHighlight
import com.example.core.ReaderHighlightsStore
import com.example.database.ReadingProgressEntity
import com.example.reader.AnnotationTool
import com.example.reader.BookAnnotations
import com.example.reader.DrawingStroke
import com.example.reader.PdfDocumentEngine
import com.example.reader.ReaderAnnotationStore
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.ui.components.ANNOTATION_PALETTE_COLORS
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ReaderAnnotationToolbar
import com.example.ui.components.ReaderDrawingOverlay
import com.example.ui.components.SheetScrollContainer
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private enum class PdfFilterMode(val label: String) {
  NORMAL("Normal"),
  SEPIA("Sepia"),
  NIGHT("Night")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderScreen(
  identifier: String,
  itemTitle: String,
  fileName: String,
  localFilePath: String?,
  thumbnailUrl: String,
  libraryRepository: LibraryRepository,
  settingsDataStore: SettingsDataStore? = null,
  keepScreenAwake: Boolean = true,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val engine = remember { PdfDocumentEngine() }

  val activity = remember(context) {
    var ctx: Context = context
    while (ctx is ContextWrapper) {
      if (ctx is Activity) break
      ctx = ctx.baseContext
    }
    ctx as? Activity
  }
  DisposableEffect(keepScreenAwake, activity) {
    val window = activity?.window
    if (keepScreenAwake) {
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
  var loadingMessage by remember { mutableStateOf("Preparing PDF document…") }
  var loadingPercent by remember { mutableIntStateOf(0) }
  var loadingBytes by remember { mutableLongStateOf(0L) }
  var loadingTotalBytes by remember { mutableLongStateOf(-1L) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  var pageCount by remember { mutableIntStateOf(0) }
  var currentPage by remember { mutableIntStateOf(0) }
  var zoom by remember { mutableFloatStateOf(1f) }
  var continuousScroll by remember { mutableStateOf(true) }
  var fullscreen by remember { mutableStateOf(false) }
  var filterMode by remember { mutableStateOf(PdfFilterMode.NORMAL) }
  var toastMsg by remember { mutableStateOf<String?>(null) }
  var showAnnotationSheet by remember { mutableStateOf(false) }
  var showNoteDialog by remember { mutableStateOf(false) }
  var showDrawToolbar by remember { mutableStateOf(false) }
  var annotationTab by remember { mutableIntStateOf(0) }

  // Freehand drawing state persisted locally per book/file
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

  val strokesByPage = remember(annotations.strokes) {
    annotations.strokes.groupBy { it.pageOrChapter }
  }
  val currentPageStrokes = strokesByPage[currentPage].orEmpty()
  val drawnPageCounts = remember(strokesByPage) {
    strokesByPage.entries.sortedBy { it.key }.map { it.key to it.value.size }
  }

  val itemBookmarks by libraryRepository.observeBookmarksForItem(identifier)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val pdfBookmarks = remember(itemBookmarks, fileName) {
    itemBookmarks.filter { it.fileName == fileName }.sortedBy { it.pageOrChapter }
  }

  val prefsState = settingsDataStore?.preferences?.collectAsStateWithLifecycle(initialValue = null)?.value
  val rawHighlightsJson = prefsState?.readerHighlightsJson ?: "{}"
  val pageNotes = remember(rawHighlightsJson, identifier, fileName) {
    ReaderHighlightsStore.highlightsFor(rawHighlightsJson, identifier, fileName)
      .sortedBy { it.pageOrChapter }
  }
  val currentPageNote = remember(pageNotes, currentPage) {
    pageNotes.firstOrNull { it.pageOrChapter == currentPage }
  }

  val colorFilter = remember(filterMode) {
    when (filterMode) {
      PdfFilterMode.NORMAL -> null
      PdfFilterMode.SEPIA -> ColorFilter.colorMatrix(
        ColorMatrix(
          floatArrayOf(
            0.96f, 0.04f, 0f, 0f, 10f,
            0.03f, 0.89f, 0.03f, 0f, 2f,
            0f, 0.03f, 0.72f, 0f, -12f,
            0f, 0f, 0f, 1f, 0f
          )
        )
      )
      PdfFilterMode.NIGHT -> ColorFilter.colorMatrix(
        ColorMatrix(
          floatArrayOf(
            -0.88f, 0f, 0f, 0f, 232f,
            0f, -0.88f, 0f, 0f, 228f,
            0f, 0f, -0.86f, 0f, 222f,
            0f, 0f, 0f, 1f, 0f
          )
        )
      )
    }
  }

  DisposableEffect(Unit) {
    onDispose { engine.close() }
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
    loadingMessage = "Fetching PDF from Internet Archive…"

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
          "Downloading PDF ($pct%)…"
        } else {
          "Downloading PDF…"
        }
      }
    )
    fileRes.fold(
      onSuccess = { f ->
        loadingPercent = 95
        loadingBytes = 0L
        loadingTotalBytes = -1L
        loadingMessage = "Rendering PDF pages…"
        engine.open(f).fold(
          onSuccess = { count ->
            pageCount = count
            currentPage = (saved?.currentPageOrChapter ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0))
            isLoading = false
          },
          onFailure = { err ->
            errorMsg = err.message ?: "Unable to render PDF."
            isLoading = false
          }
        )
      },
      onFailure = { err ->
        errorMsg = err.message ?: "Unable to load PDF."
        isLoading = false
      }
    )
  }

  LaunchedEffect(currentPage, pageCount) {
    if (pageCount > 0) {
      libraryRepository.saveReadingProgress(
        ReadingProgressEntity(
          identifier = identifier,
          itemTitle = itemTitle,
          fileName = fileName,
          format = "PDF",
          currentPageOrChapter = currentPage,
          totalPagesOrChapters = pageCount,
          scrollOffset = 0,
          progressPercent = ((currentPage + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f),
          thumbnailUrl = thumbnailUrl
        )
      )
    }
  }

  val surfaceBackdrop = when (filterMode) {
    PdfFilterMode.SEPIA -> Color(0xFF2B241C)
    PdfFilterMode.NIGHT -> Color(0xFF0E1013)
    PdfFilterMode.NORMAL -> Color(0xFF1A1C20)
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = surfaceBackdrop,
    topBar = {
      if (!fullscreen) {
        TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
          ),
          title = {
            Column {
              Text(
                itemTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
              )
              if (pageCount > 0) {
                Text(
                  "Page ${currentPage + 1} of $pageCount • ${filterMode.label}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          },
          navigationIcon = {
            IconButton(onClick = onBack) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit Reader")
            }
          },
          actions = {
            IconButton(
              onClick = {
                showDrawToolbar = !showDrawToolbar
                if (!showDrawToolbar) activeTool = AnnotationTool.READ
                else if (activeTool == AnnotationTool.READ) activeTool = AnnotationTool.HIGHLIGHTER
              },
              modifier = Modifier.testTag("pdf_draw_toggle_btn")
            ) {
              Icon(
                imageVector = Icons.Default.Draw,
                contentDescription = "Draw or highlight with pen",
                tint = if (showDrawToolbar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
              )
            }
            if (settingsDataStore != null) {
              IconButton(
                onClick = { showNoteDialog = true },
                modifier = Modifier.testTag("pdf_highlight_btn")
              ) {
                Icon(
                  imageVector = Icons.Default.StickyNote2,
                  contentDescription = "Add page note",
                  tint = currentPageNote?.highlightColor?.color ?: MaterialTheme.colorScheme.onSurface
                )
              }
            }
            IconButton(onClick = {
              filterMode = when (filterMode) {
                PdfFilterMode.NORMAL -> PdfFilterMode.SEPIA
                PdfFilterMode.SEPIA -> PdfFilterMode.NIGHT
                PdfFilterMode.NIGHT -> PdfFilterMode.NORMAL
              }
              toastMsg = "${filterMode.label} reading mode"
            }) {
              Icon(
                imageVector = Icons.Default.ColorLens,
                contentDescription = "Cycle reading filter (${filterMode.label})",
                tint = if (filterMode != PdfFilterMode.NORMAL) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
              )
            }
            IconButton(onClick = { showAnnotationSheet = true }, modifier = Modifier.testTag("pdf_bookmarks_btn")) {
              Icon(
                imageVector = if (pdfBookmarks.isNotEmpty() || pageNotes.isNotEmpty() || drawnPageCounts.isNotEmpty()) {
                  Icons.Default.Bookmark
                } else {
                  Icons.Default.BookmarkAdd
                },
                contentDescription = "Bookmarks, Notes & Drawings",
                tint = if (pdfBookmarks.isNotEmpty() || pageNotes.isNotEmpty() || drawnPageCounts.isNotEmpty()) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurface
                }
              )
            }
            IconButton(onClick = { fullscreen = true }) {
              Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen")
            }
          }
        )
      }
    },
    bottomBar = {
      if (!fullscreen && pageCount > 0 && !showDrawToolbar) {
        Surface(
          shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
          tonalElevation = 8.dp,
          color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically
            ) {
              IconButton(onClick = { if (currentPage > 0) currentPage-- }, enabled = currentPage > 0) {
                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous page")
              }
              Slider(
                value = currentPage.toFloat(),
                onValueChange = { currentPage = it.toInt().coerceIn(0, pageCount - 1) },
                valueRange = 0f..(pageCount - 1).coerceAtLeast(1).toFloat(),
                modifier = Modifier.weight(1f)
              )
              IconButton(onClick = { if (currentPage < pageCount - 1) currentPage++ }, enabled = currentPage < pageCount - 1) {
                Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next page")
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically
            ) {
              IconButton(onClick = { continuousScroll = !continuousScroll }) {
                Icon(
                  imageVector = if (continuousScroll) Icons.Default.FitScreen else Icons.Default.ViewDay,
                  contentDescription = if (continuousScroll) "Single page mode" else "Continuous scroll"
                )
              }
              IconButton(onClick = {
                scope.launch {
                  libraryRepository.addBookmark(
                    identifier = identifier,
                    itemTitle = itemTitle,
                    fileName = fileName,
                    positionLabel = "Page ${currentPage + 1} / $pageCount",
                    pageOrChapter = currentPage
                  )
                  toastMsg = "Bookmarked Page ${currentPage + 1}"
                }
              }) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = "Bookmark current page")
              }
              IconButton(onClick = { zoom = (zoom - 0.25f).coerceAtLeast(1f) }) {
                Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out")
              }
              Text(
                text = "${(zoom * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              IconButton(onClick = { zoom = (zoom + 0.25f).coerceAtMost(3f) }) {
                Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in")
              }
            }
          }
        }
      }
    }
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .background(surfaceBackdrop)
        .padding(innerPadding)
    ) {
      val renderWidthPx = with(LocalDensity.current) { maxWidth.toPx().toInt().coerceAtLeast(640) }
      val noteMap = remember(pageNotes) { pageNotes.associateBy { it.pageOrChapter } }

      when {
        isLoading -> ReaderProgressCard(
          title = loadingMessage,
          progressPercent = loadingPercent,
          downloadedBytes = loadingBytes,
          totalBytes = loadingTotalBytes,
          modifier = Modifier.fillMaxSize()
        )
        errorMsg != null -> ErrorStateView(message = errorMsg.orEmpty(), onRetry = { retryKey++ })
        pageCount == 0 -> ErrorStateView(message = "PDF contains no pages.")
        continuousScroll -> {
          val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage)
          LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex }
              .distinctUntilChanged()
              .collect { currentPage = it }
          }
          LaunchedEffect(currentPage) {
            if (kotlin.math.abs(listState.firstVisibleItemIndex - currentPage) > 1) {
              listState.scrollToItem(currentPage)
            }
          }
          val zoomGestureMod = if (!activeTool.isDrawingTool) {
            Modifier.pointerInput(Unit) {
              detectTransformGestures { _, _, zoomChange, _ ->
                zoom = (zoom * zoomChange).coerceIn(1f, 3.2f)
              }
            }
          } else Modifier

          LazyColumn(
            state = listState,
            userScrollEnabled = !activeTool.isDrawingTool,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer(scaleX = zoom, scaleY = zoom)
              .then(zoomGestureMod)
          ) {
            items(count = pageCount, key = { it }, contentType = { "pdf_page" }) { pageIdx ->
              PdfPageBitmapView(
                engine = engine,
                pageIndex = pageIdx,
                widthPx = renderWidthPx,
                colorFilter = colorFilter,
                noteHighlight = noteMap[pageIdx],
                strokes = strokesByPage[pageIdx].orEmpty(),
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
                }
              )
            }
          }
        }
        else -> {
          val zoomGestureMod = if (!activeTool.isDrawingTool) {
            Modifier.pointerInput(Unit) {
              detectTransformGestures { _, _, zoomChange, _ ->
                zoom = (zoom * zoomChange).coerceIn(1f, 3.2f)
              }
            }
          } else Modifier

          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 12.dp)
              .graphicsLayer(scaleX = zoom, scaleY = zoom)
              .then(zoomGestureMod),
            contentAlignment = Alignment.Center
          ) {
            PdfPageBitmapView(
              engine = engine,
              pageIndex = currentPage,
              widthPx = renderWidthPx,
              colorFilter = colorFilter,
              noteHighlight = noteMap[currentPage],
              strokes = currentPageStrokes,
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
              }
            )
          }
        }
      }

      if (showDrawToolbar && pageCount > 0 && !fullscreen) {
        ReaderAnnotationToolbar(
          activeTool = activeTool,
          activeColorArgb = activeColorArgb,
          strokeWidthFraction = strokeWidthFraction,
          canUndo = currentPageStrokes.isNotEmpty(),
          hasStrokes = currentPageStrokes.isNotEmpty(),
          onToolSelected = { activeTool = it },
          onColorSelected = { activeColorArgb = it },
          onWidthChanged = { strokeWidthFraction = it },
          onUndo = {
            val lastId = currentPageStrokes.lastOrNull()?.id ?: return@ReaderAnnotationToolbar
            persistAnnotations(annotations.copy(strokes = annotations.strokes.filterNot { it.id == lastId }))
          },
          onClearPage = {
            persistAnnotations(annotations.copy(strokes = annotations.strokes.filterNot { it.pageOrChapter == currentPage }))
            toastMsg = "Cleared drawings on page ${currentPage + 1}"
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

      if (fullscreen) {
        IconButton(
          onClick = { fullscreen = false },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(12.dp)
            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
        ) {
          Icon(Icons.Default.FullscreenExit, contentDescription = "Exit fullscreen", tint = Color.White)
        }
      }

      AnimatedVisibility(
        visible = toastMsg != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(12.dp)
      ) {
        LaunchedEffect(toastMsg) {
          if (toastMsg != null) {
            delay(1800L)
            toastMsg = null
          }
        }
        Surface(color = Color.Black.copy(alpha = 0.78f), shape = RoundedCornerShape(99.dp)) {
          Text(
            text = toastMsg.orEmpty(),
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
          )
        }
      }
    }

    if (showNoteDialog && settingsDataStore != null) {
      var selectedColor by remember { mutableStateOf(currentPageNote?.highlightColor ?: HighlightColor.YELLOW) }
      var note by remember { mutableStateOf(currentPageNote?.note ?: "") }
      AlertDialog(
        onDismissRequest = { showNoteDialog = false },
        title = { Text("Note for Page ${currentPage + 1}") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              "Pin a quote or study note to this page. For marking directly over text, tap the Pen icon in the top bar.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              HighlightColor.entries.forEach { hc ->
                val selected = selectedColor == hc
                Box(
                  modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { selectedColor = hc },
                  contentAlignment = Alignment.Center
                ) {
                  Box(
                    modifier = Modifier
                      .size(if (selected) 30.dp else 24.dp)
                      .clip(CircleShape)
                      .background(hc.color)
                      .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Black.copy(alpha = 0.2f),
                        shape = CircleShape
                      )
                  )
                }
              }
            }
            OutlinedTextField(
              value = note,
              onValueChange = { note = it },
              label = { Text("Quote or note") },
              placeholder = { Text("Write a key quote or reminder…") },
              maxLines = 4,
              modifier = Modifier.fillMaxWidth()
            )
          }
        },
        confirmButton = {
          Button(onClick = {
            scope.launch {
              val h = ReaderHighlight(
                id = currentPageNote?.id ?: UUID.randomUUID().toString(),
                pageOrChapter = currentPage,
                snippet = "Page ${currentPage + 1}",
                colorId = selectedColor.id,
                note = note.trim()
              )
              val nextJson = ReaderHighlightsStore.addHighlight(rawHighlightsJson, identifier, fileName, h)
              settingsDataStore.setReaderHighlightsJson(nextJson)
              toastMsg = "Note saved on page ${currentPage + 1}"
            }
            showNoteDialog = false
          }) {
            Text("Save")
          }
        },
        dismissButton = {
          Row {
            if (currentPageNote != null) {
              TextButton(onClick = {
                scope.launch {
                  val nextJson = ReaderHighlightsStore.removeHighlight(rawHighlightsJson, identifier, fileName, currentPageNote.id)
                  settingsDataStore.setReaderHighlightsJson(nextJson)
                  toastMsg = "Note removed"
                }
                showNoteDialog = false
              }) { Text("Remove") }
            }
            TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
          }
        }
      )
    }

    if (showAnnotationSheet) {
      ModalBottomSheet(onDismissRequest = { showAnnotationSheet = false }) {
        SheetScrollContainer { sheetScrollModifier ->
        Column(modifier = sheetScrollModifier.fillMaxWidth().padding(bottom = 24.dp)) {
          TabRow(selectedTabIndex = annotationTab) {
            Tab(selected = annotationTab == 0, onClick = { annotationTab = 0 }, text = { Text("Marks (${pdfBookmarks.size})") })
            Tab(selected = annotationTab == 1, onClick = { annotationTab = 1 }, text = { Text("Notes (${pageNotes.size})") })
            Tab(selected = annotationTab == 2, onClick = { annotationTab = 2 }, text = { Text("Drawn (${drawnPageCounts.size})") })
          }
          Spacer(Modifier.height(10.dp))

          when (annotationTab) {
            0 -> if (pdfBookmarks.isEmpty()) {
              Text(
                "No bookmarks yet. Tap the bookmark icon below to save a page.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
              )
            } else {
              LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(320.dp)
              ) {
                items(pdfBookmarks, key = { it.id }, contentType = { "pdf_bookmark" }) { bm ->
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        currentPage = bm.pageOrChapter.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                        showAnnotationSheet = false
                      }
                  ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                      Spacer(Modifier.width(10.dp))
                      Text(bm.positionLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                      IconButton(onClick = { scope.launch { libraryRepository.deleteBookmark(bm.id) } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(18.dp))
                      }
                    }
                  }
                }
              }
            }
            1 -> if (pageNotes.isEmpty()) {
              Text(
                "No notes yet. Use the note icon in the top bar to attach a quote or reminder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
              )
            } else {
              LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(320.dp)
              ) {
                items(pageNotes, key = { it.id }, contentType = { "pdf_note" }) { h ->
                  Surface(
                    color = h.highlightColor.color.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        currentPage = h.pageOrChapter.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                        showAnnotationSheet = false
                      }
                  ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                      Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(h.highlightColor.color))
                      Spacer(Modifier.width(10.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text("Page ${h.pageOrChapter + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        if (h.note.isNotBlank()) {
                          Text(h.note, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                      }
                      if (settingsDataStore != null) {
                        IconButton(onClick = {
                          scope.launch {
                            val nextJson = ReaderHighlightsStore.removeHighlight(rawHighlightsJson, identifier, fileName, h.id)
                            settingsDataStore.setReaderHighlightsJson(nextJson)
                          }
                        }) {
                          Icon(Icons.Default.Delete, contentDescription = "Delete note", modifier = Modifier.size(18.dp))
                        }
                      }
                    }
                  }
                }
              }
            }
            2 -> if (drawnPageCounts.isEmpty()) {
              Text(
                "No drawings yet. Tap the Pen icon in the top bar to draw, circle, or highlight right on any page.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
              )
            } else {
              LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(320.dp)
              ) {
                items(drawnPageCounts, key = { "drawn_${it.first}" }, contentType = { "pdf_drawn_page" }) { (pg, count) ->
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        currentPage = pg.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                        showAnnotationSheet = false
                      }
                  ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Default.Draw, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                      Spacer(Modifier.width(10.dp))
                      Text("Page ${pg + 1} • $count strokes", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                      IconButton(onClick = {
                        persistAnnotations(annotations.copy(strokes = annotations.strokes.filterNot { it.pageOrChapter == pg }))
                      }) {
                        Icon(Icons.Default.Delete, contentDescription = "Clear drawings on page ${pg + 1}", modifier = Modifier.size(18.dp))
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
    }
  }
}

@Composable
private fun PdfPageBitmapView(
  engine: PdfDocumentEngine,
  pageIndex: Int,
  widthPx: Int,
  colorFilter: ColorFilter?,
  noteHighlight: ReaderHighlight?,
  strokes: List<DrawingStroke>,
  activeTool: AnnotationTool,
  activeColorArgb: Long,
  activeStrokeWidthFraction: Float,
  onStrokeCompleted: (DrawingStroke) -> Unit,
  onEraseStrokeIds: (Set<String>) -> Unit
) {
  var bitmap by remember(pageIndex, widthPx) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(pageIndex, widthPx) {
    bitmap = engine.renderPage(pageIndex, widthPx)
  }

  Surface(
    shape = RoundedCornerShape(8.dp),
    shadowElevation = 2.dp,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column {
      if (noteHighlight != null && noteHighlight.note.isNotBlank()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(noteHighlight.highlightColor.color.copy(alpha = 0.22f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(Icons.Default.StickyNote2, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF1F2937))
          Text(
            text = noteHighlight.note,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF1F2937),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      val bmp = bitmap
      if (bmp != null) {
        Box(modifier = Modifier.fillMaxWidth()) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "PDF Page ${pageIndex + 1}",
            contentScale = ContentScale.FillWidth,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxWidth()
          )
          ReaderDrawingOverlay(
            pageOrChapter = pageIndex,
            strokes = strokes,
            activeTool = activeTool,
            activeColorArgb = activeColorArgb,
            activeStrokeWidthFraction = activeStrokeWidthFraction,
            onStrokeCompleted = onStrokeCompleted,
            onEraseStrokeIds = onEraseStrokeIds,
            modifier = Modifier.matchParentSize()
          )
        }
      } else {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(420.dp)
            .background(Color.White),
          contentAlignment = Alignment.Center
        ) {
          Text("Rendering page ${pageIndex + 1}…", color = Color.Gray)
        }
      }
    }
  }
}
