package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LocalMovies
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.R
import com.example.data.model.Movie
import com.example.data.model.SavedMovieEntry
import com.example.data.remote.AnimeSortMode
import com.example.data.remote.CategorySortMode
import com.example.data.settings.ContinueWatchingEntry
import com.example.ui.components.CinemaCompactGridSkeleton
import com.example.ui.components.CinemaDiscoverLoadingView
import com.example.ui.components.HeroSpotlightCard
import com.example.ui.components.MoviePosterCard
import com.example.ui.components.MoviePosterImage
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralRose
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.VioletIndigo
import com.example.ui.viewmodel.DiscoverUiState
import com.example.ui.viewmodel.MediaFilter
import com.example.util.UrlValidator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
  uiState: DiscoverUiState,
  savedLibraryMap: Map<String, SavedMovieEntry>,
  continueWatching: List<ContinueWatchingEntry>,
  unreadNotifications: Int,
  reducedMotion: Boolean = false,
  listState: LazyListState = rememberLazyListState(),
  onRefresh: () -> Unit,
  onSelectMediaFilter: (MediaFilter) -> Unit,
  onSelectGenre: (String) -> Unit,
  onSelectCategorySort: (CategorySortMode) -> Unit = {},
  onSelectAnimeGenre: (String) -> Unit = {},
  onSelectAnimeSort: (AnimeSortMode) -> Unit = {},
  onOpenMovie: (Movie) -> Unit,
  onPlayMovie: (Movie) -> Unit,
  onResumeWatching: (ContinueWatchingEntry) -> Unit,
  onMarkContinueWatchingWatched: (ContinueWatchingEntry) -> Unit = {},
  onRemoveContinueWatching: (String) -> Unit,
  onToggleWatchlist: (Movie) -> Unit,
  onLoadMore: () -> Unit,
  onOpenDownloads: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
  onOpenSearch: () -> Unit = {},
  likedMovieIds: Set<String> = emptySet(),
  onToggleLike: ((Movie) -> Unit)? = null,
  onReportIssue: ((Movie) -> Unit)? = null,
) {
  val context = LocalContext.current
  if (uiState.isLoading && uiState.allMovies.isEmpty()) {
    CinemaDiscoverLoadingView(modifier = modifier)
    return
  }

  val isAnimeMode = uiState.selectedMediaFilter == MediaFilter.ANIME
  val isRankingsMode = uiState.selectedMediaFilter == MediaFilter.RANKINGS

  val mediaFiltered =
    when (uiState.selectedMediaFilter) {
      MediaFilter.ALL -> uiState.allMovies
      MediaFilter.MOVIES ->
        uiState.allMovies.filter {
          !it.mediaType.equals("Series", ignoreCase = true) &&
            !it.mediaType.equals("Anime", ignoreCase = true)
        }
      MediaFilter.SERIES ->
        uiState.allMovies.filter { it.mediaType.equals("Series", ignoreCase = true) }
      MediaFilter.ANIME -> {
        val base = (uiState.animeFeed.ifEmpty { uiState.anime }).filter(::isGenuineAnimeEntry)
        val localExtras = uiState.allMovies.filter(::isGenuineAnimeEntry)
        val combinedAnime = (base + localExtras).distinctBy { it.id }
        if (uiState.selectedAnimeGenre == "All") {
          combinedAnime
        } else {
          combinedAnime.filter { it.genre.contains(uiState.selectedAnimeGenre, ignoreCase = true) }
        }
      }
      MediaFilter.RANKINGS -> {
        val baseRankings = (uiState.rankings + uiState.allMovies).distinctBy { it.id }
        if (uiState.selectedGenre == "All") {
          (uiState.rankings.ifEmpty { baseRankings.take(25) }).distinctBy { it.id }
        } else {
          val matchingLocal =
            baseRankings.filter { matchesCategory(it, uiState.selectedGenre) }
          (uiState.genreFeedMovies + matchingLocal).distinctBy { it.id }
        }
      }
    }

  val isGridMode =
    !isRankingsMode &&
      (uiState.selectedGenre != "All" || uiState.selectedMediaFilter != MediaFilter.ALL)

  val rawFiltered =
    if (isAnimeMode || isRankingsMode) {
      mediaFiltered
    } else if (uiState.selectedGenre == "All") {
      mediaFiltered
    } else {
      val localCategory = mediaFiltered.filter { matchesCategory(it, uiState.selectedGenre) }
      (uiState.genreFeedMovies + localCategory).distinctBy { it.id }
    }

  val filteredMovies =
    if (isAnimeMode) {
      applyAnimeUiSort(rawFiltered, uiState.selectedAnimeSort)
    } else {
      applyUiSort(rawFiltered, uiState.selectedCategorySort)
    }

  val showCategorySortRow =
    !isAnimeMode &&
      (uiState.selectedGenre != "All" || uiState.selectedMediaFilter != MediaFilter.ALL)

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val gridColumns =
      when {
        maxWidth >= 840.dp -> 5
        maxWidth >= 600.dp -> 4
        else -> 3
      }

    PullToRefreshBox(
      isRefreshing = uiState.isRefreshing,
      onRefresh = onRefresh,
      modifier = Modifier.fillMaxSize(),
    ) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("discover_list"),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Branded top search bar + utility actions (inspired by reference screenshot)
        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.2.dp, CobaltBlue.copy(alpha = 0.65f)),
              modifier = Modifier.size(38.dp).testTag("discover_brand_logo"),
            ) {
              Image(
                painter = painterResource(id = R.drawable.img_decan_launcher),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            }

            Surface(
              onClick = onOpenSearch,
              color = MaterialTheme.colorScheme.surfaceContainer,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, CobaltBlue.copy(alpha = 0.28f)),
              modifier =
                Modifier.weight(1f)
                  .height(40.dp)
                  .testTag("discover_search_button"),
            ) {
              Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Search,
                  contentDescription = "Search catalog",
                  tint = CobaltBlue,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = stringResource(R.string.search_placeholder),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Text(
                  text = "Search",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = MintEmerald,
                )
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Surface(
                onClick = onOpenNotifications,
                color = AmberGold.copy(alpha = 0.14f),
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(0.8.dp, AmberGold.copy(alpha = 0.35f)),
                modifier =
                  Modifier.size(36.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("discover_notifications_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  BadgedBox(
                    badge = {
                      if (unreadNotifications > 0) {
                        Badge(containerColor = CoralRose, contentColor = Color.White) {
                          Text(unreadNotifications.coerceAtMost(9).toString())
                        }
                      }
                    }
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Notifications,
                      contentDescription = "Notifications",
                      tint = AmberGold,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
              Surface(
                onClick = onOpenDownloads,
                color = CobaltBlue.copy(alpha = 0.14f),
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(0.8.dp, CobaltBlue.copy(alpha = 0.35f)),
                modifier =
                  Modifier.size(36.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("discover_downloads_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Open Downloads",
                    tint = CobaltBlue,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Surface(
                onClick = onRefresh,
                color = MintEmerald.copy(alpha = 0.14f),
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(0.8.dp, MintEmerald.copy(alpha = 0.35f)),
                modifier =
                  Modifier.size(36.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("discover_refresh_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Refresh catalog",
                    tint = MintEmerald,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Surface(
                onClick = onOpenSettings,
                color = VioletIndigo.copy(alpha = 0.14f),
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(0.8.dp, VioletIndigo.copy(alpha = 0.35f)),
                modifier =
                  Modifier.size(36.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("discover_settings_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Account and Settings",
                    tint = VioletIndigo,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        // Sharp multi-color underlined navigation tabs
        item {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            items(MediaFilter.entries, key = { it.name }) { filter ->
              val isSelected = uiState.selectedMediaFilter == filter
              val displayLabel = if (filter == MediaFilter.ALL) "Trending" else filter.label
              val filterAccent =
                when (filter) {
                  MediaFilter.ALL -> MintEmerald
                  MediaFilter.MOVIES -> CobaltBlue
                  MediaFilter.SERIES -> AmberGold
                  MediaFilter.ANIME -> CoralRose
                  MediaFilter.RANKINGS -> VioletIndigo
                }
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                  Modifier.clip(RoundedCornerShape(8.dp))
                    .then(
                      if (isSelected) Modifier.background(filterAccent.copy(alpha = 0.12f))
                      else Modifier
                    )
                    .clickable { onSelectMediaFilter(filter) }
                    .padding(vertical = 6.dp, horizontal = 8.dp)
                    .testTag("media_filter_${filter.name}"),
              ) {
                Text(
                  text = displayLabel,
                  style =
                    if (isSelected) {
                      MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    } else {
                      MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium)
                    },
                  color =
                    if (isSelected) filterAccent
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                  modifier =
                    Modifier.width(26.dp)
                      .height(3.dp)
                      .clip(RoundedCornerShape(2.dp))
                      .background(if (isSelected) filterAccent else Color.Transparent)
                )
              }
            }
          }
        }

        // Festive Merry Christmas & Happy New Year Banner Card
        if (!isGridMode && !isRankingsMode) {
          item {
            Card(
              shape = MaterialTheme.shapes.large,
              border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.55f)),
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 16.dp)
                  .testTag("discover_festive_banner"),
            ) {
              Box(modifier = Modifier.fillMaxWidth().height(104.dp)) {
                Image(
                  painter = painterResource(id = R.drawable.img_xmas_festive_banner),
                  contentDescription = "Merry Christmas and Happy New Year banner",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
                Box(
                  modifier =
                    Modifier.fillMaxSize()
                      .background(
                        Brush.horizontalGradient(
                          colors =
                            listOf(
                              Color(0xE6080D16),
                              Color(0xB3080D16),
                              Color(0x55080D16),
                            )
                        )
                      )
                )
                Row(
                  modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                  ) {
                    Text(
                      text = "Merry Christmas & Happy New Year",
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                      color = Color(0xFFFDE68A),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val cacheStatusSuffix =
                      remember(uiState.cacheTimestampMs, uiState.isBackgroundRefreshing) {
                        when {
                          uiState.isBackgroundRefreshing -> " • Refreshing…"
                          uiState.cacheTimestampMs != null -> {
                            val timeText =
                              SimpleDateFormat("HH:mm", Locale.US).format(Date(uiState.cacheTimestampMs))
                            " • Updated $timeText"
                          }
                          else -> ""
                        }
                      }
                    Text(
                      text = "${uiState.allMovies.size} festive & trending titles$cacheStatusSuffix",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFFE5E7EB),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }

                  Surface(
                    onClick = {
                      UrlValidator.openExternalUrl(
                        context,
                        "https://chat.whatsapp.com/GEIVBf7Mx21EBqZn2FOaHF",
                      )
                    },
                    color = Color(0xFF16A34A).copy(alpha = 0.24f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color(0xFF25D366).copy(alpha = 0.7f)),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("discover_whatsapp_chip"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        painter = painterResource(id = R.drawable.ic_whatsapp),
                        contentDescription = "Join WhatsApp Group",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(18.dp),
                      )
                      Text(
                        text = "Group",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF86EFAC),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        if (uiState.isOfflineFallback) {
          item {
            Card(
              colors =
                CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.offline_catalog_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                TextButton(onClick = onRefresh) { Text(stringResource(R.string.retry)) }
              }
            }
          }
        }

        if (uiState.errorMessage != null && uiState.allMovies.isEmpty()) {
          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(32.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = uiState.errorMessage,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Button(onClick = onRefresh) { Text(stringResource(R.string.retry)) }
            }
          }
        }

        if (uiState.spotlight.isNotEmpty() && !isGridMode && !isRankingsMode) {
          item {
            val pagerState = rememberPagerState(pageCount = { uiState.spotlight.size })
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 20.dp),
                pageSpacing = 12.dp,
                modifier = Modifier.fillMaxWidth(),
              ) { page ->
                val movie = uiState.spotlight[page]
                HeroSpotlightCard(
                  movie = movie,
                  savedEntry = savedLibraryMap[movie.id],
                  onOpenDetail = { onOpenMovie(movie) },
                  onToggleWatchlist = { onToggleWatchlist(movie) },
                  onPlayNow = { onPlayMovie(movie) },
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                repeat(uiState.spotlight.size) { index ->
                  val active = pagerState.currentPage == index
                  Box(
                    modifier =
                      Modifier.padding(horizontal = 3.dp)
                        .height(5.dp)
                        .width(if (active) 20.dp else 5.dp)
                        .clip(CircleShape)
                        .background(
                          if (active) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.outline
                        )
                  )
                }
              }
            }
          }
        }

        // Sub-category Genre & Sort Hub
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {

            if (isAnimeMode) {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(uiState.availableAnimeGenres, key = { it }) { animeGenre ->
                  val selected = animeGenre == uiState.selectedAnimeGenre
                  FilterChip(
                    selected = selected,
                    onClick = { onSelectAnimeGenre(animeGenre) },
                    label = { Text(animeGenre, style = MaterialTheme.typography.labelMedium) },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      ),
                    modifier = Modifier.testTag("anime_genre_$animeGenre"),
                  )
                }
              }

              LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(AnimeSortMode.entries, key = { it.name }) { mode ->
                  FilterChip(
                    selected = uiState.selectedAnimeSort == mode,
                    onClick = { onSelectAnimeSort(mode) },
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.Filled.Sort,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                      )
                    },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      ),
                    modifier = Modifier.testTag("anime_sort_${mode.name}"),
                  )
                }
              }
            } else {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(uiState.availableGenres, key = { it }) { genre ->
                  val selected = genre == uiState.selectedGenre
                  FilterChip(
                    selected = selected,
                    onClick = { onSelectGenre(genre) },
                    label = { Text(genre, style = MaterialTheme.typography.labelMedium) },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      ),
                    modifier = Modifier.testTag("discover_genre_$genre"),
                  )
                }
              }

              if (showCategorySortRow) {
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 20.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  items(CategorySortMode.entries, key = { it.name }) { sortMode ->
                    FilterChip(
                      selected = uiState.selectedCategorySort == sortMode,
                      onClick = { onSelectCategorySort(sortMode) },
                      leadingIcon = {
                        Icon(
                          imageVector = Icons.Filled.Sort,
                          contentDescription = null,
                          modifier = Modifier.size(14.dp),
                        )
                      },
                      label = { Text(sortMode.label, style = MaterialTheme.typography.labelMedium) },
                      colors =
                        FilterChipDefaults.filterChipColors(
                          selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                          selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                          containerColor = MaterialTheme.colorScheme.surfaceContainer,
                          labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                      modifier = Modifier.testTag("category_sort_${sortMode.name}"),
                    )
                  }
                }
              }
            }
          }
        }

        when {
          isRankingsMode -> {
            item {
              Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text =
                    if (uiState.selectedGenre == "All") "Top Chart Rankings"
                    else "${uiState.selectedGenre} Rankings",
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                  text = "Verified cinema & anime charts (${uiState.selectedCategorySort.label})",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            if (uiState.isLoadingCategory && filteredMovies.isEmpty()) {
              item {
                CinemaCompactGridSkeleton(
                  columns = gridColumns,
                  rows = 2,
                  modifier = Modifier.padding(horizontal = 20.dp),
                )
              }
            } else {
              itemsIndexed(filteredMovies, key = { idx, m -> "rank_${idx}_${m.id}" }) { index, movie ->
                val effectiveRank =
                  if (uiState.selectedGenre == "All" && uiState.selectedCategorySort == CategorySortMode.FEATURED) {
                    movie.rankPosition ?: (index + 1)
                  } else {
                    index + 1
                  }
                RankedChartCard(
                  rank = effectiveRank,
                  movie = movie,
                  savedEntry = savedLibraryMap[movie.id],
                  onOpen = { onOpenMovie(movie) },
                  onPlay = { onPlayMovie(movie) },
                  onToggleWatchlist = { onToggleWatchlist(movie) },
                  modifier = Modifier.padding(horizontal = 20.dp),
                )
              }
            }
          }

          isGridMode -> {
            val isLoadingSection =
              (isAnimeMode && uiState.isLoadingAnime) || (!isAnimeMode && uiState.isLoadingCategory)

            item {
              val headerTitle =
                if (isAnimeMode) {
                  buildString {
                    append("Anime • ${uiState.selectedAnimeSort.label}")
                    if (uiState.selectedAnimeGenre != "All") append(" • ${uiState.selectedAnimeGenre}")
                    append(" (${filteredMovies.size})")
                  }
                } else {
                  buildString {
                    if (uiState.selectedGenre != "All") append(uiState.selectedGenre)
                    else append(uiState.selectedMediaFilter.label)
                    if (uiState.selectedMediaFilter != MediaFilter.ALL && uiState.selectedGenre != "All") {
                      append(" • ${uiState.selectedMediaFilter.label}")
                    }
                    append(" • ${uiState.selectedCategorySort.label} (${filteredMovies.size})")
                  }
                }
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = headerTitle,
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                  modifier = Modifier.padding(horizontal = 20.dp),
                )
                if (isLoadingSection) {
                  LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                  )
                }
              }
            }

            if (isLoadingSection && filteredMovies.isEmpty()) {
              item {
                CinemaCompactGridSkeleton(
                  columns = gridColumns,
                  rows = 3,
                  modifier = Modifier.padding(horizontal = 20.dp),
                )
              }
            } else {
              items(
                filteredMovies.chunked(gridColumns),
                key = { row -> row.joinToString("_") { it.id } },
              ) { rowMovies ->
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  for (movie in rowMovies) {
                    val rankBadge =
                      when {
                        isAnimeMode && uiState.selectedAnimeSort == AnimeSortMode.TOP_RANKED ->
                          movie.rankPosition ?: (filteredMovies.indexOfFirst { it.id == movie.id } + 1)
                        !isAnimeMode && uiState.selectedCategorySort == CategorySortMode.TOP_RANKED ->
                          filteredMovies.indexOfFirst { it.id == movie.id } + 1
                        else -> null
                      }
                    MoviePosterCard(
                      movie = movie,
                      savedEntry = savedLibraryMap[movie.id],
                      onClick = { onOpenMovie(movie) },
                      onToggleWatchlist = { onToggleWatchlist(movie) },
                      isLiked = likedMovieIds.contains(movie.id),
                      onToggleLike = onToggleLike?.let { cb -> { cb(movie) } },
                      onReportIssue = onReportIssue?.let { cb -> { cb(movie) } },
                      rankOverride = rankBadge,
                      compact = true,
                      reducedMotion = reducedMotion,
                      modifier = Modifier.weight(1f),
                    )
                  }
                  repeat(gridColumns - rowMovies.size) {
                    Spacer(modifier = Modifier.weight(1f))
                  }
                }
              }
            }

            if (
              uiState.selectedMediaFilter == MediaFilter.MOVIES ||
                uiState.selectedMediaFilter == MediaFilter.SERIES ||
                uiState.selectedMediaFilter == MediaFilter.ANIME ||
                uiState.selectedGenre != "All"
            ) {
              item {
                Box(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  OutlinedButton(
                    onClick = onLoadMore,
                    enabled = !uiState.isLoadingMore,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("discover_load_more"),
                  ) {
                    if (uiState.isLoadingMore) {
                      CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                      if (uiState.selectedGenre != "All" && !isAnimeMode)
                        "Load More ${uiState.selectedGenre}"
                      else "Load More ${uiState.selectedMediaFilter.label}"
                    )
                  }
                }
              }
            }
          }

          else -> {
            if (continueWatching.isNotEmpty()) {
              item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                      text = "Continue Watching",
                      style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                      text = "Resume right where you left off",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    items(continueWatching, key = { "cw_${it.movieId}" }) { cw ->
                      ContinueWatchingCard(
                        entry = cw,
                        onResume = { onResumeWatching(cw) },
                        onMarkWatched = { onMarkContinueWatchingWatched(cw) },
                        onRemove = { onRemoveContinueWatching(cw.movieId) },
                      )
                    }
                  }
                }
              }
            }

            if (uiState.rankings.isNotEmpty()) {
              item {
                DiscoverHorizontalSection(
                  title = "Top 10 Rankings",
                  subtitle = "Trending cinema worldwide right now",
                  movies = uiState.rankings.take(15),
                  keyPrefix = "top_rank",
                  showRankBadge = true,
                  reducedMotion = reducedMotion,
                  savedLibraryMap = savedLibraryMap,
                  onOpenMovie = onOpenMovie,
                  onToggleWatchlist = onToggleWatchlist,
                  likedMovieIds = likedMovieIds,
                  onToggleLike = onToggleLike,
                  onReportIssue = onReportIssue,
                  onSeeAll = { onSelectMediaFilter(MediaFilter.RANKINGS) },
                )
              }
            }

            val seedAnchor =
              continueWatching.firstOrNull()?.let { cw ->
                uiState.allMovies.firstOrNull { it.id == cw.movieId }
              }
                ?: savedLibraryMap.values.firstOrNull()?.let { saved ->
                  uiState.allMovies.firstOrNull { it.id == saved.movieId || it.title.equals(saved.title, true) }
                }
            if (seedAnchor != null) {
              val primaryGenre = seedAnchor.genre.split(",", "/").firstOrNull()?.trim().orEmpty()
              val becauseMatches =
                if (primaryGenre.isBlank()) emptyList()
                else
                  uiState.allMovies
                    .filter { it.id != seedAnchor.id && it.genre.contains(primaryGenre, ignoreCase = true) }
                    .take(14)
              if (becauseMatches.isNotEmpty()) {
                item(key = "because_${seedAnchor.id}") {
                  DiscoverHorizontalSection(
                    title = "Because you watched ${seedAnchor.title}",
                    subtitle = "More $primaryGenre titles picked for you",
                    movies = becauseMatches,
                    keyPrefix = "because_${seedAnchor.id}",
                    showRankBadge = false,
                    reducedMotion = reducedMotion,
                    savedLibraryMap = savedLibraryMap,
                    onOpenMovie = onOpenMovie,
                    onToggleWatchlist = onToggleWatchlist,
                    likedMovieIds = likedMovieIds,
                    onToggleLike = onToggleLike,
                    onReportIssue = onReportIssue,
                  )
                }
              }
            }

            if (uiState.recommendations.isNotEmpty()) {
              item {
                DiscoverHorizontalSection(
                  title = "Recommended For You",
                  subtitle = "Smart picks matched to trending cinema",
                  movies = uiState.recommendations,
                  keyPrefix = "rec_for_you",
                  showRankBadge = false,
                  reducedMotion = reducedMotion,
                  savedLibraryMap = savedLibraryMap,
                  onOpenMovie = onOpenMovie,
                  onToggleWatchlist = onToggleWatchlist,
                  likedMovieIds = likedMovieIds,
                  onToggleLike = onToggleLike,
                  onReportIssue = onReportIssue,
                )
              }
            }

            if (uiState.anime.isNotEmpty()) {
              item {
                DiscoverHorizontalSection(
                  title = "Anime & Animation",
                  subtitle = "Supernatural, adventure & top anime",
                  movies = uiState.anime,
                  keyPrefix = "anime_rail",
                  showRankBadge = false,
                  reducedMotion = reducedMotion,
                  savedLibraryMap = savedLibraryMap,
                  onOpenMovie = onOpenMovie,
                  onToggleWatchlist = onToggleWatchlist,
                  likedMovieIds = likedMovieIds,
                  onToggleLike = onToggleLike,
                  onReportIssue = onReportIssue,
                  onSeeAll = { onSelectMediaFilter(MediaFilter.ANIME) },
                )
              }
            }

            items(uiState.rails, key = { it.id }) { rail ->
              DiscoverHorizontalSection(
                title = rail.title,
                subtitle = rail.subtitle,
                movies = rail.movies,
                keyPrefix = rail.id,
                showRankBadge = false,
                reducedMotion = reducedMotion,
                savedLibraryMap = savedLibraryMap,
                onOpenMovie = onOpenMovie,
                onToggleWatchlist = onToggleWatchlist,
                likedMovieIds = likedMovieIds,
                onToggleLike = onToggleLike,
                onReportIssue = onReportIssue,
              )
            }
          }
        }
      }
    }
  }
}

private fun isGenuineAnimeEntry(movie: Movie): Boolean {
  if (movie.id.startsWith("mal_") || movie.id.startsWith("anilist_")) return true
  if (movie.sourceProvider.equals("Decan Anime", ignoreCase = true)) return true
  val countryLower = movie.country.orEmpty().trim().lowercase()
  if (
    countryLower in
      setOf(
        "united states",
        "usa",
        "us",
        "south africa",
        "nigeria",
        "united kingdom",
        "uk",
        "canada",
        "australia",
        "france",
        "spain",
        "india",
        "brazil",
        "mexico",
        "turkey",
      )
  ) {
    return false
  }
  val hasAnimeGenre = movie.genre.contains("Anime", ignoreCase = true)
  val hasAnimationGenre = movie.genre.contains("Animation", ignoreCase = true)
  val isEastAsianOrJapanese =
    countryLower in setOf("japan", "china", "south korea") ||
      movie.language.orEmpty().contains("Japanese", ignoreCase = true)
  return (hasAnimeGenre && (countryLower.isBlank() || isEastAsianOrJapanese)) ||
    (hasAnimationGenre && isEastAsianOrJapanese)
}

private fun matchesCategory(movie: Movie, category: String): Boolean {
  if (category.equals("All", ignoreCase = true)) return true
  if (category.equals("Anime", ignoreCase = true)) {
    return isGenuineAnimeEntry(movie)
  }
  return movie.genre.contains(category, ignoreCase = true) ||
    movie.synopsis.contains(category, ignoreCase = true)
}

private fun applyAnimeUiSort(movies: List<Movie>, sortMode: AnimeSortMode): List<Movie> =
  when (sortMode) {
    AnimeSortMode.TOP_RANKED ->
      movies.sortedWith(
        compareBy<Movie> { it.rankPosition ?: Int.MAX_VALUE }
          .thenByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
          .thenByDescending { if (it.subjectId.isNotBlank()) 1 else 0 }
      )
    AnimeSortMode.POPULAR ->
      movies.sortedWith(
        compareByDescending<Movie> { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
          .thenBy { it.rankPosition ?: Int.MAX_VALUE }
          .thenByDescending { if (it.subjectId.isNotBlank()) 1 else 0 }
      )
    AnimeSortMode.AIRING ->
      movies.sortedWith(
        compareByDescending<Movie> { (it.releaseYear.toIntOrNull() ?: 0) >= 2024 }
          .thenByDescending { it.releaseYear.toIntOrNull() ?: 0 }
          .thenByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
      )
    AnimeSortMode.NEWEST ->
      movies.sortedWith(
        compareByDescending<Movie> { it.releaseYear.toIntOrNull() ?: 0 }
          .thenByDescending { it.releaseDateLabel }
          .thenByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
      )
  }

private fun applyUiSort(movies: List<Movie>, sortMode: CategorySortMode): List<Movie> =
  when (sortMode) {
    CategorySortMode.FEATURED -> movies
    CategorySortMode.TOP_RANKED ->
      movies.sortedWith(
        compareBy<Movie> { it.rankPosition ?: Int.MAX_VALUE }
          .thenByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
          .thenByDescending { if (it.subjectId.isNotBlank()) 1 else 0 }
      )
    CategorySortMode.HIGHEST_RATED ->
      movies.sortedWith(
        compareByDescending<Movie> { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
          .thenBy { it.rankPosition ?: Int.MAX_VALUE }
      )
    CategorySortMode.NEWEST ->
      movies.sortedWith(
        compareByDescending<Movie> { it.releaseYear.toIntOrNull() ?: 0 }
          .thenByDescending { it.releaseDateLabel }
      )
  }

@Composable
private fun DiscoverHorizontalSection(
  title: String,
  subtitle: String,
  movies: List<Movie>,
  keyPrefix: String,
  showRankBadge: Boolean,
  reducedMotion: Boolean = false,
  savedLibraryMap: Map<String, SavedMovieEntry>,
  onOpenMovie: (Movie) -> Unit,
  onToggleWatchlist: (Movie) -> Unit,
  likedMovieIds: Set<String> = emptySet(),
  onToggleLike: ((Movie) -> Unit)? = null,
  onReportIssue: ((Movie) -> Unit)? = null,
  onSeeAll: (() -> Unit)? = null,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (onSeeAll != null) {
        TextButton(onClick = onSeeAll) { Text("See All") }
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      itemsIndexed(movies, key = { idx, m -> "${keyPrefix}_${idx}_${m.id}" }) { index, movie ->
        MoviePosterCard(
          movie = movie,
          savedEntry = savedLibraryMap[movie.id],
          onClick = { onOpenMovie(movie) },
          onToggleWatchlist = { onToggleWatchlist(movie) },
          isLiked = likedMovieIds.contains(movie.id),
          onToggleLike = onToggleLike?.let { cb -> { cb(movie) } },
          onReportIssue = onReportIssue?.let { cb -> { cb(movie) } },
          rankOverride = if (showRankBadge) (movie.rankPosition ?: (index + 1)) else null,
          compact = true,
          reducedMotion = reducedMotion,
          modifier = Modifier.width(112.dp),
        )
      }
    }
  }
}

@Composable
private fun RankedChartCard(
  rank: Int,
  movie: Movie,
  savedEntry: SavedMovieEntry?,
  onOpen: () -> Unit,
  onPlay: () -> Unit,
  onToggleWatchlist: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.large,
    modifier =
      modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .clickable(onClick = onOpen)
        .testTag("ranked_card_${movie.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        color =
          if (rank <= 3) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.size(34.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "#$rank",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color =
              if (rank <= 3) MaterialTheme.colorScheme.onPrimary
              else MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      MoviePosterImage(
        imageUrl = movie.posterUrl,
        contentDescription = movie.title,
        modifier = Modifier.width(52.dp).aspectRatio(2f / 3f).clip(MaterialTheme.shapes.small),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = movie.title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${movie.genre} • ${movie.releaseYear} • ${movie.mediaType}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!movie.imdbRating.isNullOrBlank()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Star,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = "IMDb ${movie.imdbRating}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        FilledTonalIconButton(
          onClick = onPlay,
          modifier = Modifier.size(40.dp).minimumInteractiveComponentSize(),
        ) {
          Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = "Watch now")
        }
        IconButton(
          onClick = onToggleWatchlist,
          modifier = Modifier.size(40.dp).minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector =
              if (savedEntry != null) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
            contentDescription = "Toggle watchlist",
            tint =
              if (savedEntry != null) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ContinueWatchingCard(
  entry: ContinueWatchingEntry,
  onResume: () -> Unit,
  onMarkWatched: () -> Unit,
  onRemove: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.large,
    modifier =
      Modifier.width(172.dp)
        .clip(MaterialTheme.shapes.large)
        .clickable(onClick = onResume)
        .testTag("continue_watching_${entry.movieId}"),
  ) {
    Column {
      Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
        MoviePosterImage(
          imageUrl = entry.posterUrl,
          contentDescription = entry.title,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black.copy(alpha = 0.28f)),
          contentAlignment = Alignment.Center,
        ) {
          Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
            shape = CircleShape,
            modifier = Modifier.size(34.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Resume",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
        Row(
          modifier = Modifier.align(Alignment.TopEnd),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onMarkWatched,
            modifier =
              Modifier.size(32.dp)
                .minimumInteractiveComponentSize()
                .testTag("continue_watching_watched_${entry.movieId}"),
          ) {
            Icon(
              imageVector = Icons.Filled.Done,
              contentDescription = "Mark watched",
              tint = Color.White,
              modifier = Modifier.size(16.dp),
            )
          }
          IconButton(
            onClick = onRemove,
            modifier = Modifier.size(32.dp).minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Remove from continue watching",
              tint = Color.White,
              modifier = Modifier.size(15.dp),
            )
          }
        }
      }
      LinearProgressIndicator(
        progress = { entry.progressFraction },
        modifier = Modifier.fillMaxWidth().height(3.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      )
      Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = formatHistoryTitle(entry.title),
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val sub =
          if (entry.season > 0 && entry.episode > 0) "S${entry.season}E${entry.episode} • Tap to resume"
          else "${(entry.progressFraction * 100).toInt()}% watched"
        Text(
          text = sub,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
        )
      }
    }
  }
}
