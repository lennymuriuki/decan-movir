package com.example.data.cache

import android.app.ActivityManager
import android.content.Context
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.OkHttpClient

/**
 * Manages a configurable, adaptive media & artwork disk/memory cache (default 500 MB;
 * user options 100 / 250 / 500 / 1024 MB). Splits disk budget 80% image disk cache / 20% HTTP
 * cache and sizes memory cache at 15% of ActivityManager.memoryClass bounded [16 MB, 64 MB] (Fix 34).
 */
object MediaResourceCacheManager {
  const val DEFAULT_CACHE_BUDGET_MB = 500
  val ALLOWED_BUDGET_MB_OPTIONS = listOf(100, 250, 500, 1024)
  private const val MIN_MEDIA_CACHE_BYTES = 16L * 1024L * 1024L
  private const val MIN_MEMORY_CACHE_BYTES = 16L * 1024L * 1024L
  private const val MAX_MEMORY_CACHE_BYTES = 64L * 1024L * 1024L
  private const val IMAGE_DISK_SHARE = 0.80
  private const val MAX_MEMORY_CACHE_PERCENT = 0.15

  @Volatile private var sharedImageLoader: ImageLoader? = null
  @Volatile private var configuredBudgetMb: Int = DEFAULT_CACHE_BUDGET_MB

  fun computeAdaptiveDiskBudgetBytes(
    cacheDir: File,
    requestedBudgetMb: Int = configuredBudgetMb,
  ): Long {
    val sanitizedMb = normalizeBudgetMb(requestedBudgetMb)
    val targetBytes = sanitizedMb.toLong() * 1024L * 1024L
    val usable = runCatching { cacheDir.usableSpace }.getOrDefault(targetBytes)
    if (usable <= 0L) return MIN_MEDIA_CACHE_BYTES
    val safeCeiling = (usable / 4L).coerceAtLeast(MIN_MEDIA_CACHE_BYTES)
    return minOf(targetBytes, safeCeiling)
  }

  fun computeDiskSplitBytes(totalDiskBudgetBytes: Long): Pair<Long, Long> {
    val imageBytes = (totalDiskBudgetBytes * IMAGE_DISK_SHARE).toLong()
    val httpBytes = (totalDiskBudgetBytes - imageBytes).coerceAtLeast(4L * 1024L * 1024L)
    return imageBytes to httpBytes
  }

  fun computeMemoryCacheBytes(context: Context): Long {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memClassMb = am?.memoryClass?.coerceAtLeast(64) ?: 128
    return computeMemoryCacheBytesForClassMb(memClassMb)
  }

  internal fun computeMemoryCacheBytesForClassMb(memClassMb: Int): Long {
    val rawBytes = (memClassMb.toLong() * 1024L * 1024L * MAX_MEMORY_CACHE_PERCENT).toLong()
    return rawBytes.coerceIn(MIN_MEMORY_CACHE_BYTES, MAX_MEMORY_CACHE_BYTES)
  }

  fun normalizeBudgetMb(budgetMb: Int): Int =
    ALLOWED_BUDGET_MB_OPTIONS.minByOrNull { kotlin.math.abs(it - budgetMb) }
      ?: DEFAULT_CACHE_BUDGET_MB

  fun installCoilImageLoader(
    context: Context,
    budgetMb: Int = DEFAULT_CACHE_BUDGET_MB,
    forceReinstall: Boolean = false,
  ): ImageLoader {
    val normalizedMb = normalizeBudgetMb(budgetMb)
    val existing = sharedImageLoader
    if (!forceReinstall && existing != null && configuredBudgetMb == normalizedMb) {
      return existing
    }
    synchronized(this) {
      val current = sharedImageLoader
      if (!forceReinstall && current != null && configuredBudgetMb == normalizedMb) {
        return current
      }
      val appCtx = context.applicationContext
      configuredBudgetMb = normalizedMb
      val rootCacheDir = File(appCtx.cacheDir, "decan_media_cache").apply { mkdirs() }
      val totalBudget = computeAdaptiveDiskBudgetBytes(appCtx.cacheDir, normalizedMb)
      val (imageDiskBytes, httpDiskBytes) = computeDiskSplitBytes(totalBudget)

      val okHttpClient =
        OkHttpClient.Builder()
          .cache(Cache(File(rootCacheDir, "http_cache"), httpDiskBytes))
          .connectTimeout(10, TimeUnit.SECONDS)
          .readTimeout(15, TimeUnit.SECONDS)
          .build()

      val loader =
        ImageLoader.Builder(appCtx)
          .okHttpClient(okHttpClient)
          .memoryCache {
            MemoryCache.Builder(appCtx)
              .maxSizeBytes(computeMemoryCacheBytes(appCtx).toInt())
              .build()
          }
          .diskCache {
            DiskCache.Builder()
              .directory(File(rootCacheDir, "image_cache"))
              .maxSizeBytes(imageDiskBytes)
              .build()
          }
          .crossfade(true)
          .build()

      Coil.setImageLoader(loader)
      sharedImageLoader = loader
      return loader
    }
  }

  fun measureCacheSizeBytes(context: Context): Long {
    val appCtx = context.applicationContext
    val mediaDir = File(appCtx.cacheDir, "decan_media_cache")
    val catalogDir = File(appCtx.cacheDir, "decan_catalog_cache")
    return directorySizeBytes(mediaDir) + directorySizeBytes(catalogDir)
  }

  fun formatCacheSize(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
      String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
      String.format(Locale.US, "%.1f MB", mb)
    }
  }

  fun clearAllCaches(context: Context) {
    val appCtx = context.applicationContext
    runCatching {
      sharedImageLoader?.memoryCache?.clear()
      sharedImageLoader?.diskCache?.clear()
    }
    listOf(
      File(appCtx.cacheDir, "decan_media_cache"),
      File(appCtx.cacheDir, "decan_catalog_cache"),
    ).forEach { dir ->
      runCatching { dir.deleteRecursively() }
    }
    sharedImageLoader = null
    installCoilImageLoader(appCtx, configuredBudgetMb, forceReinstall = true)
  }

  private fun directorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    var sum = 0L
    dir.walkTopDown().forEach { f ->
      if (f.isFile) sum += f.length()
    }
    return sum
  }
}
