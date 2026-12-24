package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.core.FormatUtils
import com.example.domain.model.AppPreferences
import com.example.domain.model.ArchiveItem
import com.example.domain.model.ViewMode
import com.example.media.PlaybackUiState

fun mediaTypeIcon(mediaType: String): ImageVector {
  return when (mediaType.lowercase()) {
    "texts" -> Icons.AutoMirrored.Filled.MenuBook
    "audio", "etree" -> Icons.Default.AudioFile
    "movies" -> Icons.Default.Movie
    "software" -> Icons.Default.Memory
    "image" -> Icons.Default.Image
    "web" -> Icons.Default.Public
    "collection" -> Icons.Default.Folder
    else -> Icons.Default.Archive
  }
}

fun mediaTypeDisplayLabel(mediaType: String): String {
  return when (mediaType.lowercase()) {
    "texts" -> "Book / Text"
    "audio", "etree" -> "Audio"
    "movies" -> "Video"
    "software" -> "Software"
    "image" -> "Image"
    "web" -> "Web Archive"
    "collection" -> "Collection"
    else -> mediaType.replaceFirstChar { it.uppercase() }
  }
}

@Composable
fun ArchiveItemCard(
  item: ArchiveItem,
  isFavorite: Boolean,
  viewMode: ViewMode,
  preferences: AppPreferences,
  onClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  onShare: () -> Unit,
  onOpenOnWeb: () -> Unit,
  onAddToCollection: (() -> Unit)? = null,
  onOpenInAnotherApp: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val corner = preferences.cardCornerRadiusDp.dp
  val compact = preferences.cardDensityCompact
  var menuExpanded by remember { mutableStateOf(false) }

  Card(
    onClick = onClick,
    shape = RoundedCornerShape(corner),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier.testTag("archive_item_${item.identifier}")
  ) {
    when (viewMode) {
      ViewMode.LIST, ViewMode.COMPACT_CARD -> {
        val thumbSize = if (viewMode == ViewMode.COMPACT_CARD) 64.dp else if (preferences.largeThumbnails) 84.dp else 68.dp
        val pad = if (compact) 8.dp else 12.dp
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(pad),
          verticalAlignment = Alignment.CenterVertically
        ) {
          ArchiveThumbnail(
            url = item.thumbnailUrl,
            mediaType = item.mediaType,
            contentDescription = item.title,
            modifier = Modifier
              .size(thumbSize)
              .clip(RoundedCornerShape((preferences.cardCornerRadiusDp / 2).coerceAtLeast(6).dp))
          )
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = item.title,
              style = MaterialTheme.typography.titleSmall,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = item.creator,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            ItemBadgeRow(item)
            if (hasAnyItemStats(item.downloads, item.favoritesCount, item.avgRating, item.reviewCount)) {
              Spacer(Modifier.height(4.dp))
              ItemStatsRow(
                views = item.downloads,
                favorites = item.favoritesCount,
                avgRating = item.avgRating,
                reviews = item.reviewCount
              )
            }
          }
          Column(horizontalAlignment = Alignment.End) {
            IconButton(
              onClick = onToggleFavorite,
              modifier = Modifier.testTag("fav_btn_${item.identifier}")
            ) {
              Icon(
                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
              )
            }
            IconButton(onClick = { menuExpanded = true }) {
              Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "More options for ${item.title}",
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }
      }

      ViewMode.STANDARD_CARD, ViewMode.GRID -> {
        val ratio = if (preferences.largeThumbnails) 1.0f else 1.2f
        Column(modifier = Modifier.fillMaxWidth()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(ratio)
              .background(MaterialTheme.colorScheme.surfaceContainer)
          ) {
            ArchiveThumbnail(
              url = item.thumbnailUrl,
              mediaType = item.mediaType,
              contentDescription = item.title,
              modifier = Modifier.fillMaxSize()
            )
            Surface(
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
              shape = RoundedCornerShape(99.dp),
              modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              ) {
                Icon(
                  imageVector = mediaTypeIcon(item.mediaType),
                  contentDescription = null,
                  modifier = Modifier.size(13.dp),
                  tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(4.dp))
                Text(
                  text = mediaTypeDisplayLabel(item.mediaType),
                  style = MaterialTheme.typography.labelSmall,
                  maxLines = 1,
                  softWrap = false
                )
              }
            }
          }

          Column(modifier = Modifier.padding(if (compact) 8.dp else 10.dp)) {
            Text(
              text = item.title,
              style = MaterialTheme.typography.titleSmall,
              minLines = 2,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = item.creator.ifBlank { "Internet Archive" },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            if (hasAnyItemStats(item.downloads, item.favoritesCount, item.avgRating, item.reviewCount)) {
              ItemStatsRow(
                views = item.downloads,
                favorites = item.favoritesCount,
                avgRating = item.avgRating,
                reviews = item.reviewCount
              )
              Spacer(Modifier.height(4.dp))
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              ItemBadgeRow(item, modifier = Modifier.weight(1f))
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = onToggleFavorite,
                  modifier = Modifier.testTag("fav_btn_${item.identifier}")
                ) {
                  Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                  )
                }
                IconButton(onClick = { menuExpanded = true }) {
                  Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More options",
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (menuExpanded) {
    ItemOptionsSheet(
      item = item,
      isFavorite = isFavorite,
      onDismiss = { menuExpanded = false },
      onToggleFavorite = onToggleFavorite,
      onShare = onShare,
      onOpenOnWeb = onOpenOnWeb,
      onAddToCollection = onAddToCollection,
      onOpenInAnotherApp = onOpenInAnotherApp
    )
  }
}

@Composable
private fun ItemBadgeRow(item: ArchiveItem, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (item.primaryFormat.isNotBlank()) {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        shape = RoundedCornerShape(6.dp)
      ) {
        Text(
          text = item.primaryFormat.take(12),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
      }
    }
    if (item.date.isNotBlank()) {
      Text(
        text = item.date.take(4),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false
      )
    }
  }
}

fun hasAnyItemStats(
  views: Long,
  favorites: Long,
  avgRating: Float?,
  reviews: Int
): Boolean = views > 0L || favorites > 0L || (avgRating != null && avgRating > 0f) || reviews > 0

@Composable
fun ItemStatsRow(
  views: Long,
  favorites: Long,
  avgRating: Float?,
  reviews: Int,
  modifier: Modifier = Modifier
) {
  val iconTint = MaterialTheme.colorScheme.onSurfaceVariant
  val textStyle = MaterialTheme.typography.labelSmall
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (views > 0L) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(Icons.Default.Visibility, contentDescription = "Views", tint = iconTint, modifier = Modifier.size(12.dp))
        Text(
          text = FormatUtils.formatCompactCount(views),
          style = textStyle,
          color = iconTint,
          maxLines = 1,
          softWrap = false
        )
      }
    }
    if (favorites > 0L) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(Icons.Default.Favorite, contentDescription = "Favorites", tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), modifier = Modifier.size(11.dp))
        Text(
          text = FormatUtils.formatCompactCount(favorites),
          style = textStyle,
          color = iconTint,
          maxLines = 1,
          softWrap = false
        )
      }
    }
    if (avgRating != null && avgRating > 0f) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(Icons.Default.Star, contentDescription = "Rating", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(12.dp))
        Text(
          text = String.format(java.util.Locale.US, "%.1f", avgRating),
          style = textStyle,
          color = iconTint,
          maxLines = 1,
          softWrap = false
        )
      }
    }
    if (reviews > 0) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(Icons.Default.ChatBubbleOutline, contentDescription = "Reviews", tint = iconTint, modifier = Modifier.size(11.dp))
        Text(
          text = FormatUtils.formatCompactCount(reviews.toLong()),
          style = textStyle,
          color = iconTint,
          maxLines = 1,
          softWrap = false
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemOptionsSheet(
  item: ArchiveItem,
  isFavorite: Boolean,
  onDismiss: () -> Unit,
  onToggleFavorite: () -> Unit,
  onShare: () -> Unit,
  onOpenOnWeb: () -> Unit,
  onAddToCollection: (() -> Unit)? = null,
  onOpenInAnotherApp: (() -> Unit)? = null
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(modifier = Modifier.padding(bottom = 20.dp)) {
      Text(
        text = item.title,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
      )
      ListItem(
        headlineContent = { Text(if (isFavorite) "Remove from Favorites" else "Add to Favorites") },
        leadingContent = {
          Icon(
            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = null
          )
        },
        modifier = Modifier.clickable {
          onDismiss()
          onToggleFavorite()
        }
      )
      if (onAddToCollection != null) {
        ListItem(
          headlineContent = { Text("Add to Collection") },
          leadingContent = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
          modifier = Modifier.clickable {
            onDismiss()
            onAddToCollection()
          }
        )
      }
      if (onOpenInAnotherApp != null) {
        ListItem(
          headlineContent = { Text("Open in Another App") },
          leadingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
          modifier = Modifier.clickable {
            onDismiss()
            onOpenInAnotherApp()
          }
        )
      }
      ListItem(
        headlineContent = { Text("Share Item Link") },
        leadingContent = { Icon(Icons.Default.Share, contentDescription = null) },
        modifier = Modifier.clickable {
          onDismiss()
          onShare()
        }
      )
      ListItem(
        headlineContent = { Text("Open on Internet Archive") },
        leadingContent = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
        modifier = Modifier.clickable {
          onDismiss()
          onOpenOnWeb()
        }
      )
    }
  }
}

@Composable
fun ArchiveThumbnail(
  url: String,
  mediaType: String,
  contentDescription: String,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val request = remember(url, context) {
    if (url.isNotBlank()) {
      ImageRequest.Builder(context)
        .data(url)
        .size(240)
        .precision(Precision.INEXACT)
        .crossfade(80)
        .build()
    } else null
  }
  Box(
    modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = mediaTypeIcon(mediaType),
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
      modifier = Modifier.size(32.dp)
    )
    if (request != null) {
      AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    }
  }
}

@Composable
fun rememberShimmerBrush(): Brush {
  val transition = rememberInfiniteTransition(label = "librix_shimmer")
  val translateX by transition.animateFloat(
    initialValue = -500f,
    targetValue = 1400f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1200, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "shimmer_x"
  )
  val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
  val highlightColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f)
  return Brush.linearGradient(
    colors = listOf(baseColor, highlightColor, baseColor),
    start = Offset(x = translateX - 320f, y = 0f),
    end = Offset(x = translateX, y = 200f)
  )
}

@Composable
fun LoadingStateView(
  message: String = "Fetching from Internet Archive…",
  viewMode: ViewMode = ViewMode.STANDARD_CARD,
  gridColumns: Int = 2,
  cardCornerRadiusDp: Int = 16,
  itemSpacingDp: Int = 12,
  modifier: Modifier = Modifier
) {
  val shimmer = rememberShimmerBrush()
  val corner = cardCornerRadiusDp.dp
  val cardBg = MaterialTheme.colorScheme.surfaceContainerLow

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp)
      .testTag("loading_shimmer_view"),
    verticalArrangement = Arrangement.spacedBy(itemSpacingDp.dp)
  ) {
    when (viewMode) {
      ViewMode.LIST, ViewMode.COMPACT_CARD -> {
        val thumbSize = if (viewMode == ViewMode.COMPACT_CARD) 60.dp else 72.dp
        val count = if (viewMode == ViewMode.COMPACT_CARD) 6 else 5
        repeat(count) { idx ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(corner))
              .background(cardBg)
              .padding(if (viewMode == ViewMode.COMPACT_CARD) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(thumbSize)
                .clip(RoundedCornerShape((cardCornerRadiusDp / 2).coerceAtLeast(6).dp))
                .background(shimmer)
            )
            Spacer(Modifier.width(12.dp))
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth(if (idx % 2 == 0) 0.88f else 0.72f)
                  .height(13.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(shimmer)
              )
              Box(
                modifier = Modifier
                  .fillMaxWidth(if (idx % 2 == 0) 0.50f else 0.60f)
                  .height(11.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(shimmer)
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                  modifier = Modifier
                    .width(48.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(shimmer)
                )
                Box(
                  modifier = Modifier
                    .width(34.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(shimmer)
                )
              }
            }
            Spacer(Modifier.width(8.dp))
            Box(
              modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(shimmer)
            )
          }
        }
      }

      ViewMode.GRID -> {
        val cols = gridColumns.coerceIn(2, 3)
        repeat(2) { rowIdx ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(itemSpacingDp.dp)
          ) {
            repeat(cols) { colIdx ->
              Column(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(corner))
                  .background(cardBg)
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.85f)
                    .background(shimmer)
                )
                Column(
                  modifier = Modifier.padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth(if ((rowIdx + colIdx) % 2 == 0) 0.9f else 0.75f)
                      .height(12.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(shimmer)
                  )
                  Box(
                    modifier = Modifier
                      .fillMaxWidth(0.55f)
                      .height(10.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(shimmer)
                  )
                }
              }
            }
          }
        }
      }

      ViewMode.STANDARD_CARD -> {
        repeat(2) { rowIdx ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(itemSpacingDp.dp)
          ) {
            repeat(2) { colIdx ->
              Column(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(corner))
                  .background(cardBg)
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.35f)
                    .background(shimmer)
                )
                Column(
                  modifier = Modifier.padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth(if ((rowIdx + colIdx) % 2 == 0) 0.88f else 0.72f)
                      .height(13.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(shimmer)
                  )
                  Box(
                    modifier = Modifier
                      .fillMaxWidth(0.55f)
                      .height(11.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(shimmer)
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                      modifier = Modifier
                        .width(44.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(shimmer)
                    )
                    Box(
                      modifier = Modifier
                        .width(30.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(shimmer)
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (message.isNotBlank()) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 4.dp)
      )
    }
  }
}

@Composable
fun ItemDetailsLoadingSkeleton(
  modifier: Modifier = Modifier
) {
  val shimmer = rememberShimmerBrush()
  val cardBg = MaterialTheme.colorScheme.surfaceContainerLow

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(16.dp)
      .testTag("details_loading_shimmer"),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // Cover + title/meta header skeleton
    Row(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier = Modifier
          .width(120.dp)
          .height(164.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(shimmer)
      )
      Spacer(Modifier.width(14.dp))
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .width(84.dp)
            .height(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(shimmer)
        )
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(shimmer)
        )
        Box(
          modifier = Modifier
            .fillMaxWidth(0.76f)
            .height(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(shimmer)
        )
        Box(
          modifier = Modifier
            .fillMaxWidth(0.55f)
            .height(14.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(shimmer)
        )
        Box(
          modifier = Modifier
            .fillMaxWidth(0.45f)
            .height(12.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(shimmer)
        )
      }
    }

    // Action buttons row skeleton
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier = Modifier
          .weight(1f)
          .height(42.dp)
          .clip(RoundedCornerShape(99.dp))
          .background(shimmer)
      )
      Box(
        modifier = Modifier
          .weight(0.9f)
          .height(42.dp)
          .clip(RoundedCornerShape(99.dp))
          .background(shimmer)
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      repeat(3) {
        Box(
          modifier = Modifier
            .weight(1f)
            .height(38.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(shimmer)
        )
      }
    }

    // Description block skeleton
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier = Modifier
          .width(110.dp)
          .height(18.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(shimmer)
      )
      repeat(3) { i ->
        Box(
          modifier = Modifier
            .fillMaxWidth(if (i == 2) 0.65f else 1f)
            .height(13.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(shimmer)
        )
      }
    }

    // Metadata card skeleton
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(cardBg)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      repeat(4) { i ->
        Box(
          modifier = Modifier
            .fillMaxWidth(if (i % 2 == 0) 0.85f else 0.68f)
            .height(12.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(shimmer)
        )
      }
    }

    // File rows skeleton
    repeat(3) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(cardBg)
          .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .fillMaxWidth(0.75f)
              .height(13.dp)
              .clip(RoundedCornerShape(5.dp))
              .background(shimmer)
          )
          Box(
            modifier = Modifier
              .fillMaxWidth(0.45f)
              .height(11.dp)
              .clip(RoundedCornerShape(5.dp))
              .background(shimmer)
          )
        }
        Spacer(Modifier.width(10.dp))
        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(shimmer)
        )
      }
    }
  }
}

@Composable
fun ErrorStateView(
  message: String,
  onRetry: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Surface(
      color = MaterialTheme.colorScheme.errorContainer,
      shape = CircleShape,
      modifier = Modifier.size(56.dp)
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Default.CloudOff,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onErrorContainer
        )
      }
    }
    Spacer(Modifier.height(14.dp))
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center
    )
    if (onRetry != null) {
      Spacer(Modifier.height(14.dp))
      Button(onClick = onRetry, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Retry")
      }
    }
  }
}

@Composable
fun EmptyStateView(
  icon: ImageVector,
  title: String,
  subtitle: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      shape = CircleShape,
      modifier = Modifier.size(64.dp)
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp)
        )
      }
    }
    Spacer(Modifier.height(14.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(4.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center
    )
    if (actionLabel != null && onAction != null) {
      Spacer(Modifier.height(14.dp))
      Button(onClick = onAction) { Text(actionLabel) }
    }
  }
}

@Composable
fun MiniAudioPlayerBar(
  playbackState: PlaybackUiState,
  onOpenFullPlayer: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onSkipNext: () -> Unit,
  onDismiss: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  if (!playbackState.hasActiveMedia) return
  val progress = if (playbackState.durationMs > 0L) {
    (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
  } else 0f

  var rawDragY by remember(playbackState.identifier, playbackState.fileName) { mutableStateOf(0f) }
  val animatedOffsetY by animateFloatAsState(
    targetValue = rawDragY,
    animationSpec = spring(),
    label = "mini_player_drag"
  )
  val dragAlpha = (1f - (animatedOffsetY / 160f)).coerceIn(0.25f, 1f)

  val smoothProgress by animateFloatAsState(
    targetValue = progress,
    animationSpec = spring(stiffness = 400f),
    label = "mini_progress"
  )

  Surface(
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
    modifier = modifier
      .fillMaxWidth()
      .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
      .alpha(dragAlpha)
      .pointerInput(playbackState.isPlaying) {
        detectVerticalDragGestures(
          onDragEnd = {
            if (rawDragY > 65f) {
              rawDragY = 0f
              onDismiss()
            } else {
              rawDragY = 0f
            }
          },
          onDragCancel = { rawDragY = 0f },
          onVerticalDrag = { change, dragAmount ->
            val next = (rawDragY + dragAmount).coerceAtLeast(0f)
            if (next > 0f) {
              change.consume()
              rawDragY = next
            }
          }
        )
      }
      .clip(RoundedCornerShape(20.dp))
      .clickable(onClick = onOpenFullPlayer)
      .testTag("mini_audio_player")
  ) {
    Column {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        ArchiveThumbnail(
          url = playbackState.thumbnailUrl,
          mediaType = "audio",
          contentDescription = playbackState.trackTitle,
          modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = playbackState.trackTitle,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = if (!playbackState.isPlaying) "Paused • Swipe down to close"
              else "${playbackState.creator} • ${FormatUtils.formatDurationMs(playbackState.positionMs)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        IconButton(onClick = onTogglePlayPause) {
          Icon(
            imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (playbackState.isPlaying) "Pause" else "Play"
          )
        }
        IconButton(onClick = onSkipNext) {
          Icon(
            imageVector = Icons.Default.SkipNext,
            contentDescription = "Next track"
          )
        }
      }
      LinearProgressIndicator(
        progress = { smoothProgress },
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
        modifier = Modifier
          .fillMaxWidth()
          .height(2.5.dp)
      )
    }
  }
}

@Composable
fun LoadMoreFooterButton(
  isLoading: Boolean,
  loadedCount: Int,
  totalCount: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Surface(
      onClick = onClick,
      enabled = !isLoading,
      shape = CircleShape,
      color = MaterialTheme.colorScheme.secondaryContainer,
      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      tonalElevation = 1.dp,
      modifier = Modifier
        .height(48.dp)
        .testTag("load_more_items_button")
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = "Loading more…",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
          )
        } else {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = "Load More Items",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
          )
        }
      }
    }
    if (totalCount > 0 && loadedCount > 0) {
      Text(
        text = "Showing ${FormatUtils.formatCompactCount(loadedCount.toLong())} of ${FormatUtils.formatCompactCount(totalCount.toLong())}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
      )
    }
  }
}

