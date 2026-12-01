package com.example.data.firebase

import android.content.Context
import com.example.data.model.Movie
import com.example.data.model.SavedMovieEntry
import com.example.data.model.UserProfile
import com.example.data.model.WatchStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class MyWatchlistSnapshot(
  val entries: List<SavedMovieEntry>,
  val hasPendingWrites: Boolean,
  val isFromCache: Boolean,
  val errorMessage: String? = null,
)

class MovieLibraryRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(FirestoreClientProvider.getDatabase(context))

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

  fun observeLibrary(userId: String): Flow<List<SavedMovieEntry>> =
    observeMyWatchlist(userId).map { it.entries }

  fun observeMyWatchlist(userId: String): Flow<MyWatchlistSnapshot> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Authenticated user mismatch." }
    val path = "users/$uid/$COLLECTION_MY_WATCHLIST"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection(COLLECTION_MY_WATCHLIST)
        .snapshots(MetadataChanges.INCLUDE)
        .map { snapshot ->
          val entries =
            snapshot.toObjects(
              SavedMovieEntry::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          MyWatchlistSnapshot(
            entries = entries,
            hasPendingWrites = snapshot.metadata.hasPendingWrites(),
            isFromCache = snapshot.metadata.isFromCache,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          emit(
            MyWatchlistSnapshot(
              entries = emptyList(),
              hasPendingWrites = false,
              isFromCache = true,
              errorMessage = "Cloud watchlist temporarily unavailable. Working offline.",
            )
          )
        }
    )
  }.catch { error ->
    if (error is CancellationException) throw error
    handleFirestoreError(error, OperationType.LIST, "users/{uid}/$COLLECTION_MY_WATCHLIST")
    emit(
      MyWatchlistSnapshot(
        entries = emptyList(),
        hasPendingWrites = false,
        isFromCache = true,
        errorMessage = "Cloud watchlist temporarily unavailable. Working offline.",
      )
    )
  }

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Authenticated user mismatch." }
    val path = "users/$uid"
    emitAll(
      db.collection("users")
        .document(uid)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              UserProfile::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else {
            null
          }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          emit(null)
        }
    )
  }.catch { error ->
    if (error is CancellationException) throw error
    handleFirestoreError(error, OperationType.GET, "users/{uid}")
    emit(null)
  }

  suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
    val path = "users/${user.uid}"
    return try {
      val uid = requireUserId()
      check(uid == user.uid) { "Signed-in user changed; refusing profile write." }
      val docRef = db.collection("users").document(uid)
      val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
      val existing =
        withTimeoutOrNull(2500L) { docRef.get().await() } ?: cached
      val displayName =
        (user.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "Cinema Viewer").take(80)
      val email = user.email?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
      val photoUrl = user.photoUrl?.toString()?.take(500)?.takeIf { it.isNotEmpty() }

      if (existing == null || !existing.exists()) {
        val createPayload =
          mapOf(
            "userId" to uid,
            "displayName" to displayName,
            "email" to email,
            "photoUrl" to photoUrl,
            "preferredGenre" to "All",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null }
        docRef.set(createPayload)
      } else {
        val updatePayload =
          mapOf(
            "displayName" to displayName,
            "email" to email,
            "photoUrl" to photoUrl,
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null }
        docRef.update(updatePayload)
      }
      withTimeoutOrNull(WRITE_CONFIRM_TIMEOUT_MS) { db.waitForPendingWrites().await() }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  /**
   * Migrates any pre-existing documents from legacy `users/{uid}/library` into
   * `users/{uid}/my_watchlist` without overwriting newer watchlist entries (Fix 28).
   */
  suspend fun migrateLegacyLibraryIfNeeded(userId: String): Result<Int> {
    val legacyPath = "users/$userId/$COLLECTION_LEGACY_LIBRARY"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Authenticated user mismatch." }
      val watchlistCol =
        db.collection("users").document(uid).collection(COLLECTION_MY_WATCHLIST)
      var migratedCount = 0

      val legacySnap =
        withTimeoutOrNull(3000L) {
          db.collection("users").document(uid).collection(COLLECTION_LEGACY_LIBRARY).get().await()
        }
      if (legacySnap != null && !legacySnap.isEmpty) {
        val existingDocs =
          runCatching { watchlistCol.get(Source.CACHE).await().documents.map { it.id }.toSet() }
            .getOrDefault(emptySet())
        val legacyEntries =
          legacySnap.toObjects(
            SavedMovieEntry::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        legacyEntries.forEach { entry ->
          val safeMovieId = Movie.sanitizeId(entry.movieId.ifBlank { entry.id })
          if (safeMovieId !in existingDocs) {
            val destRef = watchlistCol.document(safeMovieId)
            val destSnap = withTimeoutOrNull(2000L) { destRef.get().await() }
            if (destSnap == null || !destSnap.exists()) {
              destRef.set(buildCreatePayload(uid, safeMovieId, entry))
              migratedCount++
            }
          }
        }
      }

      // Migrate any collision-prone legacySanitizeId documents inside my_watchlist only when needed
      val watchlistSnap =
        withTimeoutOrNull(3000L) { watchlistCol.get().await() }
          ?: runCatching { watchlistCol.get(Source.CACHE).await() }.getOrNull()
      if (watchlistSnap != null && !watchlistSnap.isEmpty) {
        val docsById = watchlistSnap.documents.associateBy { it.id }
        watchlistSnap.documents.forEach { doc ->
          val entry =
            runCatching {
              doc.toObject(
                SavedMovieEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )
            }.getOrNull() ?: return@forEach
          val rawSourceId = entry.movieId.ifBlank { doc.id }
          val newId = Movie.sanitizeId(rawSourceId)
          if (doc.id != newId && !docsById.containsKey(newId)) {
            watchlistCol.document(newId).set(buildCreatePayload(uid, newId, entry))
            doc.reference.delete()
            migratedCount++
          }
        }
      }

      if (migratedCount > 0) {
        withTimeoutOrNull(WRITE_CONFIRM_TIMEOUT_MS) { db.waitForPendingWrites().await() }
      }
      Result.success(migratedCount)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, legacyPath)
      Result.failure(e)
    }
  }

  /**
   * Forces a server sync check and flushes pending local writes to Cloud Firestore backup.
   */
  suspend fun syncCloudBackup(): Result<Int> {
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$COLLECTION_MY_WATCHLIST"
    return try {
      val uid = requireUserId()
      path = "users/$uid/$COLLECTION_MY_WATCHLIST"
      withTimeoutOrNull(4000L) { db.waitForPendingWrites().await() }
      val serverSnap =
        db.collection("users")
          .document(uid)
          .collection(COLLECTION_MY_WATCHLIST)
          .get(Source.SERVER)
          .await()
      Result.success(serverSnap.size())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path)
      Result.failure(e)
    }
  }

  suspend fun updatePreferredGenre(genre: String): Result<Unit> {
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
      path = docRef.path
      docRef.update(
        mapOf(
          "preferredGenre" to genre.trim().ifBlank { "All" }.take(40),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      )
      withTimeoutOrNull(WRITE_CONFIRM_TIMEOUT_MS) { db.waitForPendingWrites().await() }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun saveOrUpdateLibraryEntry(
    movie: Movie,
    watchStatus: WatchStatus,
    favorite: Boolean,
    personalRating: Int,
    personalNote: String?,
  ): Result<Unit> {
    val safeMovieId = Movie.sanitizeId(movie.id)
    val legacyMovieId = Movie.legacySanitizeId(movie.id)
    var path =
      "users/${auth.currentUser?.uid ?: "unauthenticated"}/$COLLECTION_MY_WATCHLIST/$safeMovieId"
    return try {
      val uid = requireUserId()
      val collection =
        db.collection("users")
          .document(uid)
          .collection(COLLECTION_MY_WATCHLIST)
      val docRef = collection.document(safeMovieId)
      path = docRef.path

      val safeTitle = movie.title.trim().ifBlank { "Untitled Film" }.take(200)
      val safeDirector = movie.director.trim().take(120)
      val safeGenre = movie.genre.trim().ifBlank { "Cinema" }.take(60)
      val safeYear = movie.releaseYear.trim().take(10)
      val safePoster = movie.posterUrl.trim().take(500)
      val safePreview = movie.previewUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
      val safeSynopsis = movie.synopsis.trim().take(2000).takeIf { it.isNotEmpty() }
      val safeRuntime = movie.runtimeMinutes.coerceIn(0, 1000)
      val safeContentRating = movie.contentRating.trim().take(20).takeIf { it.isNotEmpty() }
      val safeRating = personalRating.coerceIn(0, 5)
      val safeNote = personalNote?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }

      val cached = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
      val existingSnapshot =
        if (cached != null && cached.exists()) cached
        else withTimeoutOrNull(2000L) { docRef.get().await() } ?: cached

      // Migrate legacy document ID cleanly if present before updating (Fix 28)
      if ((existingSnapshot == null || !existingSnapshot.exists()) && legacyMovieId != safeMovieId) {
        val legacyDocRef = collection.document(legacyMovieId)
        val legacySnap =
          runCatching { legacyDocRef.get(Source.CACHE).await() }.getOrNull()
            ?: withTimeoutOrNull(1500L) { legacyDocRef.get().await() }
        if (legacySnap != null && legacySnap.exists()) {
          legacyDocRef.delete()
        }
      }

      if (existingSnapshot == null || !existingSnapshot.exists()) {
        val createPayload =
          mapOf(
            "userId" to uid,
            "movieId" to safeMovieId,
            "title" to safeTitle,
            "director" to safeDirector,
            "genre" to safeGenre,
            "releaseYear" to safeYear,
            "posterUrl" to safePoster,
            "previewUrl" to safePreview,
            "synopsis" to safeSynopsis,
            "runtimeMinutes" to safeRuntime,
            "contentRating" to safeContentRating,
            "watchStatus" to watchStatus.name,
            "favorite" to favorite,
            "personalRating" to safeRating,
            "personalNote" to safeNote,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null }
        // Offline-first: enqueue write into local persistent cache without awaiting server ACK (Fix 25)
        docRef.set(createPayload)
      } else {
        // Use FieldValue.delete() when optional fields are cleared on update (Fix 26)
        val updatePayload =
          mapOf<String, Any>(
            "title" to safeTitle,
            "director" to safeDirector,
            "genre" to safeGenre,
            "releaseYear" to safeYear,
            "posterUrl" to safePoster,
            "previewUrl" to (safePreview ?: FieldValue.delete()),
            "synopsis" to (safeSynopsis ?: FieldValue.delete()),
            "runtimeMinutes" to safeRuntime,
            "contentRating" to (safeContentRating ?: FieldValue.delete()),
            "watchStatus" to watchStatus.name,
            "favorite" to favorite,
            "personalRating" to safeRating,
            "personalNote" to (safeNote ?: FieldValue.delete()),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        docRef.update(updatePayload)
      }
      withTimeoutOrNull(WRITE_CONFIRM_TIMEOUT_MS) { db.waitForPendingWrites().await() }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun removeFromLibrary(movieId: String): Result<Unit> {
    val safeMovieId = Movie.sanitizeId(movieId)
    val legacyMovieId = Movie.legacySanitizeId(movieId)
    var path =
      "users/${auth.currentUser?.uid ?: "unauthenticated"}/$COLLECTION_MY_WATCHLIST/$safeMovieId"
    return try {
      val uid = requireUserId()
      val col =
        db.collection("users")
          .document(uid)
          .collection(COLLECTION_MY_WATCHLIST)
      val docRef = col.document(safeMovieId)
      path = docRef.path
      docRef.delete()
      if (legacyMovieId != safeMovieId) {
        col.document(legacyMovieId).delete()
      }
      withTimeoutOrNull(WRITE_CONFIRM_TIMEOUT_MS) { db.waitForPendingWrites().await() }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  private fun buildCreatePayload(
    uid: String,
    safeMovieId: String,
    entry: SavedMovieEntry,
  ): Map<String, Any> =
    mapOf(
      "userId" to uid,
      "movieId" to safeMovieId,
      "title" to entry.title.trim().ifBlank { "Untitled Film" }.take(200),
      "director" to entry.director.trim().take(120),
      "genre" to entry.genre.trim().ifBlank { "Cinema" }.take(60),
      "releaseYear" to entry.releaseYear.trim().take(10),
      "posterUrl" to entry.posterUrl.trim().take(500),
      "previewUrl" to entry.previewUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
      "synopsis" to entry.synopsis?.trim()?.take(2000)?.takeIf { it.isNotEmpty() },
      "runtimeMinutes" to entry.runtimeMinutes.toInt().coerceIn(0, 1000),
      "contentRating" to entry.contentRating?.trim()?.take(20)?.takeIf { it.isNotEmpty() },
      "watchStatus" to entry.watchStatusEnum().name,
      "favorite" to entry.favorite,
      "personalRating" to entry.personalRating.toInt().coerceIn(0, 5),
      "personalNote" to entry.personalNote?.trim()?.take(1000)?.takeIf { it.isNotEmpty() },
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null }.mapValues { it.value!! }

  companion object {
    const val COLLECTION_MY_WATCHLIST = "my_watchlist"
    const val COLLECTION_LEGACY_LIBRARY = "library"
    private const val WRITE_CONFIRM_TIMEOUT_MS = 2500L
  }
}
