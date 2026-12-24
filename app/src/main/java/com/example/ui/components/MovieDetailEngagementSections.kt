package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.admin.MovieReview
import com.example.data.remote.TmdbCastMember
import com.example.data.remote.TmdbWatchAvailability

@Composable
fun CastAndCrewStrip(
  cast: List<TmdbCastMember>,
  modifier: Modifier = Modifier,
) {
  if (cast.isEmpty()) return
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = "Cast & Crew",
      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onBackground,
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      items(cast.take(16), key = { "${it.name}_${it.character}" }) { member ->
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.width(74.dp),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier.size(62.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
          ) {
            if (!member.profileUrl.isNullOrBlank()) {
              AsyncImage(
                model = member.profileUrl,
                contentDescription = member.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(62.dp).clip(CircleShape),
              )
            } else {
              Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = member.name,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
              )
            }
          }
          Text(
            text = member.name,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (member.character.isNotBlank()) {
            Text(
              text = member.character,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhereToWatchSection(
  availability: TmdbWatchAvailability?,
  modifier: Modifier = Modifier,
) {
  if (availability == null || availability.providers.isEmpty()) return
  val streamProviders =
    availability.providers
      .filter { it.type.equals("Stream", true) || it.type.startsWith("Free", true) }
      .map { it.name }
      .distinct()
  val rentProviders =
    availability.providers
      .filter { it.type.equals("Rent", true) }
      .map { it.name }
      .distinct()
  val buyProviders =
    availability.providers
      .filter { it.type.equals("Buy", true) }
      .map { it.name }
      .distinct()
  if (streamProviders.isEmpty() && rentProviders.isEmpty() && buyProviders.isEmpty()) return

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Tv,
          contentDescription = null,
          tint = Color(0xFF2EE59D),
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "Where to Watch (${availability.region})",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      if (streamProviders.isNotEmpty()) {
        ProviderChipRow("Stream", streamProviders)
      }
      if (rentProviders.isNotEmpty()) {
        ProviderChipRow("Rent", rentProviders)
      }
      if (buyProviders.isNotEmpty()) {
        ProviderChipRow("Buy", buyProviders)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderChipRow(label: String, providers: List<String>) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      providers.take(8).forEach { name ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          shape = RoundedCornerShape(6.dp),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Text(
            text = name,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatingsAndReviewsSection(
  reviews: List<MovieReview>,
  isSignedIn: Boolean,
  onSubmitReview: (rating: Int, text: String) -> Unit,
  onReportBrokenLink: (reason: String) -> Unit,
  modifier: Modifier = Modifier,
  currentUserId: String? = null,
  movieLiked: Boolean = false,
  movieLikeCount: Int = 0,
  onToggleMovieLike: (() -> Unit)? = null,
  onShareMovie: (() -> Unit)? = null,
  onToggleReviewLike: ((MovieReview) -> Unit)? = null,
  onDeleteReview: ((MovieReview) -> Unit)? = null,
) {
  var showComposer by remember { mutableStateOf(false) }
  var showReportDialog by remember { mutableStateOf(false) }
  var selectedRating by remember { mutableIntStateOf(8) }
  var reviewText by remember { mutableStateOf("") }
  var reportReason by remember { mutableStateOf("Stream unavailable or failed to load") }

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Column {
        Text(
          text = "Community • Likes & Comments",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
        val avg = if (reviews.isNotEmpty()) reviews.map { it.rating }.average() else 0.0
        Text(
          text =
            if (reviews.isNotEmpty()) String.format("%.1f / 10 • %d comment(s)", avg, reviews.size)
            else "Be the first to like or comment on this title",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (onToggleMovieLike != null) {
          OutlinedButton(
            onClick = onToggleMovieLike,
            shape = RoundedCornerShape(8.dp),
            border =
              BorderStroke(
                1.dp,
                if (movieLiked) Color(0xFFFB7185) else MaterialTheme.colorScheme.outlineVariant,
              ),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("detail_like_movie_button"),
          ) {
            Icon(
              imageVector = if (movieLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
              contentDescription = if (movieLiked) "Unlike movie" else "Like movie",
              tint = if (movieLiked) Color(0xFFFB7185) else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (movieLikeCount > 0) "$movieLikeCount" else if (movieLiked) "Liked" else "Like",
              style = MaterialTheme.typography.labelSmall,
              color = if (movieLiked) Color(0xFFFB7185) else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        if (onShareMovie != null) {
          OutlinedButton(
            onClick = onShareMovie,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("detail_share_movie_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Share,
              contentDescription = "Share movie",
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Share", style = MaterialTheme.typography.labelSmall)
          }
        }
        OutlinedButton(
          onClick = { showReportDialog = true },
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("detail_report_stream_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Flag,
            contentDescription = "Report broken stream",
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Report", style = MaterialTheme.typography.labelSmall)
        }
        Button(
          onClick = { showComposer = true },
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("detail_write_review_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.RateReview,
            contentDescription = "Write comment or review",
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Comment / Rate", style = MaterialTheme.typography.labelSmall)
        }
      }
    }

    if (reviews.isNotEmpty()) {
      reviews.take(6).forEach { rev ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = rev.userName,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Star,
                  contentDescription = null,
                  tint = Color(0xFFFBBF24),
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = "${rev.rating}/10",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = Color(0xFFFBBF24),
                )
              }
            }
            Text(
              text = rev.reviewText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
            )
            if (onToggleReviewLike != null || (onDeleteReview != null && currentUserId != null && rev.userId == currentUserId)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (onToggleReviewLike != null) {
                  TextButton(
                    onClick = { onToggleReviewLike(rev) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("review_like_${rev.id}"),
                  ) {
                    Icon(
                      imageVector = if (rev.likedByMe) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                      contentDescription = if (rev.likedByMe) "Remove helpful vote" else "Like comment",
                      tint = if (rev.likedByMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text = if (rev.likeCount > 0) "Helpful (${rev.likeCount})" else "Helpful",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (rev.likedByMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                } else {
                  Spacer(modifier = Modifier.width(1.dp))
                }
                if (onDeleteReview != null && currentUserId != null && rev.userId == currentUserId) {
                  IconButton(
                    onClick = { onDeleteReview(rev) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("review_delete_${rev.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.DeleteOutline,
                      contentDescription = "Delete your comment",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showComposer) {
    AlertDialog(
      onDismissRequest = { showComposer = false },
      title = { Text("Rate & Review") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (!isSignedIn) {
            Text(
              text = "Sign in with Google in Settings to publish reviews.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
          Text(
            text = "Score: $selectedRating / 10",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            (1..10).forEach { score ->
              Box(
                contentAlignment = Alignment.Center,
                modifier =
                  Modifier.size(28.dp)
                    .clip(CircleShape)
                    .clickable { selectedRating = score },
              ) {
                Icon(
                  imageVector = if (score <= selectedRating) Icons.Filled.Star else Icons.Outlined.StarOutline,
                  contentDescription = "$score stars",
                  tint = if (score <= selectedRating) Color(0xFFFBBF24) else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
          OutlinedTextField(
            value = reviewText,
            onValueChange = { if (it.length <= 1000) reviewText = it },
            label = { Text("Your review") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().testTag("review_text_input"),
          )
        }
      },
      confirmButton = {
        Button(
          enabled = isSignedIn && reviewText.trim().isNotEmpty(),
          onClick = {
            onSubmitReview(selectedRating, reviewText.trim())
            reviewText = ""
            showComposer = false
          },
          modifier = Modifier.testTag("submit_review_button"),
        ) {
          Text("Post")
        }
      },
      dismissButton = {
        TextButton(onClick = { showComposer = false }) { Text("Cancel") }
      },
    )
  }

  if (showReportDialog) {
    AlertDialog(
      onDismissRequest = { showReportDialog = false },
      title = { Text("Report Broken Stream") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = if (isSignedIn) "Let the admin team know what went wrong so we can fix it." else "Sign in with Google to submit a broken stream report.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = reportReason,
            onValueChange = { if (it.length <= 500) reportReason = it },
            label = { Text("Issue details") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("report_reason_input"),
          )
        }
      },
      confirmButton = {
        Button(
          enabled = isSignedIn && reportReason.trim().isNotEmpty(),
          onClick = {
            onReportBrokenLink(reportReason.trim())
            showReportDialog = false
          },
          modifier = Modifier.testTag("submit_report_button"),
        ) {
          Text("Submit Report")
        }
      },
      dismissButton = {
        TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
      },
    )
  }
}
