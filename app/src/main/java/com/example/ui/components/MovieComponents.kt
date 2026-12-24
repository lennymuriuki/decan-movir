package com.example.ui.components

import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.DecanApplication
import com.example.R
import com.example.data.model.Movie
import com.example.data.model.SavedMovieEntry
import com.example.data.model.WatchStatus
import com.example.ui.player.PlayerFactoryHelper
import com.example.util.UrlValidator
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun MoviePosterImage(
  imageUrl: String,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  highRes: Boolean = false,
) {
  val context = LocalContext.current
  if (imageUrl.isBlank()) {
    Image(
      painter = painterResource(id = R.drawable.img_hero_fallback),
      contentDescription = contentDescription,
      contentScale = ContentScale.Crop,
      modifier = modifier,
    )
  } else {
    val loadingPlaceholder = remember {
      androidx.compose.ui.graphics.painter.ColorPainter(Color(0xFF1A1F2B))
    }
    val fallbackPainter = painterResource(id = R.drawable.img_hero_fallback)
    val lowRam = remember(context) { DecanApplication.isLowRamDevice(context) }
    AsyncImage(
      model =
        ImageRequest.Builder(context)
          .data(imageUrl)
          .apply {
            if (!highRes) {
              size(360, 540)
            }
          }
          .crossfade(if (lowRam) 0 else 150)
          .precision(Precision.INEXACT)
          .allowRgb565(true)
          .build(),
      placeholder = loadingPlaceholder,
      error = fallbackPainter,
      fallback = loadingPlaceholder,
      contentDescription = contentDescription,
      contentScale = ContentScale.Crop,
      modifier = modifier,
    )
  }
}

@kotlin.OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MoviePosterCard(
  movie: Movie,
  savedEntry: SavedMovieEntry?,
  onClick: () -> Unit,
  onToggleWatchlist: () -> Unit,
  rankOverride: Int? = null,
  compact: Boolean = false,
  reducedMotion: Boolean = false,
  isLiked: Boolean = false,
  onToggleLike: (() -> Unit)? = null,
  onShare: (() -> Unit)? = null,
  onReportIssue: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressScale by animateFloatAsState(
    targetValue = if (isPressed && !reducedMotion) 0.96f else 1f,
    label = "card_press_scale",
  )
  var showQuickSheet by remember(movie.id) { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .graphicsLayer {
          scaleX = pressScale
          scaleY = pressScale
        }
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(
          interactionSource = interactionSource,
          indication = androidx.compose.material3.ripple(),
          onClick = onClick,
          onLongClick = { showQuickSheet = true },
        )
        .testTag("movie_card_${movie.id}"),
    verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
  ) {
    val badgePadding = if (compact) 5.dp else 8.dp
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .aspectRatio(2f / 3f)
          .clip(MaterialTheme.shapes.medium)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
      MoviePosterImage(
        imageUrl = movie.posterUrl,
        contentDescription = movie.title,
        modifier = Modifier.fillMaxSize(),
      )

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(if (compact) 54.dp else 68.dp)
            .align(Alignment.BottomCenter)
            .background(
              Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
              )
            )
      )

      FilledTonalIconButton(
        onClick = onToggleWatchlist,
        colors =
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor =
              if (savedEntry != null) MaterialTheme.colorScheme.primary
              else Color.Black.copy(alpha = 0.58f),
            contentColor =
              if (savedEntry != null) MaterialTheme.colorScheme.onPrimary else Color.White,
          ),
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(badgePadding)
            .minimumInteractiveComponentSize()
            .size(if (compact) 30.dp else 36.dp)
            .testTag("quick_watchlist_${movie.id}"),
      ) {
        Icon(
          imageVector =
            when {
              savedEntry?.watchStatusEnum() == WatchStatus.WATCHED -> Icons.Filled.CheckCircle
              savedEntry != null -> Icons.Filled.Bookmark
              else -> Icons.Filled.BookmarkAdd
            },
          contentDescription =
            if (savedEntry != null) "Saved in library" else "Add to watchlist",
          modifier = Modifier.size(if (compact) 15.dp else 18.dp),
        )
      }

      val displayRank = rankOverride ?: movie.rankPosition
      if (displayRank != null) {
        Surface(
          color =
            if (displayRank <= 3) MaterialTheme.colorScheme.primary
            else Color.Black.copy(alpha = 0.84f),
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.align(Alignment.TopStart).padding(badgePadding),
        ) {
          Text(
            text = "#$displayRank",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color =
              if (displayRank <= 3) MaterialTheme.colorScheme.onPrimary
              else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = if (compact) 5.dp else 7.dp, vertical = 2.dp),
          )
        }
      } else if (isLiked || savedEntry?.favorite == true) {
        Surface(
          color = Color(0xFFFB7185),
          shape = CircleShape,
          modifier = Modifier.align(Alignment.TopStart).padding(badgePadding),
        ) {
          Icon(
            imageVector = Icons.Filled.Favorite,
            contentDescription = "Liked",
            tint = Color.White,
            modifier = Modifier.padding(4.dp).size(11.dp),
          )
        }
      } else if (!movie.imdbRating.isNullOrBlank()) {
        Surface(
          color = Color.Black.copy(alpha = 0.76f),
          shape = MaterialTheme.shapes.extraSmall,
          modifier = Modifier.align(Alignment.TopStart).padding(badgePadding),
        ) {
          Text(
            text = "★ ${movie.imdbRating}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
          )
        }
      }

      Row(
        modifier = Modifier.align(Alignment.BottomStart).padding(badgePadding),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color = Color.Black.copy(alpha = 0.68f),
          shape = MaterialTheme.shapes.extraSmall,
        ) {
          Text(
            text = movie.releaseYear,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 6.dp, vertical = 2.dp),
          )
        }
        if (movie.mediaType.equals("Anime", ignoreCase = true)) {
          Surface(
            color = MaterialTheme.colorScheme.secondary,
            shape = MaterialTheme.shapes.extraSmall,
          ) {
            Text(
              text = if (movie.subjectId.isNotBlank() && !compact) "ANIME • DL" else "ANIME",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondary,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
          }
        } else if (movie.mediaType.equals("Series", ignoreCase = true)) {
          Surface(
            color = MaterialTheme.colorScheme.tertiary,
            shape = MaterialTheme.shapes.extraSmall,
          ) {
            Text(
              text = if (movie.subjectId.isNotBlank() && !compact) "SERIES • DL" else "SERIES",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onTertiary,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
          }
        } else if (movie.subjectId.isNotBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
            shape = MaterialTheme.shapes.extraSmall,
          ) {
            Text(
              text = if (compact) "HD" else "HD • DL",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
          }
        } else if (!compact && movie.previewUrl != null) {
          Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
            shape = MaterialTheme.shapes.extraSmall,
          ) {
            Text(
              text = "TRAILER",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
          }
        }
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp)) {
      Text(
        text = movie.title,
        style =
          if (compact) MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
          else MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = if (compact) 1 else 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = movie.genre,
        style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }

  if (showQuickSheet) {
    val shareAction = onShare ?: {
      val shareText =
        buildString {
          append(movie.title)
          if (movie.releaseYear.isNotBlank()) append(" (${movie.releaseYear})")
          append("\n")
          if (!movie.imdbRating.isNullOrBlank()) append("★ ${movie.imdbRating} • ")
          append(movie.genre)
          append("\n\nWatching on Decan Movie")
        }
      runCatching {
        val sendIntent =
          android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, movie.title)
            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
          }
        context.startActivity(android.content.Intent.createChooser(sendIntent, "Share ${movie.title}"))
      }
      Unit
    }

    ModalBottomSheet(
      onDismissRequest = { showQuickSheet = false },
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("poster_quick_sheet_${movie.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MoviePosterImage(
            imageUrl = movie.posterUrl,
            contentDescription = movie.title,
            modifier =
              Modifier.width(56.dp)
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.small),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
              text = movie.title,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                listOfNotNull(
                  movie.releaseYear.takeIf { it.isNotBlank() },
                  movie.genre.takeIf { it.isNotBlank() },
                  movie.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" },
                ).joinToString(" • "),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (onToggleLike != null) {
            OutlinedButton(
              onClick = {
                onToggleLike()
                showQuickSheet = false
              },
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("quick_like_${movie.id}"),
            ) {
              Icon(
                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (isLiked) "Unlike" else "Like",
                tint = if (isLiked) Color(0xFFFB7185) else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (isLiked) "Liked" else "Like", maxLines = 1)
            }
          }
          OutlinedButton(
            onClick = {
              onToggleWatchlist()
              showQuickSheet = false
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("quick_sheet_watchlist_${movie.id}"),
          ) {
            Icon(
              imageVector = if (savedEntry != null) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
              contentDescription = if (savedEntry != null) "Remove from watchlist" else "Save to watchlist",
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (savedEntry != null) "Saved" else "Watchlist", maxLines = 1)
          }
        }

        Button(
          onClick = {
            showQuickSheet = false
            onClick()
          },
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("quick_open_${movie.id}"),
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Open Details & Play")
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              showQuickSheet = false
              shareAction()
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("quick_share_${movie.id}"),
          ) {
            Icon(Icons.Filled.Share, contentDescription = "Share title", modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Share", maxLines = 1)
          }
          if (onReportIssue != null) {
            OutlinedButton(
              onClick = {
                showQuickSheet = false
                onReportIssue()
              },
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("quick_report_${movie.id}"),
            ) {
              Icon(Icons.Filled.Flag, contentDescription = "Report issue", modifier = Modifier.size(17.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Report Issue", maxLines = 1)
            }
          }
        }
      }
    }
  }
}

@Composable
fun HeroSpotlightCard(
  movie: Movie,
  savedEntry: SavedMovieEntry?,
  onOpenDetail: () -> Unit,
  onToggleWatchlist: () -> Unit,
  onPlayNow: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Card(
    onClick = onOpenDetail,
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    modifier = modifier.fillMaxWidth().height(268.dp).testTag("hero_spotlight_${movie.id}"),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      MoviePosterImage(
        imageUrl = movie.backdropUrl.ifBlank { movie.posterUrl },
        contentDescription = movie.title,
        highRes = true,
        modifier = Modifier.fillMaxSize(),
      )

      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color.Black.copy(alpha = 0.14f),
                    Color.Black.copy(alpha = 0.56f),
                    MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                  )
              )
            )
      )

      Surface(
        color = MaterialTheme.colorScheme.primary,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
      ) {
        Text(
          text =
            when {
              movie.mediaType.equals("Anime", ignoreCase = true) -> "FEATURED ANIME"
              movie.mediaType.equals("Series", ignoreCase = true) -> "FEATURED SERIES"
              else -> "FEATURED SPOTLIGHT"
            },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
      }

      Column(
        modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MetadataChip(text = movie.genre)
          MetadataChip(text = movie.releaseYear)
          if (!movie.imdbRating.isNullOrBlank()) {
            MetadataChip(text = "★ ${movie.imdbRating}")
          } else if (movie.runtimeMinutes > 0) {
            MetadataChip(text = "${movie.runtimeMinutes}m")
          }
        }

        Text(
          text = movie.title,
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          text = movie.synopsis,
          style = MaterialTheme.typography.bodySmall,
          color = Color.White.copy(alpha = 0.82f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Button(
            onClick = { onPlayNow?.invoke() ?: onOpenDetail() },
            shape = MaterialTheme.shapes.large,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.testTag("hero_play_button_${movie.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text =
                if (onPlayNow != null) "Watch Now"
                else if (movie.subjectId.isNotBlank()) "Streams & Download"
                else if (movie.previewUrl != null) "Watch Trailer"
                else "View Details",
              style = MaterialTheme.typography.labelLarge,
            )
          }

          OutlinedButton(
            onClick = onToggleWatchlist,
            shape = MaterialTheme.shapes.large,
            colors =
              ButtonDefaults.outlinedButtonColors(
                contentColor = Color.White,
                containerColor = Color.Black.copy(alpha = 0.35f),
              ),
          ) {
            Icon(
              imageVector =
                if (savedEntry != null) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (savedEntry != null) savedEntry.watchStatusEnum().label else "Watchlist",
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    }
  }
}

@Composable
fun MetadataChip(
  text: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = Color.White.copy(alpha = 0.14f),
    shape = MaterialTheme.shapes.small,
    modifier = modifier,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = Color.White,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun StarRatingBar(
  rating: Int,
  onRatingChanged: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    for (star in 1..5) {
      val selected = star <= rating
      val tint by
        animateColorAsState(
          targetValue =
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
          label = "starTint",
        )
      IconButton(
        onClick = { onRatingChanged(if (rating == star) 0 else star) },
        modifier = Modifier.size(48.dp).testTag("star_rating_$star"),
      ) {
        Icon(
          imageVector = if (selected) Icons.Filled.Star else Icons.Outlined.StarOutline,
          contentDescription = "Rate $star stars",
          tint = tint,
          modifier = Modifier.size(28.dp),
        )
      }
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
fun TrailerVideoPlayer(
  previewUrl: String,
  movieTitle: String,
  sectionTitle: String = "Official Trailer Preview",
  headers: Map<String, String> = emptyMap(),
  autoPlay: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var isPlaying by remember(previewUrl) { mutableStateOf(autoPlay) }
  var isMuted by remember(previewUrl) { mutableStateOf(false) }
  var isBuffering by remember(previewUrl) { mutableStateOf(autoPlay) }
  var hasError by remember(previewUrl) { mutableStateOf(false) }

  val lifecycleOwner = LocalLifecycleOwner.current
  val exoPlayer = remember(previewUrl, headers) {
    PlayerFactoryHelper.buildResilientExoPlayer(
      context = context,
      headers = headers,
      handleAudioFocus = !isMuted,
    ).apply {
      repeatMode = Player.REPEAT_MODE_ONE
      playWhenReady = autoPlay
      volume = if (isMuted) 0f else 1f
      setMediaItem(MediaItem.fromUri(previewUrl))
      prepare()
    }
  }

  DisposableEffect(exoPlayer, lifecycleOwner) {
    val listener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          isBuffering = playbackState == Player.STATE_BUFFERING
        }

        override fun onIsPlayingChanged(playing: Boolean) {
          isPlaying = playing
          if (playing) isBuffering = false
        }

        override fun onPlayerError(error: PlaybackException) {
          isBuffering = false
          isPlaying = false
          hasError = true
          PlayerFactoryHelper.classifyAndLogPlaybackError("TrailerPlayer", error)
        }
      }
    val lifecycleObserver = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        exoPlayer.pause()
      }
    }
    exoPlayer.addListener(listener)
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      exoPlayer.removeListener(listener)
      exoPlayer.release()
    }
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.large,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = sectionTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = movieTitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(
          onClick = { UrlValidator.openExternalUrl(context, previewUrl) },
          modifier =
            Modifier.minimumInteractiveComponentSize().testTag("open_external_trailer_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "Open externally",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(MaterialTheme.shapes.medium)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
      ) {
        if (!hasError) {
          AndroidView(
            factory = { ctx ->
              PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                player = exoPlayer
              }
            },
            update = { view ->
              if (view.player !== exoPlayer) {
                view.player = exoPlayer
              }
            },
            modifier = Modifier.fillMaxSize(),
          )
        }

        if (isBuffering && !hasError) {
          CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp),
          )
        }

        if (hasError) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
          ) {
            Text(
              text = "Stream preview unavailable in embedded player",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
              color = Color.White,
            )
            OutlinedButton(
              onClick = { UrlValidator.openExternalUrl(context, previewUrl) }
            ) {
              Text("Open Externally")
            }
          }
        } else {
          Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilledTonalIconButton(
              onClick = {
                if (exoPlayer.isPlaying) {
                  exoPlayer.pause()
                  isPlaying = false
                } else {
                  exoPlayer.play()
                  isPlaying = true
                }
              },
              colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("trailer_play_button"),
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "Pause video" else "Play video",
              )
            }

            FilledTonalIconButton(
              onClick = {
                isMuted = !isMuted
                exoPlayer.volume = if (isMuted) 0f else 1f
              },
              colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                  containerColor = Color.Black.copy(alpha = 0.65f),
                  contentColor = Color.White,
                ),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("trailer_mute_button"),
            ) {
              Icon(
                imageVector =
                  if (isMuted) Icons.AutoMirrored.Filled.VolumeOff
                  else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (isMuted) "Unmute video" else "Mute video",
              )
            }
          }
        }
      }
    }
  }
}
