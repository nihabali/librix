package com.example.core

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

enum class HighlightColor(val id: String, val label: String, val hex: Long) {
  YELLOW("yellow", "Yellow", 0xFFFDE047),
  GREEN("green", "Green", 0xFF86EFAC),
  BLUE("blue", "Blue", 0xFF93C5FD),
  PINK("pink", "Pink", 0xFFF9A8D4);

  val color: Color get() = Color(hex)

  companion object {
    fun fromId(id: String): HighlightColor = entries.firstOrNull { it.id == id } ?: YELLOW
  }
}

data class ReaderHighlight(
  val id: String,
  val pageOrChapter: Int,
  val blockIndex: Int = -1,
  val snippet: String,
  val colorId: String = HighlightColor.YELLOW.id,
  val note: String = "",
  val createdAt: Long = System.currentTimeMillis()
) {
  val highlightColor: HighlightColor get() = HighlightColor.fromId(colorId)
}

object ReaderHighlightsStore {
  fun keyFor(identifier: String, fileName: String): String = "$identifier::$fileName"

  fun parseAll(rawJson: String): Map<String, List<ReaderHighlight>> {
    if (rawJson.isBlank() || rawJson == "{}") return emptyMap()
    return runCatching {
      val root = JSONObject(rawJson)
      val map = mutableMapOf<String, List<ReaderHighlight>>()
      val keys = root.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val arr = root.optJSONArray(k) ?: continue
        val list = mutableListOf<ReaderHighlight>()
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          list.add(
            ReaderHighlight(
              id = obj.optString("id", "${k}_${i}"),
              pageOrChapter = obj.optInt("page", 0),
              blockIndex = obj.optInt("block", -1),
              snippet = obj.optString("snippet", ""),
              colorId = obj.optString("color", HighlightColor.YELLOW.id),
              note = obj.optString("note", ""),
              createdAt = obj.optLong("ts", 0L)
            )
          )
        }
        map[k] = list
      }
      map
    }.getOrDefault(emptyMap())
  }

  fun highlightsFor(rawJson: String, identifier: String, fileName: String): List<ReaderHighlight> {
    return parseAll(rawJson)[keyFor(identifier, fileName)].orEmpty()
  }

  fun addHighlight(
    rawJson: String,
    identifier: String,
    fileName: String,
    highlight: ReaderHighlight
  ): String {
    val all = parseAll(rawJson).toMutableMap()
    val key = keyFor(identifier, fileName)
    val updated = all[key].orEmpty()
      .filterNot { it.id == highlight.id || (highlight.blockIndex >= 0 && it.pageOrChapter == highlight.pageOrChapter && it.blockIndex == highlight.blockIndex) } +
      highlight
    all[key] = updated
    return serializeAll(all)
  }

  fun removeHighlight(
    rawJson: String,
    identifier: String,
    fileName: String,
    highlightId: String
  ): String {
    val all = parseAll(rawJson).toMutableMap()
    val key = keyFor(identifier, fileName)
    val updated = all[key].orEmpty().filterNot { it.id == highlightId }
    if (updated.isEmpty()) all.remove(key) else all[key] = updated
    return serializeAll(all)
  }

  private fun serializeAll(map: Map<String, List<ReaderHighlight>>): String {
    val root = JSONObject()
    map.forEach { (k, list) ->
      val arr = JSONArray()
      list.forEach { h ->
        arr.put(
          JSONObject().apply {
            put("id", h.id)
            put("page", h.pageOrChapter)
            put("block", h.blockIndex)
            put("snippet", h.snippet)
            put("color", h.colorId)
            put("note", h.note)
            put("ts", h.createdAt)
          }
        )
      }
      root.put(k, arr)
    }
    return root.toString()
  }
}
