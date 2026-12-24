package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.GoogleSignInButton
import com.example.auth.isGoogleSignInConfigured
import com.example.data.model.SavedMovieEntry
import com.example.data.model.UserProfile
import com.example.data.model.WatchStatus
import com.example.data.settings.ContinueWatchingEntry
import com.example.ui.components.MoviePosterImage
import com.example.ui.viewmodel.LibraryFilter
import com.example.ui.viewmodel.LibraryUiState

@Composable
fun LibraryScreen(
  libraryState: LibraryUiState,
  userProfile: UserProfile?,
  userDisplayName: String,
  userEmail: String,
  userPhotoUrl: String?,
  isGuestMode: Boolean = false,
  isFirebaseConfigured: Boolean = true,
  isSyncPending: Boolean = false,
  isManualSyncing: Boolean = false,
  selectedFilter: LibraryFilter,
  onSelectFilter: (LibraryFilter) -> Unit,
  onOpenMovie: (SavedMovieEntry) -> Unit,
  onToggleFavorite: (SavedMovieEntry) -> Unit,
  onRemoveEntry: (SavedMovieEntry) -> Unit,
  onExploreMovies: () -> Unit,
  onSyncBackupNow: () -> Unit = {},
  onSignOut: () -> Unit,
  onAuthSuccess: () -> Unit = {},
  onAuthError: (String) -> Unit = {},
  continueWatching: List<ContinueWatchingEntry> = emptyList(),
  unreadNotifications: Int = 0,
  onResumeContinueWatching: (ContinueWatchingEntry) -> Unit = {},
  onOpenNotifications: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val canSignIn = isGoogleSignInConfigured(context)

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("library_list"),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Profile Header
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
          ) {
            if (!userPhotoUrl.isNullOrBlank()) {
              AsyncImage(
                model = userPhotoUrl,
                contentDescription = userDisplayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(CircleShape),
              )
            } else {
              Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                shape = CircleShape,
                modifier = Modifier.size(48.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = userDisplayName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }

            Column {
              Text(
                text =
                  if (isGuestMode) "Guest Cinema"
                  else userProfile?.displayName?.ifBlank { userDisplayName } ?: userDisplayName,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val subtitleText =
                when {
                  !isGuestMode && isSyncPending -> "Local cache saved • Syncing to Cloud…"
                  !isGuestMode && userEmail.isNotBlank() -> "$userEmail • Cloud Backup Active"
                  !isGuestMode -> "Cloud Watchlist & Backup Active"
                  isGuestMode && isFirebaseConfigured -> "Saved locally • Sign in anytime to back up"
                  else -> "Saved locally on this device"
                }
              Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          if (!isGuestMode) {
            OutlinedButton(
              onClick = onSignOut,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, Color(0xFF282D38)),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.testTag("sign_out_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(stringResource(R.string.sign_out), style = MaterialTheme.typography.labelMedium)
            }
          }
        }

        if (isGuestMode) {
          if (isFirebaseConfigured && canSignIn) {
            GoogleSignInButton(
              onAuthSuccess = onAuthSuccess,
              onAuthError = onAuthError,
              modifier = Modifier.testTag("library_sign_in_button"),
            )
          } else {
            Text(
              text = "Sign-in unavailable in this build",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("library_sign_in_unavailable"),
            )
          }
        }
      }
    }

    // Library Filter Pills (crisp white active pill style)
    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(LibraryFilter.entries, key = { it.name }) { filter ->
          val isSelected = filter == selectedFilter
          FilterChip(
            selected = isSelected,
            onClick = { onSelectFilter(filter) },
            label = {
              Text(
                text = filter.label,
                style = MaterialTheme.typography.labelLarge.copy(
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                ),
              )
            },
            shape = CircleShape,
            border =
              if (isSelected) null
              else BorderStroke(1.dp, Color(0xFF262B36)),
            colors =
              FilterChipDefaults.filterChipColors(
                containerColor = Color(0xFF191C24),
                labelColor = Color(0xFFB5BCC9),
                selectedContainerColor = Color.White,
                selectedLabelColor = Color(0xFF0E1015),
              ),
            modifier = Modifier.testTag("library_filter_${filter.name}"),
          )
        }
      }
    }

    when (libraryState) {
      LibraryUiState.Loading -> {
        item {
          Box(
            modifier = Modifier.fillMaxWidth().padding(48.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
          }
        }
      }
      is LibraryUiState.Error -> {
        item {
          Card(
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
              ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = libraryState.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }
      is LibraryUiState.Success -> {
        val filtered =
          when (selectedFilter) {
            LibraryFilter.ALL -> libraryState.entries
            LibraryFilter.WATCHLIST ->
              libraryState.entries.filter {
                it.watchStatusEnum() == WatchStatus.WANT_TO_WATCH
              }
            LibraryFilter.WATCHING ->
              libraryState.entries.filter { it.watchStatusEnum() == WatchStatus.WATCHING }
            LibraryFilter.WATCHED ->
              libraryState.entries.filter { it.watchStatusEnum() == WatchStatus.WATCHED }
            LibraryFilter.FAVORITES -> libraryState.entries.filter { it.favorite }
          }

        if (filtered.isEmpty()) {
          item {
            Card(
              colors =
                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Image(
                  painter = painterResource(id = R.drawable.img_empty_watchlist),
                  contentDescription = null,
                  contentScale = ContentScale.Crop,
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(160.dp)
                      .clip(RoundedCornerShape(10.dp)),
                )
                Text(
                  text = stringResource(R.string.empty_library_title),
                  style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = stringResource(R.string.empty_library_subtitle),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                  onClick = onExploreMovies,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.testTag("explore_movies_button"),
                ) {
                  Text(stringResource(R.string.explore_movies))
                }
              }
            }
          }
        } else {
          items(filtered, key = { it.movieId.ifBlank { it.id } }) { entry ->
            SavedLibraryRowCard(
              entry = entry,
              onClick = { onOpenMovie(entry) },
              onToggleFavorite = { onToggleFavorite(entry) },
              onRemove = { onRemoveEntry(entry) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SavedLibraryRowCard(
  entry: SavedMovieEntry,
  onClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  onRemove: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = RoundedCornerShape(12.dp),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .testTag("library_card_${entry.movieId}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      MoviePosterImage(
        imageUrl = entry.posterUrl,
        contentDescription = entry.title,
        modifier =
          Modifier.width(76.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = entry.watchStatusEnum().label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
          if (entry.releaseYear.isNotBlank()) {
            Text(
              text = entry.releaseYear,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Text(
          text = entry.title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          text = "${entry.genre} • ${entry.director}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (entry.personalRating > 0) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            repeat(entry.personalRating.toInt().coerceIn(0, 5)) {
              Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = Color(0xFFFBBF24),
                modifier = Modifier.size(14.dp),
              )
            }
            Text(
              text = "${entry.personalRating}/5",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(start = 4.dp),
            )
          }
        }

        if (!entry.personalNote.isNullOrBlank()) {
          Text(
            text = "“${entry.personalNote}”",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
          onClick = onToggleFavorite,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("library_favorite_${entry.movieId}"),
        ) {
          Icon(
            imageVector =
              if (entry.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = "Toggle favorite",
            tint =
              if (entry.favorite) Color(0xFFFB7185)
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onRemove,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = "Remove from My Watchlist",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
