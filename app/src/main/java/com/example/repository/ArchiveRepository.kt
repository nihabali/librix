package com.example.repository

import com.example.authentication.ArchiveAuthManager
import com.example.core.AppResult
import com.example.domain.model.ArchiveItem
import com.example.domain.model.ItemMetadata
import com.example.domain.model.MediaTypeFilter
import com.example.domain.model.SearchFieldScope
import com.example.domain.model.SearchFilter
import com.example.domain.model.SortOption
import com.example.domain.model.WaybackAvailability
import com.example.domain.model.WaybackSnapshot
import com.example.network.ArchiveApiService
import com.example.network.ArchiveResponseParser
import com.example.network.SearchPageResult
import com.example.network.WaybackCdxApiService
import com.example.network.safeString
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HomeFeedData(
  val featured: List<ArchiveItem>,
  val trending: List<ArchiveItem>,
  val recentlyAdded: List<ArchiveItem>,
  val popularBooks: List<ArchiveItem>,
  val popularAudio: List<ArchiveItem>,
  val popularMovies: List<ArchiveItem>,
  val softwareAndGames: List<ArchiveItem>,
  val historicalImages: List<ArchiveItem>,
  val recommendedCollections: List<ArchiveItem>
)

class ArchiveRepository(
  private val api: ArchiveApiService,
  private val waybackCdxApi: WaybackCdxApiService,
  private val authManager: ArchiveAuthManager
) {

  fun buildLuceneQuery(filter: SearchFilter): String {
    val parts = mutableListOf<String>()
    val q = filter.query.trim()
    if (q.isNotBlank()) {
      val escaped = q.replace("\"", "\\\"")
      val clause = when (filter.scope) {
        SearchFieldScope.ALL -> "($escaped)"
        SearchFieldScope.TITLE -> "title:(\"$escaped\")"
        SearchFieldScope.CREATOR -> "creator:(\"$escaped\")"
        SearchFieldScope.SUBJECT -> "subject:(\"$escaped\")"
        SearchFieldScope.IDENTIFIER -> "identifier:($escaped)"
      }
      parts += clause
    }
    filter.mediaType.apiMediaType?.let { mt ->
      parts += "mediatype:$mt"
    }
    if (filter.yearFrom.isNotBlank() || filter.yearTo.isNotBlank()) {
      val from = filter.yearFrom.trim().ifBlank { "*" }
      val to = filter.yearTo.trim().ifBlank { "*" }
      parts += "year:[$from TO $to]"
    }
    if (filter.creator.isNotBlank()) {
      parts += "creator:(\"${filter.creator.trim().replace("\"", "\\\"")}\")"
    }
    if (filter.language.isNotBlank()) {
      parts += "language:(\"${filter.language.trim().replace("\"", "\\\"")}\")"
    }
    if (filter.collection.isNotBlank()) {
      parts += "collection:(${filter.collection.trim()})"
    }
    if (filter.format.isNotBlank()) {
      parts += "format:(\"${filter.format.trim().replace("\"", "\\\"")}\")"
    }
    if (filter.publicOnly) {
      parts += "-access-restricted-item:true"
    }
    return if (parts.isEmpty()) "mediatype:(texts OR audio OR movies OR software OR image)" else parts.joinToString(" AND ")
  }

  suspend fun search(
    filter: SearchFilter,
    page: Int = 1,
    rows: Int = 24
  ): AppResult<SearchPageResult> = withContext(Dispatchers.IO) {
    runCatching {
      val lucene = buildLuceneQuery(filter)
      val sortList = if (filter.sort.apiSort.isNotBlank()) listOf(filter.sort.apiSort) else emptyList()
      val response = api.advancedSearch(
        query = lucene,
        sort = sortList,
        rows = rows,
        page = page
      )
      if (!response.isSuccessful) {
        throw IOException("Internet Archive search returned HTTP ${response.code()}")
      }
      val body = response.body()?.safeString().orEmpty()
      ArchiveResponseParser.parseSearchResponse(body, excludeRestricted = filter.publicOnly)
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = { AppResult.Error(friendlyError(it), it) }
    )
  }

  suspend fun fetchRawQuery(
    luceneQuery: String,
    sort: String = "downloads desc",
    rows: Int = 16,
    page: Int = 1,
    excludeRestricted: Boolean = true
  ): AppResult<SearchPageResult> = withContext(Dispatchers.IO) {
    runCatching {
      val sortList = if (sort.isNotBlank()) listOf(sort) else emptyList()
      val response = api.advancedSearch(
        query = luceneQuery,
        sort = sortList,
        rows = rows,
        page = page
      )
      if (!response.isSuccessful) {
        throw IOException("Internet Archive returned HTTP ${response.code()}")
      }
      val body = response.body()?.safeString().orEmpty()
      ArchiveResponseParser.parseSearchResponse(body, excludeRestricted = excludeRestricted)
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = { AppResult.Error(friendlyError(it), it) }
    )
  }

  suspend fun fetchSuggestions(prefix: String): List<String> = withContext(Dispatchers.IO) {
    val clean = prefix.trim()
    if (clean.length < 2) return@withContext emptyList()
    runCatching {
      val q = "title:(${clean.replace("\"", "")}*) AND -access-restricted-item:true"
      val response = api.advancedSearch(
        query = q,
        fields = listOf("title", "identifier"),
        sort = listOf("downloads desc"),
        rows = 8,
        page = 1
      )
      if (!response.isSuccessful) return@withContext emptyList()
      val parsed = ArchiveResponseParser.parseSearchResponse(
        response.body()?.safeString().orEmpty(),
        excludeRestricted = true
      )
      parsed.items.map { it.title }.distinct().take(6)
    }.getOrDefault(emptyList())
  }

  suspend fun fetchHomeFeed(category: MediaTypeFilter): AppResult<HomeFeedData> =
    withContext(Dispatchers.IO) {
      val catFilter = category.apiMediaType?.let { " AND mediatype:$it" } ?: ""
      val pubGuard = "-access-restricted-item:true"

      suspend fun pull(query: String, sort: String, rows: Int = 12): List<ArchiveItem> {
        return when (val res = fetchRawQuery(query, sort = sort, rows = rows, page = 1)) {
          is AppResult.Success -> res.data.items
          else -> emptyList()
        }
      }

      runCatching {
        val featured = pull(
          "($pubGuard$catFilter) AND (collection:opensource OR collection:librivoxaudio OR collection:prelinger OR collection:softwarelibrary_msdos)",
          "downloads desc",
          10
        )
        val trending = pull(
          "$pubGuard$catFilter",
          "week desc",
          12
        ).ifEmpty { pull("$pubGuard$catFilter", "downloads desc", 12) }

        val recentlyAdded = pull(
          "$pubGuard$catFilter",
          "addeddate desc",
          12
        )

        val popularBooks = if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.BOOKS || category == MediaTypeFilter.TEXTS) {
          pull("mediatype:texts AND $pubGuard AND (format:EPUB OR format:\"Text PDF\")", "downloads desc", 12)
        } else emptyList()

        val popularAudio = if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.AUDIO) {
          pull("mediatype:audio AND $pubGuard", "downloads desc", 12)
        } else emptyList()

        val popularMovies = if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.VIDEO) {
          pull("mediatype:movies AND $pubGuard", "downloads desc", 12)
        } else emptyList()

        val software = if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.SOFTWARE) {
          pull("mediatype:software AND $pubGuard", "downloads desc", 12)
        } else emptyList()

        val images = if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.IMAGES) {
          pull("mediatype:image AND $pubGuard", "downloads desc", 12)
        } else emptyList()

        val collections = if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.OTHER) {
          pull("mediatype:collection AND $pubGuard", "downloads desc", 10)
        } else emptyList()

        val anySucceeded = featured.isNotEmpty() || trending.isNotEmpty() ||
          recentlyAdded.isNotEmpty() || popularBooks.isNotEmpty() ||
          popularAudio.isNotEmpty() || popularMovies.isNotEmpty() ||
          software.isNotEmpty() || images.isNotEmpty() || collections.isNotEmpty()

        if (!anySucceeded) {
          throw IOException("Could not load items from Internet Archive. Check your connection and retry.")
        }

        HomeFeedData(
          featured = featured,
          trending = trending,
          recentlyAdded = recentlyAdded,
          popularBooks = popularBooks,
          popularAudio = popularAudio,
          popularMovies = popularMovies,
          softwareAndGames = software,
          historicalImages = images,
          recommendedCollections = collections
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(friendlyError(it), it) }
      )
    }

  suspend fun getItemMetadata(identifier: String): AppResult<ItemMetadata> =
    withContext(Dispatchers.IO) {
      runCatching {
        val response = api.getItemMetadata(identifier)
        if (!response.isSuccessful) {
          throw IOException("Metadata request failed (HTTP ${response.code()})")
        }
        val body = response.body()?.safeString().orEmpty()
        ArchiveResponseParser.parseItemMetadata(identifier, body)
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(friendlyError(it), it) }
      )
    }

  suspend fun checkWaybackAvailability(url: String): AppResult<WaybackAvailability> =
    withContext(Dispatchers.IO) {
      runCatching {
        val response = api.checkWaybackAvailability(url)
        if (!response.isSuccessful) {
          throw IOException("Wayback Availability API returned HTTP ${response.code()}")
        }
        val body = response.body()?.safeString().orEmpty()
        ArchiveResponseParser.parseWaybackAvailability(url, body)
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(friendlyError(it), it) }
      )
    }

  suspend fun searchWaybackCdx(
    url: String,
    fromYear: Int? = null,
    toYear: Int? = null
  ): AppResult<List<WaybackSnapshot>> = withContext(Dispatchers.IO) {
    runCatching {
      val response = waybackCdxApi.searchCdx(
        url = url,
        from = fromYear?.let { "${it}0101" },
        to = toYear?.let { "${it}1231" }
      )
      if (!response.isSuccessful) {
        throw IOException("Wayback CDX API returned HTTP ${response.code()}")
      }
      val body = response.body()?.safeString().orEmpty()
      ArchiveResponseParser.parseWaybackCdx(body)
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = { AppResult.Error(friendlyError(it), it) }
    )
  }

  suspend fun fetchAccountFavorites(): AppResult<List<ArchiveItem>> =
    withContext(Dispatchers.IO) {
      val cookie = authManager.getEncryptedCookieHeader()
        ?: return@withContext AppResult.Error("Sign in to access your Internet Archive favorites.", isRetryable = false)
      runCatching {
        val response = api.getUserBookmarksJson(cookie = cookie)
        if (!response.isSuccessful) {
          throw IOException("Unable to load Internet Archive favorites (HTTP ${response.code()})")
        }
        val raw = response.body()?.safeString().orEmpty()
        ArchiveResponseParser.parseUserBookmarksIdentifiers(raw)
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(friendlyError(it), it) }
      )
    }

  suspend fun fetchAccountUploads(emailOrUsername: String): AppResult<List<ArchiveItem>> =
    withContext(Dispatchers.IO) {
      if (emailOrUsername.isBlank()) return@withContext AppResult.Success(emptyList())
      val escaped = emailOrUsername.trim().replace("\"", "\\\"")
      when (val res = fetchRawQuery("uploader:\"$escaped\" OR submitter:\"$escaped\"", sort = "addeddate desc", rows = 30)) {
        is AppResult.Success -> AppResult.Success(res.data.items)
        is AppResult.Error -> res
        is AppResult.Loading -> AppResult.Loading
      }
    }

  private fun friendlyError(t: Throwable): String {
    return when (t) {
      is java.net.UnknownHostException -> "No internet connection. Check your network and try again."
      is java.net.SocketTimeoutException -> "Internet Archive timed out. Please try again."
      else -> t.message ?: "Unexpected error communicating with Internet Archive."
    }
  }
}
