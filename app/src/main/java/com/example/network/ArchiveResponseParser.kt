package com.example.network

import com.example.core.FormatUtils
import com.example.domain.model.ArchiveFile
import com.example.domain.model.ArchiveItem
import com.example.domain.model.ArchiveReview
import com.example.domain.model.ItemMetadata
import com.example.domain.model.WaybackAvailability
import com.example.domain.model.WaybackSnapshot
import org.json.JSONArray
import org.json.JSONObject

data class SearchPageResult(
  val items: List<ArchiveItem>,
  val numFound: Int,
  val start: Int
)

object ArchiveResponseParser {

  private val restrictedCollections = setOf(
    "inlibrary",
    "printdisabled",
    "internetarchivebooks",
    "americana"
  )

  fun parseSearchResponse(rawJson: String, excludeRestricted: Boolean = true): SearchPageResult {
    val root = JSONObject(rawJson)
    val response = root.optJSONObject("response") ?: return SearchPageResult(emptyList(), 0, 0)
    val numFound = response.optInt("numFound", 0)
    val start = response.optInt("start", 0)
    val docs = response.optJSONArray("docs") ?: JSONArray()

    val items = buildList {
      for (i in 0 until docs.length()) {
        val doc = docs.optJSONObject(i) ?: continue
        val identifier = doc.optString("identifier").trim()
        if (identifier.isBlank()) continue

        val collections = doc.optStringList("collection")
        val restrictedFlag = doc.optString("access-restricted-item").equals("true", ignoreCase = true) ||
          doc.optBoolean("access-restricted-item", false)
        val isRestricted = restrictedFlag
        if (excludeRestricted && isRestricted) continue

        val title = doc.optFirstString("title").ifBlank { identifier }
        val creator = doc.optStringList("creator").joinToString(", ").ifBlank { "Internet Archive" }
        val mediaType = doc.optFirstString("mediatype").ifBlank { "data" }
        val date = doc.optFirstString("date").ifBlank { doc.optFirstString("year") }
        val description = stripHtmlTags(doc.optStringList("description").joinToString("\n"))
        val downloads = doc.optLong("downloads", 0L)
        val favoritesCount = doc.optLong("num_favorites", doc.optLong("favorites", 0L)).coerceAtLeast(0L)
        val avgRating = parseOptionalRating(doc, "avg_rating")
        val reviewCount = (parseOptionalCount(doc, "num_reviews") ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val formats = doc.optStringList("format")
        val primaryFormat = pickPrimaryDisplayFormat(formats, mediaType)
        val subjects = doc.optStringList("subject")
        val language = doc.optStringList("language").joinToString(", ")

        add(
          ArchiveItem(
            identifier = identifier,
            title = title,
            creator = creator,
            mediaType = mediaType,
            date = date.take(10),
            description = description,
            downloads = downloads,
            primaryFormat = primaryFormat,
            collection = collections,
            subjects = subjects,
            language = language,
            thumbnailUrl = FormatUtils.thumbnailUrlFor(identifier),
            isRestricted = isRestricted,
            favoritesCount = favoritesCount,
            avgRating = avgRating,
            reviewCount = reviewCount
          )
        )
      }
    }
    return SearchPageResult(items = items, numFound = numFound, start = start)
  }

  fun parseItemMetadata(identifier: String, rawJson: String): ItemMetadata {
    val root = JSONObject(rawJson)
    if (root.length() == 0) {
      throw IllegalStateException("Item '$identifier' not found on Internet Archive.")
    }
    val isDark = root.optBoolean("is_dark", false)
    val meta = root.optJSONObject("metadata") ?: JSONObject()

    val collections = meta.optStringList("collection")
    val restrictedFlag = meta.optString("access-restricted-item").equals("true", ignoreCase = true) ||
      meta.optBoolean("access-restricted-item", false)

    val title = meta.optFirstString("title").ifBlank { identifier }
    val creator = meta.optStringList("creator").joinToString(", ").ifBlank { "Unknown Creator" }
    val description = stripHtmlTags(meta.optStringList("description").joinToString("\n\n"))
    val pubDate = meta.optFirstString("date").ifBlank { meta.optFirstString("year") }
    val publisher = meta.optStringList("publisher").joinToString(", ")
    val language = meta.optStringList("language").joinToString(", ")
    val subjects = meta.optStringList("subject")
    val mediaType = meta.optFirstString("mediatype").ifBlank { "data" }
    val licenseUrl = meta.optFirstString("licenseurl").takeIf { it.isNotBlank() }
    val rights = meta.optStringList("rights").joinToString("; ").takeIf { it.isNotBlank() }
    val itemSize = root.optLong("item_size", -1L).takeIf { it > 0L }
    val downloads = parseOptionalCount(meta, "downloads")
      ?: parseOptionalCount(root, "downloads")
    val favoritesCount = parseOptionalCount(meta, "num_favorites")
      ?: parseOptionalCount(root, "num_favorites")
      ?: parseOptionalCount(meta, "favorites")
      ?: parseOptionalCount(root, "favorites")
    val reviews = parseReviewsArray(root.optJSONArray("reviews"))

    val parsedAvgRating = parseOptionalRating(meta, "avg_rating")
      ?: parseOptionalRating(root, "avg_rating")
      ?: reviews.map { it.stars }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    val metaReviewCount = (parseOptionalCount(meta, "num_reviews")
      ?: parseOptionalCount(root, "num_reviews")
      ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    val parsedReviewCount = maxOf(metaReviewCount, reviews.size)

    val filesJson = root.optJSONArray("files") ?: JSONArray()
    val files = buildList {
      for (i in 0 until filesJson.length()) {
        val f = filesJson.optJSONObject(i) ?: continue
        val name = f.optString("name").trim()
        if (name.isBlank()) continue
        val isPrivate = f.optString("private").equals("true", ignoreCase = true) ||
          f.optBoolean("private", false)

        val format = f.optString("format").trim().ifBlank {
          name.substringAfterLast('.', "").uppercase()
        }
        if (format.equals("Metadata", ignoreCase = true) && name.endsWith("_meta.xml")) continue

        val sizeBytes = f.optString("size").toLongOrNull() ?: f.optLong("size", 0L)
        val source = f.optString("source").ifBlank { "original" }
        val fileTitle = f.optString("title").takeIf { it.isNotBlank() }
        val track = f.optString("track").takeIf { it.isNotBlank() }
        val lengthSec = parseLengthSeconds(f.optString("length"))
        val md5 = f.optString("md5").takeIf { it.isNotBlank() }
        val sha1 = f.optString("sha1").takeIf { it.isNotBlank() }

        add(
          ArchiveFile(
            name = name,
            format = format,
            sizeBytes = sizeBytes,
            source = source,
            title = fileTitle,
            track = track,
            lengthSeconds = lengthSec,
            md5 = md5,
            isPrivate = isPrivate,
            sha1 = sha1
          )
        )
      }
    }

    return ItemMetadata(
      identifier = identifier,
      title = title,
      creator = creator,
      description = description,
      publicationDate = pubDate,
      publisher = publisher,
      language = language,
      subjects = subjects,
      collections = collections,
      mediaType = mediaType,
      licenseUrl = licenseUrl,
      rights = rights,
      downloads = downloads,
      itemSizeBytes = itemSize,
      files = files,
      isRestricted = restrictedFlag,
      isDark = isDark,
      thumbnailUrl = FormatUtils.thumbnailUrlFor(identifier),
      favoritesCount = favoritesCount,
      avgRating = parsedAvgRating,
      reviewCount = parsedReviewCount,
      reviews = reviews
    )
  }

  fun parseItemReviews(rawJson: String): List<ArchiveReview> {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return emptyList()
    return runCatching {
      val arr = when {
        trimmed.startsWith("[") -> JSONArray(trimmed)
        trimmed.startsWith("{") -> {
          val obj = JSONObject(trimmed)
          obj.optJSONArray("reviews")
            ?: obj.optJSONObject("value")?.optJSONArray("reviews")
            ?: JSONArray()
        }
        else -> JSONArray()
      }
      parseReviewsArray(arr)
    }.getOrDefault(emptyList())
  }

  private fun parseReviewsArray(reviewsJson: JSONArray?): List<ArchiveReview> {
    if (reviewsJson == null || reviewsJson.length() == 0) return emptyList()
    return buildList {
      for (i in 0 until reviewsJson.length()) {
        val r = reviewsJson.optJSONObject(i) ?: continue
        val reviewTitle = stripHtmlTags(r.optString("reviewtitle"))
        val reviewBody = stripHtmlTags(r.optString("reviewbody"))
        val reviewer = r.optString("reviewer").trim().ifBlank { "Anonymous" }
        val rawDate = r.optString("reviewdate").ifBlank { r.optString("createdate") }
        val reviewDate = FormatUtils.formatReviewDate(rawDate)
        val starsRaw = r.opt("stars")
        val stars = when (starsRaw) {
          is Number -> starsRaw.toInt()
          is String -> starsRaw.trim().toIntOrNull() ?: starsRaw.trim().toFloatOrNull()?.toInt() ?: 0
          else -> 0
        }
        if (reviewTitle.isNotBlank() || reviewBody.isNotBlank() || stars > 0) {
          add(
            ArchiveReview(
              title = reviewTitle,
              body = reviewBody,
              reviewer = reviewer,
              date = reviewDate,
              stars = stars.coerceIn(0, 5)
            )
          )
        }
      }
    }.sortedByDescending { it.date }
  }

  fun parseWaybackAvailability(requestedUrl: String, rawJson: String): WaybackAvailability {
    val root = JSONObject(rawJson)
    val snapshots = root.optJSONObject("archived_snapshots")
    val closest = snapshots?.optJSONObject("closest")
    val available = closest?.optBoolean("available", false) == true
    return WaybackAvailability(
      originalUrl = root.optString("url").ifBlank { requestedUrl },
      available = available,
      archivedUrl = closest?.optString("url")?.takeIf { it.isNotBlank() },
      timestamp = closest?.optString("timestamp")?.takeIf { it.isNotBlank() },
      status = closest?.optString("status")?.takeIf { it.isNotBlank() }
    )
  }

  fun parseWaybackCdx(rawJson: String): List<WaybackSnapshot> {
    if (rawJson.isBlank()) return emptyList()
    val rows = JSONArray(rawJson)
    if (rows.length() <= 1) return emptyList()
    // First row is header: ["urlkey","timestamp","original","mimetype","statuscode","digest","length"]
    val header = rows.optJSONArray(0) ?: return emptyList()
    val idxMap = mutableMapOf<String, Int>()
    for (c in 0 until header.length()) {
      idxMap[header.optString(c)] = c
    }
    val tsIdx = idxMap["timestamp"] ?: 1
    val origIdx = idxMap["original"] ?: 2
    val mimeIdx = idxMap["mimetype"] ?: 3
    val statusIdx = idxMap["statuscode"] ?: 4
    val digestIdx = idxMap["digest"] ?: 5
    val lenIdx = idxMap["length"] ?: 6

    return buildList {
      for (i in 1 until rows.length()) {
        val row = rows.optJSONArray(i) ?: continue
        val ts = row.optString(tsIdx)
        val orig = row.optString(origIdx)
        if (ts.length < 8 || orig.isBlank()) continue
        add(
          WaybackSnapshot(
            timestamp = ts,
            originalUrl = orig,
            mimeType = row.optString(mimeIdx, "text/html"),
            statusCode = row.optString(statusIdx, "200"),
            digest = row.optString(digestIdx, ""),
            length = row.optString(lenIdx).toLongOrNull() ?: 0L
          )
        )
      }
    }.sortedByDescending { it.timestamp }
  }

  fun parseUserBookmarksIdentifiers(rawJson: String): List<ArchiveItem> {
    val trimmed = rawJson.trim()
    val arr = when {
      trimmed.startsWith("[") -> JSONArray(trimmed)
      trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("bookmarks") ?: JSONArray()
      else -> JSONArray()
    }
    return buildList {
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("identifier").trim()
        if (id.isBlank()) continue
        add(
          ArchiveItem(
            identifier = id,
            title = obj.optString("title").ifBlank { id },
            creator = obj.optString("creator").ifBlank { "Internet Archive" },
            mediaType = obj.optString("mediatype").ifBlank { "data" },
            date = obj.optString("date", ""),
            description = "",
            downloads = 0L,
            primaryFormat = obj.optString("mediatype", ""),
            collection = emptyList(),
            subjects = emptyList(),
            language = "",
            thumbnailUrl = FormatUtils.thumbnailUrlFor(id),
            isRestricted = false
          )
        )
      }
    }
  }

  private fun JSONObject.optStringList(key: String): List<String> {
    val value = opt(key) ?: return emptyList()
    return when (value) {
      is JSONArray -> buildList {
        for (i in 0 until value.length()) {
          val s = value.optString(i).trim()
          if (s.isNotBlank()) add(s)
        }
      }
      is String -> if (value.isNotBlank()) listOf(value.trim()) else emptyList()
      is Number -> listOf(value.toString())
      else -> emptyList()
    }
  }

  private fun JSONObject.optFirstString(key: String): String {
    return optStringList(key).firstOrNull().orEmpty()
  }

  private fun parseOptionalRating(obj: JSONObject, key: String): Float? {
    if (!obj.has(key) || obj.isNull(key)) return null
    val raw = obj.opt(key)
    val value = when (raw) {
      is Number -> raw.toFloat()
      is String -> raw.trim().toFloatOrNull()
      else -> null
    } ?: return null
    return value.takeIf { it > 0f && it <= 5f }
  }

  private fun parseOptionalCount(obj: JSONObject, key: String): Long? {
    if (!obj.has(key) || obj.isNull(key)) return null
    val raw = obj.opt(key)
    val value = when (raw) {
      is Number -> raw.toLong()
      is String -> raw.trim().toLongOrNull()
      else -> null
    } ?: return null
    return value.takeIf { it >= 0L }
  }

  private fun pickPrimaryDisplayFormat(formats: List<String>, mediaType: String): String {
    val preferred = listOf("EPUB", "Text PDF", "PDF", "MP3", "FLAC", "MPEG4", "h.264", "ZIP", "ISO")
    for (p in preferred) {
      val hit = formats.firstOrNull { it.contains(p, ignoreCase = true) }
      if (hit != null) return hit
    }
    return formats.firstOrNull { !it.equals("Metadata", true) } ?: mediaType.uppercase()
  }

  private fun parseLengthSeconds(raw: String): Double? {
    if (raw.isBlank()) return null
    raw.toDoubleOrNull()?.let { return it }
    val parts = raw.split(":").mapNotNull { it.toDoubleOrNull() }
    return when (parts.size) {
      2 -> parts[0] * 60 + parts[1]
      3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
      else -> null
    }
  }

  private fun stripHtmlTags(input: String): String {
    if (input.isBlank()) return ""
    return input
      .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
      .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
      .replace(Regex("<[^>]+>"), "")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&nbsp;", " ")
      .replace(Regex("\n{3,}"), "\n\n")
      .trim()
  }
}
