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
  val points: List<NormalizedPoint>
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
  val note: String = ""
)

data class BookAnnotations(
  val strokes: List<DrawingStroke> = emptyList(),
  val textHighlights: List<TextSpanHighlight> = emptyList()
)

object ReaderAnnotationStore {

  private const val DIR_NAME = "reader_annotations"

  fun fileFor(baseFilesDir: File, identifier: String, fileName: String): File {
    val dir = File(baseFilesDir, DIR_NAME).apply { mkdirs() }
    val safeId = FormatUtils.sanitizeFileName(identifier)
    val safeFile = FormatUtils.sanitizeFileName(fileName)
    return File(dir, "${safeId}__${safeFile}.json")
  }

  fun serialize(annotations: BookAnnotations): String {
    val root = JSONObject()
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
              points = points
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
              note = obj.optString("n", "")
            )
          )
        }
      }
      BookAnnotations(strokes = strokes, textHighlights = highlights)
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
