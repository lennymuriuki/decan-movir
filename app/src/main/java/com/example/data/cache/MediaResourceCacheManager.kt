package com.example.data.cache

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.DecanApplication
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.OkHttpClient

/**
 * Manages a configurable, adaptive media & artwork disk/memory cache (default 500 MB;
 * user options 100 / 250 / 500 / 1024 MB). Splits disk budget 80% image disk cache / 20% HTTP
 * cache and sizes memory cache at 15% of ActivityManager.memoryClass bounded [16 MB, 64 MB].
 * Avoids file-lock leaks on reinstall and respects low-RAM devices (RGB_565, no crossfade).
 */
object MediaResourceCacheManager {
  const val DEFAULT_CACHE_BUDGET_MB = 60
  val ALLOWED_BUDGET_MB_OPTIONS = listOf(60, 100, 250, 500, 1024)
  private const val MIN_MEDIA_CACHE_BYTES = 16L * 1024L * 1024L
  private const val MIN_MEMORY_CACHE_BYTES = 16L * 1024L * 1024L
  private const val MAX_MEMORY_CACHE_BYTES = 64L * 1024L * 1024L
  private const val IMAGE_DISK_SHARE = 0.80
  private const val MAX_MEMORY_CACHE_PERCENT = 0.15

  @Volatile private var sharedImageLoader: ImageLoader? = null
  @Volatile private var activeHttpCache: Cache? = null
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
    val isLowRam = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
    val base = computeMemoryCacheBytesForClassMb(memClassMb)
    return if (isLowRam) minOf(base, MIN_MEMORY_CACHE_BYTES) else base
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
      // Release previous HTTP cache handle before opening a new one on the same directory
      runCatching { current?.memoryCache?.clear() }
      runCatching { activeHttpCache?.close() }
      activeHttpCache = null

      configuredBudgetMb = normalizedMb
      val rootCacheDir = File(appCtx.cacheDir, "decan_media_cache").apply { mkdirs() }
      val totalBudget = computeAdaptiveDiskBudgetBytes(appCtx.cacheDir, normalizedMb)
      val (imageDiskBytes, httpDiskBytes) = computeDiskSplitBytes(totalBudget)
      val lowRam = DecanApplication.isLowRamDevice(appCtx)

      val httpCache = Cache(File(rootCacheDir, "http_cache"), httpDiskBytes)
      activeHttpCache = httpCache

      val imgDispatcher =
        okhttp3.Dispatcher().apply {
          maxRequests = 48
          maxRequestsPerHost = 20
        }
      val okHttpClient =
        DecanApplication.sharedHttpClient
          .newBuilder()
          .dispatcher(imgDispatcher)
          .cache(httpCache)
          .connectTimeout(6, TimeUnit.SECONDS)
          .readTimeout(10, TimeUnit.SECONDS)
          .retryOnConnectionFailure(true)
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
          .allowRgb565(lowRam)
          .crossfade(!lowRam)
          .respectCacheHeaders(false)
          .build()

      Coil.setImageLoader(loader)
      sharedImageLoader = loader
      return loader
    }
  }

  fun trimMemory(level: Int) {
    runCatching {
      val memCache = sharedImageLoader?.memoryCache ?: return
      if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
        level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE
      ) {
        memCache.clear()
      } else {
        memCache.trimMemory(level)
      }
    }
  }

  data class CacheBreakdown(
    val imageCacheBytes: Long,
    val httpCacheBytes: Long,
    val catalogCacheBytes: Long,
    val tempDownloadBytes: Long,
  ) {
    val totalCacheBytes: Long
      get() = imageCacheBytes + httpCacheBytes + catalogCacheBytes + tempDownloadBytes
  }

  fun measureCacheBreakdown(context: Context): CacheBreakdown {
    val appCtx = context.applicationContext
    val mediaRoot = File(appCtx.cacheDir, "decan_media_cache")
    val imageDir = File(mediaRoot, "image_cache")
    val httpDir = File(mediaRoot, "http_cache")
    val catalogDir = File(appCtx.cacheDir, "decan_catalog_cache")
    val tempDlDir = File(appCtx.filesDir, "work_downloads_tmp")
    return CacheBreakdown(
      imageCacheBytes = directorySizeBytes(imageDir),
      httpCacheBytes = directorySizeBytes(httpDir),
      catalogCacheBytes = directorySizeBytes(catalogDir),
      tempDownloadBytes = directorySizeBytes(tempDlDir),
    )
  }

  fun measureCacheSizeBytes(context: Context): Long {
    val breakdown = measureCacheBreakdown(context)
    return breakdown.imageCacheBytes + breakdown.httpCacheBytes + breakdown.catalogCacheBytes
  }

  fun clearImageCache(context: Context) {
    val appCtx = context.applicationContext
    synchronized(this) {
      runCatching {
        sharedImageLoader?.memoryCache?.clear()
        sharedImageLoader?.diskCache?.clear()
      }
      sharedImageLoader = null
    }
    runCatching { File(File(appCtx.cacheDir, "decan_media_cache"), "image_cache").deleteRecursively() }
    installCoilImageLoader(appCtx, configuredBudgetMb, forceReinstall = true)
  }

  fun clearHttpCache(context: Context) {
    val appCtx = context.applicationContext
    synchronized(this) {
      runCatching { activeHttpCache?.close() }
      activeHttpCache = null
      sharedImageLoader = null
    }
    runCatching { File(File(appCtx.cacheDir, "decan_media_cache"), "http_cache").deleteRecursively() }
    installCoilImageLoader(appCtx, configuredBudgetMb, forceReinstall = true)
  }

  fun clearCatalogCache(context: Context) {
    val appCtx = context.applicationContext
    runCatching { File(appCtx.cacheDir, "decan_catalog_cache").deleteRecursively() }
  }

  fun clearTempDownloads(context: Context): Int {
    val appCtx = context.applicationContext
    val tmpDir = File(appCtx.filesDir, "work_downloads_tmp")
    if (!tmpDir.exists()) return 0
    var removed = 0
    tmpDir.listFiles()?.forEach { f ->
      if (f.isFile && runCatching { f.delete() }.getOrDefault(false)) removed++
    }
    return removed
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
    synchronized(this) {
      runCatching {
        sharedImageLoader?.memoryCache?.clear()
        sharedImageLoader?.diskCache?.clear()
      }
      runCatching { activeHttpCache?.close() }
      activeHttpCache = null
      sharedImageLoader = null
    }
    listOf(
      File(appCtx.cacheDir, "decan_media_cache"),
      File(appCtx.cacheDir, "decan_catalog_cache"),
    ).forEach { dir ->
      runCatching { dir.deleteRecursively() }
    }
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
