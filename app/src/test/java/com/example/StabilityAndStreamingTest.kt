package com.example

import android.app.DownloadManager
import android.content.Context
import androidx.media3.common.PlaybackException
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.DownloadTaskInfo
import com.example.data.download.DownloadWorker
import com.example.data.download.StreamDownloadManager
import com.example.data.download.WorkDownloadRecord
import com.example.data.download.WorkDownloadStore
import com.example.data.remote.moviebox.MovieBoxCrypto
import com.example.data.remote.moviebox.MovieBoxEngine
import com.example.data.settings.DownloadStorageLocation
import com.example.ui.player.PlayerFactoryHelper
import com.example.util.AppCrashLogStore
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StabilityAndStreamingTest {

  @Test
  fun crashLogStore_sanitizesPiiAndIncludesDeviceDiagnostics() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    AppCrashLogStore.clear()
    val raw =
      "User jane@example.com users/abc123 Bearer secretTok999 token=xyz123 cookie=CloudFront-Signature=abc; Cookie: sid=999"
    val sanitized = AppCrashLogStore.sanitizeMessage(raw)
    assertFalse(sanitized.contains("jane@example.com"))
    assertFalse(sanitized.contains("abc123"))
    assertFalse(sanitized.contains("secretTok999"))
    assertFalse(sanitized.contains("xyz123"))
    assertFalse(sanitized.contains("sid=999"))
    assertTrue(sanitized.contains("{email}"))
    assertTrue(sanitized.contains("users/{uid}"))
    assertTrue(sanitized.contains("Bearer {token}"))

    AppCrashLogStore.recordThrowable(
      tag = "TestTag",
      throwable = IllegalStateException("token=supersecret boom"),
      contextMessage = "During playback",
    )
    val report = AppCrashLogStore.exportDiagnosticReport(ctx)
    assertTrue(report.contains("Device:"))
    assertTrue(report.contains("Android:"))
    assertTrue(report.contains("ABIs:"))
    assertTrue(report.contains("RAM:"))
    assertTrue(report.contains("IllegalStateException"))
    assertFalse(report.contains("supersecret"))
  }

  @Test
  fun movieBoxEngine_guardsHtmlAndParsesWebFallbacks() {
    val engine = MovieBoxEngine()
    assertNull(engine.safeParseJsonObject("<!DOCTYPE html><html>error</html>"))
    assertNotNull(engine.safeParseJsonObject("""{"code":200,"data":{}}"""))

    // Trending web fallback uses data.subjectList
    val trendingJson =
      JSONObject().apply {
        put(
          "data",
          JSONObject().apply {
            put(
              "subjectList",
              JSONArray().apply {
                put(
                  JSONObject().apply {
                    put("subjectId", "101")
                    put("title", "Sample Thriller")
                    put("subjectType", 1)
                    put("genre", "Thriller, Action")
                    put("detailPath", "sample-thriller-101")
                  }
                )
              },
            )
          },
        )
      }
    val ranked = engine.parseTrendingSubjectsJson(trendingJson, page = 1, perPage = 10)
    assertEquals(1, ranked.size)
    assertEquals("Sample Thriller", ranked[0].title)
    assertEquals(1, ranked[0].rankPosition)
    assertEquals("sample-thriller-101", ranked[0].detailPath)

    // Web detail fallback parses subject + resource.seasons
    val detailJson =
      JSONObject().apply {
        put(
          "data",
          JSONObject().apply {
            put(
              "subject",
              JSONObject().apply {
                put("subjectId", "202")
                put("title", "Sample Series")
                put("subjectType", 2)
                put("genre", "Drama")
                put("detailPath", "sample-series-202")
              },
            )
            put(
              "resource",
              JSONObject().apply {
                put(
                  "seasons",
                  JSONArray().apply {
                    put(
                      JSONObject().apply {
                        put("se", 1)
                        put("maxEp", 8)
                        put("resolutions", JSONArray(listOf(480, 720, 1080)))
                      }
                    )
                  },
                )
              },
            )
          },
        )
      }
    val detail = engine.parseWebDetailJson(detailJson, "202", "sample-series-202")
    assertNotNull(detail)
    assertEquals(1, detail!!.seasons.size)
    assertEquals(8, detail.seasons[0].episodeCount)
  }

  @Test
  fun movieBoxEngine_keepsDirectMp4AndPropagatesCookies() {
    val engine = MovieBoxEngine()
    val signCookie = "Edge-Cache-Cookie=urlprefix=aHR0cHM6Ly9jZG4uZXhhbXBsZS5jb20vdmlkZW8=;sig=123"
    val nativeData =
      JSONObject().apply {
        put(
          "streams",
          JSONArray().apply {
            put(
              JSONObject().apply {
                put("id", "st_99")
                put("url", "https://cdn.example.com/movie.mp4")
                put("format", "MP4")
                put("resolutions", "720")
                put("size", 104_857_600L)
                put("signCookie", signCookie)
              }
            )
          },
        )
      }
    val nativeStreams = engine.parseNativeStreamsJson(nativeData, "99", 0, 0)
    assertEquals(2, nativeStreams.size)
    assertTrue(nativeStreams.any { it.isPlayableDirect && it.url == "https://cdn.example.com/movie.mp4" })
    assertTrue(nativeStreams.any { !it.isPlayableDirect && it.url.endsWith("/index.mpd") })

    val webData =
      JSONObject().apply {
        put(
          "data",
          JSONObject().apply {
            put(
              "streams",
              JSONArray().apply {
                put(
                  JSONObject().apply {
                    put("id", "web_st_1")
                    put("url", "https://bcdnxw.example.com/direct.mp4")
                    put("format", "MP4")
                    put("resolutions", "1080")
                    put("signCookie", "raw_cookie=1")
                  }
                )
              },
            )
          },
        )
      }
    val (hasDirect, webStreams) =
      engine.parseWebStreamsJson("https://123moviesfree.club", webData, "99", 0, 0)
    assertTrue(hasDirect)
    assertEquals(1, webStreams.size)
    assertEquals("raw_cookie=1", webStreams[0].cookie)
    assertEquals(MovieBoxCrypto.WEB_USER_AGENT, webStreams[0].headers["User-Agent"])
    assertEquals("https://123moviesfree.club/", webStreams[0].headers["Referer"])
  }

  @Test
  fun playerFactoryHelper_mergesCookieAndUpgradesUserAgentAndClassifiesErrors() {
    val merged =
      PlayerFactoryHelper.mergePlaybackHeaders(
        headers = mapOf("User-Agent" to "Mozilla/5.0", "Referer" to "https://123moviesfree.club/"),
        cookie = "Edge-Cache-Cookie=abc",
      )
    assertEquals(MovieBoxCrypto.WEB_USER_AGENT, merged["User-Agent"])
    assertEquals("https://123moviesfree.club/", merged["Referer"])
    assertEquals("Edge-Cache-Cookie=abc", merged["Cookie"])

    val lowRamBuf = PlayerFactoryHelper.computeBufferDurationsMs(isLowRam = true)
    val normalBuf = PlayerFactoryHelper.computeBufferDurationsMs(isLowRam = false)
    assertTrue(lowRamBuf[1] < normalBuf[1])

    val decoderInfo =
      PlayerFactoryHelper.classifyPlaybackErrorCode(
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        "OMX init failed",
      )
    assertTrue(decoderInfo.isDecoderError)
    assertTrue(decoderInfo.isRetryable)

    val expiredInfo =
      PlayerFactoryHelper.classifyPlaybackErrorCode(
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        "Response code: 403",
      )
    assertFalse(expiredInfo.isDecoderError)
    assertTrue(expiredInfo.userMessage.contains("expired", ignoreCase = true))
  }

  @Test
  fun downloadWorker_parsesContentRangeAndRejectsInvalidContentTypes() {
    assertEquals(
      279_209_997L,
      DownloadWorker.parseTotalBytesFromHeaders("bytes 0-4095/279209997", 4096L, 0L),
    )
    assertEquals(
      10_000L,
      DownloadWorker.parseTotalBytesFromHeaders(null, 6_000L, 4_000L),
    )
    assertTrue(DownloadWorker.isInvalidMediaContentType("text/html; charset=utf-8", "video/mp4"))
    assertTrue(DownloadWorker.isInvalidMediaContentType("application/json", "video/mp4"))
    assertFalse(DownloadWorker.isInvalidMediaContentType("video/mp4", "video/mp4"))
    assertFalse(DownloadWorker.isInvalidMediaContentType("application/octet-stream", "video/mp4"))
  }

  @Test
  fun streamDownloadManager_detectsDuplicatesAndMissingLocalFiles() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val existingFile = File(ctx.cacheDir, "existing_test_video.mp4").apply {
      writeBytes(byteArrayOf(1, 2, 3, 4))
    }
    val taskId = WorkDownloadStore.nextTaskId(ctx)
    val task =
      DownloadTaskInfo(
        id = taskId,
        title = "Inception (1080p)",
        description = "Decan Movie • MP4",
        status = DownloadManager.STATUS_SUCCESSFUL,
        statusLabel = "Completed",
        reasonHint = null,
        bytesDownloaded = 4L,
        totalBytes = 4L,
        progressFraction = 1f,
        localUri = "file://${existingFile.absolutePath}",
        mimeType = "video/mp4",
        folderName = "Inception",
        movieId = "mbox_999",
        qualityLabel = "1080p",
        isWorkManaged = true,
      )
    WorkDownloadStore.saveRecord(
      ctx,
      WorkDownloadRecord(
        task = task,
        url = "https://cdn.example.com/inception_1080.mp4",
        storageLocation = DownloadStorageLocation.APP_PRIVATE,
        allowMetered = true,
        allowRoaming = false,
      ),
    )

    assertTrue(StreamDownloadManager.verifyLocalFileExists(task))
    val dup =
      StreamDownloadManager.findDuplicateTask(
        context = ctx,
        url = "https://cdn.example.com/inception_1080.mp4",
        folderName = "Inception",
        movieId = "mbox_999",
        season = 0,
        episode = 0,
        qualityLabel = "1080p",
        isSubtitle = false,
      )
    assertNotNull(dup)
    assertEquals(taskId, dup!!.id)

    // Deleting the underlying file should cause verifyLocalFileExists to return false
    existingFile.delete()
    assertFalse(StreamDownloadManager.verifyLocalFileExists(task))
    WorkDownloadStore.setPausedByUser(ctx, taskId, true)
    assertTrue(WorkDownloadStore.isPausedByUser(ctx, taskId))
    WorkDownloadStore.setPausedByUser(ctx, taskId, false)
    assertFalse(WorkDownloadStore.isPausedByUser(ctx, taskId))
    WorkDownloadStore.remove(ctx, taskId)
  }
}
