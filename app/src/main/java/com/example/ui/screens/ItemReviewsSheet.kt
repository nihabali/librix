package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarHalf
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.ArchiveReview
import com.example.ui.components.SheetScrollContainer
import java.util.Locale
import kotlin.math.roundToInt

private enum class ReviewSortOption(val label: String) {
  NEWEST("Newest"),
  HIGHEST("Highest Rated"),
  LOWEST("Lowest Rated")
}

@Composable
internal fun ReviewsPreviewSection(
  reviews: List<ArchiveReview>,
  avgRating: Float?,
  totalReviewCount: Int,
  onOpenAll: (initialReviewIndex: Int?) -> Unit,
  modifier: Modifier = Modifier
) {
  val displayCount = maxOf(totalReviewCount, reviews.size)
  val computedAvg = remember(reviews, avgRating) {
    when {
      avgRating != null && avgRating > 0f -> avgRating
      else -> {
        val rated = reviews.filter { it.stars > 0 }
        if (rated.isNotEmpty()) rated.map { it.stars }.average().toFloat() else null
      }
    }
  }
  val previewReviews = remember(reviews) { reviews.take(6) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    // Compact Rating Summary Header Row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f)
      ) {
        Icon(
          imageVector = Icons.Default.ChatBubbleOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp)
        )
        Text(
          text = "Reviews & Comments",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (displayCount > 0) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = CircleShape
          ) {
            Text(
              text = displayCount.toString(),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
          }
        }
      }

      if (reviews.isNotEmpty()) {
        TextButton(
          onClick = { onOpenAll(null) },
          modifier = Modifier.testTag("details_see_all_reviews_btn")
        ) {
          Text("See all ($displayCount)")
        }
      }
    }

    // Compact Rating Summary Badge Strip (when rating exists)
    if (computedAvg != null && computedAvg > 0f) {
      Surface(
        onClick = { if (reviews.isNotEmpty()) onOpenAll(null) },
        enabled = reviews.isNotEmpty(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("details_rating_summary_card")
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = String.format(Locale.US, "%.1f / 5", computedAvg),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface
            )
            RatingStarRow(rating = computedAvg, starSizeDp = 16)
          }
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
            shape = CircleShape
          ) {
            Text(
              text = if (displayCount == 1) "1 review" else "$displayCount reviews",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            )
          }
        }
      }
    }

    // Empty state or horizontal peeking preview row
    if (reviews.isEmpty()) {
      Text(
        text = "No community reviews yet on Internet Archive.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 2.dp)
      )
    } else {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(end = 12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("details_reviews_preview_row")
      ) {
        itemsIndexed(
          items = previewReviews,
          key = { idx, r -> "preview_${idx}_${r.reviewer}_${r.date}" },
          contentType = { _, _ -> "review_preview_card" }
        ) { idx, review ->
          ReviewPreviewCard(
            review = review,
            onClick = { onOpenAll(idx) },
            modifier = Modifier.testTag("review_preview_card_$idx")
          )
        }

        if (reviews.size > previewReviews.size) {
          item(key = "reviews_see_all_card", contentType = "see_all_card") {
            SeeAllReviewsCard(
              remainingCount = reviews.size - previewReviews.size,
              totalCount = displayCount,
              onClick = { onOpenAll(null) }
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ReviewPreviewCard(
  review: ArchiveReview,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    onClick = onClick,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    shape = RoundedCornerShape(16.dp),
    modifier = modifier
      .width(280.dp)
      .heightIn(min = 128.dp)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = review.reviewer,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (review.date.isNotBlank()) {
            Text(
              text = review.date,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1
            )
          }
        }
        if (review.stars > 0) {
          Spacer(Modifier.width(8.dp))
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = CircleShape
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Star,
                contentDescription = "${review.stars} stars",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(12.dp)
              )
              Text(
                text = "${review.stars}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer
              )
            }
          }
        }
      }

      if (review.title.isNotBlank()) {
        Text(
          text = review.title,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      val previewText = review.body.ifBlank {
        if (review.title.isNotBlank()) "" else "Rated ${review.stars} out of 5."
      }
      if (previewText.isNotBlank()) {
        Text(
          text = previewText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = if (review.title.isNotBlank()) 3 else 4,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
private fun SeeAllReviewsCard(
  remainingCount: Int,
  totalCount: Int,
  onClick: () -> Unit
) {
  Card(
    onClick = onClick,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier
      .width(136.dp)
      .heightIn(min = 128.dp)
      .testTag("reviews_see_all_preview_card")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
      Surface(
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        shape = CircleShape,
        modifier = Modifier.size(36.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = "See all reviews",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
          )
        }
      }
      Text(
        text = "See all $totalCount",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1
      )
      Text(
        text = "+$remainingCount more",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ItemReviewsSheet(
  reviews: List<ArchiveReview>,
  avgRating: Float?,
  totalReviewCount: Int,
  initialReviewIndex: Int? = null,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val listState = rememberLazyListState()

  // Precompute indexed list and star distribution once per reviews list
  val indexedReviews = remember(reviews) { reviews.withIndex().toList() }
  val starCounts = remember(reviews) {
    IntArray(6).also { counts ->
      for (review in reviews) {
        if (review.stars in 1..5) counts[review.stars]++
      }
    }
  }
  val totalRated = remember(starCounts) { (1..5).sumOf { starCounts[it] } }
  val computedAvg = remember(reviews, avgRating, totalRated, starCounts) {
    when {
      avgRating != null && avgRating > 0f -> avgRating
      totalRated > 0 -> {
        val weighted = (1..5).sumOf { it * starCounts[it] }
        weighted.toFloat() / totalRated.toFloat()
      }
      else -> null
    }
  }
  val displayCount = maxOf(totalReviewCount, reviews.size)

  var selectedStarFilter by remember { mutableIntStateOf(0) } // 0 = All, 1..5 = specific star
  var sortOption by remember { mutableStateOf(ReviewSortOption.NEWEST) }
  var showSortMenu by remember { mutableStateOf(false) }
  var showSearch by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }

  val filteredReviews = remember(indexedReviews, selectedStarFilter, sortOption, searchQuery) {
    val q = searchQuery.trim()
    val filtered = indexedReviews.filter { (_, review) ->
      val matchesStar = selectedStarFilter == 0 || review.stars == selectedStarFilter
      val matchesQuery = q.isEmpty() ||
        review.body.contains(q, ignoreCase = true) ||
        review.title.contains(q, ignoreCase = true) ||
        review.reviewer.contains(q, ignoreCase = true)
      matchesStar && matchesQuery
    }
    when (sortOption) {
      ReviewSortOption.NEWEST -> filtered.sortedByDescending { it.value.date }
      ReviewSortOption.HIGHEST -> filtered.sortedWith(
        compareByDescending<IndexedValue<ArchiveReview>> { it.value.stars }
          .thenByDescending { it.value.date }
      )
      ReviewSortOption.LOWEST -> filtered.sortedWith(
        compareBy<IndexedValue<ArchiveReview>> { if (it.value.stars > 0) it.value.stars else Int.MAX_VALUE }
          .thenByDescending { it.value.date }
      )
    }
  }

  LaunchedEffect(initialReviewIndex) {
    val targetIdx = initialReviewIndex ?: return@LaunchedEffect
    if (targetIdx > 0 && targetIdx < filteredReviews.size) {
      val listPos = filteredReviews.indexOfFirst { it.index == targetIdx }
      if (listPos > 0) {
        listState.scrollToItem(listPos)
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    modifier = Modifier.testTag("item_reviews_sheet")
  ) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .fillMaxHeight(0.92f)
    ) {
      // Sticky Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "Reviews & Comments ($displayCount)",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (reviews.size > 15) {
            IconButton(
              onClick = {
                showSearch = !showSearch
                if (!showSearch) searchQuery = ""
              },
              modifier = Modifier.testTag("reviews_sheet_search_toggle_btn")
            ) {
              Icon(
                imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                contentDescription = if (showSearch) "Close review search" else "Search reviews"
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("reviews_sheet_close_btn")
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Close reviews"
            )
          }
        }
      }

      // Optional quick keyword search bar when reviews.size > 15
      AnimatedVisibility(
        visible = showSearch && reviews.size > 15,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search reviewers or comments…") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .testTag("reviews_sheet_search_input")
        )
      }

      // Compact Star Distribution Summary
      if (totalRated > 0 || (computedAvg != null && computedAvg > 0f)) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(3.dp),
              modifier = Modifier.width(84.dp)
            ) {
              Text(
                text = String.format(Locale.US, "%.1f", computedAvg ?: 0f),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
              )
              RatingStarRow(rating = computedAvg ?: 0f, starSizeDp = 13)
              Text(
                text = "$totalRated rated",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
              )
            }

            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
              for (star in 5 downTo 1) {
                val count = starCounts[star]
                val fraction = if (totalRated > 0) count.toFloat() / totalRated.toFloat() else 0f
                val isSelected = selectedStarFilter == star
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = count > 0 || isSelected) {
                      selectedStarFilter = if (isSelected) 0 else star
                    }
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text(
                    text = "${star}★",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(20.dp)
                  )
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .height(6.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                  ) {
                    if (fraction > 0f) {
                      Box(
                        modifier = Modifier
                          .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                          .fillMaxHeight()
                          .clip(CircleShape)
                          .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.tertiary
                          )
                      )
                    }
                  }
                  Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(28.dp),
                    maxLines = 1
                  )
                }
              }
            }
          }
        }
      }

      // Sort & Star Filter Chips Row
      LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        item(key = "sort_dropdown") {
          Box {
            FilterChip(
              selected = sortOption != ReviewSortOption.NEWEST,
              onClick = { showSortMenu = true },
              leadingIcon = {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Sort,
                  contentDescription = null,
                  modifier = Modifier.size(FilterChipDefaults.IconSize)
                )
              },
              label = { Text(sortOption.label, maxLines = 1) },
              modifier = Modifier.testTag("reviews_sort_chip")
            )
            DropdownMenu(
              expanded = showSortMenu,
              onDismissRequest = { showSortMenu = false }
            ) {
              ReviewSortOption.entries.forEach { option ->
                DropdownMenuItem(
                  text = { Text(option.label) },
                  trailingIcon = {
                    if (sortOption == option) {
                      Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  },
                  onClick = {
                    sortOption = option
                    showSortMenu = false
                  }
                )
              }
            }
          }
        }

        item(key = "filter_all") {
          FilterChip(
            selected = selectedStarFilter == 0,
            onClick = { selectedStarFilter = 0 },
            label = { Text("All (${reviews.size})", maxLines = 1) },
            modifier = Modifier.testTag("reviews_filter_all")
          )
        }

        items(items = listOf(5, 4, 3, 2, 1), key = { "filter_star_$it" }) { star ->
          val count = starCounts[star]
          FilterChip(
            selected = selectedStarFilter == star,
            onClick = { selectedStarFilter = if (selectedStarFilter == star) 0 else star },
            label = {
              Text(
                text = if (count > 0) "${star}★ ($count)" else "${star}★",
                maxLines = 1
              )
            },
            modifier = Modifier.testTag("reviews_filter_${star}_star")
          )
        }
      }

      HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier.padding(top = 4.dp)
      )

      // Full Reviews LazyColumn
      if (filteredReviews.isEmpty()) {
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(24.dp),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = if (reviews.isEmpty()) {
                "No community reviews yet on Internet Archive."
              } else {
                "No reviews match your current filter."
              },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selectedStarFilter != 0 || searchQuery.isNotBlank()) {
              TextButton(
                onClick = {
                  selectedStarFilter = 0
                  searchQuery = ""
                }
              ) {
                Text("Clear filters")
              }
            }
          }
        }
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .testTag("reviews_sheet_list"),
          contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 24.dp
          ),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(
            items = filteredReviews,
            key = { "rev_${it.index}_${it.value.reviewer}_${it.value.date}" },
            contentType = { "full_review_card" }
          ) { (_, review) ->
            FullReviewCard(review = review)
          }
          item(key = "reviews_nav_bar_spacer") {
            Spacer(modifier = Modifier.navigationBarsPadding())
          }
        }
      }
    }
    }
  }
}

@Composable
private fun FullReviewCard(review: ArchiveReview) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = review.reviewer,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        if (review.date.isNotBlank()) {
          Spacer(Modifier.width(8.dp))
          Text(
            text = review.date,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
          )
        }
      }
      if (review.stars > 0) {
        RatingStarRow(rating = review.stars.toFloat(), starSizeDp = 14)
      }
      if (review.title.isNotBlank()) {
        Text(
          text = review.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
      if (review.body.isNotBlank()) {
        Text(
          text = review.body,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
    }
  }
}

@Composable
private fun RatingStarRow(
  rating: Float,
  starSizeDp: Int
) {
  val roundedHalf = (rating * 2f).roundToInt() / 2f
  Row(
    horizontalArrangement = Arrangement.spacedBy(1.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    for (s in 1..5) {
      val icon = when {
        roundedHalf >= s -> Icons.Default.Star
        roundedHalf >= s - 0.5f -> Icons.Default.StarHalf
        else -> Icons.Default.StarOutline
      }
      val tint = if (roundedHalf >= s - 0.5f) {
        MaterialTheme.colorScheme.tertiary
      } else {
        MaterialTheme.colorScheme.outlineVariant
      }
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(starSizeDp.dp)
      )
    }
  }
}
