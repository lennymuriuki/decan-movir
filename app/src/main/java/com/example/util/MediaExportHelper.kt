package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Safely shares or exports downloaded and system movies using FileProvider (for file:// URIs)
 * and Storage Access Framework (CreateDocument) with zero broad storage permissions.
 */
object MediaExportHelper {

  fun resolveShareableUri(context: Context, uriString: String): Uri? {
    val clean = uriString.trim()
    if (clean.isBlank()) return null
    val parsed = runCatching { Uri.parse(clean) }.getOrNull() ?: return null
    return when (parsed.scheme?.lowercase()) {
      "content" -> parsed
      "file" -> {
        val path = parsed.path ?: return null
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null
        runCatching {
          FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
      }
      null -> {
        val file = File(clean)
        if (!file.exists() || !file.canRead()) return null
        runCatching {
          FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
      }
      else -> null
    }
  }

  fun detectMimeType(uriString: String, fallbackMime: String? = null): String {
    if (!fallbackMime.isNullOrBlank() && fallbackMime.startsWith("video/")) {
      return fallbackMime
    }
    val ext =
      uriString.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
    return when (ext) {
      "mkv" -> "video/x-matroska"
      "webm" -> "video/webm"
      "mov" -> "video/quicktime"
      "avi" -> "video/x-msvideo"
      "m4v", "mp4" -> "video/mp4"
      else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/mp4"
    }
  }

  fun buildSuggestedExportFilename(title: String, uriString: String, mimeType: String? = null): String {
    val sanitized =
      title
        .replace(Regex("[^A-Za-z0-9._\\- ]"), "")
        .replace(Regex("\\s+"), "_")
        .trim('_', '.', ' ')
        .take(64)
        .ifBlank { "DecanMovie" }
    val resolvedMime = detectMimeType(uriString, mimeType)
    val ext =
      when {
        resolvedMime.contains("matroska") -> "mkv"
        resolvedMime.contains("webm") -> "webm"
        resolvedMime.contains("quicktime") -> "mov"
        else -> "mp4"
      }
    return if (sanitized.endsWith(".$ext", ignoreCase = true)) sanitized else "$sanitized.$ext"
  }

  fun shareVideo(
    context: Context,
    uriString: String,
    title: String,
    mimeType: String? = null,
  ): Result<Unit> =
    runCatching {
      val shareUri =
        resolveShareableUri(context, uriString)
          ?: throw IllegalStateException("Video file is no longer accessible on device.")
      val mime = detectMimeType(uriString, mimeType)
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = mime
          putExtra(Intent.EXTRA_STREAM, shareUri)
          putExtra(Intent.EXTRA_SUBJECT, title)
          putExtra(Intent.EXTRA_TEXT, "$title — shared from Decan Movie")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      val chooser =
        Intent.createChooser(intent, "Export or Share \"$title\"").apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(chooser)
    }

  suspend fun exportVideoToDocumentUri(
    context: Context,
    sourceUriString: String,
    destinationUri: Uri,
  ): Result<Long> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val sourceParsed = Uri.parse(sourceUriString)
        val inputStream =
          when (sourceParsed.scheme?.lowercase()) {
            "content" -> resolver.openInputStream(sourceParsed)
            "file" -> sourceParsed.path?.let { File(it) }?.takeIf { it.exists() }?.inputStream()
            null -> File(sourceUriString).takeIf { it.exists() }?.inputStream()
            else -> null
          } ?: throw IllegalStateException("Could not read source video file.")

        var copiedBytes = 0L
        inputStream.use { input ->
          val output =
            resolver.openOutputStream(destinationUri, "w")
              ?: throw IllegalStateException("Could not open export destination.")
          output.use { out ->
            val buf = ByteArray(64 * 1024)
            while (true) {
              val read = input.read(buf)
              if (read <= 0) break
              out.write(buf, 0, read)
              copiedBytes += read
            }
            out.flush()
          }
        }
        if (copiedBytes <= 0L) {
          throw IllegalStateException("Exported video file was empty.")
        }
        copiedBytes
      }
    }

  data class BatchExportItem(
    val sourceUriString: String,
    val title: String,
    val mimeType: String? = null,
  )

  data class BatchExportSummary(
    val exportedCount: Int,
    val failedCount: Int,
    val totalBytes: Long,
    val firstError: String? = null,
  )

  suspend fun exportVideosToTreeUri(
    context: Context,
    treeUri: Uri,
    items: List<BatchExportItem>,
    onProgress: ((completed: Int, total: Int, currentTitle: String) -> Unit)? = null,
  ): BatchExportSummary =
    withContext(Dispatchers.IO) {
      val resolver = context.contentResolver
      val parentDocUri =
        android.provider.DocumentsContract.buildDocumentUriUsingTree(
          treeUri,
          android.provider.DocumentsContract.getTreeDocumentId(treeUri),
        )
      var exported = 0
      var failed = 0
      var totalBytes = 0L
      var firstError: String? = null
      items.forEachIndexed { index, item ->
        onProgress?.invoke(index, items.size, item.title)
        val mime = detectMimeType(item.sourceUriString, item.mimeType)
        val filename = buildSuggestedExportFilename(item.title, item.sourceUriString, mime)
        val createResult =
          runCatching {
            val destUri =
              android.provider.DocumentsContract.createDocument(resolver, parentDocUri, mime, filename)
                ?: throw IllegalStateException("Could not create \"$filename\" in selected folder.")
            val bytes =
              exportVideoToDocumentUri(context, item.sourceUriString, destUri).getOrElse { err ->
                runCatching { android.provider.DocumentsContract.deleteDocument(resolver, destUri) }
                throw err
              }
            bytes
          }
        createResult
          .onSuccess { bytes ->
            exported++
            totalBytes += bytes
          }
          .onFailure { err ->
            failed++
            if (firstError == null) firstError = err.localizedMessage ?: "Export failed"
          }
      }
      onProgress?.invoke(items.size, items.size, "")
      BatchExportSummary(
        exportedCount = exported,
        failedCount = failed,
        totalBytes = totalBytes,
        firstError = firstError,
      )
    }
}
