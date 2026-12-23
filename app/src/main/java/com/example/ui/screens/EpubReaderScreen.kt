package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.database.ReadingProgressEntity
import com.example.domain.model.AppPreferences
import com.example.reader.AnnotationTool
import com.example.reader.BookAnnotations
import com.example.reader.EpubArchiveServer
import com.example.reader.EpubBook
import com.example.reader.EpubLoadException
import com.example.reader.EpubParser
import com.example.reader.EpubRenderStyle
import com.example.reader.EpubWebViewScripts
import com.example.reader.PdfDocumentEngine
import com.example.reader.ReaderAnnotationStore
import com.example.reader.TextSpanHighlight
import com.example.repository.LibraryRepository
import com.example.settings.SettingsDataStore
import com.example.ui.components.ANNOTATION_PALETTE_COLORS
import com.example.ui.components.EpubWebView
import com.example.ui.components.ReaderAnnotationToolbar
import com.example.ui.components.ReaderDrawingOverlay
import com.example.ui.components.ZoomableImageOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class EpubErrorKind {
  RESTRICTED,
  DRM,
  CORRUPT,
  GENERAL
}

private data class EpubErrorUiState(
  val kind: EpubErrorKind,
  val title: String,
  val message: String,
  val allowRetry: Boolean = true
)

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
  val density = LocalDensity.current.density
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val persistScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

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
  var errorState by remember { mutableStateOf<EpubErrorUiState?>(null) }

  var book by remember { mutableStateOf<EpubBook?>(null) }
  var archiveServer by remember { mutableStateOf<EpubArchiveServer?>(null) }
  var webViewInstance by remember { mutableStateOf<WebView?>(null) }

  var chapterIndex by remember { mutableIntStateOf(0) }
  var chapterReloadKey by remember { mutableIntStateOf(0) }
  var pendingInitialScrollY by remember { mutableIntStateOf(0) }
  var pendingFragment by remember { mutableStateOf<String?>(null) }
  var pendingSearchQuery by remember { mutableStateOf<String?>(null) }

  // Live scroll metrics reported from WebView (in CSS px)
  var currentScrollYCss by remember { mutableIntStateOf(0) }
  var currentScrollHeightCss by remember { mutableIntStateOf(0) }
  var currentViewHeightCss by remember { mutableIntStateOf(0) }

  var showTocSheet by remember { mutableStateOf(false) }
  var showAppearanceSheet by remember { mutableStateOf(false) }
  var showDrawToolbar by remember { mutableStateOf(false) }
  var toastMsg by remember { mutableStateOf<String?>(null) }
  var selectedWebText by remember { mutableStateOf("") }
  var highlightTarget by remember { mutableStateOf<String?>(null) }
  var tappedHighlight by remember { mutableStateOf<TextSpanHighlight?>(null) }
  var zoomedImageUrl by remember { mutableStateOf<String?>(null) }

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
    persistScope.launch {
      ReaderAnnotationStore.save(context, identifier, fileName, next)
    }
  }

  DisposableEffect(archiveServer) {
    val server = archiveServer
    onDispose {
      server?.close()
    }
  }

  val itemBookmarks by libraryRepository.observeBookmarksForItem(identifier)
    .collectAsStateWithLifecycle(initialValue = emptyList())
  val epubBookmarks = remember(itemBookmarks, fileName) {
    itemBookmarks.filter { it.fileName == fileName }.sortedBy { it.pageOrChapter }
  }

  val currentChapter = book?.chapters?.getOrNull(chapterIndex)
  val currentChapterHref = currentChapter?.normalizedPath.orEmpty()

  val chapterHighlights = remember(annotations.textHighlights, chapterIndex, currentChapterHref) {
    annotations.textHighlights.filter {
      if (it.chapterHref.isNotBlank() && currentChapterHref.isNotBlank()) {
        it.chapterHref.equals(currentChapterHref, ignoreCase = true)
      } else {
        it.pageOrChapter == chapterIndex
      }
    }
  }
  val chapterStrokes = remember(annotations.strokes, chapterIndex, currentChapterHref) {
    annotations.strokes.filter {
      if (it.chapterHref.isNotBlank() && currentChapterHref.isNotBlank()) {
        it.chapterHref.equals(currentChapterHref, ignoreCase = true)
      } else {
        it.pageOrChapter == chapterIndex
      }
    }
  }

  fun openChapter(
    targetIndex: Int,
    scrollY: Int = 0,
    fragment: String? = null,
    searchQuery: String? = null
  ) {
    val loaded = book ?: return
    val clamped = targetIndex.coerceIn(0, loaded.chapters.lastIndex)
    selectedWebText = ""
    pendingInitialScrollY = scrollY.coerceAtLeast(0)
    pendingFragment = fragment?.takeIf(String::isNotBlank)
    pendingSearchQuery = searchQuery?.takeIf(String::isNotBlank)
    if (clamped == chapterIndex) {
      if (pendingFragment == null && pendingSearchQuery == null) {
        chapterReloadKey++
      }
    } else {
      chapterIndex = clamped
      currentScrollYCss = scrollY.coerceAtLeast(0)
      currentScrollHeightCss = 0
    }
  }

  LaunchedEffect(identifier, fileName, retryKey) {
    isLoading = true
    errorState = null
    archiveServer?.close()
    archiveServer = null
    book = null
    loadingPercent = 0
    loadingBytes = 0L
    loadingTotalBytes = -1L
    loadingMessage = "Fetching EPUB from Internet Archive…"

    val saved = libraryRepository.getReadingProgress(identifier, fileName)
    val loadedAnnotations = ReaderAnnotationStore.load(context, identifier, fileName)
    annotations = loadedAnnotations

    var hasRetriedCorruptCache = false
    var forceRedownload = false
    var finished = false

    while (!finished) {
      val fileRes = PdfDocumentEngine.resolveOrCacheRemoteFile(
        context = context,
        identifier = identifier,
        fileName = fileName,
        localFilePath = localFilePath,
        forceRedownload = forceRedownload,
        onProgress = { pct, done, total ->
          loadingPercent = pct
          loadingBytes = done
          loadingTotalBytes = total
          loadingMessage = when {
            forceRedownload && pct in 0..99 -> "Re-downloading EPUB ($pct%)…"
            forceRedownload -> "Re-downloading EPUB…"
            pct in 0..99 -> "Downloading EPUB ($pct%)…"
            else -> "Downloading EPUB…"
          }
        }
      )

      val file = fileRes.getOrElse { err ->
        errorState = classifyLoadError(err)
        isLoading = false
        finished = true
        break
      }

      val isCachedCopy = PdfDocumentEngine.isUsingCachedCopy(file, localFilePath)
      loadingBytes = 0L
      loadingTotalBytes = -1L
      loadingPercent = 5
      loadingMessage = "Opening EPUB book…"

      val parseRes = EpubParser.parse(
        epubFile = file,
        onProgress = { pct, msg ->
          loadingPercent = pct
          loadingMessage = msg
        }
      )

      parseRes.fold(
        onSuccess = { parsed ->
          val server = runCatching {
            EpubArchiveServer(
              epubFile = file,
              fontLoader = { fontName -> openBundledFontStream(context, fontName) }
            )
          }.getOrElse { err ->
            errorState = classifyLoadError(
              EpubLoadException.CorruptArchive("Unable to mount EPUB archive contents.", err)
            )
            isLoading = false
            finished = true
            return@fold
          }

          val (migrated, didMigrate) = ReaderAnnotationStore.migrateToChapters(
            loadedAnnotations,
            parsed.chapters
          )
          if (didMigrate) {
            persistAnnotations(migrated)
          } else {
            annotations = migrated
          }

          val savedHrefIdx = if (migrated.lastChapterHref.isNotBlank()) {
            EpubParser.resolveChapterIndexByHref(parsed.chapters, migrated.lastChapterHref)
          } else {
            null
          }
          val restoredIdx = (savedHrefIdx ?: saved?.currentPageOrChapter ?: 0)
            .coerceIn(0, (parsed.chapters.size - 1).coerceAtLeast(0))
          val restoredScroll = (saved?.scrollOffset ?: 0).coerceAtLeast(0)

          archiveServer = server
          book = parsed
          chapterIndex = restoredIdx
          pendingInitialScrollY = restoredScroll
          currentScrollYCss = restoredScroll
          isLoading = false
          finished = true
        },
        onFailure = { err ->
          val isRetryableCorrupt = err is EpubLoadException.InvalidZip ||
            err is EpubLoadException.CorruptArchive
          if (isRetryableCorrupt && isCachedCopy && !hasRetriedCorruptCache) {
            hasRetriedCorruptCache = true
            forceRedownload = true
            PdfDocumentEngine.deleteCachedFile(context, identifier, fileName)
            loadingMessage = "Cached file invalid, re-downloading EPUB…"
          } else {
            errorState = classifyLoadError(err)
            isLoading = false
            finished = true
          }
        }
      )
    }
  }

  val loadedBook = book
  val latestChapterIdx by rememberUpdatedState(chapterIndex)
  val latestScrollY by rememberUpdatedState(currentScrollYCss)
  val latestScrollH by rememberUpdatedState(currentScrollHeightCss)
  val latestViewH by rememberUpdatedState(currentViewHeightCss)
  val latestAnnotations by rememberUpdatedState(annotations)
  val latestBook by rememberUpdatedState(loadedBook)

  fun computeProgress(chIdx: Int, totalChapters: Int, scrollY: Int, scrollH: Int, viewH: Int): Float {
    if (totalChapters <= 0) return 0f
    val maxScroll = (scrollH - viewH).coerceAtLeast(0)
    val withinChapter = if (maxScroll > 0) (scrollY.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f) else 1f
    return ((chIdx.toFloat() + withinChapter) / totalChapters.toFloat()).coerceIn(0f, 1f)
  }

  // Persist reading progress (including real scroll offset and chapter href) debounced
  LaunchedEffect(chapterIndex, currentScrollYCss, loadedBook) {
    val active = loadedBook ?: return@LaunchedEffect
    if (active.chapters.isEmpty()) return@LaunchedEffect
    delay(450L)
    val ch = active.chapters.getOrNull(chapterIndex) ?: return@LaunchedEffect
    libraryRepository.saveReadingProgress(
      ReadingProgressEntity(
        identifier = identifier,
        itemTitle = itemTitle,
        fileName = fileName,
        format = "EPUB",
        currentPageOrChapter = chapterIndex,
        totalPagesOrChapters = active.chapters.size,
        scrollOffset = currentScrollYCss.coerceAtLeast(0),
        progressPercent = computeProgress(
          chapterIndex,
          active.chapters.size,
          currentScrollYCss,
          currentScrollHeightCss,
          currentViewHeightCss
        ),
        thumbnailUrl = thumbnailUrl
      )
    )
    if (ch.normalizedPath.isNotBlank() && annotations.lastChapterHref != ch.normalizedPath) {
      persistAnnotations(annotations.copy(lastChapterHref = ch.normalizedPath))
    }
  }

  // Flush final scroll position and chapter href when leaving the reader
  DisposableEffect(identifier, fileName) {
    onDispose {
      val active = latestBook ?: return@onDispose
      if (active.chapters.isEmpty()) return@onDispose
      val chIdx = latestChapterIdx.coerceIn(0, active.chapters.lastIndex)
      val ch = active.chapters[chIdx]
      val sy = latestScrollY.coerceAtLeast(0)
      val sh = latestScrollH
      val vh = latestViewH
      val ann = latestAnnotations
      persistScope.launch {
        libraryRepository.saveReadingProgress(
          ReadingProgressEntity(
            identifier = identifier,
            itemTitle = itemTitle,
            fileName = fileName,
            format = "EPUB",
            currentPageOrChapter = chIdx,
            totalPagesOrChapters = active.chapters.size,
            scrollOffset = sy,
            progressPercent = computeProgress(chIdx, active.chapters.size, sy, sh, vh),
            thumbnailUrl = thumbnailUrl
          )
        )
        if (ch.normalizedPath.isNotBlank() && ann.lastChapterHref != ch.normalizedPath) {
          ReaderAnnotationStore.save(
            context,
            identifier,
            fileName,
            ann.copy(lastChapterHref = ch.normalizedPath)
          )
        }
      }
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
  val accentColor = MaterialTheme.colorScheme.primary

  val renderStyle = remember(
    bgColor,
    textColor,
    accentColor,
    isDarkBg,
    preferences.readerFontFamily,
    preferences.readerFontSizeSp,
    preferences.readerLineSpacing,
    preferences.readerParagraphSpacingDp,
    marginDp,
    justifyText
  ) {
    EpubRenderStyle(
      bgHexCss = EpubWebViewScripts.colorIntToCssHex(bgColor.toArgb().toLong() and 0xFFFFFFFFL),
      textHexCss = EpubWebViewScripts.colorIntToCssHex(textColor.toArgb().toLong() and 0xFFFFFFFFL),
      accentHexCss = EpubWebViewScripts.colorIntToCssHex(accentColor.toArgb().toLong() and 0xFFFFFFFFL),
      isDark = isDarkBg,
      fontFamily = preferences.readerFontFamily,
      fontSizeSp = preferences.readerFontSizeSp,
      lineSpacing = preferences.readerLineSpacing,
      paragraphSpacingDp = preferences.readerParagraphSpacingDp,
      marginDp = marginDp,
      justifyText = justifyText
    )
  }

  val progressFraction = if (loadedBook != null && loadedBook.chapters.isNotEmpty()) {
    computeProgress(
      chapterIndex,
      loadedBook.chapters.size,
      currentScrollYCss,
      currentScrollHeightCss,
      currentViewHeightCss
    )
  } else {
    0f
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
            Text(
              loadedBook?.title ?: itemTitle,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              fontWeight = FontWeight.SemiBold
            )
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
            val savedScroll = currentScrollYCss.coerceAtLeast(0)
            scope.launch {
              libraryRepository.addBookmark(
                identifier = identifier,
                itemTitle = itemTitle,
                fileName = fileName,
                positionLabel = ch.title,
                pageOrChapter = chapterIndex,
                scrollOffset = savedScroll
              )
              if (ch.normalizedPath.isNotBlank()) {
                val nextMap = annotations.bookmarkHrefs.toMutableMap()
                nextMap[ReaderAnnotationStore.bookmarkKey(chapterIndex, ch.title)] = ch.normalizedPath
                persistAnnotations(annotations.copy(bookmarkHrefs = nextMap))
              }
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
              progress = { progressFraction },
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
                onClick = { if (chapterIndex > 0) openChapter(chapterIndex - 1) },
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
                  text = "${(progressFraction * 100).toInt().coerceIn(0, 100)}% completed • Select text to highlight",
                  style = MaterialTheme.typography.labelSmall,
                  color = textColor.copy(alpha = 0.62f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              IconButton(
                onClick = { if (chapterIndex < loadedBook.chapters.lastIndex) openChapter(chapterIndex + 1) },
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
        errorState != null -> {
          val currentError = errorState ?: return@Box
          EpubErrorStateView(
            state = currentError,
            onRetry = { retryKey++ },
            modifier = Modifier.fillMaxSize()
          )
        }
        loadedBook != null && archiveServer != null && currentChapter != null -> {
          val currentServer = archiveServer ?: return@Box
          val chapterUrl = remember(currentChapter.normalizedPath) {
            EpubArchiveServer.urlForChapterPath(currentChapter.normalizedPath)
          }
          Box(modifier = Modifier.fillMaxSize()) {
            EpubWebView(
              archiveServer = currentServer,
              chapterUrl = chapterUrl,
              chapterReloadKey = chapterReloadKey,
              renderStyle = renderStyle,
              highlights = chapterHighlights,
              initialScrollY = pendingInitialScrollY,
              initialFragment = pendingFragment,
              pendingSearchQuery = pendingSearchQuery,
              onScrollChanged = { sy, sh, vh ->
                currentScrollYCss = sy
                currentScrollHeightCss = sh
                currentViewHeightCss = vh
              },
              onImageTap = { url ->
                if (!activeTool.isDrawingTool) {
                  zoomedImageUrl = url
                }
              },
              onInternalLink = { fullUrl, fragment ->
                val rawPath = fullUrl.removePrefix("${EpubArchiveServer.EPUB_VIRTUAL_ORIGIN}/")
                val targetIdx = EpubParser.resolveChapterIndexByHref(
                  chapters = loadedBook.chapters,
                  rawHref = rawPath,
                  baseZipPath = currentChapter.normalizedPath
                )
                if (targetIdx != null) {
                  if (targetIdx == chapterIndex && fragment.isNotBlank()) {
                    pendingFragment = fragment
                  } else {
                    openChapter(targetIdx, scrollY = 0, fragment = fragment.ifBlank { null })
                  }
                } else if (fragment.isNotBlank()) {
                  pendingFragment = fragment
                }
              },
              onSelectionChanged = { txt ->
                if (!activeTool.isDrawingTool) {
                  selectedWebText = txt
                }
              },
              onHighlightTap = { hlId ->
                if (!activeTool.isDrawingTool) {
                  tappedHighlight = chapterHighlights.firstOrNull { it.id == hlId }
                }
              },
              onSearchQueryConsumed = { pendingSearchQuery = null },
              onFragmentConsumed = { pendingFragment = null },
              webViewRef = { webViewInstance = it },
              modifier = Modifier.fillMaxSize()
            )

            ReaderDrawingOverlay(
              pageOrChapter = chapterIndex,
              strokes = chapterStrokes,
              activeTool = activeTool,
              activeColorArgb = activeColorArgb,
              activeStrokeWidthFraction = strokeWidthFraction,
              chapterHref = currentChapterHref,
              verticalScrollOffsetPx = currentScrollYCss * density,
              virtualContentHeightPx = currentScrollHeightCss * density,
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

      if (dimAmount > 0.01f) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = dimAmount))
        )
      }

      // Floating selection action bar when text is selected inside WebView
      AnimatedVisibility(
        visible = selectedWebText.isNotBlank() && !showDrawToolbar && zoomedImageUrl == null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 14.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(99.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
          shadowElevation = 8.dp,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            TextButton(
              onClick = {
                highlightTarget = selectedWebText
                webViewInstance?.evaluateJavascript(EpubWebViewScripts.buildClearSelectionJs(), null)
                selectedWebText = ""
              },
              modifier = Modifier.testTag("epub_selection_highlight_btn")
            ) {
              Icon(Icons.Default.Highlight, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Highlight")
            }
            IconButton(
              onClick = {
                clipboard.setText(AnnotatedString(selectedWebText))
                webViewInstance?.evaluateJavascript(EpubWebViewScripts.buildClearSelectionJs(), null)
                selectedWebText = ""
                toastMsg = "Copied to clipboard"
              }
            ) {
              Icon(Icons.Default.ContentCopy, contentDescription = "Copy selected text", modifier = Modifier.size(18.dp))
            }
            IconButton(
              onClick = {
                webViewInstance?.evaluateJavascript(EpubWebViewScripts.buildClearSelectionJs(), null)
                selectedWebText = ""
              }
            ) {
              Icon(Icons.Default.Close, contentDescription = "Dismiss selection", modifier = Modifier.size(18.dp))
            }
          }
        }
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
            persistAnnotations(
              annotations.copy(
                strokes = annotations.strokes.filterNot {
                  if (it.chapterHref.isNotBlank() && currentChapterHref.isNotBlank()) {
                    it.chapterHref.equals(currentChapterHref, ignoreCase = true)
                  } else {
                    it.pageOrChapter == chapterIndex
                  }
                }
              )
            )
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

      val activeServer = archiveServer
      val activeZoomUrl = zoomedImageUrl
      if (activeServer != null && activeZoomUrl != null) {
        ZoomableImageOverlay(
          archiveServer = activeServer,
          imageUrl = activeZoomUrl,
          onDismiss = { zoomedImageUrl = null },
          modifier = Modifier.fillMaxSize()
        )
      }
    }

    highlightTarget?.let { selectedText ->
      InlineTextHighlightDialog(
        chapterIndex = chapterIndex,
        blockIndex = 0,
        blockText = selectedText,
        existingHighlights = chapterHighlights.filter {
          it.selectedText.contains(selectedText.take(24), ignoreCase = true)
        },
        isDarkBg = isDarkBg,
        chapterHref = currentChapterHref,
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

    tappedHighlight?.let { hl ->
      AlertDialog(
        onDismissRequest = { tappedHighlight = null },
        title = { Text("${hl.style.label} Note", style = MaterialTheme.typography.titleMedium) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
              color = Color(hl.colorArgb.toInt()).copy(alpha = 0.22f),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = hl.selectedText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(10.dp)
              )
            }
            if (hl.note.isNotBlank()) {
              Text(
                text = "Note: ${hl.note}",
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic
              )
            }
          }
        },
        confirmButton = {
          TextButton(onClick = {
            persistAnnotations(annotations.copy(textHighlights = annotations.textHighlights.filterNot { it.id == hl.id }))
            toastMsg = "Highlight removed"
            tappedHighlight = null
          }) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Delete")
          }
        },
        dismissButton = {
          TextButton(onClick = { tappedHighlight = null }) { Text("Close") }
        }
      )
    }

    if (showTocSheet && loadedBook != null) {
      EpubTocAndSearchSheet(
        book = loadedBook,
        chapterIndex = chapterIndex,
        bookmarks = epubBookmarks,
        textHighlights = annotations.textHighlights.sortedWith(compareBy({ it.pageOrChapter }, { it.blockIndex })),
        drawingStrokeCount = annotations.strokes.size,
        annotations = annotations,
        onSelectChapter = { idx -> openChapter(idx) },
        onSelectSearchHit = { idx, query -> openChapter(idx, scrollY = 0, searchQuery = query) },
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

private fun classifyLoadError(err: Throwable): EpubErrorUiState = when (err) {
  is PdfDocumentEngine.RestrictedAccessException -> EpubErrorUiState(
    kind = EpubErrorKind.RESTRICTED,
    title = "Restricted or Borrow-Only Book",
    message = "This item cannot be downloaded directly (HTTP ${err.httpCode}). Sign in or borrow it on archive.org to access it."
  )
  is EpubLoadException.RestrictedAccess -> EpubErrorUiState(
    kind = EpubErrorKind.RESTRICTED,
    title = "Restricted or Borrow-Only Book",
    message = err.message ?: "This book requires permission or borrowing on archive.org."
  )
  is EpubLoadException.DrmProtected -> EpubErrorUiState(
    kind = EpubErrorKind.DRM,
    title = "DRM-Protected EPUB",
    message = err.message ?: "This EPUB is encrypted with DRM and cannot be opened in Librix."
  )
  is EpubLoadException.InvalidZip,
  is EpubLoadException.CorruptArchive -> EpubErrorUiState(
    kind = EpubErrorKind.CORRUPT,
    title = "Corrupt or Invalid EPUB File",
    message = err.message ?: "This file is not a valid EPUB archive or appears damaged. Try retrying to download a fresh copy."
  )
  is EpubLoadException.NoChapters -> EpubErrorUiState(
    kind = EpubErrorKind.CORRUPT,
    title = "No Chapters Found",
    message = err.message ?: "No readable chapters were found inside this EPUB archive."
  )
  else -> EpubErrorUiState(
    kind = EpubErrorKind.GENERAL,
    title = "Unable to Open EPUB",
    message = err.message ?: "An unexpected error occurred while opening this book."
  )
}

@Composable
private fun EpubErrorStateView(
  state: EpubErrorUiState,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier
) {
  val icon: ImageVector = when (state.kind) {
    EpubErrorKind.RESTRICTED -> Icons.Default.Lock
    EpubErrorKind.DRM -> Icons.Default.EnhancedEncryption
    EpubErrorKind.CORRUPT -> Icons.Default.BrokenImage
    EpubErrorKind.GENERAL -> Icons.Default.CloudOff
  }
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(32.dp)
      .testTag("epub_error_view_${state.kind.name.lowercase()}"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Surface(
      color = MaterialTheme.colorScheme.errorContainer,
      shape = CircleShape,
      modifier = Modifier.size(60.dp)
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = state.title,
          tint = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.size(28.dp)
        )
      }
    }
    Spacer(Modifier.height(16.dp))
    Text(
      text = state.title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(8.dp))
    Text(
      text = state.message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center
    )
    if (state.allowRetry) {
      Spacer(Modifier.height(18.dp))
      Button(
        onClick = onRetry,
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        modifier = Modifier.testTag("epub_error_retry_btn")
      ) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Retry")
      }
    }
  }
}

@SuppressLint("ResourceType") // res/font/*.ttf are raw TTF binaries streamed to https://epub.local/__fonts__/
private fun openBundledFontStream(context: Context, fontName: String) = when (fontName) {
  "instrument_serif.ttf" -> context.resources.openRawResource(R.font.instrument_serif)
  "plus_jakarta_sans.ttf" -> context.resources.openRawResource(R.font.plus_jakarta_sans)
  "jetbrains_mono.ttf" -> context.resources.openRawResource(R.font.jetbrains_mono)
  else -> null
}
