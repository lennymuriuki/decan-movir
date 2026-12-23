package com.example.data.download

import androidx.compose.runtime.Immutable
import com.example.data.settings.DownloadWatchProgress
import com.example.data.settings.PlaybackProgressStore
import java.util.Locale

@Immutable
data class OfflineEpisodeItem(
  val key: String,
  val task: DownloadTaskInfo,
  val seasonNumber: Int,
  val episodeNumber: Int,
  val episodeTitle: String,
  val subtitleTasks: List<DownloadTaskInfo> = emptyList(),
) {
  val episodeCode: String
    get() =
      "S${seasonNumber.coerceAtLeast(1).toString().padStart(2, '0')} E${episodeNumber.coerceAtLeast(1).toString().padStart(2, '0')}"

  val hasSubtitle: Boolean
    get() = subtitleTasks.any { it.isCompleted }
}

@Immutable
data class OfflineSeasonGroup(
  val seasonNumber: Int,
  val label: String,
  val episodes: List<OfflineEpisodeItem>,
  val totalBytes: Long,
)

@Immutable
data class OfflineSeriesSummary(
  val key: String,
  val seriesTitle: String,
  val seasons: List<OfflineSeasonGroup>,
  val totalVideoCount: Int,
  val subtitleCount: Int,
  val totalBytes: Long,
  val activeCount: Int,
  val movieId: String = "",
  val posterUrl: String = "",
  val backdropUrl: String = "",
  val mediaType: String = "Series",
  val genre: String = "",
  val releaseYear: String = "",
) {
  val displayArtworkUrl: String
    get() = posterUrl.ifBlank { backdropUrl }

  val allEpisodesOrdered: List<OfflineEpisodeItem>
    get() = seasons.flatMap { it.episodes }
}

object OfflineSeriesHierarchy {
  fun buildSeriesHierarchy(tasks: List<DownloadTaskInfo>): List<OfflineSeriesSummary> {
    val seriesTasks =
      tasks.filter {
        it.isSeriesFolder || (it.seasonNumber > 0 && it.episodeNumber > 0)
      }
    if (seriesTasks.isEmpty()) return emptyList()

    val groupedBySeries =
      seriesTasks.groupBy { task ->
        task.folderName.ifBlank {
          StreamDownloadManager.sanitizeFolderName(task.cleanDisplayTitle)
        }
      }

    return groupedBySeries
      .mapNotNull { (folderKey, list) ->
        val videos = list.filter { it.isVideo }
        val subs = list.filter { it.isSubtitle }
        if (videos.isEmpty() && subs.isEmpty()) return@mapNotNull null

        val completedOrFailedOrActive = videos.ifEmpty { list }
        val bySeason =
          completedOrFailedOrActive.groupBy { it.seasonNumber.coerceAtLeast(1) }

        val seasonGroups =
          bySeason.entries
            .sortedBy { it.key }
            .map { (seasonNum, seasonItems) ->
              val byEpisode =
                seasonItems.groupBy { it.episodeNumber.coerceAtLeast(1) }
              val episodes =
                byEpisode.entries
                  .sortedBy { it.key }
                  .map { (epNum, epCandidates) ->
                    val primary =
                      epCandidates.sortedWith(
                        compareByDescending<DownloadTaskInfo> { if (it.isCompleted) 1 else 0 }
                          .thenByDescending { it.id }
                      ).first()
                    val matchedSubs =
                      subs.filter { sub ->
                        val s = sub.seasonNumber.takeIf { it > 0 } ?: 1
                        s == seasonNum && sub.episodeNumber == epNum
                      }
                    val cleanedEpTitle = deriveEpisodeTitle(primary, seasonNum, epNum)
                    OfflineEpisodeItem(
                      key = "${folderKey}_s${seasonNum}_e${epNum}_${primary.id}",
                      task = primary,
                      seasonNumber = seasonNum,
                      episodeNumber = epNum,
                      episodeTitle = cleanedEpTitle,
                      subtitleTasks = matchedSubs,
                    )
                  }
              OfflineSeasonGroup(
                seasonNumber = seasonNum,
                label = "Season $seasonNum",
                episodes = episodes,
                totalBytes = episodes.sumOf { it.task.bytesDownloaded },
              )
            }

        val metaSource =
          list.firstOrNull { it.posterUrl.isNotBlank() || it.movieId.isNotBlank() }
            ?: list.firstOrNull()
        val rawTitle =
          metaSource?.cleanDisplayTitle?.takeIf { it.isNotBlank() }
            ?: folderKey.replace("_", " ")

        OfflineSeriesSummary(
          key = "series_$folderKey",
          seriesTitle = rawTitle,
          seasons = seasonGroups,
          totalVideoCount = seasonGroups.sumOf { it.episodes.count { ep -> ep.task.isVideo } },
          subtitleCount = subs.size,
          totalBytes = list.sumOf { it.bytesDownloaded },
          activeCount = list.count { it.isActive },
          movieId = metaSource?.movieId.orEmpty(),
          posterUrl = list.firstNotNullOfOrNull { it.posterUrl.takeIf(String::isNotBlank) }.orEmpty(),
          backdropUrl = list.firstNotNullOfOrNull { it.backdropUrl.takeIf(String::isNotBlank) }.orEmpty(),
          mediaType = metaSource?.mediaType?.ifBlank { "Series" } ?: "Series",
          genre = list.firstNotNullOfOrNull { it.genre.takeIf(String::isNotBlank) }.orEmpty(),
          releaseYear = list.firstNotNullOfOrNull { it.releaseYear.takeIf(String::isNotBlank) }.orEmpty(),
        )
      }
      .sortedBy { it.seriesTitle.lowercase(Locale.US) }
  }

  private fun deriveEpisodeTitle(task: DownloadTaskInfo, season: Int, episode: Int): String {
    val cleanSeries = task.cleanDisplayTitle
    val afterSeries =
      task.title
        .removePrefix(cleanSeries)
        .replace(Regex("S\\d{1,2}E\\d{1,3}", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\(\\d{3,4}[pP]\\)"), "")
        .replace("•", " ")
        .trim()
    return if (afterSeries.isNotBlank()) {
      "Episode $episode • $afterSeries"
    } else {
      "Episode $episode (S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')})"
    }
  }

  fun findContinueWatchingEpisode(
    series: OfflineSeriesSummary,
    records: Map<String, DownloadWatchProgress>,
  ): OfflineEpisodeItem? {
    val playableEpisodes =
      series.allEpisodesOrdered.filter {
        it.task.isCompleted && it.task.isVideo && !it.task.localUri.isNullOrBlank()
      }
    if (playableEpisodes.isEmpty()) return null

    val paired =
      playableEpisodes.map { ep ->
        ep to
          PlaybackProgressStore.findInMap(
            records = records,
            movieId = ep.task.movieId,
            season = ep.seasonNumber,
            episode = ep.episodeNumber,
            localUri = ep.task.localUri.orEmpty(),
            relativePath = ep.task.relativePath,
            title = ep.task.title,
          )
      }

    // 1. Most recently actively watched unfinished episode
    val inProgress =
      paired
        .filter { it.second?.isInProgress == true }
        .maxByOrNull { it.second?.updatedAt ?: 0L }
        ?.first
    if (inProgress != null) return inProgress

    // 2. Episode right after the last finished episode
    val lastFinishedIdx = paired.indexOfLast { it.second?.isFinished == true }
    if (lastFinishedIdx in 0 until playableEpisodes.lastIndex) {
      return playableEpisodes[lastFinishedIdx + 1]
    }

    // 3. Otherwise first playable episode
    return playableEpisodes.first()
  }

  fun findNextEpisode(
    series: OfflineSeriesSummary,
    currentSeason: Int,
    currentEpisode: Int,
  ): OfflineEpisodeItem? {
    val playable =
      series.allEpisodesOrdered.filter {
        it.task.isCompleted && it.task.isVideo && !it.task.localUri.isNullOrBlank()
      }
    if (playable.isEmpty()) return null
    val idx =
      playable.indexOfFirst {
        it.seasonNumber == currentSeason && it.episodeNumber == currentEpisode
      }
    if (idx >= 0 && idx + 1 < playable.size) {
      return playable[idx + 1]
    }
    return playable.firstOrNull {
      it.seasonNumber > currentSeason ||
        (it.seasonNumber == currentSeason && it.episodeNumber > currentEpisode)
    }
  }

  fun findPreviousEpisode(
    series: OfflineSeriesSummary,
    currentSeason: Int,
    currentEpisode: Int,
  ): OfflineEpisodeItem? {
    val playable =
      series.allEpisodesOrdered.filter {
        it.task.isCompleted && it.task.isVideo && !it.task.localUri.isNullOrBlank()
      }
    if (playable.isEmpty()) return null
    val idx =
      playable.indexOfFirst {
        it.seasonNumber == currentSeason && it.episodeNumber == currentEpisode
      }
    if (idx > 0) {
      return playable[idx - 1]
    }
    return playable.lastOrNull {
      it.seasonNumber < currentSeason ||
        (it.seasonNumber == currentSeason && it.episodeNumber < currentEpisode)
    }
  }
}
