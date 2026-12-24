package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.download.StreamDownloadManager
import com.example.data.model.Movie
import com.example.data.remote.MovieCatalogRepository
import com.example.data.remote.moviebox.MovieBoxSeason
import com.example.data.remote.moviebox.MovieBoxStream
import com.example.data.remote.moviebox.MovieBoxSubtitle
import com.example.data.settings.DownloadStorageLocation
import com.example.notifications.DecanNotificationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchDownloadSheet(
  movie: Movie,
  seasons: List<MovieBoxSeason>,
  initialSeason: Int,
  currentStreams: List<MovieBoxStream>,
  currentSubtitles: List<MovieBoxSubtitle>,
  catalogRepository: MovieCatalogRepository,
  allowMetered: Boolean,
  defaultIncludeSubs: Boolean,
  storageLocation: DownloadStorageLocation = DownloadStorageLocation.PUBLIC_DOWNLOADS,
  onChangeStorageLocation: (DownloadStorageLocation) -> Unit = {},
  notifyDownloads: Boolean = true,
  allowRoaming: Boolean = false,
  onDismiss: () -> Unit,
  onNotify: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var chosenStorage by remember(storageLocation) { mutableStateOf(storageLocation) }
  var pendingPermissionLocation by remember { mutableStateOf<DownloadStorageLocation?>(null) }
  val legacyStorageLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val pending = pendingPermissionLocation
      pendingPermissionLocation = null
      if (granted && pending != null) {
        chosenStorage = pending
        onChangeStorageLocation(pending)
      } else if (!granted) {
        onNotify("Storage permission denied on Android 9 or below. Use App Folder or grant access.")
      }
    }

  var resolvedMovie by remember(movie.id, movie.subjectId) { mutableStateOf(movie) }
  var resolvedSeasons by remember(movie.id, seasons) { mutableStateOf(seasons) }
  var resolvedStreams by remember(movie.id, currentStreams) { mutableStateOf(currentStreams) }
  var resolvedSubtitles by remember(movie.id, currentSubtitles) { mutableStateOf(currentSubtitles) }
  var isScanningStreams by remember(movie.id) { mutableStateOf(false) }
  var scanError by remember(movie.id) { mutableStateOf<String?>(null) }
  var rescanTrigger by remember(movie.id) { mutableIntStateOf(0) }

  val isSeriesMode = resolvedSeasons.isNotEmpty()
  val isSeriesFolder =
    isSeriesMode ||
      resolvedMovie.mediaType.equals("Series", ignoreCase = true) ||
      resolvedMovie.mediaType.equals("Anime", ignoreCase = true) ||
      resolvedMovie.mediaType.equals("Drama", ignoreCase = true)
  var selectedSeason by remember {
    mutableIntStateOf(if (initialSeason > 0) initialSeason else (resolvedSeasons.firstOrNull()?.season ?: 1))
  }
  val activeSeasonObj = resolvedSeasons.firstOrNull { it.season == selectedSeason } ?: resolvedSeasons.firstOrNull()
  var selectedEpisodes by remember(selectedSeason) { mutableStateOf<Set<Int>>(emptySet()) }
  var targetQuality by remember { mutableIntStateOf(1080) }
  var includeSubtitles by remember { mutableStateOf(defaultIncludeSubs) }

  LaunchedEffect(movie.id, movie.subjectId, rescanTrigger) {
    val needsSubject = resolvedMovie.subjectId.isBlank()
    val needsDirectStreams = resolvedStreams.none { it.isPlayableDirect }
    if (!needsSubject && (!needsDirectStreams && rescanTrigger == 0)) return@LaunchedEffect

    isScanningStreams = true
    scanError = null
    if (resolvedMovie.subjectId.isBlank()) {
      val matched = catalogRepository.resolvePlayableSubject(resolvedMovie, verifyStream = true)
      if (matched != null) {
        resolvedMovie = matched
      }
    }
    val sid = resolvedMovie.subjectId
    if (sid.isNotBlank()) {
      if (resolvedSeasons.isEmpty() && !resolvedMovie.mediaType.equals("Movie", ignoreCase = true)) {
        val rich = catalogRepository.getMovieBoxRichDetail(sid)
        if (rich != null) {
          resolvedMovie = catalogRepository.mergeWithRichDetail(resolvedMovie, rich.movie)
          if (rich.seasons.isNotEmpty()) {
            resolvedSeasons = rich.seasons
            selectedSeason = if (initialSeason > 0) initialSeason else rich.seasons.first().season
          }
        }
      }
      val se = if (resolvedSeasons.isNotEmpty()) selectedSeason else 0
      val ep = if (se > 0) 1 else 0
      if (resolvedStreams.none { it.isPlayableDirect } || rescanTrigger > 0) {
        val streamsDef = async {
          catalogRepository.getStreams(
            subjectId = sid,
            season = se,
            episode = ep,
            detailPath = resolvedMovie.detailPath,
            forceRefresh = rescanTrigger > 0,
            titleHint = resolvedMovie.title,
          )
        }
        val subsDef = async {
          if (resolvedSubtitles.isEmpty()) {
            catalogRepository.getSubtitles(sid, se, ep, detailPath = resolvedMovie.detailPath)
          } else resolvedSubtitles
        }
        val fetchedStreams = streamsDef.await()
        if (fetchedStreams.isNotEmpty()) {
          resolvedStreams = fetchedStreams
        }
        val fetchedSubs = subsDef.await()
        if (fetchedSubs.isNotEmpty()) {
          resolvedSubtitles = fetchedSubs
        }
      }
    }
    isScanningStreams = false
    if (resolvedMovie.subjectId.isBlank() || (resolvedSeasons.isEmpty() && resolvedStreams.none { it.isPlayableDirect })) {
      scanError =
        if (resolvedStreams.isNotEmpty()) {
          "This title currently provides stream-only (HLS/DASH) feeds, which cannot be downloaded offline."
        } else {
          "No downloadable files found for \"${resolvedMovie.title}\" yet."
        }
    }
  }

  val playableStreams = remember(resolvedStreams) { resolvedStreams.filter { it.isPlayableDirect } }
  var selectedStreamUrls by remember(playableStreams) {
    mutableStateOf(playableStreams.firstOrNull()?.let { setOf(it.url) } ?: emptySet())
  }
  var selectedSubUrls by remember(resolvedSubtitles) {
    val eng = resolvedSubtitles.firstOrNull { it.language.contains("English", true) }
    mutableStateOf(eng?.let { setOf(it.url) } ?: emptySet())
  }

  var isQueueing by remember { mutableStateOf(false) }
  var progressDone by remember { mutableIntStateOf(0) }
  var progressTotal by remember { mutableIntStateOf(0) }

  ModalBottomSheet(
    onDismissRequest = { if (!isQueueing) onDismiss() },
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Batch Download Manager",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = resolvedMovie.title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = { if (!isQueueing) onDismiss() }) {
          Icon(imageVector = Icons.Filled.Close, contentDescription = "Close")
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val folderSuffix =
          if (chosenStorage == DownloadStorageLocation.APP_PRIVATE) chosenStorage.pathHint
          else "${chosenStorage.pathHint}/${if (isSeriesFolder) "Series" else "Movies"}"
        Text(
          text = "Save To: $folderSuffix",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DownloadStorageLocation.entries.forEach { loc ->
            FilterChip(
              selected = chosenStorage == loc,
              onClick = {
                if (!isQueueing) {
                  if (
                    StreamDownloadManager.requiresLegacyStoragePermission(loc) &&
                      !StreamDownloadManager.hasLegacyStoragePermission(context)
                  ) {
                    pendingPermissionLocation = loc
                    legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                  } else {
                    chosenStorage = loc
                    onChangeStorageLocation(loc)
                  }
                }
              },
              label = { Text(loc.label) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            )
          }
        }
      }

      if (isScanningStreams) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          Text(
            text = "Scanning downloadable stream files by ID…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (isSeriesMode && activeSeasonObj != null) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(resolvedSeasons, key = { it.season }) { season ->
            FilterChip(
              selected = season.season == selectedSeason,
              onClick = { if (!isQueueing) selectedSeason = season.season },
              label = { Text("Season ${season.season} (${season.episodeCount} eps)") },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Select Episodes (${selectedEpisodes.size}/${activeSeasonObj.episodeCount})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(
              onClick = {
                val allEps = (1..activeSeasonObj.episodeCount).toSet()
                selectedEpisodes = if (selectedEpisodes.size == allEps.size) emptySet() else allEps
              },
              enabled = !isQueueing,
            ) {
              Icon(
                imageVector = Icons.Filled.SelectAll,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(if (selectedEpisodes.size == activeSeasonObj.episodeCount) "Clear All" else "Select All")
            }
          }
        }

        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 72.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
        ) {
          items((1..activeSeasonObj.episodeCount).toList(), key = { it }) { ep ->
            val checked = ep in selectedEpisodes
            Surface(
              color =
                if (checked) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
              shape = MaterialTheme.shapes.small,
              border =
                BorderStroke(
                  width = 1.dp,
                  color =
                    if (checked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
              modifier =
                Modifier.clickable(enabled = !isQueueing) {
                  selectedEpisodes =
                    if (checked) selectedEpisodes - ep else selectedEpisodes + ep
                }.testTag("batch_ep_$ep"),
            ) {
              Box(
                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  if (checked) {
                    Icon(
                      imageVector = Icons.Filled.CheckCircle,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                  Text(
                    text = "Ep $ep",
                    style = MaterialTheme.typography.labelLarge,
                    color =
                      if (checked) MaterialTheme.colorScheme.onPrimaryContainer
                      else MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Preferred Quality",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1080 to "1080p HD", 720 to "720p", 480 to "480p", 0 to "Best Available").forEach { (q, label) ->
              FilterChip(
                selected = targetQuality == q,
                onClick = { if (!isQueueing) targetQuality = q },
                label = { Text(label) },
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Subtitles,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Also download .srt subtitles",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Switch(
            checked = includeSubtitles,
            onCheckedChange = { if (!isQueueing) includeSubtitles = it },
          )
        }
      } else {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
                imageVector = Icons.Filled.Hd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Video Streams (${playableStreams.size})",
                style = MaterialTheme.typography.titleSmall,
              )
            }
            if (playableStreams.isNotEmpty()) {
              TextButton(
                onClick = {
                  val all = playableStreams.map { it.url }.toSet()
                  selectedStreamUrls = if (selectedStreamUrls.size == all.size) emptySet() else all
                }
              ) {
                Text(if (selectedStreamUrls.size == playableStreams.size) "Clear" else "Select All")
              }
            }
          }

          if (playableStreams.isEmpty() && !isScanningStreams && scanError != null) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = scanError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedButton(onClick = { rescanTrigger++ }) {
                Text("Rescan Download Mirrors")
              }
            }
          }

          playableStreams.forEach { st ->
            val checked = st.url in selectedStreamUrls
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    selectedStreamUrls =
                      if (checked) selectedStreamUrls - st.url else selectedStreamUrls + st.url
                  }
                  .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = checked,
                onCheckedChange = {
                  selectedStreamUrls =
                    if (checked) selectedStreamUrls - st.url else selectedStreamUrls + st.url
                },
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${st.quality} • ${st.format}",
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text = "${st.source}${if (st.sizeMb > 0) " • ${st.sizeMb} MB" else ""}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          if (resolvedSubtitles.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Subtitle Tracks (.srt)",
                style = MaterialTheme.typography.titleSmall,
              )
              TextButton(
                onClick = {
                  val all = resolvedSubtitles.map { it.url }.toSet()
                  selectedSubUrls = if (selectedSubUrls.size == all.size) emptySet() else all
                }
              ) {
                Text(if (selectedSubUrls.size == resolvedSubtitles.size) "Clear" else "Select All")
              }
            }
            resolvedSubtitles.forEach { sub ->
              val checked = sub.url in selectedSubUrls
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      selectedSubUrls =
                        if (checked) selectedSubUrls - sub.url else selectedSubUrls + sub.url
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = {
                    selectedSubUrls =
                      if (checked) selectedSubUrls - sub.url else selectedSubUrls + sub.url
                  },
                )
                Text(
                  text = "${sub.language} (${sub.code.uppercase().ifBlank { "SRT" }})",
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
            }
          }
        }
      }

      if (isQueueing && progressTotal > 0) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          LinearProgressIndicator(
            progress = { progressDone.toFloat() / progressTotal.toFloat().coerceAtLeast(1f) },
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            text = "Resolving & queueing $progressDone / $progressTotal…",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      val totalToQueue =
        if (isSeriesMode) selectedEpisodes.size else (selectedStreamUrls.size + selectedSubUrls.size)

      Button(
        onClick = {
          if (
            StreamDownloadManager.requiresLegacyStoragePermission(chosenStorage) &&
              !StreamDownloadManager.hasLegacyStoragePermission(context)
          ) {
            pendingPermissionLocation = chosenStorage
            legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return@Button
          }
          if (isSeriesMode) {
            val eps = selectedEpisodes.sorted()
            if (eps.isEmpty()) return@Button
            scope.launch {
              isQueueing = true
              progressTotal = eps.size
              progressDone = 0
              val gate = Semaphore(5)
              val counterLock = Mutex()
              var queuedCount = 0
              var failedCount = 0

              val tasks =
                eps.map { ep ->
                  async {
                    gate.withPermit {
                      val streamsDef = async {
                        catalogRepository.getStreams(
                          subjectId = resolvedMovie.subjectId,
                          season = selectedSeason,
                          episode = ep,
                          detailPath = resolvedMovie.detailPath,
                          titleHint = resolvedMovie.title,
                        )
                      }
                      val subsDef = async {
                        if (includeSubtitles) {
                          catalogRepository.getSubtitles(
                            subjectId = resolvedMovie.subjectId,
                            season = selectedSeason,
                            episode = ep,
                            detailPath = resolvedMovie.detailPath,
                          )
                        } else emptyList()
                      }
                      val epStreams = streamsDef.await().filter { it.isPlayableDirect }
                      val epSubs = subsDef.await()

                      val chosenStream =
                        if (targetQuality > 0) {
                          epStreams.firstOrNull { it.qualityValue == targetQuality }
                            ?: epStreams.minByOrNull { kotlin.math.abs(it.qualityValue - targetQuality) }
                            ?: epStreams.firstOrNull()
                        } else {
                          epStreams.firstOrNull()
                        }

                      var epQueued = 0
                      var epFailed = 0
                      if (chosenStream != null) {
                        StreamDownloadManager.enqueueStreamDownload(
                          context = context,
                          movieTitle = resolvedMovie.title,
                          stream = chosenStream,
                          season = selectedSeason,
                          episode = ep,
                          isSeries = true,
                          allowMetered = allowMetered,
                          allowRoaming = allowRoaming,
                          storageLocation = chosenStorage,
                          movieId = resolvedMovie.id,
                          posterUrl = resolvedMovie.posterUrl,
                          backdropUrl = resolvedMovie.backdropUrl,
                          mediaType = resolvedMovie.mediaType,
                          genre = resolvedMovie.genre,
                          releaseYear = resolvedMovie.releaseYear,
                        ).onSuccess { epQueued++ }.onFailure { epFailed++ }
                      } else {
                        epFailed++
                      }

                      if (includeSubtitles && epSubs.isNotEmpty()) {
                        val sub =
                          epSubs.firstOrNull { it.language.contains("English", true) } ?: epSubs.first()
                        StreamDownloadManager.enqueueSubtitleDownload(
                          context = context,
                          movieTitle = resolvedMovie.title,
                          subtitle = sub,
                          season = selectedSeason,
                          episode = ep,
                          isSeries = true,
                          allowMetered = allowMetered,
                          allowRoaming = allowRoaming,
                          storageLocation = chosenStorage,
                          movieId = resolvedMovie.id,
                          posterUrl = resolvedMovie.posterUrl,
                          backdropUrl = resolvedMovie.backdropUrl,
                          mediaType = resolvedMovie.mediaType,
                          genre = resolvedMovie.genre,
                          releaseYear = resolvedMovie.releaseYear,
                        ).onSuccess { epQueued++ }
                      }

                      counterLock.withLock {
                        queuedCount += epQueued
                        failedCount += epFailed
                      }
                      withContext(Dispatchers.Main) { progressDone++ }
                    }
                  }
                }
              tasks.forEach { it.await() }
              isQueueing = false
              if (queuedCount > 0) {
                DecanNotificationManager.notifyBatchQueued(
                  context = context,
                  movieTitle = resolvedMovie.title,
                  fileCount = queuedCount,
                  systemEnabled = notifyDownloads,
                  imageUrl = resolvedMovie.posterUrl,
                  targetMovieId = resolvedMovie.id,
                )
              }
              onNotify("Queued $queuedCount files to ${chosenStorage.pathHint} (${if (failedCount > 0) "$failedCount unavailable" else "ready"})")
              onDismiss()
            }
          } else {
            val streams = playableStreams.filter { it.url in selectedStreamUrls }
            val subs = resolvedSubtitles.filter { it.url in selectedSubUrls }
            val result =
              StreamDownloadManager.enqueueMultiSelection(
                context = context,
                movieTitle = resolvedMovie.title,
                streams = streams,
                subtitles = subs,
                season = 0,
                episode = 0,
                isSeries = isSeriesFolder,
                allowMetered = allowMetered,
                allowRoaming = allowRoaming,
                storageLocation = chosenStorage,
                movieId = resolvedMovie.id,
                posterUrl = resolvedMovie.posterUrl,
                backdropUrl = resolvedMovie.backdropUrl,
                mediaType = resolvedMovie.mediaType,
                genre = resolvedMovie.genre,
                releaseYear = resolvedMovie.releaseYear,
              )
            if (result.queuedFiles > 0) {
              DecanNotificationManager.notifyBatchQueued(
                context = context,
                movieTitle = resolvedMovie.title,
                fileCount = result.queuedFiles,
                systemEnabled = notifyDownloads,
                imageUrl = resolvedMovie.posterUrl,
                targetMovieId = resolvedMovie.id,
              )
            }
            if (result.queuedFiles == 0 && !result.errorMessage.isNullOrBlank()) {
              onNotify(result.errorMessage)
            } else {
              onNotify("Queued ${result.queuedFiles} file(s) to ${chosenStorage.pathHint}")
              onDismiss()
            }
          }
        },
        enabled = totalToQueue > 0 && !isQueueing,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("batch_download_confirm_button"),
      ) {
        if (isQueueing) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Icon(imageVector = Icons.Filled.Download, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text =
              if (isSeriesMode) "Download $totalToQueue Episode${if (totalToQueue == 1) "" else "s"}"
              else "Download $totalToQueue Selected File${if (totalToQueue == 1) "" else "s"}",
            style = MaterialTheme.typography.titleSmall,
          )
        }
      }
    }
  }
}
