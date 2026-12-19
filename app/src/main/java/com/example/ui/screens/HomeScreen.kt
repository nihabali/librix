package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppIconVariant
import com.example.core.AppResult
import com.example.domain.model.AppPreferences
import com.example.domain.model.ArchiveItem
import com.example.domain.model.MediaTypeFilter
import com.example.domain.model.ViewMode
import com.example.repository.HomeFeedData
import com.example.ui.components.ArchiveItemCard
import com.example.ui.components.ArchiveLinksSheet
import com.example.ui.components.ArchiveThumbnail
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  preferences: AppPreferences,
  isSignedIn: Boolean,
  onOpenSearch: () -> Unit,
  onOpenAccount: () -> Unit,
  onOpenItem: (String) -> Unit,
  onOpenCollectionBrowse: (collectionId: String, title: String) -> Unit,
  onOpenViewAll: (title: String, query: String) -> Unit,
  onShareItem: (ArchiveItem) -> Unit,
  onOpenOnWeb: (ArchiveItem) -> Unit,
  onOpenInAnotherApp: (ArchiveItem) -> Unit = onOpenOnWeb,
  bottomContentPadding: androidx.compose.ui.unit.Dp = 112.dp,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
  val collections by viewModel.collections.collectAsStateWithLifecycle()
  var collectionTargetItem by remember { mutableStateOf<ArchiveItem?>(null) }

  val isGrid = preferences.viewMode.isGrid
  val listState = rememberLazyListState()

  // Trigger infinite scroll for Top Collections when near the bottom of Home
  val shouldLoadMoreCollections by remember {
    derivedStateOf {
      val info = listState.layoutInfo
      val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
      val total = info.totalItemsCount
      total > 4 && lastVisible >= total - 4
    }
  }
  LaunchedEffect(shouldLoadMoreCollections, uiState.canLoadMoreCollections, uiState.isLoadingMoreCollections) {
    if (shouldLoadMoreCollections && uiState.canLoadMoreCollections && !uiState.isLoadingMoreCollections) {
      viewModel.loadMoreTopCollections()
    }
  }

  var showArchiveLinks by remember { mutableStateOf(false) }

  val iconVariant = remember(preferences.appIconVariantId) {
    AppIconVariant.fromId(preferences.appIconVariantId)
  }

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = bottomContentPadding),
      verticalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
    ) {
      // Compact modern header matching the floating bottom nav aesthetic
      item(key = "home_compact_header", contentType = "header") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp, bottom = 2.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Image(
              painter = painterResource(iconVariant.drawableRes),
              contentDescription = "Librix Logo",
              modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(9.dp))
            Text(
              text = "Librix",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            IconButton(
              onClick = { viewModel.refresh() },
              modifier = Modifier.testTag("home_refresh_btn")
            ) {
              HomeRefreshIcon(isRefreshing = uiState.isRefreshing)
            }
            IconButton(
              onClick = { showArchiveLinks = true },
              modifier = Modifier.testTag("home_archive_links_btn")
            ) {
              Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Internet Archive links & Donate",
                modifier = Modifier.size(21.dp)
              )
            }
            IconButton(
              onClick = { viewModel.setViewMode(if (isGrid) ViewMode.LIST else ViewMode.GRID) },
              modifier = Modifier.testTag("home_view_options_btn")
            ) {
              AnimatedContent(
                targetState = isGrid,
                transitionSpec = { (fadeIn() + scaleIn()) togetherWith (fadeOut() + scaleOut()) },
                label = "view_mode_icon"
              ) { grid ->
                Icon(
                  imageVector = if (grid) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                  contentDescription = if (grid) "Switch to List view" else "Switch to Grid view",
                  modifier = Modifier.size(21.dp)
                )
              }
            }
            IconButton(
              onClick = onOpenAccount,
              modifier = Modifier.testTag("home_account_btn")
            ) {
              Icon(
                imageVector = Icons.Default.AccountCircle,
                contentDescription = if (isSignedIn) "Signed-in Profile" else "Account and Guest Mode",
                tint = if (isSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
              )
            }
          }

          // Compact pill search trigger
          Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .clip(RoundedCornerShape(24.dp))
              .clickable(onClick = onOpenSearch)
              .testTag("home_search_bar")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
              )
              Spacer(Modifier.width(10.dp))
              Text(
                text = "Search books, audio, video, collections…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }

      // Horizontal category selector
      item(key = "home_cat_chips", contentType = "chips") {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(MediaTypeFilter.entries, key = { it.id }) { cat ->
            FilterChip(
              selected = uiState.selectedCategory == cat,
              onClick = { viewModel.selectCategory(cat) },
              label = { Text(cat.label, maxLines = 1, softWrap = false) },
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.testTag("home_cat_${cat.id}")
            )
          }
        }
      }

      when (val feed = uiState.feedState) {
        is AppResult.Loading -> {
          item(key = "home_loading", contentType = "loading") {
            LoadingStateView(
              message = "Loading catalog…",
              viewMode = if (isGrid) ViewMode.GRID else ViewMode.LIST,
              gridColumns = preferences.gridColumns,
              cardCornerRadiusDp = preferences.cardCornerRadiusDp,
              itemSpacingDp = preferences.itemSpacingDp
            )
          }
        }
        is AppResult.Error -> {
          item(key = "home_error", contentType = "error") {
            ErrorStateView(
              message = feed.message,
              onRetry = { viewModel.refresh() }
            )
          }
        }
        is AppResult.Success -> {
          val data: HomeFeedData = feed.data
          val catFilter = uiState.selectedCategory.apiMediaType?.let { " AND mediatype:$it" } ?: ""
          val sections = listOf(
            HomeSection("Featured Items", data.featured, "(-access-restricted-item:true$catFilter) AND (collection:opensource OR collection:librivoxaudio OR collection:prelinger)"),
            HomeSection("Trending Items", data.trending, "-access-restricted-item:true$catFilter"),
            HomeSection("Recently Added", data.recentlyAdded, "-access-restricted-item:true$catFilter"),
            HomeSection("Popular Books", data.popularBooks, "mediatype:texts AND -access-restricted-item:true"),
            HomeSection("Popular Audio", data.popularAudio, "mediatype:audio AND -access-restricted-item:true"),
            HomeSection("Popular Movies", data.popularMovies, "mediatype:movies AND -access-restricted-item:true"),
            HomeSection("Software & Games", data.softwareAndGames, "mediatype:software AND -access-restricted-item:true"),
            HomeSection("Historical Images", data.historicalImages, "mediatype:image AND -access-restricted-item:true")
          ).filter { it.items.isNotEmpty() }

          sections.forEach { section ->
            item(key = "header_${section.title}", contentType = "section_header") {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = section.title,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onOpenViewAll(section.title, section.query) }) {
                  Text("View All", maxLines = 1, softWrap = false)
                }
              }
            }

            if (!isGrid) {
              items(
                items = section.items.take(4),
                key = { "${section.title}_${it.identifier}" },
                contentType = { "list_card" }
              ) { item ->
                ArchiveItemCard(
                  item = item,
                  isFavorite = item.identifier in favoriteIds,
                  viewMode = ViewMode.LIST,
                  preferences = preferences,
                  onClick = {
                    if (item.mediaType.equals("collection", ignoreCase = true)) {
                      onOpenCollectionBrowse(item.identifier, item.title)
                    } else {
                      onOpenItem(item.identifier)
                    }
                  },
                  onToggleFavorite = { viewModel.toggleFavorite(item) },
                  onShare = { onShareItem(item) },
                  onOpenOnWeb = { onOpenOnWeb(item) },
                  onAddToCollection = { collectionTargetItem = item },
                  onOpenInAnotherApp = { onOpenInAnotherApp(item) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                )
              }
            } else {
              item(key = "row_${section.title}", contentType = "grid_row") {
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
                ) {
                  items(
                    items = section.items,
                    key = { "${section.title}_${it.identifier}" },
                    contentType = { "grid_card" }
                  ) { item ->
                    ArchiveItemCard(
                      item = item,
                      isFavorite = item.identifier in favoriteIds,
                      viewMode = ViewMode.GRID,
                      preferences = preferences,
                      onClick = {
                        if (item.mediaType.equals("collection", ignoreCase = true)) {
                          onOpenCollectionBrowse(item.identifier, item.title)
                        } else {
                          onOpenItem(item.identifier)
                        }
                      },
                      onToggleFavorite = { viewModel.toggleFavorite(item) },
                      onShare = { onShareItem(item) },
                      onOpenOnWeb = { onOpenOnWeb(item) },
                      onAddToCollection = { collectionTargetItem = item },
                      onOpenInAnotherApp = { onOpenInAnotherApp(item) },
                      modifier = Modifier.width(168.dp)
                    )
                  }
                }
              }
            }
          }

          if (uiState.isLoadingSecondary) {
            item(key = "secondary_loading", contentType = "spinner") {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
              ) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
              }
            }
          }
        }
      }

      // Infinite-scroll Top Collections section matching archive.org homepage
      if (uiState.topCollections.isNotEmpty()) {
        item(key = "top_collections_header", contentType = "section_header") {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 16.dp, top = 8.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
              )
              Text(
                text = "Top Collections",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
              )
              TextButton(
                onClick = {
                  onOpenViewAll("Top Collections", "mediatype:collection AND -access-restricted-item:true")
                }
              ) {
                Text("Explore", maxLines = 1, softWrap = false)
              }
            }
            Text(
              text = "Tap any collection to browse & filter by media type",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        if (!isGrid) {
          items(
            items = uiState.topCollections,
            key = { "topcol_list_${it.identifier}" },
            contentType = { "topcol_list" }
          ) { col ->
            TopCollectionListRow(
              item = col,
              preferences = preferences,
              onClick = { onOpenCollectionBrowse(col.identifier, col.title) },
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .animateItem()
            )
          }
        } else {
          val pairs = uiState.topCollections.chunked(2)
          items(
            items = pairs,
            key = { pair -> "topcol_row_${pair.first().identifier}" },
            contentType = { "topcol_grid_row" }
          ) { pair ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .animateItem(),
              horizontalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
            ) {
              pair.forEach { col ->
                TopCollectionGridCard(
                  item = col,
                  preferences = preferences,
                  onClick = { onOpenCollectionBrowse(col.identifier, col.title) },
                  modifier = Modifier.weight(1f)
                )
              }
              if (pair.size == 1) {
                Spacer(Modifier.weight(1f))
              }
            }
          }
        }
      }

      if (uiState.isLoadingMoreCollections) {
        item(key = "top_collections_loading_more", contentType = "spinner") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
          ) {
            CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
              text = "Loading more collections…",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }

    collectionTargetItem?.let { target ->
      AddToCollectionDialog(
        collections = collections,
        onDismiss = { collectionTargetItem = null },
        onSelectCollection = { id ->
          viewModel.addToCollection(id, target)
          collectionTargetItem = null
        },
        onCreateNew = { name, desc ->
          viewModel.createCollectionAndAdd(name, desc, target)
          collectionTargetItem = null
        }
      )
    }

    if (showArchiveLinks) {
      ArchiveLinksSheet(onDismiss = { showArchiveLinks = false })
    }
  }
}

@Composable
private fun HomeRefreshIcon(isRefreshing: Boolean) {
  if (isRefreshing) {
    val refreshSpin = rememberInfiniteTransition(label = "home_refresh")
    val spinAngle by refreshSpin.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
      label = "spin_deg"
    )
    Icon(
      imageVector = Icons.Default.Refresh,
      contentDescription = "Refreshing Home",
      modifier = Modifier
        .size(21.dp)
        .graphicsLayer { rotationZ = spinAngle }
    )
  } else {
    Icon(
      imageVector = Icons.Default.Refresh,
      contentDescription = "Refresh Home",
      modifier = Modifier.size(21.dp)
    )
  }
}

@Composable
private fun TopCollectionGridCard(
  item: ArchiveItem,
  preferences: AppPreferences,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    onClick = onClick,
    shape = RoundedCornerShape(preferences.cardCornerRadiusDp.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier.testTag("top_collection_${item.identifier}")
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      ArchiveThumbnail(
        url = item.thumbnailUrl,
        mediaType = "collection",
        contentDescription = item.title,
        modifier = Modifier
          .fillMaxWidth()
          .height(104.dp)
      )
      Column(modifier = Modifier.padding(10.dp)) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          minLines = 2,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        if (com.example.ui.components.hasAnyItemStats(item.downloads, item.favoritesCount, item.avgRating, item.reviewCount)) {
          com.example.ui.components.ItemStatsRow(
            views = item.downloads,
            favorites = item.favoritesCount,
            avgRating = item.avgRating,
            reviews = item.reviewCount
          )
        } else {
          Text(
            text = "Collection",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
          )
        }
      }
    }
  }
}

@Composable
private fun TopCollectionListRow(
  item: ArchiveItem,
  preferences: AppPreferences,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    onClick = onClick,
    shape = RoundedCornerShape(preferences.cardCornerRadiusDp.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = modifier.testTag("top_collection_${item.identifier}")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      ArchiveThumbnail(
        url = item.thumbnailUrl,
        mediaType = "collection",
        contentDescription = item.title,
        modifier = Modifier
          .size(56.dp)
          .clip(RoundedCornerShape(10.dp))
      )
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        if (com.example.ui.components.hasAnyItemStats(item.downloads, item.favoritesCount, item.avgRating, item.reviewCount)) {
          com.example.ui.components.ItemStatsRow(
            views = item.downloads,
            favorites = item.favoritesCount,
            avgRating = item.avgRating,
            reviews = item.reviewCount
          )
        } else {
          Text(
            text = item.identifier,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

private data class HomeSection(
  val title: String,
  val items: List<ArchiveItem>,
  val query: String
)
