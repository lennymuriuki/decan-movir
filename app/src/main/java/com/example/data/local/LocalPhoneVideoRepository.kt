package com.example.data.local

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class PhoneVideoSortMode(val label: String) {
  DATE_DESC("Recent"),
  NAME_ASC("Name"),
  DURATION_DESC("Longest"),
  SIZE_DESC("Largest"),
}

@Immutable
data class PhoneVideoItem(
  val id: String,
  val contentUri: String,
  val displayName: String,
  val title: String,
  val folderId: String,
  val folderName: String,
  val relativePath: String = "",
  val storageLabel: String = "Internal",
  val durationMs: Long = 0L,
  val sizeBytes: Long = 0L,
  val width: Int = 0,
  val height: Int = 0,
  val dateModifiedSec: Long = 0L,
  val mimeType: String = "video/mp4",
  val isSafTreeItem: Boolean = false,
) {
  val resolutionLabel: String
    get() =
      when {
        height >= 2160 || width >= 3840 -> "4K"
        height >= 1080 || width >= 1920 -> "1080P"
        height >= 720 || width >= 1280 -> "720P"
        height >= 480 || width >= 854 -> "480P"
        height >= 360 -> "360P"
        else -> ""
      }

  val formattedSize: String
    get() = LocalPhoneVideoRepository.formatFileSize(sizeBytes)

  val formattedDuration: String
    get() = LocalPhoneVideoRepository.formatDurationMs(durationMs)
}

@Immutable
data class PhoneFolderSummary(
  val folderId: String,
  val folderName: String,
  val storageLabel: String,
  val items: List<PhoneVideoItem>,
  val videoCount: Int,
  val totalBytes: Long,
)

@Immutable
data class SafSubfolder(
  val treeUri: String,
  val documentId: String,
  val name: String,
  val documentUri: String,
)

@Immutable
data class SafBreadcrumb(
  val treeUri: String,
  val documentId: String,
  val label: String,
)

@Immutable
data class SafDirectoryListing(
  val subfolders: List<SafSubfolder>,
  val videos: List<PhoneVideoItem>,
)

object LocalPhoneVideoRepository {
  private const val SAF_PREFS = "decan_phone_videos_saf"
  private const val KEY_SAF_TREES = "saf_trees_json"
  private val thumbnailCache = LruCache<String, Bitmap>(48)
  private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "webm", "avi", "m4v", "3gp", "ts")

  fun requiredVideoPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Manifest.permission.READ_MEDIA_VIDEO
    } else {
      Manifest.permission.READ_EXTERNAL_STORAGE
    }

  fun hasVideoAccessPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, requiredVideoPermission()) ==
      PackageManager.PERMISSION_GRANTED

  fun getAvailableStorageBytes(context: Context): Long =
    runCatching {
      val path = context.getExternalFilesDir(null) ?: Environment.getDataDirectory()
      val stat = StatFs(path.absolutePath)
      stat.availableBytes
    }.getOrDefault(0L)

  fun formatAvailableGigabytes(availableBytes: Long): String {
    if (availableBytes <= 0L) return "0.0GB available"
    val gb = availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.US, "%.1fGB available", gb)
  }

  fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0.0MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
      String.format(Locale.US, "%.2fGB", mb / 1024.0)
    } else {
      String.format(Locale.US, "%.1fMB", mb)
    }
  }

  fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return ""
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
      String.format(Locale.US, "%02d:%02d", m, s)
    }
  }

  suspend fun scanMediaStoreVideos(context: Context): List<PhoneVideoItem> =
    withContext(Dispatchers.IO) {
      if (!hasVideoAccessPermission(context)) return@withContext emptyList()
      val resolver = context.contentResolver
      val collected = LinkedHashMap<String, PhoneVideoItem>()

      val urisToQuery = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val volumes =
            runCatching { MediaStore.getExternalVolumeNames(context) }.getOrDefault(emptySet())
          if (volumes.isNotEmpty()) {
            volumes.forEach { vol -> add(vol to MediaStore.Video.Media.getContentUri(vol)) }
          } else {
            add(MediaStore.VOLUME_EXTERNAL to MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
          }
        } else {
          add("external" to MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        }
      }

      val projection = buildList {
        add(MediaStore.Video.Media._ID)
        add(MediaStore.Video.Media.DISPLAY_NAME)
        add(MediaStore.Video.Media.TITLE)
        add(MediaStore.Video.Media.DURATION)
        add(MediaStore.Video.Media.SIZE)
        add(MediaStore.Video.Media.WIDTH)
        add(MediaStore.Video.Media.HEIGHT)
        add(MediaStore.Video.Media.DATE_MODIFIED)
        add(MediaStore.Video.Media.MIME_TYPE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          add(MediaStore.Video.Media.BUCKET_ID)
          add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
          add(MediaStore.Video.Media.RELATIVE_PATH)
        } else {
          @Suppress("DEPRECATION")
          add(MediaStore.Video.Media.DATA)
        }
      }.toTypedArray()

      urisToQuery.forEach { (volumeName, collectionUri) ->
        val storageLabel = classifyVolumeLabel(volumeName)
        runCatching {
          resolver.query(
            collectionUri,
            projection,
            null,
            null,
            "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
          )?.use { c ->
            while (c.moveToNext()) {
              val item = parseMediaStoreRow(c, collectionUri, storageLabel) ?: continue
              collected[item.contentUri] = item
            }
          }
        }
      }

      collected.values.sortedByDescending { it.dateModifiedSec }
    }

  private fun parseMediaStoreRow(
    c: Cursor,
    collectionUri: Uri,
    defaultStorageLabel: String,
  ): PhoneVideoItem? {
    val idIdx = c.getColumnIndex(MediaStore.Video.Media._ID)
    if (idIdx < 0) return null
    val id = c.getLong(idIdx)
    val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()
    val displayName = c.getStringOrEmpty(MediaStore.Video.Media.DISPLAY_NAME)
    val rawTitle = c.getStringOrEmpty(MediaStore.Video.Media.TITLE)
    val cleanTitle =
      rawTitle.ifBlank { displayName.substringBeforeLast('.') }.ifBlank { "Video $id" }
    val durationMs = c.getLongOrZero(MediaStore.Video.Media.DURATION)
    val sizeBytes = c.getLongOrZero(MediaStore.Video.Media.SIZE)
    val width = c.getIntOrZero(MediaStore.Video.Media.WIDTH)
    val height = c.getIntOrZero(MediaStore.Video.Media.HEIGHT)
    val dateModified = c.getLongOrZero(MediaStore.Video.Media.DATE_MODIFIED)
    val mimeType = c.getStringOrEmpty(MediaStore.Video.Media.MIME_TYPE).ifBlank { "video/mp4" }

    val (folderId, folderName, relPath) =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val bId = c.getStringOrEmpty(MediaStore.Video.Media.BUCKET_ID).ifBlank { "root" }
        val rPath = c.getStringOrEmpty(MediaStore.Video.Media.RELATIVE_PATH)
        val bName =
          c.getStringOrEmpty(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            .ifBlank { rPath.trimEnd('/').substringAfterLast('/', "Device Storage") }
        Triple(bId, bName, rPath)
      } else {
        @Suppress("DEPRECATION")
        val dataPath = c.getStringOrEmpty(MediaStore.Video.Media.DATA)
        val parentFile = dataPath.takeIf { it.isNotBlank() }?.let { File(it).parentFile }
        val bName = parentFile?.name ?: "Device Storage"
        val bId = parentFile?.absolutePath ?: bName
        Triple(bId, bName, dataPath)
      }

    val resolvedStorageLabel =
      if (relPath.contains("/storage/", ignoreCase = true) && !relPath.contains("/emulated/", ignoreCase = true)) {
        "SD Card"
      } else {
        defaultStorageLabel
      }

    return PhoneVideoItem(
      id = "ms_$id",
      contentUri = contentUri,
      displayName = displayName.ifBlank { cleanTitle },
      title = cleanTitle,
      folderId = folderId,
      folderName = folderName,
      relativePath = relPath,
      storageLabel = resolvedStorageLabel,
      durationMs = durationMs,
      sizeBytes = sizeBytes,
      width = width,
      height = height,
      dateModifiedSec = dateModified,
      mimeType = mimeType,
      isSafTreeItem = false,
    )
  }

  private fun classifyVolumeLabel(volumeName: String): String {
    val lower = volumeName.lowercase(Locale.US)
    return when {
      lower == "external" || lower.contains("primary") -> "Internal"
      else -> "External Storage"
    }
  }

  fun groupVideosByFolder(videos: List<PhoneVideoItem>): List<PhoneFolderSummary> =
    videos
      .groupBy { it.folderId to it.folderName }
      .map { (pair, items) ->
        val sorted = items.sortedByDescending { it.dateModifiedSec }
        PhoneFolderSummary(
          folderId = pair.first,
          folderName = pair.second,
          storageLabel = sorted.firstOrNull()?.storageLabel ?: "Internal",
          items = sorted,
          videoCount = sorted.size,
          totalBytes = sorted.sumOf { it.sizeBytes },
        )
      }
      .sortedWith(
        compareByDescending<PhoneFolderSummary> { it.videoCount }.thenBy {
          it.folderName.lowercase(Locale.US)
        }
      )

  fun filterAndSortVideos(
    videos: List<PhoneVideoItem>,
    query: String,
    sortMode: PhoneVideoSortMode,
  ): List<PhoneVideoItem> {
    val q = query.trim()
    val filtered =
      if (q.isBlank()) {
        videos
      } else {
        videos.filter {
          it.title.contains(q, ignoreCase = true) ||
            it.displayName.contains(q, ignoreCase = true) ||
            it.folderName.contains(q, ignoreCase = true)
        }
      }
    return when (sortMode) {
      PhoneVideoSortMode.DATE_DESC -> filtered.sortedByDescending { it.dateModifiedSec }
      PhoneVideoSortMode.NAME_ASC -> filtered.sortedBy { it.title.lowercase(Locale.US) }
      PhoneVideoSortMode.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
      PhoneVideoSortMode.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
    }
  }

  fun getPersistedSafTrees(context: Context): List<SafBreadcrumb> {
    val prefs = context.applicationContext.getSharedPreferences(SAF_PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_SAF_TREES, null) ?: return emptyList()
    val persistedUris =
      context.contentResolver.persistedUriPermissions
        .filter { it.isReadPermission }
        .map { it.uri.toString() }
        .toSet()

    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val treeUri = obj.optString("treeUri")
          val docId = obj.optString("docId")
          val label = obj.optString("label")
          if (treeUri.isNotBlank() && docId.isNotBlank() && (persistedUris.isEmpty() || treeUri in persistedUris)) {
            add(SafBreadcrumb(treeUri = treeUri, documentId = docId, label = label.ifBlank { "Folder" }))
          }
        }
      }
    }.getOrDefault(emptyList())
  }

  fun persistSafTreeUri(context: Context, treeUri: Uri): SafBreadcrumb? {
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        treeUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
    val docId =
      runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
    val folderName =
      queryDocumentDisplayName(context.contentResolver, docUri)
        ?: docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Selected Folder" }

    val crumb =
      SafBreadcrumb(
        treeUri = treeUri.toString(),
        documentId = docId,
        label = folderName,
      )

    val current = getPersistedSafTrees(context).filterNot { it.treeUri == crumb.treeUri } + crumb
    saveSafTrees(context, current)
    return crumb
  }

  fun removeSafTreeUri(context: Context, treeUriString: String) {
    runCatching {
      context.contentResolver.releasePersistableUriPermission(
        Uri.parse(treeUriString),
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
    val next = getPersistedSafTrees(context).filterNot { it.treeUri == treeUriString }
    saveSafTrees(context, next)
  }

  private fun saveSafTrees(context: Context, trees: List<SafBreadcrumb>) {
    val arr = JSONArray()
    trees.forEach { t ->
      arr.put(
        JSONObject().apply {
          put("treeUri", t.treeUri)
          put("docId", t.documentId)
          put("label", t.label)
        }
      )
    }
    context.applicationContext
      .getSharedPreferences(SAF_PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SAF_TREES, arr.toString())
      .apply()
  }

  suspend fun browseSafDirectory(
    context: Context,
    treeUriString: String,
    parentDocumentId: String? = null,
    folderLabel: String = "Folder",
  ): SafDirectoryListing =
    withContext(Dispatchers.IO) {
      val treeUri = Uri.parse(treeUriString)
      val parentId =
        parentDocumentId?.takeIf { it.isNotBlank() }
          ?: runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
          ?: return@withContext SafDirectoryListing(emptyList(), emptyList())

      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
      val projection =
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
          DocumentsContract.Document.COLUMN_SIZE,
          DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

      val subfolders = mutableListOf<SafSubfolder>()
      val videos = mutableListOf<PhoneVideoItem>()

      runCatching {
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
          val idxDocId = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val idxName = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val idxMime = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
          val idxSize = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
          val idxModified = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

          while (c.moveToNext()) {
            val docId = if (idxDocId >= 0) c.getString(idxDocId).orEmpty() else continue
            val name = if (idxName >= 0) c.getString(idxName).orEmpty() else docId
            val mime = if (idxMime >= 0) c.getString(idxMime).orEmpty() else ""
            val size = if (idxSize >= 0 && !c.isNull(idxSize)) c.getLong(idxSize) else 0L
            val modMs = if (idxModified >= 0 && !c.isNull(idxModified)) c.getLong(idxModified) else 0L
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
              subfolders.add(
                SafSubfolder(
                  treeUri = treeUriString,
                  documentId = docId,
                  name = name,
                  documentUri = docUri.toString(),
                )
              )
            } else if (isVideoMimeOrExtension(mime, name)) {
              val extCleanTitle = name.substringBeforeLast('.').ifBlank { name }
              videos.add(
                PhoneVideoItem(
                  id = "saf_${docId.hashCode()}",
                  contentUri = docUri.toString(),
                  displayName = name,
                  title = extCleanTitle,
                  folderId = parentId,
                  folderName = folderLabel,
                  relativePath = docId,
                  storageLabel = "SAF Folder",
                  durationMs = 0L,
                  sizeBytes = size,
                  width = 0,
                  height = 0,
                  dateModifiedSec = modMs / 1000L,
                  mimeType = mime.ifBlank { "video/mp4" },
                  isSafTreeItem = true,
                )
              )
            }
          }
        }
      }

      SafDirectoryListing(
        subfolders = subfolders.sortedBy { it.name.lowercase(Locale.US) },
        videos = videos.sortedBy { it.title.lowercase(Locale.US) },
      )
    }

  suspend fun loadVideoThumbnail(context: Context, uriString: String): Bitmap? =
    withContext(Dispatchers.IO) {
      if (uriString.isBlank()) return@withContext null
      thumbnailCache.get(uriString)?.let { return@withContext it }

      val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
      val appCtx = context.applicationContext

      val loaded =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
          runCatching {
            appCtx.contentResolver.loadThumbnail(uri, Size(320, 180), null)
          }.getOrNull()
        } else null

      val finalBitmap =
        loaded
          ?: runCatching {
            val retriever = MediaMetadataRetriever()
            try {
              if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                retriever.setDataSource(uri.path)
              } else {
                retriever.setDataSource(appCtx, uri)
              }
              retriever.getFrameAtTime(2_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            } finally {
              runCatching { retriever.release() }
            }
          }.getOrNull()

      if (finalBitmap != null) {
        thumbnailCache.put(uriString, finalBitmap)
      }
      finalBitmap
    }

  suspend fun resolveVideoDurationAndSize(
    context: Context,
    uriString: String,
  ): Pair<Long, Pair<Int, Int>> =
    withContext(Dispatchers.IO) {
      if (uriString.isBlank()) return@withContext 0L to (0 to 0)
      runCatching {
        val retriever = MediaMetadataRetriever()
        try {
          val uri = Uri.parse(uriString)
          if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            retriever.setDataSource(uri.path)
          } else {
            retriever.setDataSource(context.applicationContext, uri)
          }
          val dur =
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
              ?: 0L
          val w =
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
              ?: 0
          val h =
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
              ?: 0
          dur to (w to h)
        } finally {
          runCatching { retriever.release() }
        }
      }.getOrDefault(0L to (0 to 0))
    }

  private fun queryDocumentDisplayName(resolver: ContentResolver, docUri: Uri): String? =
    runCatching {
      resolver.query(
        docUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
      }
    }.getOrNull()

  private fun isVideoMimeOrExtension(mime: String, name: String): Boolean {
    if (mime.startsWith("video/", ignoreCase = true)) return true
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return ext in VIDEO_EXTENSIONS
  }

  private fun Cursor.getStringOrEmpty(column: String): String {
    val idx = getColumnIndex(column)
    return if (idx >= 0 && !isNull(idx)) getString(idx).orEmpty() else ""
  }

  private fun Cursor.getLongOrZero(column: String): Long {
    val idx = getColumnIndex(column)
    return if (idx >= 0 && !isNull(idx)) getLong(idx) else 0L
  }

  private fun Cursor.getIntOrZero(column: String): Int {
    val idx = getColumnIndex(column)
    return if (idx >= 0 && !isNull(idx)) getInt(idx) else 0
  }
}
