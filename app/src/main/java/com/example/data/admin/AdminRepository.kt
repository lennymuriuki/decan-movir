package com.example.data.admin

import android.content.Context
import com.example.DecanApplication
import com.example.data.cache.MediaResourceCacheManager
import com.example.data.firebase.FirestoreClientProvider
import com.example.data.model.Movie
import com.example.data.remote.moviebox.MovieBoxCrypto
import com.example.util.UrlValidator
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Firestore-backed repository for reviews, broken-link reports, catalog overrides,
 * home merchandising, announcements, and live HTTP Range/HEAD stream health checks.
 */
class AdminRepository(private val context: Context) {
  private val appContext = context.applicationContext

  private fun db() =
    if (FirebaseApp.getApps(appContext).isNotEmpty()) {
      runCatching { FirestoreClientProvider.getDatabase(appContext) }.getOrNull()
    } else null

  suspend fun loadReviewsForMovie(movieId: String, limit: Long = 40): List<MovieReview> =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext emptyList()
      runCatching {
        val snap =
          db.collection(COL_REVIEWS)
            .whereEqualTo("movieId", movieId)
            .limit(limit)
            .get()
            .await()
        snap.documents
          .mapNotNull { doc ->
            val flagged = doc.getBoolean("flagged") ?: false
            if (flagged) return@mapNotNull null
            MovieReview(
              id = doc.id,
              userId = doc.getString("userId").orEmpty(),
              userName = doc.getString("userName").orEmpty().ifBlank { "Viewer" },
              movieId = doc.getString("movieId").orEmpty(),
              movieTitle = doc.getString("movieTitle").orEmpty(),
              rating = (doc.getLong("rating") ?: 0L).toInt(),
              reviewText = doc.getString("reviewText").orEmpty(),
              flagged = false,
              createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            )
          }
          .sortedByDescending { it.createdAtMs }
      }.getOrDefault(emptyList())
    }

  suspend fun submitReview(
    userId: String,
    userName: String,
    movie: Movie,
    rating: Int,
    reviewText: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Sign in with Google to submit a review.")
        val safeRating = rating.coerceIn(1, 10)
        val safeText = reviewText.trim().take(1000)
        require(safeText.isNotEmpty()) { "Please write a short review." }
        val safeId = Movie.sanitizeId("${movie.id}_${userId}").take(120)
        val now = Timestamp.now()
        val payload =
          mapOf(
            "userId" to userId,
            "userName" to userName.trim().take(80).ifBlank { "Viewer" },
            "movieId" to movie.id.take(120),
            "movieTitle" to movie.title.trim().take(200),
            "rating" to safeRating,
            "reviewText" to safeText,
            "flagged" to false,
            "createdAt" to now,
            "updatedAt" to now,
          )
        db.collection(COL_REVIEWS).document(safeId).set(payload).await()
        Unit
      }
    }

  suspend fun submitStreamReport(
    reporterUid: String,
    movie: Movie,
    season: Int,
    episode: Int,
    reason: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Sign in with Google to report a broken stream.")
        val safeReason = reason.trim().take(500).ifBlank { "Stream failed to load or play." }
        val now = Timestamp.now()
        val docRef = db.collection(COL_REPORTS).document()
        val payload =
          mapOf(
            "reporterUid" to reporterUid,
            "movieId" to movie.id.take(120),
            "movieTitle" to movie.title.trim().take(200),
            "subjectId" to movie.subjectId.take(64),
            "season" to season.coerceAtLeast(0),
            "episode" to episode.coerceAtLeast(0),
            "reason" to safeReason,
            "status" to StreamReport.STATUS_OPEN,
            "createdAt" to now,
          )
        docRef.set(payload).await()
        Unit
      }
    }

  suspend fun loadAllReports(limit: Long = 50): List<StreamReport> =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext emptyList()
      runCatching {
        db.collection(COL_REPORTS)
          .orderBy("createdAt", Query.Direction.DESCENDING)
          .limit(limit)
          .get()
          .await()
          .documents
          .map { doc ->
            StreamReport(
              id = doc.id,
              reporterUid = doc.getString("reporterUid").orEmpty(),
              movieId = doc.getString("movieId").orEmpty(),
              movieTitle = doc.getString("movieTitle").orEmpty(),
              subjectId = doc.getString("subjectId").orEmpty(),
              season = (doc.getLong("season") ?: 0L).toInt(),
              episode = (doc.getLong("episode") ?: 0L).toInt(),
              reason = doc.getString("reason").orEmpty(),
              status = doc.getString("status").orEmpty().ifBlank { StreamReport.STATUS_OPEN },
              createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            )
          }
      }.getOrDefault(emptyList())
    }

  suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        require(status in setOf(StreamReport.STATUS_OPEN, StreamReport.STATUS_RESOLVED, StreamReport.STATUS_DISMISSED))
        db.collection(COL_REPORTS).document(reportId).update("status", status).await()
        Unit
      }
    }

  suspend fun loadRecentReviews(limit: Long = 50): List<MovieReview> =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext emptyList()
      runCatching {
        db.collection(COL_REVIEWS)
          .orderBy("createdAt", Query.Direction.DESCENDING)
          .limit(limit)
          .get()
          .await()
          .documents
          .map { doc ->
            MovieReview(
              id = doc.id,
              userId = doc.getString("userId").orEmpty(),
              userName = doc.getString("userName").orEmpty().ifBlank { "Viewer" },
              movieId = doc.getString("movieId").orEmpty(),
              movieTitle = doc.getString("movieTitle").orEmpty(),
              rating = (doc.getLong("rating") ?: 0L).toInt(),
              reviewText = doc.getString("reviewText").orEmpty(),
              flagged = doc.getBoolean("flagged") ?: false,
              createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            )
          }
      }.getOrDefault(emptyList())
    }

  suspend fun setReviewFlagged(reviewId: String, flagged: Boolean): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        db.collection(COL_REVIEWS)
          .document(reviewId)
          .update(mapOf("flagged" to flagged, "updatedAt" to Timestamp.now()))
          .await()
        Unit
      }
    }

  suspend fun deleteReview(reviewId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        db.collection(COL_REVIEWS).document(reviewId).delete().await()
        Unit
      }
    }

  suspend fun saveCatalogOverride(item: CatalogOverride, adminUid: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        val docId = Movie.sanitizeId(item.id.ifBlank { item.movieId.ifBlank { item.title } }).take(120)
        val payload =
          mapOf(
            "movieId" to item.movieId.ifBlank { docId }.take(120),
            "title" to item.title.trim().take(200),
            "posterUrl" to item.posterUrl.trim().take(600),
            "backdropUrl" to item.backdropUrl.trim().take(600),
            "synopsis" to item.synopsis.trim().take(2000),
            "genre" to item.genre.trim().take(60).ifBlank { "Drama" },
            "releaseYear" to item.releaseYear.trim().take(10),
            "ageRating" to item.ageRating.trim().take(20).ifBlank { "PG-13" },
            "streamUrl" to item.streamUrl.trim().take(1000),
            "streamFormat" to item.streamFormat.trim().take(16).ifBlank { "MP4" },
            "subtitleUrl" to item.subtitleUrl.trim().take(1000),
            "subtitleLang" to item.subtitleLang.trim().take(40).ifBlank { "English" },
            "audioLang" to item.audioLang.trim().take(40).ifBlank { "Original" },
            "status" to item.status.ifBlank { CatalogOverride.STATUS_PUBLISHED },
            "featured" to item.featured,
            "updatedBy" to adminUid,
            "updatedAt" to Timestamp.now(),
          )
        db.collection(COL_CATALOG_OVERRIDES).document(docId).set(payload).await()
        Unit
      }
    }

  suspend fun loadCatalogOverrides(limit: Long = 100): List<CatalogOverride> =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext emptyList()
      runCatching {
        db.collection(COL_CATALOG_OVERRIDES)
          .limit(limit)
          .get()
          .await()
          .documents
          .map { doc ->
            CatalogOverride(
              id = doc.id,
              movieId = doc.getString("movieId").orEmpty(),
              title = doc.getString("title").orEmpty(),
              posterUrl = doc.getString("posterUrl").orEmpty(),
              backdropUrl = doc.getString("backdropUrl").orEmpty(),
              synopsis = doc.getString("synopsis").orEmpty(),
              genre = doc.getString("genre").orEmpty().ifBlank { "Drama" },
              releaseYear = doc.getString("releaseYear").orEmpty(),
              ageRating = doc.getString("ageRating").orEmpty().ifBlank { "PG-13" },
              streamUrl = doc.getString("streamUrl").orEmpty(),
              streamFormat = doc.getString("streamFormat").orEmpty().ifBlank { "MP4" },
              subtitleUrl = doc.getString("subtitleUrl").orEmpty(),
              subtitleLang = doc.getString("subtitleLang").orEmpty().ifBlank { "English" },
              audioLang = doc.getString("audioLang").orEmpty().ifBlank { "Original" },
              status = doc.getString("status").orEmpty().ifBlank { CatalogOverride.STATUS_PUBLISHED },
              featured = doc.getBoolean("featured") ?: false,
              updatedAtMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
            )
          }
          .sortedByDescending { it.updatedAtMs }
      }.getOrDefault(emptyList())
    }

  suspend fun deleteCatalogOverride(itemId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        db.collection(COL_CATALOG_OVERRIDES).document(itemId).delete().await()
        Unit
      }
    }

  suspend fun loadAdminAppConfig(): AdminAppConfig =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext AdminAppConfig()
      runCatching {
        val doc = db.collection(COL_HOME_CONFIG).document(DOC_APP_LIMITS).get().await()
        if (!doc.exists()) return@runCatching AdminAppConfig()
        AdminAppConfig(
          cacheBudgetMb =
            MediaResourceCacheManager.normalizeBudgetMb(
              (doc.getLong("cacheBudgetMb") ?: MediaResourceCacheManager.DEFAULT_CACHE_BUDGET_MB.toLong()).toInt()
            ),
          heroTitleOverride = doc.getString("heroTitleOverride").orEmpty(),
          heroMovieId = doc.getString("heroMovieId").orEmpty(),
          customCollectionTitle = doc.getString("customCollectionTitle").orEmpty(),
          customCollectionGenre = doc.getString("customCollectionGenre").orEmpty(),
          maintenanceBanner = doc.getString("maintenanceBanner").orEmpty(),
        )
      }.getOrDefault(AdminAppConfig())
    }

  suspend fun saveAdminAppConfig(config: AdminAppConfig, adminUid: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        val payload =
          mapOf(
            "cacheBudgetMb" to MediaResourceCacheManager.normalizeBudgetMb(config.cacheBudgetMb),
            "heroTitleOverride" to config.heroTitleOverride.trim().take(120),
            "heroMovieId" to config.heroMovieId.trim().take(120),
            "customCollectionTitle" to config.customCollectionTitle.trim().take(80),
            "customCollectionGenre" to config.customCollectionGenre.trim().take(40),
            "maintenanceBanner" to config.maintenanceBanner.trim().take(240),
            "updatedBy" to adminUid,
            "updatedAt" to Timestamp.now(),
          )
        db.collection(COL_HOME_CONFIG).document(DOC_APP_LIMITS).set(payload).await()
        Unit
      }
    }

  suspend fun publishAnnouncement(title: String, message: String, targetMovieId: String = ""): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        val docRef = db.collection(COL_ANNOUNCEMENTS).document()
        docRef.set(
          mapOf(
            "title" to title.trim().take(120),
            "message" to message.trim().take(500),
            "targetMovieId" to targetMovieId.trim().take(120),
            "active" to true,
            "createdAt" to Timestamp.now(),
          )
        ).await()
        Unit
      }
    }

  suspend fun loadAnnouncements(limit: Long = 20): List<HomeAnnouncement> =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext emptyList()
      runCatching {
        db.collection(COL_ANNOUNCEMENTS)
          .orderBy("createdAt", Query.Direction.DESCENDING)
          .limit(limit)
          .get()
          .await()
          .documents
          .map { doc ->
            HomeAnnouncement(
              id = doc.id,
              title = doc.getString("title").orEmpty(),
              message = doc.getString("message").orEmpty(),
              targetMovieId = doc.getString("targetMovieId").orEmpty(),
              active = doc.getBoolean("active") ?: true,
              createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            )
          }
      }.getOrDefault(emptyList())
    }

  suspend fun loadUserRoles(limit: Long = 50): List<ManagedUserRole> =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext emptyList()
      runCatching {
        db.collection(COL_USER_ROLES)
          .limit(limit)
          .get()
          .await()
          .documents
          .map { doc ->
            ManagedUserRole(
              uid = doc.id,
              displayName = doc.getString("displayName").orEmpty(),
              role = doc.getString("role").orEmpty().ifBlank { "VIEWER" },
              banned = doc.getBoolean("banned") ?: false,
              updatedAtMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
            )
          }
      }.getOrDefault(emptyList())
    }

  suspend fun upsertUserRole(uid: String, displayName: String, role: String, banned: Boolean): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        val cleanUid = uid.trim().take(128)
        require(cleanUid.isNotBlank()) { "User UID is required." }
        require(role in setOf("VIEWER", "MODERATOR", "EDITOR")) { "Invalid role." }
        db.collection(COL_USER_ROLES)
          .document(cleanUid)
          .set(
            mapOf(
              "displayName" to displayName.trim().take(80),
              "role" to role,
              "banned" to banned,
              "updatedAt" to Timestamp.now(),
            )
          )
          .await()
        Unit
      }
    }

  /**
   * Real HTTP Range probe against a stream/API endpoint (with optional Referer header).
   */
  suspend fun checkStreamUrlHealth(
    label: String,
    url: String,
    referer: String? = null,
  ): StreamHealthResult =
    withContext(Dispatchers.IO) {
      if (!UrlValidator.isSafeHttpsUrl(url)) {
        return@withContext StreamHealthResult(
          label = label,
          url = url,
          httpCode = 0,
          contentType = "",
          latencyMs = 0L,
          ok = false,
          detail = "Invalid HTTPS URL",
        )
      }
      val start = System.currentTimeMillis()
      runCatching {
        val req =
          Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
            .header("Range", "bytes=0-1023")
            .apply { if (!referer.isNullOrBlank()) header("Referer", referer) }
            .build()
        DecanApplication.sharedHttpClient.newCall(req).execute().use { resp ->
          val latency = System.currentTimeMillis() - start
          val cType = resp.header("Content-Type").orEmpty()
          val ok = resp.code in setOf(200, 206) && !cType.contains("text/html", ignoreCase = true)
          StreamHealthResult(
            label = label,
            url = url,
            httpCode = resp.code,
            contentType = cType,
            latencyMs = latency,
            ok = ok,
            detail = if (ok) "Healthy (${latency}ms)" else "HTTP ${resp.code} $cType",
          )
        }
      }.getOrElse { err ->
        StreamHealthResult(
          label = label,
          url = url,
          httpCode = 0,
          contentType = "",
          latencyMs = System.currentTimeMillis() - start,
          ok = false,
          detail = err.message ?: err::class.java.simpleName,
        )
      }
    }

  suspend fun loadMovieLikes(movieId: String, currentUid: String?): MovieLikeStats =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext MovieLikeStats()
      runCatching {
        val snap =
          db.collection(COL_MOVIE_LIKES)
            .whereEqualTo("movieId", movieId.take(120))
            .limit(500)
            .get()
            .await()
        val docs = snap.documents
        val likedByMe = !currentUid.isNullOrBlank() && docs.any { it.getString("userId") == currentUid }
        MovieLikeStats(count = docs.size, likedByMe = likedByMe)
      }.getOrDefault(MovieLikeStats())
    }

  suspend fun toggleMovieLike(userId: String, movieId: String, like: Boolean): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Sign in with Google to sync likes.")
        val safeMovieId = movieId.trim().take(120)
        val docId = Movie.sanitizeId("${safeMovieId}_${userId}").take(120)
        val ref = db.collection(COL_MOVIE_LIKES).document(docId)
        if (like) {
          ref
            .set(
              mapOf(
                "movieId" to safeMovieId,
                "userId" to userId,
                "createdAt" to FieldValue.serverTimestamp(),
              )
            )
            .await()
        } else {
          ref.delete().await()
        }
        Unit
      }
    }

  suspend fun enrichReviewsWithLikes(
    reviews: List<MovieReview>,
    currentUid: String?,
  ): List<MovieReview> =
    withContext(Dispatchers.IO) {
      if (reviews.isEmpty()) return@withContext reviews
      val db = db() ?: return@withContext reviews
      reviews.map { rev ->
        val stats =
          runCatching {
            val snap =
              db.collection(COL_REVIEW_LIKES)
                .whereEqualTo("reviewId", rev.id.take(120))
                .limit(200)
                .get()
                .await()
            val liked = !currentUid.isNullOrBlank() && snap.documents.any { it.getString("userId") == currentUid }
            snap.size() to liked
          }.getOrDefault(0 to false)
        rev.copy(likeCount = stats.first, likedByMe = stats.second)
      }
    }

  suspend fun toggleReviewLike(userId: String, reviewId: String, like: Boolean): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Sign in with Google to like comments.")
        val safeReviewId = reviewId.trim().take(120)
        val docId = Movie.sanitizeId("${safeReviewId}_${userId}").take(120)
        val ref = db.collection(COL_REVIEW_LIKES).document(docId)
        if (like) {
          ref
            .set(
              mapOf(
                "reviewId" to safeReviewId,
                "userId" to userId,
                "createdAt" to FieldValue.serverTimestamp(),
              )
            )
            .await()
        } else {
          ref.delete().await()
        }
        Unit
      }
    }

  suspend fun submitBugReport(
    reporterUid: String,
    reporterName: String,
    category: String,
    description: String,
    diagnosticsSummary: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Sign in with Google to submit a bug report.")
        val cleanDesc = description.trim().take(1000)
        require(cleanDesc.isNotEmpty()) { "Please describe the bug." }
        val payload =
          mapOf(
            "reporterUid" to reporterUid,
            "reporterName" to reporterName.trim().take(80).ifBlank { "Viewer" },
            "category" to category.trim().take(40).ifBlank { "Other" },
            "description" to cleanDesc,
            "diagnosticsSummary" to diagnosticsSummary.trim().take(1500),
            "status" to StreamReport.STATUS_OPEN,
            "createdAt" to FieldValue.serverTimestamp(),
          )
        db.collection(COL_BUG_REPORTS).document().set(payload).await()
        Unit
      }
    }

  suspend fun loadAllBugReports(limit: Long = 50): List<BugReport> =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext emptyList()
      runCatching {
        db.collection(COL_BUG_REPORTS)
          .orderBy("createdAt", Query.Direction.DESCENDING)
          .limit(limit)
          .get()
          .await()
          .documents
          .map { doc ->
            BugReport(
              id = doc.id,
              reporterUid = doc.getString("reporterUid").orEmpty(),
              reporterName = doc.getString("reporterName").orEmpty().ifBlank { "Viewer" },
              category = doc.getString("category").orEmpty().ifBlank { "Other" },
              description = doc.getString("description").orEmpty(),
              diagnosticsSummary = doc.getString("diagnosticsSummary").orEmpty(),
              status = doc.getString("status").orEmpty().ifBlank { StreamReport.STATUS_OPEN },
              createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            )
          }
      }.getOrDefault(emptyList())
    }

  suspend fun updateBugReportStatus(reportId: String, status: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        require(status in setOf(StreamReport.STATUS_OPEN, StreamReport.STATUS_RESOLVED, StreamReport.STATUS_DISMISSED))
        db.collection(COL_BUG_REPORTS).document(reportId).update("status", status).await()
        Unit
      }
    }

  suspend fun loadContentSources(): List<ContentSourceConfig> =
    withContext(Dispatchers.IO) {
      val db = db() ?: return@withContext ContentSourceRegistry.sources.value
      val remote =
        runCatching {
          db.collection(COL_CONTENT_SOURCES)
            .limit(100)
            .get()
            .await()
            .documents
            .mapNotNull { doc ->
              val baseUrl = doc.getString("baseUrl").orEmpty().trim()
              if (!UrlValidator.isSafeHttpsUrl(baseUrl)) return@mapNotNull null
              val role = doc.getString("role").orEmpty().ifBlank { ContentSourceConfig.ROLE_STREAM_MIRROR }
              if (role !in ContentSourceConfig.ALL_ROLES) return@mapNotNull null
              ContentSourceConfig(
                id = doc.id,
                displayName = doc.getString("displayName").orEmpty().ifBlank { doc.id },
                baseUrl = baseUrl,
                refererOrigin = doc.getString("refererOrigin").orEmpty(),
                role = role,
                priority = (doc.getLong("priority") ?: 100L).toInt().coerceIn(0, 999),
                enabled = doc.getBoolean("enabled") ?: true,
                authHeaderName = doc.getString("authHeaderName").orEmpty(),
                secretKeyRef = doc.getString("secretKeyRef").orEmpty(),
                notes = doc.getString("notes").orEmpty(),
                updatedAtMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
              )
            }
        }.getOrElse {
          return@withContext ContentSourceRegistry.sources.value
        }
      ContentSourceRegistry.applyRemoteOverrides(remote)
      ContentSourceRegistry.sources.value
    }

  suspend fun saveContentSource(
    source: ContentSourceConfig,
    adminUid: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        require(adminUid.isNotBlank()) { "Sign in as administrator to save sources." }
        val validationError = ContentSourceRegistry.validate(source)
        require(validationError == null) { validationError ?: "Invalid source configuration." }

        val cleanId =
          Movie.sanitizeId(
            source.id.ifBlank {
              "src_${source.displayName.lowercase(java.util.Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(28)}_${System.currentTimeMillis() % 10000}"
            }
          ).take(80)
        require(cleanId.isNotBlank()) { "Invalid source ID." }

        val cleanUrl = ContentSourceRegistry.normalizeBaseUrl(source.baseUrl)
        val cleanReferer = source.refererOrigin.trim().trimEnd('/')
        val payload =
          mapOf(
            "displayName" to source.displayName.trim().take(80),
            "baseUrl" to cleanUrl.take(300),
            "refererOrigin" to cleanReferer.take(300),
            "role" to source.role,
            "priority" to source.priority.coerceIn(0, 999),
            "enabled" to source.enabled,
            "authHeaderName" to source.authHeaderName.trim().take(64),
            "secretKeyRef" to source.secretKeyRef.trim().take(48),
            "notes" to source.notes.trim().take(300),
            "updatedBy" to adminUid,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        db.collection(COL_CONTENT_SOURCES).document(cleanId).set(payload).await()
        loadContentSources()
        Unit
      }
    }

  suspend fun deleteContentSource(sourceId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val db = db() ?: error("Database unavailable")
        val cleanId = Movie.sanitizeId(sourceId).take(80)
        require(cleanId.isNotBlank()) { "Invalid source ID." }
        db.collection(COL_CONTENT_SOURCES).document(cleanId).delete().await()
        loadContentSources()
        Unit
      }
    }

  suspend fun probeSourceHealth(source: ContentSourceConfig): StreamHealthResult {
    val cleanBase = ContentSourceRegistry.normalizeBaseUrl(source.baseUrl)
    val avatarSid = "8906247916759695608"
    val avatarDp = "avatar-eSZ3G5P7g6"
    val (probeUrl, referer) =
      when (source.role) {
        ContentSourceConfig.ROLE_STREAM_MIRROR -> {
          val refBase = source.refererOrigin.trim().trimEnd('/').ifBlank { cleanBase }
          "$cleanBase/wefeed-h5api-bff/subject/download?subjectId=$avatarSid&se=0&ep=0&detailPath=$avatarDp" to
            "$refBase/movies/$avatarDp"
        }
        ContentSourceConfig.ROLE_WEB_MIRROR -> {
          val refBase = source.refererOrigin.trim().trimEnd('/').ifBlank { cleanBase }
          "$cleanBase/wefeed-h5api-bff/subject/trending?page=1&perPage=1" to "$refBase/"
        }
        else -> {
          cleanBase to source.refererOrigin.trim().trimEnd('/').ifBlank { "$cleanBase/" }
        }
      }
    return checkStreamUrlHealth(label = source.displayName, url = probeUrl, referer = referer)
  }

  companion object {
    const val COL_REVIEWS = "reviews"
    const val COL_REVIEW_LIKES = "review_likes"
    const val COL_MOVIE_LIKES = "movie_likes"
    const val COL_REPORTS = "stream_reports"
    const val COL_BUG_REPORTS = "bug_reports"
    const val COL_CATALOG_OVERRIDES = "catalog_overrides"
    const val COL_CONTENT_SOURCES = "content_sources"
    const val COL_HOME_CONFIG = "home_config"
    const val DOC_APP_LIMITS = "app_limits"
    const val COL_ANNOUNCEMENTS = "announcements"
    const val COL_USER_ROLES = "user_roles"
  }
}
