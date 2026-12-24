package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Movie
import com.example.data.model.SavedMovieEntry
import com.example.data.remote.moviebox.MovieBoxSuggestion
import com.example.ui.components.CinemaCompactGridSkeleton
import com.example.ui.components.MoviePosterCard
import com.example.ui.viewmodel.MovieSortOption
import com.example.ui.viewmodel.SearchMediaTypeFilter
import com.example.ui.viewmodel.SearchUiState
import com.example.ui.viewmodel.SearchYearFilter

@Composable
fun SearchScreen(
  uiState: SearchUiState,
  savedLibraryMap: Map<String, SavedMovieEntry>,
  onQueryChange: (String) -> Unit,
  onSubmitSearch: () -> Unit,
  onSelectSuggestion: (MovieBoxSuggestion) -> Unit,
  onSelectGenre: (String) -> Unit,
  onSelectSort: (MovieSortOption) -> Unit,
  onOpenMovie: (Movie) -> Unit,
  onToggleWatchlist: (Movie) -> Unit,
  modifier: Modifier = Modifier,
  onSubmitKeyword: (String) -> Unit = {
    onQueryChange(it)
    onSubmitSearch()
  },
  onSelectMediaType: (SearchMediaTypeFilter) -> Unit = {},
  onSelectYearFilter: (SearchYearFilter) -> Unit = {},
  onSelectMinRating: (Float) -> Unit = {},
  onRemoveRecentSearch: (String) -> Unit = {},
  onClearRecentSearches: () -> Unit = {},
  onResetAllFilters: () -> Unit = {},
  gridState: LazyGridState = rememberLazyGridState(),
  likedMovieIds: Set<String> = emptySet(),
  onToggleLike: ((Movie) -> Unit)? = null,
  onReportIssue: ((Movie) -> Unit)? = null,
) {
  val keyboardController = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current

  fun triggerSearch() {
    keyboardController?.hide()
    focusManager.clearFocus()
    onSubmitSearch()
  }

  val genres =
    remember(uiState.results) {
      listOf("All") +
        uiState.results.map { it.genre }.filter { it.isNotBlank() }.distinct().sorted().take(8)
    }

  val displayedMovies =
    remember(
      uiState.results,
      uiState.selectedGenre,
      uiState.sortOption,
      uiState.mediaTypeFilter,
      uiState.yearFilter,
      uiState.minRating,
    ) {
      val filtered =
        uiState.results.filter { movie ->
          val genreOk =
            uiState.selectedGenre == "All" ||
              movie.genre.contains(uiState.selectedGenre, ignoreCase = true)
          val mediaOk =
            when (uiState.mediaTypeFilter) {
              SearchMediaTypeFilter.ALL -> true
              SearchMediaTypeFilter.MOVIES ->
                !movie.mediaType.equals("Series", ignoreCase = true) &&
                  !movie.mediaType.equals("Anime", ignoreCase = true)
              SearchMediaTypeFilter.SERIES -> movie.mediaType.equals("Series", ignoreCase = true)
              SearchMediaTypeFilter.ANIME ->
                movie.mediaType.equals("Anime", ignoreCase = true) ||
                  movie.genre.contains("Anime", ignoreCase = true)
            }
          val yearInt = movie.releaseYear.take(4).toIntOrNull()
          val yearOk =
            when (uiState.yearFilter) {
              SearchYearFilter.ALL -> true
              SearchYearFilter.RECENT_2020S -> yearInt != null && yearInt >= 2020
              SearchYearFilter.DECADE_2010S -> yearInt != null && yearInt in 2010..2019
              SearchYearFilter.CLASSIC -> yearInt != null && yearInt < 2010
            }
          val ratingVal = movie.imdbRating?.toFloatOrNull() ?: 0f
          val ratingOk = uiState.minRating <= 0f || ratingVal >= uiState.minRating
          genreOk && mediaOk && yearOk && ratingOk
        }

      when (uiState.sortOption) {
        MovieSortOption.FEATURED -> filtered
        MovieSortOption.NEWEST -> filtered.sortedByDescending { it.releaseYear }
        MovieSortOption.RUNTIME ->
          filtered.sortedBy { if (it.runtimeMinutes > 0) it.runtimeMinutes else Int.MAX_VALUE }
      }
    }

  val hasAnyFilterActive =
    uiState.query.isNotBlank() ||
      uiState.selectedGenre != "All" ||
      uiState.mediaTypeFilter != SearchMediaTypeFilter.ALL ||
      uiState.yearFilter != SearchYearFilter.ALL ||
      uiState.minRating > 0f

  Column(modifier = modifier.fillMaxSize().padding(top = 10.dp)) {
    Column(
      modifier = Modifier.padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Explore Catalog",
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onBackground,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = uiState.query,
          onValueChange = onQueryChange,
          placeholder = { Text(stringResource(R.string.search_placeholder)) },
          leadingIcon = {
            IconButton(
              onClick = { triggerSearch() },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("search_leading_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          },
          trailingIcon = {
            if (uiState.query.isNotEmpty()) {
              IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("search_clear_button"),
              ) {
                Icon(imageVector = Icons.Filled.Close, contentDescription = "Clear search")
              }
            }
          },
          singleLine = true,
          shape = MaterialTheme.shapes.large,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
              unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
          modifier = Modifier.weight(1f).testTag("movie_search_input"),
        )

        FilledIconButton(
          onClick = { triggerSearch() },
          colors =
            IconButtonDefaults.filledIconButtonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier.size(54.dp).minimumInteractiveComponentSize().testTag("search_submit_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = "Search catalog",
          )
        }
      }

      if (uiState.suggestions.isNotEmpty() && uiState.query.isNotBlank()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(uiState.suggestions, key = { "${it.subjectId}_${it.title}" }) { sug ->
            AssistChip(
              onClick = { onSelectSuggestion(sug) },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Filled.AutoAwesome,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
              },
              label = { Text(sug.title, style = MaterialTheme.typography.labelMedium) },
              modifier = Modifier.testTag("search_suggestion_${sug.subjectId}"),
            )
          }
        }
      } else if (uiState.query.isBlank()) {
        if (uiState.recentSearches.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Recent Searches",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
              onClick = onClearRecentSearches,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_recent_searches_button"),
            ) {
              Text("Clear", style = MaterialTheme.typography.labelMedium)
            }
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uiState.recentSearches, key = { "recent_$it" }) { recentQuery ->
              AssistChip(
                onClick = {
                  keyboardController?.hide()
                  focusManager.clearFocus()
                  onSubmitKeyword(recentQuery)
                },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                trailingIcon = {
                  IconButton(
                    onClick = { onRemoveRecentSearch(recentQuery) },
                    modifier = Modifier.size(20.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Close,
                      contentDescription = "Remove recent search",
                      modifier = Modifier.size(14.dp),
                    )
                  }
                },
                label = { Text(recentQuery, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("recent_search_chip_$recentQuery"),
              )
            }
          }
        }
        if (uiState.trendingKeywords.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uiState.trendingKeywords, key = { it }) { keyword ->
              AssistChip(
                onClick = {
                  keyboardController?.hide()
                  focusManager.clearFocus()
                  onSubmitKeyword(keyword)
                },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Filled.TrendingUp,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                label = { Text(keyword, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("trending_keyword_$keyword"),
              )
            }
          }
        }
      }

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(MovieSortOption.entries, key = { it.name }) { option ->
          FilterChip(
            selected = uiState.sortOption == option,
            onClick = { onSelectSort(option) },
            label = { Text(option.label, style = MaterialTheme.typography.labelMedium) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
              ),
          )
        }
      }

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SearchMediaTypeFilter.entries, key = { it.name }) { mediaType ->
          FilterChip(
            selected = uiState.mediaTypeFilter == mediaType,
            onClick = { onSelectMediaType(mediaType) },
            label = { Text(mediaType.label, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.testTag("search_media_filter_${mediaType.name}"),
          )
        }
        items(SearchYearFilter.entries.filter { it != SearchYearFilter.ALL }, key = { it.name }) { yr ->
          FilterChip(
            selected = uiState.yearFilter == yr,
            onClick = {
              onSelectYearFilter(if (uiState.yearFilter == yr) SearchYearFilter.ALL else yr)
            },
            label = { Text(yr.label, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.testTag("search_year_filter_${yr.name}"),
          )
        }
        items(listOf(7.0f to "7.0+", 8.0f to "8.0+"), key = { it.second }) { (threshold, label) ->
          FilterChip(
            selected = uiState.minRating == threshold,
            onClick = {
              onSelectMinRating(if (uiState.minRating == threshold) 0f else threshold)
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
              )
            },
            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.testTag("search_rating_filter_$label"),
          )
        }
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(genres, key = { it }) { genre ->
        FilterChip(
          selected = genre == uiState.selectedGenre,
          onClick = { onSelectGenre(genre) },
          label = { Text(genre, style = MaterialTheme.typography.labelMedium) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primary,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            ),
        )
      }
    }

    if (uiState.isLoading) {
      LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
      )
    }

    when {
      uiState.isLoading && displayedMovies.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
          CinemaCompactGridSkeleton(columns = 3, rows = 3)
        }
      }
      displayedMovies.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(32.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.MovieFilter,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(48.dp),
            )
            Text(
              text = "No matching films found",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Try another title or tap Search again to query live releases.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(
                onClick = { triggerSearch() },
                modifier = Modifier.height(48.dp),
              ) { Text("Search Again") }
              if (hasAnyFilterActive) {
                OutlinedButton(
                  onClick = {
                    onResetAllFilters()
                    onQueryChange("")
                  },
                  modifier = Modifier.height(48.dp).testTag("search_reset_filters_button"),
                ) { Text("Reset") }
              }
            }
          }
        }
      }
      else -> {
        LazyVerticalGrid(
          state = gridState,
          columns = GridCells.Adaptive(minSize = 108.dp),
          contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
          modifier = Modifier.fillMaxSize().testTag("search_results_grid"),
        ) {
          items(displayedMovies, key = { it.id }) { movie ->
            MoviePosterCard(
              movie = movie,
              savedEntry = savedLibraryMap[movie.id],
              onClick = { onOpenMovie(movie) },
              onToggleWatchlist = { onToggleWatchlist(movie) },
              isLiked = likedMovieIds.contains(movie.id),
              onToggleLike = onToggleLike?.let { cb -> { cb(movie) } },
              onReportIssue = onReportIssue?.let { cb -> { cb(movie) } },
              compact = true,
            )
          }
        }
      }
    }
  }
}
