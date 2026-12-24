package com.example.ui.screens

import android.Manifest
import android.app.DownloadManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.download.DownloadTaskInfo
import com.example.data.download.OfflineEpisodeItem
import com.example.data.download.OfflineSeriesHierarchy
import com.example.data.download.OfflineSeriesSummary
import com.example.data.download.StreamDownloadManager
import com.example.data.local.LocalPhoneVideoRepository
import com.example.data.local.PhoneVideoItem
import com.example.data.local.PhoneVideoSortMode
import com.example.data.local.SafBreadcrumb
import com.example.data.local.SafDirectoryListing
import com.example.data.model.Movie
import com.example.data.settings.DownloadMode
import com.example.data.settings.DownloadStorageLocation
import com.example.data.settings.DownloadWatchProgress
import com.example.data.settings.PlaybackProgressStore
import com.example.ui.components.ActiveDownloadingRow
import com.example.ui.components.MoviePosterImage
import com.example.ui.components.OfflineEpisodeOrMovieRow
import com.example.ui.components.OfflineSeriesFolderRow
import com.example.ui.components.PhoneVideoFolderRow
import com.example.ui.components.PhoneVideoRow
import com.example.ui.navigation.OfflineLibraryNavState
import com.example.ui.navigation.OfflineLibraryTab
import com.example.util.MediaExportHelper
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadsScreen(
  storageLocation: DownloadStorageLocation = DownloadStorageLocation.PUBLIC_DOWNLOADS,
  allowMeteredDownloads: Boolean = true,
  downloadMode: DownloadMode = DownloadMode.MULTI,
  progressStore: PlaybackProgressStore? = null,
  navState: OfflineLibraryNavState = remember { OfflineLibraryNavState() },
  previewTasks: List<DownloadTaskInfo>? = null,
  onChangeStorageLocation: (DownloadStorageLocation) -> Unit = {},
  onSetAllowMeteredDownloads: (Boolean) -> Unit = {},
  onSetDownloadMode: (DownloadMode) -> Unit = {},
  onPlayLocalFile: (localUri: String, title: String) -> Unit = { _, _ -> },
  onPlayDownloadedTask:
    ((task: DownloadTaskInfo, resumePositionMs: Long, seriesKey: String?) -> Unit)? =
    null,
  onPlayPhoneVideo:
    ((video: PhoneVideoItem, resumePositionMs: Long, playlist: List<PhoneVideoItem>) -> Unit)? =
    null,
  onRemoveDownloads: ((List<Long>) -> Int)? = null,
  onExploreMovies: () -> Unit,
  onNotify: (String) -> Unit,
  forYouMovies: List<Movie> = emptyList(),
  onOpenForYouMovie: (Movie) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()

  var tasks by remember(previewTasks) { mutableStateOf(previewTasks ?: emptyList()) }
  var selectionMode by remember { mutableStateOf(false) }
  var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
  var selectedFolderKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
  var pendingStorageLoc by remember { mutableStateOf<DownloadStorageLocation?>(null) }
  var pendingGalleryTask by remember { mutableStateOf<DownloadTaskInfo?>(null) }
  var pendingExportSource by remember { mutableStateOf<Pair<String, String>?>(null) }
  var pendingBatchExportItems by remember {
    mutableStateOf<List<MediaExportHelper.BatchExportItem>>(emptyList())
  }
  var batchExportStatus by remember { mutableStateOf<String?>(null) }

  val exportDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { destUri ->
      val pending = pendingExportSource
      pendingExportSource = null
      if (destUri != null && pending != null) {
        val (srcUri, title) = pending
        scope.launch {
          MediaExportHelper.exportVideoToDocumentUri(context, srcUri, destUri)
            .onSuccess { bytes ->
              val sizeLabel = LocalPhoneVideoRepository.formatFileSize(bytes)
              onNotify("Exported \"$title\" ($sizeLabel)")
            }
            .onFailure { err ->
              onNotify(err.localizedMessage ?: "Export failed")
            }
        }
      }
    }

  val batchExportFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
      val items = pendingBatchExportItems
      pendingBatchExportItems = emptyList()
      if (treeUri != null && items.isNotEmpty()) {
        scope.launch {
          batchExportStatus = "Exporting 0/${items.size}…"
          val summary =
            MediaExportHelper.exportVideosToTreeUri(context, treeUri, items) { done, total, current ->
              batchExportStatus =
                if (done < total) "Exporting ${done + 1}/$total: $current"
                else null
            }
          batchExportStatus = null
          selectedIds = emptySet()
          selectedFolderKeys = emptySet()
          selectionMode = false
          val sizeLabel = LocalPhoneVideoRepository.formatFileSize(summary.totalBytes)
          val msg =
            if (summary.failedCount == 0) {
              "Exported ${summary.exportedCount} video(s) ($sizeLabel)"
            } else {
              "Exported ${summary.exportedCount}, failed ${summary.failedCount} (${summary.firstError.orEmpty()})"
            }
          onNotify(msg)
        }
      }
    }

  fun startExportVideo(uriString: String, title: String, mimeType: String? = null) {
    if (uriString.isBlank()) {
      onNotify("File unavailable for export")
      return
    }
    pendingExportSource = uriString to title
    val suggested = MediaExportHelper.buildSuggestedExportFilename(title, uriString, mimeType)
    exportDocumentLauncher.launch(suggested)
  }

  fun startShareVideo(uriString: String, title: String, mimeType: String? = null) {
    MediaExportHelper.shareVideo(context, uriString, title, mimeType)
      .onFailure { err -> onNotify(err.localizedMessage ?: "Unable to share video") }
  }

  // Phone videos & SAF state
  var hasVideoPermission by remember {
    mutableStateOf(LocalPhoneVideoRepository.hasVideoAccessPermission(context))
  }
  var phoneVideos by remember { mutableStateOf<List<PhoneVideoItem>>(emptyList()) }
  var safRoots by remember { mutableStateOf(LocalPhoneVideoRepository.getPersistedSafTrees(context)) }
  var safListing by remember { mutableStateOf<SafDirectoryListing?>(null) }
  var isScanningPhone by remember { mutableStateOf(false) }
  val resolvedDurationCache = remember { mutableStateMapOf<String, Long>() }

  val availableStorageText = remember(tasks) {
    LocalPhoneVideoRepository.formatAvailableGigabytes(
      LocalPhoneVideoRepository.getAvailableStorageBytes(context)
    )
  }

  val videoPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasVideoPermission = granted
      if (granted) {
        scope.launch {
          isScanningPhone = true
          phoneVideos = LocalPhoneVideoRepository.scanMediaStoreVideos(context)
          isScanningPhone = false
        }
      } else {
        onNotify("Video permission denied. You can still pick specific folders using Add Folder.")
      }
    }

  val safFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
      if (treeUri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        val added = LocalPhoneVideoRepository.persistSafTreeUri(context, treeUri)
        safRoots = LocalPhoneVideoRepository.getPersistedSafTrees(context)
        if (added != null) {
          navState.selectedTab = OfflineLibraryTab.PHONE_VIDEOS
          navState.activePhoneFolderId = null
          navState.safBreadcrumbs = listOf(added)
          onNotify("Added folder: ${added.label}")
        }
      }
    }

  val storagePermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val targetLoc = pendingStorageLoc
      val targetTask = pendingGalleryTask
      pendingStorageLoc = null
      pendingGalleryTask = null
      if (!granted) {
        onNotify("Storage permission denied. Choose App Folder or allow permission in settings.")
        return@rememberLauncherForActivityResult
      }
      if (targetLoc != null) {
        onChangeStorageLocation(targetLoc)
        onNotify("New downloads will save to ${targetLoc.pathHint}")
      } else if (targetTask != null) {
        val uri = targetTask.localUri
        if (!uri.isNullOrBlank()) {
          scope.launch {
            StreamDownloadManager.saveVideoToGallery(
              context = context,
              localUri = uri,
              folderTitle = targetTask.folderName,
              displayTitle = targetTask.title,
            ).onSuccess {
              onNotify("Saved ${targetTask.title} to Gallery/Movies/DecanMovie")
            }.onFailure { err ->
              onNotify(err.localizedMessage ?: "Could not save to Gallery")
            }
          }
        }
      }
    }

  val watchProgressMap: Map<String, DownloadWatchProgress> =
    if (progressStore != null) {
      progressStore.downloadProgressMap.collectAsStateWithLifecycle().value
    } else {
      emptyMap()
    }

  LaunchedEffect(previewTasks) {
    if (previewTasks != null) {
      tasks = previewTasks
      return@LaunchedEffect
    }
    while (true) {
      tasks = StreamDownloadManager.queryAllDownloadsAsync(context)
      delay(1200L)
    }
  }

  // Scan local phone videos when entering Phone Videos tab with permission
  LaunchedEffect(navState.selectedTab, hasVideoPermission) {
    if (navState.selectedTab == OfflineLibraryTab.PHONE_VIDEOS && hasVideoPermission && phoneVideos.isEmpty()) {
      isScanningPhone = true
      phoneVideos = LocalPhoneVideoRepository.scanMediaStoreVideos(context)
      isScanningPhone = false
    }
  }

  // Browse SAF directory when breadcrumb changes
  val activeSafCrumb = navState.safBreadcrumbs.lastOrNull()
  LaunchedEffect(activeSafCrumb) {
    if (activeSafCrumb != null) {
      safListing =
        LocalPhoneVideoRepository.browseSafDirectory(
          context = context,
          treeUriString = activeSafCrumb.treeUri,
          parentDocumentId = activeSafCrumb.documentId,
          folderLabel = activeSafCrumb.label,
        )
    } else {
      safListing = null
    }
  }

  val seriesHierarchy = remember(tasks) { OfflineSeriesHierarchy.buildSeriesHierarchy(tasks) }
  val openedSeries =
    remember(seriesHierarchy, navState.openSeriesKey) {
      navState.openSeriesKey?.let { key -> seriesHierarchy.firstOrNull { it.key == key } }
    }

  val activeTasks = remember(tasks) { tasks.filter { it.isActive || it.isFailed } }
  val completedMovies =
    remember(tasks, navState.offlineSearchQuery) {
      val base =
        tasks.filter {
          !it.isSeriesFolder &&
            !(it.seasonNumber > 0 && it.episodeNumber > 0) &&
            it.isCompleted &&
            it.isVideo
        }
      val q = navState.offlineSearchQuery.trim()
      if (q.isBlank()) base else base.filter { it.title.contains(q, ignoreCase = true) }
    }
  val filteredAllTasks =
    remember(tasks, navState.offlineSearchQuery) {
      val q = navState.offlineSearchQuery.trim()
      if (q.isBlank()) tasks else tasks.filter { it.title.contains(q, ignoreCase = true) }
    }

  val phoneFolders = remember(phoneVideos) { LocalPhoneVideoRepository.groupVideosByFolder(phoneVideos) }
  val activePhoneFolderVideos =
    remember(phoneVideos, phoneFolders, navState.activePhoneFolderId, navState.phoneSearchQuery, navState.phoneSortMode) {
      val base =
        if (navState.activePhoneFolderId != null) {
          phoneFolders.firstOrNull { it.folderId == navState.activePhoneFolderId }?.items.orEmpty()
        } else {
          phoneVideos
        }
      LocalPhoneVideoRepository.filterAndSortVideos(
        videos = base,
        query = navState.phoneSearchQuery,
        sortMode = navState.phoneSortMode,
      )
    }

  val displayedSafVideos =
    remember(safListing, navState.phoneSearchQuery, navState.phoneSortMode) {
      LocalPhoneVideoRepository.filterAndSortVideos(
        videos = safListing?.videos.orEmpty(),
        query = navState.phoneSearchQuery,
        sortMode = navState.phoneSortMode,
      )
    }

  // Scroll restoration per navigation view key
  val scrollKey = navState.currentScrollKey()
  LaunchedEffect(scrollKey) {
    val saved = navState.getScroll(scrollKey)
    if (saved.index > 0 || saved.offset > 0) {
      listState.scrollToItem(saved.index, saved.offset)
    }
  }
  DisposableEffect(scrollKey) {
    onDispose {
      navState.saveScroll(
        key = scrollKey,
        index = listState.firstVisibleItemIndex,
        offset = listState.firstVisibleItemScrollOffset,
      )
    }
  }

  BackHandler(enabled = selectionMode || navState.canNavigateBackInsideOffline()) {
    if (selectionMode) {
      selectionMode = false
      selectedIds = emptySet()
      selectedFolderKeys = emptySet()
    } else {
      navState.navigateBackOneLevel()
    }
  }

  fun performDeleteTasks(tasksToRemove: List<DownloadTaskInfo>): Int {
    if (tasksToRemove.isEmpty()) return 0
    val ids = tasksToRemove.map { it.id }
    val removedCount =
      onRemoveDownloads?.invoke(ids)
        ?: StreamDownloadManager.removeDownload(context, *ids.toLongArray())
    tasksToRemove.forEach { t ->
      progressStore?.clearDownloadWatchProgress(
        movieId = t.movieId,
        season = t.seasonNumber,
        episode = t.episodeNumber,
        localUri = t.localUri.orEmpty(),
        relativePath = t.relativePath,
        title = t.title,
      )
    }
    if (previewTasks != null) {
      tasks = tasks.filterNot { it.id in ids.toSet() }
    } else {
      tasks = tasks.filterNot { it.id in ids.toSet() }
      scope.launch { tasks = StreamDownloadManager.queryAllDownloadsAsync(context) }
    }
    return removedCount
  }

  fun launchOfflineTaskPlayback(task: DownloadTaskInfo, seriesKey: String?) {
    val uri = task.localUri
    if (uri.isNullOrBlank()) {
      onNotify("File URI unavailable for playback")
      return
    }
    navState.saveScroll(
      key = navState.currentScrollKey(),
      index = listState.firstVisibleItemIndex,
      offset = listState.firstVisibleItemScrollOffset,
    )
    navState.markPlayingEpisode(
      episodeKey = seriesKey?.let { "${it}_s${task.seasonNumber}_e${task.episodeNumber}" },
      episodeUri = uri,
    )
    val wp =
      watchProgressMap.let {
        PlaybackProgressStore.findInMap(
          records = it,
          movieId = task.movieId,
          season = task.seasonNumber,
          episode = task.episodeNumber,
          localUri = uri,
          relativePath = task.relativePath,
          title = task.title,
        )
      }
    val resumeMs = if (wp != null && !wp.isFinished) wp.positionMs else 0L
    if (onPlayDownloadedTask != null) {
      onPlayDownloadedTask(task, resumeMs, seriesKey)
    } else {
      onPlayLocalFile(uri, task.title)
    }
  }

  val isInsideNestedView = openedSeries != null || activeSafCrumb != null || navState.activePhoneFolderId != null

  Column(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      state = listState,
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("downloads_list"),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // TOP HEADER BAR
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (isInsideNestedView) {
              IconButton(
                onClick = {
                  selectionMode = false
                  selectedIds = emptySet()
                  selectedFolderKeys = emptySet()
                  navState.navigateBackOneLevel()
                },
                modifier =
                  Modifier.minimumInteractiveComponentSize().testTag("downloads_folder_back_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = "Back",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            } else {
              Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.size(40.dp).testTag("downloads_brand_logo"),
              ) {
                Image(
                  painter = painterResource(id = R.drawable.img_decan_launcher),
                  contentDescription = "Decan Movie Logo",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              }
            }

            Column {
              val headerTitle =
                when {
                  openedSeries != null -> openedSeries.seriesTitle
                  activeSafCrumb != null -> activeSafCrumb.label
                  navState.activePhoneFolderId != null -> navState.activePhoneFolderName ?: "Folder"
                  else -> "Downloads"
                }
              val headerSubtitle =
                when {
                  openedSeries != null ->
                    "${openedSeries.seasons.size} season(s) • ${openedSeries.totalVideoCount} episode(s)"
                  activeSafCrumb != null -> "SAF Folder • ${displayedSafVideos.size} video(s)"
                  navState.activePhoneFolderId != null ->
                    "${activePhoneFolderVideos.size} video(s)"
                  else -> storageLocation.pathHint
                }
              Text(
                text = headerTitle,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (isInsideNestedView) {
                Text(
                  text = headerSubtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (tasks.isNotEmpty() && navState.selectedTab != OfflineLibraryTab.PHONE_VIDEOS) {
              Surface(
                onClick = {
                  selectionMode = !selectionMode
                  if (!selectionMode) {
                    selectedIds = emptySet()
                    selectedFolderKeys = emptySet()
                  }
                },
                color =
                  if (selectionMode) MaterialTheme.colorScheme.primary
                  else Color(0xFF1A2524),
                shape = CircleShape,
                modifier =
                  Modifier.minimumInteractiveComponentSize().testTag("downloads_select_mode_button"),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                  Icon(
                    imageVector = if (selectionMode) Icons.Filled.Close else Icons.Filled.FolderOpen,
                    contentDescription = if (selectionMode) "Exit selection mode" else "Select downloads",
                    tint =
                      if (selectionMode) Color(0xFF051410)
                      else Color(0xFF2EE59D),
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = if (selectionMode) "Done" else "Manage",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color =
                      if (selectionMode) Color(0xFF051410)
                      else Color(0xFF2EE59D),
                  )
                }
              }
            }
            IconButton(
              onClick = {
                if (navState.selectedTab == OfflineLibraryTab.PHONE_VIDEOS) {
                  scope.launch {
                    isScanningPhone = true
                    if (hasVideoPermission) {
                      phoneVideos = LocalPhoneVideoRepository.scanMediaStoreVideos(context)
                    }
                    safRoots = LocalPhoneVideoRepository.getPersistedSafTrees(context)
                    isScanningPhone = false
                  }
                } else if (previewTasks == null) {
                  scope.launch { tasks = StreamDownloadManager.queryAllDownloadsAsync(context) }
                }
              },
              modifier =
                Modifier.minimumInteractiveComponentSize().testTag("downloads_refresh_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Refresh",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      // DOWNLOADING (N) SECTION AT TOP (matching screenshot 1)
      if (!isInsideNestedView && activeTasks.isNotEmpty() && navState.selectedTab != OfflineLibraryTab.PHONE_VIDEOS) {
        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Downloading (${activeTasks.size})",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onBackground,
            )
            TextButton(
              onClick = {
                selectionMode = !selectionMode
                if (!selectionMode) {
                  selectedIds = emptySet()
                  selectedFolderKeys = emptySet()
                }
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("downloading_manage_button"),
            ) {
              Text(
                text = if (selectionMode) "Done" else "Manage",
                color = Color(0xFF2EE59D),
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }

        items(activeTasks, key = { "active_${it.id}" }) { task ->
          val isSelected = task.id in selectedIds
          ActiveDownloadingRow(
            task = task,
            selectionMode = selectionMode,
            isSelected = isSelected,
            onToggleSelect = {
              selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
            },
            onLongPress = {
              if (!selectionMode) {
                selectionMode = true
                selectedIds = setOf(task.id)
              }
            },
            onPauseOrResume = {
              if (task.status == DownloadManager.STATUS_PAUSED) {
                StreamDownloadManager.resumeDownload(context, task.id)
                onNotify("Resuming ${task.cleanDisplayTitle}")
              } else {
                StreamDownloadManager.pauseDownload(context, task.id)
                onNotify("Paused ${task.cleanDisplayTitle}")
              }
              if (previewTasks == null) {
                scope.launch { tasks = StreamDownloadManager.queryAllDownloadsAsync(context) }
              }
            },
            onRetry = {
              if (StreamDownloadManager.retryDownload(context, task.id)) {
                onNotify("Retrying ${task.cleanDisplayTitle}")
                if (previewTasks == null) {
                  scope.launch { tasks = StreamDownloadManager.queryAllDownloadsAsync(context) }
                }
              }
            },
            onDelete = {
              performDeleteTasks(listOf(task))
              onNotify("Removed ${task.title}")
            },
          )
        }
      }

      // ROOT HEADER: "Downloaded" + "X.XGB available" + PILL TABS + STORAGE CHIPS
      if (!isInsideNestedView) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Downloaded",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = availableStorageText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(OfflineLibraryTab.entries, key = { it.name }) { tab ->
                val selected = navState.selectedTab == tab
                val countBadge =
                  when (tab) {
                    OfflineLibraryTab.TV_SERIES ->
                      seriesHierarchy.size.takeIf { it > 0 }?.let { " $it" }.orEmpty()
                    OfflineLibraryTab.MOVIES ->
                      completedMovies.size.takeIf { it > 0 }?.let { " $it" }.orEmpty()
                    OfflineLibraryTab.PHONE_VIDEOS ->
                      phoneVideos.size.takeIf { it > 0 }?.let { " $it" }.orEmpty()
                    OfflineLibraryTab.ALL_FILES -> ""
                  }
                Surface(
                  onClick = {
                    navState.selectedTab = tab
                    selectionMode = false
                    selectedIds = emptySet()
                    selectedFolderKeys = emptySet()
                  },
                  color =
                    if (selected) Color.White
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                  shape = CircleShape,
                  modifier =
                    Modifier.minimumInteractiveComponentSize()
                      .testTag("download_filter_${tab.name}"),
                ) {
                  Text(
                    text = "${tab.label}$countBadge",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color =
                      if (selected) Color(0xFF0A0E17)
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                  )
                }
              }
            }

            // Compact Save Location & Wi-Fi Only Selector
            if (navState.selectedTab != OfflineLibraryTab.PHONE_VIDEOS) {
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                  selected = !allowMeteredDownloads,
                  onClick = {
                    val nextWifiOnly = allowMeteredDownloads
                    onSetAllowMeteredDownloads(!nextWifiOnly)
                    onNotify(
                      if (nextWifiOnly) "Wi-Fi Only enabled for new downloads"
                      else "Mobile data allowed for downloads"
                    )
                  },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Filled.Wifi,
                      contentDescription = null,
                      modifier = Modifier.size(14.dp),
                    )
                  },
                  label = { Text("Wi-Fi Only", style = MaterialTheme.typography.labelSmall) },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                  modifier = Modifier.testTag("downloads_wifi_only_chip"),
                )
                FilterChip(
                  selected = downloadMode == DownloadMode.SINGLE,
                  onClick = {
                    val next =
                      if (downloadMode == DownloadMode.SINGLE) DownloadMode.MULTI
                      else DownloadMode.SINGLE
                    onSetDownloadMode(next)
                    onNotify(
                      if (next == DownloadMode.SINGLE) "Single Queue: 1 download at a time"
                      else "Multi-DL: parallel downloads enabled"
                    )
                  },
                  label = {
                    Text(
                      if (downloadMode == DownloadMode.SINGLE) "Single Queue" else "Multi-DL",
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                      selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                  modifier = Modifier.testTag("downloads_mode_chip"),
                )
                DownloadStorageLocation.entries.forEach { loc ->
                  FilterChip(
                    selected = storageLocation == loc,
                    onClick = {
                      if (
                        StreamDownloadManager.requiresLegacyStoragePermission(loc) &&
                          !StreamDownloadManager.hasLegacyStoragePermission(context)
                      ) {
                        pendingStorageLoc = loc
                        storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                      } else {
                        onChangeStorageLocation(loc)
                        onNotify("New downloads will save to ${loc.pathHint}")
                      }
                    },
                    label = { Text(loc.label, style = MaterialTheme.typography.labelSmall) },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                      ),
                    modifier = Modifier.testTag("storage_loc_${loc.name}"),
                  )
                }
              }
            }
            batchExportStatus?.let { status ->
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("batch_export_progress_banner"),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                  androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                  )
                  Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }

      // MAIN BODY BY SELECTED TAB / NESTED ROUTE
      when {
        // 1. INSIDE SPECIFIC TV SERIES -> SEASONS -> EPISODE LIST
        openedSeries != null -> {
          val defaultSeason =
            OfflineSeriesHierarchy.findContinueWatchingEpisode(openedSeries, watchProgressMap)
              ?.seasonNumber
              ?: openedSeries.seasons.firstOrNull()?.seasonNumber
              ?: 1
          val activeSeasonNum = navState.seasonForSeries(openedSeries.key, defaultSeason)
          val activeSeasonGroup =
            openedSeries.seasons.firstOrNull { it.seasonNumber == activeSeasonNum }
              ?: openedSeries.seasons.firstOrNull()
          val continueEp =
            OfflineSeriesHierarchy.findContinueWatchingEpisode(openedSeries, watchProgressMap)

          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              if (continueEp != null) {
                val prog =
                  PlaybackProgressStore.findInMap(
                    records = watchProgressMap,
                    movieId = continueEp.task.movieId,
                    season = continueEp.seasonNumber,
                    episode = continueEp.episodeNumber,
                    localUri = continueEp.task.localUri.orEmpty(),
                    relativePath = continueEp.task.relativePath,
                    title = continueEp.task.title,
                  )
                Card(
                  colors =
                    CardDefaults.cardColors(
                      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                  shape = MaterialTheme.shapes.large,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text =
                          if (prog?.isInProgress == true) "Continue Watching"
                          else "Play Next Episode",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF2EE59D),
                      )
                      Text(
                        text = "${continueEp.episodeCode} • ${continueEp.episodeTitle}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Button(
                      onClick = {
                        navState.selectSeasonForSeries(openedSeries.key, continueEp.seasonNumber)
                        launchOfflineTaskPlayback(continueEp.task, openedSeries.key)
                      },
                      shape = RoundedCornerShape(10.dp),
                      modifier =
                        Modifier.minimumInteractiveComponentSize()
                          .testTag("series_continue_watching_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Resume")
                    }
                  }
                }
              }

              // Season selector row (persisted in OfflineLibraryNavState)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(openedSeries.seasons, key = { "season_${it.seasonNumber}" }) { season ->
                  val selected = season.seasonNumber == (activeSeasonGroup?.seasonNumber ?: activeSeasonNum)
                  FilterChip(
                    selected = selected,
                    onClick = {
                      navState.selectSeasonForSeries(openedSeries.key, season.seasonNumber)
                    },
                    label = {
                      Text(
                        "${season.label} (${season.episodes.size})",
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      )
                    },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                      ),
                    modifier = Modifier.testTag("offline_season_chip_${season.seasonNumber}"),
                  )
                }
              }
            }
          }

          val seasonEpisodes = activeSeasonGroup?.episodes.orEmpty()
          items(seasonEpisodes, key = { it.key }) { ep ->
            val task = ep.task
            val localUri = task.localUri.orEmpty()
            val wp =
              if (task.isCompleted && task.isVideo) {
                PlaybackProgressStore.findInMap(
                  records = watchProgressMap,
                  movieId = task.movieId,
                  season = ep.seasonNumber,
                  episode = ep.episodeNumber,
                  localUri = localUri,
                  relativePath = task.relativePath,
                  title = task.title,
                )
              } else null

            LaunchedEffect(localUri) {
              if (localUri.isNotBlank() && !resolvedDurationCache.containsKey(localUri)) {
                val (dur, _) =
                  LocalPhoneVideoRepository.resolveVideoDurationAndSize(context, localUri)
                if (dur > 0L) resolvedDurationCache[localUri] = dur
              }
            }

            val durText =
              resolvedDurationCache[localUri]?.let { LocalPhoneVideoRepository.formatDurationMs(it) }
                ?: wp?.durationMs?.takeIf { it > 0L }?.let { LocalPhoneVideoRepository.formatDurationMs(it) }
                ?: ""
            val metaText =
              listOfNotNull(
                ep.episodeCode,
                LocalPhoneVideoRepository.formatFileSize(task.bytesDownloaded)
                  .takeIf { task.bytesDownloaded > 0L },
                durText.takeIf { it.isNotBlank() },
                task.qualityLabel.takeIf { it.isNotBlank() },
              ).joinToString(" • ")

            val isSelected = task.id in selectedIds
            val isHighlighted =
              navState.selectedEpisodeUri != null && navState.selectedEpisodeUri == localUri

            OfflineEpisodeOrMovieRow(
              title = ep.episodeTitle,
              subtitleMeta = metaText,
              artworkUrl = task.displayArtworkUrl,
              localUri = localUri,
              isSubtitle = task.isSubtitle,
              hasSubBadge = ep.hasSubtitle,
              isCompletedVideo = task.isCompleted && task.isVideo,
              watchProgress = wp,
              isHighlighted = isHighlighted,
              selectionMode = selectionMode,
              isSelected = isSelected,
              itemTestTag = "offline_episode_${ep.seasonNumber}_${ep.episodeNumber}",
              playTestTag = "play_offline_${task.id}",
              checkboxTestTag = "download_checkbox_${task.id}",
              onToggleSelect = {
                selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
              },
              onLongPress = {
                if (!selectionMode) {
                  selectionMode = true
                  selectedIds = setOf(task.id)
                }
              },
              onPlay = { launchOfflineTaskPlayback(task, openedSeries.key) },
              onShare =
                if (task.isCompleted && task.isVideo && localUri.isNotBlank()) {
                  { startShareVideo(localUri, ep.episodeTitle, task.mimeType) }
                } else null,
              onExport =
                if (task.isCompleted && task.isVideo && localUri.isNotBlank()) {
                  { startExportVideo(localUri, ep.episodeTitle, task.mimeType) }
                } else null,
              onMarkWatched = {
                progressStore?.markAsWatched(
                  movieId = task.movieId,
                  title = task.title,
                  season = ep.seasonNumber,
                  episode = ep.episodeNumber,
                  localUri = localUri,
                )
                onNotify("Marked ${ep.episodeCode} watched")
              },
              onSaveToGallery = {
                if (localUri.isNotBlank()) {
                  if (
                    StreamDownloadManager.requiresLegacyStoragePermission(
                      DownloadStorageLocation.GALLERY_MOVIES
                    ) && !StreamDownloadManager.hasLegacyStoragePermission(context)
                  ) {
                    pendingGalleryTask = task
                    storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                  } else {
                    scope.launch {
                      StreamDownloadManager.saveVideoToGallery(
                        context = context,
                        localUri = localUri,
                        folderTitle = task.folderName,
                        displayTitle = task.title,
                      ).onSuccess {
                        onNotify("Saved ${task.title} to Gallery")
                      }.onFailure { err ->
                        onNotify(err.localizedMessage ?: "Could not save to Gallery")
                      }
                    }
                  }
                }
              },
              onDelete = {
                performDeleteTasks(listOf(task) + ep.subtitleTasks)
                onNotify("Removed ${ep.episodeCode}")
              },
            )
          }
        }

        // 2. TV SERIES ROOT LIST
        navState.selectedTab == OfflineLibraryTab.TV_SERIES -> {
          if (seriesHierarchy.isEmpty()) {
            item {
              EmptyOfflineSectionCard(
                title = "No TV Series Downloaded",
                subtitle = "Download any series or anime and episodes will be organized automatically into Series → Seasons → Episodes.",
                actionLabel = "Browse Series",
                onAction = onExploreMovies,
              )
            }
          } else {
            items(seriesHierarchy, key = { it.key }) { series ->
              val watchSummary = remember(series, watchProgressMap) {
                summarizeSeriesWatchProgress(series, watchProgressMap)
              }
              val folderSelected = series.key in selectedFolderKeys
              OfflineSeriesFolderRow(
                series = series,
                watchSummaryLabel = watchSummary?.label,
                watchProgressFraction = watchSummary?.progressFraction ?: 0f,
                isFinished = watchSummary?.isFinished == true,
                selectionMode = selectionMode,
                isSelected = folderSelected,
                onToggleSelect = {
                  selectedFolderKeys =
                    if (folderSelected) selectedFolderKeys - series.key
                    else selectedFolderKeys + series.key
                },
                onLongPress = {
                  if (!selectionMode) {
                    selectionMode = true
                    selectedFolderKeys = setOf(series.key)
                  }
                },
                onOpenSeries = {
                  val defaultSe =
                    OfflineSeriesHierarchy.findContinueWatchingEpisode(series, watchProgressMap)
                      ?.seasonNumber
                      ?: series.seasons.firstOrNull()?.seasonNumber
                      ?: 1
                  navState.openSeries(series.key, defaultSe)
                },
                onContinueSeries = {
                  val targetEp =
                    OfflineSeriesHierarchy.findContinueWatchingEpisode(series, watchProgressMap)
                      ?: series.allEpisodesOrdered.firstOrNull {
                        it.task.isCompleted && it.task.isVideo && !it.task.localUri.isNullOrBlank()
                      }
                  if (targetEp != null) {
                    navState.openSeries(series.key, targetEp.seasonNumber)
                    launchOfflineTaskPlayback(targetEp.task, series.key)
                  } else {
                    val defaultSe = series.seasons.firstOrNull()?.seasonNumber ?: 1
                    navState.openSeries(series.key, defaultSe)
                  }
                },
                onDeleteSeries = {
                  val allItems =
                    series.allEpisodesOrdered.flatMap { listOf(it.task) + it.subtitleTasks }
                  val removed = performDeleteTasks(allItems)
                  onNotify("Removed ${series.seriesTitle} ($removed file(s))")
                },
              )
            }
          }
        }

        // 3. MOVIES ROOT LIST
        navState.selectedTab == OfflineLibraryTab.MOVIES -> {
          if (completedMovies.isEmpty()) {
            item {
              EmptyOfflineSectionCard(
                title = "No Movies Downloaded Yet",
                subtitle = "Downloaded feature films appear here in a clean vertical list with watch progress and saved storage size.",
                actionLabel = "Browse Movies",
                onAction = onExploreMovies,
              )
            }
          } else {
            items(completedMovies, key = { "movie_${it.id}" }) { task ->
              val localUri = task.localUri.orEmpty()
              val wp =
                PlaybackProgressStore.findInMap(
                  records = watchProgressMap,
                  movieId = task.movieId,
                  season = 0,
                  episode = 0,
                  localUri = localUri,
                  relativePath = task.relativePath,
                  title = task.title,
                )
              val isSelected = task.id in selectedIds
              val qualityPrefix =
                task.qualityLabel.takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
              val sizeStr = LocalPhoneVideoRepository.formatFileSize(task.bytesDownloaded)
              val hasCc =
                tasks.any { sub ->
                  sub.isSubtitle && sub.isCompleted && sub.folderName == task.folderName
                }

              OfflineEpisodeOrMovieRow(
                title = "$qualityPrefix${task.cleanDisplayTitle}",
                subtitleMeta = sizeStr,
                artworkUrl = task.displayArtworkUrl,
                localUri = localUri,
                isSubtitle = false,
                hasSubBadge = hasCc,
                isCompletedVideo = true,
                watchProgress = wp,
                isHighlighted = navState.selectedEpisodeUri == localUri,
                selectionMode = selectionMode,
                isSelected = isSelected,
                itemTestTag = "download_item_${task.id}",
                playTestTag = "play_offline_${task.id}",
                checkboxTestTag = "download_checkbox_${task.id}",
                onToggleSelect = {
                  selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                },
                onLongPress = {
                  if (!selectionMode) {
                    selectionMode = true
                    selectedIds = setOf(task.id)
                  }
                },
                onPlay = { launchOfflineTaskPlayback(task, null) },
                onShare = { startShareVideo(localUri, task.cleanDisplayTitle, task.mimeType) },
                onExport = { startExportVideo(localUri, task.cleanDisplayTitle, task.mimeType) },
                onMarkWatched = {
                  progressStore?.markAsWatched(
                    movieId = task.movieId,
                    title = task.title,
                    season = 0,
                    episode = 0,
                    localUri = localUri,
                  )
                  onNotify("Marked ${task.cleanDisplayTitle} watched")
                },
                onSaveToGallery = {
                  if (localUri.isNotBlank()) {
                    scope.launch {
                      StreamDownloadManager.saveVideoToGallery(
                        context = context,
                        localUri = localUri,
                        folderTitle = task.folderName,
                        displayTitle = task.title,
                      ).onSuccess {
                        onNotify("Saved ${task.title} to Gallery")
                      }.onFailure { err ->
                        onNotify(err.localizedMessage ?: "Could not save to Gallery")
                      }
                    }
                  }
                },
                onDelete = {
                  performDeleteTasks(listOf(task))
                  onNotify("Removed ${task.title}")
                },
              )
            }
          }
        }

        // 4. PHONE VIDEOS TAB (MediaStore Internal/External + Storage Access Framework Folders)
        navState.selectedTab == OfflineLibraryTab.PHONE_VIDEOS -> {
          // Permission & SAF Add Folder Controls
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              if (!hasVideoPermission) {
                Card(
                  colors =
                    CardDefaults.cardColors(
                      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                  shape = MaterialTheme.shapes.large,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = "Access Phone & SD Card Videos",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "Grant video permission to discover local videos across internal & external storage, or pick a specific folder.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Button(
                        onClick = {
                          videoPermissionLauncher.launch(
                            LocalPhoneVideoRepository.requiredVideoPermission()
                          )
                        },
                        modifier =
                          Modifier.minimumInteractiveComponentSize()
                            .testTag("phone_videos_grant_permission_button"),
                      ) {
                        Text("Grant Video Access")
                      }
                      OutlinedButton(
                        onClick = { safFolderLauncher.launch(null) },
                        modifier =
                          Modifier.minimumInteractiveComponentSize()
                            .testTag("phone_videos_add_folder_button"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.CreateNewFolder,
                          contentDescription = null,
                          modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Folder")
                      }
                    }
                  }
                }
              } else {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text =
                      if (isScanningPhone) "Scanning storage..."
                      else "${phoneVideos.size} device video(s) • ${phoneFolders.size} folder(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  OutlinedButton(
                    onClick = { safFolderLauncher.launch(null) },
                    modifier =
                      Modifier.minimumInteractiveComponentSize()
                        .testTag("phone_videos_add_folder_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.CreateNewFolder,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Folder (SAF)")
                  }
                }
              }

              // Search & Sort Controls (preserved across player visits!)
              OutlinedTextField(
                value = navState.phoneSearchQuery,
                onValueChange = { navState.phoneSearchQuery = it },
                placeholder = { Text("Search phone videos...") },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search phone videos",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                trailingIcon = {
                  if (navState.phoneSearchQuery.isNotEmpty()) {
                    IconButton(
                      onClick = { navState.phoneSearchQuery = "" },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                  }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                  ),
                modifier = Modifier.fillMaxWidth().testTag("phone_videos_search_input"),
              )

              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PhoneVideoSortMode.entries, key = { it.name }) { mode ->
                  FilterChip(
                    selected = navState.phoneSortMode == mode,
                    onClick = { navState.phoneSortMode = mode },
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.Filled.Sort,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                      )
                    },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("phone_sort_${mode.name}"),
                  )
                }
              }
            }
          }

          // SAF BREADCRUMBS & SUBFOLDERS
          if (activeSafCrumb != null) {
            item {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(navState.safBreadcrumbs.indices.toList(), key = { "bc_$it" }) { idx ->
                  val crumb = navState.safBreadcrumbs[idx]
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                      selected = idx == navState.safBreadcrumbs.lastIndex,
                      onClick = {
                        navState.safBreadcrumbs = navState.safBreadcrumbs.take(idx + 1)
                      },
                      label = { Text(crumb.label) },
                    )
                    if (idx < navState.safBreadcrumbs.lastIndex) {
                      Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }

            val subfolders = safListing?.subfolders.orEmpty()
            items(subfolders, key = { "saf_sub_${it.documentId}" }) { sub ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f))
                    .clickable {
                      navState.safBreadcrumbs =
                        navState.safBreadcrumbs +
                          SafBreadcrumb(
                            treeUri = sub.treeUri,
                            documentId = sub.documentId,
                            label = sub.name,
                          )
                    }
                    .padding(12.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.FolderOpen,
                  contentDescription = null,
                  tint = Color(0xFF2EE59D),
                )
                Text(
                  text = sub.name,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f),
                )
                Icon(
                  imageVector = Icons.Filled.ChevronRight,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            items(displayedSafVideos, key = { "saf_vid_${it.id}" }) { vid ->
              val wp =
                PlaybackProgressStore.findInMap(
                  records = watchProgressMap,
                  localUri = vid.contentUri,
                  title = vid.title,
                )
              PhoneVideoRow(
                video = vid,
                watchProgress = wp,
                onPlay = {
                  val resume = if (wp != null && !wp.isFinished) wp.positionMs else 0L
                  navState.saveScroll(
                    key = navState.currentScrollKey(),
                    index = listState.firstVisibleItemIndex,
                    offset = listState.firstVisibleItemScrollOffset,
                  )
                  onPlayPhoneVideo?.invoke(vid, resume, displayedSafVideos)
                    ?: onPlayLocalFile(vid.contentUri, vid.title)
                },
                onShare = { startShareVideo(vid.contentUri, vid.title, vid.mimeType) },
                onExport = { startExportVideo(vid.contentUri, vid.title, vid.mimeType) },
              )
            }
          } else if (navState.activePhoneFolderId != null) {
            // INSIDE MEDIASTORE FOLDER
            items(activePhoneFolderVideos, key = { "folder_vid_${it.id}" }) { vid ->
              val wp =
                PlaybackProgressStore.findInMap(
                  records = watchProgressMap,
                  localUri = vid.contentUri,
                  title = vid.title,
                )
              PhoneVideoRow(
                video = vid,
                watchProgress = wp,
                onPlay = {
                  val resume = if (wp != null && !wp.isFinished) wp.positionMs else 0L
                  navState.saveScroll(
                    key = navState.currentScrollKey(),
                    index = listState.firstVisibleItemIndex,
                    offset = listState.firstVisibleItemScrollOffset,
                  )
                  onPlayPhoneVideo?.invoke(vid, resume, activePhoneFolderVideos)
                    ?: onPlayLocalFile(vid.contentUri, vid.title)
                },
                onShare = { startShareVideo(vid.contentUri, vid.title, vid.mimeType) },
                onExport = { startExportVideo(vid.contentUri, vid.title, vid.mimeType) },
              )
            }
          } else {
            // PHONE VIDEOS ROOT: SAF Authorized Folders + Device Folders + Filtered Videos
            if (safRoots.isNotEmpty()) {
              item {
                Text(
                  text = "Authorized Folders (SAF)",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              items(safRoots, key = { "saf_root_${it.treeUri}" }) { root ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(10.dp))
                      .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f))
                      .clickable { navState.safBreadcrumbs = listOf(root) }
                      .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = Color(0xFF2EE59D),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = root.label,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "User-selected SAF folder • Tap to browse",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(
                    onClick = {
                      LocalPhoneVideoRepository.removeSafTreeUri(context, root.treeUri)
                      safRoots = LocalPhoneVideoRepository.getPersistedSafTrees(context)
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.DeleteOutline,
                      contentDescription = "Remove SAF folder",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }

            if (phoneFolders.isNotEmpty() && navState.phoneSearchQuery.isBlank()) {
              item {
                Text(
                  text = "Device Storage Folders",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                )
              }
              items(phoneFolders, key = { "p_folder_${it.folderId}" }) { folder ->
                PhoneVideoFolderRow(
                  folder = folder,
                  onClick = {
                    navState.activePhoneFolderId = folder.folderId
                    navState.activePhoneFolderName = folder.folderName
                  },
                  modifier = Modifier.testTag("phone_folder_${folder.folderId}"),
                )
              }
            }

            if (activePhoneFolderVideos.isNotEmpty()) {
              item {
                Text(
                  text =
                    if (navState.phoneSearchQuery.isNotBlank()) {
                      "Matching Videos (${activePhoneFolderVideos.size})"
                    } else {
                      "Recent Phone Videos (${activePhoneFolderVideos.size})"
                    },
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                )
              }
              items(activePhoneFolderVideos, key = { "root_vid_${it.id}" }) { vid ->
                val wp =
                  PlaybackProgressStore.findInMap(
                    records = watchProgressMap,
                    localUri = vid.contentUri,
                    title = vid.title,
                  )
                PhoneVideoRow(
                  video = vid,
                  watchProgress = wp,
                  onPlay = {
                    val resume = if (wp != null && !wp.isFinished) wp.positionMs else 0L
                    navState.saveScroll(
                      key = navState.currentScrollKey(),
                      index = listState.firstVisibleItemIndex,
                      offset = listState.firstVisibleItemScrollOffset,
                    )
                    onPlayPhoneVideo?.invoke(vid, resume, activePhoneFolderVideos)
                      ?: onPlayLocalFile(vid.contentUri, vid.title)
                  },
                  onShare = { startShareVideo(vid.contentUri, vid.title, vid.mimeType) },
                  onExport = { startExportVideo(vid.contentUri, vid.title, vid.mimeType) },
                )
              }
            }
          }
        }

        // 5. ALL FILES FLAT TAB
        else -> {
          if (filteredAllTasks.isEmpty()) {
            item {
              EmptyOfflineSectionCard(
                title = "No Downloaded Files",
                subtitle = "Download movies or series to watch offline anytime.",
                actionLabel = "Browse Catalog",
                onAction = onExploreMovies,
              )
            }
          } else {
            items(filteredAllTasks, key = { "all_${it.id}" }) { task ->
              val localUri = task.localUri.orEmpty()
              val wp =
                if (task.isCompleted && task.isVideo) {
                  PlaybackProgressStore.findInMap(
                    records = watchProgressMap,
                    movieId = task.movieId,
                    season = task.seasonNumber,
                    episode = task.episodeNumber,
                    localUri = localUri,
                    relativePath = task.relativePath,
                    title = task.title,
                  )
                } else null
              val isSelected = task.id in selectedIds
              val metaText =
                listOfNotNull(
                  task.episodeCode,
                  LocalPhoneVideoRepository.formatFileSize(task.bytesDownloaded)
                    .takeIf { task.bytesDownloaded > 0L },
                  task.qualityLabel.takeIf { it.isNotBlank() },
                ).joinToString(" • ")

              OfflineEpisodeOrMovieRow(
                title = task.cleanDisplayTitle,
                subtitleMeta = metaText,
                artworkUrl = task.displayArtworkUrl,
                localUri = localUri,
                isSubtitle = task.isSubtitle,
                hasSubBadge = false,
                isCompletedVideo = task.isCompleted && task.isVideo,
                watchProgress = wp,
                isHighlighted = navState.selectedEpisodeUri == localUri && localUri.isNotBlank(),
                selectionMode = selectionMode,
                isSelected = isSelected,
                itemTestTag = "download_item_${task.id}",
                playTestTag = "play_offline_${task.id}",
                checkboxTestTag = "download_checkbox_${task.id}",
                onToggleSelect = {
                  selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                },
                onLongPress = {
                  if (!selectionMode) {
                    selectionMode = true
                    selectedIds = setOf(task.id)
                  }
                },
                onPlay = {
                  val sKey =
                    if (task.isSeriesFolder || (task.seasonNumber > 0 && task.episodeNumber > 0)) {
                      "series_${task.folderName}"
                    } else null
                  launchOfflineTaskPlayback(task, sKey)
                },
                onShare =
                  if (task.isCompleted && task.isVideo && localUri.isNotBlank()) {
                    { startShareVideo(localUri, task.cleanDisplayTitle, task.mimeType) }
                  } else null,
                onExport =
                  if (task.isCompleted && task.isVideo && localUri.isNotBlank()) {
                    { startExportVideo(localUri, task.cleanDisplayTitle, task.mimeType) }
                  } else null,
                onDelete = {
                  performDeleteTasks(listOf(task))
                  onNotify("Removed ${task.title}")
                },
              )
            }
          }
        }
      }

      // "For You" compact poster strip matching reference screenshot 3
      if (!isInsideNestedView && forYouMovies.isNotEmpty()) {
        item {
          Column(
            modifier = Modifier.padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "For You",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onBackground,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(forYouMovies.take(12), key = { "dl_foryou_${it.id}" }) { movie ->
                Column(
                  modifier =
                    Modifier.width(106.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .clickable { onOpenForYouMovie(movie) },
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  MoviePosterImage(
                    imageUrl = movie.posterUrl,
                    contentDescription = movie.title,
                    modifier =
                      Modifier.fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(8.dp)),
                  )
                  Text(
                    text = movie.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    }

    // STICKY MULTI-SELECT DELETE ACTION BAR
    val isSeriesListSelected =
      navState.selectedTab == OfflineLibraryTab.TV_SERIES && openedSeries == null
    if (selectionMode) {
      val selectedCount =
        if (isSeriesListSelected) selectedFolderKeys.size else selectedIds.size
      val allSelected =
        if (isSeriesListSelected) {
          seriesHierarchy.isNotEmpty() && selectedFolderKeys.size == seriesHierarchy.size
        } else {
          selectedIds.isNotEmpty()
        }
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("downloads_selection_bar"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                if (isSeriesListSelected) "$selectedCount series selected"
                else "$selectedCount file(s) selected",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            TextButton(
              onClick = {
                if (isSeriesListSelected) {
                  selectedFolderKeys =
                    if (allSelected) emptySet() else seriesHierarchy.map { it.key }.toSet()
                } else {
                  val targetTasks =
                    when {
                      openedSeries != null ->
                        openedSeries.seasons
                          .firstOrNull {
                            it.seasonNumber == navState.seasonForSeries(openedSeries.key, 1)
                          }
                          ?.episodes
                          ?.map { it.task }
                          .orEmpty()
                      navState.selectedTab == OfflineLibraryTab.MOVIES -> completedMovies
                      else -> filteredAllTasks
                    }
                  selectedIds = if (allSelected) emptySet() else targetTasks.map { it.id }.toSet()
                }
              },
              modifier =
                Modifier.minimumInteractiveComponentSize().testTag("downloads_select_all_button"),
            ) {
              Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(if (allSelected) "Clear" else "Select All")
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val exportableItems =
              if (isSeriesListSelected) {
                seriesHierarchy
                  .filter { it.key in selectedFolderKeys }
                  .flatMap { s ->
                    s.allEpisodesOrdered
                      .map { it.task }
                      .filter { it.isCompleted && it.isVideo && !it.localUri.isNullOrBlank() }
                  }
              } else {
                tasks.filter {
                  it.id in selectedIds && it.isCompleted && it.isVideo && !it.localUri.isNullOrBlank()
                }
              }
            FilledTonalButton(
              enabled = exportableItems.isNotEmpty() && batchExportStatus == null,
              onClick = {
                pendingBatchExportItems =
                  exportableItems.map { task ->
                    MediaExportHelper.BatchExportItem(
                      sourceUriString = task.localUri.orEmpty(),
                      title = task.cleanDisplayTitle + (task.episodeCode?.let { " $it" }.orEmpty()),
                      mimeType = task.mimeType,
                    )
                  }
                batchExportFolderLauncher.launch(null)
              },
              modifier =
                Modifier.weight(1f)
                  .minimumInteractiveComponentSize()
                  .testTag("downloads_export_selected_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.UploadFile,
                contentDescription = "Batch export selected videos",
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Export (${exportableItems.size})")
            }
            FilledTonalButton(
              enabled = selectedCount > 0,
              onClick = {
                val toDelete =
                  if (isSeriesListSelected) {
                    seriesHierarchy
                      .filter { it.key in selectedFolderKeys }
                      .flatMap { s -> s.allEpisodesOrdered.flatMap { listOf(it.task) + it.subtitleTasks } }
                  } else {
                    tasks.filter { it.id in selectedIds }
                  }
                val removed = performDeleteTasks(toDelete)
                selectedIds = emptySet()
                selectedFolderKeys = emptySet()
                selectionMode = false
                onNotify("Deleted $removed download(s)")
              },
              colors =
                ButtonDefaults.filledTonalButtonColors(
                  containerColor = MaterialTheme.colorScheme.errorContainer,
                  contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
              modifier =
                Modifier.weight(1f)
                  .minimumInteractiveComponentSize()
                  .testTag("downloads_delete_selected_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteSweep,
                contentDescription = "Delete selected downloads",
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Delete ($selectedCount)")
            }
          }
        }
      }
    }
  }
}

private data class SeriesWatchSummary(
  val label: String,
  val progressFraction: Float,
  val isFinished: Boolean,
)

private fun summarizeSeriesWatchProgress(
  series: OfflineSeriesSummary,
  records: Map<String, DownloadWatchProgress>,
): SeriesWatchSummary? {
  val completedVideos =
    series.allEpisodesOrdered.map { it.task }.filter { it.isVideo && it.isCompleted }
  if (completedVideos.isEmpty()) return null

  val paired =
    completedVideos.map { v ->
      v to
        PlaybackProgressStore.findInMap(
          records = records,
          movieId = v.movieId,
          season = v.seasonNumber,
          episode = v.episodeNumber,
          localUri = v.localUri.orEmpty(),
          relativePath = v.relativePath,
          title = v.title,
        )
    }
  val finishedCount = paired.count { it.second?.isFinished == true }
  if (finishedCount == completedVideos.size) {
    return SeriesWatchSummary(
      label = if (completedVideos.size == 1) "Finished" else "Finished • All $finishedCount watched",
      progressFraction = 1f,
      isFinished = true,
    )
  }

  val mostRecentActive =
    paired.filter { it.second?.isInProgress == true }.maxByOrNull { it.second?.updatedAt ?: 0L }
  val activeVideo = mostRecentActive?.first
  val activeProg = mostRecentActive?.second
  if (activeVideo != null && activeProg != null) {
    val pct = activeProg.percentWatched
    val prefix = if (finishedCount > 0) "$finishedCount/${completedVideos.size} finished • " else ""
    val epPart = activeVideo.episodeCode?.let { "$it • " } ?: ""
    val pctPart = if (pct > 0) "$pct% watched" else "In progress"
    return SeriesWatchSummary(
      label = "${prefix}Continue Watching • $epPart$pctPart",
      progressFraction = activeProg.fraction.coerceIn(0.02f, 1f),
      isFinished = false,
    )
  }

  if (finishedCount > 0) {
    return SeriesWatchSummary(
      label = "$finishedCount/${completedVideos.size} finished",
      progressFraction = finishedCount.toFloat() / completedVideos.size.toFloat(),
      isFinished = false,
    )
  }

  return SeriesWatchSummary(
    label = "Ready to watch",
    progressFraction = 0f,
    isFinished = false,
  )
}

@Composable
private fun EmptyOfflineSectionCard(
  title: String,
  subtitle: String,
  actionLabel: String,
  onAction: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = CircleShape,
        modifier = Modifier.size(56.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(26.dp),
          )
        }
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = onAction,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("downloads_explore_button"),
      ) {
        Text(actionLabel)
      }
    }
  }
}
