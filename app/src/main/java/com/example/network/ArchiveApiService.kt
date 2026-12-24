package com.example.network

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

interface ArchiveApiService {

  @GET("advancedsearch.php")
  suspend fun advancedSearch(
    @Query("q") query: String,
    @Query("fl[]") fields: List<String> = DEFAULT_FIELDS,
    @Query("sort[]") sort: List<String> = emptyList(),
    @Query("rows") rows: Int = 24,
    @Query("page") page: Int = 1,
    @Query("output") output: String = "json"
  ): Response<ResponseBody>

  @GET("metadata/{identifier}")
  suspend fun getItemMetadata(
    @Path("identifier") identifier: String
  ): Response<ResponseBody>

  @GET("services/reviews.php")
  suspend fun getItemReviews(
    @Query("identifier") identifier: String
  ): Response<ResponseBody>

  @GET("wayback/available")
  suspend fun checkWaybackAvailability(
    @Query("url") url: String,
    @Query("timestamp") timestamp: String? = null
  ): Response<ResponseBody>

  @GET("bookmarks.php")
  suspend fun getUserBookmarksJson(
    @Query("output") output: String = "json",
    @Header("Cookie") cookie: String
  ): Response<ResponseBody>

  companion object {
    val DEFAULT_FIELDS = listOf(
      "identifier",
      "title",
      "creator",
      "mediatype",
      "date",
      "year",
      "description",
      "downloads",
      "num_favorites",
      "avg_rating",
      "num_reviews",
      "format",
      "collection",
      "subject",
      "language",
      "access-restricted-item"
    )
  }
}

interface WaybackCdxApiService {
  @GET("cdx/search/cdx")
  suspend fun searchCdx(
    @Query("url") url: String,
    @Query("output") output: String = "json",
    @Query("limit") limit: Int = 250,
    @Query("from") from: String? = null,
    @Query("to") to: String? = null,
    @Query("collapse") collapse: String? = "timestamp:8"
  ): Response<ResponseBody>
}
