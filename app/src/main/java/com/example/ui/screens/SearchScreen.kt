package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppPreferences
import com.example.domain.model.ArchiveItem
import com.example.domain.model.MediaTypeFilter
import com.example.domain.model.SearchFieldScope
import com.example.domain.model.SortOption
import com.example.domain.model.ViewMode
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.example.core.FormatUtils
import com.example.ui.components.ArchiveItemCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.SheetScrollContainer
import com.example.ui.components.LoadMoreFooterButton
import com.example.ui.components.LoadingStateView
import com.example.ui.viewmodel.SearchViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  preferences: AppPreferences,
  favoriteIds: Set<String>,
  onBack: () -> Unit,
  onOpenItem: (String) -> Unit,
  onToggleFavorite: (ArchiveItem) -> Unit,
  onShareItem: (ArchiveItem) -> Unit,
  onOpenOnWeb: (ArchiveItem) -> Unit,
  bottomContentPadding: Dp = 16.dp,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val history by viewModel.searchHistory.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var showFiltersSheet by remember { mutableStateOf(false) }
  var showSortMenu by remember { mutableStateOf(false) }

  val isGrid = preferences.searchViewMode.isGrid
  val hasActiveFilters = uiState.filter.mediaType != MediaTypeFilter.ALL ||
    uiState.filter.yearFrom.isNotBlank() ||
    uiState.filter.yearTo.isNotBlank() ||
    uiState.filter.creator.isNotBlank() ||
    uiState.filter.language.isNotBlank() ||
    uiState.filter.format.isNotBlank() ||
    uiState.filter.collection.isNotBlank() ||
    !uiState.filter.publicOnly

  val voiceIntent = remember {
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak search query for Internet Archive")
    }
  }
  val hasVoiceRecognizer = remember {
    voiceIntent.resolveActivity(context.packageManager) != null
  }
  val voiceLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      val spoken = result.data
        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        ?.firstOrNull()
      if (!spoken.isNullOrBlank()) {
        viewModel.executeSearch(spoken)
      }
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = { Text("Search Archive", style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("search_back_btn")
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(
            onClick = { showFiltersSheet = true },
            modifier = Modifier.testTag("search_filters_btn")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = if (hasActiveFilters) "Advanced Filters (active)" else "Advanced Filters",
                tint = if (hasActiveFilters) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
              )
              if (hasActiveFilters) {
                Box(
                  modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
              }
            }
          }
        }
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      // Search input field
      OutlinedTextField(
        value = uiState.filter.query,
        onValueChange = { viewModel.onQueryChange(it) },
        placeholder = { Text("Title, creator, subject, or identifier…") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (uiState.filter.query.isNotEmpty()) {
              IconButton(onClick = { viewModel.onQueryChange("") }) {
                Icon(Icons.Default.Clear, contentDescription = "Clear query")
              }
            }
            if (hasVoiceRecognizer) {
              IconButton(onClick = { voiceLauncher.launch(voiceIntent) }) {
                Icon(Icons.Default.Mic, contentDescription = "Voice search")
              }
            }
          }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { viewModel.executeSearch() }),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("search_input_field")
      )

      Spacer(Modifier.height(8.dp))

      // Compact M3 Scope pill chips (All, Title, Creator, Subject, Identifier)
      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        items(
          items = SearchFieldScope.entries,
          key = { it.id },
          contentType = { "scope_chip" }
        ) { scope ->
          val selected = uiState.filter.scope == scope
          FilterChip(
            selected = selected,
            onClick = { viewModel.setScope(scope) },
            shape = CircleShape,
            border = FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = selected,
              borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            ),
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            label = {
              Text(
                text = scope.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
              )
            }
          )
        }
      }

      // Live suggestions
      if (uiState.suggestions.isNotEmpty() && !uiState.isLoading) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
          Column {
            uiState.suggestions.forEach { suggestion ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { viewModel.executeSearch(suggestion) }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(
                  imageVector = Icons.Default.Search,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(10.dp))
                Text(text = suggestion, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
              }
            }
          }
        }
      }

      // Compact Results count + Sort dropdown pill + Media filter pill
      if (uiState.hasSearched) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
          ) {
            Text(
              text = "${FormatUtils.formatCompactCount(uiState.totalFound.toLong())} results",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Box {
              Surface(
                onClick = { showSortMenu = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .height(34.dp)
              ) {
                Row(
                  modifier = Modifier.padding(start = 10.dp, end = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(Icons.Default.Sort, contentDescription = null, modifier = Modifier.size(15.dp))
                  Text(
                    text = uiState.filter.sort.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                  )
                  Icon(Icons.Default.ArrowDropDown, contentDescription = "Change sort", modifier = Modifier.size(18.dp))
                }
              }
              DropdownMenu(
                expanded = showSortMenu,
                onDismissRequest = { showSortMenu = false }
              ) {
                SortOption.entries.forEach { sort ->
                  DropdownMenuItem(
                    text = { Text(sort.label) },
                    trailingIcon = if (uiState.filter.sort == sort) {
                      { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                    onClick = {
                      showSortMenu = false
                      viewModel.setSort(sort)
                    }
                  )
                }
              }
            }

            Surface(
              onClick = {
                viewModel.setSearchViewMode(if (isGrid) ViewMode.LIST else ViewMode.GRID)
              },
              shape = CircleShape,
              color = if (isGrid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor = if (isGrid) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(34.dp)
                .testTag("search_view_mode_toggle_btn")
            ) {
              AnimatedContent(
                targetState = isGrid,
                transitionSpec = {
                  (fadeIn() + scaleIn(initialScale = 0.85f, animationSpec = spring(stiffness = 500f))) togetherWith
                    (fadeOut() + scaleOut(targetScale = 0.85f))
                },
                label = "search_view_mode_toggle"
              ) { grid ->
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(
                    imageVector = if (grid) Icons.Default.GridView else Icons.Default.ViewAgenda,
                    contentDescription = if (grid) "Switch to List view" else "Switch to Grid view",
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = if (grid) "Grid" else "List",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                  )
                }
              }
            }
          }
        }
      }

      // Results / History / States
      when {
        uiState.isLoading -> LoadingStateView(
          message = "Searching Internet Archive…",
          viewMode = preferences.searchViewMode,
          gridColumns = preferences.gridColumns,
          cardCornerRadiusDp = preferences.cardCornerRadiusDp,
          itemSpacingDp = preferences.itemSpacingDp
        )
        uiState.errorMessage != null && uiState.results.isEmpty() -> ErrorStateView(
          message = uiState.errorMessage.orEmpty(),
          onRetry = { viewModel.executeSearch() }
        )
        !uiState.hasSearched -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (history.isNotEmpty()) {
              item {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Recent Searches", style = MaterialTheme.typography.titleMedium)
                  TextButton(onClick = { viewModel.clearHistory() }) {
                    Text("Clear History")
                  }
                }
              }
              items(
                items = history,
                key = { it.query },
                contentType = { "history_row" }
              ) { entry ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.executeSearch(entry.query) }
                    .padding(vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                  Spacer(Modifier.width(12.dp))
                  Text(
                    text = entry.query,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                  )
                  IconButton(onClick = { viewModel.deleteHistoryQuery(entry.query) }) {
                    Icon(
                      imageVector = Icons.Default.DeleteOutline,
                      contentDescription = "Remove search history item"
                    )
                  }
                }
              }
            } else {
              item {
                EmptyStateView(
                  icon = Icons.Default.Search,
                  title = "Search millions of public items",
                  subtitle = "Search by title, author, subject, or exact identifier, or tap Filters to narrow by year, language, format, and collection."
                )
              }
            }
          }
        }
        uiState.results.isEmpty() -> {
          EmptyStateView(
            icon = Icons.Default.Search,
            title = "No matching items",
            subtitle = "Try broader keywords or adjust your active filters.",
            actionLabel = "Adjust Filters",
            onAction = { showFiltersSheet = true },
            modifier = Modifier.padding(bottom = bottomContentPadding)
          )
        }
        isGrid -> {
          val gridState = rememberLazyGridState()
          LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(preferences.gridColumns),
            modifier = Modifier
              .fillMaxSize()
              .testTag("search_results_grid"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
            horizontalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp),
            verticalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
          ) {
            gridItems(
              items = uiState.results,
              key = { it.identifier },
              contentType = { "search_result_grid_card" }
            ) { item ->
              ArchiveItemCard(
                item = item,
                isFavorite = item.identifier in favoriteIds,
                viewMode = ViewMode.GRID,
                preferences = preferences,
                onClick = { onOpenItem(item.identifier) },
                onToggleFavorite = { onToggleFavorite(item) },
                onShare = { onShareItem(item) },
                onOpenOnWeb = { onOpenOnWeb(item) },
                modifier = Modifier.fillMaxWidth()
              )
            }
            if (uiState.canLoadMore || uiState.isLoadingMore) {
              item(span = { GridItemSpan(maxLineSpan) }, key = "search_load_more") {
                LoadMoreFooterButton(
                  isLoading = uiState.isLoadingMore,
                  loadedCount = uiState.results.size,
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
            modifier = Modifier
              .fillMaxSize()
              .testTag("search_results_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(preferences.itemSpacingDp.dp)
          ) {
            items(
              items = uiState.results,
              key = { it.identifier },
              contentType = { "search_result_card" }
            ) { item ->
              ArchiveItemCard(
                item = item,
                isFavorite = item.identifier in favoriteIds,
                viewMode = ViewMode.LIST,
                preferences = preferences,
                onClick = { onOpenItem(item.identifier) },
                onToggleFavorite = { onToggleFavorite(item) },
                onShare = { onShareItem(item) },
                onOpenOnWeb = { onOpenOnWeb(item) },
                modifier = Modifier.fillMaxWidth()
              )
            }
            if (uiState.canLoadMore || uiState.isLoadingMore) {
              item(key = "search_load_more") {
                LoadMoreFooterButton(
                  isLoading = uiState.isLoadingMore,
                  loadedCount = uiState.results.size,
                  totalCount = uiState.totalFound,
                  onClick = { viewModel.loadMore() }
                )
              }
            }
          }
        }
      }
    }

    if (showFiltersSheet) {
      ModalBottomSheet(onDismissRequest = { showFiltersSheet = false }) {
        SheetScrollContainer { sheetScrollModifier ->
        Column(
          modifier = sheetScrollModifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text("Advanced Search Filters", style = MaterialTheme.typography.titleLarge)

          Text("Media Type", style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(
              items = MediaTypeFilter.entries,
              key = { it.id },
              contentType = { "media_filter_chip" }
            ) { mt ->
              FilterChip(
                selected = uiState.filter.mediaType == mt,
                onClick = { viewModel.updateFilter({ it.copy(mediaType = mt) }) },
                label = { Text(mt.label) }
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = uiState.filter.yearFrom,
              onValueChange = { v -> viewModel.updateFilter({ it.copy(yearFrom = v.filter { ch -> ch.isDigit() }.take(4)) }) },
              label = { Text("Year From") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = uiState.filter.yearTo,
              onValueChange = { v -> viewModel.updateFilter({ it.copy(yearTo = v.filter { ch -> ch.isDigit() }.take(4)) }) },
              label = { Text("Year To") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }

          OutlinedTextField(
            value = uiState.filter.creator,
            onValueChange = { v -> viewModel.updateFilter({ it.copy(creator = v) }) },
            label = { Text("Creator / Author") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = uiState.filter.language,
              onValueChange = { v -> viewModel.updateFilter({ it.copy(language = v) }) },
              label = { Text("Language") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = uiState.filter.format,
              onValueChange = { v -> viewModel.updateFilter({ it.copy(format = v) }) },
              label = { Text("Format (EPUB, PDF, MP3)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }

          OutlinedTextField(
            value = uiState.filter.collection,
            onValueChange = { v -> viewModel.updateFilter({ it.copy(collection = v) }) },
            label = { Text("Collection ID (e.g. librivoxaudio)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Publicly Accessible Only", style = MaterialTheme.typography.titleSmall)
              Text(
                "Exclude borrow-restricted or dark items",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Switch(
              checked = uiState.filter.publicOnly,
              onCheckedChange = { checked -> viewModel.updateFilter({ it.copy(publicOnly = checked) }) }
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            OutlinedButton(
              onClick = { viewModel.clearFilters() },
              modifier = Modifier.weight(1f)
            ) { Text("Reset") }
            Button(
              onClick = {
                showFiltersSheet = false
                viewModel.executeSearch()
              },
              modifier = Modifier.weight(1f)
            ) { Text("Apply & Search") }
          }
          Spacer(Modifier.height(16.dp))
        }
        }
      }
    }
  }
}
