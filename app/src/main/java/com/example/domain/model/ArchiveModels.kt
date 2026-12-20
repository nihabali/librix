package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class MediaTypeFilter(
  val id: String,
  val label: String,
  val apiMediaType: String?
) {
  ALL("all", "All", null),
  BOOKS("books", "Books", "texts"),
  AUDIO("audio", "Audio", "audio"),
  VIDEO("video", "Video", "movies"),
  SOFTWARE("software", "Software", "software"),
  IMAGES("images", "Images", "image"),
  TEXTS("texts", "Texts", "texts"),
  WEB("web", "Web Archives", "web"),
  OTHER("other", "Other", "data");

  companion object {
    fun fromId(id: String): MediaTypeFilter =
      entries.firstOrNull { it.id == id } ?: ALL
  }
}

enum class SortOption(val id: String, val label: String, val apiSort: String) {
  RELEVANCE("relevance", "Relevance", ""),
  POPULARITY("popularity", "Most Viewed", "downloads desc"),
  DATE_ADDED("date_added", "Date Added", "addeddate desc"),
  PUBLICATION_DATE("pub_date", "Publication Date", "date desc"),
  TITLE("title", "Title (A–Z)", "titleSorter asc");

  companion object {
    fun fromId(id: String): SortOption = entries.firstOrNull { it.id == id } ?: RELEVANCE
  }
}

enum class ViewMode(val id: String, val label: String) {
  STANDARD_CARD("standard", "Grid View"),
  COMPACT_CARD("compact", "List View"),
  LIST("list", "List View"),
  GRID("grid", "Grid View");

  val isGrid: Boolean get() = this == GRID || this == STANDARD_CARD

  companion object {
    val displayEntries: List<ViewMode> = listOf(GRID, LIST)

    fun fromId(id: String): ViewMode = when (id) {
      "list", "compact" -> LIST
      "grid", "standard" -> GRID
      else -> GRID
    }
  }
}

enum class SearchFieldScope(val id: String, val label: String) {
  ALL("all", "All Fields"),
  TITLE("title", "Title"),
  CREATOR("creator", "Creator"),
  SUBJECT("subject", "Subject"),
  IDENTIFIER("identifier", "Identifier")
}

@Immutable
data class SearchFilter(
  val query: String = "",
  val scope: SearchFieldScope = SearchFieldScope.ALL,
  val mediaType: MediaTypeFilter = MediaTypeFilter.ALL,
  val yearFrom: String = "",
  val yearTo: String = "",
  val creator: String = "",
  val language: String = "",
  val collection: String = "",
  val format: String = "",
  val publicOnly: Boolean = true,
  val sort: SortOption = SortOption.RELEVANCE
)

@Immutable
data class ArchiveItem(
  val identifier: String,
  val title: String,
  val creator: String,
  val mediaType: String,
  val date: String,
  val description: String,
  val downloads: Long,
  val primaryFormat: String,
  val collection: List<String>,
  val subjects: List<String>,
  val language: String,
  val thumbnailUrl: String,
  val isRestricted: Boolean = false,
  val favoritesCount: Long = 0L,
  val avgRating: Float? = null,
  val reviewCount: Int = 0
)

@Immutable
data class ArchiveReview(
  val title: String,
  val body: String,
  val reviewer: String,
  val date: String,
  val stars: Int
)

@Immutable
data class ArchiveFile(
  val name: String,
  val format: String,
  val sizeBytes: Long,
  val source: String,
  val title: String?,
  val track: String?,
  val lengthSeconds: Double?,
  val md5: String?,
  val isPrivate: Boolean = false,
  val sha1: String? = null
) {
  val isPdf: Boolean
    get() = name.endsWith(".pdf", ignoreCase = true) || format.contains("PDF", ignoreCase = true)

  val isEpub: Boolean
    get() = name.endsWith(".epub", ignoreCase = true) || format.contains("EPUB", ignoreCase = true)

  val isAudio: Boolean
    get() {
      val lower = name.lowercase()
      return lower.endsWith(".mp3") || lower.endsWith(".ogg") || lower.endsWith(".flac") ||
        lower.endsWith(".m4a") || lower.endsWith(".wav") || lower.endsWith(".opus")
    }

  val isVideo: Boolean
    get() {
      val lower = name.lowercase()
      return lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".webm") ||
        lower.endsWith(".ogv") || lower.endsWith(".m4v")
    }

  val isSubtitle: Boolean
    get() {
      val lower = name.lowercase()
      return lower.endsWith(".srt") || lower.endsWith(".vtt")
    }

  val isImage: Boolean
    get() {
      val lower = name.lowercase()
      return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
        lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp") ||
        format.contains("JPEG", ignoreCase = true) || format.contains("PNG", ignoreCase = true)
    }

  val isStreamableOrReadable: Boolean
    get() = isPdf || isEpub || isAudio || isVideo || isImage
}

@Immutable
data class ItemMetadata(
  val identifier: String,
  val title: String,
  val creator: String,
  val description: String,
  val publicationDate: String,
  val publisher: String,
  val language: String,
  val subjects: List<String>,
  val collections: List<String>,
  val mediaType: String,
  val licenseUrl: String?,
  val rights: String?,
  val downloads: Long?,
  val itemSizeBytes: Long?,
  val files: List<ArchiveFile>,
  val isRestricted: Boolean,
  val isDark: Boolean,
  val thumbnailUrl: String,
  val favoritesCount: Long? = null,
  val avgRating: Float? = null,
  val reviewCount: Int = 0,
  val reviews: List<ArchiveReview> = emptyList()
)
