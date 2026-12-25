package com.example.ui.player

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.example.DecanApplication
import com.example.data.remote.moviebox.MovieBoxCrypto
import com.example.util.AppCrashLogStore
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.min
import okhttp3.OkHttpClient

data class PlaybackErrorInfo(
  val userMessage: String,
  val isDecoderError: Boolean,
  val isRetryable: Boolean,
)

/**
 * Exponential backoff retry policy for transient mobile network drops
 * (SocketException, SocketTimeoutException, UnknownHostException, HTTP 429 / 5xx).
 */
@OptIn(UnstableApi::class)
class ResilientLoadErrorHandlingPolicy(
  private val maxRetries: Int = 4,
  private val baseDelayMs: Long = 600L,
  private val maxDelayMs: Long = 8_000L,
) : DefaultLoadErrorHandlingPolicy(maxRetries) {

  override fun getMinimumLoadableRetryCount(dataType: Int): Int = maxRetries

  override fun getRetryDelayMsFor(
    loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo,
  ): Long {
    val err = loadErrorInfo.exception
    if (!isTransientFailure(err)) {
      return C.TIME_UNSET
    }
    if (loadErrorInfo.errorCount > maxRetries) {
      return C.TIME_UNSET
    }
    return computeBackoffDelayMs(loadErrorInfo.errorCount)
  }

  internal fun computeBackoffDelayMs(errorCount: Int): Long {
    val shift = (errorCount - 1).coerceIn(0, 6)
    return min(maxDelayMs, baseDelayMs * (1L shl shift))
  }

  internal fun isTransientFailure(throwable: Throwable): Boolean {
    var cursor: Throwable? = throwable
    var depth = 0
    while (cursor != null && depth < 6) {
      if (cursor is HttpDataSource.InvalidResponseCodeException) {
        val code = cursor.responseCode
        return code == 429 || code in 500..599
      }
      if (
        cursor is SocketException ||
          cursor is SocketTimeoutException ||
          cursor is InterruptedIOException ||
          cursor is UnknownHostException
      ) {
        return true
      }
      cursor = cursor.cause
      depth++
    }
    return false
  }
}

/**
 * Safe wrapper around Android's LoudnessEnhancer for dialogue audio boost on quiet streams/files.
 */
class AudioBoostController {
  private var enhancer: LoudnessEnhancer? = null
  private var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET

  fun applyBoost(audioSessionId: Int, boostGainMb: Int) {
    if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
    val clamped = boostGainMb.coerceIn(0, 1500)
    runCatching {
      if (attachedSessionId != audioSessionId) {
        release()
        enhancer = LoudnessEnhancer(audioSessionId)
        attachedSessionId = audioSessionId
      }
      enhancer?.setTargetGain(clamped)
      enhancer?.enabled = clamped > 0
    }
  }

  fun release() {
    runCatching {
      enhancer?.enabled = false
      enhancer?.release()
    }
    enhancer = null
    attachedSessionId = C.AUDIO_SESSION_ID_UNSET
  }
}

@OptIn(UnstableApi::class)
object PlayerFactoryHelper {
  private const val CONNECT_TIMEOUT_SEC = 10L
  private const val READ_TIMEOUT_SEC = 18L

  /**
   * Shared OkHttpClient reusing DecanApplication's bounded Dispatcher and ConnectionPool
   * so ExoPlayer avoids spinning up duplicate socket pools on budget devices.
   */
  private val playerOkHttpClient: OkHttpClient by lazy {
    DecanApplication.sharedHttpClient
      .newBuilder()
      .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
      .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .build()
  }

  internal fun computeMaxVideoHeight(preferredQuality: Int): Int? =
    when (preferredQuality) {
      in 240..2160 -> preferredQuality
      else -> null
    }

  internal fun mergePlaybackHeaders(
    headers: Map<String, String>,
    cookie: String?,
  ): Map<String, String> {
    val merged = LinkedHashMap<String, String>()
    headers.forEach { (k, v) ->
      if (k.isNotBlank() && v.isNotBlank()) {
        merged[k] = v
      }
    }
    val existingUaKey = merged.keys.firstOrNull { it.equals("User-Agent", ignoreCase = true) }
    val existingUa = existingUaKey?.let { merged[it] }.orEmpty()
    if (existingUa.isBlank() || existingUa.equals("Mozilla/5.0", ignoreCase = true)) {
      if (existingUaKey != null) merged.remove(existingUaKey)
      merged["User-Agent"] = MovieBoxCrypto.WEB_USER_AGENT
    }
    if (!cookie.isNullOrBlank()) {
      merged.keys.firstOrNull { it.equals("Cookie", ignoreCase = true) }?.let { merged.remove(it) }
      merged["Cookie"] = cookie
    }
    return merged
  }

  internal fun computeBufferDurationsMs(isLowRam: Boolean): IntArray =
    if (isLowRam) {
      // minBuffer, maxBuffer, bufferForPlayback, bufferForPlaybackAfterRebuffer
      intArrayOf(8_000, 20_000, 1_500, 3_000)
    } else {
      intArrayOf(15_000, 50_000, 2_500, 5_000)
    }

  fun buildResilientExoPlayer(
    context: Context,
    headers: Map<String, String> = emptyMap(),
    cookie: String? = null,
    handleAudioFocus: Boolean = true,
    maxVideoHeight: Int? = null,
  ): ExoPlayer {
    val appCtx = context.applicationContext
    val isLowRam = DecanApplication.isLowRamDevice(appCtx)
    val mergedHeaders = mergePlaybackHeaders(headers, cookie)

    val httpFactory =
      OkHttpDataSource.Factory(playerOkHttpClient)
        .setDefaultRequestProperties(mergedHeaders)

    val dataSourceFactory = DefaultDataSource.Factory(appCtx, httpFactory)

    val mediaSourceFactory =
      DefaultMediaSourceFactory(dataSourceFactory)
        .setLoadErrorHandlingPolicy(ResilientLoadErrorHandlingPolicy())

    val trackSelector =
      DefaultTrackSelector(appCtx).apply {
        val paramsBuilder = buildUponParameters()
        if (maxVideoHeight != null && maxVideoHeight in 240..2160) {
          paramsBuilder.setMaxVideoSize(Int.MAX_VALUE, maxVideoHeight)
        }
        setParameters(paramsBuilder)
      }

    val renderersFactory =
      DefaultRenderersFactory(appCtx)
        .setEnableDecoderFallback(true)

    val buf = computeBufferDurationsMs(isLowRam)
    val loadControl =
      DefaultLoadControl.Builder()
        .setBufferDurationsMs(buf[0], buf[1], buf[2], buf[3])
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    val audioAttrs =
      AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .setUsage(C.USAGE_MEDIA)
        .build()

    return ExoPlayer.Builder(appCtx, renderersFactory)
      .setTrackSelector(trackSelector)
      .setMediaSourceFactory(mediaSourceFactory)
      .setLoadControl(loadControl)
      .setAudioAttributes(audioAttrs, handleAudioFocus)
      .setHandleAudioBecomingNoisy(true)
      .build()
  }

  internal fun classifyPlaybackErrorCode(errorCode: Int, message: String?): PlaybackErrorInfo {
    val lower = message.orEmpty().lowercase()
    return when (errorCode) {
      PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
      PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
      PlaybackException.ERROR_CODE_DECODING_FAILED,
      PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
      PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
      PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
      PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
      -> PlaybackErrorInfo(
        userMessage = "Video format not supported by this device decoder. Switching stream…",
        isDecoderError = true,
        isRetryable = true,
      )

      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
      PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
      PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
      PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
      PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
      PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
      -> PlaybackErrorInfo(
        userMessage =
          if (errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && lower.contains("403")) {
            "Stream link expired. Refreshing…"
          } else {
            "Network issue loading this stream. Try switching quality or retrying."
          },
        isDecoderError = false,
        isRetryable = true,
      )

      PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
      PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
      PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
      PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
      -> PlaybackErrorInfo(
        userMessage = "This stream format could not be parsed. Switching to another mirror…",
        isDecoderError = false,
        isRetryable = true,
      )

      else -> PlaybackErrorInfo(
        userMessage = "Playback unavailable on this stream. Try switching quality.",
        isDecoderError = false,
        isRetryable = true,
      )
    }
  }

  fun classifyAndLogPlaybackError(tag: String, error: PlaybackException): PlaybackErrorInfo {
    val info = classifyPlaybackErrorCode(error.errorCode, error.message)
    AppCrashLogStore.recordThrowable(
      tag = tag,
      throwable = error,
      contextMessage = "errorCode=${error.errorCodeName}(${error.errorCode}) decoder=${info.isDecoderError}",
      level = if (info.isDecoderError) "ERROR" else "WARN",
    )
    return info
  }
}
