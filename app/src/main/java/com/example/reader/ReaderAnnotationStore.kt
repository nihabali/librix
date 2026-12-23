package com.example.reader

import android.content.Context
import com.example.core.FormatUtils
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class AnnotationTool(val id: String, val label: String) {
  READ("read", "Read"),
  PEN("pen", "Pen"),
  PENCIL("pencil", "Pencil"),
  HIGHLIGHTER("highlighter", "Highlighter"),
  ERASER("eraser", "Eraser");

  val isDrawingTool: Boolean get() = this != READ

  companion object {
    fun fromId(id: String): AnnotationTool = entries.firstOrNull { it.id == id } ?: READ
  }
}

enum class HighlightStyle(val id: String, val label: String) {
  BACKGROUND("background", "Highlight"),
  UNDERLINE("underline", "Underline"),
  STRIKETHROUGH("strikethrough", "Strike");

  companion object {
    fun fromId(id: String): HighlightStyle = entries.firstOrNull { it.id == id } ?: BACKGROUND
  }
}

data class NormalizedPoint(
  val x: Float,
  val y: Float
)

data class DrawingStroke(
  val id: String = UUID.randomUUID().toString(),
  val pageOrChapter: Int,
  val tool: AnnotationTool,
  val colorArgb: Long,
  val strokeWidthFraction: Float,
  val alpha: Float,
  val points: List<NormalizedPoint>,
  val chapterHref: String = ""
)

data class TextSpanHighlight(
  val id: String = UUID.randomUUID().toString(),
  val pageOrChapter: Int,
  val blockIndex: Int,
  val startOffset: Int,
  val endOffset: Int,
  val selectedText: String,
  val colorArgb: Long,
  val style: HighlightStyle = HighlightStyle.BACKGROUND,
  val note: String = "",
  val chapterHref: String = ""
)

data class BookAnnotations(
  val strokes: List<DrawingStroke> = emptyList(),
  val textHighlights: List<TextSpanHighlight> = emptyList(),
  val lastChapterHref: String = "",
  val bookmarkHrefs: Map<String, String> = emptyMap()
)

object ReaderAnnotationStore {

  private const val DIR_NAME = "reader_annotations"

  fun bookmarkKey(pageOrChapter: Int, positionLabel: String): String =
    "$pageOrChapter|${positionLabel.trim()}"

  /**
   * Migrates saved strokes, highlights, and reading-progress href against the current EPUB spine.
   * Entries with a stored chapterHref are matched by href so shifted chapter indexes stay aligned.
   * Legacy entries without chapterHref keep their existing index (clamped safely) and get tagged
   * with the resolved chapter's href for future stability.
   */
  fun migrateToChapters(
    annotations: BookAnnotations,
    chapters: List<EpubChapter>
  ): Pair<BookAnnotations, Boolean> {
    if (chapters.isEmpty()) return annotations to false
    var changed = false
    val lastIdx = chapters.lastIndex

    val migratedStrokes = annotations.strokes.map { stroke ->
      val resolvedIdx = if (stroke.chapterHref.isNotBlank()) {
        EpubParser.resolveChapterIndexByHref(chapters, stroke.chapterHref)
      } else {
        null
      }
      val targetIdx = (resolvedIdx ?: stroke.pageOrChapter).coerceIn(0, lastIdx)
      val targetHref = stroke.chapterHref.ifBlank {
        chapters.getOrNull(targetIdx)?.normalizedPath.orEmpty()
      }
      if (targetIdx != stroke.pageOrChapter || targetHref != stroke.chapterHref) {
        changed = true
        stroke.copy(pageOrChapter = targetIdx, chapterHref = targetHref)
      } else {
        stroke
      }
    }

    val migratedHighlights = annotations.textHighlights.map { hl ->
      val resolvedIdx = if (hl.chapterHref.isNotBlank()) {
        EpubParser.resolveChapterIndexByHref(chapters, hl.chapterHref)
      } else {
        null
      }
      val targetIdx = (resolvedIdx ?: hl.pageOrChapter).coerceIn(0, lastIdx)
      val targetHref = hl.chapterHref.ifBlank {
        chapters.getOrNull(targetIdx)?.normalizedPath.orEmpty()
      }
      if (targetIdx != hl.pageOrChapter || targetHref != hl.chapterHref) {
        changed = true
        hl.copy(pageOrChapter = targetIdx, chapterHref = targetHref)
      } else {
        hl
      }
    }

    return if (changed) {
      annotations.copy(strokes = migratedStrokes, textHighlights = migratedHighlights) to true
    } else {
      annotations to false
    }
  }

  /**
   * Resolves a Room BookmarkEntity to the best matching chapter index in the current spine.
   */
  fun resolveBookmarkChapterIndex(
    bookmarkId: Long,
    pageOrChapter: Int,
    positionLabel: String,
    annotations: BookAnnotations,
    chapters: List<EpubChapter>
  ): Int {
    if (chapters.isEmpty()) return 0
    val mappedHref = annotations.bookmarkHrefs[bookmarkId.toString()]
      ?: annotations.bookmarkHrefs[bookmarkKey(pageOrChapter, positionLabel)]
    if (!mappedHref.isNullOrBlank()) {
      EpubParser.resolveChapterIndexByHref(chapters, mappedHref)?.let { return it }
    }
    if (positionLabel.isNotBlank()) {
      chapters.indexOfFirst { it.title.equals(positionLabel.trim(), ignoreCase = true) }
        .takeIf { it >= 0 }
        ?.let { return it }
    }
    return pageOrChapter.coerceIn(0, chapters.lastIndex)
  }

  fun fileFor(baseFilesDir: File, identifier: String, fileName: String): File {
    val dir = File(baseFilesDir, DIR_NAME).apply { mkdirs() }
    val safeId = FormatUtils.sanitizeFileName(identifier)
    val safeFile = FormatUtils.sanitizeFileName(fileName)
    return File(dir, "${safeId}__${safeFile}.json")
  }

  fun serialize(annotations: BookAnnotations): String {
    val root = JSONObject()
    if (annotations.lastChapterHref.isNotBlank()) {
      root.put("lastHref", annotations.lastChapterHref)
    }
    if (annotations.bookmarkHrefs.isNotEmpty()) {
      val bmObj = JSONObject()
      annotations.bookmarkHrefs.forEach { (k, v) ->
        if (k.isNotBlank() && v.isNotBlank()) bmObj.put(k, v)
      }
      root.put("bookmarkHrefs", bmObj)
    }

    val strokesArr = JSONArray()
    for (s in annotations.strokes) {
      if (s.points.isEmpty()) continue
      val obj = JSONObject().apply {
        put("id", s.id)
        put("p", s.pageOrChapter)
        put("t", s.tool.id)
        put("c", s.colorArgb)
        put("w", s.strokeWidthFraction.toDouble())
        put("a", s.alpha.toDouble())
        if (s.chapterHref.isNotBlank()) put("href", s.chapterHref)
        val pts = JSONArray()
        for (pt in s.points) {
          pts.put(pt.x.toDouble())
          pts.put(pt.y.toDouble())
        }
        put("pts", pts)
      }
      strokesArr.put(obj)
    }
    root.put("strokes", strokesArr)

    val hlArr = JSONArray()
    for (h in annotations.textHighlights) {
      val obj = JSONObject().apply {
        put("id", h.id)
        put("p", h.pageOrChapter)
        put("b", h.blockIndex)
        put("s", h.startOffset)
        put("e", h.endOffset)
        put("txt", h.selectedText)
        put("c", h.colorArgb)
        put("st", h.style.id)
        put("n", h.note)
        if (h.chapterHref.isNotBlank()) put("href", h.chapterHref)
      }
      hlArr.put(obj)
    }
    root.put("highlights", hlArr)
    return root.toString()
  }

  fun deserialize(rawJson: String): BookAnnotations {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return BookAnnotations()
    return runCatching {
      val root = JSONObject(trimmed)
      val lastHref = root.optString("lastHref", "")
      val bmObj = root.optJSONObject("bookmarkHrefs")
      val bookmarkHrefs = buildMap<String, String> {
        if (bmObj != null) {
          val keys = bmObj.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            val v = bmObj.optString(k, "")
            if (k.isNotBlank() && v.isNotBlank()) put(k, v)
          }
        }
      }

      val strokesArr = root.optJSONArray("strokes") ?: JSONArray()
      val strokes = buildList {
        for (i in 0 until strokesArr.length()) {
          val obj = strokesArr.optJSONObject(i) ?: continue
          val ptsArr = obj.optJSONArray("pts") ?: continue
          val points = ArrayList<NormalizedPoint>(ptsArr.length() / 2)
          var j = 0
          while (j + 1 < ptsArr.length()) {
            val x = ptsArr.optDouble(j, -1.0).toFloat()
            val y = ptsArr.optDouble(j + 1, -1.0).toFloat()
            if (x.isFinite() && y.isFinite()) {
              points.add(NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)))
            }
            j += 2
          }
          if (points.isEmpty()) continue
          val tool = AnnotationTool.fromId(obj.optString("t", AnnotationTool.PEN.id))
          if (!tool.isDrawingTool || tool == AnnotationTool.ERASER) continue
          add(
            DrawingStroke(
              id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
              pageOrChapter = obj.optInt("p", 0),
              tool = tool,
              colorArgb = obj.optLong("c", 0xFF1F2937L),
              strokeWidthFraction = obj.optDouble("w", 0.008).toFloat().coerceIn(0.001f, 0.15f),
              alpha = obj.optDouble("a", 1.0).toFloat().coerceIn(0.05f, 1f),
              points = points,
              chapterHref = obj.optString("href", "")
            )
          )
        }
      }

      val hlArr = root.optJSONArray("highlights") ?: JSONArray()
      val highlights = buildList {
        for (i in 0 until hlArr.length()) {
          val obj = hlArr.optJSONObject(i) ?: continue
          val start = obj.optInt("s", 0).coerceAtLeast(0)
          val end = obj.optInt("e", start).coerceAtLeast(start)
          add(
            TextSpanHighlight(
              id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
              pageOrChapter = obj.optInt("p", 0),
              blockIndex = obj.optInt("b", 0),
              startOffset = start,
              endOffset = end,
              selectedText = obj.optString("txt", ""),
              colorArgb = obj.optLong("c", 0xFFFDE047L),
              style = HighlightStyle.fromId(obj.optString("st", HighlightStyle.BACKGROUND.id)),
              note = obj.optString("n", ""),
              chapterHref = obj.optString("href", "")
            )
          )
        }
      }
      BookAnnotations(
        strokes = strokes,
        textHighlights = highlights,
        lastChapterHref = lastHref,
        bookmarkHrefs = bookmarkHrefs
      )
    }.getOrDefault(BookAnnotations())
  }

  fun loadSync(baseFilesDir: File, identifier: String, fileName: String): BookAnnotations {
    val baseDir = File(baseFilesDir, DIR_NAME)
    val target = fileFor(baseFilesDir, identifier, fileName)
    if (!FormatUtils.isFileInsideDirectory(target, baseDir) || !target.exists()) {
      return BookAnnotations()
    }
    return runCatching { deserialize(target.readText(Charsets.UTF_8)) }
      .getOrDefault(BookAnnotations())
  }

  fun saveSync(
    baseFilesDir: File,
    identifier: String,
    fileName: String,
    annotations: BookAnnotations
  ): Boolean {
    val baseDir = File(baseFilesDir, DIR_NAME).apply { mkdirs() }
    val target = fileFor(baseFilesDir, identifier, fileName)
    if (!FormatUtils.isFileInsideDirectory(target, baseDir)) return false
    val tmp = File(baseDir, "${target.name}.tmp")
    return runCatching {
      tmp.writeText(serialize(annotations), Charsets.UTF_8)
      if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
      }
      true
    }.onFailure {
      if (tmp.exists()) tmp.delete()
    }.getOrDefault(false)
  }

  suspend fun load(context: Context, identifier: String, fileName: String): BookAnnotations =
    withContext(Dispatchers.IO) {
      loadSync(context.filesDir, identifier, fileName)
    }

  suspend fun save(
    context: Context,
    identifier: String,
    fileName: String,
    annotations: BookAnnotations
  ): Boolean = withContext(Dispatchers.IO) {
    saveSync(context.filesDir, identifier, fileName, annotations)
  }
}
