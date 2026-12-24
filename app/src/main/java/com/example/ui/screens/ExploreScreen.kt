package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppPreferences
import com.example.domain.model.ArchiveItem
import com.example.domain.model.MediaTypeFilter
import com.example.domain.model.ViewMode
import com.example.ui.components.ArchiveItemCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadMoreFooterButton
import com.example.ui.components.LoadingStateView
import com.example.ui.components.pressScale
import com.example.ui.viewmodel.ExploreCategorySpec
import com.example.ui.viewmodel.ExploreViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
  viewModel: ExploreViewModel,
  preferences: AppPreferences,
  favoriteIds: Set<String>,
  onOpenItem: (String) -> Unit,
  onOpenCollectionBrowse: (collectionId: String, title: String) -> Unit = { _, _ -> },
  onToggleFavorite: (ArchiveItem) -> Unit,
  onShareItem: (ArchiveItem) -> Unit,
  onOpenOnWeb: (ArchiveItem) -> Unit,
  onSetViewMode: (ViewMode) -> Unit = {},
  bottomContentPadding: Dp = 112.dp,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val activeCat = uiState.activeCategory
  val isGrid = preferences.viewMode.isGrid

  if (activeCat != null) {
    BackHandler { viewModel.closeCategory() }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = activeCat?.title ?: "Explore Archive",
              style = MaterialTheme.typography.titleLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (activeCat != null) {
              Text(
                text = if (activeCat.collectionIdentifier != null) {
                  "${uiState.totalFound} items • ${activeCat.collectionIdentifier}"
                } else {
                  "${uiState.totalFound} items found"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        },
        navigationIcon = {
          if (activeCat != null) {
            IconButton(onClick = { viewModel.closeCategory() }) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to categories")
            }
          }
        },
        actions = {
          if (activeCat != null) {
            IconButton(
              onClick = { onSetViewMode(if (isGrid) ViewMode.LIST else ViewMode.GRID) },
              modifier = Modifier.testTag("explore_view_toggle_btn")
            ) {
              AnimatedContent(
                targetState = isGrid,
                transitionSpec = { (fadeIn() + scaleIn()) togetherWith (fadeOut() + scaleOut()) },
                label = "explore_view_icon"
              ) { grid ->
                Icon(
                  imageVector = if (grid) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                  contentDescription = if (grid) "Switch to List view" else "Switch to Grid view"
                )
              }
            }
          }
        }
      )
    }
  ) { innerPadding ->
    if (activeCat == null) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(20.dp)
      ) {
        viewModel.categoryGroups.forEach { (groupTitle, specs) ->
          item(key = "group_$groupTitle", contentType = "explore_group") {
            ExploreGroupSection(
              groupTitle = groupTitle,
              specs = specs,
              onSelectCategory = { viewModel.openCategory(it) }
            )
          }
        }
      }
    } else {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        // Media Type filter chips when browsing inside a Collection (matches archive.org)
        if (activeCat.collectionIdentifier != null) {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            val filters = listOf(
              MediaTypeFilter.ALL,
              MediaTypeFilter.TEXTS,
              MediaTypeFilter.AUDIO,
              MediaTypeFilter.VIDEO,
              MediaTypeFilter.SOFTWARE,
              MediaTypeFilter.IMAGES,
              MediaTypeFilter.OTHER
            )
            items(
              items = filters,
              key = { it.id },
              contentType = { "filter_chip" }
            ) { filter ->
              FilterChip(
                selected = uiState.mediaTypeFilter == filter,
                onClick = { viewModel.setMediaTypeFilter(filter) },
                label = { Text(filter.label, maxLines = 1, softWrap = false) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("collection_filter_${filter.id}")
              )
            }
          }
        }

        when {
          uiState.isLoading -> LoadingStateView(
            message = "Loading ${activeCat.title}…",
            viewMode = if (isGrid) ViewMode.GRID else ViewMode.LIST,
            gridColumns = preferences.gridColumns,
            cardCornerRadiusDp = preferences.cardCornerRadiusDp,
            itemSpacingDp = preferences.itemSpacingDp
          )
          uiState.errorMessage != null && uiState.items.isEmpty() -> ErrorStateView(
            message = uiState.errorMessage.orEmpty(),
            onRetry = { viewModel.openCategory(activeCat, uiState.mediaTypeFilter) }
          )
          uiState.items.isEmpty() -> EmptyStateView(
            icon = Icons.Default.Explore,
            title = "No items found",
            subtitle = "Try switching the media type filter or browsing another collection.",
            modifier = Modifier.padding(bottom = bottomContentPadding)
          )
          isGrid -> {
            val gridState = rememberLazyGridState()
            LazyVerticalGrid(
              state = gridState,
              columns = GridCells.Fixed(preferences.gridColumns),
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding),
              horizontalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp),
              verticalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
            ) {
              items(uiState.items, key = { it.identifier }, contentType = { "grid_card" }) { item ->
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
                  onToggleFavorite = { onToggleFavorite(item) },
                  onShare = { onShareItem(item) },
                  onOpenOnWeb = { onOpenOnWeb(item) }
                )
              }
              if (uiState.canLoadMore || uiState.isLoadingMore) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "explore_load_more") {
                  LoadMoreFooterButton(
                    isLoading = uiState.isLoadingMore,
                    loadedCount = uiState.items.size,
                    totalCount = uiState.totalFound,
                    onClick = { viewModel.loadMore() }
                  )
                }
              }
            }
          }
          else -> {
            val listState = rememberLazyListState()
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding),
              verticalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
            ) {
              items(uiState.items, key = { it.identifier }, contentType = { "list_card" }) { item ->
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
                  onToggleFavorite = { onToggleFavorite(item) },
                  onShare = { onShareItem(item) },
                  onOpenOnWeb = { onOpenOnWeb(item) },
                  modifier = Modifier.fillMaxWidth()
                )
              }
              if (uiState.canLoadMore || uiState.isLoadingMore) {
                item(key = "explore_list_load_more") {
                  LoadMoreFooterButton(
                    isLoading = uiState.isLoadingMore,
                    loadedCount = uiState.items.size,
                    totalCount = uiState.totalFound,
                    onClick = { viewModel.loadMore() }
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ExploreGroupSection(
  groupTitle: String,
  specs: List<ExploreCategorySpec>,
  onSelectCategory: (ExploreCategorySpec) -> Unit
) {
  val groupIcon = when (groupTitle) {
    "Books & Texts" -> Icons.AutoMirrored.Filled.MenuBook
    "Audio" -> Icons.Default.AudioFile
    "Video" -> Icons.Default.Movie
    "Software" -> Icons.Default.Memory
    "Images" -> Icons.Default.Image
    else -> Icons.Default.Public
  }

  Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = groupIcon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp)
      )
      Spacer(Modifier.size(8.dp))
      Text(text = groupTitle, style = MaterialTheme.typography.titleLarge)
    }
    Spacer(Modifier.height(10.dp))
    val rows = specs.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      rows.forEach { pair ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          pair.forEach { spec ->
            Card(
              onClick = { onSelectCategory(spec) },
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              modifier = Modifier
                .weight(1f)
                .pressScale()
                .testTag("explore_cat_${spec.id}")
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Text(
                  text = spec.title,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                  text = spec.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
          if (pair.size == 1) {
            Spacer(Modifier.weight(1f))
          }
        }
      }
    }
  }
}
