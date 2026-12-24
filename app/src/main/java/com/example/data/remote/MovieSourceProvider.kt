package com.example.data.remote

import com.example.data.model.Movie
import com.example.data.remote.moviebox.MovieBoxHomeFeed
import com.example.data.remote.moviebox.MovieBoxRichDetail
import com.example.data.remote.moviebox.MovieBoxSeason
import com.example.data.remote.moviebox.MovieBoxStream
import com.example.data.remote.moviebox.MovieBoxSubtitle
import com.example.data.remote.moviebox.MovieBoxSuggestion
import com.example.data.remote.moviebox.SubtitleCue

/**
 * Pluggable third-party streaming/metadata source interface (Fix 16).
 * Controlled by BuildConfig.ENABLE_THIRD_PARTY_SOURCES (enabled by default).
 */
interface MovieSourceProvider {
  val providerId: String
  val isEnabled: Boolean

  suspend fun warmup() {}

  suspend fun getHome(): MovieBoxHomeFeed? = null

  suspend fun getRankings(page: Int = 1, perPage: Int = 30): List<Movie> = emptyList()

  suspend fun getMovies(
    page: Int = 1,
    perPage: Int = 24,
    sort: String = "RECOMMEND",
    genre: String = "ALL",
  ): List<Movie> = emptyList()

  suspend fun getTvSeries(
    page: Int = 1,
    perPage: Int = 24,
    sort: String = "RECOMMEND",
    genre: String = "ALL",
  ): List<Movie> = emptyList()

  suspend fun getFilteredFeed(
    tabId: Int,
    page: Int = 1,
    perPage: Int = 24,
    sort: String = "RECOMMEND",
    genre: String = "ALL",
    country: String = "ALL",
    year: String = "ALL",
    language: String = "ALL",
    overrideMediaType: String? = null,
  ): List<Movie> = emptyList()

  suspend fun getAnime(page: Int = 1, perPage: Int = 24): List<Movie> = emptyList()

  suspend fun getTrendingKeywords(): List<String> = emptyList()

  suspend fun search(query: String, page: Int = 1, perPage: Int = 24): List<Movie> = emptyList()

  suspend fun searchSuggest(query: String): List<MovieBoxSuggestion> = emptyList()

  suspend fun searchSuggestFull(query: String): Pair<List<MovieBoxSuggestion>, List<Movie>> =
    emptyList<MovieBoxSuggestion>() to emptyList()

  suspend fun getRecommendations(subjectId: String, page: Int = 1, perPage: Int = 12): List<Movie> =
    emptyList()

  suspend fun getDetails(subjectId: String, detailPath: String? = null): MovieBoxRichDetail? = null

  suspend fun getEpisodes(subjectId: String): List<MovieBoxSeason> = emptyList()

  suspend fun getStreams(
    subjectId: String,
    season: Int = 0,
    episode: Int = 0,
    detailPath: String? = null,
    titleHint: String? = null,
  ): List<MovieBoxStream> = emptyList()

  suspend fun getSubtitles(
    subjectId: String,
    streamId: String? = null,
    season: Int = 0,
    episode: Int = 0,
    detailPath: String? = null,
  ): List<MovieBoxSubtitle> = emptyList()

  suspend fun fetchSubtitleCues(subtitleUrl: String): List<SubtitleCue> = emptyList()
}

object DisabledMovieSourceProvider : MovieSourceProvider {
  override val providerId: String = "none"
  override val isEnabled: Boolean = false
}
