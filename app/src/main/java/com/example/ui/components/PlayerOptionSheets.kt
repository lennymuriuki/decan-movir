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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Movie
import com.example.data.remote.moviebox.MovieBoxStream
import com.example.data.remote.moviebox.MovieBoxSubtitle
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsSheet(
  streams: List<MovieBoxStream>,
  activeStream: MovieBoxStream?,
  playbackSpeed: Float,
  zoomFill: Boolean,
  volume: Float,
  isMuted: Boolean,
  onSelectStream: (MovieBoxStream) -> Unit,
  onSelectSpeed: (Float) -> Unit,
  onSelectZoomFill: (Boolean) -> Unit,
  onVolumeChange: (Float) -> Unit,
  audioBoostMb: Int = 0,
  onAudioBoostChange: ((Int) -> Unit)? = null,
  onOpenCustomUrlClick: (() -> Unit)? = null,
  onOpenLocalVideoClick: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = "Playback Settings",
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      if (streams.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(imageVector = Icons.Filled.Hd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Video Quality", style = MaterialTheme.typography.titleSmall)
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            streams.forEach { st ->
              val selected = activeStream?.url == st.url
              val formatTag = if (!st.isPlayableDirect) " • ${st.format}" else ""
              val sizeTag = if (st.sizeMb > 0) " (${st.sizeMb}MB)" else ""
              FilterChip(
                selected = selected,
                onClick = { onSelectStream(st) },
                label = { Text("${st.quality}$formatTag$sizeTag") },
              )
            }
          }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(imageVector = Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text("Playback Speed", style = MaterialTheme.typography.titleSmall)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
            FilterChip(
              selected = playbackSpeed == spd,
              onClick = { onSelectSpeed(spd) },
              label = { Text("${spd}x") },
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text("Audio Volume", style = MaterialTheme.typography.titleSmall)
          }
          Text(
            text = if (isMuted) "Muted" else "${(volume * 100f).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Slider(
          value = if (isMuted) 0f else volume,
          onValueChange = onVolumeChange,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Video Scaling", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = !zoomFill,
            onClick = { onSelectZoomFill(false) },
            label = { Text("Fit") },
          )
          FilterChip(
            selected = zoomFill,
            onClick = { onSelectZoomFill(true) },
            label = { Text("Zoom Fill") },
          )
        }
      }

      if (onAudioBoostChange != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Dialogue Audio Boost", style = MaterialTheme.typography.titleSmall)
            Text(
              text = if (audioBoostMb <= 0) "Off" else "+${audioBoostMb / 100} dB",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Slider(
            value = audioBoostMb.toFloat(),
            onValueChange = { onAudioBoostChange(it.roundToInt().coerceIn(0, 1500)) },
            valueRange = 0f..1500f,
            steps = 14,
            modifier = Modifier.testTag("audio_boost_slider"),
          )
        }
      }

      if (onOpenCustomUrlClick != null || onOpenLocalVideoClick != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Play Another Source", style = MaterialTheme.typography.titleSmall)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (onOpenCustomUrlClick != null) {
              OutlinedButton(
                onClick = {
                  onDismiss()
                  onOpenCustomUrlClick()
                },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("settings_open_custom_url"),
              ) {
                Icon(
                  imageVector = Icons.Filled.PlayArrow,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Text(" Stream URL", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            if (onOpenLocalVideoClick != null) {
              OutlinedButton(
                onClick = {
                  onDismiss()
                  onOpenLocalVideoClick()
                },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("settings_open_local_video"),
              ) {
                Icon(
                  imageVector = Icons.Filled.FolderOpen,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Text(" Local File", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerSubtitlesSheet(
  subtitles: List<MovieBoxSubtitle>,
  activeSubtitle: MovieBoxSubtitle?,
  onDisableSubtitles: () -> Unit,
  onSelectSubtitle: (MovieBoxSubtitle) -> Unit,
  onDownloadSubtitle: (MovieBoxSubtitle) -> Unit,
  onDismiss: () -> Unit,
  subtitleOffsetMs: Long = 0L,
  subtitleFontScale: Float = 1.0f,
  subtitleTextColorArgb: Long = 0xFFFFFFFFL,
  subtitleBgOpacity: Float = 0.65f,
  onOffsetChange: ((Long) -> Unit)? = null,
  onFontScaleChange: ((Float) -> Unit)? = null,
  onTextColorChange: ((Long) -> Unit)? = null,
  onBgOpacityChange: ((Float) -> Unit)? = null,
  onPickLocalSubtitleFile: (() -> Unit)? = null,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Subtitles / Closed Captions (CC)",
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Surface(
        color =
          if (activeSubtitle == null) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        border =
          if (activeSubtitle == null) BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
          else null,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onDisableSubtitles),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Subtitles Off", style = MaterialTheme.typography.titleSmall)
          if (activeSubtitle == null) {
            Icon(
              imageVector = Icons.Filled.Check,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      subtitles.forEach { sub ->
        val selected = activeSubtitle?.url == sub.url
        Surface(
          color =
            if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainer,
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth().clickable { onSelectSubtitle(sub) },
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(sub.language, style = MaterialTheme.typography.titleSmall)
              Text(
                text = sub.code.uppercase(Locale.US).ifBlank { "SRT" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { onDownloadSubtitle(sub) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(imageVector = Icons.Filled.Download, contentDescription = "Download subtitle")
              }
              if (selected) {
                Icon(
                  imageVector = Icons.Filled.Check,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      if (subtitles.isEmpty()) {
        Text(
          text = "Subtitles unavailable for this stream.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (onPickLocalSubtitleFile != null) {
        OutlinedButton(
          onClick = onPickLocalSubtitleFile,
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("pick_local_subtitle_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.FolderOpen,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          androidx.compose.foundation.layout.Spacer(modifier = Modifier.size(8.dp))
          Text("Load Local .SRT / .VTT File")
        }
      }

      if (
        onOffsetChange != null ||
          onFontScaleChange != null ||
          onTextColorChange != null ||
          onBgOpacityChange != null
      ) {
        HorizontalDivider(
          color = MaterialTheme.colorScheme.outlineVariant,
          modifier = Modifier.padding(vertical = 4.dp),
        )
        Text(
          text = "Caption Timing & Style",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )

        if (onOffsetChange != null) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val offsetSecLabel = String.format(Locale.US, "%+.1fs", subtitleOffsetMs / 1000.0)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Sync Offset",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = offsetSecLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Slider(
              value = (subtitleOffsetMs.coerceIn(-5_000L, 5_000L) / 100f),
              onValueChange = { steps ->
                val snappedMs = (steps.roundToInt() * 100L).coerceIn(-5_000L, 5_000L)
                onOffsetChange(snappedMs)
              },
              valueRange = -50f..50f,
              steps = 99,
              modifier = Modifier.fillMaxWidth().testTag("subtitle_offset_slider"),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = false,
                onClick = { onOffsetChange((subtitleOffsetMs - 500L).coerceIn(-15_000L, 15_000L)) },
                label = { Text("-0.5s") },
                modifier = Modifier.testTag("subtitle_offset_minus"),
              )
              FilterChip(
                selected = subtitleOffsetMs == 0L,
                onClick = { onOffsetChange(0L) },
                label = { Text("Reset (0.0s)") },
                modifier = Modifier.testTag("subtitle_offset_reset"),
              )
              FilterChip(
                selected = false,
                onClick = { onOffsetChange((subtitleOffsetMs + 500L).coerceIn(-15_000L, 15_000L)) },
                label = { Text("+0.5s") },
                modifier = Modifier.testTag("subtitle_offset_plus"),
              )
            }
          }
        }

        if (onFontScaleChange != null) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Caption Size",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(0.85f to "Small", 1.0f to "Default", 1.25f to "Large", 1.5f to "XL").forEach { (scale, label) ->
                FilterChip(
                  selected = kotlin.math.abs(subtitleFontScale - scale) < 0.05f,
                  onClick = { onFontScaleChange(scale) },
                  label = { Text(label) },
                )
              }
            }
          }
        }

        if (onTextColorChange != null) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Caption Color",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(0xFFFFFFFFL to "White", 0xFFFFD54FL to "Gold", 0xFF80DEEAL to "Cyan").forEach { (argb, label) ->
                FilterChip(
                  selected = subtitleTextColorArgb == argb,
                  onClick = { onTextColorChange(argb) },
                  label = { Text(label) },
                )
              }
            }
          }
        }

        if (onBgOpacityChange != null) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Background Box",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(0f to "None", 0.5f to "Soft", 0.78f to "High Contrast").forEach { (op, label) ->
                FilterChip(
                  selected = kotlin.math.abs(subtitleBgOpacity - op) < 0.05f,
                  onClick = { onBgOpacityChange(op) },
                  label = { Text(label) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun PlayerRecommendationPosterCard(
  movie: Movie,
  isSaved: Boolean,
  onPlay: () -> Unit,
  onToggleWatchlist: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.large,
    modifier =
      modifier
        .clip(MaterialTheme.shapes.large)
        .clickable(onClick = onPlay)
        .testTag("player_rec_card_${movie.id}"),
  ) {
    Column {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .aspectRatio(2f / 3f)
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
              .height(74.dp)
              .align(Alignment.BottomCenter)
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                )
              )
        )

        if (!movie.imdbRating.isNullOrBlank()) {
          Surface(
            color = Color.Black.copy(alpha = 0.78f),
            shape = MaterialTheme.shapes.extraSmall,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
          ) {
            Text(
              text = "★ ${movie.imdbRating}",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
          }
        } else {
          Surface(
            color = Color.Black.copy(alpha = 0.72f),
            shape = MaterialTheme.shapes.extraSmall,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
          ) {
            Text(
              text = movie.mediaType.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
          }
        }

        FilledTonalIconButton(
          onClick = onToggleWatchlist,
          colors =
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor =
                if (isSaved) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.58f),
              contentColor =
                if (isSaved) MaterialTheme.colorScheme.onPrimary else Color.White,
            ),
          modifier =
            Modifier.align(Alignment.TopEnd)
              .padding(6.dp)
              .size(34.dp)
              .minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
            contentDescription = if (isSaved) "Saved" else "Add to watchlist",
            modifier = Modifier.size(16.dp),
          )
        }

        Surface(
          color = MaterialTheme.colorScheme.primary,
          shape = CircleShape,
          modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(34.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = "Play ${movie.title}",
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Surface(
          color = Color.Black.copy(alpha = 0.7f),
          shape = MaterialTheme.shapes.extraSmall,
          modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        ) {
          Text(
            text = movie.releaseYear,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Text(
          text = movie.title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = listOfNotNull(movie.genre, movie.mediaType).joinToString(" • "),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
