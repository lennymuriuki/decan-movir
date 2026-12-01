package com.example.data.backup

import com.example.data.model.Movie
import com.example.data.model.SavedMovieEntry
import com.example.data.model.WatchStatus
import com.example.data.settings.AppSettings
import com.example.data.settings.AppSettingsRepository
import com.example.data.settings.ContinueWatchingEntry
import com.example.data.settings.PlaybackProgressStore
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
  val schemaVersion: Int,
  val exportedAtMs: Long,
  val watchlist: List<SavedMovieEntry>,
  val continueWatching: List<ContinueWatchingEntry>,
  val settingsSnapshot: Map<String, Any?>,
)

data class BackupRestoreSummary(
  val restoredLibraryItems: Int,
  val restoredProgressItems: Int,
  val appliedSettings: Boolean,
)

/**
 * Exports and imports watchlist, favorites, watch progress, and user preferences
 * as portable JSON (U5). Supports guest mode, offline devices, and cross-account transfer.
 */
object BackupExportImportManager {
  const val SCHEMA_VERSION = 1

  fun serializeBackup(
    watchlist: List<SavedMovieEntry>,
    continueWatching: List<ContinueWatchingEntry>,
    settings: AppSettings,
    nowMs: Long = System.currentTimeMillis(),
  ): String {
    val root =
      JSONObject().apply {
        put("schemaVersion", SCHEMA_VERSION)
        put("app", "Decan Movie")
        put("exportedAtMs", nowMs)
        put(
          "watchlist",
          JSONArray().apply {
            watchlist.forEach { entry ->
              put(
                JSONObject().apply {
                  put("movieId", entry.movieId.ifBlank { entry.id })
                  put("title", entry.title)
                  put("director", entry.director)
                  put("genre", entry.genre)
                  put("releaseYear", entry.releaseYear)
                  put("posterUrl", entry.posterUrl)
                  entry.previewUrl?.let { put("previewUrl", it) }
                  entry.synopsis?.let { put("synopsis", it) }
                  put("runtimeMinutes", entry.runtimeMinutes)
                  entry.contentRating?.let { put("contentRating", it) }
                  put("watchStatus", entry.watchStatus)
                  put("favorite", entry.favorite)
                  put("personalRating", entry.personalRating)
                  entry.personalNote?.let { put("personalNote", it) }
                  put(
                    "updatedAtMs",
                    (entry.updatedAt?.seconds ?: 0L) * 1000L +
                      (entry.updatedAt?.nanoseconds ?: 0) / 1_000_000L,
                  )
                }
              )
            }
          },
        )
        put(
          "continueWatching",
          JSONArray().apply {
            continueWatching.forEach { cw ->
              put(
                JSONObject().apply {
                  put("movieId", cw.movieId)
                  put("title", cw.title)
                  put("posterUrl", cw.posterUrl)
                  put("mediaType", cw.mediaType)
                  put("season", cw.season)
                  put("episode", cw.episode)
                  put("positionMs", cw.positionMs)
                  put("durationMs", cw.durationMs)
                  put("updatedAt", cw.updatedAt)
                }
              )
            }
          },
        )
        put(
          "settings",
          JSONObject().apply {
            put("themeMode", settings.themeMode.name)
            put("preferredQuality", settings.preferredQuality)
            put("autoPlayNextEpisode", settings.autoPlayNextEpisode)
            put("autoLoadSubtitles", settings.autoLoadSubtitles)
            put("defaultPlaybackSpeed", settings.defaultPlaybackSpeed.toDouble())
            put("allowMeteredDownloads", settings.allowMeteredDownloads)
            put("allowRoamingDownloads", settings.allowRoamingDownloads)
            put("includeSubtitlesInBatch", settings.includeSubtitlesInBatch)
            put("storageLocation", settings.storageLocation.name)
            put("cacheBudgetMb", settings.cacheBudgetMb)
            put("subtitleFontScale", settings.subtitleFontScale.toDouble())
            put("subtitleBgOpacity", settings.subtitleBgOpacity.toDouble())
            put("subtitleOffsetMs", settings.subtitleOffsetMs)
            put("reducedMotion", settings.reducedMotion)
          },
        )
      }
    return root.toString(2)
  }

  fun parseBackup(rawJson: String): Result<BackupPayload> =
    runCatching {
      require(rawJson.isNotBlank()) { "Backup file is empty." }
      val root = JSONObject(rawJson)
      val schemaVersion = root.optInt("schemaVersion", 0)
      require(schemaVersion in 1..SCHEMA_VERSION) {
        "Unsupported backup schema version: $schemaVersion"
      }

      val watchlistArr = root.optJSONArray("watchlist") ?: JSONArray()
      val watchlist = buildList {
        for (i in 0 until watchlistArr.length()) {
          val o = watchlistArr.optJSONObject(i) ?: continue
          val rawId = o.optString("movieId").trim()
          val title = o.optString("title").trim()
          if (rawId.isBlank() || title.isBlank()) continue
          val safeId = Movie.sanitizeId(rawId)
          val updatedMs = o.optLong("updatedAtMs", System.currentTimeMillis())
          val ts = Timestamp(updatedMs / 1000L, ((updatedMs % 1000L) * 1_000_000L).toInt())
          add(
            SavedMovieEntry(
              id = safeId,
              userId = "backup",
              movieId = safeId,
              title = title.take(200),
              director = o.optString("director").take(120),
              genre = o.optString("genre", "Drama").ifBlank { "Drama" }.take(60),
              releaseYear = o.optString("releaseYear").take(10),
              posterUrl = o.optString("posterUrl").take(500),
              previewUrl = o.optString("previewUrl").takeIf { it.isNotBlank() && it != "null" },
              synopsis = o.optString("synopsis").takeIf { it.isNotBlank() && it != "null" },
              runtimeMinutes = o.optLong("runtimeMinutes", 0L).coerceIn(0L, 1000L),
              contentRating = o.optString("contentRating").takeIf { it.isNotBlank() && it != "null" },
              watchStatus = WatchStatus.fromString(o.optString("watchStatus")).name,
              favorite = o.optBoolean("favorite", false),
              personalRating = o.optLong("personalRating", 0L).coerceIn(0L, 5L),
              personalNote = o.optString("personalNote").takeIf { it.isNotBlank() && it != "null" },
              createdAt = ts,
              updatedAt = ts,
            )
          )
        }
      }

      val cwArr = root.optJSONArray("continueWatching") ?: JSONArray()
      val continueWatching = buildList {
        for (i in 0 until cwArr.length()) {
          val o = cwArr.optJSONObject(i) ?: continue
          val movieId = o.optString("movieId").trim()
          val title = o.optString("title").trim()
          if (movieId.isBlank() || title.isBlank()) continue
          add(
            ContinueWatchingEntry(
              movieId = movieId,
              title = title,
              posterUrl = o.optString("posterUrl"),
              mediaType = o.optString("mediaType", "Movie"),
              season = o.optInt("season", 0).coerceAtLeast(0),
              episode = o.optInt("episode", 0).coerceAtLeast(0),
              positionMs = o.optLong("positionMs", 0L).coerceAtLeast(0L),
              durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
              updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
              localUri = "",
            )
          )
        }
      }

      val settingsObj = root.optJSONObject("settings")
      val settingsMap =
        buildMap<String, Any?> {
          if (settingsObj != null) {
            val keys = settingsObj.keys()
            while (keys.hasNext()) {
              val k = keys.next()
              put(k, settingsObj.opt(k))
            }
          }
        }

      BackupPayload(
        schemaVersion = schemaVersion,
        exportedAtMs = root.optLong("exportedAtMs", 0L),
        watchlist = watchlist,
        continueWatching = continueWatching,
        settingsSnapshot = settingsMap,
      )
    }

  suspend fun restoreBackup(
    payload: BackupPayload,
    settingsRepo: AppSettingsRepository,
    progressStore: PlaybackProgressStore,
    saveLibraryEntry: suspend (SavedMovieEntry) -> Unit,
  ): BackupRestoreSummary {
    var libraryRestored = 0
    payload.watchlist.forEach { entry ->
      runCatching {
        saveLibraryEntry(entry)
        libraryRestored++
      }
    }

    var progressRestored = 0
    payload.continueWatching.forEach { cw ->
      if (cw.positionMs >= 3_000L) {
        progressStore.saveProgress(
          movieId = cw.movieId,
          title = cw.title,
          posterUrl = cw.posterUrl,
          mediaType = cw.mediaType,
          season = cw.season,
          episode = cw.episode,
          positionMs = cw.positionMs,
          durationMs = cw.durationMs,
        )
        progressRestored++
      }
    }

    val applied = applySettingsSnapshot(payload.settingsSnapshot, settingsRepo)
    return BackupRestoreSummary(
      restoredLibraryItems = libraryRestored,
      restoredProgressItems = progressRestored,
      appliedSettings = applied,
    )
  }

  private fun applySettingsSnapshot(
    map: Map<String, Any?>,
    repo: AppSettingsRepository,
  ): Boolean {
    if (map.isEmpty()) return false
    (map["themeMode"] as? String)?.let { name ->
      com.example.data.settings.AppThemeMode.entries.firstOrNull { it.name == name }?.let {
        repo.setThemeMode(it)
      }
    }
    (map["preferredQuality"] as? Number)?.toInt()?.let { q ->
      if (q in listOf(360, 480, 720, 1080, 2160)) repo.setPreferredQuality(q)
    }
    (map["autoPlayNextEpisode"] as? Boolean)?.let { repo.setAutoPlayNextEpisode(it) }
    (map["autoLoadSubtitles"] as? Boolean)?.let { repo.setAutoLoadSubtitles(it) }
    (map["defaultPlaybackSpeed"] as? Number)?.toFloat()?.let { spd ->
      if (spd in 0.5f..2.5f) repo.setDefaultPlaybackSpeed(spd)
    }
    (map["allowMeteredDownloads"] as? Boolean)?.let { repo.setAllowMeteredDownloads(it) }
    (map["allowRoamingDownloads"] as? Boolean)?.let { repo.setAllowRoamingDownloads(it) }
    (map["includeSubtitlesInBatch"] as? Boolean)?.let { repo.setIncludeSubtitlesInBatch(it) }
    (map["storageLocation"] as? String)?.let { locName ->
      com.example.data.settings.DownloadStorageLocation.migrateLegacyName(locName).let {
        repo.setStorageLocation(it)
      }
    }
    (map["cacheBudgetMb"] as? Number)?.toInt()?.let { mb ->
      repo.setCacheBudgetMb(mb)
    }
    (map["subtitleFontScale"] as? Number)?.toFloat()?.let { s ->
      repo.setSubtitleFontScale(s)
    }
    (map["subtitleBgOpacity"] as? Number)?.toFloat()?.let { o ->
      repo.setSubtitleBgOpacity(o)
    }
    (map["subtitleOffsetMs"] as? Number)?.toLong()?.let { offset ->
      repo.setSubtitleOffsetMs(offset)
    }
    (map["reducedMotion"] as? Boolean)?.let { repo.setReducedMotion(it) }
    return true
  }
}
