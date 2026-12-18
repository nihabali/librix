package com.example.domain.model

data class WaybackAvailability(
  val originalUrl: String,
  val available: Boolean,
  val archivedUrl: String?,
  val timestamp: String?,
  val status: String?
)

data class WaybackSnapshot(
  val timestamp: String,
  val originalUrl: String,
  val mimeType: String,
  val statusCode: String,
  val digest: String,
  val length: Long
) {
  val archivedUrl: String
    get() = "https://web.archive.org/web/$timestamp/$originalUrl"

  val year: Int
    get() = timestamp.take(4).toIntOrNull() ?: 0

  val month: Int
    get() = timestamp.drop(4).take(2).toIntOrNull() ?: 1

  val day: Int
    get() = timestamp.drop(6).take(2).toIntOrNull() ?: 1
}
