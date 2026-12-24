package com.example.repository

import com.example.authentication.ArchiveAuthManager
import com.example.core.AppResult
import com.example.domain.model.ArchiveItem
import com.example.domain.model.ItemMetadata
import com.example.domain.model.MediaTypeFilter
import com.example.domain.model.SearchFieldScope
import com.example.domain.model.SearchFilter
import com.example.domain.model.WaybackAvailability
import com.example.domain.model.WaybackSnapshot
import com.example.network.ArchiveApiService
import com.example.network.ArchiveResponseParser
import com.example.network.NetworkModule
import com.example.network.PersistentFeedCache
import com.example.network.SearchPageResult
import com.example.network.WaybackCdxApiService
import com.example.network.safeString
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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

private data class CacheEntry<T>(val data: T, val storedAtMs: Long)
private data class CachedItemStats(
  val downloads: Long?,
  val favoritesCount: Long?,
  val avgRating: Float?,
  val reviewCount: Int
)

class ArchiveRepository(
  private val api: ArchiveApiService,
  private val waybackCdxApi: WaybackCdxApiService,
  private val authManager: ArchiveAuthManager,
  private val diskCache: PersistentFeedCache? = null
) {

  private val cacheTtlMs = 30L * 60L * 1000L // 30 minutes in-memory, 7 days on disk
  private val homeFeedCache = ConcurrentHashMap<String, CacheEntry<HomeFeedData>>()
  private val queryCache = ConcurrentHashMap<String, CacheEntry<SearchPageResult>>()
  private val metadataCache = ConcurrentHashMap<String, CacheEntry<ItemMetadata>>()
  private val itemStatsCache = ConcurrentHashMap<String, CachedItemStats>()

  private fun cacheStatsFromItems(items: List<ArchiveItem>) {
    for (item in items) {
      if (item.downloads > 0L || item.favoritesCount > 0L || item.avgRating != null || item.reviewCount > 0) {
        itemStatsCache[item.identifier] = CachedItemStats(
          downloads = item.downloads.takeIf { it > 0L },
          favoritesCount = item.favoritesCount.takeIf { it > 0L },
          avgRating = item.avgRating,
          reviewCount = item.reviewCount
        )
      }
    }
  }

  private fun applyCachedOrLiveStats(meta: ItemMetadata, live: CachedItemStats?): ItemMetadata {
    if (live == null) return meta
    return meta.copy(
      downloads = meta.downloads ?: live.downloads,
      favoritesCount = meta.favoritesCount ?: live.favoritesCount,
      avgRating = meta.avgRating ?: live.avgRating,
      reviewCount = maxOf(meta.reviewCount, live.reviewCount)
    )
  }

  private suspend fun fetchLiveItemStats(identifier: String): CachedItemStats? {
    return runCatching {
      val escapedId = identifier.replace("\\", "\\\\").replace("\"", "\\\"")
      val response = api.advancedSearch(
        query = "identifier:\"$escapedId\"",
        fields = listOf("identifier", "downloads", "num_favorites", "avg_rating", "num_reviews"),
        rows = 1,
        page = 1
      )
      if (!response.isSuccessful) return@runCatching null
      val parsed = ArchiveResponseParser.parseSearchResponse(
        response.body()?.safeString().orEmpty(),
        excludeRestricted = false
      )
      val match = parsed.items.firstOrNull { it.identifier == identifier } ?: parsed.items.firstOrNull()
        ?: return@runCatching null
      CachedItemStats(
        downloads = match.downloads,
        favoritesCount = match.favoritesCount,
        avgRating = match.avgRating,
        reviewCount = match.reviewCount
      ).also { itemStatsCache[identifier] = it }
    }.getOrNull()
  }

  private val reviewsCheckedCache = ConcurrentHashMap<String, Long>()

  private suspend fun enrichMetadataWithStatsAndReviews(
    identifier: String,
    initial: ItemMetadata,
    forceReviewsCheck: Boolean = false
  ): ItemMetadata {
    var enriched = applyCachedOrLiveStats(initial, itemStatsCache[identifier])
    val needsLiveStats = enriched.downloads == null ||
      enriched.favoritesCount == null ||
      (enriched.avgRating == null && enriched.reviewCount == 0)
    if (needsLiveStats) {
      enriched = applyCachedOrLiveStats(enriched, fetchLiveItemStats(identifier))
    }

    val lastReviewsCheck = reviewsCheckedCache[identifier] ?: 0L
    val shouldCheckReviews = enriched.reviews.isEmpty() && (
      forceReviewsCheck ||
        enriched.reviewCount > 0 ||
        (enriched.avgRating != null && enriched.avgRating > 0f) ||
        System.currentTimeMillis() - lastReviewsCheck > cacheTtlMs
      )
    if (shouldCheckReviews) {
      reviewsCheckedCache[identifier] = System.currentTimeMillis()
      val fetchedReviews = runCatching {
        val resp = api.getItemReviews(identifier)
        if (!resp.isSuccessful) emptyList()
        else ArchiveResponseParser.parseItemReviews(resp.body()?.safeString().orEmpty())
      }.getOrDefault(emptyList())
      if (fetchedReviews.isNotEmpty()) {
        val computedAvg = fetchedReviews
          .map { it.stars }
          .filter { it > 0 }
          .takeIf { it.isNotEmpty() }
          ?.average()
          ?.toFloat()
        enriched = enriched.copy(
          reviews = fetchedReviews,
          reviewCount = maxOf(enriched.reviewCount, fetchedReviews.size),
          avgRating = enriched.avgRating ?: computedAvg
        )
      }
    }
    return enriched
  }

  fun clearMemoryCache() {
    homeFeedCache.clear()
    queryCache.clear()
    metadataCache.clear()
    itemStatsCache.clear()
    reviewsCheckedCache.clear()
    diskCache?.clear()
  }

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

  /**
   * Resolves whether restricted items should be excluded from search results.
   * When signed in and [filter.publicOnly] is toggled OFF, returns false end-to-end
   * so account-gated and borrowable items are retained in results.
   */
  fun resolveExcludeRestricted(filter: SearchFilter): Boolean =
    if (filter.publicOnly) true else false

  suspend fun search(
    filter: SearchFilter,
    page: Int = 1,
    rows: Int = 24,
    bypassCache: Boolean = false
  ): AppResult<SearchPageResult> = withContext(Dispatchers.IO) {
    val lucene = buildLuceneQuery(filter)
    val sortKey = filter.sort.apiSort
    val excludeRestricted = resolveExcludeRestricted(filter)
    val signedIn = authManager.account.value.isSignedIn
    val cacheKey = "search|$lucene|$sortKey|$rows|$page|$excludeRestricted|$signedIn"
    if (!bypassCache) {
      queryCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.storedAtMs < cacheTtlMs }?.let {
        return@withContext AppResult.Success(it.data)
      }
      diskCache?.read(cacheKey)?.let { raw ->
        runCatching { ArchiveResponseParser.parseSearchResponse(raw, excludeRestricted = excludeRestricted) }
          .getOrNull()?.let { parsed ->
            cacheStatsFromItems(parsed.items)
            queryCache[cacheKey] = CacheEntry(parsed, System.currentTimeMillis())
            return@withContext AppResult.Success(parsed)
          }
      }
    }
    runCatching {
      val sortList = if (sortKey.isNotBlank()) listOf(sortKey) else emptyList()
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
      val parsed = ArchiveResponseParser.parseSearchResponse(body, excludeRestricted = excludeRestricted)
      cacheStatsFromItems(parsed.items)
      queryCache[cacheKey] = CacheEntry(parsed, System.currentTimeMillis())
      if (parsed.items.isNotEmpty()) diskCache?.write(cacheKey, body)
      parsed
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
    excludeRestricted: Boolean = true,
    bypassCache: Boolean = false
  ): AppResult<SearchPageResult> = withContext(Dispatchers.IO) {
    val cacheKey = "raw|$luceneQuery|$sort|$rows|$page|$excludeRestricted"
    if (!bypassCache) {
      val hit = queryCache[cacheKey]
      if (hit != null && System.currentTimeMillis() - hit.storedAtMs < cacheTtlMs) {
        return@withContext AppResult.Success(hit.data)
      }
      diskCache?.read(cacheKey)?.let { raw ->
        runCatching { ArchiveResponseParser.parseSearchResponse(raw, excludeRestricted = excludeRestricted) }
          .getOrNull()?.let { parsed ->
            if (parsed.items.isNotEmpty()) {
              cacheStatsFromItems(parsed.items)
              queryCache[cacheKey] = CacheEntry(parsed, System.currentTimeMillis())
              return@withContext AppResult.Success(parsed)
            }
          }
      }
    }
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
      val parsed = ArchiveResponseParser.parseSearchResponse(body, excludeRestricted = excludeRestricted)
      cacheStatsFromItems(parsed.items)
      queryCache[cacheKey] = CacheEntry(parsed, System.currentTimeMillis())
      if (parsed.items.isNotEmpty()) diskCache?.write(cacheKey, body)
      parsed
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

  /**
   * Fast initial above-the-fold feed (only 3 parallel calls) so Home renders
   * smoothly and quickly without saturating bandwidth or main-thread layout.
   */
  suspend fun fetchHomeEssentialFeed(
    category: MediaTypeFilter,
    forceRefresh: Boolean = false
  ): AppResult<HomeFeedData> = withContext(Dispatchers.IO) {
    val cacheKey = "${category.id}_essential"
    if (!forceRefresh) {
      val hit = homeFeedCache[cacheKey]
      if (hit != null && System.currentTimeMillis() - hit.storedAtMs < cacheTtlMs) {
        return@withContext AppResult.Success(hit.data)
      }
    }

    val catFilter = category.apiMediaType?.let { " AND mediatype:$it" } ?: ""
    val pubGuard = "-access-restricted-item:true"

    suspend fun pull(query: String, sort: String, rows: Int = 10): List<ArchiveItem> {
      return when (val res = fetchRawQuery(query, sort = sort, rows = rows, page = 1, bypassCache = forceRefresh)) {
        is AppResult.Success -> res.data.items
        else -> emptyList()
      }
    }

    runCatching {
      val data = coroutineScope {
        val featuredDef = async {
          pull(
            "($pubGuard$catFilter) AND (collection:opensource OR collection:librivoxaudio OR collection:prelinger OR collection:softwarelibrary_msdos)",
            "downloads desc",
            10
          )
        }
        val trendingDef = async {
          pull("$pubGuard$catFilter", "week desc", 10)
            .ifEmpty { pull("$pubGuard$catFilter", "downloads desc", 10) }
        }
        val recentDef = async {
          pull("$pubGuard$catFilter", "addeddate desc", 10)
        }

        val featured = featuredDef.await()
        val trending = trendingDef.await()
        val recentlyAdded = recentDef.await()

        if (featured.isEmpty() && trending.isEmpty() && recentlyAdded.isEmpty()) {
          throw IOException("Could not load items from Internet Archive. Check your connection or proxy settings and retry.")
        }

        HomeFeedData(
          featured = featured,
          trending = trending,
          recentlyAdded = recentlyAdded,
          popularBooks = emptyList(),
          popularAudio = emptyList(),
          popularMovies = emptyList(),
          softwareAndGames = emptyList(),
          historicalImages = emptyList(),
          recommendedCollections = emptyList()
        )
      }
      homeFeedCache[cacheKey] = CacheEntry(data, System.currentTimeMillis())
      data
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = { AppResult.Error(friendlyError(it), it) }
    )
  }

  /**
   * Loads secondary below-the-fold category carousels lazily after the first frame
   * is visible so scrolling and cold startup stay fluid.
   */
  suspend fun fetchHomeSecondaryFeed(
    category: MediaTypeFilter,
    forceRefresh: Boolean = false
  ): HomeFeedData = withContext(Dispatchers.IO) {
    val pubGuard = "-access-restricted-item:true"
    suspend fun pull(query: String, sort: String, rows: Int = 10): List<ArchiveItem> {
      return when (val res = fetchRawQuery(query, sort = sort, rows = rows, page = 1, bypassCache = forceRefresh)) {
        is AppResult.Success -> res.data.items
        else -> emptyList()
      }
    }

    coroutineScope {
      val booksDef = async {
        if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.BOOKS || category == MediaTypeFilter.TEXTS) {
          pull("mediatype:texts AND $pubGuard AND (format:EPUB OR format:\"Text PDF\")", "downloads desc", 10)
        } else emptyList()
      }
      val audioDef = async {
        if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.AUDIO) {
          pull("mediatype:audio AND $pubGuard", "downloads desc", 10)
        } else emptyList()
      }
      val moviesDef = async {
        if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.VIDEO) {
          pull("mediatype:movies AND $pubGuard", "downloads desc", 10)
        } else emptyList()
      }
      val softwareDef = async {
        if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.SOFTWARE) {
          pull("mediatype:software AND $pubGuard", "downloads desc", 10)
        } else emptyList()
      }
      val imagesDef = async {
        if (category == MediaTypeFilter.ALL || category == MediaTypeFilter.IMAGES) {
          pull("mediatype:image AND $pubGuard", "downloads desc", 10)
        } else emptyList()
      }

      HomeFeedData(
        featured = emptyList(),
        trending = emptyList(),
        recentlyAdded = emptyList(),
        popularBooks = booksDef.await(),
        popularAudio = audioDef.await(),
        popularMovies = moviesDef.await(),
        softwareAndGames = softwareDef.await(),
        historicalImages = imagesDef.await(),
        recommendedCollections = emptyList()
      )
    }
  }

  /**
   * Paginated Top Collections matching archive.org's infinite-scroll homepage section.
   */
  suspend fun fetchTopCollections(
    page: Int = 1,
    rows: Int = 12,
    bypassCache: Boolean = false
  ): AppResult<SearchPageResult> = fetchRawQuery(
    luceneQuery = "mediatype:collection AND -access-restricted-item:true",
    sort = "downloads desc",
    rows = rows,
    page = page,
    bypassCache = bypassCache
  )

  /**
   * Fetches all home feed sections in parallel (kept for compatibility).
   */
  suspend fun fetchHomeFeed(
    category: MediaTypeFilter,
    forceRefresh: Boolean = false
  ): AppResult<HomeFeedData> = withContext(Dispatchers.IO) {
    val essential = fetchHomeEssentialFeed(category, forceRefresh)
    if (essential !is AppResult.Success) return@withContext essential
    val secondary = fetchHomeSecondaryFeed(category, forceRefresh)
    val cols = when (val c = fetchTopCollections(page = 1, rows = 8, bypassCache = forceRefresh)) {
      is AppResult.Success -> c.data.items
      else -> emptyList()
    }
    AppResult.Success(
      essential.data.copy(
        popularBooks = secondary.popularBooks,
        popularAudio = secondary.popularAudio,
        popularMovies = secondary.popularMovies,
        softwareAndGames = secondary.softwareAndGames,
        historicalImages = secondary.historicalImages,
        recommendedCollections = cols
      )
    )
  }

  suspend fun getItemMetadata(identifier: String, bypassCache: Boolean = false): AppResult<ItemMetadata> =
    withContext(Dispatchers.IO) {
      val diskKey = "meta|$identifier"
      if (!bypassCache) {
        val hit = metadataCache[identifier]
        if (hit != null && System.currentTimeMillis() - hit.storedAtMs < cacheTtlMs) {
          val meta = enrichMetadataWithStatsAndReviews(identifier, hit.data, forceReviewsCheck = false)
          if (meta != hit.data) {
            metadataCache[identifier] = CacheEntry(meta, hit.storedAtMs)
          }
          return@withContext AppResult.Success(meta)
        }
        diskCache?.read(diskKey)?.let { raw ->
          runCatching { ArchiveResponseParser.parseItemMetadata(identifier, raw) }
            .getOrNull()?.let { parsed ->
              val enriched = enrichMetadataWithStatsAndReviews(identifier, parsed, forceReviewsCheck = false)
              metadataCache[identifier] = CacheEntry(enriched, System.currentTimeMillis())
              return@withContext AppResult.Success(enriched)
            }
        }
      }
      runCatching {
        val response = api.getItemMetadata(identifier)
        if (!response.isSuccessful) {
          throw IOException("Metadata request failed (HTTP ${response.code()})")
        }
        val body = response.body()?.safeString().orEmpty()
        val parsed = ArchiveResponseParser.parseItemMetadata(identifier, body)
        val enriched = enrichMetadataWithStatsAndReviews(identifier, parsed, forceReviewsCheck = true)
        metadataCache[identifier] = CacheEntry(enriched, System.currentTimeMillis())
        diskCache?.write(diskKey, body)
        enriched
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
        val parsed = ArchiveResponseParser.parseUserBookmarksIdentifiers(raw)
        parsed
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(friendlyError(it), it) }
      )
    }

  /**
   * Attempts to add an item identifier to the signed-in user's Internet Archive Favorites/Bookmarks
   * using their active session cookies via bookmarks.php.
   */
  suspend fun pushFavoriteToAccount(identifier: String): Boolean = withContext(Dispatchers.IO) {
    val cookie = authManager.getEncryptedCookieHeader() ?: return@withContext false
    runCatching {
      val encoded = java.net.URLEncoder.encode(identifier.trim(), "UTF-8")
      val req = Request.Builder()
        .url("https://archive.org/bookmarks.php?add_bookmark=1&identifier=$encoded&output=json")
        .header("Cookie", cookie)
        .get()
        .build()
      NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
        resp.isSuccessful
      }
    }.getOrDefault(false)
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
      is java.net.UnknownHostException -> "No internet connection. Check your network or proxy settings."
      is java.net.SocketTimeoutException -> "Connection timed out. Try again or configure a proxy in Settings."
      else -> t.message ?: "Unexpected error communicating with Internet Archive."
    }
  }
}
