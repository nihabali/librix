package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.database.ReadingProgressEntity
import com.example.reader.PdfDocumentEngine
import com.example.repository.LibraryRepository
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderScreen(
  identifier: String,
  itemTitle: String,
  fileName: String,
  localFilePath: String?,
  thumbnailUrl: String,
  libraryRepository: LibraryRepository,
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
  var bookmarkSavedBanner by remember { mutableStateOf(false) }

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

  // Persist reading progress whenever page changes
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

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      if (!fullscreen) {
        TopAppBar(
          title = {
            Column {
              Text(itemTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
              if (pageCount > 0) {
                Text("Page ${currentPage + 1} of $pageCount", style = MaterialTheme.typography.bodySmall)
              }
            }
          },
          navigationIcon = {
            IconButton(onClick = onBack) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit Reader")
            }
          },
          actions = {
            IconButton(onClick = { continuousScroll = !continuousScroll }) {
              Icon(
                imageVector = if (continuousScroll) Icons.Default.FitScreen else Icons.Default.ViewDay,
                contentDescription = if (continuousScroll) "Switch to single page" else "Switch to continuous scroll"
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
                bookmarkSavedBanner = true
              }
            }) {
              Icon(Icons.Default.BookmarkAdd, contentDescription = "Bookmark page")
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
        BottomAppBar {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp),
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
            IconButton(onClick = { zoom = (zoom - 0.25f).coerceAtLeast(1f) }) {
              Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out")
            }
            IconButton(onClick = { zoom = (zoom + 0.25f).coerceAtMost(3f) }) {
              Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in")
            }
          }
        }
      }
    }
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0xFF1E1E1E))
        .padding(innerPadding)
    ) {
      val renderWidthPx = with(LocalDensity.current) { maxWidth.toPx().toInt().coerceAtLeast(640) }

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
            items(pageCount, key = { it }) { pageIdx ->
              PdfPageBitmapView(
                engine = engine,
                pageIndex = pageIdx,
                widthPx = renderWidthPx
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
              widthPx = renderWidthPx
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
        ) {
          Icon(
            Icons.Default.FullscreenExit,
            contentDescription = "Exit fullscreen",
            tint = Color.White
          )
        }
      }

      if (bookmarkSavedBanner) {
        LaunchedEffect(Unit) {
          kotlinx.coroutines.delay(1800L)
          bookmarkSavedBanner = false
        }
        Text(
          text = "Bookmark saved (Page ${currentPage + 1})",
          color = Color.White,
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(12.dp)
            .background(Color.Black.copy(alpha = 0.7f), MaterialTheme.shapes.small)
            .padding(horizontal = 12.dp, vertical = 6.dp)
        )
      }
    }
  }
}

@Composable
private fun PdfPageBitmapView(
  engine: PdfDocumentEngine,
  pageIndex: Int,
  widthPx: Int
) {
  var bitmap by remember(pageIndex, widthPx) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(pageIndex, widthPx) {
    bitmap = engine.renderPage(pageIndex, widthPx)
  }

  val bmp = bitmap
  if (bmp != null) {
    Image(
      bitmap = bmp.asImageBitmap(),
      contentDescription = "PDF Page ${pageIndex + 1}",
      contentScale = ContentScale.FillWidth,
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
