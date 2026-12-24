package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import com.example.data.cache.MediaResourceCacheManager
import com.example.data.download.StreamDownloadManager
import com.example.util.AppCrashLogStore
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient

/**
 * Process-level application bootstrap for Decan Movie.
 * Installs crash diagnostics early, shares a bounded OkHttpClient pool across
 * networking layers, and trims image/thumbnail caches under memory pressure.
 */
class DecanApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    instance = this
    AppCrashLogStore.install(this)
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
      level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
      level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
    ) {
      MediaResourceCacheManager.trimMemory(level)
      StreamDownloadManager.clearThumbnailCache()
    }
  }

  override fun onLowMemory() {
    super.onLowMemory()
    MediaResourceCacheManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    StreamDownloadManager.clearThumbnailCache()
    AppCrashLogStore.record(
      tag = "MemoryPressure",
      level = "WARN",
      message = "onLowMemory triggered — caches trimmed",
    )
  }

  companion object {
    @Volatile var instance: DecanApplication? = null
      private set

    /**
     * Shared OkHttpClient with bounded connection pool and conservative timeouts
     * so networking layers avoid duplicating threads and socket pools.
     */
    val sharedHttpClient: OkHttpClient by lazy {
      val dispatcher =
        okhttp3.Dispatcher().apply {
          maxRequests = 64
          maxRequestsPerHost = 24
        }
      OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .connectionPool(ConnectionPool(16, 3, TimeUnit.MINUTES))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    }

    fun isLowRamDevice(context: Context?): Boolean {
      val ctx = context ?: instance ?: return false
      val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
      return runCatching { am.isLowRamDevice || am.memoryClass <= 128 }.getOrDefault(false)
    }
  }
}
