package com.example.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import com.example.data.cache.MediaResourceCacheManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray

enum class AppThemeMode(val label: String) {
  DARK("Cinema Dark"),
  LIGHT("Editorial Light"),
}

/**
 * Storage destinations for offline downloads (Fix 17: legacy DEVICE_ROOT migrated to PUBLIC_DOWNLOADS).
 */
enum class DownloadStorageLocation(val label: String, val pathHint: String) {
  PUBLIC_DOWNLOADS("Device Downloads", "Downloads/DecanMovie"),
  GALLERY_MOVIES("Gallery (Movies)", "Movies/DecanMovie"),
  APP_PRIVATE("App Folder", "Decan App Library");

  companion object {
    fun migrateLegacyName(raw: String?): DownloadStorageLocation {
      if (raw.isNullOrBlank()) return PUBLIC_DOWNLOADS
      if (raw.equals("DEVICE_ROOT", ignoreCase = true)) return PUBLIC_DOWNLOADS
      return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PUBLIC_DOWNLOADS
    }
  }
}

@Immutable
data class AppSettings(
  val themeMode: AppThemeMode = AppThemeMode.DARK,
  val preferredQuality: Int = 1080,
  val autoPlayNextEpisode: Boolean = true,
  val autoLoadSubtitles: Boolean = true,
  val defaultPlaybackSpeed: Float = 1.0f,
  val allowMeteredDownloads: Boolean = true,
  val allowRoamingDownloads: Boolean = false,
  val includeSubtitlesInBatch: Boolean = true,
  val storageLocation: DownloadStorageLocation = DownloadStorageLocation.PUBLIC_DOWNLOADS,
  val enableDownloadNotifications: Boolean = true,
  val enableReleaseNotifications: Boolean = true,
  val enableTrendingNotifications: Boolean = true,
  val lastNotifiedReleaseTag: String = "",
  val githubRepo: String = DEFAULT_GITHUB_REPO,
  val skippedSignIn: Boolean = false,
  val autoCheckUpdates: Boolean = true,
  val lastUpdateCheckMs: Long = 0L,
  val dismissedReleaseTag: String = "",
  val cacheBudgetMb: Int = MediaResourceCacheManager.DEFAULT_CACHE_BUDGET_MB,
  val recentSearches: List<String> = emptyList(),
  val subtitleFontScale: Float = 1.0f,
  val subtitleTextColorArgb: Long = 0xFFFFFFFFL,
  val subtitleBgOpacity: Float = 0.65f,
  val subtitleOffsetMs: Long = 0L,
  val reducedMotion: Boolean = false,
) {
  companion object {
    const val DEFAULT_GITHUB_REPO = "lennymuriuki/decan-movir"
    private const val LEGACY_GITHUB_REPO = "lennymuriuki4/decan-movir"
    const val UPDATE_CHECK_COOLDOWN_MS = 6L * 3600L * 1000L
    const val MAX_RECENT_SEARCHES = 10

    internal fun normalizeRepoSlug(raw: String?): String {
      val clean = raw?.trim().orEmpty().removePrefix("https://github.com/").trim('/')
      return when {
        clean.isBlank() -> DEFAULT_GITHUB_REPO
        clean.equals(LEGACY_GITHUB_REPO, ignoreCase = true) -> DEFAULT_GITHUB_REPO
        else -> clean
      }
    }
  }
}

class AppSettingsRepository(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("decan_movie_settings", Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(readSettings())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  private fun readSettings(): AppSettings {
    val themeName = prefs.getString(KEY_THEME, AppThemeMode.DARK.name)
    val theme = AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.DARK
    val rawStorageName = prefs.getString(KEY_STORAGE_LOCATION, DownloadStorageLocation.PUBLIC_DOWNLOADS.name)
    val storage = DownloadStorageLocation.migrateLegacyName(rawStorageName)
    if (rawStorageName != storage.name) {
      prefs.edit().putString(KEY_STORAGE_LOCATION, storage.name).apply()
    }
    val storedRepo = prefs.getString(KEY_GITHUB_REPO, null)
    val normalizedRepo = AppSettings.normalizeRepoSlug(storedRepo)
    if (storedRepo != normalizedRepo) {
      prefs.edit().putString(KEY_GITHUB_REPO, normalizedRepo).apply()
    }
    val budgetMb =
      MediaResourceCacheManager.normalizeBudgetMb(
        prefs.getInt(KEY_CACHE_BUDGET_MB, MediaResourceCacheManager.DEFAULT_CACHE_BUDGET_MB)
      )
    return AppSettings(
      themeMode = theme,
      preferredQuality = prefs.getInt(KEY_QUALITY, 1080),
      autoPlayNextEpisode = prefs.getBoolean(KEY_AUTO_NEXT, true),
      autoLoadSubtitles = prefs.getBoolean(KEY_AUTO_SUBS, true),
      defaultPlaybackSpeed = prefs.getFloat(KEY_SPEED, 1.0f),
      allowMeteredDownloads = prefs.getBoolean(KEY_METERED_DL, true),
      allowRoamingDownloads = prefs.getBoolean(KEY_ROAMING_DL, false),
      includeSubtitlesInBatch = prefs.getBoolean(KEY_BATCH_SUBS, true),
      storageLocation = storage,
      enableDownloadNotifications = prefs.getBoolean(KEY_NOTIF_DOWNLOADS, true),
      enableReleaseNotifications = prefs.getBoolean(KEY_NOTIF_RELEASES, true),
      enableTrendingNotifications = prefs.getBoolean(KEY_NOTIF_TRENDING, true),
      lastNotifiedReleaseTag = prefs.getString(KEY_LAST_NOTIFIED_TAG, "").orEmpty(),
      githubRepo = normalizedRepo,
      skippedSignIn = prefs.getBoolean(KEY_SKIPPED_SIGN_IN, false),
      autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
      lastUpdateCheckMs = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L),
      dismissedReleaseTag = prefs.getString(KEY_DISMISSED_RELEASE_TAG, "").orEmpty(),
      cacheBudgetMb = budgetMb,
      recentSearches = readRecentSearches(),
      subtitleFontScale = prefs.getFloat(KEY_SUBTITLE_FONT_SCALE, 1.0f).coerceIn(0.75f, 1.8f),
      subtitleTextColorArgb = prefs.getLong(KEY_SUBTITLE_TEXT_COLOR, 0xFFFFFFFFL),
      subtitleBgOpacity = prefs.getFloat(KEY_SUBTITLE_BG_OPACITY, 0.65f).coerceIn(0f, 1f),
      subtitleOffsetMs = prefs.getLong(KEY_SUBTITLE_OFFSET_MS, 0L).coerceIn(-15_000L, 15_000L),
      reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
    )
  }

  private fun readRecentSearches(): List<String> {
    val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val q = arr.optString(i).trim()
          if (q.isNotBlank() && q !in this) add(q)
        }
      }.take(AppSettings.MAX_RECENT_SEARCHES)
    }.getOrDefault(emptyList())
  }

  private fun persistRecentSearches(list: List<String>) {
    val arr = JSONArray()
    list.take(AppSettings.MAX_RECENT_SEARCHES).forEach { arr.put(it) }
    prefs.edit().putString(KEY_RECENT_SEARCHES, arr.toString()).apply()
  }

  fun setThemeMode(mode: AppThemeMode) {
    prefs.edit().putString(KEY_THEME, mode.name).apply()
    _settings.update { it.copy(themeMode = mode) }
  }

  fun setPreferredQuality(quality: Int) {
    prefs.edit().putInt(KEY_QUALITY, quality).apply()
    _settings.update { it.copy(preferredQuality = quality) }
  }

  fun setAutoPlayNextEpisode(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_AUTO_NEXT, enabled).apply()
    _settings.update { it.copy(autoPlayNextEpisode = enabled) }
  }

  fun setAutoLoadSubtitles(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_AUTO_SUBS, enabled).apply()
    _settings.update { it.copy(autoLoadSubtitles = enabled) }
  }

  fun setDefaultPlaybackSpeed(speed: Float) {
    prefs.edit().putFloat(KEY_SPEED, speed).apply()
    _settings.update { it.copy(defaultPlaybackSpeed = speed) }
  }

  fun setAllowMeteredDownloads(allowed: Boolean) {
    prefs.edit().putBoolean(KEY_METERED_DL, allowed).apply()
    _settings.update { it.copy(allowMeteredDownloads = allowed) }
  }

  fun setAllowRoamingDownloads(allowed: Boolean) {
    prefs.edit().putBoolean(KEY_ROAMING_DL, allowed).apply()
    _settings.update { it.copy(allowRoamingDownloads = allowed) }
  }

  fun setIncludeSubtitlesInBatch(include: Boolean) {
    prefs.edit().putBoolean(KEY_BATCH_SUBS, include).apply()
    _settings.update { it.copy(includeSubtitlesInBatch = include) }
  }

  fun setStorageLocation(location: DownloadStorageLocation) {
    prefs.edit().putString(KEY_STORAGE_LOCATION, location.name).apply()
    _settings.update { it.copy(storageLocation = location) }
  }

  fun setEnableDownloadNotifications(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_NOTIF_DOWNLOADS, enabled).apply()
    _settings.update { it.copy(enableDownloadNotifications = enabled) }
  }

  fun setEnableReleaseNotifications(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_NOTIF_RELEASES, enabled).apply()
    _settings.update { it.copy(enableReleaseNotifications = enabled) }
  }

  fun setEnableTrendingNotifications(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_NOTIF_TRENDING, enabled).apply()
    _settings.update { it.copy(enableTrendingNotifications = enabled) }
  }

  fun markReleaseTagNotified(tagName: String) {
    prefs.edit().putString(KEY_LAST_NOTIFIED_TAG, tagName).apply()
    _settings.update { it.copy(lastNotifiedReleaseTag = tagName) }
  }

  fun setGithubRepo(repo: String) {
    val finalRepo = AppSettings.normalizeRepoSlug(repo)
    prefs.edit().putString(KEY_GITHUB_REPO, finalRepo).apply()
    _settings.update { it.copy(githubRepo = finalRepo) }
  }

  fun setSkippedSignIn(skipped: Boolean) {
    prefs.edit().putBoolean(KEY_SKIPPED_SIGN_IN, skipped).apply()
    _settings.update { it.copy(skippedSignIn = skipped) }
  }

  fun setAutoCheckUpdates(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
    _settings.update { it.copy(autoCheckUpdates = enabled) }
  }

  fun markUpdateCheckedNow(nowMs: Long = System.currentTimeMillis()) {
    prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MS, nowMs).apply()
    _settings.update { it.copy(lastUpdateCheckMs = nowMs) }
  }

  fun shouldAutoCheckUpdates(
    nowMs: Long = System.currentTimeMillis(),
    cooldownMs: Long = AppSettings.UPDATE_CHECK_COOLDOWN_MS,
  ): Boolean {
    val cur = _settings.value
    if (!cur.autoCheckUpdates) return false
    if (cur.lastUpdateCheckMs <= 0L) return true
    return (nowMs - cur.lastUpdateCheckMs) >= cooldownMs
  }

  fun dismissReleaseDialogForTag(tagName: String) {
    prefs.edit().putString(KEY_DISMISSED_RELEASE_TAG, tagName).apply()
    _settings.update { it.copy(dismissedReleaseTag = tagName) }
  }

  fun saveCachedReleaseJson(json: String) {
    prefs.edit().putString(KEY_CACHED_RELEASE_JSON, json).apply()
  }

  fun getCachedReleaseJson(): String? =
    prefs.getString(KEY_CACHED_RELEASE_JSON, null)?.takeIf { it.isNotBlank() }

  fun setCacheBudgetMb(budgetMb: Int) {
    val normalized = MediaResourceCacheManager.normalizeBudgetMb(budgetMb)
    prefs.edit().putInt(KEY_CACHE_BUDGET_MB, normalized).apply()
    _settings.update { it.copy(cacheBudgetMb = normalized) }
  }

  fun addRecentSearch(query: String) {
    val clean = query.trim()
    if (clean.length < 2) return
    val next =
      (listOf(clean) + _settings.value.recentSearches.filterNot { it.equals(clean, true) })
        .take(AppSettings.MAX_RECENT_SEARCHES)
    persistRecentSearches(next)
    _settings.update { it.copy(recentSearches = next) }
  }

  fun removeRecentSearch(query: String) {
    val next = _settings.value.recentSearches.filterNot { it.equals(query, true) }
    persistRecentSearches(next)
    _settings.update { it.copy(recentSearches = next) }
  }

  fun clearRecentSearches() {
    persistRecentSearches(emptyList())
    _settings.update { it.copy(recentSearches = emptyList()) }
  }

  fun setSubtitleFontScale(scale: Float) {
    val bounded = scale.coerceIn(0.75f, 1.8f)
    prefs.edit().putFloat(KEY_SUBTITLE_FONT_SCALE, bounded).apply()
    _settings.update { it.copy(subtitleFontScale = bounded) }
  }

  fun setSubtitleTextColorArgb(argb: Long) {
    prefs.edit().putLong(KEY_SUBTITLE_TEXT_COLOR, argb).apply()
    _settings.update { it.copy(subtitleTextColorArgb = argb) }
  }

  fun setSubtitleBgOpacity(opacity: Float) {
    val bounded = opacity.coerceIn(0f, 1f)
    prefs.edit().putFloat(KEY_SUBTITLE_BG_OPACITY, bounded).apply()
    _settings.update { it.copy(subtitleBgOpacity = bounded) }
  }

  fun setSubtitleOffsetMs(offsetMs: Long) {
    val bounded = offsetMs.coerceIn(-15_000L, 15_000L)
    prefs.edit().putLong(KEY_SUBTITLE_OFFSET_MS, bounded).apply()
    _settings.update { it.copy(subtitleOffsetMs = bounded) }
  }

  fun setReducedMotion(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
    _settings.update { it.copy(reducedMotion = enabled) }
  }

  private companion object {
    const val KEY_THEME = "theme_mode"
    const val KEY_QUALITY = "preferred_quality"
    const val KEY_AUTO_NEXT = "auto_play_next"
    const val KEY_AUTO_SUBS = "auto_load_subs"
    const val KEY_SPEED = "default_speed"
    const val KEY_METERED_DL = "allow_metered_dl"
    const val KEY_ROAMING_DL = "allow_roaming_dl"
    const val KEY_BATCH_SUBS = "include_batch_subs"
    const val KEY_STORAGE_LOCATION = "download_storage_location"
    const val KEY_NOTIF_DOWNLOADS = "notif_downloads"
    const val KEY_NOTIF_RELEASES = "notif_releases"
    const val KEY_NOTIF_TRENDING = "notif_trending"
    const val KEY_LAST_NOTIFIED_TAG = "last_notified_tag"
    const val KEY_GITHUB_REPO = "github_repo"
    const val KEY_SKIPPED_SIGN_IN = "skipped_sign_in"
    const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
    const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
    const val KEY_DISMISSED_RELEASE_TAG = "dismissed_release_tag"
    const val KEY_CACHED_RELEASE_JSON = "cached_release_json"
    const val KEY_CACHE_BUDGET_MB = "cache_budget_mb"
    const val KEY_RECENT_SEARCHES = "recent_searches_json"
    const val KEY_SUBTITLE_FONT_SCALE = "subtitle_font_scale"
    const val KEY_SUBTITLE_TEXT_COLOR = "subtitle_text_color"
    const val KEY_SUBTITLE_BG_OPACITY = "subtitle_bg_opacity"
    const val KEY_SUBTITLE_OFFSET_MS = "subtitle_offset_ms"
    const val KEY_REDUCED_MOTION = "reduced_motion"
  }
}
