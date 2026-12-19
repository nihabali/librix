package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppPreferences
import com.example.domain.model.ArchiveItem
import com.example.domain.model.ViewMode
import com.example.ui.components.ArchiveItemCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.viewmodel.ExploreCategorySpec
import com.example.ui.viewmodel.ExploreViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
  viewModel: ExploreViewModel,
  preferences: AppPreferences,
  favoriteIds: Set<String>,
  onOpenItem: (String) -> Unit,
  onToggleFavorite: (ArchiveItem) -> Unit,
  onShareItem: (ArchiveItem) -> Unit,
  onOpenOnWeb: (ArchiveItem) -> Unit,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val activeCat = uiState.activeCategory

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
              style = MaterialTheme.typography.titleLarge
            )
            if (activeCat != null) {
              Text(
                text = "${uiState.totalFound} items found",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
        }
      )
    }
  ) { innerPadding ->
    if (activeCat == null) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
      ) {
        viewModel.categoryGroups.forEach { (groupTitle, specs) ->
          item(key = "group_$groupTitle") {
            ExploreGroupSection(
              groupTitle = groupTitle,
              specs = specs,
              onSelectCategory = { viewModel.openCategory(it) }
            )
          }
        }
      }
    } else {
      when {
        uiState.isLoading -> LoadingStateView(
          message = "Loading ${activeCat.title}…",
          viewMode = preferences.viewMode,
          gridColumns = preferences.gridColumns,
          cardCornerRadiusDp = preferences.cardCornerRadiusDp,
          itemSpacingDp = preferences.itemSpacingDp,
          modifier = Modifier.padding(innerPadding)
        )
        uiState.errorMessage != null && uiState.items.isEmpty() -> ErrorStateView(
          message = uiState.errorMessage.orEmpty(),
          onRetry = { viewModel.openCategory(activeCat) },
          modifier = Modifier.padding(innerPadding)
        )
        uiState.items.isEmpty() -> EmptyStateView(
          icon = Icons.Default.Explore,
          title = "No items found",
          subtitle = "Internet Archive returned no public items for this category.",
          modifier = Modifier.padding(innerPadding)
        )
        preferences.viewMode == ViewMode.GRID || preferences.viewMode == ViewMode.STANDARD_CARD -> {
          val gridState = rememberLazyGridState()
          val shouldLoadMore by remember {
            derivedStateOf {
              val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
              last >= uiState.items.size - 4
            }
          }
          LaunchedEffect(shouldLoadMore) {
            if (shouldLoadMore && uiState.canLoadMore) viewModel.loadMore()
          }
          LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(preferences.gridColumns),
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp),
            verticalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
          ) {
            items(uiState.items, key = { it.identifier }) { item ->
              ArchiveItemCard(
                item = item,
                isFavorite = item.identifier in favoriteIds,
                viewMode = preferences.viewMode,
                preferences = preferences,
                onClick = { onOpenItem(item.identifier) },
                onToggleFavorite = { onToggleFavorite(item) },
                onShare = { onShareItem(item) },
                onOpenOnWeb = { onOpenOnWeb(item) }
              )
            }
            if (uiState.isLoadingMore) {
              item {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
              }
            }
          }
        }
        else -> {
          val listState = rememberLazyListState()
          val shouldLoadMore by remember {
            derivedStateOf {
              val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
              last >= uiState.items.size - 4
            }
          }
          LaunchedEffect(shouldLoadMore) {
            if (shouldLoadMore && uiState.canLoadMore) viewModel.loadMore()
          }
          LazyColumn(
            state = listState,
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
          ) {
            items(uiState.items, key = { it.identifier }) { item ->
              ArchiveItemCard(
                item = item,
                isFavorite = item.identifier in favoriteIds,
                viewMode = preferences.viewMode,
                preferences = preferences,
                onClick = { onOpenItem(item.identifier) },
                onToggleFavorite = { onToggleFavorite(item) },
                onShare = { onShareItem(item) },
                onOpenOnWeb = { onOpenOnWeb(item) },
                modifier = Modifier.fillMaxWidth()
              )
            }
            if (uiState.isLoadingMore) {
              item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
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
