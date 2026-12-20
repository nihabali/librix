package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Highlight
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
import com.example.reader.PdfDocumentEngine
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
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
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val engine = remember { PdfDocumentEngine() }

  var isLoading by remember { mutableStateOf(true) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var pageCount by remember { mutableIntStateOf(0) }
  var currentPage by remember { mutableIntStateOf(0) }
  var zoom by remember { mutableFloatStateOf(1f) }
  var continuousScroll by remember { mutableStateOf(true) }
  var fullscreen by remember { mutableStateOf(false) }
  var filterMode by remember { mutableStateOf(PdfFilterMode.NORMAL) }
  var toastMsg by remember { mutableStateOf<String?>(null) }
  var showAnnotationSheet by remember { mutableStateOf(false) }
  var showHighlightDialog by remember { mutableStateOf(false) }
  var annotationTab by remember { mutableIntStateOf(0) }

  val itemBookmarks by libraryRepository.observeBookmarksForItem(identifier)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val pdfBookmarks = remember(itemBookmarks, fileName) {
    itemBookmarks.filter { it.fileName == fileName }.sortedBy { it.pageOrChapter }
  }

  val prefsState = settingsDataStore?.preferences?.collectAsStateWithLifecycle(initialValue = null)?.value
  val rawHighlightsJson = prefsState?.readerHighlightsJson ?: "{}"
  val pageHighlights = remember(rawHighlightsJson, identifier, fileName) {
    ReaderHighlightsStore.highlightsFor(rawHighlightsJson, identifier, fileName)
      .sortedBy { it.pageOrChapter }
  }
  val currentPageHighlight = remember(pageHighlights, currentPage) {
    pageHighlights.firstOrNull { it.pageOrChapter == currentPage }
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
    isLoading = true
    errorMsg = null
    val saved = libraryRepository.getReadingProgress(identifier, fileName)
    val fileRes = PdfDocumentEngine.resolveOrCacheRemoteFile(context, identifier, fileName, localFilePath)
    fileRes.fold(
      onSuccess = { f ->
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
            if (settingsDataStore != null) {
              IconButton(
                onClick = { showHighlightDialog = true },
                modifier = Modifier.testTag("pdf_highlight_btn")
              ) {
                Icon(
                  imageVector = Icons.Default.Highlight,
                  contentDescription = "Highlight / annotate page",
                  tint = currentPageHighlight?.highlightColor?.color ?: MaterialTheme.colorScheme.onSurface
                )
              }
            }
            IconButton(onClick = { showAnnotationSheet = true }, modifier = Modifier.testTag("pdf_bookmarks_btn")) {
              Icon(
                imageVector = if (pdfBookmarks.isNotEmpty() || pageHighlights.isNotEmpty()) Icons.Default.Bookmark else Icons.Default.BookmarkAdd,
                contentDescription = "Bookmarks & Highlights",
                tint = if (pdfBookmarks.isNotEmpty() || pageHighlights.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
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
      if (!fullscreen && pageCount > 0) {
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
      val highlightMap = remember(pageHighlights) {
        pageHighlights.associateBy { it.pageOrChapter }
      }

      when {
        isLoading -> LoadingStateView("Preparing PDF document…")
        errorMsg != null -> ErrorStateView(message = errorMsg.orEmpty(), onRetry = onBack)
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
          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer(scaleX = zoom, scaleY = zoom)
              .pointerInput(Unit) {
                detectTransformGestures { _, _, zoomChange, _ ->
                  zoom = (zoom * zoomChange).coerceIn(1f, 3.2f)
                }
              }
          ) {
            items(count = pageCount, key = { it }, contentType = { "pdf_page" }) { pageIdx ->
              PdfPageBitmapView(
                engine = engine,
                pageIndex = pageIdx,
                widthPx = renderWidthPx,
                colorFilter = colorFilter,
                highlight = highlightMap[pageIdx]
              )
            }
          }
        }
        else -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer(scaleX = zoom, scaleY = zoom)
              .pointerInput(Unit) {
                detectTransformGestures { _, _, zoomChange, _ ->
                  zoom = (zoom * zoomChange).coerceIn(1f, 3.2f)
                }
              },
            contentAlignment = Alignment.Center
          ) {
            PdfPageBitmapView(
              engine = engine,
              pageIndex = currentPage,
              widthPx = renderWidthPx,
              colorFilter = colorFilter,
              highlight = highlightMap[currentPage]
            )
          }
        }
      }

      if (fullscreen) {
        IconButton(
          onClick = { fullscreen = false },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(12.dp)
            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
        ) {
          Icon(
            Icons.Default.FullscreenExit,
            contentDescription = "Exit fullscreen",
            tint = Color.White
          )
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
        Surface(
          color = Color.Black.copy(alpha = 0.78f),
          shape = RoundedCornerShape(99.dp)
        ) {
          Text(
            text = toastMsg.orEmpty(),
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
          )
        }
      }
    }

    if (showHighlightDialog && settingsDataStore != null) {
      var selectedColor by remember { mutableStateOf(currentPageHighlight?.highlightColor ?: HighlightColor.YELLOW) }
      var note by remember { mutableStateOf(currentPageHighlight?.note ?: "") }
      AlertDialog(
        onDismissRequest = { showHighlightDialog = false },
        title = { Text("Highlight Page ${currentPage + 1}") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose highlight marker color", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              HighlightColor.entries.forEach { hc ->
                val selected = selectedColor == hc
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
                    .clickable { selectedColor = hc }
                )
              }
            }
            OutlinedTextField(
              value = note,
              onValueChange = { note = it },
              label = { Text("Highlight note (optional)") },
              placeholder = { Text("Key quote or reminder on this page") },
              maxLines = 3,
              modifier = Modifier.fillMaxWidth()
            )
          }
        },
        confirmButton = {
          Button(onClick = {
            scope.launch {
              val h = ReaderHighlight(
                id = currentPageHighlight?.id ?: UUID.randomUUID().toString(),
                pageOrChapter = currentPage,
                snippet = "Page ${currentPage + 1}",
                colorId = selectedColor.id,
                note = note.trim()
              )
              val nextJson = ReaderHighlightsStore.addHighlight(rawHighlightsJson, identifier, fileName, h)
              settingsDataStore.setReaderHighlightsJson(nextJson)
              toastMsg = "Page ${currentPage + 1} highlighted"
            }
            showHighlightDialog = false
          }) {
            Text("Save")
          }
        },
        dismissButton = {
          Row {
            if (currentPageHighlight != null) {
              TextButton(onClick = {
                scope.launch {
                  val nextJson = ReaderHighlightsStore.removeHighlight(rawHighlightsJson, identifier, fileName, currentPageHighlight.id)
                  settingsDataStore.setReaderHighlightsJson(nextJson)
                  toastMsg = "Highlight removed"
                }
                showHighlightDialog = false
              }) { Text("Remove") }
            }
            TextButton(onClick = { showHighlightDialog = false }) { Text("Cancel") }
          }
        }
      )
    }

    if (showAnnotationSheet) {
      ModalBottomSheet(onDismissRequest = { showAnnotationSheet = false }) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
        ) {
          TabRow(selectedTabIndex = annotationTab) {
            Tab(
              selected = annotationTab == 0,
              onClick = { annotationTab = 0 },
              text = { Text("Bookmarks (${pdfBookmarks.size})") }
            )
            Tab(
              selected = annotationTab == 1,
              onClick = { annotationTab = 1 },
              text = { Text("Highlights (${pageHighlights.size})") }
            )
          }
          Spacer(Modifier.height(10.dp))

          if (annotationTab == 0) {
            if (pdfBookmarks.isEmpty()) {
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
                    Row(
                      modifier = Modifier.padding(12.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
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
          } else {
            if (pageHighlights.isEmpty()) {
              Text(
                "No highlights yet. Use the marker icon in the top bar to highlight a page.",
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
                items(pageHighlights, key = { it.id }, contentType = { "pdf_highlight" }) { h ->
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
                    Row(
                      modifier = Modifier.padding(12.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Box(
                        modifier = Modifier
                          .size(14.dp)
                          .clip(CircleShape)
                          .background(h.highlightColor.color)
                      )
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
    }
  }
}

@Composable
private fun PdfPageBitmapView(
  engine: PdfDocumentEngine,
  pageIndex: Int,
  widthPx: Int,
  colorFilter: ColorFilter?,
  highlight: ReaderHighlight?
) {
  var bitmap by remember(pageIndex, widthPx) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(pageIndex, widthPx) {
    bitmap = engine.renderPage(pageIndex, widthPx)
  }

  Surface(
    shape = RoundedCornerShape(8.dp),
    border = highlight?.let { BorderStroke(3.dp, it.highlightColor.color) },
    shadowElevation = 2.dp,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column {
      if (highlight != null) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(highlight.highlightColor.color.copy(alpha = 0.28f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(Icons.Default.Highlight, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF1F2937))
          Text(
            text = highlight.note.ifBlank { "Highlighted Page ${pageIndex + 1}" },
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF1F2937),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      val bmp = bitmap
      if (bmp != null) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = "PDF Page ${pageIndex + 1}",
          contentScale = ContentScale.FillWidth,
          colorFilter = colorFilter,
          modifier = Modifier.fillMaxWidth()
        )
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
