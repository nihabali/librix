package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.viewmodel.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  preferences: AppPreferences,
  isSignedIn: Boolean,
  onOpenSearch: () -> Unit,
  onOpenAccount: () -> Unit,
  onOpenItem: (String) -> Unit,
  onOpenViewAll: (title: String, query: String) -> Unit,
  onShareItem: (ArchiveItem) -> Unit,
  onOpenOnWeb: (ArchiveItem) -> Unit,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
  var viewMenuExpanded by remember { mutableStateOf(false) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background
        ),
        title = {
          val iconVariant = remember(preferences.appIconVariantId) {
            AppIconVariant.fromId(preferences.appIconVariantId)
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
              painter = painterResource(iconVariant.drawableRes),
              contentDescription = "Librix Logo",
              modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
              text = "Librix",
              style = MaterialTheme.typography.headlineMedium,
              fontWeight = FontWeight.Normal
            )
          }
        },
        actions = {
          IconButton(
            onClick = onOpenSearch,
            modifier = Modifier.testTag("home_search_btn")
          ) {
            Icon(Icons.Default.Search, contentDescription = "Search Archive")
          }
          IconButton(
            onClick = { viewModel.refresh() },
            modifier = Modifier.testTag("home_refresh_btn")
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Home")
          }
          IconButton(
            onClick = { viewMenuExpanded = true },
            modifier = Modifier.testTag("home_view_options_btn")
          ) {
            Icon(
              imageVector = when (preferences.viewMode) {
                ViewMode.GRID -> Icons.Default.GridView
                ViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList
                ViewMode.COMPACT_CARD -> Icons.Default.ViewModule
                ViewMode.STANDARD_CARD -> Icons.Default.ViewAgenda
              },
              contentDescription = "View Options"
            )
          }
          IconButton(
            onClick = onOpenAccount,
            modifier = Modifier.testTag("home_account_btn")
          ) {
            Icon(
              imageVector = Icons.Default.AccountCircle,
              contentDescription = if (isSignedIn) "Signed-in Account" else "Account and Guest Mode",
              tint = if (isSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
          }
        }
      )
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
    ) {
      // Search bar trigger
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(onClick = onOpenSearch)
            .testTag("home_search_bar")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Default.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(12.dp))
            Text(
              text = "Search books, audio, video, software…",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      // Horizontal category selector
      item {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(MediaTypeFilter.entries, key = { it.id }) { cat ->
            FilterChip(
              selected = uiState.selectedCategory == cat,
              onClick = { viewModel.selectCategory(cat) },
              label = { Text(cat.label) },
              modifier = Modifier.testTag("home_cat_${cat.id}")
            )
          }
        }
      }

      when (val feed = uiState.feedState) {
        is AppResult.Loading -> {
          item {
            LoadingStateView(
              message = "Loading Internet Archive catalog…",
              viewMode = preferences.viewMode,
              gridColumns = preferences.gridColumns,
              cardCornerRadiusDp = preferences.cardCornerRadiusDp,
              itemSpacingDp = preferences.itemSpacingDp
            )
          }
        }
        is AppResult.Error -> {
          item {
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
            HomeSection("Historical Images", data.historicalImages, "mediatype:image AND -access-restricted-item:true"),
            HomeSection("Recommended Collections", data.recommendedCollections, "mediatype:collection AND -access-restricted-item:true")
          ).filter { it.items.isNotEmpty() }

          sections.forEach { section ->
            item(key = "header_${section.title}") {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = section.title,
                  style = MaterialTheme.typography.titleLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onOpenViewAll(section.title, section.query) }) {
                  Text("View All", maxLines = 1, softWrap = false)
                }
              }
            }

            if (preferences.viewMode == ViewMode.LIST || preferences.viewMode == ViewMode.COMPACT_CARD) {
              items(section.items.take(4), key = { "${section.title}_${it.identifier}" }) { item ->
                ArchiveItemCard(
                  item = item,
                  isFavorite = item.identifier in favoriteIds,
                  viewMode = preferences.viewMode,
                  preferences = preferences,
                  onClick = { onOpenItem(item.identifier) },
                  onToggleFavorite = { viewModel.toggleFavorite(item) },
                  onShare = { onShareItem(item) },
                  onOpenOnWeb = { onOpenOnWeb(item) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                )
              }
            } else {
              item(key = "row_${section.title}") {
                val cardWidth = if (preferences.viewMode == ViewMode.GRID) 168.dp else 220.dp
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
                ) {
                  items(section.items, key = { "${section.title}_${it.identifier}" }) { item ->
                    ArchiveItemCard(
                      item = item,
                      isFavorite = item.identifier in favoriteIds,
                      viewMode = preferences.viewMode,
                      preferences = preferences,
                      onClick = { onOpenItem(item.identifier) },
                      onToggleFavorite = { viewModel.toggleFavorite(item) },
                      onShare = { onShareItem(item) },
                      onOpenOnWeb = { onOpenOnWeb(item) },
                      modifier = Modifier.width(cardWidth)
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (viewMenuExpanded) {
      ModalBottomSheet(onDismissRequest = { viewMenuExpanded = false }) {
        Column(modifier = Modifier.padding(bottom = 20.dp)) {
          Text(
            text = "Layout View Options",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
          )
          ViewMode.entries.forEach { mode ->
            val selected = preferences.viewMode == mode
            ListItem(
              headlineContent = { Text(mode.label) },
              trailingContent = if (selected) {
                { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
              } else null,
              modifier = Modifier.clickable {
                viewMenuExpanded = false
                viewModel.setViewMode(mode)
              }
            )
          }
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
