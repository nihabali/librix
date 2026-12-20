package com.example.download

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Lightweight in-memory live telemetry for active downloads.
 * Avoids Room schema migrations while exposing real-time thread counts,
 * range-resume capability, retry attempts, and destination hints to the UI.
 */
data class DownloadLiveStats(
  val taskId: String,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val activeThreads: Int = 1,
  val maxThreads: Int = 1,
  val supportsRange: Boolean = false,
  val retryAttempt: Int = 0,
  val maxRetries: Int = 0,
  val speedBytesPerSec: Long = 0L,
  val etaSeconds: Long = 0L,
  val destinationHint: String = "",
  val categoryLabel: String = "",
  val statusMessage: String = "",
  val startedAtMs: Long = System.currentTimeMillis()
)

object DownloadRuntimeRegistry {
  private val _stats = MutableStateFlow<Map<String, DownloadLiveStats>>(emptyMap())
  val stats: StateFlow<Map<String, DownloadLiveStats>> = _stats.asStateFlow()

  fun update(entry: DownloadLiveStats) {
    _stats.update { current -> current + (entry.taskId to entry) }
  }

  fun remove(taskId: String) {
    _stats.update { current -> current - taskId }
  }

  fun get(taskId: String): DownloadLiveStats? = _stats.value[taskId]
}
