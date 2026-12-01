package com.example.util

import android.content.Context
import androidx.compose.runtime.Immutable
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class DiagnosticLogEntry(
  val timestampMs: Long,
  val tag: String,
  val level: String,
  val message: String,
) {
  fun formattedTimestamp(): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
}

/**
 * Stores redacted, privacy-safe diagnostics and uncaught crash summaries locally
 * so users can inspect or copy diagnostic info without exposing PII (U10, Fix 11).
 */
object AppCrashLogStore {
  private const val MAX_ENTRIES = 60
  private const val LOG_FILE_NAME = "decan_diagnostics_v1.json"

  @Volatile private var appContext: Context? = null
  @Volatile private var handlerInstalled = false

  private val _entries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
  val entries: StateFlow<List<DiagnosticLogEntry>> = _entries.asStateFlow()

  fun install(context: Context) {
    appContext = context.applicationContext
    _entries.value = readFromDisk(context.applicationContext)
    if (handlerInstalled) return
    synchronized(this) {
      if (handlerInstalled) return
      handlerInstalled = true
      val previous = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        record(
          tag = "UncaughtException",
          level = "FATAL",
          message =
            "Thread=${thread.name}: ${throwable::class.java.simpleName}: ${sanitizeMessage(throwable.message)}",
        )
        previous?.uncaughtException(thread, throwable)
      }
    }
  }

  fun record(tag: String, level: String = "ERROR", message: String) {
    val cleanMsg = sanitizeMessage(message).take(600)
    if (cleanMsg.isBlank()) return
    val entry =
      DiagnosticLogEntry(
        timestampMs = System.currentTimeMillis(),
        tag = tag.take(40),
        level = level.take(12),
        message = cleanMsg,
      )
    val updated = (listOf(entry) + _entries.value).take(MAX_ENTRIES)
    _entries.value = updated
    appContext?.let { writeToDisk(it, updated) }
  }

  fun clear() {
    _entries.value = emptyList()
    appContext?.let { ctx ->
      runCatching {
        val f = File(ctx.filesDir, LOG_FILE_NAME)
        if (f.exists()) f.delete()
      }
    }
  }

  fun exportAsText(): String =
    _entries.value.joinToString("\n") { e ->
      "[${e.formattedTimestamp()}] [${e.level}] ${e.tag}: ${e.message}"
    }.ifBlank { "No diagnostic events recorded." }

  internal fun sanitizeMessage(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw
      .replace(Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"""), "{email}")
      .replace(Regex("""users/[A-Za-z0-9_\-]+"""), "users/{uid}")
      .replace(Regex("""Bearer\s+[A-Za-z0-9\-._~+/]+=*""", RegexOption.IGNORE_CASE), "Bearer {token}")
  }

  private fun writeToDisk(context: Context, list: List<DiagnosticLogEntry>) {
    runCatching {
      val arr = JSONArray()
      list.forEach { e ->
        arr.put(
          JSONObject().apply {
            put("ts", e.timestampMs)
            put("tag", e.tag)
            put("level", e.level)
            put("msg", e.message)
          }
        )
      }
      File(context.filesDir, LOG_FILE_NAME).writeText(arr.toString())
    }
  }

  private fun readFromDisk(context: Context): List<DiagnosticLogEntry> {
    val file = File(context.filesDir, LOG_FILE_NAME)
    if (!file.exists()) return emptyList()
    return runCatching {
      val arr = JSONArray(file.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          add(
            DiagnosticLogEntry(
              timestampMs = o.optLong("ts", 0L),
              tag = o.optString("tag", "Log"),
              level = o.optString("level", "INFO"),
              message = o.optString("msg", ""),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }
}
