package com.example.core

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
    return name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(120).ifBlank { "archive_file" }
  }

  fun thumbnailUrlFor(identifier: String): String =
    "https://archive.org/services/img/$identifier"

  fun detailsUrlFor(identifier: String): String =
    "https://archive.org/details/$identifier"

  fun downloadUrlFor(identifier: String, fileName: String): String {
    val encodedPath = fileName.split("/").joinToString("/") { segment ->
      java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }
    return "https://archive.org/download/$identifier/$encodedPath"
  }
}
