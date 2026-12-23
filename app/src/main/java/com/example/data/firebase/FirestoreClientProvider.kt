package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.util.AppCrashLogStore
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Provides the configured Firestore database instance with unlimited persistent
 * local disk caching enabled so user watchlists and favorites work offline and
 * synchronize seamlessly with Cloud Firestore once connected (Fixes 14, 27).
 */
object FirestoreClientProvider {
  @Volatile private var configured = false

  fun getDatabase(context: Context): FirebaseFirestore {
    val appContext = context.applicationContext
    val databaseId = appContext.getString(R.string.firestore_database_id)
    val db = FirebaseFirestore.getInstance(databaseId)
    if (!configured) {
      synchronized(this) {
        if (!configured) {
          runCatching {
            val maxCacheBytes =
              if (com.example.DecanApplication.isLowRamDevice(appContext)) 25L * 1024L * 1024L
              else 50L * 1024L * 1024L
            val cacheSettings =
              PersistentCacheSettings.newBuilder()
                .setSizeBytes(maxCacheBytes)
                .build()
            db.firestoreSettings =
              FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(cacheSettings)
                .build()
          }.onSuccess {
            configured = true
          }.onFailure { err ->
            Log.w("FirestoreClient", "Failed to apply Firestore persistent cache settings", err)
            AppCrashLogStore.record(
              tag = "FirestoreClient",
              level = "WARN",
              message = "Persistent settings failed: ${err::class.java.simpleName}",
            )
          }
        }
      }
    }
    return db
  }

  /**
   * Terminates the active Firestore instance and wipes its persistent offline cache on sign-out (Fix 14).
   */
  suspend fun clearCacheAndTerminate(context: Context) {
    val appContext = context.applicationContext
    val databaseId =
      runCatching { appContext.getString(R.string.firestore_database_id) }.getOrNull()
        ?: return
    val db = runCatching { FirebaseFirestore.getInstance(databaseId) }.getOrNull() ?: return
    withTimeoutOrNull(3000L) {
      runCatching { db.terminate().await() }
      runCatching { db.clearPersistence().await() }
    }
    synchronized(this) {
      configured = false
    }
  }
}
