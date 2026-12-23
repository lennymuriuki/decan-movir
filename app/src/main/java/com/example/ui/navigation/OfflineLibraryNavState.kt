package com.example.ui.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.local.PhoneVideoSortMode
import com.example.data.local.SafBreadcrumb

enum class OfflineLibraryTab(val label: String) {
  TV_SERIES("TV Series"),
  MOVIES("Movies"),
  PHONE_VIDEOS("Phone Videos"),
  ALL_FILES("All Files"),
}

data class SavedScrollPosition(
  val index: Int = 0,
  val offset: Int = 0,
)

@Stable
class OfflineLibraryNavState(
  initialTab: OfflineLibraryTab = OfflineLibraryTab.TV_SERIES,
) {
  var selectedTab by mutableStateOf(initialTab)
  var openSeriesKey by mutableStateOf<String?>(null)
  val selectedSeasonBySeries = mutableStateMapOf<String, Int>()
  var selectedEpisodeKey by mutableStateOf<String?>(null)
  var selectedEpisodeUri by mutableStateOf<String?>(null)

  var openMovieFolderExpanded by mutableStateOf(false)
  var activePhoneFolderId by mutableStateOf<String?>(null)
  var activePhoneFolderName by mutableStateOf<String?>(null)
  var safBreadcrumbs by mutableStateOf<List<SafBreadcrumb>>(emptyList())

  var phoneSearchQuery by mutableStateOf("")
  var phoneSortMode by mutableStateOf(PhoneVideoSortMode.DATE_DESC)
  var offlineSearchQuery by mutableStateOf("")

  private val scrollPositions = mutableMapOf<String, SavedScrollPosition>()

  fun currentScrollKey(): String =
    when {
      selectedTab == OfflineLibraryTab.TV_SERIES && openSeriesKey != null -> {
        val key = openSeriesKey.orEmpty()
        val s = selectedSeasonBySeries[key] ?: 1
        "series_${key}_s$s"
      }
      selectedTab == OfflineLibraryTab.PHONE_VIDEOS && safBreadcrumbs.isNotEmpty() -> {
        "saf_${safBreadcrumbs.last().documentId}"
      }
      selectedTab == OfflineLibraryTab.PHONE_VIDEOS && activePhoneFolderId != null -> {
        "phone_folder_${activePhoneFolderId}"
      }
      else -> "tab_${selectedTab.name}"
    }

  fun saveScroll(key: String, index: Int, offset: Int) {
    scrollPositions[key] = SavedScrollPosition(index = index, offset = offset)
  }

  fun getScroll(key: String): SavedScrollPosition = scrollPositions[key] ?: SavedScrollPosition()

  fun selectSeasonForSeries(seriesKey: String, seasonNumber: Int) {
    selectedSeasonBySeries[seriesKey] = seasonNumber
  }

  fun seasonForSeries(seriesKey: String, defaultSeason: Int = 1): Int =
    selectedSeasonBySeries[seriesKey] ?: defaultSeason

  fun openSeries(seriesKey: String, initialSeason: Int? = null) {
    openSeriesKey = seriesKey
    if (initialSeason != null && !selectedSeasonBySeries.containsKey(seriesKey)) {
      selectedSeasonBySeries[seriesKey] = initialSeason
    }
  }

  fun markPlayingEpisode(episodeKey: String?, episodeUri: String?) {
    selectedEpisodeKey = episodeKey
    selectedEpisodeUri = episodeUri
  }

  fun canNavigateBackInsideOffline(): Boolean =
    when (selectedTab) {
      OfflineLibraryTab.TV_SERIES -> openSeriesKey != null
      OfflineLibraryTab.PHONE_VIDEOS ->
        safBreadcrumbs.isNotEmpty() || activePhoneFolderId != null
      else -> false
    }

  fun navigateBackOneLevel(): Boolean {
    return when (selectedTab) {
      OfflineLibraryTab.TV_SERIES -> {
        if (openSeriesKey != null) {
          openSeriesKey = null
          true
        } else {
          false
        }
      }
      OfflineLibraryTab.PHONE_VIDEOS -> {
        when {
          safBreadcrumbs.size > 1 -> {
            safBreadcrumbs = safBreadcrumbs.dropLast(1)
            true
          }
          safBreadcrumbs.size == 1 -> {
            safBreadcrumbs = emptyList()
            true
          }
          activePhoneFolderId != null -> {
            activePhoneFolderId = null
            activePhoneFolderName = null
            true
          }
          else -> false
        }
      }
      else -> false
    }
  }
}
