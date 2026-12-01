package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

/**
 * Provides the configured Firestore database instance with unlimited persistent
 * local disk caching enabled so user watchlists and favorites work offline and
 * synchronize seamlessly with Cloud Firestore once connected.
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
            val cacheSettings =
              PersistentCacheSettings.newBuilder()
                .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                .build()
            db.firestoreSettings =
              FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(cacheSettings)
                .build()
          }
          configured = true
        }
      }
    }
    return db
  }
}
