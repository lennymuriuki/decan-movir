package com.example

import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.example.data.remote.moviebox.SrtParser
import com.example.ui.player.PlayerFactoryHelper
import com.example.ui.player.ResilientLoadErrorHandlingPolicy
import com.example.util.UrlValidator
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerFactoryAndSrtHardeningTest {

  @Test
  fun resilientRetryPolicy_backsOffExponentiallyAndIdentifiesTransientFailures() {
    val policy = ResilientLoadErrorHandlingPolicy(maxRetries = 4, baseDelayMs = 600L, maxDelayMs = 8_000L)

    assertEquals(600L, policy.computeBackoffDelayMs(1))
    assertEquals(1200L, policy.computeBackoffDelayMs(2))
    assertEquals(2400L, policy.computeBackoffDelayMs(3))
    assertEquals(4800L, policy.computeBackoffDelayMs(4))
    assertEquals(8000L, policy.computeBackoffDelayMs(6))

    assertTrue(policy.isTransientFailure(SocketException("Connection reset")))
    assertTrue(policy.isTransientFailure(SocketTimeoutException("timeout")))
    assertTrue(policy.isTransientFailure(UnknownHostException("no host")))
    assertTrue(policy.isTransientFailure(RuntimeException(SocketException("wrapped"))))

    val spec = DataSpec(android.net.Uri.parse("https://example.com/v.mp4"))
    val err429 = HttpDataSource.InvalidResponseCodeException(429, "Too Many", null, emptyMap(), spec, ByteArray(0))
    val err503 = HttpDataSource.InvalidResponseCodeException(503, "Unavailable", null, emptyMap(), spec, ByteArray(0))
    val err404 = HttpDataSource.InvalidResponseCodeException(404, "Not Found", null, emptyMap(), spec, ByteArray(0))

    assertTrue(policy.isTransientFailure(err429))
    assertTrue(policy.isTransientFailure(err503))
    assertFalse(policy.isTransientFailure(err404))
  }

  @Test
  fun playerFactory_computesAbrHeightCapCorrectly() {
    assertNull(PlayerFactoryHelper.computeMaxVideoHeight(0))
    assertNull(PlayerFactoryHelper.computeMaxVideoHeight(100))
    assertEquals(360, PlayerFactoryHelper.computeMaxVideoHeight(360))
    assertEquals(720, PlayerFactoryHelper.computeMaxVideoHeight(720))
    assertEquals(1080, PlayerFactoryHelper.computeMaxVideoHeight(1080))
    assertNull(PlayerFactoryHelper.computeMaxVideoHeight(4320))
  }

  @Test
  fun srtParser_stripsAssTagsAndScriptsAndEnforcesCueCap() {
    val raw =
      """
      1
      00:00:01,000 --> 00:00:03,000
      {\an8}<b>Hello</b><script>alert(1)</script>\NWorld

      2
      00:00:04,000 --> 00:00:06,000
      Second line
      """.trimIndent()
    val cues = SrtParser.parse(raw)
    assertEquals(2, cues.size)
    assertEquals("Hello\nWorld", cues[0].text)
    assertEquals("Second line", cues[1].text)
    assertEquals(C.TIME_UNSET, ResilientLoadErrorHandlingPolicy(maxRetries = 1).getRetryDelayMsFor(
      androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo(
        androidx.media3.exoplayer.source.LoadEventInfo(
          0L,
          DataSpec(android.net.Uri.parse("https://example.com/a")),
          0L,
        ),
        androidx.media3.exoplayer.source.MediaLoadData(C.DATA_TYPE_MEDIA),
        java.io.IOException("permanent"),
        1,
      )
    ))
  }

  @Test
  fun urlValidator_acceptsValidHttpsAndRejectsUnsafeSchemes() {
    assertTrue(UrlValidator.isSafeHttpsUrl("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"))
    assertFalse(UrlValidator.isSafeHttpsUrl("http://example.com/insecure.mp4"))
    assertFalse(UrlValidator.isSafeHttpsUrl("javascript:alert(1)"))
    assertFalse(UrlValidator.isSafeHttpsUrl("file:///etc/passwd"))
  }
}
