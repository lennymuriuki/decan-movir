package com.example.data.remote.moviebox

import com.example.BuildConfig
import com.example.data.model.Movie
import com.example.data.remote.MovieSourceProvider

class MovieBoxSourceProvider(
  private val engine: MovieBoxEngine = MovieBoxEngine(),
  override val isEnabled: Boolean = BuildConfig.ENABLE_THIRD_PARTY_SOURCES,
) : MovieSourceProvider {
  override val providerId: String = "moviebox"

  override suspend fun warmup() {
    if (!isEnabled) return
    engine.bootstrapToken()
  }

  override suspend fun getHome(): MovieBoxHomeFeed? =
    if (!isEnabled) null else engine.getHome()

  override suspend fun getRankings(page: Int, perPage: Int): List<Movie> =
    if (!isEnabled) emptyList() else engine.getRankings(page = page, perPage = perPage)

  override suspend fun getMovies(page: Int, perPage: Int, sort: String, genre: String): List<Movie> =
    if (!isEnabled) emptyList() else engine.getMovies(page = page, perPage = perPage, sort = sort, genre = genre)

  override suspend fun getTvSeries(page: Int, perPage: Int, sort: String, genre: String): List<Movie> =
    if (!isEnabled) emptyList() else engine.getTvSeries(page = page, perPage = perPage, sort = sort, genre = genre)

  override suspend fun getFilteredFeed(
    tabId: Int,
    page: Int,
    perPage: Int,
    sort: String,
    genre: String,
    country: String,
    year: String,
    language: String,
    overrideMediaType: String?,
  ): List<Movie> =
    if (!isEnabled) emptyList()
    else
      engine.getFilteredFeed(
        tabId = tabId,
        page = page,
        perPage = perPage,
        sort = sort,
        genre = genre,
        country = country,
        year = year,
        language = language,
        overrideMediaType = overrideMediaType,
      )

  override suspend fun getAnime(page: Int, perPage: Int): List<Movie> =
    if (!isEnabled) emptyList() else engine.getAnime(page = page, perPage = perPage)

  override suspend fun getTrendingKeywords(): List<String> =
    if (!isEnabled) emptyList() else engine.getTrendingKeywords()

  override suspend fun search(query: String, page: Int, perPage: Int): List<Movie> =
    if (!isEnabled) emptyList() else engine.search(query = query, page = page, perPage = perPage)

  override suspend fun searchSuggest(query: String): List<MovieBoxSuggestion> =
    if (!isEnabled) emptyList() else engine.searchSuggest(query)

  override suspend fun searchSuggestFull(query: String): Pair<List<MovieBoxSuggestion>, List<Movie>> =
    if (!isEnabled) emptyList<MovieBoxSuggestion>() to emptyList()
    else engine.searchSuggestFull(query)

  override suspend fun getRecommendations(subjectId: String, page: Int, perPage: Int): List<Movie> =
    if (!isEnabled) emptyList() else engine.getRecommendations(subjectId = subjectId, page = page, perPage = perPage)

  override suspend fun getDetails(subjectId: String, detailPath: String?): MovieBoxRichDetail? =
    if (!isEnabled) null else engine.getDetails(subjectId = subjectId, detailPathOverride = detailPath)

  override suspend fun getEpisodes(subjectId: String): List<MovieBoxSeason> =
    if (!isEnabled) emptyList() else engine.getEpisodes(subjectId)

  override suspend fun getStreams(
    subjectId: String,
    season: Int,
    episode: Int,
    detailPath: String?,
    titleHint: String?,
  ): List<MovieBoxStream> =
    if (!isEnabled) emptyList()
    else
      engine.getStreams(
        subjectId = subjectId,
        season = season,
        episode = episode,
        detailPath = detailPath,
        titleHint = titleHint,
      )

  override suspend fun getSubtitles(
    subjectId: String,
    streamId: String?,
    season: Int,
    episode: Int,
    detailPath: String?,
  ): List<MovieBoxSubtitle> =
    if (!isEnabled) emptyList()
    else engine.getSubtitles(subjectId = subjectId, streamId = streamId, season = season, episode = episode, detailPath = detailPath)

  override suspend fun fetchSubtitleCues(subtitleUrl: String): List<SubtitleCue> =
    engine.fetchSubtitleCues(subtitleUrl)
}
