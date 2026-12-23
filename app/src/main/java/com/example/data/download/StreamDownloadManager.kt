package com.example.data.download

import android.Manifest
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.data.remote.moviebox.MovieBoxStream
import com.example.data.remote.moviebox.MovieBoxSubtitle
import com.example.data.remote.moviebox.SrtParser
import com.example.data.remote.moviebox.SubtitleCue
import com.example.data.settings.DownloadStorageLocation
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Immutable
data class DownloadTaskInfo(
  val id: Long,
  val title: String,
  val description: String,
  val status: Int,
  val statusLabel: String,
  val reasonHint: String?,
  val bytesDownloaded: Long,
  val totalBytes: Long,
  val progressFraction: Float,
  val localUri: String?,
  val mimeType: String?,
  val folderName: String = "Movies",
  val isSeriesFolder: Boolean = false,
  val seasonNumber: Int = 0,
  val episodeNumber: Int = 0,
  val relativePath: String = "",
  val movieId: String = "",
  val posterUrl: String = "",
  val backdropUrl: String = "",
  val mediaType: String = if (isSeriesFolder) "Series" else "Movie",
  val genre: String = "",
  val releaseYear: String = "",
  val qualityLabel: String = "",
  val isWorkManaged: Boolean = false,
) {
  val isCompleted: Boolean
    get() = status == DownloadManager.STATUS_SUCCESSFUL

  val isActive: Boolean
    get() =
      status == DownloadManager.STATUS_RUNNING ||
        status == DownloadManager.STATUS_PENDING ||
        status == DownloadManager.STATUS_PAUSED

  val isFailed: Boolean
    get() = status == DownloadManager.STATUS_FAILED

  val isSubtitle: Boolean
    get() =
      title.contains("(.srt)", ignoreCase = true) ||
        localUri?.endsWith(".srt", ignoreCase = true) == true ||
        relativePath.endsWith(".srt", ignoreCase = true)

  val isVideo: Boolean
    get() =
      !isSubtitle &&
        (mimeType?.startsWith("video/") == true ||
          localUri?.endsWith(".mp4", ignoreCase = true) == true ||
          localUri?.endsWith(".mkv", ignoreCase = true) == true ||
          relativePath.endsWith(".mp4", ignoreCase = true) ||
          relativePath.endsWith(".mkv", ignoreCase = true) ||
          title.contains("1080") ||
          title.contains("720") ||
          title.contains("480") ||
          title.contains("360"))

  val episodeCode: String?
    get() =
      if (seasonNumber > 0 && episodeNumber > 0) {
        "S${seasonNumber.toString().padStart(2, '0')}E${episodeNumber.toString().padStart(2, '0')}"
      } else null

  val displayArtworkUrl: String
    get() = posterUrl.ifBlank { backdropUrl }

  val cleanDisplayTitle: String
    get() =
      title
        .substringBefore(" • S")
        .substringBefore(" (")
        .trim()
        .ifBlank { folderName.replace("_", " ") }
}

@Immutable
data class DownloadFolderSummary(
  val key: String,
  val folderName: String,
  val isSeriesFolder: Boolean,
  val items: List<DownloadTaskInfo>,
  val videoCount: Int,
  val subtitleCount: Int,
  val activeCount: Int,
  val totalBytes: Long,
  val movieId: String = "",
  val posterUrl: String = "",
  val backdropUrl: String = "",
  val mediaType: String = if (isSeriesFolder) "Series" else "Movie",
  val genre: String = "",
  val releaseYear: String = "",
) {
  val displayArtworkUrl: String
    get() = posterUrl.ifBlank { backdropUrl }
}

data class BatchEnqueueSummary(
  val queuedFiles: Int,
  val failedFiles: Int,
  val errorMessage: String? = null,
)

object StreamDownloadManager {
  private const val META_PREFS = "decan_download_folder_meta"
  private val EPISODE_TAG_REGEX = Regex("S(\\d{1,2})E(\\d{1,3})", RegexOption.IGNORE_CASE)
  private val QUALITY_REGEX = Regex("\\((\\d{3,4}[pP]|4K|HD|SD)\\)")
  private val frameThumbnailCache = LruCache<String, Bitmap>(24)

  fun requiresLegacyStoragePermission(storageLocation: DownloadStorageLocation): Boolean =
    Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
      storageLocation != DownloadStorageLocation.APP_PRIVATE

  fun hasLegacyStoragePermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) return true
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.WRITE_EXTERNAL_STORAGE,
    ) == PackageManager.PERMISSION_GRANTED
  }

  internal fun detectVideoExtAndMime(
    relativePath: String = "",
    localUri: String = "",
    columnMediaType: String? = null,
    displayName: String? = null,
  ): Pair<String, String> {
    val cleanMime = columnMediaType?.trim()?.lowercase(Locale.US).orEmpty()
    val candidates = listOfNotNull(displayName, relativePath, localUri)
    val isMkv =
      cleanMime.contains("matroska") ||
        cleanMime == "video/x-matroska" ||
        candidates.any { it.endsWith(".mkv", ignoreCase = true) }
    val isWebm =
      cleanMime == "video/webm" ||
        candidates.any { it.endsWith(".webm", ignoreCase = true) }
    val isMov =
      cleanMime == "video/quicktime" ||
        candidates.any { it.endsWith(".mov", ignoreCase = true) }
    return when {
      isMkv -> "mkv" to "video/x-matroska"
      isWebm -> "webm" to "video/webm"
      isMov -> "mov" to "video/quicktime"
      else -> "mp4" to "video/mp4"
    }
  }

  internal fun buildRelativeMediaPath(
    movieTitle: String,
    isSeries: Boolean,
    season: Int,
    episode: Int,
    suffix: String,
    extension: String,
    storeInRoot: Boolean = false,
  ): String {
    val folderTitle = sanitizeFolderName(movieTitle)
    val cleanFileBase = sanitizeFilename(movieTitle)
    val hasEpisode = isSeries || (season > 0 && episode > 0)
    if (storeInRoot) {
      return if (hasEpisode) {
        val sNum = season.coerceAtLeast(1)
        val eNum = episode.coerceAtLeast(1)
        val sPad = sNum.toString().padStart(2, '0')
        val ePad = eNum.toString().padStart(2, '0')
        "${cleanFileBase}_S${sPad}E${ePad}_$suffix.$extension"
      } else {
        "${cleanFileBase}_$suffix.$extension"
      }
    }
    return if (hasEpisode) {
      val sNum = season.coerceAtLeast(1)
      val eNum = episode.coerceAtLeast(1)
      val sPad = sNum.toString().padStart(2, '0')
      val ePad = eNum.toString().padStart(2, '0')
      "DecanMovie/Series/$folderTitle/Season_$sPad/S${sPad}E${ePad}_${cleanFileBase}_$suffix.$extension"
    } else {
      "DecanMovie/Movies/$folderTitle/${cleanFileBase}_$suffix.$extension"
    }
  }

  /**
   * Enqueues a resumable WorkManager-backed download with HTTP Range resume support (U2).
   */
  fun enqueueWorkStreamDownload(
    context: Context,
    movieTitle: String,
    stream: MovieBoxStream,
    season: Int = 0,
    episode: Int = 0,
    isSeries: Boolean = (season > 0 && episode > 0),
    allowMetered: Boolean = true,
    allowRoaming: Boolean = false,
    storageLocation: DownloadStorageLocation = DownloadStorageLocation.PUBLIC_DOWNLOADS,
    movieId: String = "",
    posterUrl: String = "",
    backdropUrl: String = "",
    mediaType: String = if (isSeries) "Series" else "Movie",
    genre: String = "",
    releaseYear: String = "",
  ): Result<Long> =
    runCatching {
      require(stream.isPlayableDirect) {
        "Stream-only (${stream.format}) feeds cannot be downloaded as a single file."
      }
      if (requiresLegacyStoragePermission(storageLocation) && !hasLegacyStoragePermission(context)) {
        throw SecurityException(
          "Storage permission required on Android 9 and below. Grant permission or choose App Folder."
        )
      }
      val folderName = sanitizeFolderName(movieTitle)
      val existingDuplicate =
        findDuplicateTask(
          context = context,
          url = stream.url,
          folderName = folderName,
          movieId = movieId,
          season = season,
          episode = episode,
          qualityLabel = stream.quality,
          isSubtitle = false,
        )
      if (existingDuplicate != null) {
        if (existingDuplicate.isFailed && existingDuplicate.isWorkManaged) {
          retryDownload(context, existingDuplicate.id)
        }
        return@runCatching existingDuplicate.id
      }
      val ext = if (stream.format.equals("MKV", ignoreCase = true)) "mkv" else "mp4"
      val mime = if (ext == "mkv") "video/x-matroska" else "video/mp4"
      val relPath =
        buildRelativeMediaPath(
          movieTitle = movieTitle,
          isSeries = isSeries,
          season = season,
          episode = episode,
          suffix = stream.quality.replace(" ", "_"),
          extension = ext,
          storeInRoot = false,
        )
      val labelEp = if (season > 0 && episode > 0) " • S${season}E${episode}" else ""
      val id = WorkDownloadStore.nextTaskId(context)
      val task =
        DownloadTaskInfo(
          id = id,
          title = "$movieTitle$labelEp (${stream.quality})",
          description = "Decan Movie • ${stream.format} • $relPath",
          status = DownloadManager.STATUS_PENDING,
          statusLabel = "Queued",
          reasonHint = null,
          bytesDownloaded = 0L,
          totalBytes = -1L,
          progressFraction = 0f,
          localUri = null,
          mimeType = mime,
          folderName = sanitizeFolderName(movieTitle),
          isSeriesFolder = isSeries || (season > 0 && episode > 0),
          seasonNumber = season,
          episodeNumber = episode,
          relativePath = relPath,
          movieId = movieId,
          posterUrl = posterUrl,
          backdropUrl = backdropUrl,
          mediaType = mediaType,
          genre = genre,
          releaseYear = releaseYear,
          qualityLabel = stream.quality,
          isWorkManaged = true,
        )
      val record =
        WorkDownloadRecord(
          task = task,
          url = stream.url,
          storageLocation = storageLocation,
          allowMetered = allowMetered,
          allowRoaming = allowRoaming,
          headers = stream.headers,
          cookie = stream.cookie,
        )
      WorkDownloadStore.saveRecord(context, record)
      DownloadWorker.enqueueOrResume(context, record)
      id
    }

  fun enqueueStreamDownload(
    context: Context,
    movieTitle: String,
    stream: MovieBoxStream,
    season: Int = 0,
    episode: Int = 0,
    isSeries: Boolean = (season > 0 && episode > 0),
    allowMetered: Boolean = true,
    allowRoaming: Boolean = false,
    storageLocation: DownloadStorageLocation = DownloadStorageLocation.PUBLIC_DOWNLOADS,
    movieId: String = "",
    posterUrl: String = "",
    backdropUrl: String = "",
    mediaType: String = if (isSeries) "Series" else "Movie",
    genre: String = "",
    releaseYear: String = "",
    useWorkManager: Boolean = true,
  ): Result<Long> {
    if (useWorkManager) {
      return enqueueWorkStreamDownload(
        context = context,
        movieTitle = movieTitle,
        stream = stream,
        season = season,
        episode = episode,
        isSeries = isSeries,
        allowMetered = allowMetered,
        allowRoaming = allowRoaming,
        storageLocation = storageLocation,
        movieId = movieId,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        mediaType = mediaType,
        genre = genre,
        releaseYear = releaseYear,
      )
    }
    return runCatching {
      require(stream.isPlayableDirect) {
        "Stream-only (${stream.format}) feeds cannot be downloaded as a single file."
      }
      if (requiresLegacyStoragePermission(storageLocation) && !hasLegacyStoragePermission(context)) {
        throw SecurityException(
          "Storage permission required on Android 9 and below. Grant permission or choose App Folder."
        )
      }
      val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
      val ext = if (stream.format.equals("MKV", ignoreCase = true)) "mkv" else "mp4"
      val relPath =
        buildRelativeMediaPath(
          movieTitle = movieTitle,
          isSeries = isSeries,
          season = season,
          episode = episode,
          suffix = stream.quality.replace(" ", "_"),
          extension = ext,
          storeInRoot = false,
        )
      val labelEp = if (season > 0 && episode > 0) " • S${season}E${episode}" else ""

      val request =
        DownloadManager.Request(Uri.parse(stream.url))
          .setTitle("$movieTitle$labelEp (${stream.quality})")
          .setDescription("Decan Movie • ${stream.format} • $relPath")
          .setMimeType(if (ext == "mkv") "video/x-matroska" else "video/mp4")
          .setNotificationVisibility(
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
          )
          .setAllowedOverMetered(allowMetered)
          .setAllowedOverRoaming(allowRoaming)

      applyDestination(context, request, storageLocation, relPath)

      stream.headers.forEach { (k, v) -> request.addRequestHeader(k, v) }
      if (!stream.cookie.isNullOrBlank()) {
        request.addRequestHeader("Cookie", stream.cookie)
      }

      val id = dm.enqueue(request)
      saveFolderMeta(
        context = context,
        downloadId = id,
        folderName = sanitizeFolderName(movieTitle),
        isSeriesFolder = isSeries || (season > 0 && episode > 0),
        seasonNumber = season,
        episodeNumber = episode,
        relativePath = relPath,
        movieId = movieId,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        mediaType = mediaType,
        genre = genre,
        releaseYear = releaseYear,
        qualityLabel = stream.quality,
      )
      id
    }
  }

  fun enqueueSubtitleDownload(
    context: Context,
    movieTitle: String,
    subtitle: MovieBoxSubtitle,
    season: Int = 0,
    episode: Int = 0,
    isSeries: Boolean = (season > 0 && episode > 0),
    allowMetered: Boolean = true,
    allowRoaming: Boolean = false,
    storageLocation: DownloadStorageLocation = DownloadStorageLocation.PUBLIC_DOWNLOADS,
    movieId: String = "",
    posterUrl: String = "",
    backdropUrl: String = "",
    mediaType: String = if (isSeries) "Series" else "Movie",
    genre: String = "",
    releaseYear: String = "",
  ): Result<Long> =
    runCatching {
      if (requiresLegacyStoragePermission(storageLocation) && !hasLegacyStoragePermission(context)) {
        throw SecurityException(
          "Storage permission required on Android 9 and below to save subtitles to shared storage."
        )
      }
      val folderName = sanitizeFolderName(movieTitle)
      val existingSub =
        findDuplicateTask(
          context = context,
          url = subtitle.url,
          folderName = folderName,
          movieId = movieId,
          season = season,
          episode = episode,
          qualityLabel = "CC",
          isSubtitle = true,
        )
      if (existingSub != null) {
        return@runCatching existingSub.id
      }
      val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
      val langTag = sanitizeFilename(subtitle.language).take(24)
      val relPath =
        buildRelativeMediaPath(
          movieTitle = movieTitle,
          isSeries = isSeries,
          season = season,
          episode = episode,
          suffix = langTag,
          extension = "srt",
          storeInRoot = false,
        )
      val labelEp = if (season > 0 && episode > 0) " • S${season}E${episode}" else ""

      val request =
        DownloadManager.Request(Uri.parse(subtitle.url))
          .setTitle("$movieTitle$labelEp • ${subtitle.language} (.srt)")
          .setDescription("Decan Movie • Subtitle • $relPath")
          .setMimeType("application/x-subrip")
          .addRequestHeader("User-Agent", com.example.data.remote.moviebox.MovieBoxCrypto.WEB_USER_AGENT)
          .addRequestHeader("Referer", "https://123moviesfree.club/")
          .setNotificationVisibility(
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
          )
          .setAllowedOverMetered(allowMetered)
          .setAllowedOverRoaming(allowRoaming)

      applyDestination(context, request, storageLocation, relPath)

      val id = dm.enqueue(request)
      saveFolderMeta(
        context = context,
        downloadId = id,
        folderName = sanitizeFolderName(movieTitle),
        isSeriesFolder = isSeries || (season > 0 && episode > 0),
        seasonNumber = season,
        episodeNumber = episode,
        relativePath = relPath,
        movieId = movieId,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        mediaType = mediaType,
        genre = genre,
        releaseYear = releaseYear,
        qualityLabel = "CC",
      )
      id
    }

  private fun applyDestination(
    context: Context,
    request: DownloadManager.Request,
    location: DownloadStorageLocation,
    relativePath: String,
  ) {
    when (location) {
      DownloadStorageLocation.PUBLIC_DOWNLOADS ->
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, relativePath)
      DownloadStorageLocation.GALLERY_MOVIES ->
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_MOVIES, relativePath)
      DownloadStorageLocation.APP_PRIVATE ->
        request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, relativePath)
    }
  }

  fun enqueueMultiSelection(
    context: Context,
    movieTitle: String,
    streams: List<MovieBoxStream>,
    subtitles: List<MovieBoxSubtitle>,
    season: Int = 0,
    episode: Int = 0,
    isSeries: Boolean = (season > 0 && episode > 0),
    allowMetered: Boolean = true,
    allowRoaming: Boolean = false,
    storageLocation: DownloadStorageLocation = DownloadStorageLocation.PUBLIC_DOWNLOADS,
    movieId: String = "",
    posterUrl: String = "",
    backdropUrl: String = "",
    mediaType: String = if (isSeries) "Series" else "Movie",
    genre: String = "",
    releaseYear: String = "",
  ): BatchEnqueueSummary {
    var queued = 0
    var failed = 0
    var firstError: String? = null
    streams.forEach { st ->
      if (st.isPlayableDirect) {
        enqueueStreamDownload(
          context = context,
          movieTitle = movieTitle,
          stream = st,
          season = season,
          episode = episode,
          isSeries = isSeries,
          allowMetered = allowMetered,
          allowRoaming = allowRoaming,
          storageLocation = storageLocation,
          movieId = movieId,
          posterUrl = posterUrl,
          backdropUrl = backdropUrl,
          mediaType = mediaType,
          genre = genre,
          releaseYear = releaseYear,
        )
          .onSuccess { queued++ }
          .onFailure { err ->
            failed++
            if (firstError == null) {
              firstError = err.message?.takeIf { it.isNotBlank() }
            }
          }
      }
    }
    subtitles.forEach { sub ->
      enqueueSubtitleDownload(
        context = context,
        movieTitle = movieTitle,
        subtitle = sub,
        season = season,
        episode = episode,
        isSeries = isSeries,
        allowMetered = allowMetered,
        allowRoaming = allowRoaming,
        storageLocation = storageLocation,
        movieId = movieId,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        mediaType = mediaType,
        genre = genre,
        releaseYear = releaseYear,
      )
        .onSuccess { queued++ }
        .onFailure { err ->
          failed++
          if (firstError == null) {
            firstError = err.message?.takeIf { it.isNotBlank() }
          }
        }
    }
    return BatchEnqueueSummary(
      queuedFiles = queued,
      failedFiles = failed,
      errorMessage = firstError,
    )
  }

  fun clearThumbnailCache() {
    runCatching { frameThumbnailCache.evictAll() }
  }

  internal fun findDuplicateTask(
    context: Context,
    url: String,
    folderName: String,
    movieId: String,
    season: Int,
    episode: Int,
    qualityLabel: String,
    isSubtitle: Boolean,
  ): DownloadTaskInfo? {
    val records = WorkDownloadStore.getAllRecords(context)
    val matchWork =
      records.firstOrNull { rec ->
        val t = rec.task
        val alive = t.isActive || (t.isCompleted && verifyLocalFileExists(t))
        if (!alive) return@firstOrNull false
        if (url.isNotBlank() && rec.url == url) return@firstOrNull true
        if (!isSubtitle &&
          t.folderName.equals(folderName, ignoreCase = true) &&
          (movieId.isBlank() || t.movieId.isBlank() || t.movieId == movieId) &&
          t.seasonNumber == season &&
          t.episodeNumber == episode &&
          t.qualityLabel.equals(qualityLabel, ignoreCase = true)
        ) {
          true
        } else {
          false
        }
      }
    if (matchWork != null) return matchWork.task
    if (isSubtitle) {
      val existingSubs =
        queryAllDownloads(context).filter {
          it.isSubtitle && (it.isActive || (it.isCompleted && verifyLocalFileExists(it)))
        }
      return existingSubs.firstOrNull {
        it.folderName.equals(folderName, ignoreCase = true) &&
          it.seasonNumber == season &&
          it.episodeNumber == episode
      }
    }
    return null
  }

  internal fun verifyLocalFileExists(task: DownloadTaskInfo): Boolean {
    val uriStr = task.localUri ?: return false
    val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return false
    if (uri.scheme == "file") {
      val path = uri.path ?: return false
      val f = File(path)
      return f.exists() && f.length() > 0L
    }
    return true
  }

  fun pauseDownload(context: Context, taskId: Long) {
    if (WorkDownloadStore.getRecord(context, taskId) != null) {
      DownloadWorker.pause(context, taskId)
    }
  }

  fun resumeDownload(context: Context, taskId: Long): Boolean {
    val rec = WorkDownloadStore.getRecord(context, taskId) ?: return false
    WorkDownloadStore.setPausedByUser(context, taskId, false)
    WorkDownloadStore.updateProgress(
      context = context,
      taskId = taskId,
      status = DownloadManager.STATUS_PENDING,
      statusLabel = "Resuming",
      reasonHint = null,
    )
    DownloadWorker.enqueueOrResume(context, rec)
    return true
  }

  fun retryDownload(context: Context, taskId: Long): Boolean {
    val rec = WorkDownloadStore.getRecord(context, taskId) ?: return false
    WorkDownloadStore.setPausedByUser(context, taskId, false)
    WorkDownloadStore.updateProgress(
      context = context,
      taskId = taskId,
      status = DownloadManager.STATUS_PENDING,
      statusLabel = "Retrying",
      reasonHint = null,
    )
    DownloadWorker.enqueueOrResume(context, rec)
    return true
  }

  fun queryDownloadById(context: Context, downloadId: Long): DownloadTaskInfo? {
    WorkDownloadStore.getRecord(context, downloadId)?.let { return it.task }
    return runCatching {
      val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
      val cursor = dm.query(DownloadManager.Query().setFilterById(downloadId)) ?: return null
      cursor.use { c ->
        if (!c.moveToFirst()) return null
        parseCursorRow(context, dm, c)
      }
    }.getOrNull()
  }

  suspend fun queryAllDownloadsAsync(context: Context): List<DownloadTaskInfo> =
    withContext(Dispatchers.IO) { queryAllDownloads(context) }

  fun queryAllDownloads(context: Context): List<DownloadTaskInfo> {
    val workTasks =
      WorkDownloadStore.getAllTasks(context).map { task ->
        if (task.isCompleted && !verifyLocalFileExists(task)) {
          task.copy(
            status = DownloadManager.STATUS_FAILED,
            statusLabel = "Missing",
            reasonHint = "Local file missing or deleted — tap Retry",
          )
        } else {
          task
        }
      }
    val dmTasks =
      runCatching {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor = dm.query(DownloadManager.Query()) ?: return@runCatching emptyList()
        cursor.use { c ->
          val items = mutableListOf<DownloadTaskInfo>()
          while (c.moveToNext()) {
            val task = parseCursorRow(context, dm, c) ?: continue
            val checked =
              if (task.isCompleted && !verifyLocalFileExists(task)) {
                task.copy(
                  status = DownloadManager.STATUS_FAILED,
                  statusLabel = "Missing",
                  reasonHint = "Local file missing — re-download from title page",
                )
              } else {
                task
              }
            items.add(checked)
          }
          items
        }
      }.getOrDefault(emptyList())
    return (workTasks + dmTasks).sortedByDescending { it.id }
  }

  fun groupIntoFolders(tasks: List<DownloadTaskInfo>): List<DownloadFolderSummary> {
    val moviesFolderItems = tasks.filter { !it.isSeriesFolder }
    val seriesGrouped = tasks.filter { it.isSeriesFolder }.groupBy { it.folderName }

    return buildList {
      seriesGrouped.forEach { (seriesName, list) ->
        val sorted =
          list.sortedWith(
            compareBy<DownloadTaskInfo> { it.seasonNumber }
              .thenBy { it.episodeNumber }
              .thenBy { if (it.isVideo) 0 else 1 }
              .thenByDescending { it.id }
          )
        val metaSource =
          sorted.firstOrNull { it.posterUrl.isNotBlank() || it.movieId.isNotBlank() }
            ?: sorted.firstOrNull()
        add(
          DownloadFolderSummary(
            key = "series_$seriesName",
            folderName = seriesName.replace("_", " "),
            isSeriesFolder = true,
            items = sorted,
            videoCount = sorted.count { it.isVideo },
            subtitleCount = sorted.count { it.isSubtitle },
            activeCount = sorted.count { it.isActive },
            totalBytes = sorted.sumOf { it.bytesDownloaded },
            movieId = metaSource?.movieId.orEmpty(),
            posterUrl = sorted.firstNotNullOfOrNull { it.posterUrl.takeIf(String::isNotBlank) }.orEmpty(),
            backdropUrl = sorted.firstNotNullOfOrNull { it.backdropUrl.takeIf(String::isNotBlank) }.orEmpty(),
            mediaType = metaSource?.mediaType?.ifBlank { "Series" } ?: "Series",
            genre = sorted.firstNotNullOfOrNull { it.genre.takeIf(String::isNotBlank) }.orEmpty(),
            releaseYear = sorted.firstNotNullOfOrNull { it.releaseYear.takeIf(String::isNotBlank) }.orEmpty(),
          )
        )
      }
      if (moviesFolderItems.isNotEmpty()) {
        val sortedMovies = moviesFolderItems.sortedByDescending { it.id }
        val metaSource =
          sortedMovies.firstOrNull { it.posterUrl.isNotBlank() || it.movieId.isNotBlank() }
            ?: sortedMovies.firstOrNull()
        add(
          DownloadFolderSummary(
            key = "movies_root",
            folderName = "Movies",
            isSeriesFolder = false,
            items = sortedMovies,
            videoCount = sortedMovies.count { it.isVideo },
            subtitleCount = sortedMovies.count { it.isSubtitle },
            activeCount = sortedMovies.count { it.isActive },
            totalBytes = sortedMovies.sumOf { it.bytesDownloaded },
            movieId = metaSource?.movieId.orEmpty(),
            posterUrl = sortedMovies.firstNotNullOfOrNull { it.posterUrl.takeIf(String::isNotBlank) }.orEmpty(),
            backdropUrl = sortedMovies.firstNotNullOfOrNull { it.backdropUrl.takeIf(String::isNotBlank) }.orEmpty(),
            mediaType = "Movie",
            genre = sortedMovies.firstNotNullOfOrNull { it.genre.takeIf(String::isNotBlank) }.orEmpty(),
            releaseYear = sortedMovies.firstNotNullOfOrNull { it.releaseYear.takeIf(String::isNotBlank) }.orEmpty(),
          )
        )
      }
    }.sortedWith(compareByDescending<DownloadFolderSummary> { it.isSeriesFolder }.thenBy { it.folderName })
  }

  suspend fun loadVideoFrameThumbnail(context: Context, localUri: String): Bitmap? =
    withContext(Dispatchers.IO) {
      if (localUri.isBlank()) return@withContext null
      frameThumbnailCache.get(localUri)?.let { return@withContext it }
      runCatching {
        val retriever = MediaMetadataRetriever()
        try {
          val parsed = Uri.parse(localUri)
          if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
            retriever.setDataSource(parsed.path)
          } else {
            retriever.setDataSource(context.applicationContext, parsed)
          }
          val frame =
            retriever.getFrameAtTime(2_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
              ?: retriever.frameAtTime
          if (frame != null) {
            frameThumbnailCache.put(localUri, frame)
          }
          frame
        } finally {
          runCatching { retriever.release() }
        }
      }.getOrNull()
    }

  suspend fun findOfflineSubtitlesForMedia(
    context: Context,
    localUri: String,
    mediaTitle: String,
  ): List<Pair<MovieBoxSubtitle, List<SubtitleCue>>> =
    withContext(Dispatchers.IO) {
      val allTasks = queryAllDownloads(context)
      val matchedVideo =
        allTasks.firstOrNull {
          it.localUri == localUri ||
            (!it.relativePath.isBlank() && localUri.contains(it.relativePath, ignoreCase = true))
        }
      val videoEpTag =
        matchedVideo?.episodeCode
          ?: extractEpisodeTag(mediaTitle)
          ?: extractEpisodeTag(localUri)
      val videoFolder =
        matchedVideo?.folderName
          ?: sanitizeFolderName(mediaTitle.substringBefore("•").substringBefore("(").trim())
      val normalizedVideoFolder = videoFolder.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

      val results = mutableListOf<Pair<MovieBoxSubtitle, List<SubtitleCue>>>()
      val seenUris = HashSet<String>()

      val subTasks =
        allTasks.filter { task ->
          task.isCompleted && task.isSubtitle && !task.localUri.isNullOrBlank()
        }
      val scoredSubs =
        subTasks.filter { sub ->
          val subEpTag = sub.episodeCode ?: extractEpisodeTag(sub.title) ?: extractEpisodeTag(sub.relativePath)
          val subFolderNorm = sub.folderName.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
          val sameTitle =
            subFolderNorm == normalizedVideoFolder ||
              subFolderNorm.contains(normalizedVideoFolder) ||
              normalizedVideoFolder.contains(subFolderNorm)
          val epCompatible =
            when {
              videoEpTag != null && subEpTag != null -> videoEpTag.equals(subEpTag, ignoreCase = true)
              videoEpTag != null && subEpTag == null -> false
              else -> true
            }
          sameTitle && epCompatible
        }

      scoredSubs.forEach { subTask ->
        val uriStr = subTask.localUri ?: return@forEach
        if (!seenUris.add(uriStr)) return@forEach
        val rawSrt = readTextFromUri(context, uriStr) ?: return@forEach
        val cues = SrtParser.parse(rawSrt)
        if (cues.isNotEmpty()) {
          val lang =
            subTask.title
              .substringAfter("• ", "")
              .substringBefore(" (.srt)")
              .trim()
              .ifBlank { "Offline CC" }
          results.add(
            MovieBoxSubtitle(
              id = "local_${subTask.id}",
              language = "$lang (Offline)",
              code = lang.take(2).lowercase(Locale.US),
              url = uriStr,
            ) to cues
          )
        }
      }

      runCatching {
        val parsedUri = Uri.parse(localUri)
        val filePath = parsedUri.path
        if (parsedUri.scheme == "file" && !filePath.isNullOrBlank()) {
          val videoFile = File(filePath)
          val parentDir = videoFile.parentFile
          if (parentDir != null && parentDir.isDirectory) {
            parentDir.listFiles { f -> f.isFile && f.extension.equals("srt", ignoreCase = true) }
              ?.forEach { srtFile ->
                val srtUri = Uri.fromFile(srtFile).toString()
                if (!seenUris.add(srtUri)) return@forEach
                val fileEpTag = extractEpisodeTag(srtFile.name)
                if (videoEpTag != null && fileEpTag != null && !videoEpTag.equals(fileEpTag, true)) {
                  return@forEach
                }
                val cues = SrtParser.parse(srtFile.readText())
                if (cues.isNotEmpty()) {
                  results.add(
                    MovieBoxSubtitle(
                      id = "file_${srtFile.name.hashCode()}",
                      language = "${srtFile.nameWithoutExtension.substringAfterLast("_")} (Offline)",
                      code = "en",
                      url = srtUri,
                    ) to cues
                  )
                }
              }
          }
        }
      }

      results
    }

  suspend fun saveVideoToGallery(
    context: Context,
    localUri: String,
    folderTitle: String,
    displayTitle: String,
    relativePathHint: String = "",
    mimeTypeHint: String? = null,
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val srcUri = Uri.parse(localUri)
        val filePath = srcUri.path
        val inputStream =
          if (srcUri.scheme == "file" && !filePath.isNullOrBlank()) {
            File(filePath).inputStream()
          } else {
            context.contentResolver.openInputStream(srcUri)
              ?: throw IllegalStateException("Unable to read downloaded file")
          }

        val resolver = context.contentResolver
        val resolverMime =
          mimeTypeHint?.takeIf { it.isNotBlank() }
            ?: runCatching { resolver.getType(srcUri) }.getOrNull()
        val displayNameFromCursor =
          if (srcUri.scheme == "content") {
            runCatching {
              resolver.query(srcUri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                  if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()
          } else null

        val (ext, mime) =
          detectVideoExtAndMime(
            relativePath = relativePathHint,
            localUri = localUri,
            columnMediaType = resolverMime,
            displayName = displayNameFromCursor,
          )
        val cleanName = sanitizeFilename(displayTitle)
        val folder = sanitizeFolderName(folderTitle)

        val values =
          ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$cleanName.$ext")
            put(MediaStore.Video.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/DecanMovie/$folder",
              )
              put(MediaStore.Video.Media.IS_PENDING, 1)
            }
          }

        val targetUri =
          resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create Gallery entry")

        try {
          inputStream.use { input ->
            resolver.openOutputStream(targetUri)?.use { output ->
              input.copyTo(output, bufferSize = 32 * 1024)
              output.flush()
            } ?: throw IllegalStateException("Unable to write to Gallery")
          }

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val doneValues = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            resolver.update(targetUri, doneValues, null, null)
          }
          targetUri
        } catch (e: Exception) {
          // Delete orphaned pending MediaStore row on failure (Fix 19)
          runCatching { resolver.delete(targetUri, null, null) }
          throw e
        }
      }
    }

  private fun readTextFromUri(context: Context, uriString: String): String? =
    runCatching {
      val uri = Uri.parse(uriString)
      val filePath = uri.path
      if (uri.scheme == "file" && !filePath.isNullOrBlank()) {
        File(filePath).takeIf { it.exists() }?.readText()
      } else {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
      }
    }.getOrNull()

  private fun parseCursorRow(context: Context, dm: DownloadManager, c: Cursor): DownloadTaskInfo? {
    val idxId = c.getColumnIndex(DownloadManager.COLUMN_ID)
    val idxTitle = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
    val idxDesc = c.getColumnIndex(DownloadManager.COLUMN_DESCRIPTION)
    val idxStatus = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
    val idxReason = c.getColumnIndex(DownloadManager.COLUMN_REASON)
    val idxSoFar = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
    val idxTotal = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
    val idxLocalUri = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
    val idxMime = c.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE)

    val desc = if (idxDesc >= 0) c.getString(idxDesc).orEmpty() else ""
    val rawLocalUri = if (idxLocalUri >= 0) c.getString(idxLocalUri) else null
    val isDecan =
      desc.contains("Decan Movie", ignoreCase = true) ||
        rawLocalUri?.contains("DecanMovie", ignoreCase = true) == true
    if (!isDecan) return null

    val id = if (idxId >= 0) c.getLong(idxId) else 0L
    val title = if (idxTitle >= 0) c.getString(idxTitle).orEmpty() else "Download"
    val status = if (idxStatus >= 0) c.getInt(idxStatus) else DownloadManager.STATUS_PENDING
    val reasonCode = if (idxReason >= 0) c.getInt(idxReason) else 0
    val downloaded = if (idxSoFar >= 0) c.getLong(idxSoFar).coerceAtLeast(0L) else 0L
    val total = if (idxTotal >= 0) c.getLong(idxTotal) else -1L
    val mime = if (idxMime >= 0) c.getString(idxMime) else null

    val resolvedContentUri =
      if (status == DownloadManager.STATUS_SUCCESSFUL) {
        runCatching { dm.getUriForDownloadedFile(id)?.toString() }.getOrNull() ?: rawLocalUri
      } else {
        rawLocalUri
      }

    val meta = loadFolderMeta(context, id)
    val parsedRelPath =
      meta?.relativePath?.takeIf { it.isNotBlank() }
        ?: desc.substringAfterLast("• ", "").takeIf { it.contains("DecanMovie") }
        ?: rawLocalUri?.substringAfter("DecanMovie/")?.let { "DecanMovie/$it" }.orEmpty()

    val isSeries =
      meta?.isSeriesFolder
        ?: (parsedRelPath.contains("/Series/", ignoreCase = true) ||
          EPISODE_TAG_REGEX.containsMatchIn(title))

    val folderName =
      meta?.folderName?.takeIf { it.isNotBlank() }
        ?: extractFolderFromPath(parsedRelPath)
        ?: sanitizeFolderName(title.substringBefore("•").substringBefore("(").trim())

    val epMatch = EPISODE_TAG_REGEX.find(title) ?: EPISODE_TAG_REGEX.find(parsedRelPath)
    val seasonNum =
      meta?.seasonNumber?.takeIf { it > 0 } ?: epMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    val episodeNum =
      meta?.episodeNumber?.takeIf { it > 0 } ?: epMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
    val qualityMatch = QUALITY_REGEX.find(title)?.groupValues?.getOrNull(1)
    val qualityLabel = meta?.qualityLabel?.ifBlank { qualityMatch.orEmpty() } ?: qualityMatch.orEmpty()

    val progress =
      when {
        status == DownloadManager.STATUS_SUCCESSFUL -> 1f
        total > 0L -> (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        else -> 0f
      }
    val statusLabel =
      when (status) {
        DownloadManager.STATUS_SUCCESSFUL -> "Completed"
        DownloadManager.STATUS_RUNNING -> "Downloading"
        DownloadManager.STATUS_PAUSED -> "Paused"
        DownloadManager.STATUS_PENDING -> "Queued"
        DownloadManager.STATUS_FAILED -> "Failed"
        else -> "Pending"
      }
    val reasonHint =
      when (status) {
        DownloadManager.STATUS_PAUSED ->
          when (reasonCode) {
            DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi"
            DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for network"
            else -> "Paused"
          }
        DownloadManager.STATUS_FAILED ->
          when (reasonCode) {
            DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough storage space"
            DownloadManager.ERROR_CANNOT_RESUME -> "Link expired — re-queue from movie details"
            DownloadManager.ERROR_HTTP_DATA_ERROR, DownloadManager.ERROR_UNHANDLED_HTTP_CODE ->
              "Stream unavailable — re-queue from movie details"
            else -> "Download unavailable right now"
          }
        else -> null
      }

    return DownloadTaskInfo(
      id = id,
      title = title,
      description = desc,
      status = status,
      statusLabel = statusLabel,
      reasonHint = reasonHint,
      bytesDownloaded = downloaded,
      totalBytes = total,
      progressFraction = progress,
      localUri = resolvedContentUri,
      mimeType = mime,
      folderName = folderName,
      isSeriesFolder = isSeries,
      seasonNumber = seasonNum,
      episodeNumber = episodeNum,
      relativePath = parsedRelPath,
      movieId = meta?.movieId.orEmpty(),
      posterUrl = meta?.posterUrl.orEmpty(),
      backdropUrl = meta?.backdropUrl.orEmpty(),
      mediaType =
        meta?.mediaType?.ifBlank { if (isSeries) "Series" else "Movie" }
          ?: if (isSeries) "Series" else "Movie",
      genre = meta?.genre.orEmpty(),
      releaseYear = meta?.releaseYear.orEmpty(),
      qualityLabel = qualityLabel,
      isWorkManaged = false,
    )
  }

  fun removeDownload(context: Context, vararg ids: Long): Int {
    if (ids.isEmpty()) return 0
    val workIds = ids.filter { WorkDownloadStore.getRecord(context, it) != null }
    workIds.forEach { DownloadWorker.cancelAndDelete(context, it) }

    val dmIds = ids.filterNot { it in workIds }.toLongArray()
    if (dmIds.isEmpty()) return workIds.size

    val dm =
      runCatching { context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager }.getOrNull()
    val localFilePaths = mutableListOf<String>()
    if (dm != null) {
      dmIds.forEach { id ->
        runCatching {
          dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (c.moveToFirst()) {
              val idxUri = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
              val uriStr = if (idxUri >= 0) c.getString(idxUri) else null
              if (!uriStr.isNullOrBlank()) {
                val parsed = Uri.parse(uriStr)
                val filePath = parsed.path
                if (parsed.scheme == "file" && !filePath.isNullOrBlank()) {
                  localFilePaths.add(filePath)
                }
              }
            }
          }
        }
      }
    }

    val prefs = context.applicationContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
    prefs.edit().apply { dmIds.forEach { remove("dl_$it") } }.apply()

    val removedCount =
      runCatching { dm?.remove(*dmIds) ?: 0 }.getOrDefault(0)

    localFilePaths.forEach { path ->
      runCatching {
        val f = File(path)
        if (f.exists()) f.delete()
      }
    }
    val dmFinal = if (removedCount > 0) removedCount else dmIds.size
    return workIds.size + dmFinal
  }

  private data class StoredFolderMeta(
    val folderName: String,
    val isSeriesFolder: Boolean,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val relativePath: String,
    val movieId: String,
    val posterUrl: String,
    val backdropUrl: String,
    val mediaType: String,
    val genre: String,
    val releaseYear: String,
    val qualityLabel: String,
  )

  private fun saveFolderMeta(
    context: Context,
    downloadId: Long,
    folderName: String,
    isSeriesFolder: Boolean,
    seasonNumber: Int,
    episodeNumber: Int,
    relativePath: String,
    movieId: String,
    posterUrl: String,
    backdropUrl: String,
    mediaType: String,
    genre: String,
    releaseYear: String,
    qualityLabel: String,
  ) {
    val obj =
      JSONObject().apply {
        put("folderName", folderName)
        put("isSeriesFolder", isSeriesFolder)
        put("seasonNumber", seasonNumber)
        put("episodeNumber", episodeNumber)
        put("relativePath", relativePath)
        if (movieId.isNotBlank()) put("movieId", movieId)
        if (posterUrl.isNotBlank()) put("posterUrl", posterUrl)
        if (backdropUrl.isNotBlank()) put("backdropUrl", backdropUrl)
        if (mediaType.isNotBlank()) put("mediaType", mediaType)
        if (genre.isNotBlank()) put("genre", genre)
        if (releaseYear.isNotBlank()) put("releaseYear", releaseYear)
        if (qualityLabel.isNotBlank()) put("qualityLabel", qualityLabel)
      }
    context.applicationContext
      .getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString("dl_$downloadId", obj.toString())
      .apply()
  }

  private fun loadFolderMeta(context: Context, downloadId: Long): StoredFolderMeta? {
    val raw =
      context.applicationContext
        .getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
        .getString("dl_$downloadId", null)
        ?: return null
    return runCatching {
      val o = JSONObject(raw)
      StoredFolderMeta(
        folderName = o.optString("folderName"),
        isSeriesFolder = o.optBoolean("isSeriesFolder", false),
        seasonNumber = o.optInt("seasonNumber", 0),
        episodeNumber = o.optInt("episodeNumber", 0),
        relativePath = o.optString("relativePath"),
        movieId = o.optString("movieId"),
        posterUrl = o.optString("posterUrl"),
        backdropUrl = o.optString("backdropUrl"),
        mediaType = o.optString("mediaType"),
        genre = o.optString("genre"),
        releaseYear = o.optString("releaseYear"),
        qualityLabel = o.optString("qualityLabel"),
      )
    }.getOrNull()
  }

  private fun extractFolderFromPath(relPath: String): String? {
    val parts = relPath.split("/").filter { it.isNotBlank() }
    val idx = parts.indexOfFirst { it.equals("DecanMovie", ignoreCase = true) }
    if (idx < 0) return null
    return parts.getOrNull(idx + 2)?.takeIf { !it.contains(".") }
  }

  internal fun extractEpisodeTag(raw: String): String? {
    val m = EPISODE_TAG_REGEX.find(raw) ?: return null
    val s = m.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
    val e = m.groupValues.getOrNull(2)?.toIntOrNull() ?: return null
    return "S${s.toString().padStart(2, '0')}E${e.toString().padStart(2, '0')}"
  }

  internal fun sanitizeFolderName(raw: String): String =
    raw.replace(Regex("[^a-zA-Z0-9.\\-_ ]+"), " ")
      .replace(Regex("\\s+"), "_")
      .trim('_')
      .ifBlank { "Decan_Title" }
      .take(48)

  private fun sanitizeFilename(raw: String): String =
    raw.replace(Regex("[^a-zA-Z0-9._\\-]+"), "_").trim('_').ifBlank { "decan_movie" }.take(64)
}
