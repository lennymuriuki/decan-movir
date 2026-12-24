package com.example.ui.components

import android.app.DownloadManager
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.download.DownloadTaskInfo
import com.example.data.download.OfflineSeriesSummary
import com.example.data.download.StreamDownloadManager
import com.example.data.local.LocalPhoneVideoRepository
import com.example.data.local.PhoneFolderSummary
import com.example.data.local.PhoneVideoItem
import com.example.data.settings.DownloadWatchProgress
import java.util.Locale

private val MintAccent = Color(0xFF2EE59D)
private val PausedCoral = Color(0xFFE06C75)
private val CyanMintBrush =
  Brush.horizontalGradient(listOf(Color(0xFF1CE4D0), Color(0xFF2EE59D)))

@Composable
fun CompactPlayPillButton(
  label: String = "Play",
  isFinished: Boolean = false,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(6.dp))
        .clickable(onClick = onClick),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
      modifier =
        Modifier.height(28.dp)
          .background(CyanMintBrush, RoundedCornerShape(6.dp))
          .padding(horizontal = 15.dp),
    ) {
      if (isFinished) {
        Icon(
          imageVector = Icons.Filled.Replay,
          contentDescription = null,
          tint = Color(0xFF051410),
          modifier = Modifier.size(13.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
      }
      Text(
        text = if (isFinished) "Rewatch" else label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = Color(0xFF051410),
      )
    }
  }
}

@Composable
fun OfflineLandscapeThumbnail(
  artworkUrl: String = "",
  localVideoUri: String? = null,
  isSubtitle: Boolean = false,
  isSeriesFolder: Boolean = false,
  showCenterPlayIcon: Boolean = false,
  hasSubBadge: Boolean = false,
  title: String,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var extractedFrame by remember(localVideoUri, artworkUrl) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(localVideoUri, artworkUrl, isSubtitle) {
    if (artworkUrl.isBlank() && !isSubtitle && !localVideoUri.isNullOrBlank()) {
      extractedFrame =
        LocalPhoneVideoRepository.loadVideoThumbnail(context, localVideoUri)
          ?: StreamDownloadManager.loadVideoFrameThumbnail(context, localVideoUri)
    }
  }

  Box(
    modifier =
      modifier
        .size(width = 104.dp, height = 58.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
  ) {
    val frame = extractedFrame
    when {
      artworkUrl.isNotBlank() -> {
        MoviePosterImage(
          imageUrl = artworkUrl,
          contentDescription = title,
          modifier = Modifier.fillMaxSize(),
        )
      }
      frame != null -> {
        Image(
          bitmap = frame.asImageBitmap(),
          contentDescription = title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
      else -> {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.linearGradient(
                  listOf(
                    Color(0xFF232730),
                    Color(0xFF171A21),
                  )
                )
              ),
          contentAlignment = Alignment.Center,
        ) {
          if (!showCenterPlayIcon) {
            Icon(
              imageVector =
                when {
                  isSubtitle -> Icons.Filled.ClosedCaption
                  isSeriesFolder -> Icons.Filled.VideoLibrary
                  else -> Icons.Filled.Movie
                },
              contentDescription = title,
              tint = Color(0xFF9CA3AF),
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }

    if (showCenterPlayIcon) {
      Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.94f),
          modifier = Modifier.size(26.dp),
        )
      }
    }

    if (isSeriesFolder) {
      Surface(
        color = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.FolderOpen,
          contentDescription = "Series Folder",
          tint = Color.White.copy(alpha = 0.92f),
          modifier = Modifier.padding(2.dp).size(12.dp),
        )
      }
    }

    if (hasSubBadge) {
      Surface(
        color = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(3.dp),
        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
      ) {
        Text(
          text = "CC",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = MintAccent,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ActiveDownloadingRow(
  task: DownloadTaskInfo,
  selectionMode: Boolean,
  isSelected: Boolean,
  onToggleSelect: () -> Unit,
  onLongPress: () -> Unit,
  onPauseOrResume: () -> Unit,
  onDelete: () -> Unit,
  onRetry: (() -> Unit)? = null,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val isPaused = task.status == DownloadManager.STATUS_PAUSED
  val isWaiting =
    task.status == DownloadManager.STATUS_PENDING ||
      task.reasonHint?.contains("Waiting", ignoreCase = true) == true

  val headerTitle =
    remember(task.title, task.cleanDisplayTitle, task.qualityLabel, task.episodeCode) {
      buildString {
        append(task.cleanDisplayTitle)
        if (task.qualityLabel.isNotBlank()) {
          append(" ")
          append(task.qualityLabel)
        }
        val ep = task.episodeCode
        if (!ep.isNullOrBlank()) {
          append(" ")
          append(ep)
        }
      }
    }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(
          if (selectionMode && isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
          else Color.Transparent
        )
        .combinedClickable(
          onClick = { if (selectionMode) onToggleSelect() },
          onLongClick = onLongPress,
        )
        .padding(vertical = 6.dp)
        .testTag("download_item_${task.id}"),
  ) {
    if (selectionMode) {
      Checkbox(
        checked = isSelected,
        onCheckedChange = { onToggleSelect() },
        modifier = Modifier.testTag("download_checkbox_${task.id}"),
      )
    }

    OfflineLandscapeThumbnail(
      artworkUrl = task.displayArtworkUrl,
      isSubtitle = task.isSubtitle,
      isSeriesFolder = task.isSeriesFolder,
      showCenterPlayIcon = true,
      title = task.cleanDisplayTitle,
    )

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = headerTitle,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.size(26.dp).minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = "Download options",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
          }
          DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            DropdownMenuItem(
              text = { Text("Cancel & Remove") },
              leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onDelete()
              },
            )
          }
        }
      }

      if (task.totalBytes > 0L) {
        LinearProgressIndicator(
          progress = { task.progressFraction.coerceIn(0.01f, 1f) },
          color = if (isPaused) PausedCoral else MintAccent,
          trackColor = Color(0xFF282C36),
          modifier = Modifier.fillMaxWidth().height(2.dp).clip(CircleShape),
        )
      } else if (!task.isFailed) {
        LinearProgressIndicator(
          color = MintAccent,
          trackColor = Color(0xFF282C36),
          modifier = Modifier.fillMaxWidth().height(2.dp).clip(CircleShape),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val dlMb = task.bytesDownloaded / (1024.0 * 1024.0)
        val totalStr =
          if (task.totalBytes > 0L) {
            val gb = task.totalBytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) String.format(Locale.US, "%.1fGB", gb)
            else String.format(Locale.US, "%.1fMB", task.totalBytes / (1024.0 * 1024.0))
          } else "--"
        Text(
          text = String.format(Locale.US, "%.1fMB / %s", dlMb, totalStr),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text =
            when {
              isWaiting -> "Waiting"
              isPaused -> "Paused"
              task.isFailed -> "Failed"
              task.totalBytes > 0L -> "${(task.progressFraction * 100).toInt()}%"
              else -> "Downloading"
            },
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
          color =
            when {
              task.isFailed || isPaused -> PausedCoral
              isWaiting -> MaterialTheme.colorScheme.onSurfaceVariant
              else -> MintAccent
            },
        )
      }
    }

    if (!selectionMode) {
      if (task.isWorkManaged && !task.isFailed) {
        IconButton(
          onClick = onPauseOrResume,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("pause_resume_download_${task.id}"),
        ) {
          if (isPaused) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.size(28.dp).clip(CircleShape).background(MintAccent),
            ) {
              Icon(
                imageVector = Icons.Filled.ArrowDownward,
                contentDescription = "Resume download",
                tint = Color(0xFF051410),
                modifier = Modifier.size(16.dp),
              )
            }
          } else {
            Surface(
              color = Color.Transparent,
              shape = CircleShape,
              border = BorderStroke(1.25.dp, Color(0xFF9CA3AF)),
              modifier = Modifier.size(28.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.Pause,
                  contentDescription = "Pause download",
                  tint = Color(0xFFD1D5DB),
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (task.isWorkManaged && task.isFailed && onRetry != null) {
            IconButton(
              onClick = onRetry,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("retry_download_${task.id}"),
            ) {
              Icon(
                imageVector = Icons.Filled.Replay,
                contentDescription = "Retry download",
                tint = MintAccent,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          IconButton(
            onClick = onDelete,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_download_${task.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Remove download",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OfflineSeriesFolderRow(
  series: OfflineSeriesSummary,
  watchSummaryLabel: String?,
  watchProgressFraction: Float,
  isFinished: Boolean,
  selectionMode: Boolean,
  isSelected: Boolean,
  onToggleSelect: () -> Unit,
  onLongPress: () -> Unit,
  onOpenSeries: () -> Unit,
  onContinueSeries: () -> Unit = onOpenSeries,
  onDeleteSeries: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val firstCompletedVideo =
    remember(series) {
      series.allEpisodesOrdered.firstOrNull {
        it.task.isCompleted && it.task.isVideo && !it.task.localUri.isNullOrBlank()
      }?.task
    }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(
          if (selectionMode && isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
          else Color.Transparent
        )
        .combinedClickable(
          onClick = { if (selectionMode) onToggleSelect() else onOpenSeries() },
          onLongClick = onLongPress,
        )
        .padding(vertical = 6.dp)
        .testTag("download_folder_${series.key}"),
  ) {
    if (selectionMode) {
      Checkbox(
        checked = isSelected,
        onCheckedChange = { onToggleSelect() },
        modifier = Modifier.testTag("folder_checkbox_${series.key}"),
      )
    }

    OfflineLandscapeThumbnail(
      artworkUrl = series.displayArtworkUrl,
      localVideoUri = firstCompletedVideo?.localUri,
      isSeriesFolder = true,
      showCenterPlayIcon = true,
      hasSubBadge = series.subtitleCount > 0,
      title = series.seriesTitle,
    )

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = series.seriesTitle,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      val sizeText = LocalPhoneVideoRepository.formatFileSize(series.totalBytes)
      Text(
        text =
          "${series.totalVideoCount} episode(s) | $sizeText",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )

      Text(
        text = watchSummaryLabel?.takeIf { it.isNotBlank() } ?: "Not open",
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontWeight =
              if (!watchSummaryLabel.isNullOrBlank()) FontWeight.Medium else FontWeight.Normal
          ),
        color =
          when {
            isFinished -> MintAccent
            !watchSummaryLabel.isNullOrBlank() -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (watchProgressFraction > 0f || isFinished) {
        LinearProgressIndicator(
          progress = { if (isFinished) 1f else watchProgressFraction.coerceIn(0.02f, 1f) },
          color = MintAccent,
          trackColor = Color(0xFF282C36),
          modifier = Modifier.fillMaxWidth().height(2.5.dp).clip(CircleShape),
        )
      }
    }

    if (!selectionMode) {
      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.size(26.dp).minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.MoreVert,
              contentDescription = "Series options",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
          }
          DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            DropdownMenuItem(
              text = { Text("View Seasons & Episodes") },
              leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onOpenSeries()
              },
            )
            DropdownMenuItem(
              text = { Text("Remove Series Downloads") },
              leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onDeleteSeries()
              },
            )
          }
        }

        CompactPlayPillButton(
          label = "Play",
          isFinished = isFinished,
          onClick = onContinueSeries,
          modifier = Modifier.testTag("play_series_${series.key}"),
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OfflineEpisodeOrMovieRow(
  title: String,
  subtitleMeta: String,
  artworkUrl: String,
  localUri: String?,
  isSubtitle: Boolean,
  hasSubBadge: Boolean,
  isCompletedVideo: Boolean,
  watchProgress: DownloadWatchProgress?,
  isHighlighted: Boolean = false,
  selectionMode: Boolean = false,
  isSelected: Boolean = false,
  itemTestTag: String,
  playTestTag: String,
  checkboxTestTag: String = "",
  onToggleSelect: () -> Unit = {},
  onLongPress: () -> Unit = {},
  onPlay: () -> Unit,
  onSaveToGallery: (() -> Unit)? = null,
  onShare: (() -> Unit)? = null,
  onExport: (() -> Unit)? = null,
  onMarkWatched: (() -> Unit)? = null,
  onDelete: (() -> Unit)? = null,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(
          when {
            selectionMode && isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
            else -> Color.Transparent
          }
        )
        .border(
          width = if (isHighlighted || (selectionMode && isSelected)) 1.dp else 0.dp,
          color =
            if (isHighlighted || (selectionMode && isSelected)) MaterialTheme.colorScheme.primary
            else Color.Transparent,
          shape = RoundedCornerShape(8.dp),
        )
        .combinedClickable(
          onClick = {
            if (selectionMode) onToggleSelect() else if (isCompletedVideo) onPlay()
          },
          onLongClick = onLongPress,
        )
        .padding(vertical = 6.dp)
        .testTag(itemTestTag),
  ) {
    if (selectionMode) {
      Checkbox(
        checked = isSelected,
        onCheckedChange = { onToggleSelect() },
        modifier = Modifier.testTag(checkboxTestTag),
      )
    }

    OfflineLandscapeThumbnail(
      artworkUrl = artworkUrl,
      localVideoUri = if (isCompletedVideo) localUri else null,
      isSubtitle = isSubtitle,
      showCenterPlayIcon = isCompletedVideo,
      hasSubBadge = hasSubBadge,
      title = title,
    )

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (subtitleMeta.isNotBlank()) {
        Text(
          text = subtitleMeta,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (isCompletedVideo) {
        val statusLabel =
          when {
            watchProgress?.isFinished == true -> "Finished"
            watchProgress?.isInProgress == true && watchProgress.percentWatched > 0 ->
              "${watchProgress.percentWatched}% watched"
            watchProgress?.isInProgress == true -> "In progress"
            else -> "Not open"
          }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (watchProgress?.isFinished == true) {
            Icon(
              imageVector = Icons.Filled.DoneAll,
              contentDescription = null,
              tint = MintAccent,
              modifier = Modifier.size(13.dp),
            )
          }
          Text(
            text = statusLabel,
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight =
                  if (watchProgress?.isInProgress == true || watchProgress?.isFinished == true) {
                    FontWeight.Medium
                  } else FontWeight.Normal
              ),
            color =
              when {
                watchProgress?.isFinished == true -> MintAccent
                watchProgress?.isInProgress == true -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }

        if (watchProgress != null && (watchProgress.isInProgress || watchProgress.isFinished)) {
          LinearProgressIndicator(
            progress = {
              if (watchProgress.isFinished) 1f else watchProgress.fraction.coerceIn(0.02f, 1f)
            },
            color = MintAccent,
            trackColor = Color(0xFF282C36),
            modifier = Modifier.fillMaxWidth().height(2.5.dp).clip(CircleShape),
          )
        }
      }
    }

    if (!selectionMode) {
      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        if (onShare != null || onExport != null || onSaveToGallery != null || onMarkWatched != null || onDelete != null) {
          Box {
            IconButton(
              onClick = { menuExpanded = true },
              modifier = Modifier.size(26.dp).minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "More actions",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
              if (onShare != null) {
                DropdownMenuItem(
                  text = { Text("Share Video") },
                  leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                  onClick = {
                    menuExpanded = false
                    onShare()
                  },
                )
              }
              if (onExport != null) {
                DropdownMenuItem(
                  text = { Text("Export File…") },
                  leadingIcon = { Icon(Icons.Filled.SaveAlt, contentDescription = null) },
                  onClick = {
                    menuExpanded = false
                    onExport()
                  },
                )
              }
              if (onMarkWatched != null) {
                DropdownMenuItem(
                  text = { Text("Mark as Watched") },
                  leadingIcon = { Icon(Icons.Filled.CheckCircle, contentDescription = null) },
                  onClick = {
                    menuExpanded = false
                    onMarkWatched()
                  },
                )
              }
              if (onSaveToGallery != null) {
                DropdownMenuItem(
                  text = { Text("Save to Gallery") },
                  leadingIcon = { Icon(Icons.Filled.PermMedia, contentDescription = null) },
                  onClick = {
                    menuExpanded = false
                    onSaveToGallery()
                  },
                )
              }
              if (onDelete != null) {
                DropdownMenuItem(
                  text = { Text("Remove") },
                  leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                  onClick = {
                    menuExpanded = false
                    onDelete()
                  },
                )
              }
            }
          }
        }

        if (isCompletedVideo) {
          CompactPlayPillButton(
            label = "Play",
            isFinished = watchProgress?.isFinished == true,
            onClick = onPlay,
            modifier = Modifier.testTag(playTestTag),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = "Ready",
            tint = MintAccent,
            modifier = Modifier.padding(6.dp).size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
fun PhoneVideoFolderRow(
  folder: PhoneFolderSummary,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 8.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier.size(width = 56.dp, height = 44.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Filled.FolderOpen,
          contentDescription = null,
          tint = MintAccent,
          modifier = Modifier.size(22.dp),
        )
      }
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = folder.folderName,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text =
          "${folder.videoCount} video(s) | ${LocalPhoneVideoRepository.formatFileSize(folder.totalBytes)} | ${folder.storageLabel}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      imageVector = Icons.Filled.SdStorage,
      contentDescription = folder.storageLabel,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
fun PhoneVideoRow(
  video: PhoneVideoItem,
  watchProgress: DownloadWatchProgress?,
  onPlay: () -> Unit,
  onShare: (() -> Unit)? = null,
  onExport: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var resolvedDurationMs by remember(video.contentUri) { mutableStateOf(video.durationMs) }
  var resolvedWidth by remember(video.contentUri) { mutableStateOf(video.width) }
  var resolvedHeight by remember(video.contentUri) { mutableStateOf(video.height) }

  LaunchedEffect(video.contentUri) {
    if (resolvedDurationMs <= 0L || resolvedHeight <= 0) {
      val (dur, dims) =
        LocalPhoneVideoRepository.resolveVideoDurationAndSize(context, video.contentUri)
      if (dur > 0L) resolvedDurationMs = dur
      if (dims.first > 0 && dims.second > 0) {
        resolvedWidth = dims.first
        resolvedHeight = dims.second
      }
    }
  }

  val enriched =
    video.copy(durationMs = resolvedDurationMs, width = resolvedWidth, height = resolvedHeight)
  val metaParts =
    listOfNotNull(
      enriched.resolutionLabel.takeIf { it.isNotBlank() },
      enriched.formattedDuration.takeIf { it.isNotBlank() },
      enriched.formattedSize.takeIf { enriched.sizeBytes > 0L },
      enriched.storageLabel,
    )

  OfflineEpisodeOrMovieRow(
    title = enriched.title,
    subtitleMeta = metaParts.joinToString(" | "),
    artworkUrl = "",
    localUri = enriched.contentUri,
    isSubtitle = false,
    hasSubBadge = false,
    isCompletedVideo = true,
    watchProgress = watchProgress,
    itemTestTag = "phone_video_${enriched.id}",
    playTestTag = "play_phone_video_${enriched.id}",
    onPlay = onPlay,
    onShare = onShare,
    onExport = onExport,
  )
}
