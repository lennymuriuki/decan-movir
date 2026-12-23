package com.example.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class DeviceDiagnosticsSnapshot(
  val manufacturer: String,
  val model: String,
  val androidRelease: String,
  val apiLevel: Int,
  val supportedAbis: String,
  val totalRamMb: Long,
  val availableRamMb: Long,
  val isLowMemory: Boolean,
  val isLowRamDevice: Boolean,
) {
  fun toHeaderText(): String =
    buildString {
      appendLine("Device: $manufacturer $model")
      appendLine("Android: $androidRelease (API $apiLevel)")
      appendLine("ABIs: $supportedAbis")
      appendLine("RAM: ${availableRamMb}MB free / ${totalRamMb}MB total (lowMemory=$isLowMemory, lowRamDevice=$isLowRamDevice)")
    }.trimEnd()
}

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
 * Stores redacted, privacy-safe diagnostics and structured crash summaries locally
 * so users can inspect or copy diagnostic info without exposing PII.
 */
object AppCrashLogStore {
  private const val MAX_ENTRIES = 80
  private const val MAX_STACK_FRAMES = 8
  private const val MAX_MESSAGE_CHARS = 900
  private const val LOG_FILE_NAME = "decan_diagnostics_v1.json"

  private val ioExecutor =
    Executors.newSingleThreadExecutor { runnable ->
      Thread(runnable, "decan-diag-io").apply { isDaemon = true }
    }
  private val handlingCrash = AtomicBoolean(false)

  @Volatile private var appContext: Context? = null
  @Volatile private var handlerInstalled = false

  private val _entries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
  val entries: StateFlow<List<DiagnosticLogEntry>> = _entries.asStateFlow()

  fun install(context: Context) {
    val ctx = context.applicationContext
    appContext = ctx
    ioExecutor.execute {
      val loaded = readFromDisk(ctx)
      if (loaded.isNotEmpty() && _entries.value.isEmpty()) {
        _entries.value = loaded
      } else if (loaded.isNotEmpty()) {
        val merged = (_entries.value + loaded).distinctBy { "${it.timestampMs}_${it.tag}_${it.message}" }
          .sortedByDescending { it.timestampMs }
          .take(MAX_ENTRIES)
        _entries.value = merged
      }
    }
    if (handlerInstalled) return
    synchronized(this) {
      if (handlerInstalled) return
      handlerInstalled = true
      val previous = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        if (handlingCrash.compareAndSet(false, true)) {
          try {
            recordInternal(
              tag = "UncaughtException",
              level = "FATAL",
              message = "Thread=${thread.name} | ${formatSanitizedThrowable(throwable)}",
              syncWrite = true,
            )
          } catch (_: Throwable) {
            // Never throw inside uncaught handler
          } finally {
            handlingCrash.set(false)
          }
        }
        previous?.uncaughtException(thread, throwable)
      }
    }
  }

  fun record(tag: String, level: String = "ERROR", message: String) {
    recordInternal(tag = tag, level = level, message = message, syncWrite = false)
  }

  fun recordThrowable(
    tag: String,
    throwable: Throwable,
    contextMessage: String = "",
    level: String = "ERROR",
  ) {
    val prefix = if (contextMessage.isNotBlank()) "$contextMessage | " else ""
    recordInternal(
      tag = tag,
      level = level,
      message = "$prefix${formatSanitizedThrowable(throwable)}",
      syncWrite = false,
    )
  }

  fun captureDeviceSnapshot(context: Context? = appContext): DeviceDiagnosticsSnapshot {
    val am =
      runCatching {
        context?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      }.getOrNull()
    val memInfo = ActivityManager.MemoryInfo()
    val hasMemInfo =
      if (am != null) {
        runCatching {
          am.getMemoryInfo(memInfo)
          true
        }.getOrDefault(false)
      } else {
        false
      }
    val lowRamFlag = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
    val abis =
      runCatching { Build.SUPPORTED_ABIS?.joinToString(",") }
        .getOrNull()
        .orEmpty()
        .ifBlank { "unknown" }

    return DeviceDiagnosticsSnapshot(
      manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "unknown" },
      model = Build.MODEL.orEmpty().ifBlank { "unknown" },
      androidRelease = Build.VERSION.RELEASE.orEmpty().ifBlank { "unknown" },
      apiLevel = Build.VERSION.SDK_INT,
      supportedAbis = abis,
      totalRamMb = if (hasMemInfo) memInfo.totalMem / (1024L * 1024L) else 0L,
      availableRamMb = if (hasMemInfo) memInfo.availMem / (1024L * 1024L) else 0L,
      isLowMemory = hasMemInfo && memInfo.lowMemory,
      isLowRamDevice = lowRamFlag,
    )
  }

  fun clear() {
    _entries.value = emptyList()
    val ctx = appContext ?: return
    ioExecutor.execute {
      runCatching {
        val f = File(ctx.filesDir, LOG_FILE_NAME)
        if (f.exists()) f.delete()
      }
    }
  }

  fun exportAsText(): String =
    _entries.value
      .joinToString("\n") { e ->
        "[${e.formattedTimestamp()}] [${e.level}] ${e.tag}: ${e.message}"
      }
      .ifBlank { "No diagnostic events recorded." }

  fun exportDiagnosticReport(context: Context? = appContext): String =
    buildString {
      appendLine("=== Decan Movie Diagnostics ===")
      appendLine(captureDeviceSnapshot(context).toHeaderText())
      appendLine("---")
      append(exportAsText())
    }

  internal fun formatSanitizedThrowable(throwable: Throwable): String {
    val frames =
      throwable.stackTrace
        .take(MAX_STACK_FRAMES)
        .joinToString(" <- ") { el -> "${el.className.substringAfterLast('.')}.${el.methodName}:${el.lineNumber}" }
    val causePart =
      throwable.cause?.let { c ->
        " [cause=${c::class.java.simpleName}: ${sanitizeMessage(c.message).take(140)}]"
      }.orEmpty()
    val base = "${throwable::class.java.simpleName}: ${sanitizeMessage(throwable.message).take(220)}$causePart"
    return if (frames.isNotBlank()) "$base | at $frames" else base
  }

  internal fun sanitizeMessage(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw
      .replace(Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"""), "{email}")
      .replace(Regex("""users/[A-Za-z0-9_\-]+"""), "users/{uid}")
      .replace(Regex("""Bearer\s+[A-Za-z0-9\-._~+/]+=*""", RegexOption.IGNORE_CASE), "Bearer {token}")
      .replace(Regex("""(token|sign|sig|cookie|key|password|authorization)=([^&\s;]+)""", RegexOption.IGNORE_CASE), "$1={redacted}")
      .replace(Regex("""(Cookie:\s*)([^\n\r]+)""", RegexOption.IGNORE_CASE), "$1{redacted}")
  }

  private fun recordInternal(tag: String, level: String, message: String, syncWrite: Boolean) {
    val cleanMsg = sanitizeMessage(message).take(MAX_MESSAGE_CHARS)
    if (cleanMsg.isBlank()) return
    val entry =
      DiagnosticLogEntry(
        timestampMs = System.currentTimeMillis(),
        tag = tag.take(40),
        level = level.take(12),
        message = cleanMsg,
      )
    val updated: List<DiagnosticLogEntry>
    synchronized(this) {
      updated = (listOf(entry) + _entries.value).take(MAX_ENTRIES)
      _entries.value = updated
    }
    val ctx = appContext ?: return
    if (syncWrite) {
      writeToDisk(ctx, updated)
    } else {
      ioExecutor.execute { writeToDisk(ctx, updated) }
    }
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
      val target = File(context.filesDir, LOG_FILE_NAME)
      val tmp = File(context.filesDir, "$LOG_FILE_NAME.tmp")
      tmp.writeText(arr.toString())
      if (!tmp.renameTo(target)) {
        target.writeText(arr.toString())
        tmp.delete()
      }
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
