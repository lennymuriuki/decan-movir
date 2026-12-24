package com.example.data.download

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.data.settings.DownloadStorageLocation
import com.example.notifications.DecanNotificationManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Resumable WorkManager download worker with ForegroundInfo (DATA_SYNC), HTTP Range resume,
 * exponential backoff retries, and explicit metered/roaming network constraints (U2, Fixes 17-20).
 */
class DownloadWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result =
    withContext(Dispatchers.IO) {
      val taskId = inputData.getLong(KEY_TASK_ID, 0L)
      val url = inputData.getString(KEY_URL).orEmpty()
      val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "Decan Video" }
      val relativePath = inputData.getString(KEY_RELATIVE_PATH).orEmpty()
      val mimeType = inputData.getString(KEY_MIME_TYPE).orEmpty().ifBlank { "video/mp4" }
      val storageLocation =
        DownloadStorageLocation.migrateLegacyName(inputData.getString(KEY_STORAGE_LOCATION))
      val allowRoaming = inputData.getBoolean(KEY_ALLOW_ROAMING, false)
      val headersJson = inputData.getString(KEY_HEADERS_JSON).orEmpty()
      val cookie = inputData.getString(KEY_COOKIE).orEmpty()

      if (taskId <= 0L || url.isBlank()) {
        return@withContext Result.failure()
      }

      if (!allowRoaming && isDeviceRoaming(applicationContext)) {
        WorkDownloadStore.updateProgress(
          applicationContext,
          taskId,
          status = DownloadManager.STATUS_PAUSED,
          statusLabel = "Paused",
          reasonHint = "Waiting for non-roaming network",
        )
        return@withContext Result.retry()
      }

      DecanNotificationManager.createChannels(applicationContext)
      runCatching { setForeground(createForegroundInfo(taskId, title, 0)) }

      val workDir = File(applicationContext.filesDir, "work_downloads_tmp").apply { mkdirs() }
      val partFile = File(workDir, "task_${taskId}.part")
      var existingBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L

      WorkDownloadStore.updateProgress(
        applicationContext,
        taskId,
        status = DownloadManager.STATUS_RUNNING,
        statusLabel = "Downloading",
        reasonHint = null,
        bytesDownloaded = existingBytes,
      )

      try {
        val reqBuilder =
          Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", com.example.data.remote.moviebox.MovieBoxCrypto.WEB_USER_AGENT)
        var hasUa = false
        if (headersJson.isNotBlank()) {
          runCatching {
            val obj = JSONObject(headersJson)
            val keys = obj.keys()
            while (keys.hasNext()) {
              val k = keys.next()
              val v = obj.optString(k)
              if (k.equals("User-Agent", ignoreCase = true)) {
                if (v.isNotBlank() && !v.equals("Mozilla/5.0", ignoreCase = true)) {
                  reqBuilder.header("User-Agent", v)
                  hasUa = true
                }
              } else if (v.isNotBlank()) {
                reqBuilder.header(k, v)
              }
            }
          }
        }
        if (!hasUa) {
          reqBuilder.header("User-Agent", com.example.data.remote.moviebox.MovieBoxCrypto.WEB_USER_AGENT)
        }
        if (cookie.isNotBlank()) {
          reqBuilder.header("Cookie", cookie)
        }
        if (existingBytes > 0L) {
          reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
          if (resp.code == 416) {
            // Range not satisfiable -> restart cleanly
            if (partFile.exists()) partFile.delete()
            return@withContext Result.retry()
          }
          if (!resp.isSuccessful && resp.code != 206) {
            val retryable = resp.code == 429 || resp.code >= 500 || resp.code == 408
            WorkDownloadStore.updateProgress(
              applicationContext,
              taskId,
              status = if (retryable) DownloadManager.STATUS_PAUSED else DownloadManager.STATUS_FAILED,
              statusLabel = if (retryable) "Retrying" else "Failed",
              reasonHint = "Server returned HTTP ${resp.code}",
            )
            return@withContext if (retryable) Result.retry() else Result.failure()
          }

          val contentTypeHeader = resp.header("Content-Type")
          if (isInvalidMediaContentType(contentTypeHeader, mimeType)) {
            WorkDownloadStore.updateProgress(
              applicationContext,
              taskId,
              status = DownloadManager.STATUS_FAILED,
              statusLabel = "Failed",
              reasonHint = "Stream returned an invalid page instead of media. Refresh and retry.",
            )
            com.example.util.AppCrashLogStore.record(
              tag = "DownloadWorker",
              level = "WARN",
              message = "Rejected non-media Content-Type=$contentTypeHeader for task=$taskId",
            )
            return@withContext Result.failure()
          }

          val isAppend = resp.code == 206 && existingBytes > 0L
          if (!isAppend && existingBytes > 0L) {
            existingBytes = 0L
            if (partFile.exists()) partFile.delete()
          }

          val body = resp.body ?: return@withContext Result.retry()
          val contentLen = body.contentLength()
          val totalBytes =
            parseTotalBytesFromHeaders(
              contentRangeHeader = resp.header("Content-Range"),
              contentLength = contentLen,
              existingBytes = existingBytes,
            )

          // Verify available storage space before writing large files
          val remainingNeeded =
            if (totalBytes > 0L) (totalBytes - existingBytes).coerceAtLeast(0L) else 0L
          val freeTmpBytes = runCatching { workDir.usableSpace }.getOrDefault(Long.MAX_VALUE)
          if (remainingNeeded > 0L && freeTmpBytes < remainingNeeded + MIN_FREE_BUFFER_BYTES) {
            WorkDownloadStore.updateProgress(
              applicationContext,
              taskId,
              status = DownloadManager.STATUS_FAILED,
              statusLabel = "Failed",
              reasonHint = "Not enough storage space for this download",
            )
            return@withContext Result.failure()
          }

          var downloaded = existingBytes
          var lastReportMs = 0L
          val buf = ByteArray(32 * 1024)

          body.byteStream().use { input ->
            FileOutputStream(partFile, isAppend).use { out ->
              while (true) {
                if (isStopped) {
                  val pausedByUser = WorkDownloadStore.isPausedByUser(applicationContext, taskId)
                  WorkDownloadStore.updateProgress(
                    applicationContext,
                    taskId,
                    status = DownloadManager.STATUS_PAUSED,
                    statusLabel = if (pausedByUser) "Paused" else "Waiting",
                    reasonHint = if (pausedByUser) "Paused by user" else "Resuming when conditions allow",
                    bytesDownloaded = downloaded,
                    totalBytes = totalBytes,
                  )
                  return@withContext if (pausedByUser) Result.failure() else Result.retry()
                }
                val read = input.read(buf)
                if (read <= 0) break
                out.write(buf, 0, read)
                downloaded += read

                val now = System.currentTimeMillis()
                if (now - lastReportMs >= 450L) {
                  lastReportMs = now
                  val pct =
                    if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    else 0
                  WorkDownloadStore.updateProgress(
                    applicationContext,
                    taskId,
                    status = DownloadManager.STATUS_RUNNING,
                    statusLabel = "Downloading",
                    reasonHint = null,
                    bytesDownloaded = downloaded,
                    totalBytes = totalBytes,
                  )
                  runCatching { setForeground(createForegroundInfo(taskId, title, pct)) }
                }
              }
              out.flush()
            }
          }

          if (downloaded <= 0L || !partFile.exists() || partFile.length() <= 0L) {
            WorkDownloadStore.updateProgress(
              applicationContext,
              taskId,
              status = DownloadManager.STATUS_FAILED,
              statusLabel = "Failed",
              reasonHint = "Downloaded file was empty. Tap Retry.",
            )
            return@withContext Result.failure()
          }

          val finalUri =
            persistCompletedFile(
              context = applicationContext,
              partFile = partFile,
              relativePath = relativePath.ifBlank { "DecanMovie_${taskId}.mp4" },
              mimeType = mimeType,
              storageLocation = storageLocation,
            )

          WorkDownloadStore.updateProgress(
            applicationContext,
            taskId,
            status = DownloadManager.STATUS_SUCCESSFUL,
            statusLabel = "Completed",
            reasonHint = null,
            bytesDownloaded = downloaded,
            totalBytes = downloaded,
            localUri = finalUri.toString(),
          )
          runCatching { partFile.delete() }
          Result.success(workDataOf(KEY_OUTPUT_URI to finalUri.toString()))
        }
      } catch (e: CancellationException) {
        val pausedByUser = WorkDownloadStore.isPausedByUser(applicationContext, taskId)
        WorkDownloadStore.updateProgress(
          applicationContext,
          taskId,
          status = DownloadManager.STATUS_PAUSED,
          statusLabel = if (pausedByUser) "Paused" else "Waiting",
          reasonHint = if (pausedByUser) "Paused by user" else "Interrupted — will resume",
          bytesDownloaded = if (partFile.exists()) partFile.length() else existingBytes,
        )
        throw e
      } catch (e: Exception) {
        com.example.util.AppCrashLogStore.recordThrowable(
          tag = "DownloadWorker",
          throwable = e,
          contextMessage = "task=$taskId bytes=${if (partFile.exists()) partFile.length() else existingBytes}",
          level = "WARN",
        )
        WorkDownloadStore.updateProgress(
          applicationContext,
          taskId,
          status = DownloadManager.STATUS_PAUSED,
          statusLabel = "Paused",
          reasonHint = e.message ?: "Network interrupted — retrying",
          bytesDownloaded = if (partFile.exists()) partFile.length() else existingBytes,
        )
        Result.retry()
      }
    }

  private fun createForegroundInfo(taskId: Long, title: String, progressPct: Int): ForegroundInfo {
    val notificationId = 7100 + (taskId and 0xFF).toInt()
    val notif =
      NotificationCompat.Builder(applicationContext, DecanNotificationManager.CHANNEL_DOWNLOADS)
        .setSmallIcon(R.drawable.ic_stat_decan)
        .setContentTitle(title)
        .setContentText(if (progressPct > 0) "Downloading $progressPct%" else "Preparing download…")
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setProgress(100, progressPct, progressPct <= 0)
        .build()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ForegroundInfo(notificationId, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
      ForegroundInfo(notificationId, notif)
    }
  }

  private fun persistCompletedFile(
    context: Context,
    partFile: File,
    relativePath: String,
    mimeType: String,
    storageLocation: DownloadStorageLocation,
  ): Uri {
    val fileName = relativePath.substringAfterLast('/')
    val subFolder = relativePath.substringBeforeLast('/', "").trim('/')

    if (storageLocation == DownloadStorageLocation.APP_PRIVATE) {
      val root = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
      val target = File(root, relativePath)
      target.parentFile?.mkdirs()
      atomicCopyFile(partFile, target)
      return Uri.fromFile(target)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val resolver = context.contentResolver
      val isGallery = storageLocation == DownloadStorageLocation.GALLERY_MOVIES
      val rootPublicDir =
        if (isGallery) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_DOWNLOADS
      val collection =
        if (isGallery) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Downloads.EXTERNAL_CONTENT_URI
      val fullRelDir =
        if (subFolder.isNotBlank()) "$rootPublicDir/$subFolder" else rootPublicDir

      val values =
        ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
          put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
          put(MediaStore.MediaColumns.RELATIVE_PATH, fullRelDir)
          put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
      val destUri =
        resolver.insert(collection, values)
          ?: throw IllegalStateException("Unable to allocate MediaStore destination")
      try {
        FileInputStream(partFile).use { input ->
          resolver.openOutputStream(destUri)?.use { out ->
            input.copyTo(out, bufferSize = 32 * 1024)
            out.flush()
          } ?: throw IllegalStateException("Unable to open MediaStore output stream")
        }
        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(destUri, done, null, null)
        return destUri
      } catch (e: Exception) {
        runCatching { resolver.delete(destUri, null, null) }
        throw e
      }
    }

    @Suppress("DEPRECATION")
    val baseDir =
      Environment.getExternalStoragePublicDirectory(
        if (storageLocation == DownloadStorageLocation.GALLERY_MOVIES) Environment.DIRECTORY_MOVIES
        else Environment.DIRECTORY_DOWNLOADS
      )
    val destFile = File(baseDir, relativePath)
    destFile.parentFile?.mkdirs()
    atomicCopyFile(partFile, destFile)
    return Uri.fromFile(destFile)
  }

  private fun atomicCopyFile(src: File, dest: File) {
    val free = runCatching { dest.parentFile?.usableSpace ?: Long.MAX_VALUE }.getOrDefault(Long.MAX_VALUE)
    if (free < src.length() + MIN_FREE_BUFFER_BYTES) {
      throw IllegalStateException("Not enough storage space to save completed file")
    }
    val tmp = File(dest.parentFile, ".${dest.name}.tmp")
    src.copyTo(tmp, overwrite = true)
    if (tmp.length() <= 0L) {
      tmp.delete()
      throw IllegalStateException("Copied download file was empty")
    }
    if (dest.exists()) dest.delete()
    if (!tmp.renameTo(dest)) {
      tmp.copyTo(dest, overwrite = true)
      tmp.delete()
    }
  }

  private fun isDeviceRoaming(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
      !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)
    } else {
      @Suppress("DEPRECATION")
      cm.activeNetworkInfo?.isRoaming == true
    }
  }

  companion object {
    const val TAG_WORK_DOWNLOAD = "decan_work_download"
    const val KEY_TASK_ID = "task_id"
    const val KEY_URL = "url"
    const val KEY_TITLE = "title"
    const val KEY_RELATIVE_PATH = "relative_path"
    const val KEY_MIME_TYPE = "mime_type"
    const val KEY_STORAGE_LOCATION = "storage_location"
    const val KEY_ALLOW_ROAMING = "allow_roaming"
    const val KEY_HEADERS_JSON = "headers_json"
    const val KEY_COOKIE = "cookie"
    const val KEY_OUTPUT_URI = "output_uri"

    private const val MIN_FREE_BUFFER_BYTES = 16L * 1024L * 1024L
    private val CONTENT_RANGE_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)

    private val downloadClient: OkHttpClient by lazy {
      com.example.DecanApplication.sharedHttpClient
        .newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()
    }

    internal fun parseTotalBytesFromHeaders(
      contentRangeHeader: String?,
      contentLength: Long,
      existingBytes: Long,
    ): Long {
      if (!contentRangeHeader.isNullOrBlank()) {
        val m = CONTENT_RANGE_REGEX.find(contentRangeHeader)
        val total = m?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (total != null && total > 0L) return total
      }
      return if (contentLength > 0L) existingBytes + contentLength else -1L
    }

    internal fun isInvalidMediaContentType(
      contentTypeHeader: String?,
      expectedMimeType: String = "video/mp4",
    ): Boolean {
      if (contentTypeHeader.isNullOrBlank()) return false
      val lower = contentTypeHeader.lowercase(Locale.US)
      if (expectedMimeType.startsWith("video/", ignoreCase = true)) {
        return lower.contains("text/html") ||
          lower.contains("application/json") ||
          lower.contains("text/plain") ||
          lower.contains("application/xml") ||
          lower.contains("text/xml")
      }
      return false
    }

    internal fun buildWorkConstraints(allowMetered: Boolean, allowRoaming: Boolean): Constraints {
      val netType =
        when {
          !allowMetered -> NetworkType.UNMETERED
          !allowRoaming -> NetworkType.NOT_ROAMING
          else -> NetworkType.CONNECTED
        }
      return Constraints.Builder()
        .setRequiredNetworkType(netType)
        .setRequiresStorageNotLow(true)
        .build()
    }

    internal fun buildRangeHeader(existingBytes: Long): String? =
      if (existingBytes > 0L) String.format(Locale.US, "bytes=%d-", existingBytes) else null

    const val SERIAL_WORK_NAME = "decan_serial_download_queue"

    fun uniqueWorkName(taskId: Long): String = "decan_dl_$taskId"

    fun taskTag(taskId: Long): String = "decan_dl_task_$taskId"

    fun isSingleDownloadMode(context: Context): Boolean {
      val prefs =
        context.applicationContext.getSharedPreferences("decan_movie_settings", Context.MODE_PRIVATE)
      return prefs.getString("download_mode", "MULTI").equals("SINGLE", ignoreCase = true)
    }

    fun enqueueOrResume(
      context: Context,
      record: WorkDownloadRecord,
    ) {
      val appCtx = context.applicationContext
      val data =
        workDataOf(
          KEY_TASK_ID to record.task.id,
          KEY_URL to record.url,
          KEY_TITLE to record.task.title,
          KEY_RELATIVE_PATH to record.task.relativePath,
          KEY_MIME_TYPE to (record.task.mimeType ?: "video/mp4"),
          KEY_STORAGE_LOCATION to record.storageLocation.name,
          KEY_ALLOW_ROAMING to record.allowRoaming,
          KEY_HEADERS_JSON to JSONObject(record.headers).toString(),
          KEY_COOKIE to record.cookie.orEmpty(),
        )
      val request =
        OneTimeWorkRequestBuilder<DownloadWorker>()
          .setConstraints(buildWorkConstraints(record.allowMetered, record.allowRoaming))
          .setInputData(data)
          .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
          .addTag(TAG_WORK_DOWNLOAD)
          .addTag(taskTag(record.task.id))
          .build()

      val wm = WorkManager.getInstance(appCtx)
      if (isSingleDownloadMode(appCtx)) {
        wm.enqueueUniqueWork(SERIAL_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
      } else {
        wm.enqueueUniqueWork(uniqueWorkName(record.task.id), ExistingWorkPolicy.REPLACE, request)
      }
    }

    fun pause(context: Context, taskId: Long) {
      val appCtx = context.applicationContext
      WorkDownloadStore.setPausedByUser(appCtx, taskId, true)
      val wm = WorkManager.getInstance(appCtx)
      wm.cancelUniqueWork(uniqueWorkName(taskId))
      wm.cancelAllWorkByTag(taskTag(taskId))
      WorkDownloadStore.updateProgress(
        appCtx,
        taskId,
        status = DownloadManager.STATUS_PAUSED,
        statusLabel = "Paused",
        reasonHint = "Paused by user",
      )
    }

    fun cancelAndDelete(context: Context, taskId: Long) {
      val appCtx = context.applicationContext
      val wm = WorkManager.getInstance(appCtx)
      wm.cancelUniqueWork(uniqueWorkName(taskId))
      wm.cancelAllWorkByTag(taskTag(taskId))
      val partFile = File(File(appCtx.filesDir, "work_downloads_tmp"), "task_${taskId}.part")
      runCatching { if (partFile.exists()) partFile.delete() }
      WorkDownloadStore.remove(appCtx, taskId)
    }
  }
}

data class WorkDownloadRecord(
  val task: DownloadTaskInfo,
  val url: String,
  val storageLocation: DownloadStorageLocation,
  val allowMetered: Boolean,
  val allowRoaming: Boolean,
  val headers: Map<String, String> = emptyMap(),
  val cookie: String? = null,
)

/**
 * Local registry for WorkManager-backed downloads so DownloadsScreen shows unified active,
 * paused, failed, and completed downloads alongside legacy DownloadManager rows (U2).
 */
object WorkDownloadStore {
  private const val PREFS_NAME = "decan_work_downloads_store"
  private const val KEY_ITEMS = "items_json"
  private const val KEY_NEXT_ID = "next_id"
  private const val KEY_USER_PAUSED = "user_paused_ids"
  private val lock = Any()

  fun setPausedByUser(context: Context, taskId: Long, paused: Boolean) {
    synchronized(lock) {
      val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val current = prefs.getStringSet(KEY_USER_PAUSED, emptySet())?.toMutableSet() ?: mutableSetOf()
      val key = taskId.toString()
      if (paused) current.add(key) else current.remove(key)
      prefs.edit().putStringSet(KEY_USER_PAUSED, current).apply()
    }
  }

  fun isPausedByUser(context: Context, taskId: Long): Boolean =
    synchronized(lock) {
      val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.getStringSet(KEY_USER_PAUSED, emptySet())?.contains(taskId.toString()) == true
    }

  fun nextTaskId(context: Context): Long =
    synchronized(lock) {
      val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val next = prefs.getLong(KEY_NEXT_ID, -1000L) - 1L
      prefs.edit().putLong(KEY_NEXT_ID, next).apply()
      // Store positive high-range IDs distinct from DownloadManager IDs (which start around 1..100000)
      val positiveId = 9_000_000_000L + kotlin.math.abs(next)
      positiveId
    }

  fun saveRecord(context: Context, record: WorkDownloadRecord) {
    synchronized(lock) {
      val map = readAllMap(context).toMutableMap()
      map[record.task.id] = record
      writeAllMap(context, map)
    }
  }

  fun getRecord(context: Context, taskId: Long): WorkDownloadRecord? =
    synchronized(lock) { readAllMap(context)[taskId] }

  fun getAllRecords(context: Context): List<WorkDownloadRecord> =
    synchronized(lock) { readAllMap(context).values.toList() }

  fun getAllTasks(context: Context): List<DownloadTaskInfo> =
    synchronized(lock) { readAllMap(context).values.map { it.task }.sortedByDescending { it.id } }

  fun updateProgress(
    context: Context,
    taskId: Long,
    status: Int,
    statusLabel: String,
    reasonHint: String?,
    bytesDownloaded: Long? = null,
    totalBytes: Long? = null,
    localUri: String? = null,
  ) {
    synchronized(lock) {
      val map = readAllMap(context).toMutableMap()
      val existing = map[taskId] ?: return
      val dl = bytesDownloaded ?: existing.task.bytesDownloaded
      val tot = totalBytes ?: existing.task.totalBytes
      val progress =
        when {
          status == DownloadManager.STATUS_SUCCESSFUL -> 1f
          tot > 0L -> (dl.toFloat() / tot.toFloat()).coerceIn(0f, 1f)
          else -> existing.task.progressFraction
        }
      map[taskId] =
        existing.copy(
          task =
            existing.task.copy(
              status = status,
              statusLabel = statusLabel,
              reasonHint = reasonHint,
              bytesDownloaded = dl,
              totalBytes = tot,
              progressFraction = progress,
              localUri = localUri ?: existing.task.localUri,
            )
        )
      writeAllMap(context, map)
    }
  }

  fun remove(context: Context, taskId: Long) {
    synchronized(lock) {
      val map = readAllMap(context).toMutableMap()
      val removed = map.remove(taskId)
      writeAllMap(context, map)
      removed?.task?.localUri?.let { uriStr ->
        runCatching {
          val u = Uri.parse(uriStr)
          if (u.scheme == "file" && !u.path.isNullOrBlank()) {
            File(u.path ?: return@runCatching).delete()
          }
        }
      }
    }
  }

  private fun readAllMap(context: Context): Map<Long, WorkDownloadRecord> {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyMap()
    return runCatching {
      val root = JSONObject(raw)
      buildMap {
        val keys = root.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val o = root.optJSONObject(k) ?: continue
          val taskId = o.optLong("id", 0L)
          if (taskId <= 0L) continue
          val headersObj = o.optJSONObject("headers")
          val headersMap =
            buildMap<String, String> {
              if (headersObj != null) {
                val hk = headersObj.keys()
                while (hk.hasNext()) {
                  val key = hk.next()
                  put(key, headersObj.optString(key))
                }
              }
            }
          val task =
            DownloadTaskInfo(
              id = taskId,
              title = o.optString("title"),
              description = o.optString("description"),
              status = o.optInt("status", DownloadManager.STATUS_PENDING),
              statusLabel = o.optString("statusLabel", "Queued"),
              reasonHint = o.optString("reasonHint").takeIf { it.isNotBlank() && it != "null" },
              bytesDownloaded = o.optLong("bytesDownloaded", 0L),
              totalBytes = o.optLong("totalBytes", -1L),
              progressFraction = o.optDouble("progressFraction", 0.0).toFloat(),
              localUri = o.optString("localUri").takeIf { it.isNotBlank() && it != "null" },
              mimeType = o.optString("mimeType").takeIf { it.isNotBlank() && it != "null" },
              folderName = o.optString("folderName", "Movies"),
              isSeriesFolder = o.optBoolean("isSeriesFolder", false),
              seasonNumber = o.optInt("seasonNumber", 0),
              episodeNumber = o.optInt("episodeNumber", 0),
              relativePath = o.optString("relativePath"),
              movieId = o.optString("movieId"),
              posterUrl = o.optString("posterUrl"),
              backdropUrl = o.optString("backdropUrl"),
              mediaType = o.optString("mediaType", "Movie"),
              genre = o.optString("genre"),
              releaseYear = o.optString("releaseYear"),
              qualityLabel = o.optString("qualityLabel"),
              isWorkManaged = true,
            )
          put(
            taskId,
            WorkDownloadRecord(
              task = task,
              url = o.optString("url"),
              storageLocation = DownloadStorageLocation.migrateLegacyName(o.optString("storageLocation")),
              allowMetered = o.optBoolean("allowMetered", true),
              allowRoaming = o.optBoolean("allowRoaming", false),
              headers = headersMap,
              cookie = o.optString("cookie").takeIf { it.isNotBlank() && it != "null" },
            ),
          )
        }
      }
    }.getOrDefault(emptyMap())
  }

  private fun writeAllMap(context: Context, map: Map<Long, WorkDownloadRecord>) {
    val root = JSONObject()
    map.forEach { (id, rec) ->
      val t = rec.task
      root.put(
        id.toString(),
        JSONObject().apply {
          put("id", t.id)
          put("title", t.title)
          put("description", t.description)
          put("status", t.status)
          put("statusLabel", t.statusLabel)
          t.reasonHint?.let { put("reasonHint", it) }
          put("bytesDownloaded", t.bytesDownloaded)
          put("totalBytes", t.totalBytes)
          put("progressFraction", t.progressFraction.toDouble())
          t.localUri?.let { put("localUri", it) }
          t.mimeType?.let { put("mimeType", it) }
          put("folderName", t.folderName)
          put("isSeriesFolder", t.isSeriesFolder)
          put("seasonNumber", t.seasonNumber)
          put("episodeNumber", t.episodeNumber)
          put("relativePath", t.relativePath)
          put("movieId", t.movieId)
          put("posterUrl", t.posterUrl)
          put("backdropUrl", t.backdropUrl)
          put("mediaType", t.mediaType)
          put("genre", t.genre)
          put("releaseYear", t.releaseYear)
          put("qualityLabel", t.qualityLabel)
          put("url", rec.url)
          put("storageLocation", rec.storageLocation.name)
          put("allowMetered", rec.allowMetered)
          put("allowRoaming", rec.allowRoaming)
          put("headers", JSONObject(rec.headers))
          rec.cookie?.let { put("cookie", it) }
        },
      )
    }
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_ITEMS, root.toString())
      .apply()
  }
}
