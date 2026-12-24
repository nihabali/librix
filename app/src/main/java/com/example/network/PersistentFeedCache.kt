package com.example.network

import java.io.File
import java.security.MessageDigest

/**
 * Lightweight persistent disk cache for Archive JSON responses so reopening the app
 * renders previously loaded feeds, collections, searches, and item details immediately
 * without re-fetching from the network unless refreshed or searching something new.
 */
class PersistentFeedCache(cacheRootDir: File) {

  private val dir = File(cacheRootDir, "feed_cache").apply {
    if (!exists()) mkdirs()
  }

  fun read(key: String, maxAgeMs: Long = DEFAULT_MAX_AGE_MS): String? {
    val file = fileFor(key)
    if (!file.exists() || !file.isFile) return null
    val age = System.currentTimeMillis() - file.lastModified()
    if (age > maxAgeMs) return null
    return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
  }

  fun write(key: String, rawJson: String) {
    if (rawJson.isBlank()) return
    val file = fileFor(key)
    runCatching {
      if (!dir.exists()) dir.mkdirs()
      file.writeText(rawJson, Charsets.UTF_8)
      pruneIfNeeded()
    }
  }

  fun clear() {
    runCatching { dir.listFiles()?.forEach { it.delete() } }
  }

  private fun fileFor(key: String): File {
    val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
    val hex = digest.joinToString("") { "%02x".format(it) }.take(32)
    return File(dir, "$hex.json")
  }

  private fun pruneIfNeeded() {
    val files = dir.listFiles()?.filter { it.isFile } ?: return
    if (files.size <= MAX_ENTRIES) return
    files.sortedBy { it.lastModified() }
      .take(files.size - MAX_ENTRIES)
      .forEach { runCatching { it.delete() } }
  }

  companion object {
    const val DEFAULT_MAX_AGE_MS: Long = 7L * 24L * 60L * 60L * 1000L // 7 days
    private const val MAX_ENTRIES = 160
  }
}
