package com.example.ui.screens

import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.database.BookmarkEntity
import com.example.domain.model.AppPreferences
import com.example.domain.model.ReaderTheme
import com.example.domain.model.ReadingFontFamily
import com.example.reader.EpubBook
import com.example.reader.HighlightStyle
import com.example.reader.TextSpanHighlight
import com.example.ui.components.SheetScrollContainer
import java.util.UUID

internal enum class EpubExtraPaperTheme(val id: String, val label: String, val bgHex: Long, val textHex: Long) {
  DEFAULT("default", "Preset", 0L, 0L),
  CREAM("cream", "Warm Cream", 0xFFFBF3E4, 0xFF2B2318),
  SAGE("sage", "Sage Calm", 0xFFE9F0EA, 0xFF1F2B21),
  SLATE("slate", "Dim Slate", 0xFF262B33, 0xFFD9DEE7),
  AMOLED("amoled", "AMOLED", 0xFF000000, 0xFFE2E2E2)
}

internal val TEXT_HIGHLIGHT_COLORS: List<Long> = listOf(
  0xFFFDE047L, // Yellow
  0xFF4ADE80L, // Green
  0xFF38BDF8L, // Blue
  0xFFF472B6L, // Pink
  0xFFFCA5A5L  // Soft Red
)

internal fun buildHighlightedAnnotatedString(
  rawText: String,
  highlights: List<TextSpanHighlight>,
  isDarkBg: Boolean
): AnnotatedString {
  if (highlights.isEmpty()) return AnnotatedString(rawText)
  val len = rawText.length
  return buildAnnotatedString {
    append(rawText)
    for (hl in highlights) {
      val s = hl.startOffset.coerceIn(0, len)
      val e = hl.endOffset.coerceIn(s, len)
      if (s >= e) continue
      val baseColor = Color(hl.colorArgb.toInt())
      val spanStyle = when (hl.style) {
        HighlightStyle.BACKGROUND -> SpanStyle(
          background = baseColor.copy(alpha = if (isDarkBg) 0.38f else 0.55f)
        )
        HighlightStyle.UNDERLINE -> SpanStyle(
          textDecoration = TextDecoration.Underline,
          color = if (isDarkBg) baseColor else Color.Unspecified,
          background = baseColor.copy(alpha = if (isDarkBg) 0.14f else 0.18f)
        )
        HighlightStyle.STRIKETHROUGH -> SpanStyle(
          textDecoration = TextDecoration.LineThrough,
          background = baseColor.copy(alpha = if (isDarkBg) 0.18f else 0.24f)
        )
      }
      addStyle(spanStyle, s, e)
    }
  }
}

internal data class WordSpan(val word: String, val start: Int, val end: Int)

internal fun splitWordSpans(text: String): List<WordSpan> {
  val list = mutableListOf<WordSpan>()
  var i = 0
  val len = text.length
  while (i < len) {
    while (i < len && text[i].isWhitespace()) i++
    if (i >= len) break
    val start = i
    while (i < len && !text[i].isWhitespace()) i++
    list.add(WordSpan(text.substring(start, i), start, i))
  }
  return list
}

internal data class EpubSearchHit(
  val chapterIndex: Int,
  val chapterTitle: String,
  val blockIndex: Int,
  val snippet: String
)

@Composable
internal fun ReaderProgressCard(
  title: String,
  progressPercent: Int,
  downloadedBytes: Long = 0L,
  totalBytes: Long = -1L,
  modifier: Modifier = Modifier
) {
  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      tonalElevation = 4.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 32.dp)
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (progressPercent in 1..100) {
          androidx.compose.material3.LinearProgressIndicator(
            progress = { progressPercent / 100f },
            modifier = Modifier
              .fillMaxWidth()
              .height(6.dp)
              .clip(RoundedCornerShape(99.dp))
          )
          val detail = buildString {
            append("$progressPercent%")
            if (downloadedBytes > 0L && totalBytes > 0L) {
              append(" • ${FormatUtils.formatBytes(downloadedBytes)} / ${FormatUtils.formatBytes(totalBytes)}")
            }
          }
          Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          androidx.compose.material3.LinearProgressIndicator(
            modifier = Modifier
              .fillMaxWidth()
              .height(6.dp)
              .clip(RoundedCornerShape(99.dp))
          )
          if (downloadedBytes > 0L) {
            Text(
              FormatUtils.formatBytes(downloadedBytes),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun InlineTextHighlightDialog(
  chapterIndex: Int,
  blockIndex: Int,
  blockText: String,
  existingHighlights: List<TextSpanHighlight>,
  isDarkBg: Boolean,
  onSave: (TextSpanHighlight) -> Unit,
  onDelete: (String) -> Unit,
  onCopied: () -> Unit,
  onDismiss: () -> Unit,
  chapterHref: String = ""
) {
  val clipboard = LocalClipboardManager.current
  val words = remember(blockText) { splitWordSpans(blockText) }
  val maxIdx = (words.size - 1).coerceAtLeast(0)
  var startWord by remember(blockIndex) { mutableIntStateOf(0) }
  var endWord by remember(blockIndex) { mutableIntStateOf(minOf(maxIdx, 6)) }
  var selectedColor by remember(blockIndex) { mutableLongStateOf(TEXT_HIGHLIGHT_COLORS.first()) }
  var selectedStyle by remember(blockIndex) { mutableStateOf(HighlightStyle.BACKGROUND) }
  var note by remember(blockIndex) { mutableStateOf("") }

  val safeStart = startWord.coerceIn(0, maxIdx)
  val safeEnd = endWord.coerceIn(safeStart, maxIdx)
  val charStart = words.getOrNull(safeStart)?.start ?: 0
  val charEnd = words.getOrNull(safeEnd)?.end ?: blockText.length
  val snippet = blockText.substring(charStart.coerceIn(0, blockText.length), charEnd.coerceIn(0, blockText.length))

  val previewHighlight = remember(charStart, charEnd, selectedColor, selectedStyle) {
    TextSpanHighlight(
      id = "preview",
      pageOrChapter = chapterIndex,
      blockIndex = blockIndex,
      startOffset = charStart,
      endOffset = charEnd,
      selectedText = snippet,
      colorArgb = selectedColor,
      style = selectedStyle
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Highlight Text", style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = {
          clipboard.setText(AnnotatedString(snippet))
          onCopied()
        }) {
          Icon(Icons.Default.ContentCopy, contentDescription = "Copy selected text", modifier = Modifier.size(18.dp))
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Surface(
          color = if (isDarkBg) Color(0xFF1F2329) else Color(0xFFF6F4EE),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = buildHighlightedAnnotatedString(blockText, listOf(previewHighlight), isDarkBg),
            style = MaterialTheme.typography.bodySmall,
            color = if (isDarkBg) Color(0xFFE5E7EB) else Color(0xFF1F2937),
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(10.dp)
          )
        }

        if (words.size > 1) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              "Words ${safeStart + 1}–${safeEnd + 1} of ${words.size}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = {
              startWord = 0
              endWord = maxIdx
            }) { Text("Full paragraph") }
          }
          Text("Start word", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = safeStart.toFloat(),
            onValueChange = { v ->
              val next = v.toInt().coerceIn(0, maxIdx)
              startWord = next
              if (endWord < next) endWord = next
            },
            valueRange = 0f..maxIdx.toFloat()
          )
          Text("End word", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = safeEnd.toFloat(),
            onValueChange = { v ->
              endWord = v.toInt().coerceIn(safeStart, maxIdx)
            },
            valueRange = 0f..maxIdx.toFloat()
          )
        }

        Text("Style", style = MaterialTheme.typography.labelSmall)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          HighlightStyle.entries.forEach { st ->
            FilterChip(
              selected = selectedStyle == st,
              onClick = { selectedStyle = st },
              label = { Text(st.label) }
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TEXT_HIGHLIGHT_COLORS.forEach { hex ->
            val selected = selectedColor == hex
            Box(
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable { selectedColor = hex },
              contentAlignment = Alignment.Center
            ) {
              Box(
                modifier = Modifier
                  .size(if (selected) 30.dp else 24.dp)
                  .clip(CircleShape)
                  .background(Color(hex.toInt()))
                  .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f),
                    shape = CircleShape
                  )
              )
            }
          }
        }

        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("Note (optional)") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth()
        )

        if (existingHighlights.isNotEmpty()) {
          Text("Saved highlights here", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
          existingHighlights.forEach { ex ->
            Surface(
              color = Color(ex.colorArgb.toInt()).copy(alpha = 0.20f),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "\"${ex.selectedText.take(40)}\"",
                  style = MaterialTheme.typography.labelSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onDelete(ex.id) }) {
                  Icon(Icons.Default.Delete, contentDescription = "Remove highlight", modifier = Modifier.size(16.dp))
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            TextSpanHighlight(
              id = UUID.randomUUID().toString(),
              pageOrChapter = chapterIndex,
              blockIndex = blockIndex,
              startOffset = charStart,
              endOffset = charEnd,
              selectedText = snippet.take(300),
              colorArgb = selectedColor,
              style = selectedStyle,
              note = note.trim(),
              chapterHref = chapterHref
            )
          )
        },
        modifier = Modifier.testTag("epub_save_inline_hl_btn")
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    }
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EpubTocAndSearchSheet(
  book: EpubBook,
  chapterIndex: Int,
  bookmarks: List<BookmarkEntity>,
  textHighlights: List<TextSpanHighlight>,
  drawingStrokeCount: Int,
  onSelectChapter: (Int) -> Unit,
  onDeleteBookmark: (Long) -> Unit,
  onDeleteHighlight: (String) -> Unit,
  onClearAllDrawings: () -> Unit,
  onDismiss: () -> Unit,
  annotations: com.example.reader.BookAnnotations = com.example.reader.BookAnnotations(),
  onSelectSearchHit: ((chapterIndex: Int, query: String) -> Unit)? = null
) {
  var tocTab by remember { mutableIntStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }

  val searchResults = remember(searchQuery, book) {
    val q = searchQuery.trim()
    if (q.length < 2) emptyList()
    else buildList {
      for (ch in book.chapters) {
        ch.blocks.forEachIndexed { bIdx, block ->
          val hit = block.text.indexOf(q, ignoreCase = true)
          if (hit >= 0) {
            val from = (hit - 32).coerceAtLeast(0)
            val to = (hit + q.length + 64).coerceAtMost(block.text.length)
            add(
              EpubSearchHit(
                chapterIndex = ch.index,
                chapterTitle = ch.title,
                blockIndex = bIdx,
                snippet = block.text.substring(from, to).replace('\n', ' ')
              )
            )
            if (size >= 60) return@buildList
          }
        }
      }
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(modifier = sheetScrollModifier.fillMaxWidth().padding(bottom = 24.dp)) {
      TabRow(selectedTabIndex = tocTab) {
        Tab(selected = tocTab == 0, onClick = { tocTab = 0 }, text = { Text("Chapters") })
        Tab(selected = tocTab == 1, onClick = { tocTab = 1 }, text = { Text("Search") })
        Tab(selected = tocTab == 2, onClick = { tocTab = 2 }, text = { Text("Marks (${bookmarks.size})") })
        Tab(selected = tocTab == 3, onClick = { tocTab = 3 }, text = { Text("Notes (${textHighlights.size})") })
      }
      Spacer(Modifier.height(10.dp))

      when (tocTab) {
        0 -> LazyColumn(modifier = Modifier.height(360.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
          items(book.chapters, key = { it.index }, contentType = { "epub_chapter" }) { ch ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  onSelectChapter(ch.index)
                  onDismiss()
                }
                .padding(vertical = 12.dp, horizontal = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "${ch.index + 1}. ${ch.title}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (ch.index == chapterIndex) FontWeight.Bold else FontWeight.Normal,
                color = if (ch.index == chapterIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = "${ch.estimatedMinutes}m",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
        1 -> Column(modifier = Modifier.height(360.dp).padding(horizontal = 16.dp)) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search inside book…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("epub_search_input")
          )
          Spacer(Modifier.height(8.dp))
          if (searchQuery.trim().length < 2) {
            Text(
              "Type at least 2 characters to search all ${book.chapters.size} chapters.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 12.dp)
            )
          } else if (searchResults.isEmpty()) {
            Text(
              "No matches found for \"$searchQuery\".",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 12.dp)
            )
          } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              itemsIndexed(
                items = searchResults,
                key = { i, h -> "srch_${i}_${h.chapterIndex}_${h.blockIndex}" },
                contentType = { _, _ -> "epub_search_hit" }
              ) { _, hit ->
                Surface(
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      if (onSelectSearchHit != null) {
                        onSelectSearchHit(hit.chapterIndex, searchQuery.trim())
                      } else {
                        onSelectChapter(hit.chapterIndex)
                      }
                      onDismiss()
                    }
                ) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      "Chapter ${hit.chapterIndex + 1} • ${hit.chapterTitle}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      "…${hit.snippet}…",
                      style = MaterialTheme.typography.bodySmall,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            }
          }
        }
        2 -> if (bookmarks.isEmpty()) {
          Text("No bookmarks yet.", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          LazyColumn(
            modifier = Modifier.height(360.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(bookmarks, key = { it.id }, contentType = { "epub_bookmark" }) { bm ->
              val resolvedIdx = com.example.reader.ReaderAnnotationStore.resolveBookmarkChapterIndex(
                bookmarkId = bm.id,
                pageOrChapter = bm.pageOrChapter,
                positionLabel = bm.positionLabel,
                annotations = annotations,
                chapters = book.chapters
              )
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    onSelectChapter(resolvedIdx)
                    onDismiss()
                  }
              ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Spacer(Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(bm.positionLabel, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Chapter ${resolvedIdx + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }
        3 -> Column(modifier = Modifier.height(360.dp)) {
          if (drawingStrokeCount > 0) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.Draw, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                  "$drawingStrokeCount freehand strokes saved",
                  style = MaterialTheme.typography.labelLarge,
                  modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClearAllDrawings) { Text("Clear all") }
              }
            }
          }
          if (textHighlights.isEmpty()) {
            Text(
              "Tap any paragraph to highlight exact words, underline, strikethrough, or add a note.",
              modifier = Modifier.padding(24.dp),
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              items(textHighlights, key = { it.id }, contentType = { "epub_highlight" }) { h ->
                Surface(
                  color = Color(h.colorArgb.toInt()).copy(alpha = 0.20f),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      onSelectChapter(h.pageOrChapter.coerceIn(0, book.chapters.lastIndex))
                      onDismiss()
                    }
                ) {
                  Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                      modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(h.colorArgb.toInt()))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        "Chapter ${h.pageOrChapter + 1} • ${h.style.label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                      )
                      Text(h.selectedText, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                      if (h.note.isNotBlank()) {
                        Text("Note: ${h.note}", style = MaterialTheme.typography.labelSmall, fontStyle = FontStyle.Italic)
                      }
                    }
                    IconButton(onClick = { onDeleteHighlight(h.id) }) {
                      Icon(Icons.Default.Delete, contentDescription = "Delete highlight", modifier = Modifier.size(18.dp))
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EpubAppearanceSheet(
  preferences: AppPreferences,
  extraPaper: EpubExtraPaperTheme,
  marginDp: Int,
  justifyText: Boolean,
  dimAmount: Float,
  onSelectTheme: (ReaderTheme) -> Unit,
  onSelectExtraPaper: (EpubExtraPaperTheme) -> Unit,
  onSelectFont: (ReadingFontFamily) -> Unit,
  onFontSizeChange: (Int) -> Unit,
  onLineSpacingChange: (Float) -> Unit,
  onParagraphSpacingChange: (Int) -> Unit,
  onMarginChange: (Int) -> Unit,
  onJustifyChange: (Boolean) -> Unit,
  onDimChange: (Float) -> Unit,
  onDismiss: () -> Unit
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text("Reading Settings", style = MaterialTheme.typography.titleLarge)

      Text("Paper & Theme", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        ReaderTheme.entries.forEach { rt ->
          FilterChip(
            selected = extraPaper == EpubExtraPaperTheme.DEFAULT && preferences.readerTheme == rt,
            onClick = {
              onSelectExtraPaper(EpubExtraPaperTheme.DEFAULT)
              onSelectTheme(rt)
            },
            label = { Text(rt.label) }
          )
        }
        EpubExtraPaperTheme.entries.filter { it != EpubExtraPaperTheme.DEFAULT }.forEach { ep ->
          FilterChip(
            selected = extraPaper == ep,
            onClick = { onSelectExtraPaper(ep) },
            label = { Text(ep.label) }
          )
        }
      }

      Text("Typeface", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        ReadingFontFamily.entries.forEach { ff ->
          FilterChip(
            selected = preferences.readerFontFamily == ff,
            onClick = { onSelectFont(ff) },
            label = { Text(ff.label) }
          )
        }
      }

      Text("Alignment", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !justifyText, onClick = { onJustifyChange(false) }, label = { Text("Left") })
        FilterChip(selected = justifyText, onClick = { onJustifyChange(true) }, label = { Text("Justified") })
      }

      Text("Font Size: ${preferences.readerFontSizeSp} sp", style = MaterialTheme.typography.labelLarge)
      Slider(
        value = preferences.readerFontSizeSp.toFloat(),
        onValueChange = { onFontSizeChange(it.toInt()) },
        valueRange = 13f..32f
      )

      Text("Line Spacing: ${String.format(Locale.US, "%.2f", preferences.readerLineSpacing)}x", style = MaterialTheme.typography.labelLarge)
      Slider(
        value = preferences.readerLineSpacing,
        onValueChange = onLineSpacingChange,
        valueRange = 1.2f..2.2f
      )

      Text("Paragraph Spacing: ${preferences.readerParagraphSpacingDp} dp", style = MaterialTheme.typography.labelLarge)
      Slider(
        value = preferences.readerParagraphSpacingDp.toFloat(),
        onValueChange = { onParagraphSpacingChange(it.toInt()) },
        valueRange = 4f..26f
      )

      Text("Page Margins: $marginDp dp", style = MaterialTheme.typography.labelLarge)
      Slider(
        value = marginDp.toFloat(),
        onValueChange = { onMarginChange(it.toInt()) },
        valueRange = 12f..48f
      )

      Text("Screen Dimmer: ${(dimAmount * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
      Slider(
        value = dimAmount,
        onValueChange = onDimChange,
        valueRange = 0f..0.60f
      )

      Spacer(Modifier.height(20.dp))
    }
    }
  }
}
