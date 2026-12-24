package com.example.download

import com.example.core.FormatUtils
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import org.json.JSONObject

data class ParallelPartsMeta(
  val totalBytes: Long,
  val threads: Int,
  val etag: String? = null,
  val lastModified: String? = null
)

sealed class StorageCheckResult {
  data object Enough : StorageCheckResult()
  data class Insufficient(val requiredBytes: Long, val availableBytes: Long) : StorageCheckResult() {
    fun message(): String =
      "Not enough storage space. Need ${FormatUtils.formatBytes(requiredBytes)}, available ${FormatUtils.formatBytes(availableBytes)}."
  }
}

sealed class ChecksumResult {
  data object Skipped : ChecksumResult()
  data class Verified(val algorithm: String) : ChecksumResult()
  data class Mismatch(val algorithm: String, val expected: String, val actual: String) : ChecksumResult()
  data object Cancelled : ChecksumResult()
}

object DownloadIntegrityHelper {
  const val STORAGE_BUFFER_BYTES = 8L * 1024L * 1024L
  const val PROGRESS_DB_THROTTLE_MS = 3_000L
  const val PROGRESS_UI_TICK_MS = 500L

  fun partsMetaFile(targetFile: File): File =
    File(targetFile.parentFile, "${targetFile.name}.parts.meta")

  fun mergeTempFile(targetFile: File): File =
    File(targetFile.parentFile, "${targetFile.name}.merge.tmp")

  fun partFile(targetFile: File, index: Int): File =
    File(targetFile.parentFile, "${targetFile.name}.part$index")

  fun expectedPartRange(totalBytes: Long, threads: Int, index: Int): Pair<Long, Long> {
    val chunkSize = totalBytes / threads
    val start = index * chunkSize
    val end = if (index == threads - 1) totalBytes - 1 else start + chunkSize - 1
    return start to end
  }

  fun readPartsMeta(targetFile: File): ParallelPartsMeta? {
    val metaFile = partsMetaFile(targetFile)
    if (!metaFile.exists() || !metaFile.isFile) return null
    return runCatching {
      val json = JSONObject(metaFile.readText())
      val totalBytes = json.optLong("totalBytes", 0L)
      val threads = json.optInt("threads", 0)
      if (totalBytes <= 0L || threads !in 2..4) return@runCatching null
      ParallelPartsMeta(
        totalBytes = totalBytes,
        threads = threads,
        etag = json.optString("etag").takeIf { it.isNotBlank() },
        lastModified = json.optString("lastModified").takeIf { it.isNotBlank() }
      )
    }.getOrNull()
  }

  fun writePartsMeta(targetFile: File, meta: ParallelPartsMeta) {
    val metaFile = partsMetaFile(targetFile)
    val tmp = File(targetFile.parentFile, "${targetFile.name}.parts.meta.tmp")
    val json = JSONObject().apply {
      put("totalBytes", meta.totalBytes)
      put("threads", meta.threads)
      if (!meta.etag.isNullOrBlank()) put("etag", meta.etag)
      if (!meta.lastModified.isNullOrBlank()) put("lastModified", meta.lastModified)
    }
    FileOutputStream(tmp).use { out ->
      out.write(json.toString().toByteArray(Charsets.UTF_8))
      out.fd.sync()
    }
    if (!tmp.renameTo(metaFile)) {
      metaFile.delete()
      tmp.renameTo(metaFile)
    }
  }

  fun savedDownloadedBytes(targetFile: File): Long {
    val meta = readPartsMeta(targetFile)
    if (meta != null) {
      var sum = 0L
      for (idx in 0 until meta.threads) {
        val part = partFile(targetFile, idx)
        if (part.exists() && part.isFile) {
          val (start, end) = expectedPartRange(meta.totalBytes, meta.threads, idx)
          val maxLen = (end - start + 1).coerceAtLeast(0L)
          sum += part.length().coerceAtMost(maxLen)
        }
      }
      return sum
    }
    return if (targetFile.exists() && targetFile.isFile) targetFile.length() else 0L
  }

  fun deletePartArtifacts(targetFile: File) {
    val parent = targetFile.parentFile ?: return
    val baseName = targetFile.name
    partsMetaFile(targetFile).delete()
    File(parent, "$baseName.parts.meta.tmp").delete()
    mergeTempFile(targetFile).delete()
    parent.listFiles()?.forEach { candidate ->
      val name = candidate.name
      if (name.startsWith("$baseName.part")) {
        val suffix = name.removePrefix("$baseName.part")
        if (suffix.isNotEmpty() && suffix.all { it.isDigit() }) {
          candidate.delete()
        }
      }
    }
  }

  /**
   * RFC 9110 §13.1.5: If-Range only accepts a strong ETag (not starting with W/)
   * or an HTTP-date (Last-Modified). Prefer strong ETag when present.
   */
  fun selectIfRangeValidator(etag: String?, lastModified: String?): String? {
    val cleanEtag = etag?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanEtag != null && !cleanEtag.startsWith("W/", ignoreCase = true)) {
      return cleanEtag
    }
    return lastModified?.trim()?.takeIf { it.isNotEmpty() }
  }

  fun parseContentRangeTotal(contentRange: String?): Long? {
    if (contentRange.isNullOrBlank()) return null
    val slashIdx = contentRange.lastIndexOf('/')
    if (slashIdx < 0 || slashIdx == contentRange.length - 1) return null
    val totalPart = contentRange.substring(slashIdx + 1).trim()
    if (totalPart == "*") return null
    return totalPart.toLongOrNull()?.takeIf { it > 0L }
  }

  fun isRemoteChanged(
    savedEtag: String?,
    savedLastModified: String?,
    responseEtag: String?,
    responseLastModified: String?,
    expectedTotalBytes: Long,
    responseContentRange: String?
  ): Boolean {
    val rangeTotal = parseContentRangeTotal(responseContentRange)
    if (expectedTotalBytes > 0L && rangeTotal != null && rangeTotal != expectedTotalBytes) {
      return true
    }
    val oldEtag = savedEtag?.trim()?.takeIf { it.isNotEmpty() }
    val newEtag = responseEtag?.trim()?.takeIf { it.isNotEmpty() }
    if (oldEtag != null && newEtag != null && oldEtag != newEtag) {
      return true
    }
    if (oldEtag == null) {
      val oldLm = savedLastModified?.trim()?.takeIf { it.isNotEmpty() }
      val newLm = responseLastModified?.trim()?.takeIf { it.isNotEmpty() }
      if (oldLm != null && newLm != null && oldLm != newLm) {
        return true
      }
    }
    return false
  }

  fun checkStorageSpace(
    requiredBytes: Long,
    availableBytes: Long,
    bufferBytes: Long = STORAGE_BUFFER_BYTES
  ): StorageCheckResult {
    if (requiredBytes <= 0L) return StorageCheckResult.Enough
    val totalNeeded = requiredBytes + bufferBytes.coerceAtLeast(0L)
    return if (availableBytes < totalNeeded) {
      StorageCheckResult.Insufficient(requiredBytes = totalNeeded, availableBytes = availableBytes.coerceAtLeast(0L))
    } else {
      StorageCheckResult.Enough
    }
  }

  fun atomicMergeParts(
    partFiles: List<File>,
    tempFile: File,
    targetFile: File,
    expectedTotalBytes: Long
  ): Boolean {
    tempFile.delete()
    return runCatching {
      FileOutputStream(tempFile).use { out ->
        val buffer = ByteArray(64 * 1024)
        for (part in partFiles) {
          FileInputStream(part).use { input ->
            while (true) {
              val read = input.read(buffer)
              if (read == -1) break
              out.write(buffer, 0, read)
            }
          }
        }
        out.flush()
        out.fd.sync()
      }
      if (expectedTotalBytes > 0L && tempFile.length() != expectedTotalBytes) {
        tempFile.delete()
        return@runCatching false
      }
      val renamed = tempFile.renameTo(targetFile) || run {
        if (targetFile.exists()) targetFile.delete()
        tempFile.renameTo(targetFile)
      }
      if (!renamed) {
        tempFile.delete()
        return@runCatching false
      }
      true
    }.getOrElse {
      tempFile.delete()
      false
    }
  }

  fun verifyFileChecksum(
    file: File,
    expectedMd5: String?,
    expectedSha1: String?,
    shouldStop: () -> Boolean = { false }
  ): ChecksumResult {
    val cleanSha1 = expectedSha1?.trim()?.lowercase()?.takeIf { it.length == 40 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
    val cleanMd5 = expectedMd5?.trim()?.lowercase()?.takeIf { it.length == 32 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }

    val (algorithm, expected) = when {
      cleanSha1 != null -> "SHA-1" to cleanSha1
      cleanMd5 != null -> "MD5" to cleanMd5
      else -> return ChecksumResult.Skipped
    }

    val digest = MessageDigest.getInstance(algorithm)
    val buffer = ByteArray(64 * 1024)
    FileInputStream(file).use { input ->
      while (true) {
        if (shouldStop()) return ChecksumResult.Cancelled
        val read = input.read(buffer)
        if (read == -1) break
        digest.update(buffer, 0, read)
      }
    }
    val actual = digest.digest().joinToString("") { "%02x".format(it) }
    return if (actual.equals(expected, ignoreCase = true)) {
      ChecksumResult.Verified(algorithm)
    } else {
      ChecksumResult.Mismatch(algorithm = algorithm, expected = expected, actual = actual)
    }
  }
}
