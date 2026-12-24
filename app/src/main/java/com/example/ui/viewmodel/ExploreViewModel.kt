package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppResult
import com.example.domain.model.ArchiveItem
import com.example.domain.model.MediaTypeFilter
import com.example.repository.ArchiveRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreCategorySpec(
  val id: String,
  val groupTitle: String,
  val title: String,
  val subtitle: String,
  val luceneQuery: String,
  val sort: String = "downloads desc",
  val collectionIdentifier: String? = null
)

data class ExploreUiState(
  val activeCategory: ExploreCategorySpec? = null,
  val mediaTypeFilter: MediaTypeFilter = MediaTypeFilter.ALL,
  val items: List<ArchiveItem> = emptyList(),
  val totalFound: Int = 0,
  val currentPage: Int = 1,
  val isLoading: Boolean = false,
  val isLoadingMore: Boolean = false,
  val errorMessage: String? = null,
  val canLoadMore: Boolean = false
)

class ExploreViewModel(
  private val archiveRepository: ArchiveRepository
) : ViewModel() {

  private val _uiState = MutableStateFlow(ExploreUiState())
  val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

  val categoryGroups: Map<String, List<ExploreCategorySpec>> = listOf(
    // Books & Texts
    ExploreCategorySpec("books", "Books & Texts", "Books", "Public domain & open-access books", "mediatype:texts AND (format:EPUB OR format:\"Text PDF\") AND -access-restricted-item:true"),
    ExploreCategorySpec("ebooks", "Books & Texts", "Ebooks", "EPUB & digital editions", "mediatype:texts AND format:EPUB AND -access-restricted-item:true"),
    ExploreCategorySpec("magazines", "Books & Texts", "Magazines", "Periodicals & vintage magazines", "mediatype:texts AND (collection:magazine_rack OR subject:magazines) AND -access-restricted-item:true"),
    ExploreCategorySpec("newspapers", "Books & Texts", "Newspapers", "Historical newspapers & press", "mediatype:texts AND (subject:newspapers OR collection:newspapers) AND -access-restricted-item:true"),
    ExploreCategorySpec("historical_docs", "Books & Texts", "Historical Documents", "Archival manuscripts & records", "mediatype:texts AND subject:\"history\" AND -access-restricted-item:true"),
    ExploreCategorySpec("research_papers", "Books & Texts", "Research Papers", "Academic journals & papers", "mediatype:texts AND (subject:research OR subject:science) AND -access-restricted-item:true"),
    ExploreCategorySpec("manuals", "Books & Texts", "Manuals", "Technical guides & handbooks", "mediatype:texts AND (subject:manuals OR collection:manuals) AND -access-restricted-item:true"),

    // Audio
    ExploreCategorySpec("music", "Audio", "Music", "Live concerts & open music", "mediatype:audio AND (collection:etree OR subject:music) AND -access-restricted-item:true"),
    ExploreCategorySpec("podcasts", "Audio", "Podcasts", "Talk shows & independent podcasts", "mediatype:audio AND (subject:podcast OR collection:podcasts) AND -access-restricted-item:true"),
    ExploreCategorySpec("audiobooks", "Audio", "Audiobooks", "LibriVox & narrated literature", "mediatype:audio AND (collection:librivoxaudio OR subject:audiobooks) AND -access-restricted-item:true"),
    ExploreCategorySpec("radio", "Audio", "Radio Programs", "Old Time Radio & broadcasts", "mediatype:audio AND (collection:oldtimeradio OR subject:radio) AND -access-restricted-item:true"),
    ExploreCategorySpec("spoken_word", "Audio", "Spoken Word", "Lectures, poetry & speeches", "mediatype:audio AND (collection:audio_bookspoetry OR subject:speech) AND -access-restricted-item:true"),
    ExploreCategorySpec("sound_recordings", "Audio", "Sound Recordings", "78rpm discs & field audio", "mediatype:audio AND (collection:georgeblood OR subject:sound) AND -access-restricted-item:true"),

    // Video
    ExploreCategorySpec("movies", "Video", "Movies", "Feature films & classic cinema", "mediatype:movies AND (collection:feature_films OR subject:\"feature films\") AND -access-restricted-item:true"),
    ExploreCategorySpec("documentaries", "Video", "Documentaries", "Non-fiction & archival docs", "mediatype:movies AND subject:documentary AND -access-restricted-item:true"),
    ExploreCategorySpec("animation", "Video", "Animation", "Classic cartoons & shorts", "mediatype:movies AND (collection:animationandcartoons OR subject:animation) AND -access-restricted-item:true"),
    ExploreCategorySpec("educational_videos", "Video", "Educational Videos", "Lectures & instructional films", "mediatype:movies AND (subject:education OR collection:academic_films) AND -access-restricted-item:true"),
    ExploreCategorySpec("historical_footage", "Video", "Historical Footage", "Prelinger & archival newsreels", "mediatype:movies AND (collection:prelinger OR subject:newsreel) AND -access-restricted-item:true"),
    ExploreCategorySpec("tv_recordings", "Video", "TV Recordings", "Broadcast television archives", "mediatype:movies AND (subject:television OR collection:classic_tv) AND -access-restricted-item:true"),

    // Software
    ExploreCategorySpec("computer_software", "Software", "Computer Software", "Open & archival software", "mediatype:software AND -access-restricted-item:true"),
    ExploreCategorySpec("classic_games", "Software", "Classic Games", "Playable & archival classics", "mediatype:software AND (collection:internetarcade OR subject:games) AND -access-restricted-item:true"),
    ExploreCategorySpec("dos_software", "Software", "DOS Software", "MS-DOS games & utilities", "mediatype:software AND collection:softwarelibrary_msdos AND -access-restricted-item:true"),
    ExploreCategorySpec("vintage_apps", "Software", "Vintage Applications", "Classic Mac, Windows & Amiga", "mediatype:software AND (collection:softwarelibrary_mac OR collection:softwarelibrary_win3) AND -access-restricted-item:true"),
    ExploreCategorySpec("emulators", "Software", "Emulators", "Console & system preservation", "mediatype:software AND subject:emulator AND -access-restricted-item:true"),
    ExploreCategorySpec("software_manuals", "Software", "Software Manuals", "Computing docs & guides", "mediatype:texts AND (subject:computing OR collection:computer-magazines) AND -access-restricted-item:true"),

    // Images
    ExploreCategorySpec("historical_photos", "Images", "Historical Photography", "Archival photos & plates", "mediatype:image AND subject:photography AND -access-restricted-item:true"),
    ExploreCategorySpec("artwork", "Images", "Artwork", "Museum collections & paintings", "mediatype:image AND (collection:metropolitanmuseumofart-gallery OR subject:art) AND -access-restricted-item:true"),
    ExploreCategorySpec("illustrations", "Images", "Illustrations", "Book plates & engravings", "mediatype:image AND subject:illustration AND -access-restricted-item:true"),
    ExploreCategorySpec("posters", "Images", "Posters", "Vintage prints & posters", "mediatype:image AND subject:posters AND -access-restricted-item:true"),
    ExploreCategorySpec("maps", "Images", "Maps", "Cartography & historical atlases", "mediatype:image AND subject:maps AND -access-restricted-item:true"),
    ExploreCategorySpec("scientific_images", "Images", "Scientific Images", "NASA, botany & specimens", "mediatype:image AND (collection:nasa OR subject:science) AND -access-restricted-item:true"),

    // Other
    ExploreCategorySpec("web_archives", "Other", "Web Archives", "Archived web collections", "mediatype:web AND -access-restricted-item:true"),
    ExploreCategorySpec("collections", "Other", "Collections", "Curated Archive collections", "mediatype:collection AND -access-restricted-item:true"),
    ExploreCategorySpec("community_media", "Other", "Community Media", "Community-contributed items", "(collection:opensource OR collection:opensource_audio OR collection:opensource_movies) AND -access-restricted-item:true")
  ).groupBy { it.groupTitle }

  private fun effectiveQuery(spec: ExploreCategorySpec, filter: MediaTypeFilter): String {
    val mt = filter.apiMediaType ?: return spec.luceneQuery
    return if (spec.collectionIdentifier != null) {
      "collection:(${spec.collectionIdentifier}) AND mediatype:$mt AND -access-restricted-item:true"
    } else {
      spec.luceneQuery
    }
  }

  fun openCategory(spec: ExploreCategorySpec, filter: MediaTypeFilter = MediaTypeFilter.ALL) {
    _uiState.value = ExploreUiState(
      activeCategory = spec,
      mediaTypeFilter = filter,
      isLoading = true,
      currentPage = 1
    )
    viewModelScope.launch {
      val query = effectiveQuery(spec, filter)
      when (val res = archiveRepository.fetchRawQuery(query, sort = spec.sort, rows = 24, page = 1)) {
        is AppResult.Success -> _uiState.update {
          it.copy(
            items = res.data.items,
            totalFound = res.data.numFound,
            isLoading = false,
            canLoadMore = res.data.items.size < res.data.numFound
          )
        }
        is AppResult.Error -> _uiState.update {
          it.copy(isLoading = false, errorMessage = res.message)
        }
        is AppResult.Loading -> Unit
      }
    }
  }

  fun openCollection(identifier: String, title: String) {
    openCategory(
      ExploreCategorySpec(
        id = "collection_$identifier",
        groupTitle = "Collection",
        title = title,
        subtitle = "collection:$identifier",
        luceneQuery = "collection:($identifier) AND -access-restricted-item:true",
        sort = "downloads desc",
        collectionIdentifier = identifier
      ),
      filter = MediaTypeFilter.ALL
    )
  }

  fun setMediaTypeFilter(filter: MediaTypeFilter) {
    val spec = _uiState.value.activeCategory ?: return
    if (_uiState.value.mediaTypeFilter == filter) return
    openCategory(spec, filter)
  }

  fun openCustomQuery(title: String, subtitle: String, luceneQuery: String) {
    openCategory(
      ExploreCategorySpec(
        id = "custom_${title.hashCode()}",
        groupTitle = "Browse",
        title = title,
        subtitle = subtitle,
        luceneQuery = luceneQuery
      )
    )
  }

  fun loadMore() {
    val state = _uiState.value
    val spec = state.activeCategory ?: return
    if (state.isLoading || state.isLoadingMore || !state.canLoadMore) return
    val nextPage = state.currentPage + 1
    _uiState.update { it.copy(isLoadingMore = true) }
    viewModelScope.launch {
      val query = effectiveQuery(spec, state.mediaTypeFilter)
      when (val res = archiveRepository.fetchRawQuery(query, sort = spec.sort, rows = 24, page = nextPage)) {
        is AppResult.Success -> {
          val combined = (state.items + res.data.items).distinctBy { it.identifier }
          _uiState.update {
            it.copy(
              items = combined,
              currentPage = nextPage,
              isLoadingMore = false,
              canLoadMore = res.data.items.isNotEmpty() && combined.size < res.data.numFound
            )
          }
        }
        is AppResult.Error -> _uiState.update {
          it.copy(isLoadingMore = false, errorMessage = res.message)
        }
        is AppResult.Loading -> Unit
      }
    }
  }

  fun closeCategory() {
    _uiState.value = ExploreUiState()
  }
}
