package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.network.NetworkModule
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

data class AppUpdateInfo(
  val tagName: String,
  val versionName: String,
  val releaseTitle: String,
  val releaseNotes: String,
  val apkDownloadUrl: String?,
  val apkFileName: String?,
  val apkSizeBytes: Long,
  val releasePageUrl: String
)

object AppUpdateChecker {

  suspend fun checkLatestRelease(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
    runCatching {
      val req = Request.Builder()
        .url(ExternalLinksConfig.GITHUB_RELEASES_API_URL)
        .header("Accept", "application/vnd.github+json")
        .build()

      NetworkModule.okHttpClient.newCall(req).execute().use { res ->
        if (!res.isSuccessful) {
          throw IllegalStateException("GitHub API returned HTTP ${res.code}")
        }
        val raw = res.body?.string().orEmpty()
        val json = JSONObject(raw)
        val tagName = json.optString("tag_name").trim()
        val cleanRemote = tagName.removePrefix("v").removePrefix("V")
        val cleanLocal = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
        if (cleanRemote.isBlank() || !isNewerVersion(cleanRemote, cleanLocal)) {
          return@runCatching null
        }

        val assets = json.optJSONArray("assets")
        val supportedAbis = Build.SUPPORTED_ABIS.toList()
        var bestUrl: String? = null
        var bestName: String? = null
        var bestSize = 0L
        var bestScore = -1

        if (assets != null) {
          for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val lower = name.lowercase()
            val score = when {
              supportedAbis.any { lower.contains(it.lowercase()) } -> 3
              lower.contains("universal") -> 2
              else -> 1
            }
            if (score > bestScore) {
              bestScore = score
              bestUrl = a.optString("browser_download_url").takeIf { it.isNotBlank() }
              bestName = name
              bestSize = a.optLong("size", 0L)
            }
          }
        }

        AppUpdateInfo(
          tagName = tagName,
          versionName = cleanRemote,
          releaseTitle = json.optString("name").ifBlank { "Librix $tagName" },
          releaseNotes = json.optString("body").ifBlank { "A newer version of Librix is available." },
          apkDownloadUrl = bestUrl,
          apkFileName = bestName,
          apkSizeBytes = bestSize,
          releasePageUrl = json.optString("html_url").ifBlank { ExternalLinksConfig.GITHUB_RELEASES_PAGE_URL }
        )
      }
    }
  }

  fun canRequestInstalls(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      context.packageManager.canRequestPackageInstalls()
    } else true
  }

  fun openInstallPermissionSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}")
      ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      runCatching { context.startActivity(intent) }
    }
  }

  suspend fun downloadAndInstallApk(
    context: Context,
    info: AppUpdateInfo,
    onProgress: (Float) -> Unit
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val url = info.apkDownloadUrl ?: throw IllegalStateException("No APK asset found in this release.")
      val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
      val fileName = FormatUtils.sanitizeFileName(info.apkFileName ?: "librix-update.apk")
      val outFile = File(updatesDir, fileName)

      val req = Request.Builder().url(url).build()
      NetworkModule.downloadOkHttpClient.newCall(req).execute().use { res ->
        if (!res.isSuccessful) throw IllegalStateException("Failed downloading update (HTTP ${res.code})")
        val body = res.body ?: throw IllegalStateException("Empty update response")
        val total = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
        var copied = 0L
        outFile.outputStream().use { out ->
          val buf = ByteArray(32 * 1024)
          body.byteStream().use { input ->
            while (true) {
              val r = input.read(buf)
              if (r == -1) break
              out.write(buf, 0, r)
              copied += r
              if (total > 0L) {
                val pct = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                withContext(Dispatchers.Main) { onProgress(pct) }
              }
            }
          }
        }
      }

      withContext(Dispatchers.Main) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
      }
    }
  }

  internal fun isNewerVersion(remote: String, local: String): Boolean {
    val rParts = remote.split(".", "-", "+").mapNotNull { it.toIntOrNull() }
    val lParts = local.split(".", "-", "+").mapNotNull { it.toIntOrNull() }
    val maxLen = maxOf(rParts.size, lParts.size)
    for (i in 0 until maxLen) {
      val r = rParts.getOrElse(i) { 0 }
      val l = lParts.getOrElse(i) { 0 }
      if (r != l) return r > l
    }
    return false
  }
}
