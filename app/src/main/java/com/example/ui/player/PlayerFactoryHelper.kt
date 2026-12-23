package com.example.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.DecanApplication
import com.example.data.remote.moviebox.MovieBoxCrypto
import com.example.util.AppCrashLogStore

data class PlaybackErrorInfo(
  val userMessage: String,
  val isDecoderError: Boolean,
  val isRetryable: Boolean,
)

@OptIn(UnstableApi::class)
object PlayerFactoryHelper {
  private const val CONNECT_TIMEOUT_MS = 15_000
  private const val READ_TIMEOUT_MS = 20_000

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
  ): ExoPlayer {
    val appCtx = context.applicationContext
    val isLowRam = DecanApplication.isLowRamDevice(appCtx)
    val mergedHeaders = mergePlaybackHeaders(headers, cookie)

    val httpFactory =
      DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
        .setReadTimeoutMs(READ_TIMEOUT_MS)
        .setDefaultRequestProperties(mergedHeaders)

    val dataSourceFactory = DefaultDataSource.Factory(appCtx, httpFactory)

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
      .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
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
