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
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralRose
import com.example.ui.theme.MintEmerald
import com.example.ui.viewmodel.LibraryFilter
import com.example.ui.viewmodel.LibraryUiState
import com.example.util.UrlValidator

private const val WHATSAPP_GROUP_URL = "https://chat.whatsapp.com/GEIVBf7Mx21EBqZn2FOaHF"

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
  val entries = (libraryState as? LibraryUiState.Success)?.entries.orEmpty()
  val watchlistCount = entries.count { it.watchStatusEnum() == WatchStatus.WANT_TO_WATCH }
  val favCount = entries.count { it.favorite }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("library_list"),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Profile Header + Featured Cloud Watchlist & Sync Banner (Reference Screenshot 4 style)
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

        // Featured Cloud Sync / Sign-In Banner Card (inspired by Screenshot 4 top highlight row)
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(0.5.dp, Color(0xFF242832)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Surface(
                  color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.size(34.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector =
                        if (isSyncPending || isManualSyncing) Icons.Filled.CloudSync
                        else Icons.Filled.CloudDone,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "Cloud Watchlist",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text =
                      when {
                        isGuestMode -> "Local library ready • Sign in for cloud sync"
                        isManualSyncing -> "Backing up My Watchlist…"
                        isSyncPending -> "Offline changes queued for sync"
                        else -> "Offline cache & cloud backup in sync"
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              if (!isGuestMode) {
                Surface(
                  color = Color(0xFF232732),
                  shape = RoundedCornerShape(8.dp),
                  modifier =
                    Modifier.clip(RoundedCornerShape(8.dp))
                      .clickable(enabled = !isManualSyncing, onClick = onSyncBackupNow)
                      .minimumInteractiveComponentSize()
                      .testTag("library_sync_backup_button"),
                ) {
                  Text(
                    text = if (isManualSyncing) "Syncing…" else "Sync now",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  )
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
      }
    }

    // Sleek Obsidian Menu Hub Card (My List, My Likes, Watch History + horizontal thumbs, Messages, Community)
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.5.dp, Color(0xFF282E3A)),
        modifier = Modifier.fillMaxWidth().testTag("me_hub_menu_card"),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          MeMenuRow(
            icon = Icons.Filled.Bookmarks,
            iconTint = MintEmerald,
            title = "My List",
            countLabel = watchlistCount.toString(),
            onClick = { onSelectFilter(LibraryFilter.WATCHLIST) },
            testTag = "me_menu_my_list",
          )
          HorizontalDivider(color = Color(0xFF222630), thickness = 0.5.dp)

          MeMenuRow(
            icon = Icons.Filled.ThumbUp,
            iconTint = CoralRose,
            title = "My Likes",
            countLabel = favCount.toString(),
            onClick = { onSelectFilter(LibraryFilter.FAVORITES) },
            testTag = "me_menu_my_likes",
          )
          HorizontalDivider(color = Color(0xFF222630), thickness = 0.5.dp)

          Column(modifier = Modifier.fillMaxWidth()) {
            MeMenuRow(
              icon = Icons.Filled.History,
              iconTint = CobaltBlue,
              title = "Watch History",
              countLabel = continueWatching.size.takeIf { it > 0 }?.toString(),
              onClick = {
                val firstEntry = continueWatching.firstOrNull()
                if (firstEntry != null) {
                  onResumeContinueWatching(firstEntry)
                } else {
                  onSelectFilter(LibraryFilter.WATCHED)
                }
              },
              testTag = "me_menu_watch_history",
            )
            if (continueWatching.isNotEmpty()) {
              LazyRow(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("me_watch_history_strip"),
              ) {
                items(
                  items = continueWatching.take(10),
                  key = { "${it.movieId}_${it.season}_${it.episode}_${it.localUri}" },
                ) { cw ->
                  WatchHistoryMiniCard(
                    entry = cw,
                    onClick = { onResumeContinueWatching(cw) },
                  )
                }
              }
            }
          }
          HorizontalDivider(color = Color(0xFF222630), thickness = 0.5.dp)

          MeMenuRow(
            icon = Icons.Filled.Notifications,
            iconTint = AmberGold,
            title = "Messages",
            countLabel = unreadNotifications.takeIf { it > 0 }?.toString(),
            badgeHighlight = unreadNotifications > 0,
            onClick = onOpenNotifications,
            testTag = "me_menu_messages",
          )
          HorizontalDivider(color = Color(0xFF222630), thickness = 0.5.dp)

          MeMenuRow(
            icon = Icons.Filled.Groups,
            iconTint = Color(0xFF25D366),
            title = "Community",
            countLabel = "WhatsApp",
            onClick = {
              UrlValidator.openExternalUrl(context, WHATSAPP_GROUP_URL)
                .onFailure { onAuthError("Could not open community link") }
            },
            testTag = "me_menu_community",
          )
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
private fun MeMenuRow(
  icon: ImageVector,
  title: String,
  countLabel: String? = null,
  iconTint: Color = Color(0xFFD6DBE4),
  badgeHighlight: Boolean = false,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 14.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.weight(1f),
    ) {
      Surface(
        color = iconTint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.size(32.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (!countLabel.isNullOrBlank()) {
        if (badgeHighlight) {
          Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = CircleShape,
          ) {
            Text(
              text = countLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        } else {
          Text(
            text = countLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Icon(
        imageVector = Icons.Filled.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun WatchHistoryMiniCard(
  entry: ContinueWatchingEntry,
  onClick: () -> Unit,
) {
  Column(
    modifier =
      Modifier.width(126.dp)
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onClick),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Box(
      modifier =
        Modifier.width(126.dp)
          .height(72.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(Color(0xFF1D212A)),
    ) {
      if (entry.posterUrl.isNotBlank()) {
        MoviePosterImage(
          imageUrl = entry.posterUrl,
          contentDescription = entry.title,
          modifier = Modifier.fillMaxSize(),
        )
      }
      Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.92f),
          modifier = Modifier.size(22.dp),
        )
      }
      if (entry.progressFraction > 0.01f) {
        LinearProgressIndicator(
          progress = { entry.progressFraction },
          color = MaterialTheme.colorScheme.primary,
          trackColor = Color.White.copy(alpha = 0.25f),
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(2.5.dp),
        )
      }
    }
    Text(
      text =
        if (entry.season > 0 && entry.episode > 0) "${entry.title} S${entry.season}E${entry.episode}"
        else entry.title,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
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
