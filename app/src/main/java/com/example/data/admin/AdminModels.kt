package com.example.data.admin

import androidx.compose.runtime.Immutable

@Immutable
data class MovieReview(
  val id: String = "",
  val userId: String = "",
  val userName: String = "Viewer",
  val movieId: String = "",
  val movieTitle: String = "",
  val rating: Int = 0, // 1..10
  val reviewText: String = "",
  val flagged: Boolean = false,
  val createdAtMs: Long = 0L,
  val likeCount: Int = 0,
  val likedByMe: Boolean = false,
)

@Immutable
data class StreamReport(
  val id: String = "",
  val reporterUid: String = "",
  val movieId: String = "",
  val movieTitle: String = "",
  val subjectId: String = "",
  val season: Int = 0,
  val episode: Int = 0,
  val reason: String = "",
  val status: String = STATUS_OPEN,
  val createdAtMs: Long = 0L,
) {
  companion object {
    const val STATUS_OPEN = "OPEN"
    const val STATUS_RESOLVED = "RESOLVED"
    const val STATUS_DISMISSED = "DISMISSED"
  }
}

@Immutable
data class CatalogOverride(
  val id: String = "",
  val movieId: String = "",
  val title: String = "",
  val posterUrl: String = "",
  val backdropUrl: String = "",
  val synopsis: String = "",
  val genre: String = "Drama",
  val releaseYear: String = "",
  val ageRating: String = "PG-13",
  val streamUrl: String = "",
  val streamFormat: String = "MP4",
  val subtitleUrl: String = "",
  val subtitleLang: String = "English",
  val audioLang: String = "Original",
  val status: String = STATUS_PUBLISHED,
  val featured: Boolean = false,
  val updatedAtMs: Long = 0L,
) {
  companion object {
    const val STATUS_DRAFT = "DRAFT"
    const val STATUS_SCHEDULED = "SCHEDULED"
    const val STATUS_PUBLISHED = "PUBLISHED"
  }
}

@Immutable
data class HomeAnnouncement(
  val id: String = "",
  val title: String = "",
  val message: String = "",
  val targetMovieId: String = "",
  val active: Boolean = true,
  val createdAtMs: Long = 0L,
)

@Immutable
data class AdminAppConfig(
  val cacheBudgetMb: Int = 60,
  val heroTitleOverride: String = "",
  val heroMovieId: String = "",
  val customCollectionTitle: String = "",
  val customCollectionGenre: String = "",
  val maintenanceBanner: String = "",
)

@Immutable
data class StreamHealthResult(
  val label: String,
  val url: String,
  val httpCode: Int,
  val contentType: String,
  val latencyMs: Long,
  val ok: Boolean,
  val detail: String,
)

@Immutable
data class ManagedUserRole(
  val uid: String = "",
  val displayName: String = "",
  val role: String = "VIEWER",
  val banned: Boolean = false,
  val updatedAtMs: Long = 0L,
)

@Immutable
data class MovieLikeStats(
  val count: Int = 0,
  val likedByMe: Boolean = false,
)

@Immutable
data class BugReport(
  val id: String = "",
  val reporterUid: String = "",
  val reporterName: String = "Viewer",
  val category: String = "Playback",
  val description: String = "",
  val diagnosticsSummary: String = "",
  val status: String = StreamReport.STATUS_OPEN,
  val createdAtMs: Long = 0L,
)
