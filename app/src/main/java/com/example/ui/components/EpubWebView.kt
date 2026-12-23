package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.reader.EpubArchiveServer
import com.example.reader.EpubRenderStyle
import com.example.reader.EpubWebViewScripts
import com.example.reader.TextSpanHighlight
import java.io.ByteArrayInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Sandboxed WebView displaying an EPUB chapter's original XHTML directly from the zip archive
 * via https://epub.local/... with strict CSP (script-src 'none'), blocked external network,
 * disabled file/content access, and app-injected JS bridge for Librix reader features.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EpubWebView(
  archiveServer: EpubArchiveServer,
  chapterUrl: String,
  chapterReloadKey: Int,
  renderStyle: EpubRenderStyle,
  highlights: List<TextSpanHighlight>,
  initialScrollY: Int,
  initialFragment: String?,
  pendingSearchQuery: String?,
  onScrollChanged: (scrollY: Int, scrollHeight: Int, viewHeight: Int) -> Unit,
  onImageTap: (url: String) -> Unit,
  onInternalLink: (fullUrl: String, fragment: String) -> Unit,
  onSelectionChanged: (text: String) -> Unit,
  onHighlightTap: (highlightId: String) -> Unit,
  onSearchQueryConsumed: () -> Unit,
  onFragmentConsumed: () -> Unit,
  modifier: Modifier = Modifier,
  webViewRef: (WebView?) -> Unit = {}
) {
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val latestStyle by rememberUpdatedState(renderStyle)
  val latestHighlights by rememberUpdatedState(highlights)
  val latestInitialScrollY by rememberUpdatedState(initialScrollY)
  val latestInitialFragment by rememberUpdatedState(initialFragment)
  val latestPendingSearch by rememberUpdatedState(pendingSearchQuery)
  val latestOnScroll by rememberUpdatedState(onScrollChanged)
  val latestOnImageTap by rememberUpdatedState(onImageTap)
  val latestOnInternalLink by rememberUpdatedState(onInternalLink)
  val latestOnSelection by rememberUpdatedState(onSelectionChanged)
  val latestOnHighlightTap by rememberUpdatedState(onHighlightTap)
  val latestOnSearchConsumed by rememberUpdatedState(onSearchQueryConsumed)
  val latestOnFragmentConsumed by rememberUpdatedState(onFragmentConsumed)

  var createdWebView by remember { mutableStateOf<WebView?>(null) }
  var loadedKey by remember { mutableStateOf("") }
  var isPageBooted by remember { mutableStateOf(false) }
  var rendererGeneration by remember { mutableIntStateOf(0) }
  var autoRetryCount by remember { mutableIntStateOf(0) }
  var rendererCrashed by remember { mutableStateOf(false) }

  val bridge: EpubJsBridge = remember {
    EpubJsBridge(
      mainHandler = mainHandler,
      onReady = { sy, sh, vh ->
        isPageBooted = true
        latestOnScroll(sy, sh, vh)
      },
      onScroll = { sy, sh, vh -> latestOnScroll(sy, sh, vh) },
      onImage = { safeUrl -> latestOnImageTap(safeUrl) },
      onLink = { raw, cleanFrag -> latestOnInternalLink(raw, cleanFrag) },
      onSelection = { safe -> latestOnSelection(safe) },
      onHighlight = { id -> latestOnHighlightTap(id) }
    )
  }

  if (rendererCrashed) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(Color(android.graphics.Color.parseColor(renderStyle.bgHexCss)))
        .padding(24.dp),
      contentAlignment = Alignment.Center
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = "The reader page stopped unexpectedly.",
          style = MaterialTheme.typography.titleMedium,
          color = Color(android.graphics.Color.parseColor(renderStyle.textHexCss)),
          textAlign = TextAlign.Center
        )
        Text(
          text = "Tap below to reload the current chapter.",
          style = MaterialTheme.typography.bodyMedium,
          color = Color(android.graphics.Color.parseColor(renderStyle.textHexCss)).copy(alpha = 0.78f),
          textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Button(
          onClick = {
            autoRetryCount = 0
            rendererCrashed = false
            loadedKey = ""
            isPageBooted = false
            rendererGeneration += 1
          },
          modifier = Modifier.testTag("epub_renderer_reload_btn")
        ) {
          Text("Reload chapter")
        }
      }
    }
  } else {
    key(rendererGeneration) {
    AndroidView(
      modifier = modifier.testTag("epub_webview"),
      factory = { ctx ->
        WebView(ctx).apply {
          setBackgroundColor(android.graphics.Color.parseColor(latestStyle.bgHexCss))
          isVerticalScrollBarEnabled = true
          isHorizontalScrollBarEnabled = false
          overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS

          settings.apply {
            javaScriptEnabled = true // App-only injected JS; book scripts blocked by CSP + sanitizer
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            domStorageEnabled = false
            @Suppress("DEPRECATION")
            databaseEnabled = false
            @Suppress("DEPRECATION")
            setGeolocationEnabled(false)
            cacheMode = WebSettings.LOAD_NO_CACHE
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            defaultTextEncodingName = "utf-8"
            mediaPlaybackRequiresUserGesture = true
          }

          attachEpubBridge(bridge)

          webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest?
            ): WebResourceResponse {
              val uri = request?.url ?: return EpubArchiveServer.blockedResponse()
              return archiveServer.intercept(uri.scheme, uri.host, uri.encodedPath)
            }

            override fun shouldOverrideUrlLoading(
              view: WebView?,
              request: WebResourceRequest?
            ): Boolean {
              val uri = request?.url ?: return true
              if (EpubArchiveServer.isAllowedVirtualHost(uri.scheme, uri.host)) {
                val full = "${EpubArchiveServer.EPUB_VIRTUAL_ORIGIN}${uri.encodedPath.orEmpty()}"
                val frag = uri.fragment.orEmpty()
                mainHandler.post { latestOnInternalLink(full, frag) }
              }
              // Block all external navigation/schemes completely
              return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              super.onPageFinished(view, url)
              val wv = view ?: return
              if (wv !== createdWebView) return
              autoRetryCount = 0
              val script = EpubWebViewScripts.buildBootstrapJs(
                style = latestStyle,
                initialScrollY = latestInitialScrollY,
                initialFragment = latestInitialFragment,
                highlights = latestHighlights,
                searchQuery = latestPendingSearch
              )
              wv.evaluateJavascript(script, null)
              if (!latestInitialFragment.isNullOrBlank()) {
                mainHandler.post { latestOnFragmentConsumed() }
              }
              if (!latestPendingSearch.isNullOrBlank()) {
                mainHandler.post { latestOnSearchConsumed() }
              }
            }

            override fun onRenderProcessGone(
              view: WebView?,
              detail: RenderProcessGoneDetail?
            ): Boolean {
              mainHandler.post {
                if (view === createdWebView) {
                  createdWebView = null
                  webViewRef(null)
                }
                safelyDestroyWebView(view, "LibrixBridge")
                loadedKey = ""
                isPageBooted = false
                if (autoRetryCount < 1) {
                  autoRetryCount += 1
                  rendererGeneration += 1
                } else {
                  rendererCrashed = true
                }
              }
              return true
            }
          }

          createdWebView = this
          webViewRef(this)
        }
      },
      update = { wv ->
        if (wv !== createdWebView) return@AndroidView
        val key = "$chapterReloadKey|$chapterUrl"
        if (loadedKey != key) {
          loadedKey = key
          isPageBooted = false
          wv.setBackgroundColor(android.graphics.Color.parseColor(renderStyle.bgHexCss))
          wv.loadUrl(chapterUrl)
        }
      },
      onRelease = { wv ->
        if (createdWebView === wv) {
          createdWebView = null
          webViewRef(null)
        }
        safelyDestroyWebView(wv, "LibrixBridge")
      }
    )
    }
  }

  // Live theme / font / margin / justify updates without reloading chapter
  LaunchedEffect(renderStyle, isPageBooted) {
    val wv = createdWebView ?: return@LaunchedEffect
    if (!isPageBooted) return@LaunchedEffect
    wv.setBackgroundColor(android.graphics.Color.parseColor(renderStyle.bgHexCss))
    wv.evaluateJavascript(EpubWebViewScripts.buildApplyStyleJs(renderStyle), null)
  }

  // Live highlight updates without reloading chapter
  LaunchedEffect(highlights, renderStyle.isDark, isPageBooted) {
    val wv = createdWebView ?: return@LaunchedEffect
    if (!isPageBooted) return@LaunchedEffect
    wv.evaluateJavascript(EpubWebViewScripts.buildApplyHighlightsJs(highlights, renderStyle.isDark), null)
  }

  // Fragment navigation inside the already-loaded chapter
  LaunchedEffect(initialFragment, isPageBooted) {
    val frag = initialFragment
    val wv = createdWebView ?: return@LaunchedEffect
    if (!isPageBooted || frag.isNullOrBlank()) return@LaunchedEffect
    wv.evaluateJavascript(EpubWebViewScripts.buildScrollToFragmentJs(frag), null)
    onFragmentConsumed()
  }

  // Search hit scrolling inside the already-loaded chapter
  LaunchedEffect(pendingSearchQuery, isPageBooted) {
    val q = pendingSearchQuery
    val wv = createdWebView ?: return@LaunchedEffect
    if (!isPageBooted || q.isNullOrBlank()) return@LaunchedEffect
    wv.evaluateJavascript(EpubWebViewScripts.buildFindAndScrollJs(q), null)
    onSearchQueryConsumed()
  }
}

/**
 * Full-screen zoomable overlay for inspecting chapter images and SVG covers tapped inside the WebView.
 * Raster images render natively with pinch/pan/double-tap zoom; SVGs render inside a locked-down
 * offline WebView with script-src 'none' so vector art stays crisp at any magnification.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ZoomableImageOverlay(
  archiveServer: EpubArchiveServer,
  imageUrl: String,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler(onBack = onDismiss)

  val payloadState by produceState<Pair<Boolean, EpubArchiveServer.ImagePayload?>>(
    initialValue = true to null,
    key1 = imageUrl,
    key2 = archiveServer
  ) {
    val loaded = withContext(Dispatchers.IO) {
      archiveServer.readImageByUrl(imageUrl)
    }
    value = false to loaded
  }
  val isLoading = payloadState.first
  val payload = payloadState.second

  val bitmapState by produceState<Bitmap?>(initialValue = null, key1 = payload) {
    value = if (payload != null && !payload.isSvg) {
      withContext(Dispatchers.IO) {
        decodeDownsampledBitmap(payload.bytes, maxDimPx = 2400)
      }
    } else {
      null
    }
  }

  var scale by remember(imageUrl) { mutableFloatStateOf(1f) }
  var offset by remember(imageUrl) { mutableStateOf(Offset.Zero) }
  var svgRenderFailed by remember(imageUrl) { mutableStateOf(false) }
  val transformState = rememberTransformableState { zoomChange, panChange, _ ->
    val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
    scale = nextScale
    offset = if (nextScale > 1.01f) offset + panChange else Offset.Zero
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.96f))
      .testTag("epub_zoom_image_overlay")
  ) {
    when {
      isLoading -> CircularProgressIndicator(
        color = Color.White,
        modifier = Modifier.align(Alignment.Center)
      )
      payload == null || svgRenderFailed -> Text(
        text = "Unable to display this image.",
        color = Color.White,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.align(Alignment.Center)
      )
      payload.isSvg -> {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { ctx ->
            WebView(ctx).apply {
              setBackgroundColor(android.graphics.Color.BLACK)
              settings.apply {
                javaScriptEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
              }
              webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                  view: WebView?,
                  request: WebResourceRequest?
                ): WebResourceResponse {
                  val uri = request?.url ?: return EpubArchiveServer.blockedResponse()
                  return if (uri.path == "/__svg_preview__.html") {
                    val svgText = EpubArchiveServer.decodeBytesWithEncoding(payload.bytes, "svg").text
                    val safeSvg = EpubArchiveServer.sanitizeHtmlOrXhtml(svgText)
                    val html = """
                      <!DOCTYPE html>
                      <html>
                      <head>
                        <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=8.0,user-scalable=yes" />
                        <style>
                          html, body { margin:0; padding:12px; background:#000; width:100%; height:100%; box-sizing:border-box; display:flex; align-items:center; justify-content:center; }
                          svg { max-width:100%; max-height:100%; width:auto; height:auto; }
                        </style>
                      </head>
                      <body>$safeSvg</body>
                      </html>
                    """.trimIndent()
                    WebResourceResponse(
                      "text/html",
                      "UTF-8",
                      200,
                      "OK",
                      EpubArchiveServer.DOCUMENT_HEADERS,
                      ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
                    )
                  } else {
                    archiveServer.intercept(uri.scheme, uri.host, uri.encodedPath)
                  }
                }

                override fun shouldOverrideUrlLoading(
                  view: WebView?,
                  request: WebResourceRequest?
                ): Boolean = true

                override fun onRenderProcessGone(
                  view: WebView?,
                  detail: RenderProcessGoneDetail?
                ): Boolean {
                  view?.post {
                    safelyDestroyWebView(view)
                    svgRenderFailed = true
                  } ?: run { svgRenderFailed = true }
                  return true
                }
              }
              loadUrl("${EpubArchiveServer.EPUB_VIRTUAL_ORIGIN}/__svg_preview__.html")
            }
          },
          onRelease = { wv ->
            safelyDestroyWebView(wv)
          }
        )
      }
      bitmapState != null -> {
        val bmp = bitmapState ?: return@Box
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = "Zoomable book image",
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(imageUrl) {
              detectTapGestures(
                onDoubleTap = {
                  if (scale > 1.2f) {
                    scale = 1f
                    offset = Offset.Zero
                  } else {
                    scale = 2.6f
                  }
                }
              )
            }
            .transformable(state = transformState)
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
              translationX = offset.x
              translationY = offset.y
            }
        )
      }
      else -> CircularProgressIndicator(
        color = Color.White,
        modifier = Modifier.align(Alignment.Center)
      )
    }

    Surface(
      shape = CircleShape,
      color = Color.Black.copy(alpha = 0.68f),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(16.dp)
    ) {
      IconButton(
        onClick = onDismiss,
        modifier = Modifier
          .size(48.dp)
          .testTag("epub_zoom_close_btn")
      ) {
        Icon(
          Icons.Default.Close,
          contentDescription = "Close image viewer",
          tint = Color.White
        )
      }
    }
  }
}

private fun decodeDownsampledBitmap(bytes: ByteArray, maxDimPx: Int): Bitmap? {
  return runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
    while (maxSide / sample > maxDimPx) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
      inSampleSize = sample
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }.getOrNull()
}

internal fun safelyDestroyWebView(view: WebView?, removeBridgeName: String? = null) {
  view ?: return
  runCatching {
    view.stopLoading()
    if (removeBridgeName != null) {
      view.removeJavascriptInterface(removeBridgeName)
    }
    (view.parent as? ViewGroup)?.removeView(view)
    view.destroy()
  }
}

private fun WebView.attachEpubBridge(bridge: EpubJsBridge) {
  addJavascriptInterface(bridge, "LibrixBridge")
}

private class EpubJsBridge(
  private val mainHandler: Handler,
  private val onReady: (scrollY: Int, scrollHeight: Int, viewHeight: Int) -> Unit,
  private val onScroll: (scrollY: Int, scrollHeight: Int, viewHeight: Int) -> Unit,
  private val onImage: (url: String) -> Unit,
  private val onLink: (fullUrl: String, fragment: String) -> Unit,
  private val onSelection: (text: String) -> Unit,
  private val onHighlight: (highlightId: String) -> Unit
) {
  @JavascriptInterface
  fun onPageReady(scrollY: Int, scrollHeight: Int, viewHeight: Int) {
    mainHandler.post {
      onReady(scrollY.coerceAtLeast(0), scrollHeight.coerceAtLeast(0), viewHeight.coerceAtLeast(1))
    }
  }

  @JavascriptInterface
  fun onScrollChanged(scrollY: Int, scrollHeight: Int, viewHeight: Int) {
    mainHandler.post {
      onScroll(scrollY.coerceAtLeast(0), scrollHeight.coerceAtLeast(0), viewHeight.coerceAtLeast(1))
    }
  }

  @JavascriptInterface
  fun onMetricsChanged(scrollY: Int, scrollHeight: Int, viewHeight: Int) {
    mainHandler.post {
      onScroll(scrollY.coerceAtLeast(0), scrollHeight.coerceAtLeast(0), viewHeight.coerceAtLeast(1))
    }
  }

  @JavascriptInterface
  fun onImageTap(url: String?) {
    if (!EpubArchiveServer.isSafeImageUrl(url)) return
    val safeUrl = url?.trim() ?: return
    mainHandler.post { onImage(safeUrl) }
  }

  @JavascriptInterface
  fun onInternalLink(fullUrl: String?, fragment: String?) {
    val raw = fullUrl?.trim().orEmpty()
    if (!raw.startsWith("${EpubArchiveServer.EPUB_VIRTUAL_ORIGIN}/", ignoreCase = true)) return
    val cleanFrag = fragment?.trim().orEmpty().take(200)
    mainHandler.post { onLink(raw, cleanFrag) }
  }

  @JavascriptInterface
  fun onSelectionChanged(text: String?) {
    val safe = text?.trim().orEmpty().take(1000)
    mainHandler.post { onSelection(safe) }
  }

  @JavascriptInterface
  fun onHighlightTap(highlightId: String?) {
    val id = highlightId?.trim().orEmpty()
    if (id.isEmpty() || id.length > 128) return
    mainHandler.post { onHighlight(id) }
  }
}
