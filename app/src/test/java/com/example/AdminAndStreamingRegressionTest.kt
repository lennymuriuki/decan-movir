package com.example

import com.example.data.admin.AdminAccess
import com.example.data.cache.MediaResourceCacheManager
import com.example.data.remote.moviebox.MovieBoxEngine
import com.example.util.MediaExportHelper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AdminAndStreamingRegressionTest {

  @Test
  fun parseWebDownloadsJson_skipsVipLockedAndPropagatesRefererAndCaptions() {
    val engine = MovieBoxEngine()
    val payload =
      JSONObject(
        """
        {
          "code": 0,
          "data": {
            "downloads": [
              {"id": "1", "resolution": 1080, "url": "", "vipLocked": true, "size": "999999"},
              {"id": "2", "resolution": 480, "url": "https://bcdnw.hakunaymatata.com/test_480.mp4", "vipLocked": false, "size": "250000000"},
              {"id": "3", "resolution": 360, "url": "https://bcdnw.hakunaymatata.com/test_360.mp4", "vipLocked": false, "size": "150000000"}
            ],
            "captions": [
              {"id": "c1", "lan": "en", "lanName": "English", "url": "https://cdn.example.com/en.srt"}
            ]
          }
        }
        """.trimIndent()
      )

    val (hasDirect, streams) =
      engine.parseWebDownloadsJson(
        domain = "https://123moviesfree.club",
        root = payload,
        subjectId = "8906247916759695608",
        season = 0,
        episode = 0,
      )

    assertTrue("Expected direct playable stream", hasDirect)
    assertEquals(2, streams.size)
    assertTrue(streams.all { it.isPlayableDirect })
    assertEquals("https://123moviesfree.club/", streams.first().headers["Referer"])
    assertEquals("480p", streams.first().quality)
  }

  @Test
  fun parseSeasonsFromHtml_extractsSeasonEpisodeCounts() {
    val engine = MovieBoxEngine()
    val html =
      """
      <html><script>window.__NUXT__={"seasons":[{"se":1,"maxEp":10},{"se":2,"maxEp":8}]}</script></html>
      """.trimIndent()
    val detail = engine.parseSeasonsFromHtml(html, "1234567890", "reacher-abc123")
    assertNotNull(detail)
    assertEquals(2, detail!!.seasons.size)
    assertEquals(1, detail.seasons[0].season)
    assertEquals(10, detail.seasons[0].episodeCount)
    assertEquals(2, detail.seasons[1].season)
    assertEquals(8, detail.seasons[1].episodeCount)
  }

  @Test
  fun cacheBudget_defaultsTo60MbAndPreserves60MbOption() {
    assertEquals(60, MediaResourceCacheManager.DEFAULT_CACHE_BUDGET_MB)
    assertTrue(60 in MediaResourceCacheManager.ALLOWED_BUDGET_MB_OPTIONS)
    assertEquals(60, MediaResourceCacheManager.normalizeBudgetMb(60))
    assertEquals(60, MediaResourceCacheManager.normalizeBudgetMb(10))
  }

  @Test
  fun adminAccess_strictlyGatesToVerifiedOwnerEmails() {
    assertTrue(AdminAccess.isAdminEmail("lennymuriuki7@gmail.com", isEmailVerified = true))
    assertTrue(AdminAccess.isAdminEmail("LENNYMURIUKI7@GMAIL.COM", isEmailVerified = true))
    assertTrue(AdminAccess.isAdminEmail("lennymuriuki4@gmail.com", isEmailVerified = true))
    assertTrue(AdminAccess.isAdminEmail("LENNYMURIUKI4@GMAIL.COM", isEmailVerified = true))
    assertFalse(AdminAccess.isAdminEmail("lennymuriuki7@gmail.com", isEmailVerified = false))
    assertFalse(AdminAccess.isAdminEmail("lennymuriuki4@gmail.com", isEmailVerified = false))
    assertFalse(AdminAccess.isAdminEmail("viewer@example.com", isEmailVerified = true))
    assertFalse(AdminAccess.isAdminEmail(null, isEmailVerified = true))
  }

  @Test
  fun mediaExportHelper_sanitizesFilenameAndExtension() {
    assertEquals(
      "Avatar_Way_of_Water.mp4",
      MediaExportHelper.buildSuggestedExportFilename(
        title = "Avatar: Way of Water!",
        uriString = "content://media/external/video/media/42",
        mimeType = "video/mp4",
      ),
    )
    assertEquals(
      "Breaking_Bad_S01E01.mkv",
      MediaExportHelper.buildSuggestedExportFilename(
        title = "Breaking Bad S01E01",
        uriString = "file:///data/app/bb.mkv",
        mimeType = "video/x-matroska",
      ),
    )
  }
}
