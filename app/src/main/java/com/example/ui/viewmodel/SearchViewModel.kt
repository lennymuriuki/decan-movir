package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Movie
import com.example.data.remote.MovieCatalogRepository
import com.example.data.remote.moviebox.MovieBoxSuggestion
import com.example.data.settings.AppSettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MovieSortOption(val label: String) {
  FEATURED("Featured"),
  NEWEST("Newest"),
  RUNTIME("Shortest"),
}

enum class SearchMediaTypeFilter(val label: String) {
  ALL("All Types"),
  MOVIES("Movies"),
  SERIES("Series"),
  ANIME("Anime"),
}

enum class SearchYearFilter(val label: String) {
  ALL("Any Year"),
  RECENT_2020S("2020s"),
  DECADE_2010S("2010s"),
  CLASSIC("Classic"),
}

data class SearchUiState(
  val query: String = "",
  val selectedGenre: String = "All",
  val sortOption: MovieSortOption = MovieSortOption.FEATURED,
  val mediaTypeFilter: SearchMediaTypeFilter = SearchMediaTypeFilter.ALL,
  val yearFilter: SearchYearFilter = SearchYearFilter.ALL,
  val minRating: Float = 0f,
  val isLoading: Boolean = false,
  val results: List<Movie> = emptyList(),
  val suggestions: List<MovieBoxSuggestion> = emptyList(),
  val recentSearches: List<String> = emptyList(),
  val trendingKeywords: List<String> =
    listOf("Avatar", "Breaking Bad", "Anime", "Oppenheimer", "Sci-Fi", "Action"),
  val isOfflineFallback: Boolean = false,
)

class SearchViewModel(
  private val catalogRepository: MovieCatalogRepository,
  private val settingsRepository: AppSettingsRepository? = null,
) : ViewModel() {

  private val _uiState =
    MutableStateFlow(
      SearchUiState(
        recentSearches = settingsRepository?.settings?.value?.recentSearches.orEmpty(),
      )
    )
  val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null
  private var scanJob: Job? = null

  init {
    settingsRepository?.let { repo ->
      viewModelScope.launch {
        repo.settings.collect { appSettings ->
          _uiState.update { it.copy(recentSearches = appSettings.recentSearches) }
        }
      }
    }
    viewModelScope.launch {
      val trendingDeferred = async { catalogRepository.getTrendingKeywords() }
      executeSearch("")
      val trending = trendingDeferred.await()
      if (trending.isNotEmpty()) {
        _uiState.update { it.copy(trendingKeywords = trending) }
      }
    }
  }

  fun onQueryChange(newQuery: String) {
    val prevQuery = _uiState.value.query
    _uiState.update {
      it.copy(
        query = newQuery,
        selectedGenre = "All",
        suggestions = if (newQuery.trim().length < 2) emptyList() else it.suggestions,
      )
    }
    if (newQuery == prevQuery && _uiState.value.results.isNotEmpty()) return
    searchJob?.cancel()
    if (newQuery.trim().length >= 2) {
      val instantHits = catalogRepository.searchInstantLocal(newQuery)
      if (instantHits.isNotEmpty()) {
        _uiState.update { it.copy(results = instantHits, isOfflineFallback = false) }
      }
    }
    searchJob =
      viewModelScope.launch {
        delay(180L)
        executeSearch(newQuery)
      }
  }

  fun submitSearch() {
    val currentQuery = _uiState.value.query
    searchJob?.cancel()
    _uiState.update { it.copy(selectedGenre = "All") }
    if (currentQuery.trim().length >= 2) {
      settingsRepository?.addRecentSearch(currentQuery)
    }
    searchJob = viewModelScope.launch { executeSearch(currentQuery) }
  }

  fun submitKeyword(keyword: String) {
    searchJob?.cancel()
    _uiState.update {
      it.copy(
        query = keyword,
        selectedGenre = "All",
      )
    }
    if (keyword.trim().length >= 2) {
      settingsRepository?.addRecentSearch(keyword)
    }
    searchJob = viewModelScope.launch { executeSearch(keyword) }
  }

  fun removeRecentSearch(query: String) {
    settingsRepository?.removeRecentSearch(query)
  }

  fun clearRecentSearches() {
    settingsRepository?.clearRecentSearches()
  }

  fun selectGenre(genre: String) {
    _uiState.update { it.copy(selectedGenre = genre) }
  }

  fun selectSortOption(option: MovieSortOption) {
    _uiState.update { it.copy(sortOption = option) }
  }

  fun selectMediaTypeFilter(filter: SearchMediaTypeFilter) {
    _uiState.update { it.copy(mediaTypeFilter = filter) }
  }

  fun selectYearFilter(filter: SearchYearFilter) {
    _uiState.update { it.copy(yearFilter = filter) }
  }

  fun selectMinRating(minRating: Float) {
    _uiState.update { it.copy(minRating = minRating) }
  }

  fun resetAllFilters() {
    _uiState.update {
      it.copy(
        selectedGenre = "All",
        sortOption = MovieSortOption.FEATURED,
        mediaTypeFilter = SearchMediaTypeFilter.ALL,
        yearFilter = SearchYearFilter.ALL,
        minRating = 0f,
      )
    }
  }

  private suspend fun executeSearch(query: String) {
    val trimmed = query.trim()
    val instant = if (trimmed.length >= 2) catalogRepository.searchInstantLocal(trimmed) else emptyList()
    _uiState.update { state ->
      state.copy(
        isLoading = true,
        results = if (instant.isNotEmpty() && state.results.isEmpty()) instant else state.results,
      )
    }
    val (movies, suggestions, offline) = catalogRepository.searchCatalogWithSuggestions(query)
    _uiState.update { state ->
      val finalMovies =
        if (movies.isNotEmpty()) movies
        else if (trimmed.isBlank()) state.results
        else emptyList()
      state.copy(
        isLoading = false,
        results = finalMovies,
        suggestions = if (trimmed.length >= 2) suggestions else emptyList(),
        isOfflineFallback = offline,
      )
    }
    val snapshot = _uiState.value.results
    val unresolved = snapshot.filter { it.subjectId.isBlank() }
    if (unresolved.isNotEmpty()) {
      scanJob?.cancel()
      scanJob =
        viewModelScope.launch {
          val resolved = catalogRepository.scanPlayableAvailability(unresolved, limit = 18)
          if (resolved.isNotEmpty()) {
            _uiState.update { st ->
              st.copy(results = st.results.map { item -> resolved[item.id] ?: item })
            }
          }
        }
    }
  }
}
