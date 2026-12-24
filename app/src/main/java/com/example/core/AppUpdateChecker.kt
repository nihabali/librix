package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.domain.model.UpdateChannel
import com.example.network.NetworkModule
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class AppUpdateInfo(
  val tagName: String,
  val versionName: String,
  val releaseTitle: String,
  val releaseNotes: String,
  val apkDownloadUrl: String?,
  val apkFileName: String?,
  val apkSizeBytes: Long,
  val releasePageUrl: String,
  val sha256SumsUrl: String? = null,
  val isPrerelease: Boolean = false
)

object AppUpdateChecker {

  suspend fun checkLatestRelease(
    channel: UpdateChannel = UpdateChannel.STABLE
  ): Result<AppUpdateInfo?> = when (channel) {
    UpdateChannel.STABLE -> checkLatestStableRelease()
    UpdateChannel.BETA -> checkLatestBetaRelease()
  }

  suspend fun checkLatestStableRelease(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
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
        parseReleaseIfNewer(json = json, isPrerelease = false)
      }
    }
  }

  suspend fun checkLatestBetaRelease(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
    runCatching {
      val req = Request.Builder()
        .url(ExternalLinksConfig.GITHUB_ALL_RELEASES_API_URL)
        .header("Accept", "application/vnd.github+json")
        .build()

      NetworkModule.okHttpClient.newCall(req).execute().use { res ->
        if (!res.isSuccessful) {
          throw IllegalStateException("GitHub API returned HTTP ${res.code}")
        }
        val raw = res.body?.string().orEmpty()
        val releases = JSONArray(raw)
        var bestJson: JSONObject? = null
        var bestVersion = ""

        for (i in 0 until releases.length()) {
          val candidate = releases.optJSONObject(i) ?: continue
          if (candidate.optBoolean("draft", false)) continue
          if (!candidate.optBoolean("prerelease", false)) continue
          val tagName = candidate.optString("tag_name").trim()
          val cleanRemote = tagName.removePrefix("v").removePrefix("V")
          if (cleanRemote.isBlank()) continue
          if (bestJson == null || compareSemVer(cleanRemote, bestVersion) > 0) {
            bestJson = candidate
            bestVersion = cleanRemote
          }
        }

        val newestBeta = bestJson ?: return@runCatching null
        parseReleaseIfNewer(json = newestBeta, isPrerelease = true)
      }
    }
  }

  private fun parseReleaseIfNewer(
    json: JSONObject,
    isPrerelease: Boolean
  ): AppUpdateInfo? {
    val tagName = json.optString("tag_name").trim()
    val cleanRemote = tagName.removePrefix("v").removePrefix("V")
    val cleanLocal = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
    if (cleanRemote.isBlank() || !isNewerVersion(cleanRemote, cleanLocal)) {
      return null
    }

    val assets = json.optJSONArray("assets")
    val supportedAbis = Build.SUPPORTED_ABIS.toList()
    val apkCandidates = mutableListOf<ApkAssetCandidate>()
    var sha256SumsUrl: String? = null

    if (assets != null) {
      for (i in 0 until assets.length()) {
        val a = assets.getJSONObject(i)
        val name = a.optString("name").trim()
        val downloadUrl = a.optString("browser_download_url").trim().takeIf {
          it.startsWith("https://", ignoreCase = true)
        } ?: continue
        if (name.equals(SHA256_SUMS_FILE, ignoreCase = true)) {
          sha256SumsUrl = downloadUrl
        } else if (name.endsWith(".apk", ignoreCase = true)) {
          apkCandidates.add(
            ApkAssetCandidate(
              name = name,
              downloadUrl = downloadUrl,
              sizeBytes = a.optLong("size", 0L)
            )
          )
        }
      }
    }

    val selected = selectBestApkAsset(apkCandidates, supportedAbis)

    return AppUpdateInfo(
      tagName = tagName,
      versionName = cleanRemote,
      releaseTitle = json.optString("name").ifBlank { "Librix $tagName" },
      releaseNotes = json.optString("body").ifBlank { "A newer version of Librix is available." },
      apkDownloadUrl = selected?.downloadUrl,
      apkFileName = selected?.name,
      apkSizeBytes = selected?.sizeBytes ?: 0L,
      releasePageUrl = json.optString("html_url").ifBlank { ExternalLinksConfig.GITHUB_RELEASES_PAGE_URL },
      sha256SumsUrl = sha256SumsUrl,
      isPrerelease = isPrerelease
    )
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
    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val rawAssetName = info.apkFileName?.takeIf { it.isNotBlank() } ?: "librix-update.apk"
    val fileName = FormatUtils.sanitizeFileName(rawAssetName)
    val outFile = File(updatesDir, fileName)

    runCatching {
      val url = info.apkDownloadUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
        ?: throw IllegalStateException("No valid HTTPS APK asset found in this release.")
      val sumsUrl = info.sha256SumsUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
        ?: throw IllegalStateException("Release is missing $SHA256_SUMS_FILE; update aborted for safety.")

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

      // Fetch SHA256SUMS.txt from the same release and verify the APK digest before installing
      val sumsText = fetchSha256Sums(sumsUrl)
      val expectedHash = parseExpectedSha256(sumsText, rawAssetName)
        ?: throw IllegalStateException("Checksum entry for $rawAssetName not found in $SHA256_SUMS_FILE.")
      val actualHash = computeFileSha256Hex(outFile)
      if (!MessageDigest.isEqual(
          actualHash.toByteArray(Charsets.US_ASCII),
          expectedHash.toByteArray(Charsets.US_ASCII)
        )
      ) {
        outFile.delete()
        throw IllegalStateException("Update integrity check failed (SHA-256 mismatch). Downloaded file was deleted.")
      }

      withContext(Dispatchers.Main) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
      }
    }.onFailure {
      if (outFile.exists()) outFile.delete()
    }
  }

  private fun fetchSha256Sums(url: String): String {
    val req = Request.Builder().url(url).build()
    NetworkModule.okHttpClient.newCall(req).execute().use { res ->
      if (!res.isSuccessful) {
        throw IllegalStateException("Failed to download $SHA256_SUMS_FILE (HTTP ${res.code}).")
      }
      val stream = res.body?.byteStream() ?: throw IllegalStateException("Empty $SHA256_SUMS_FILE response.")
      val bytes = stream.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (true) {
          val r = input.read(buf)
          if (r == -1) break
          total += r
          if (total > MAX_SUMS_BYTES) {
            throw IllegalStateException("$SHA256_SUMS_FILE exceeds maximum allowed size.")
          }
          out.write(buf, 0, r)
        }
        out.toByteArray()
      }
      return bytes.toString(Charsets.UTF_8)
    }
  }

  internal fun parseExpectedSha256(sumsText: String, targetFileName: String): String? {
    val normalizedTarget = targetFileName.trim().removePrefix("./")
    for (rawLine in sumsText.lineSequence()) {
      val line = rawLine.trim()
      if (line.isEmpty() || line.startsWith("#")) continue
      val match = SHA256_LINE_REGEX.matchEntire(line) ?: continue
      val hash = match.groupValues[1].lowercase(Locale.US)
      val file = match.groupValues[2].trim().removePrefix("*").removePrefix("./")
      if (file == normalizedTarget) return hash
    }
    return null
  }

  internal fun computeFileSha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val buf = ByteArray(32 * 1024)
      while (true) {
        val r = input.read(buf)
        if (r == -1) break
        digest.update(buf, 0, r)
      }
    }
    return digest.digest().joinToString("") { b -> "%02x".format(Locale.US, b) }
  }

  internal data class ApkAssetCandidate(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long
  )

  internal fun selectBestApkAsset(
    candidates: List<ApkAssetCandidate>,
    supportedAbis: List<String>
  ): ApkAssetCandidate? {
    if (candidates.isEmpty()) return null
    val lowerAbis = supportedAbis.map { it.lowercase(Locale.US) }
    return candidates.minByOrNull { candidate ->
      val lowerName = candidate.name.lowercase(Locale.US)
      val abiIndex = lowerAbis.indexOfFirst { lowerName.contains(it) }
      when {
        abiIndex >= 0 -> abiIndex // 0, 1, 2... (preferred ABI first)
        lowerName.contains("universal") -> 10_000
        else -> 20_000
      }
    }
  }

  internal fun isNewerVersion(remote: String, local: String): Boolean {
    return compareSemVer(remote, local) > 0
  }

  private data class SemVer(
    val core: List<Long>,
    val preRelease: List<String>
  )

  private fun parseSemVer(raw: String): SemVer {
    val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("+")
    val coreStr = cleaned.substringBefore("-")
    val preStr = if (cleaned.contains("-")) cleaned.substringAfter("-") else ""
    val core = coreStr.split(".").map { it.toLongOrNull() ?: 0L }
    val pre = if (preStr.isEmpty()) emptyList() else preStr.split(".").filter { it.isNotEmpty() }
    return SemVer(core = core, preRelease = pre)
  }

  internal fun compareSemVer(remote: String, local: String): Int {
    val r = parseSemVer(remote)
    val l = parseSemVer(local)

    val maxCore = maxOf(r.core.size, l.core.size)
    for (i in 0 until maxCore) {
      val rc = r.core.getOrElse(i) { 0L }
      val lc = l.core.getOrElse(i) { 0L }
      if (rc != lc) return rc.compareTo(lc)
    }

    val rPre = r.preRelease
    val lPre = l.preRelease
    if (rPre.isEmpty() && lPre.isEmpty()) return 0
    if (rPre.isEmpty()) return 1 // Release without pre-release tag is newer
    if (lPre.isEmpty()) return -1

    val minPre = minOf(rPre.size, lPre.size)
    for (i in 0 until minPre) {
      val ri = rPre[i]
      val li = lPre[i]
      if (ri == li) continue
      val rNum = ri.toBigIntegerOrNull()?.takeIf { ri.all { ch -> ch.isDigit() } }
      val lNum = li.toBigIntegerOrNull()?.takeIf { li.all { ch -> ch.isDigit() } }
      return when {
        rNum != null && lNum != null -> rNum.compareTo(lNum)
        rNum != null -> -1 // Numeric identifiers have lower precedence than non-numeric
        lNum != null -> 1
        else -> ri.compareTo(li)
      }
    }
    return rPre.size.compareTo(lPre.size)
  }

  private const val SHA256_SUMS_FILE = "SHA256SUMS.txt"
  private const val MAX_SUMS_BYTES = 64 * 1024
  private val SHA256_LINE_REGEX = Regex("^([0-9a-fA-F]{64})\\s+(.+)$")
}
