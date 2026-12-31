package com.example.core

import android.net.Uri

sealed interface ArchiveDeepLink {
  data class ItemDetails(val identifier: String) : ArchiveDeepLink
  data class SearchQuery(val query: String) : ArchiveDeepLink
  data class WaybackUrl(val archivedUrl: String, val title: String) : ArchiveDeepLink
}

object ArchiveDeepLinkParser {

  fun parse(uri: Uri?): ArchiveDeepLink? {
    if (uri == null) return null
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.lowercase().orEmpty()
    val segments = uri.pathSegments.orEmpty()

    return when {
      host == "web.archive.org" && segments.firstOrNull() == "web" -> {
        val rawUrl = uri.toString()
        val label = segments.drop(2).joinToString("/").takeIf { it.isNotBlank() } ?: "Archived Webpage"
        ArchiveDeepLink.WaybackUrl(archivedUrl = rawUrl, title = label)
      }
      (host == "archive.org" || host == "www.archive.org") && segments.isNotEmpty() -> {
        when (segments[0].lowercase()) {
          "details", "download", "stream", "embed" -> {
            val id = segments.getOrNull(1)?.trim().orEmpty()
            val isSafeId = id.isNotBlank() &&
              !id.startsWith("@") &&
              !id.contains("..") &&
              !id.contains('/') &&
              !id.contains('\\') &&
              !id.contains('\u0000')
            if (isSafeId) {
              ArchiveDeepLink.ItemDetails(id)
            } else null
          }
          "search" -> {
            val q = uri.getQueryParameter("query")
              ?: uri.getQueryParameter("q")
              ?: ""
            ArchiveDeepLink.SearchQuery(q.trim())
          }
          else -> null
        }
      }
      else -> null
    }
  }
}
