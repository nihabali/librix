package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.authentication.ArchiveAuthManager
import com.example.core.FormatUtils
import com.example.ui.components.safelyDestroyWebView
import kotlinx.coroutines.delay
import org.json.JSONTokener

/**
 * Opens archive.org/account/s3.php inside a sandboxed WebView pre-seeded with the signed-in
 * user's session cookies, automatically detects rendered S3 keys, saves them encrypted via
 * Android Keystore, and returns them to the caller.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun S3KeyBrowserImportDialog(
  authManager: ArchiveAuthManager,
  onKeysImported: (accessKey: String, secretKey: String) -> Unit,
  onDismiss: () -> Unit
) {
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var pageLoaded by remember { mutableStateOf(false) }
  var isLoading by remember { mutableStateOf(true) }
  var scanStatus by remember { mutableStateOf("Loading archive.org/account/s3.php…") }
  var rendererError by remember { mutableStateOf<String?>(null) }
  var rendererGeneration by remember { mutableIntStateOf(0) }
  var captured by remember { mutableStateOf(false) }

  fun clearSessionCookiesAndView(view: WebView?) {
    runCatching {
      val cm = CookieManager.getInstance()
      cm.removeAllCookies(null)
      cm.flush()
    }
    view?.stopLoading()
    view?.clearCache(true)
    view?.clearHistory()
    view?.clearFormData()
  }

  fun probeDomForKeys(view: WebView, manualTap: Boolean) {
    if (captured) return
    val js = "(function(){try{return document.documentElement?document.documentElement.innerHTML:'';}catch(e){return '';}})();"
    view.evaluateJavascript(js) { rawResult ->
      if (captured || rawResult.isNullOrBlank() || rawResult == "null") return@evaluateJavascript
      val html = runCatching { JSONTokener(rawResult).nextValue() as? String }.getOrNull().orEmpty()
      val found = authManager.extractS3KeysFromRaw(html)
      if (found != null) {
        captured = true
        authManager.saveS3Keys(found.first, found.second)
        clearSessionCookiesAndView(view)
        onKeysImported(found.first, found.second)
      } else if (manualTap) {
        scanStatus = "Keys not visible yet. Sign in or click \"Generate New Keys\" on the page, then tap Capture."
      }
    }
  }

  // Periodically check DOM once page loads so keys are captured automatically without manual copying
  LaunchedEffect(pageLoaded, webViewRef, captured) {
    val view = webViewRef ?: return@LaunchedEffect
    if (!pageLoaded || captured) return@LaunchedEffect
    repeat(30) {
      if (captured) return@LaunchedEffect
      probeDomForKeys(view, manualTap = false)
      delay(1_200L)
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      clearSessionCookiesAndView(webViewRef)
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 12.dp, vertical = 24.dp)
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Text(
            text = "Import S3 Keys",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Button(
            onClick = { webViewRef?.let { probeDomForKeys(it, manualTap = true) } },
            enabled = webViewRef != null && !captured
          ) {
            Text("Capture")
          }
        }

        if (isLoading) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Text(
          text = scanStatus,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        val currentErr = rendererError
        if (currentErr != null) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            contentAlignment = Alignment.Center
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Text(currentErr, style = MaterialTheme.typography.bodyMedium)
              Spacer(Modifier.height(4.dp))
              Button(onClick = {
                rendererError = null
                rendererGeneration += 1
              }) { Text("Retry") }
            }
          }
        } else {
          key(rendererGeneration) {
            AndroidView(
              factory = { ctx ->
                WebView(ctx).apply {
                  settings.javaScriptEnabled = true
                  settings.domStorageEnabled = true
                  settings.allowFileAccess = false
                  settings.allowContentAccess = false
                  settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    settings.safeBrowsingEnabled = true
                  }
                  val cm = CookieManager.getInstance()
                  cm.setAcceptCookie(true)
                  cm.setAcceptThirdPartyCookies(this, false)
                  // Seed the signed-in user's IA session cookies so s3.php opens directly
                  authManager.getEncryptedCookieHeader()?.split(";")?.forEach { part ->
                    val trimmed = part.trim()
                    if (trimmed.contains("=")) {
                      cm.setCookie("https://archive.org", "$trimmed; Domain=.archive.org; Path=/; Secure")
                    }
                  }
                  cm.flush()

                  webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                      view: WebView?,
                      request: WebResourceRequest?
                    ): Boolean {
                      val url = request?.url?.toString().orEmpty()
                      return !FormatUtils.isAllowedArchiveDownloadUrl(url)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                      isLoading = false
                      pageLoaded = true
                      if (!url.isNullOrBlank() && !FormatUtils.isAllowedArchiveDownloadUrl(url)) return
                      scanStatus = "Scanning page for S3 keys automatically… (click Generate New Keys if you don't have any yet)"
                      view?.let { probeDomForKeys(it, manualTap = false) }
                    }

                    override fun onRenderProcessGone(
                      view: WebView?,
                      detail: RenderProcessGoneDetail?
                    ): Boolean {
                      view?.let { safelyDestroyWebView(it) }
                      webViewRef = null
                      rendererError = "The browser view stopped unexpectedly. Tap Retry to reload."
                      return true
                    }
                  }
                  webViewRef = this
                  loadUrl("https://archive.org/account/s3.php")
                }
              },
              onRelease = { view ->
                safelyDestroyWebView(view)
                if (webViewRef === view) webViewRef = null
              },
              modifier = Modifier.fillMaxSize()
            )
          }
        }
      }
    }
  }
}
