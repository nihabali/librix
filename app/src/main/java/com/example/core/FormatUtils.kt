package com.example.core

import java.io.File
import java.net.URI
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FormatUtils {

  fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(0, units.lastIndex)
    val value = bytes / 1024.0.pow(exp.toDouble())
    return if (exp == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[exp])
  }

  fun formatSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond <= 0L) return "0 B/s"
    return "${formatBytes(bytesPerSecond)}/s"
  }

  fun formatEta(seconds: Long): String {
    if (seconds <= 0L) return "Calculating…"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return when {
      h > 0 -> String.format(Locale.US, "%dh %dm", h, m)
      m > 0 -> String.format(Locale.US, "%dm %ds", m, s)
      else -> String.format(Locale.US, "%ds", s)
    }
  }

  fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
  }

  fun formatWaybackTimestamp(ts: String): String {
    if (ts.length < 8) return ts
    val y = ts.substring(0, 4)
    val m = ts.substring(4, 6)
    val d = ts.substring(6, 8)
    val time = if (ts.length >= 14) {
      " ${ts.substring(8, 10)}:${ts.substring(10, 12)}:${ts.substring(12, 14)}"
    } else ""
    return "$y-$m-$d$time"
  }

  fun normalizeAndValidateWebUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
      trimmed.startsWith("https://", ignoreCase = true)
    ) {
      trimmed
    } else {
      "https://$trimmed"
    }
    return try {
      val uri = URI(withScheme)
      val scheme = uri.scheme?.lowercase(Locale.US)
      val host = uri.host
      if ((scheme == "http" || scheme == "https") && !host.isNullOrBlank() && host.contains(".")) {
        uri.toString()
      } else {
        null
      }
    } catch (_: Exception) {
      null
    }
  }

  fun sanitizeFileName(name: String): String {
    val base = name.substringAfterLast('/').substringAfterLast('\\')
    val sanitized = base
      .replace(Regex("[^a-zA-Z0-9._-]"), "_")
      .replace(Regex("\\.{2,}"), "_")
      .trimStart('.')
      .take(120)
    return if (sanitized.isBlank() || sanitized.all { it == '_' || it == '.' || it == '-' }) {
      "archive_file"
    } else {
      sanitized
    }
  }

  /**
   * Returns true only when [host] is archive.org or a valid subdomain of archive.org.
   */
  fun isArchiveHost(host: String): Boolean {
    val normalized = host.trim().lowercase(Locale.US).trimEnd('.')
    if (normalized.isEmpty() || !normalized.matches(Regex("^[a-z0-9.-]+$"))) return false
    return normalized == "archive.org" || normalized.endsWith(".archive.org")
  }

  /**
   * Returns true only when [raw] is a valid HTTPS URL pointing to archive.org
   * or a subdomain of archive.org (without userinfo or unexpected ports).
   */
  fun isAllowedArchiveDownloadUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    return runCatching {
      val uri = URI(trimmed)
      val scheme = uri.scheme?.lowercase(Locale.US) ?: return@runCatching false
      if (scheme != "https") return@runCatching false
      if (uri.userInfo != null) return@runCatching false
      val port = uri.port
      if (port != -1 && port != 443) return@runCatching false
      val host = uri.host ?: return@runCatching false
      isArchiveHost(host)
    }.getOrDefault(false)
  }

  /**
   * Verifies [file]'s canonical path is strictly inside [baseDir].
   */
  fun isFileInsideDirectory(file: File, baseDir: File): Boolean {
    return runCatching {
      val baseCanonical = baseDir.canonicalPath
      val targetCanonical = file.canonicalPath
      val prefix = if (baseCanonical.endsWith(File.separator)) baseCanonical else baseCanonical + File.separator
      targetCanonical.startsWith(prefix)
    }.getOrDefault(false)
  }

  fun thumbnailUrlFor(identifier: String): String =
    "https://archive.org/services/img/$identifier"

  fun detailsUrlFor(identifier: String): String =
    "https://archive.org/details/$identifier"

  fun formatCompactCount(count: Long): String {
    return when {
      count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
      count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
      else -> count.toString()
    }
  }

  fun formatReviewDate(raw: String): String {
    val clean = raw.trim()
    if (clean.length >= 10 && clean[4] == '-' && clean[7] == '-') {
      return clean.substring(0, 10)
    }
    return clean.take(16)
  }

  /**
   * Canonical list of supported video file extensions shared across models,
   * navigation, uploads, and playback engine selection.
   */
  val VIDEO_EXTENSIONS: Set<String> = setOf(
    "mp4", "m4v", "mkv", "webm", "ogv", "avi", "mov",
    "mpg", "mpeg", "wmv", "flv", "3gp", "ts", "m2ts", "vob"
  )

  /**
   * Extensions routed directly to libVLC because Media3 ExoPlayer lacks
   * reliable built-in decoding (e.g., Theora .ogv, legacy containers).
   */
  val VLC_PREFERRED_EXTENSIONS: Set<String> = setOf(
    "ogv", "avi", "mpg", "mpeg", "wmv", "flv", "vob"
  )

  fun fileExtensionOf(fileNameOrUrl: String): String {
    val clean = fileNameOrUrl
      .substringBefore('#')
      .substringBefore('?')
      .substringAfterLast('/')
      .substringAfterLast('\\')
    val dot = clean.lastIndexOf('.')
    if (dot < 0 || dot == clean.lastIndex) return ""
    return clean.substring(dot + 1).lowercase(Locale.US)
  }

  fun isVideoFileName(fileNameOrUrl: String): Boolean {
    val ext = fileExtensionOf(fileNameOrUrl)
    return ext.isNotEmpty() && ext in VIDEO_EXTENSIONS
  }

  fun prefersLibVlc(fileNameOrUrl: String): Boolean {
    val ext = fileExtensionOf(fileNameOrUrl)
    return ext.isNotEmpty() && ext in VLC_PREFERRED_EXTENSIONS
  }

  fun downloadUrlFor(identifier: String, fileName: String): String {
    val encodedPath = fileName.split("/").joinToString("/") { segment ->
      java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }
    return "https://archive.org/download/$identifier/$encodedPath"
  }
}
