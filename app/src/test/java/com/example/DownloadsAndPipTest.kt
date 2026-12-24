package com.example

import android.app.DownloadManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.DownloadTaskInfo
import com.example.data.download.OfflineSeriesHierarchy
import com.example.data.settings.DownloadStorageLocation
import com.example.data.settings.PlaybackProgressStore
import com.example.ui.components.PlayerControlsOverlay
import com.example.ui.components.PlayerOverlayState
import com.example.ui.navigation.OfflineLibraryNavState
import com.example.ui.navigation.OfflineLibraryTab
import com.example.ui.navigation.SavedScrollPosition
import com.example.ui.pip.PipSupport
import com.example.ui.screens.DownloadsScreen
import com.example.ui.theme.DecanMovieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

import com.example.data.model.Movie
import com.example.data.settings.AppSettings
import com.example.data.settings.ContinueWatchingEntry
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.formatHistoryTitle
import com.example.ui.viewmodel.LibraryFilter
import com.example.ui.viewmodel.LibraryUiState

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadsAndPipTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun playbackProgressStore_tracksDownloadWatchPercentAndFinishedState() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PlaybackProgressStore(context)

    // 23% watched of 100s
    store.saveProgress(
      movieId = "mbox_101",
      title = "Solo Leveling",
      posterUrl = "https://example.com/solo.jpg",
      mediaType = "Anime",
      season = 1,
      episode = 2,
      positionMs = 23_000L,
      durationMs = 100_000L,
      localUri = "file:///downloads/DecanMovie/Series/Solo_Leveling/Season_01/S01E02_Solo_Leveling_1080P.mp4",
    )

    val partial =
      store.findDownloadWatchProgress(
        movieId = "mbox_101",
        season = 1,
        episode = 2,
        localUri = "file:///downloads/DecanMovie/Series/Solo_Leveling/Season_01/S01E02_Solo_Leveling_1080P.mp4",
      )
    assertNotNull(partial)
    assertEquals(23, partial!!.percentWatched)
    assertTrue(partial.isInProgress)
    assertFalse(partial.isFinished)
    assertEquals("Continue Watching • 23% watched", partial.statusLabel)
    assertEquals(
      23_000L,
      store.getLocalProgress("file:///downloads/DecanMovie/Series/Solo_Leveling/Season_01/S01E02_Solo_Leveling_1080P.mp4"),
    )

    // 95% watched -> Finished, resume resets to 0L
    store.saveProgress(
      movieId = "mbox_101",
      title = "Solo Leveling",
      posterUrl = "https://example.com/solo.jpg",
      mediaType = "Anime",
      season = 1,
      episode = 3,
      positionMs = 95_000L,
      durationMs = 100_000L,
      localUri = "file:///downloads/DecanMovie/Series/Solo_Leveling/Season_01/S01E03_Solo_Leveling_1080P.mp4",
    )
    val finished =
      store.findDownloadWatchProgress(
        movieId = "mbox_101",
        season = 1,
        episode = 3,
      )
    assertNotNull(finished)
    assertTrue(finished!!.isFinished)
    assertEquals("Finished", finished.statusLabel)
    assertEquals(
      0L,
      store.getLocalProgress("file:///downloads/DecanMovie/Series/Solo_Leveling/Season_01/S01E03_Solo_Leveling_1080P.mp4"),
    )

    store.clearDownloadWatchProgress(movieId = "mbox_101", season = 1, episode = 2)
    assertNull(store.findDownloadWatchProgress(movieId = "mbox_101", season = 1, episode = 2))
  }

  @Test
  fun downloadsScreen_allowsFolderSelectionDeletionAndShowsLogoAndProgress() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PlaybackProgressStore(context)
    store.saveProgress(
      movieId = "mbox_99",
      title = "Attack on Titan",
      posterUrl = "",
      mediaType = "Anime",
      season = 1,
      episode = 1,
      positionMs = 23_000L,
      durationMs = 100_000L,
      localUri = "file:///tmp/S01E01_AoT.mp4",
    )

    val deletedIds = mutableListOf<Long>()
    val sampleTasks =
      listOf(
        DownloadTaskInfo(
          id = 11L,
          title = "Attack on Titan • S1E1 (1080P)",
          description = "Decan Movie",
          status = DownloadManager.STATUS_SUCCESSFUL,
          statusLabel = "Completed",
          reasonHint = null,
          bytesDownloaded = 150_000_000L,
          totalBytes = 150_000_000L,
          progressFraction = 1f,
          localUri = "file:///tmp/S01E01_AoT.mp4",
          mimeType = "video/mp4",
          folderName = "Attack_on_Titan",
          isSeriesFolder = true,
          seasonNumber = 1,
          episodeNumber = 1,
          movieId = "mbox_99",
          mediaType = "Anime",
          qualityLabel = "1080P",
        ),
        DownloadTaskInfo(
          id = 12L,
          title = "Inception (1080P)",
          description = "Decan Movie",
          status = DownloadManager.STATUS_SUCCESSFUL,
          statusLabel = "Completed",
          reasonHint = null,
          bytesDownloaded = 400_000_000L,
          totalBytes = 400_000_000L,
          progressFraction = 1f,
          localUri = "file:///tmp/Inception.mp4",
          mimeType = "video/mp4",
          folderName = "Inception",
          isSeriesFolder = false,
          movieId = "mbox_88",
          mediaType = "Movie",
          qualityLabel = "1080P",
        ),
      )
    val forYou =
      listOf(
        Movie(
          id = "fy_1",
          trackId = 500L,
          title = "Lioness",
          director = "Taylor Sheridan",
          genre = "Action",
          releaseYear = "2024",
          releaseDateLabel = "2024",
          posterUrl = "",
          backdropUrl = "",
          previewUrl = null,
          synopsis = "Action thriller.",
          runtimeMinutes = 50,
          contentRating = "TV-MA",
        )
      )

    composeTestRule.setContent {
      DecanMovieTheme {
        DownloadsScreen(
          storageLocation = DownloadStorageLocation.PUBLIC_DOWNLOADS,
          progressStore = store,
          previewTasks = sampleTasks,
          forYouMovies = forYou,
          onRemoveDownloads = { ids ->
            deletedIds.addAll(ids)
            ids.size
          },
          onExploreMovies = {},
          onNotify = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    // Decan brand logo, Downloads header, and 23% watch summary displayed in folders view
    composeTestRule.onNodeWithTag("downloads_brand_logo").assertIsDisplayed()
    composeTestRule.onNodeWithText("Downloads").assertIsDisplayed()
    composeTestRule.onNodeWithText("Continue Watching • S01E01 • 23% watched").assertIsDisplayed()

    // Enter multi-select mode right from Folders view
    composeTestRule.onNodeWithTag("downloads_select_mode_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("downloads_selection_bar").assertIsDisplayed()

    // Select the Attack_on_Titan folder and delete it
    composeTestRule.onNodeWithTag("downloads_list")
      .performScrollToNode(hasTestTag("folder_checkbox_series_Attack_on_Titan"))
    composeTestRule.onNodeWithTag("folder_checkbox_series_Attack_on_Titan").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("downloads_delete_selected_button").performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf(11L), deletedIds)
  }

  @Test
  fun settingsScreen_displaysMovedHubMenuRowsAndCleansHexHistoryTitle() {
    assertEquals("Local Video", formatHistoryTitle("01cd4bae163ecfd4f6352d2a7b89c123"))
    assertEquals("Reacher", formatHistoryTitle("Reacher"))

    var selectedFilterResult: LibraryFilter? = null
    var notificationsOpened = false
    val cw =
      listOf(
        ContinueWatchingEntry(
          movieId = "m10",
          title = "01cd4bae163ecfd4f6352d2a7b89c123",
          posterUrl = "",
          mediaType = "Movie",
          season = 0,
          episode = 0,
          positionMs = 40_000L,
          durationMs = 100_000L,
          updatedAt = 1000L,
        )
      )
    composeTestRule.setContent {
      DecanMovieTheme {
        SettingsScreen(
          appSettings = AppSettings(),
          isFirebaseConfigured = false,
          isSignedIn = true,
          userDisplayName = "Decan Fan",
          userEmail = "fan@decan.app",
          userPhotoUrl = null,
          savedWatchlistCount = 3,
          savedLikesCount = 1,
          continueWatching = cw,
          unreadNotifications = 2,
          onOpenLibraryFilter = { selectedFilterResult = it },
          onOpenNotifications = { notificationsOpened = true },
          onSignOut = {},
          onAuthSuccess = {},
          onSetThemeMode = {},
          onSetPreferredQuality = {},
          onSetAutoPlayNext = {},
          onSetAutoLoadSubtitles = {},
          onSetDefaultPlaybackSpeed = {},
          onSetAllowMeteredDownloads = {},
          onSetIncludeSubtitlesInBatch = {},
          onSetEnableDownloadNotifications = {},
          onSetEnableTrendingNotifications = {},
          onSendTestNotification = {},
          onNotify = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_library_hub_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_my_list").assertIsDisplayed().performClick()
    assertEquals(LibraryFilter.WATCHLIST, selectedFilterResult)

    composeTestRule.onNodeWithTag("settings_hub_my_likes").assertIsDisplayed().performClick()
    assertEquals(LibraryFilter.FAVORITES, selectedFilterResult)

    composeTestRule.onNodeWithTag("settings_hub_messages").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(notificationsOpened)
    composeTestRule.onNodeWithTag("settings_hub_watch_history").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Local Video", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_community").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun pipSupport_clampsAspectRatioAndOverlayShowsPipButton() {
    val wide = PipSupport.computeSafeAspectRatio(4000, 1000)
    assertTrue(wide.toFloat() in 0.45f..2.35f)
    val tall = PipSupport.computeSafeAspectRatio(400, 2000)
    assertTrue(tall.toFloat() in 0.45f..2.35f)

    var pipClicked = false
    val state =
      PlayerOverlayState(
        title = "Inception",
        subtitleLine = "1080P",
        isPlaying = true,
        isBuffering = false,
        isLoadingMedia = false,
        isFullscreen = false,
        isLocked = false,
        controlsVisible = true,
        zoomFill = false,
        hasPlaybackUrl = true,
        canGoPrevious = false,
        canGoNext = false,
        canDownload = true,
        ccActive = false,
        currentPositionMs = 5_000L,
        durationMs = 100_000L,
        bufferedFraction = 0.5f,
        volume = 0.8f,
        isMuted = false,
        activeCaptionText = null,
        seekFeedbackText = null,
        upNextSeconds = null,
        gestureHudType = null,
        gestureHudFraction = 0f,
        canEnterPip = true,
      )
    composeTestRule.setContent {
      DecanMovieTheme {
        PlayerControlsOverlay(
          state = state,
          onBack = {},
          onPlayPause = {},
          onPrevious = {},
          onNext = {},
          onSeekBy = {},
          onSeekTo = {},
          onToggleMute = {},
          onVolumeChange = {},
          onToggleFullscreen = {},
          onToggleLock = {},
          onToggleZoomFill = {},
          onOpenSubtitles = {},
          onOpenSettings = {},
          onOpenDownload = {},
          onOpenExternal = {},
          onPlayNextNow = {},
          onDismissUpNext = {},
          onControlInteraction = {},
          onEnterPip = { pipClicked = true },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("player_pip_button").assertIsDisplayed().performClick()
    assertTrue(pipClicked)
  }

  @Test
  fun offlineSeriesHierarchy_buildsSeasonsEpisodesAndNextPreviousNavigation() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PlaybackProgressStore(context)
    store.saveProgress(
      movieId = "mbox_200",
      title = "Locke & Key",
      posterUrl = "",
      mediaType = "Series",
      season = 2,
      episode = 1,
      positionMs = 95_000L,
      durationMs = 100_000L,
      localUri = "file:///tmp/Locke_S02E01.mp4",
    )

    fun epTask(id: Long, se: Int, ep: Int) =
      DownloadTaskInfo(
        id = id,
        title = "Locke & Key • S${se}E${ep} (1080P)",
        description = "Decan Movie",
        status = DownloadManager.STATUS_SUCCESSFUL,
        statusLabel = "Completed",
        reasonHint = null,
        bytesDownloaded = 250_000_000L,
        totalBytes = 250_000_000L,
        progressFraction = 1f,
        localUri = "file:///tmp/Locke_S0${se}E0${ep}.mp4",
        mimeType = "video/mp4",
        folderName = "Locke_and_Key",
        isSeriesFolder = true,
        seasonNumber = se,
        episodeNumber = ep,
        movieId = "mbox_200",
        mediaType = "Series",
        qualityLabel = "1080P",
      )

    val tasks = listOf(epTask(1L, 1, 1), epTask(2L, 1, 2), epTask(3L, 2, 1), epTask(4L, 2, 4))
    val seriesList = OfflineSeriesHierarchy.buildSeriesHierarchy(tasks)
    assertEquals(1, seriesList.size)
    val locke = seriesList.first()
    assertEquals(2, locke.seasons.size)
    assertEquals(1, locke.seasons[0].seasonNumber)
    assertEquals(2, locke.seasons[1].seasonNumber)
    assertEquals(listOf(1, 4), locke.seasons[1].episodes.map { it.episodeNumber })

    val crossSeasonNext = OfflineSeriesHierarchy.findNextEpisode(locke, currentSeason = 1, currentEpisode = 2)
    assertNotNull(crossSeasonNext)
    assertEquals(2, crossSeasonNext!!.seasonNumber)
    assertEquals(1, crossSeasonNext.episodeNumber)

    val prevFromS2E4 = OfflineSeriesHierarchy.findPreviousEpisode(locke, currentSeason = 2, currentEpisode = 4)
    assertNotNull(prevFromS2E4)
    assertEquals(2, prevFromS2E4!!.seasonNumber)
    assertEquals(1, prevFromS2E4.episodeNumber)

    // S02E01 is finished, so Continue Watching recommends S02E04
    val continueEp = OfflineSeriesHierarchy.findContinueWatchingEpisode(locke, store.downloadProgressMap.value)
    assertNotNull(continueEp)
    assertEquals(2, continueEp!!.seasonNumber)
    assertEquals(4, continueEp.episodeNumber)
  }

  @Test
  fun offlineLibraryNavState_preservesSeriesSeasonEpisodeAndScrollPosition() {
    val navState = OfflineLibraryNavState(initialTab = OfflineLibraryTab.TV_SERIES)
    navState.openSeries("series_Locke_and_Key", initialSeason = 1)
    navState.selectSeasonForSeries("series_Locke_and_Key", 2)
    navState.markPlayingEpisode("Locke_and_Key_s2_e4_4", "file:///tmp/Locke_S02E04.mp4")
    navState.offlineSearchQuery = "Locke"
    val scrollKey = navState.currentScrollKey()
    assertEquals("series_series_Locke_and_Key_s2", scrollKey)
    navState.saveScroll(scrollKey, index = 3, offset = 140)

    assertEquals(OfflineLibraryTab.TV_SERIES, navState.selectedTab)
    assertEquals("series_Locke_and_Key", navState.openSeriesKey)
    assertEquals(2, navState.seasonForSeries("series_Locke_and_Key"))
    assertEquals("file:///tmp/Locke_S02E04.mp4", navState.selectedEpisodeUri)
    assertEquals("Locke", navState.offlineSearchQuery)
    assertEquals(SavedScrollPosition(3, 140), navState.getScroll(scrollKey))

    assertTrue(navState.navigateBackOneLevel())
    assertNull(navState.openSeriesKey)
  }
}
