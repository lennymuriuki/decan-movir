package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toRect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.download.DownloadTaskInfo
import com.example.data.download.OfflineSeriesHierarchy
import com.example.data.download.OfflineSeriesSummary
import com.example.data.download.StreamDownloadManager
import com.example.data.local.LocalPhoneVideoRepository
import com.example.data.local.PhoneVideoItem
import com.example.data.model.Movie
import com.example.data.model.SavedMovieEntry
import com.example.data.remote.MovieCatalogRepository
import com.example.data.remote.moviebox.MovieBoxDub
import com.example.data.remote.moviebox.MovieBoxSeason
import com.example.data.remote.moviebox.MovieBoxStream
import com.example.data.remote.moviebox.MovieBoxSubtitle
import com.example.data.remote.moviebox.SrtParser
import com.example.data.remote.moviebox.SubtitleCue
import com.example.data.settings.AppSettings
import com.example.data.settings.PlaybackProgressStore
import com.example.ui.components.BatchDownloadSheet
import com.example.ui.components.EpisodeNumberGrid
import com.example.ui.components.MoviePosterImage
import com.example.ui.components.PlayerControlsOverlay
import com.example.ui.components.PlayerGestureLayer
import com.example.ui.components.PlayerHudGestureType
import com.example.ui.components.PlayerOverlayState
import com.example.ui.components.PlayerRecommendationPosterCard
import com.example.ui.components.PlayerSettingsSheet
import com.example.ui.components.PlayerSubtitlesSheet
import com.example.ui.pip.PipSupport
import com.example.ui.pip.PlayerPipController
import com.example.ui.pip.rememberIsInPictureInPictureMode
import com.example.ui.player.AudioBoostController
import com.example.ui.player.PlayerFactoryHelper
import com.example.util.NetworkStatus
import com.example.util.UrlValidator
import com.example.util.rememberNetworkStatus
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class PlayerQueueEntry(
  val movieId: String,
  val season: Int = 0,
  val episode: Int = 0,
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPlayerScreen(
  movieId: String,
  initialSeason: Int = 0,
  initialEpisode: Int = 0,
  initialPositionMs: Long = 0L,
  localPlayUri: String? = null,
  localTitle: String? = null,
  offlineSeriesKey: String = "",
  phoneFolderId: String = "",
  safTreeUri: String = "",
  safDocId: String = "",
  savedEntry: SavedMovieEntry?,
  savedLibraryMap: Map<String, SavedMovieEntry> = emptyMap(),
  catalogRepository: MovieCatalogRepository,
  appSettings: AppSettings,
  progressStore: PlaybackProgressStore? = null,
  onBack: () -> Unit,
  onSwitchMovie: (String) -> Unit,
  onToggleWatchlist: (Movie) -> Unit,
  onNotify: (String) -> Unit,
  onSetSubtitleOffsetMs: (Long) -> Unit = {},
  onSetSubtitleFontScale: (Float) -> Unit = {},
  onSetSubtitleTextColorArgb: (Long) -> Unit = {},
  onSetSubtitleBgOpacity: (Float) -> Unit = {},
) {
  val context = LocalContext.current
  val view = LocalView.current
  val activity = context as? Activity
  val scope = rememberCoroutineScope()
  val audioManager =
    remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
  val maxSystemVol =
    remember(audioManager) {
      audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }

  var activeMovieId by remember(movieId) { mutableStateOf(movieId) }
  var activeLocalPlayUri by remember(localPlayUri) {
    mutableStateOf(localPlayUri?.takeIf { it.isNotBlank() })
  }
  var activeLocalTitle by remember(localTitle) {
    mutableStateOf(localTitle?.takeIf { it.isNotBlank() })
  }
  var movieHistoryStack by remember(movieId) { mutableStateOf<List<PlayerQueueEntry>>(emptyList()) }
  var movie by remember(activeMovieId) {
    val initialMatch =
      catalogRepository.getCachedMovie(activeMovieId)
        ?: if (activeMovieId == movieId) {
          savedEntry?.toMovie()
        } else {
          (savedLibraryMap[activeMovieId] ?: savedLibraryMap[Movie.sanitizeId(activeMovieId)])
            ?.toMovie()
        }
    mutableStateOf(initialMatch)
  }
  var dubs by remember(activeMovieId) { mutableStateOf<List<MovieBoxDub>>(emptyList()) }
  var seasons by remember(activeMovieId) { mutableStateOf<List<MovieBoxSeason>>(emptyList()) }
  var selectedSeason by remember(movieId) { mutableIntStateOf(initialSeason) }
  var selectedEpisode by remember(movieId) { mutableIntStateOf(initialEpisode) }
  var streams by remember(activeMovieId) { mutableStateOf<List<MovieBoxStream>>(emptyList()) }
  var subtitles by remember(activeMovieId) { mutableStateOf<List<MovieBoxSubtitle>>(emptyList()) }
  var recommendations by remember(activeMovieId) { mutableStateOf<List<Movie>>(emptyList()) }
  var fallbackQueue by remember(activeMovieId) {
    mutableStateOf(
      catalogRepository.getPlayQueueCandidates(
        excludeMovieId = activeMovieId,
        genreHint = movie?.genre,
        limit = 15,
      )
    )
  }

  var activeStream by remember { mutableStateOf<MovieBoxStream?>(null) }
  var failedStreamUrls by remember(activeMovieId, selectedSeason, selectedEpisode) {
    mutableStateOf<Set<String>>(emptySet())
  }
  var didForceRefreshStreams by remember(activeMovieId, selectedSeason, selectedEpisode) {
    mutableStateOf(false)
  }
  var activeSubtitle by remember { mutableStateOf<MovieBoxSubtitle?>(null) }
  var subtitleCues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
  var offlineSubTracks by remember(activeLocalPlayUri) {
    mutableStateOf<Map<String, List<SubtitleCue>>>(emptyMap())
  }
  var offlineTaskMeta by remember(activeLocalPlayUri) { mutableStateOf<DownloadTaskInfo?>(null) }
  var offlineSeriesMeta by remember(offlineSeriesKey, localPlayUri) {
    mutableStateOf<OfflineSeriesSummary?>(null)
  }
  var phoneFolderPlaylist by remember(phoneFolderId, safTreeUri, safDocId, localPlayUri) {
    mutableStateOf<List<PhoneVideoItem>>(emptyList())
  }
  var isLoadingMedia by remember { mutableStateOf(localPlayUri.isNullOrBlank()) }

  val isInPipMode = rememberIsInPictureInPictureMode()
  val latestIsInPip by androidx.compose.runtime.rememberUpdatedState(isInPipMode)
  val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  val pipSupported = remember(context) { PipSupport.isPipSupported(context) }
  var videoSurfaceRect by remember { mutableStateOf<Rect?>(null) }

  var isFullscreen by remember { mutableStateOf(false) }
  var isLocked by remember { mutableStateOf(false) }
  var controlsVisible by remember { mutableStateOf(true) }
  var interactionBump by remember { mutableIntStateOf(0) }
  var zoomFill by remember { mutableStateOf(false) }
  var playbackSpeed by remember { mutableFloatStateOf(appSettings.defaultPlaybackSpeed) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showSubtitleSheet by remember { mutableStateOf(false) }
  val localSubtitlePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      scope.launch {
        runCatching {
          val rawText =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
              context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.orEmpty()
          val cues = SrtParser.parse(rawText)
          require(cues.isNotEmpty()) { "No valid SRT/VTT subtitle cues found in file." }
          val displayName =
            runCatching {
              context.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
              )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()?.substringBeforeLast('.')?.take(28)?.ifBlank { "Local Sub" } ?: "Local Sub"
          val uriStr = uri.toString()
          val ext = uriStr.substringAfterLast('.', "srt").lowercase().takeIf { it == "vtt" || it == "srt" } ?: "srt"
          val subItem =
            MovieBoxSubtitle(
              id = "local_picked_${System.nanoTime()}",
              language = "$displayName (Local)",
              code = ext,
              url = uriStr,
            )
          offlineSubTracks = offlineSubTracks + (uriStr to cues)
          subtitles = listOf(subItem) + subtitles.filterNot { it.url == uriStr }
          activeSubtitle = subItem
          subtitleCues = cues
          showSubtitleSheet = false
          onNotify("Loaded $displayName (${cues.size} lines)")
        }.onFailure { err ->
          onNotify(err.localizedMessage ?: "Could not load subtitle file")
        }
      }
    }
  var showBatchDownloadSheet by remember { mutableStateOf(false) }
  var showCustomUrlDialog by remember { mutableStateOf(false) }
  var customUrlInput by remember { mutableStateOf("") }
  var audioBoostMb by remember { mutableIntStateOf(0) }
  var resumePromptMs by remember(activeMovieId, activeLocalPlayUri) { mutableStateOf<Long?>(null) }
  val networkStatus = rememberNetworkStatus()
  val audioBoostController = remember { AudioBoostController() }

  // Volume & brightness state
  var volume by remember {
    val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxSystemVol
    mutableFloatStateOf((cur.toFloat() / maxSystemVol.toFloat()).coerceIn(0f, 1f))
  }
  var lastNonZeroVolume by remember { mutableFloatStateOf(if (volume > 0.05f) volume else 0.7f) }
  var isMuted by remember { mutableStateOf(volume <= 0.01f) }
  var brightness by remember {
    val attr = activity?.window?.attributes?.screenBrightness ?: -1f
    mutableFloatStateOf(if (attr >= 0f) attr.coerceIn(0.05f, 1f) else 0.55f)
  }
  var gestureHudType by remember { mutableStateOf<PlayerHudGestureType?>(null) }
  var gestureHudFraction by remember { mutableFloatStateOf(0f) }
  var gestureSeekLabel by remember { mutableStateOf<String?>(null) }

  // Media3 ExoPlayer runtime state
  var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
  var isPlaying by remember { mutableStateOf(false) }
  var isBuffering by remember { mutableStateOf(true) }
  var bufferedFraction by remember { mutableFloatStateOf(0f) }
  var playerError by remember { mutableStateOf<String?>(null) }
  var currentPositionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var pendingSeekMs by remember(movieId, localPlayUri) {
    val savedResume =
      if (initialPositionMs > 0L) initialPositionMs
      else if (!localPlayUri.isNullOrBlank()) {
        progressStore?.findDownloadWatchProgress(
          movieId = movieId,
          season = initialSeason,
          episode = initialEpisode,
          localUri = localPlayUri,
          title = localTitle.orEmpty(),
        )?.takeIf { !it.isFinished }?.positionMs ?: 0L
      } else {
        progressStore?.getProgress(movieId)?.positionMs ?: 0L
      }
    mutableLongStateOf(savedResume)
  }
  val localVideoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      }
      val displayName =
        runCatching {
          context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
          )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()?.substringBeforeLast('.')?.ifBlank { "Local Video" } ?: "Local Video"
      activeLocalTitle = displayName
      activeLocalPlayUri = uri.toString()
      playerError = null
      pendingSeekMs = 0L
      resumePromptMs = null
      onNotify("Playing local file: $displayName")
    }
  var videoWidth by remember { mutableIntStateOf(16) }
  var videoHeight by remember { mutableIntStateOf(9) }
  var seekFeedbackText by remember { mutableStateOf<String?>(null) }
  var upNextDismissed by remember(selectedSeason, selectedEpisode, activeMovieId, activeLocalPlayUri) {
    mutableStateOf(false)
  }

  fun persistWatchProgress(posMs: Long, durMs: Long) {
    val currentM = movie
    val task = offlineTaskMeta
    val resolvedMovieId =
      currentM?.id?.takeIf { it.isNotBlank() }
        ?: task?.movieId?.takeIf { it.isNotBlank() }
        ?: activeMovieId
    val resolvedTitle =
      activeLocalTitle?.takeIf { it.isNotBlank() }
        ?: task?.cleanDisplayTitle?.takeIf { it.isNotBlank() }
        ?: currentM?.title
        ?: "Decan Theater"
    val resolvedPoster =
      currentM?.posterUrl?.takeIf { it.isNotBlank() }
        ?: task?.displayArtworkUrl.orEmpty()
    val resolvedMediaType =
      currentM?.mediaType?.takeIf { it.isNotBlank() }
        ?: task?.mediaType?.takeIf { it.isNotBlank() }
        ?: "Movie"
    val resolvedSeason = if (selectedSeason > 0) selectedSeason else (task?.seasonNumber ?: 0)
    val resolvedEpisode = if (selectedEpisode > 0) selectedEpisode else (task?.episodeNumber ?: 0)

    progressStore?.saveProgress(
      movieId = resolvedMovieId,
      title = resolvedTitle,
      posterUrl = resolvedPoster,
      mediaType = resolvedMediaType,
      season = resolvedSeason,
      episode = resolvedEpisode,
      positionMs = posMs,
      durationMs = durMs,
      localUri = activeLocalPlayUri.orEmpty(),
    )
  }

  fun applyVolume(nextVolume: Float, syncSystemStream: Boolean) {
    val clamped = nextVolume.coerceIn(0f, 1f)
    volume = clamped
    isMuted = clamped <= 0.01f
    if (clamped > 0.05f) lastNonZeroVolume = clamped
    runCatching {
      if (syncSystemStream) {
        audioManager?.setStreamVolume(
          AudioManager.STREAM_MUSIC,
          (clamped * maxSystemVol).roundToInt(),
          0,
        )
      }
      val outVol = if (isMuted) 0f else clamped
      exoPlayer?.volume = outVol
    }
  }

  fun toggleMute() {
    if (isMuted) {
      val target = lastNonZeroVolume.coerceAtLeast(0.35f)
      applyVolume(target, syncSystemStream = true)
    } else {
      if (volume > 0.05f) lastNonZeroVolume = volume
      isMuted = true
      exoPlayer?.volume = 0f
    }
  }

  fun applyBrightness(nextBrightness: Float) {
    val clamped = nextBrightness.coerceIn(0.05f, 1f)
    brightness = clamped
    activity?.window?.let { win ->
      val params = win.attributes
      params.screenBrightness = clamped
      win.attributes = params
    }
  }

  // Fullscreen orientation & immersive bars
  LaunchedEffect(isFullscreen, isInPipMode) {
    if (activity != null) {
      activity.requestedOrientation =
        if (isFullscreen && !isInPipMode) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      val window = activity.window
      if (window != null) {
        val controller = WindowCompat.getInsetsController(window, view)
        if (isFullscreen && !isInPipMode) {
          controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
          controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
          controller.show(WindowInsetsCompat.Type.systemBars())
        }
      }
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer =
      androidx.lifecycle.LifecycleEventObserver { _, event ->
        if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE ||
          event == androidx.lifecycle.Lifecycle.Event.ON_STOP
        ) {
          if (!latestIsInPip) {
            runCatching { exoPlayer?.pause() }
          }
          if (currentPositionMs > 2_000L) {
            persistWatchProgress(currentPositionMs, durationMs)
          }
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      if (currentPositionMs > 2_000L || (durationMs > 0L && currentPositionMs >= durationMs)) {
        persistWatchProgress(currentPositionMs, durationMs)
      }
      if (activity != null) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity.window?.let { window ->
          val lp = window.attributes
          lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
          window.attributes = lp
          WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
        }
      }
      runCatching {
        audioBoostController.release()
        exoPlayer?.stop()
        exoPlayer?.release()
      }
      exoPlayer = null
    }
  }

  BackHandler(enabled = isFullscreen) { isFullscreen = false }

  suspend fun loadSubtitlesForEpisode(subList: List<MovieBoxSubtitle>) {
    subtitles = subList
    if (appSettings.autoLoadSubtitles && subList.isNotEmpty()) {
      val preferred =
        subList.firstOrNull { it.language.contains("English", ignoreCase = true) } ?: subList.first()
      activeSubtitle = preferred
      subtitleCues = catalogRepository.fetchSubtitleCues(preferred.url)
    } else {
      activeSubtitle = null
      subtitleCues = emptyList()
    }
  }

  suspend fun resolveEpisodeOrMovieStreams(
    sid: String,
    se: Int,
    ep: Int,
    detailPath: String?,
    forceRefresh: Boolean = false,
  ) {
    if (sid.isBlank()) return
    isLoadingMedia = true
    playerError = null
    if (forceRefresh) {
      failedStreamUrls = emptySet()
    }
    val streamsDef = scope.async {
      catalogRepository.getStreams(
        sid,
        se,
        ep,
        detailPath,
        forceRefresh = forceRefresh,
        titleHint = movie?.title,
      )
    }
    val subsDef = scope.async {
      catalogRepository.getSubtitles(sid, se, ep, detailPath = detailPath)
    }
    val resolvedStreams = streamsDef.await()
    val resolvedSubs = subsDef.await()
    streams = resolvedStreams
    val playableDirect = resolvedStreams.filter { it.isPlayableDirect }
    val candidates = playableDirect.ifEmpty { resolvedStreams }
    val targetQuality = resolveAdaptiveTargetQuality(context, appSettings.preferredQuality)
    val preferred =
      candidates.firstOrNull { it.qualityValue == targetQuality }
        ?: candidates.minByOrNull { abs(it.qualityValue - targetQuality) }
        ?: candidates.firstOrNull()
    activeStream = preferred
    loadSubtitlesForEpisode(resolvedSubs)
    isLoadingMedia = false
    if (preferred == null && movie?.previewUrl.isNullOrBlank()) {
      playerError = "Stream unavailable — tap Retry or check your connection."
    }
  }

  // Initial load for movie detail, streams, subtitles & recommendations (or offline series/phone folder queues)
  LaunchedEffect(activeMovieId, activeLocalPlayUri) {
    val currentLocalUri = activeLocalPlayUri
    if (!currentLocalUri.isNullOrBlank()) {
      val allDownloads = StreamDownloadManager.queryAllDownloadsAsync(context)
      val matchedTask =
        allDownloads.firstOrNull { it.localUri == currentLocalUri }
      offlineTaskMeta = matchedTask

      if (matchedTask != null) {
        val seriesList = OfflineSeriesHierarchy.buildSeriesHierarchy(allDownloads)
        val matchedSeries =
          seriesList.firstOrNull { series ->
            (offlineSeriesKey.isNotBlank() && series.key == offlineSeriesKey) ||
              series.allEpisodesOrdered.any { it.task.localUri == currentLocalUri }
          }
        offlineSeriesMeta = matchedSeries
        if (matchedSeries != null) {
          seasons =
            matchedSeries.seasons.map { sg ->
              com.example.data.remote.moviebox.MovieBoxSeason(
                season = sg.seasonNumber,
                episodeCount =
                  sg.episodes.maxOfOrNull { ep -> ep.episodeNumber } ?: sg.episodes.size,
              )
            }
        }
        if (selectedSeason <= 0 && matchedTask.seasonNumber > 0) {
          selectedSeason = matchedTask.seasonNumber
        }
        if (selectedEpisode <= 0 && matchedTask.episodeNumber > 0) {
          selectedEpisode = matchedTask.episodeNumber
        }
        if (pendingSeekMs == 0L && initialPositionMs <= 0L) {
          val resumed =
            progressStore?.findDownloadWatchProgress(
              movieId = matchedTask.movieId.ifBlank { movieId },
              season = matchedTask.seasonNumber,
              episode = matchedTask.episodeNumber,
              localUri = currentLocalUri,
              relativePath = matchedTask.relativePath,
              title = matchedTask.title,
            )
          if (resumed != null && !resumed.isFinished && resumed.positionMs > 0L) {
            pendingSeekMs = resumed.positionMs
          }
        }
        if (movie == null && (matchedTask.displayArtworkUrl.isNotBlank() || matchedTask.isSeriesFolder)) {
          movie =
            Movie(
              id = matchedTask.movieId.ifBlank { "local_${matchedTask.id}" },
              trackId = matchedTask.id,
              title = matchedTask.cleanDisplayTitle,
              director = "Offline Library",
              genre = matchedTask.genre.ifBlank { matchedTask.mediaType },
              releaseYear = matchedTask.releaseYear,
              releaseDateLabel = matchedTask.releaseYear,
              posterUrl = matchedTask.posterUrl,
              backdropUrl = matchedTask.backdropUrl,
              previewUrl = currentLocalUri,
              synopsis = "Downloaded offline in Decan Movie.",
              runtimeMinutes = 0,
              contentRating = "",
              mediaType = matchedTask.mediaType,
              sourceProvider = "Offline",
            )
        }
      } else if (phoneFolderPlaylist.isEmpty()) {
        phoneFolderPlaylist =
          when {
            safTreeUri.isNotBlank() ->
              LocalPhoneVideoRepository.browseSafDirectory(
                context = context,
                treeUriString = safTreeUri,
                parentDocumentId = safDocId.ifBlank { null },
              ).videos
            phoneFolderId.isNotBlank() ->
              LocalPhoneVideoRepository.scanMediaStoreVideos(context)
                .filter { it.folderId == phoneFolderId }
            else -> emptyList()
          }
      }

      val targetTitle = activeLocalTitle?.takeIf { it.isNotBlank() } ?: movie?.title.orEmpty()
      val discovered =
        StreamDownloadManager.findOfflineSubtitlesForMedia(
          context = context,
          localUri = currentLocalUri,
          mediaTitle = targetTitle,
        )
      offlineSubTracks = discovered.associate { it.first.url to it.second }
      subtitles = discovered.map { it.first }
      if (discovered.isNotEmpty()) {
        val preferredOffline =
          discovered.firstOrNull { it.first.language.contains("English", ignoreCase = true) }
            ?: discovered.first()
        activeSubtitle = preferredOffline.first
        subtitleCues = preferredOffline.second
      } else {
        activeSubtitle = null
        subtitleCues = emptyList()
      }
      isLoadingMedia = false
      return@LaunchedEffect
    }
    isLoadingMedia = true
    if (activeMovieId.startsWith("mbox_")) {
      val sid = activeMovieId.removePrefix("mbox_")
      val recDeferred = scope.async { catalogRepository.getRecommendations(sid, movie?.genre) }
      val rich = catalogRepository.getMovieBoxRichDetail(sid)
      if (rich != null) {
        movie = movie?.let { base -> catalogRepository.mergeWithRichDetail(base, rich.movie) } ?: rich.movie
        dubs = rich.dubs
        seasons = rich.seasons
        val se =
          if (rich.seasons.isNotEmpty()) {
            if (selectedSeason > 0) selectedSeason else rich.seasons.first().season
          } else 0
        val ep =
          if (rich.seasons.isNotEmpty()) {
            if (selectedEpisode > 0) selectedEpisode else 1
          } else 0
        selectedSeason = se
        selectedEpisode = ep
        resolveEpisodeOrMovieStreams(sid, se, ep, rich.detailPath)
      } else {
        resolveEpisodeOrMovieStreams(sid, selectedSeason, selectedEpisode, movie?.detailPath)
      }
      recommendations = recDeferred.await().filter { it.id != activeMovieId }
      fallbackQueue =
        catalogRepository.getPlayQueueCandidates(
          excludeMovieId = activeMovieId,
          genreHint = movie?.genre,
          limit = 15,
        )
    } else {
      val fetchedDetail = catalogRepository.getMovieDetail(activeMovieId) ?: movie
      val resolvedMovie =
        if (fetchedDetail != null && fetchedDetail.subjectId.isBlank()) {
          catalogRepository.resolvePlayableSubject(fetchedDetail, verifyStream = true) ?: fetchedDetail
        } else {
          fetchedDetail
        }
      if (resolvedMovie != null) movie = resolvedMovie
      val sid = resolvedMovie?.subjectId.orEmpty()
      val recDeferred = scope.async {
        catalogRepository.getRecommendations(sid, resolvedMovie?.genre ?: movie?.genre)
      }
      if (sid.isNotBlank()) {
        val rich = catalogRepository.getMovieBoxRichDetail(sid)
        if (rich != null) {
          movie =
            resolvedMovie?.let { base -> catalogRepository.mergeWithRichDetail(base, rich.movie) }
              ?: rich.movie
          dubs = rich.dubs
          seasons = rich.seasons
          val se =
            if (rich.seasons.isNotEmpty()) {
              if (selectedSeason > 0) selectedSeason else rich.seasons.first().season
            } else 0
          val ep =
            if (rich.seasons.isNotEmpty()) {
              if (selectedEpisode > 0) selectedEpisode else 1
            } else 0
          selectedSeason = se
          selectedEpisode = ep
          resolveEpisodeOrMovieStreams(sid, se, ep, rich.detailPath)
        } else {
          resolveEpisodeOrMovieStreams(sid, selectedSeason, selectedEpisode, resolvedMovie?.detailPath)
        }
      } else {
        isLoadingMedia = false
        playerError =
          if (!resolvedMovie?.previewUrl.isNullOrBlank()) null
          else "No full stream found for this title yet. Tap Download below to re-scan mirrors."
      }
      recommendations = recDeferred.await().filter { it.id != activeMovieId }
      fallbackQueue =
        catalogRepository.getPlayQueueCandidates(
          excludeMovieId = activeMovieId,
          genreHint = movie?.genre,
          limit = 15,
        )
    }
  }

  val visitedMovieIds =
    remember(movieHistoryStack, activeMovieId) {
      movieHistoryStack.map { it.movieId }.toSet() + activeMovieId
    }
  val upNextQueue =
    remember(recommendations, fallbackQueue, visitedMovieIds) {
      (recommendations + fallbackQueue)
        .filter { it.id.isNotBlank() && it.id !in visitedMovieIds }
        .distinctBy { it.id }
    }

  val playbackUrl =
    activeLocalPlayUri?.takeIf { it.isNotBlank() } ?: activeStream?.url ?: movie?.previewUrl
  val playbackHeaders =
    if (!activeLocalPlayUri.isNullOrBlank()) emptyMap() else activeStream?.headers.orEmpty()

  fun switchToOfflineMedia(newUri: String, newTitle: String, newSeason: Int, newEpisode: Int) {
    if (newUri.isBlank()) return
    if (currentPositionMs >= 2_000L) {
      persistWatchProgress(currentPositionMs, durationMs)
    }
    runCatching {
      exoPlayer?.stop()
      exoPlayer?.release()
    }
    exoPlayer = null
    isPlaying = false
    isBuffering = true
    playerError = null
    upNextDismissed = false
    selectedSeason = newSeason
    selectedEpisode = newEpisode
    pendingSeekMs = 0L
    currentPositionMs = 0L
    durationMs = 0L
    activeLocalTitle = newTitle
    activeLocalPlayUri = newUri
  }

  fun switchToMovieInPlayer(
    targetId: String,
    pushCurrentToHistory: Boolean,
    targetSeason: Int = 0,
    targetEpisode: Int = 0,
  ) {
    if (targetId.isBlank()) return
    if (currentPositionMs >= 2_000L) {
      persistWatchProgress(currentPositionMs, durationMs)
    }
    if (pushCurrentToHistory && activeMovieId.isNotBlank() && activeMovieId != targetId) {
      movieHistoryStack =
        movieHistoryStack +
          PlayerQueueEntry(
            movieId = activeMovieId,
            season = selectedSeason,
            episode = selectedEpisode,
          )
    }
    runCatching {
      exoPlayer?.stop()
      exoPlayer?.release()
    }
    exoPlayer = null
    isPlaying = false
    isBuffering = true
    isLoadingMedia = true
    playerError = null
    activeStream = null
    streams = emptyList()
    activeSubtitle = null
    subtitles = emptyList()
    subtitleCues = emptyList()
    pendingSeekMs = 0L
    currentPositionMs = 0L
    durationMs = 0L
    upNextDismissed = false
    selectedSeason = targetSeason
    selectedEpisode = targetEpisode
    activeMovieId = targetId
  }

  fun switchToEpisode(newSeason: Int, newEpisode: Int) {
    val offlineSeries = offlineSeriesMeta
    if (!activeLocalPlayUri.isNullOrBlank() && offlineSeries != null) {
      val targetEp =
        offlineSeries.seasons
          .firstOrNull { it.seasonNumber == newSeason }
          ?.episodes
          ?.firstOrNull { it.episodeNumber == newEpisode }
          ?: offlineSeries.seasons
            .firstOrNull { it.seasonNumber == newSeason }
            ?.episodes
            ?.firstOrNull()
      val uri = targetEp?.task?.localUri
      if (targetEp != null && !uri.isNullOrBlank()) {
        switchToOfflineMedia(
          newUri = uri,
          newTitle = targetEp.task.title,
          newSeason = targetEp.seasonNumber,
          newEpisode = targetEp.episodeNumber,
        )
      } else {
        onNotify("S${newSeason}E${newEpisode} is not downloaded yet")
      }
      return
    }
    val sid = movie?.subjectId.orEmpty()
    if (sid.isBlank()) return
    selectedSeason = newSeason
    selectedEpisode = newEpisode
    pendingSeekMs = 0L
    currentPositionMs = 0L
    scope.launch { resolveEpisodeOrMovieStreams(sid, newSeason, newEpisode, movie?.detailPath) }
  }

  fun goToNextEpisode() {
    val offlineSeries = offlineSeriesMeta
    if (!activeLocalPlayUri.isNullOrBlank() && offlineSeries != null) {
      val nextEp =
        OfflineSeriesHierarchy.findNextEpisode(offlineSeries, selectedSeason, selectedEpisode)
      val nextUri = nextEp?.task?.localUri
      if (nextEp != null && !nextUri.isNullOrBlank()) {
        switchToOfflineMedia(
          newUri = nextUri,
          newTitle = nextEp.task.title,
          newSeason = nextEp.seasonNumber,
          newEpisode = nextEp.episodeNumber,
        )
      } else {
        onNotify("You are on the last downloaded episode")
      }
      return
    }
    if (!activeLocalPlayUri.isNullOrBlank() && phoneFolderPlaylist.isNotEmpty()) {
      val idx = phoneFolderPlaylist.indexOfFirst { it.contentUri == activeLocalPlayUri }
      val nextVid = if (idx >= 0 && idx + 1 < phoneFolderPlaylist.size) phoneFolderPlaylist[idx + 1] else null
      if (nextVid != null) {
        switchToOfflineMedia(nextVid.contentUri, nextVid.title, 0, 0)
      } else {
        onNotify("Last video in folder")
      }
      return
    }

    val currentSeasonObj = seasons.firstOrNull { it.season == selectedSeason }
    if (currentSeasonObj != null) {
      if (selectedEpisode < currentSeasonObj.episodeCount) {
        switchToEpisode(selectedSeason, selectedEpisode + 1)
      } else {
        val nextSeason = seasons.firstOrNull { it.season > selectedSeason }
        if (nextSeason != null) {
          switchToEpisode(nextSeason.season, 1)
        } else if (activeLocalPlayUri.isNullOrBlank()) {
          upNextQueue.firstOrNull()?.let { nextItem ->
            switchToMovieInPlayer(nextItem.id, pushCurrentToHistory = true)
          }
        }
      }
    } else if (activeLocalPlayUri.isNullOrBlank()) {
      upNextQueue.firstOrNull()?.let { nextItem ->
        switchToMovieInPlayer(nextItem.id, pushCurrentToHistory = true)
      }
    }
  }

  fun goToPreviousEpisode() {
    val offlineSeries = offlineSeriesMeta
    if (!activeLocalPlayUri.isNullOrBlank() && offlineSeries != null) {
      val prevEp =
        OfflineSeriesHierarchy.findPreviousEpisode(offlineSeries, selectedSeason, selectedEpisode)
      val prevUri = prevEp?.task?.localUri
      if (prevEp != null && !prevUri.isNullOrBlank()) {
        switchToOfflineMedia(
          newUri = prevUri,
          newTitle = prevEp.task.title,
          newSeason = prevEp.seasonNumber,
          newEpisode = prevEp.episodeNumber,
        )
      } else {
        exoPlayer?.seekTo(0L)
        currentPositionMs = 0L
      }
      return
    }
    if (!activeLocalPlayUri.isNullOrBlank() && phoneFolderPlaylist.isNotEmpty()) {
      val idx = phoneFolderPlaylist.indexOfFirst { it.contentUri == activeLocalPlayUri }
      val prevVid = if (idx > 0) phoneFolderPlaylist[idx - 1] else null
      if (prevVid != null) {
        switchToOfflineMedia(prevVid.contentUri, prevVid.title, 0, 0)
      } else {
        exoPlayer?.seekTo(0L)
        currentPositionMs = 0L
      }
      return
    }

    val currentSeasonObj = seasons.firstOrNull { it.season == selectedSeason }
    if (currentSeasonObj != null && selectedEpisode > 1) {
      switchToEpisode(selectedSeason, selectedEpisode - 1)
    } else {
      val prevSeason = seasons.lastOrNull { it.season < selectedSeason }
      if (prevSeason != null) {
        switchToEpisode(prevSeason.season, prevSeason.episodeCount)
      } else if (activeLocalPlayUri.isNullOrBlank() && movieHistoryStack.isNotEmpty()) {
        val prevEntry = movieHistoryStack.last()
        movieHistoryStack = movieHistoryStack.dropLast(1)
        switchToMovieInPlayer(
          targetId = prevEntry.movieId,
          pushCurrentToHistory = false,
          targetSeason = prevEntry.season,
          targetEpisode = prevEntry.episode,
        )
      } else {
        exoPlayer?.seekTo(0L)
        currentPositionMs = 0L
      }
    }
  }

  fun seekTo(targetMs: Long) {
    val clamped = targetMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
    exoPlayer?.seekTo(clamped)
    currentPositionMs = clamped
  }

  // Prepare Media3 ExoPlayer when playback URL or headers change
  LaunchedEffect(playbackUrl, playbackHeaders) {
    val url = playbackUrl
    if (url == null) {
      runCatching {
        exoPlayer?.stop()
        exoPlayer?.release()
      }
      exoPlayer = null
      isPlaying = false
      isBuffering = false
      return@LaunchedEffect
    }

    if (currentPositionMs > 2_000L && pendingSeekMs == 0L) {
      pendingSeekMs = currentPositionMs
    }
    runCatching {
      exoPlayer?.stop()
      exoPlayer?.release()
    }
    exoPlayer = null
    isBuffering = true
    bufferedFraction = 0f
    playerError = null

    val activeCookie = if (!activeLocalPlayUri.isNullOrBlank()) null else activeStream?.cookie
    val player =
      PlayerFactoryHelper.buildResilientExoPlayer(
        context = context,
        headers = playbackHeaders,
        cookie = activeCookie,
        handleAudioFocus = true,
        maxVideoHeight = PlayerFactoryHelper.computeMaxVideoHeight(appSettings.preferredQuality),
      )

    player.volume = if (isMuted) 0f else volume
    player.playbackParameters = PlaybackParameters(playbackSpeed)
    player.addListener(
      object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
          audioBoostController.applyBoost(audioSessionId, audioBoostMb)
        }
        override fun onVideoSizeChanged(videoSize: VideoSize) {
          if (videoSize.width > 0 && videoSize.height > 0) {
            videoWidth = videoSize.width
            videoHeight = videoSize.height
          }
        }

        override fun onIsPlayingChanged(playing: Boolean) {
          isPlaying = playing
          if (playing) isBuffering = false
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          when (playbackState) {
            Player.STATE_BUFFERING -> isBuffering = true
            Player.STATE_READY -> {
              isBuffering = false
              val dur = player.duration.coerceAtLeast(0L)
              if (dur > 0L) durationMs = dur
              if (pendingSeekMs > 0L) {
                val withinResumeWindow =
                  pendingSeekMs >= 60_000L && (dur <= 0L || pendingSeekMs < (dur * 0.95f).toLong())
                if (withinResumeWindow) {
                  resumePromptMs = pendingSeekMs
                  pendingSeekMs = 0L
                } else {
                  player.seekTo(pendingSeekMs)
                  currentPositionMs = pendingSeekMs
                  pendingSeekMs = 0L
                }
              }
            }
            Player.STATE_ENDED -> {
              isPlaying = false
              val completedDuration =
                durationMs.coerceAtLeast(player.duration.coerceAtLeast(0L)).coerceAtLeast(15_000L)
              durationMs = completedDuration
              currentPositionMs = completedDuration
              persistWatchProgress(completedDuration, completedDuration)
              val hasOfflineNext =
                offlineSeriesMeta?.let {
                  OfflineSeriesHierarchy.findNextEpisode(it, selectedSeason, selectedEpisode) != null
                } ?: false
              val hasPhoneNext =
                phoneFolderPlaylist.indexOfFirst { it.contentUri == activeLocalPlayUri }
                  .let { it >= 0 && it + 1 < phoneFolderPlaylist.size }
              val canAutoAdvance =
                appSettings.autoPlayNextEpisode &&
                  (hasOfflineNext ||
                    hasPhoneNext ||
                    (activeLocalPlayUri.isNullOrBlank() &&
                      (seasons.isNotEmpty() || upNextQueue.isNotEmpty())))
              if (canAutoAdvance) goToNextEpisode()
              else controlsVisible = true
            }
            Player.STATE_IDLE -> isBuffering = false
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          isBuffering = false
          isPlaying = false
          val info =
            com.example.ui.player.PlayerFactoryHelper.classifyAndLogPlaybackError(
              "MediaPlayer",
              error,
            )
          val failingUrl = activeStream?.url
          if (activeLocalPlayUri.isNullOrBlank() && !failingUrl.isNullOrBlank()) {
            val updatedFailed = failedStreamUrls + failingUrl
            failedStreamUrls = updatedFailed
            val nextCandidate =
              streams.firstOrNull { it.isPlayableDirect && it.url !in updatedFailed }
                ?: streams.firstOrNull { it.url !in updatedFailed }
            if (nextCandidate != null) {
              val is429 = info.userMessage.contains("429") || error.message?.contains("429") == true
              onNotify(
                if (is429) "Rate-limited — switching to backup stream (${nextCandidate.quality})"
                else "Switching to backup stream (${nextCandidate.quality})"
              )
              activeStream = nextCandidate
              return
            }
            val sid = movie?.subjectId.orEmpty()
            if (!didForceRefreshStreams && sid.isNotBlank()) {
              didForceRefreshStreams = true
              onNotify("Refreshing stream links…")
              scope.launch {
                resolveEpisodeOrMovieStreams(
                  sid = sid,
                  se = selectedSeason,
                  ep = selectedEpisode,
                  detailPath = movie?.detailPath,
                  forceRefresh = true,
                )
              }
              return
            }
          }
          playerError = info.userMessage
          controlsVisible = true
        }
      }
    )

    exoPlayer = player
    player.setMediaItem(MediaItem.fromUri(url))
    player.playWhenReady = true
    player.prepare()
  }

  LaunchedEffect(playbackSpeed) {
    exoPlayer?.playbackParameters = PlaybackParameters(playbackSpeed)
  }

  LaunchedEffect(audioBoostMb, exoPlayer) {
    exoPlayer?.audioSessionId?.let { sessionId ->
      audioBoostController.applyBoost(sessionId, audioBoostMb)
    }
  }

  LaunchedEffect(exoPlayer, isPlaying) {
    var tickCount = 0
    var stallTicks = 0
    while (true) {
      val player = exoPlayer
      if (player != null) {
        bufferedFraction = (player.bufferedPercentage / 100f).coerceIn(0f, 1f)
        if (player.isPlaying) {
          stallTicks = 0
          currentPositionMs = player.currentPosition.coerceAtLeast(0L)
          if (durationMs <= 0L) durationMs = player.duration.coerceAtLeast(0L)
          tickCount++
          if (tickCount % 12 == 0 && currentPositionMs >= 2_000L) {
            persistWatchProgress(currentPositionMs, durationMs)
          }
        } else if (
          activeLocalPlayUri.isNullOrBlank() &&
            player.playWhenReady &&
            player.playbackState == Player.STATE_BUFFERING &&
            playerError == null
        ) {
          stallTicks++
          // Auto-switch backup host/stream after ~10s of continuous buffering stall
          if (stallTicks >= 40) {
            stallTicks = 0
            val failingUrl = activeStream?.url
            if (!failingUrl.isNullOrBlank()) {
              val updatedFailed = failedStreamUrls + failingUrl
              failedStreamUrls = updatedFailed
              val backup =
                streams.firstOrNull { it.isPlayableDirect && it.url !in updatedFailed }
                  ?: streams.firstOrNull { it.url !in updatedFailed }
              if (backup != null) {
                if (currentPositionMs > 2_000L) pendingSeekMs = currentPositionMs
                onNotify("Stream stalled — switching to ${backup.quality} backup…")
                activeStream = backup
              } else {
                val sid = movie?.subjectId.orEmpty()
                if (!didForceRefreshStreams && sid.isNotBlank()) {
                  didForceRefreshStreams = true
                  onNotify("Stream stalled — refreshing server links…")
                  scope.launch {
                    resolveEpisodeOrMovieStreams(
                      sid = sid,
                      se = selectedSeason,
                      ep = selectedEpisode,
                      detailPath = movie?.detailPath,
                      forceRefresh = true,
                    )
                  }
                }
              }
            }
          }
        } else {
          stallTicks = 0
        }
      }
      delay(250L)
    }
  }

  LaunchedEffect(controlsVisible, isPlaying, isLocked, interactionBump) {
    if (controlsVisible && isPlaying && !isLocked) {
      delay(3500L)
      controlsVisible = false
    }
  }

  LaunchedEffect(seekFeedbackText) {
    if (seekFeedbackText != null) {
      delay(800L)
      seekFeedbackText = null
    }
  }

  val activeCaptionText =
    remember(subtitleCues, currentPositionMs, appSettings.subtitleOffsetMs) {
      SrtParser.findActiveCueText(subtitleCues, currentPositionMs, appSettings.subtitleOffsetMs)
    }

  val displayTitle = activeLocalTitle?.takeIf { it.isNotBlank() } ?: movie?.title ?: "Decan Theater"
  val episodeBadge =
    if (selectedSeason > 0 && selectedEpisode > 0) "S${selectedSeason} E${selectedEpisode}" else null

  val hasNextOfflineSeriesEp =
    offlineSeriesMeta?.let {
      OfflineSeriesHierarchy.findNextEpisode(it, selectedSeason, selectedEpisode) != null
    } ?: false
  val hasPrevOfflineSeriesEp =
    offlineSeriesMeta?.let {
      OfflineSeriesHierarchy.findPreviousEpisode(it, selectedSeason, selectedEpisode) != null
    } ?: false
  val phoneIdx =
    if (!activeLocalPlayUri.isNullOrBlank() && phoneFolderPlaylist.isNotEmpty()) {
      phoneFolderPlaylist.indexOfFirst { it.contentUri == activeLocalPlayUri }
    } else -1
  val hasNextPhoneVideo = phoneIdx >= 0 && phoneIdx + 1 < phoneFolderPlaylist.size
  val hasPrevPhoneVideo = phoneIdx > 0

  val currentSeasonObjForNext = seasons.firstOrNull { it.season == selectedSeason }
  val hasNextOnlineEp =
    activeLocalPlayUri.isNullOrBlank() &&
      seasons.isNotEmpty() &&
      ((currentSeasonObjForNext != null && selectedEpisode < currentSeasonObjForNext.episodeCount) ||
        seasons.any { it.season > selectedSeason })
  val hasNextQueuedItem =
    hasNextOfflineSeriesEp ||
      hasNextPhoneVideo ||
      hasNextOnlineEp ||
      (activeLocalPlayUri.isNullOrBlank() && upNextQueue.isNotEmpty())
  val remainingSec = ((durationMs - currentPositionMs) / 1000L).toInt()
  val upNextSeconds =
    if (
      appSettings.autoPlayNextEpisode &&
        hasNextQueuedItem &&
        !upNextDismissed &&
        durationMs > 30_000L &&
        remainingSec in 1..15 &&
        isPlaying
    ) remainingSec
    else null

  val canGoPrevious =
    hasPrevOfflineSeriesEp ||
      hasPrevPhoneVideo ||
      (activeLocalPlayUri.isNullOrBlank() && (seasons.isNotEmpty() || movieHistoryStack.isNotEmpty())) ||
      currentPositionMs > 2000L
  val canGoNext = hasNextQueuedItem

  val streamOnlyNoDownload =
    movie != null &&
      activeLocalPlayUri.isNullOrBlank() &&
      seasons.isEmpty() &&
      streams.isNotEmpty() &&
      streams.none { it.isPlayableDirect }
  val canDownloadStreams =
    movie != null && activeLocalPlayUri.isNullOrBlank() && !streamOnlyNoDownload

  val overlayState =
    PlayerOverlayState(
      title = displayTitle,
      subtitleLine =
        listOfNotNull(
          episodeBadge,
          activeStream?.quality,
          if (playbackSpeed != 1.0f) "${playbackSpeed}x" else null,
        ).joinToString(" • "),
      isPlaying = isPlaying,
      isBuffering = isBuffering,
      isLoadingMedia = isLoadingMedia,
      isFullscreen = isFullscreen,
      isLocked = isLocked,
      controlsVisible = controlsVisible,
      zoomFill = zoomFill,
      hasPlaybackUrl = playbackUrl != null,
      canGoPrevious = canGoPrevious,
      canGoNext = canGoNext,
      canDownload = canDownloadStreams,
      streamOnlyNoDownload = streamOnlyNoDownload,
      ccActive = activeSubtitle != null,
      currentPositionMs = currentPositionMs,
      durationMs = durationMs,
      bufferedFraction = bufferedFraction,
      volume = volume,
      isMuted = isMuted,
      activeCaptionText = activeCaptionText,
      subtitleFontScale = appSettings.subtitleFontScale,
      subtitleTextColorArgb = appSettings.subtitleTextColorArgb,
      subtitleBgOpacity = appSettings.subtitleBgOpacity,
      seekFeedbackText = seekFeedbackText,
      upNextSeconds = upNextSeconds,
      gestureHudType = gestureHudType,
      gestureHudFraction = gestureHudFraction,
      gestureSeekLabel = gestureSeekLabel,
      canEnterPip = pipSupported,
    )

  PlayerPipController(
    shouldAutoEnterPip = isPlaying && playbackUrl != null && playerError == null && !isLoadingMedia,
    isPlaying = isPlaying,
    videoWidth = videoWidth,
    videoHeight = videoHeight,
    sourceRect = videoSurfaceRect,
    includeSeekActions = true,
    onPlay = {
      exoPlayer?.let { player ->
        if (!player.isPlaying) {
          player.play()
          isPlaying = true
        }
      }
    },
    onPause = {
      exoPlayer?.let { player ->
        if (player.isPlaying) {
          player.pause()
          isPlaying = false
          persistWatchProgress(currentPositionMs, durationMs)
        }
      }
    },
    onSeekBy = { delta -> seekTo(currentPositionMs + delta) },
  )

  Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
    BoxWithConstraints(
      modifier =
        (if (isFullscreen || isInPipMode) {
          Modifier.fillMaxSize().background(Color.Black)
        } else {
          Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .aspectRatio(16f / 9f)
            .background(Color.Black)
        }).onGloballyPositioned { coords ->
          videoSurfaceRect = coords.boundsInWindow().toAndroidRectF().toRect()
        },
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.extraSmall),
        contentAlignment = Alignment.Center,
      ) {
        val backdropArt = movie?.backdropUrl?.ifBlank { movie?.posterUrl }.orEmpty()
        if (
          localPlayUri.isNullOrBlank() &&
            backdropArt.isNotBlank() &&
            (isLoadingMedia || isBuffering || playbackUrl == null || playerError != null)
        ) {
          MoviePosterImage(
            imageUrl = backdropArt,
            contentDescription = displayTitle,
            modifier = Modifier.fillMaxSize(),
          )
          Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)))
        }

        if (playbackUrl != null && playerError == null) {
          val targetResizeMode =
            if (zoomFill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else AspectRatioFrameLayout.RESIZE_MODE_FIT
          AndroidView(
            factory = { ctx ->
              PlayerView(ctx).apply {
                useController = false
                keepScreenOn = true
                resizeMode = targetResizeMode
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                player = exoPlayer
              }
            },
            update = { pv ->
              pv.resizeMode = targetResizeMode
              if (pv.player !== exoPlayer) {
                pv.player = exoPlayer
              }
            },
            modifier = Modifier.fillMaxSize(),
          )
        }
      }

      if (!isInPipMode) {
        PlayerGestureLayer(
          isLocked = isLocked,
          currentPositionMs = currentPositionMs,
          durationMs = durationMs,
          onToggleControls = { controlsVisible = !controlsVisible },
          onDoubleTapSeek = { delta ->
            seekTo(currentPositionMs + delta)
            seekFeedbackText = if (delta < 0) "-10s" else "+10s"
          },
          onDoubleTapPlayPause = {
            val player = exoPlayer ?: return@PlayerGestureLayer
            if (player.isPlaying) {
              player.pause()
              isPlaying = false
              if (currentPositionMs >= 2_000L) {
                persistWatchProgress(currentPositionMs, durationMs)
              }
              seekFeedbackText = "Paused"
            } else {
              player.play()
              isPlaying = true
              seekFeedbackText = "Playing"
            }
          },
          onVerticalVolumeDrag = { delta ->
            val next = (volume + delta).coerceIn(0f, 1f)
            applyVolume(next, syncSystemStream = true)
            gestureHudType = PlayerHudGestureType.VOLUME
            gestureHudFraction = next
          },
          onVerticalBrightnessDrag = { delta ->
            val next = (brightness + delta).coerceIn(0.05f, 1f)
            applyBrightness(next)
            gestureHudType = PlayerHudGestureType.BRIGHTNESS
            gestureHudFraction = next
          },
          onHorizontalSeekPreview = { targetMs, deltaMs ->
            val deltaSec = deltaMs / 1000L
            val sign = if (deltaSec >= 0) "+" else ""
            gestureHudType = PlayerHudGestureType.SEEK
            gestureSeekLabel =
              "${com.example.ui.components.formatPlaybackDuration(targetMs)} ($sign${deltaSec}s)"
          },
          onHorizontalSeekCommit = { targetMs ->
            seekTo(targetMs)
            gestureSeekLabel = null
            gestureHudType = null
          },
          onGestureDragEnd = {
            gestureSeekLabel = null
            gestureHudType = null
          },
        )
      }

      if (!isInPipMode && (isLoadingMedia || isBuffering) && !controlsVisible) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(44.dp),
          )
          if (isLoadingMedia) {
            Surface(color = Color.Black.copy(alpha = 0.65f), shape = MaterialTheme.shapes.small) {
              Text(
                text = "Loading stream…",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      if (!isInPipMode && networkStatus == NetworkStatus.OFFLINE && activeLocalPlayUri.isNullOrBlank()) {
        Surface(
          color = Color(0xFFB45309).copy(alpha = 0.92f),
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).testTag("player_offline_banner"),
        ) {
          Text(
            text = "Offline — switch to a local video or reconnect to stream",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      val promptPosMs = resumePromptMs
      if (!isInPipMode && promptPosMs != null && playerError == null) {
        Surface(
          color = Color(0xFF141821).copy(alpha = 0.94f),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .padding(bottom = if (controlsVisible) 86.dp else 20.dp, start = 16.dp, end = 16.dp)
              .testTag("resume_prompt_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Resume from ${com.example.ui.components.formatPlaybackDuration(promptPosMs)}?",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = Color.White,
            )
            FilledTonalButton(
              onClick = {
                seekTo(promptPosMs)
                resumePromptMs = null
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("resume_prompt_yes"),
            ) { Text("Resume") }
            TextButton(
              onClick = {
                seekTo(0L)
                resumePromptMs = null
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("resume_prompt_restart"),
            ) { Text("Start Over", color = Color.White.copy(alpha = 0.85f)) }
          }
        }
      }

      if (!isInPipMode && playerError != null) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.padding(20.dp),
        ) {
          Text(
            text = playerError.orEmpty(),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            textAlign = TextAlign.Center,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val sid = movie?.subjectId.orEmpty()
            if (sid.isNotBlank()) {
              FilledTonalButton(
                onClick = {
                  scope.launch {
                    resolveEpisodeOrMovieStreams(
                      sid = sid,
                      se = selectedSeason,
                      ep = selectedEpisode,
                      detailPath = movie?.detailPath,
                      forceRefresh = true,
                    )
                  }
                }
              ) { Text("Retry") }
            }
            if (streams.isNotEmpty()) {
              FilledTonalButton(onClick = { showSettingsSheet = true }) { Text("Switch Quality") }
            }
            val trailerUrl = movie?.previewUrl?.takeIf { it.isNotBlank() && it != playbackUrl }
            if (trailerUrl != null) {
              FilledTonalButton(
                onClick = {
                  activeStream =
                    MovieBoxStream(
                      source = "Official Preview",
                      format = "MP4",
                      quality = "Preview",
                      qualityValue = 0,
                      resolutionTag = "Preview",
                      url = trailerUrl,
                      sizeMb = 0.0,
                    )
                  playerError = null
                  onNotify("Playing official preview")
                },
                modifier = Modifier.testTag("player_error_play_preview"),
              ) { Text("Play Preview") }
            }
            OutlinedButton(
              onClick = { showCustomUrlDialog = true },
              modifier = Modifier.testTag("player_error_open_url"),
            ) { Text("Open URL") }
            OutlinedButton(
              onClick = { localVideoPickerLauncher.launch(arrayOf("video/*")) },
              modifier = Modifier.testTag("player_error_local_file"),
            ) { Text("Local File") }
            if (playbackUrl != null) {
              OutlinedButton(
                onClick = {
                  UrlValidator.openExternalUrl(context, playbackUrl)
                    .onFailure { onNotify(it.message ?: "Blocked unsafe URL") }
                }
              ) { Text("Open External") }
            }
          }
        }
      }

      if (isInPipMode) {
        val cueText = activeCaptionText
        if (!cueText.isNullOrBlank()) {
          Surface(
            color = Color.Black.copy(alpha = appSettings.subtitleBgOpacity.coerceIn(0f, 1f)),
            shape = MaterialTheme.shapes.extraSmall,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 6.dp),
          ) {
            Text(
              text = cueText,
              style = MaterialTheme.typography.labelSmall,
              color = Color(appSettings.subtitleTextColorArgb),
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
      } else {
        PlayerControlsOverlay(
          state = overlayState,
          onBack = { if (isFullscreen) isFullscreen = false else onBack() },
          onPlayPause = {
            val player = exoPlayer ?: return@PlayerControlsOverlay
            if (player.isPlaying) {
              player.pause()
              isPlaying = false
              if (currentPositionMs >= 2_000L) {
                persistWatchProgress(currentPositionMs, durationMs)
              }
            } else {
              player.play()
              isPlaying = true
            }
          },
          onPrevious = { goToPreviousEpisode() },
          onNext = { goToNextEpisode() },
          onSeekBy = { delta ->
            seekTo(currentPositionMs + delta)
            seekFeedbackText = if (delta < 0) "-10s" else "+10s"
          },
          onSeekTo = { target -> seekTo(target) },
          onToggleMute = { toggleMute() },
          onVolumeChange = { next -> applyVolume(next, syncSystemStream = true) },
          onToggleFullscreen = { isFullscreen = !isFullscreen },
          onToggleLock = { locked ->
            isLocked = locked
            controlsVisible = true
          },
          onToggleZoomFill = { zoomFill = !zoomFill },
          onOpenSubtitles = { showSubtitleSheet = true },
          onOpenSettings = { showSettingsSheet = true },
          onOpenDownload = { showBatchDownloadSheet = true },
          onOpenExternal = {
            playbackUrl?.let { url ->
              UrlValidator.openExternalUrl(context, url)
                .onFailure { onNotify(it.message ?: "Blocked unsafe URL") }
            }
          },
          onPlayNextNow = { goToNextEpisode() },
          onDismissUpNext = { upNextDismissed = true },
          onControlInteraction = { interactionBump++ },
          onEnterPip = {
            PipSupport.enterPictureInPicture(
              context = context,
              isPlaying = isPlaying,
              videoWidth = videoWidth,
              videoHeight = videoHeight,
              sourceRect = videoSurfaceRect,
              autoEnterEnabled = isPlaying,
              includeSeekActions = true,
            )
          },
        )
      }
    }

    // PORTRAIT CONTENT BELOW PINNED VIDEO
    if (!isFullscreen && !isInPipMode) {
      val currentMovie = movie
      LazyColumn(
        modifier =
          Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          var showInfoExpanded by remember(activeMovieId) { mutableStateOf(false) }
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Bold title + inline "Info >" expandable toggle (Screenshot 2)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = displayTitle,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f, fill = false),
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                  Modifier.clip(RoundedCornerShape(6.dp))
                    .clickable { showInfoExpanded = !showInfoExpanded }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("player_info_toggle"),
              ) {
                Text(
                  text = if (showInfoExpanded) "Less" else "Info",
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                  imageVector = Icons.Filled.ChevronRight,
                  contentDescription = if (showInfoExpanded) "Collapse info" else "Show info",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
            }

            // Pipe-separated metadata line with gold star rating (Screenshot 2)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              val ratingVal = currentMovie?.imdbRating?.takeIf { it.isNotBlank() }
              if (ratingVal != null) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = "Rating",
                    tint = Color(0xFFFBBF24),
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = ratingVal,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFFBBF24),
                  )
                }
              }
              val pipeItems =
                listOfNotNull(
                  episodeBadge,
                  currentMovie?.releaseYear?.takeIf { it.isNotBlank() },
                  currentMovie?.country?.takeIf { it.isNotBlank() },
                  currentMovie?.genre?.takeIf { it.isNotBlank() },
                  seasons.takeIf { it.isNotEmpty() }?.let {
                    if (it.size == 1) "1 season" else "${it.size} seasons"
                  },
                )
              if (pipeItems.isNotEmpty()) {
                val prefix = if (ratingVal != null) "| " else ""
                Text(
                  text = prefix + pipeItems.joinToString(" | "),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }

            if (showInfoExpanded && currentMovie != null) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.5.dp, Color(0xFF262A34)),
                modifier = Modifier.fillMaxWidth().testTag("player_expanded_info_card"),
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  if (currentMovie.synopsis.isNotBlank()) {
                    Text(
                      text = currentMovie.synopsis,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    )
                  }
                  val detailCredits =
                    listOfNotNull(
                      currentMovie.director.takeIf { it.isNotBlank() }?.let { "Director: $it" },
                      currentMovie.language?.takeIf { it.isNotBlank() }?.let { "Audio: $it" },
                    )
                  if (detailCredits.isNotEmpty()) {
                    Text(
                      text = detailCredits.joinToString(" • "),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }

            val activeSavedEntry =
              remember(savedLibraryMap, currentMovie, savedEntry, activeMovieId) {
                currentMovie?.let { cm ->
                  savedLibraryMap[cm.id] ?: savedLibraryMap[Movie.sanitizeId(cm.id)]
                } ?: (if (activeMovieId == movieId) savedEntry else null)
              }

            // Sleek Charcoal Rounded-Pill Action Bar (Screenshot 2)
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              item {
                PlayerActionPill(
                  icon = Icons.Filled.SkipPrevious,
                  label = "Prev",
                  enabled = canGoPrevious,
                  onClick = { goToPreviousEpisode() },
                  testTag = "player_quick_prev_button",
                )
              }
              item {
                PlayerActionPill(
                  icon = Icons.Filled.SkipNext,
                  label = "Next",
                  enabled = canGoNext,
                  highlight = canGoNext,
                  onClick = { goToNextEpisode() },
                  testTag = "player_quick_next_button",
                )
              }
              if (currentMovie != null && localPlayUri.isNullOrBlank()) {
                item {
                  PlayerActionPill(
                    icon = if (activeSavedEntry != null) Icons.Filled.Check else Icons.Filled.Add,
                    label = if (activeSavedEntry != null) "In list" else "Add to list",
                    highlight = activeSavedEntry != null,
                    onClick = { onToggleWatchlist(currentMovie) },
                  )
                }
                item {
                  PlayerActionPill(
                    icon = Icons.Filled.Share,
                    label = "Share",
                    onClick = {
                      val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                          type = "text/plain"
                          putExtra(Intent.EXTRA_TEXT, "Watching \"$displayTitle\" on Decan Movie!")
                        }
                      context.startActivity(Intent.createChooser(shareIntent, "Share"))
                    },
                  )
                }
                item {
                  PlayerActionPill(
                    icon = Icons.Filled.Download,
                    label =
                      when {
                        streamOnlyNoDownload -> "Stream-Only"
                        seasons.isNotEmpty() -> "Download"
                        else -> "Download"
                      },
                    enabled = !streamOnlyNoDownload,
                    onClick = { showBatchDownloadSheet = true },
                  )
                }
              }
              item {
                PlayerActionPill(
                  icon = Icons.Filled.Hd,
                  label = activeStream?.quality ?: "Quality",
                  onClick = { showSettingsSheet = true },
                )
              }
              item {
                PlayerActionPill(
                  icon = Icons.Filled.ClosedCaption,
                  label = activeSubtitle?.language ?: "CC (${subtitles.size})",
                  onClick = { showSubtitleSheet = true },
                )
              }
              item {
                PlayerActionPill(
                  icon =
                    if (isMuted) Icons.AutoMirrored.Filled.VolumeOff
                    else Icons.AutoMirrored.Filled.VolumeUp,
                  label = if (isMuted) "Muted" else "${(volume * 100f).roundToInt()}%",
                  onClick = { toggleMute() },
                )
              }
            }
          }
        }

        // Resources Section Header + Dropdown Selectors + Episode Grid (Screenshot 2)
        if (seasons.isNotEmpty() || dubs.isNotEmpty()) {
          item {
            var showDubDropdown by remember { mutableStateOf(false) }
            var showSeasonDropdown by remember { mutableStateOf(false) }
            val activeDubName =
              dubs.firstOrNull { it.subjectId == currentMovie?.subjectId }?.langName
                ?: currentMovie?.language?.takeIf { it.isNotBlank() }
                ?: "Original Audio"
            val activeSeasonLabel =
              "Season ${selectedSeason.coerceAtLeast(1).toString().padStart(2, '0')}"

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              HorizontalDivider(color = Color(0xFF1F232C), thickness = 0.5.dp)

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Resources",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = "Streamed by Decan Cinema",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Source info",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }

              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dubs.isNotEmpty()) {
                  item {
                    Box {
                      ResourceDropdownPill(
                        label = activeDubName,
                        onClick = { showDubDropdown = true },
                      )
                      DropdownMenu(
                        expanded = showDubDropdown,
                        onDismissRequest = { showDubDropdown = false },
                      ) {
                        dubs.forEach { dub ->
                          DropdownMenuItem(
                            text = { Text(dub.langName) },
                            onClick = {
                              showDubDropdown = false
                              switchToMovieInPlayer(
                                targetId = "mbox_${dub.subjectId}",
                                pushCurrentToHistory = true,
                              )
                            },
                          )
                        }
                      }
                    }
                  }
                } else {
                  item {
                    ResourceDropdownPill(
                      label = activeDubName,
                      onClick = { showSettingsSheet = true },
                    )
                  }
                }

                if (seasons.isNotEmpty()) {
                  item {
                    Box {
                      ResourceDropdownPill(
                        label = activeSeasonLabel,
                        onClick = {
                          if (seasons.size > 1) showSeasonDropdown = true
                        },
                      )
                      DropdownMenu(
                        expanded = showSeasonDropdown,
                        onDismissRequest = { showSeasonDropdown = false },
                      ) {
                        seasons.forEach { seasonObj ->
                          val sLabel = "Season ${seasonObj.season.toString().padStart(2, '0')}"
                          DropdownMenuItem(
                            text = { Text("$sLabel (${seasonObj.episodeCount} ep)") },
                            onClick = {
                              showSeasonDropdown = false
                              switchToEpisode(seasonObj.season, 1)
                            },
                          )
                        }
                      }
                    }
                  }
                }
              }

              if (seasons.isNotEmpty()) {
                EpisodeNumberGrid(
                  seasons = seasons,
                  selectedSeason = selectedSeason,
                  selectedEpisode = selectedEpisode,
                  onSelectSeason = { seasonNum -> switchToEpisode(seasonNum, 1) },
                  onSelectEpisode = { seasonNum, epNum -> switchToEpisode(seasonNum, epNum) },
                  actionLabel = if (localPlayUri.isNullOrBlank()) "Multi-Download" else null,
                  onActionClick =
                    if (localPlayUri.isNullOrBlank()) {
                      { showBatchDownloadSheet = true }
                    } else null,
                  showSeasonChips = false,
                )
              }
            }
          }
        }

        if (recommendations.isNotEmpty()) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Recommended Next",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "Tap any poster to play next",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          items(
            recommendations.chunked(4),
            key = { row -> "rec_row_${row.joinToString("_") { it.id }}" },
          ) { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              for (rec in rowItems) {
                PlayerRecommendationPosterCard(
                  movie = rec,
                  isSaved =
                    savedLibraryMap.containsKey(rec.id) ||
                      savedLibraryMap.containsKey(Movie.sanitizeId(rec.id)),
                  onPlay = {
                    switchToMovieInPlayer(targetId = rec.id, pushCurrentToHistory = true)
                  },
                  onToggleWatchlist = { onToggleWatchlist(rec) },
                  modifier = Modifier.weight(1f),
                )
              }
              repeat((4 - rowItems.size).coerceAtLeast(0)) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
    }
  }

  if (showSettingsSheet) {
    PlayerSettingsSheet(
      streams = streams,
      activeStream = activeStream,
      playbackSpeed = playbackSpeed,
      zoomFill = zoomFill,
      volume = volume,
      isMuted = isMuted,
      onSelectStream = { st ->
        pendingSeekMs = currentPositionMs
        activeStream = st
        showSettingsSheet = false
        onNotify("Switched to ${st.quality}")
      },
      onSelectSpeed = { spd ->
        playbackSpeed = spd
        showSettingsSheet = false
      },
      onSelectZoomFill = { fill -> zoomFill = fill },
      onVolumeChange = { next -> applyVolume(next, syncSystemStream = true) },
      audioBoostMb = audioBoostMb,
      onAudioBoostChange = { next ->
        audioBoostMb = next
        exoPlayer?.audioSessionId?.let { sessionId ->
          audioBoostController.applyBoost(sessionId, next)
        }
      },
      onOpenCustomUrlClick = { showCustomUrlDialog = true },
      onOpenLocalVideoClick = { localVideoPickerLauncher.launch(arrayOf("video/*")) },
      onDismiss = { showSettingsSheet = false },
    )
  }

  if (showCustomUrlDialog) {
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { showCustomUrlDialog = false },
      title = { Text("Play Direct Stream URL") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Paste an HTTPS direct video link (MP4, HLS .m3u8, or DASH .mpd).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          androidx.compose.material3.OutlinedTextField(
            value = customUrlInput,
            onValueChange = { customUrlInput = it },
            singleLine = true,
            placeholder = { Text("https://example.com/video.m3u8") },
            modifier = Modifier.fillMaxWidth().testTag("custom_stream_url_input"),
          )
        }
      },
      confirmButton = {
        FilledTonalButton(
          onClick = {
            val cleaned = customUrlInput.trim()
            if (!UrlValidator.isSafeHttpsUrl(cleaned)) {
              onNotify("Enter a valid HTTPS stream URL")
            } else {
              val fmt =
                when {
                  cleaned.contains(".m3u8", ignoreCase = true) -> "HLS"
                  cleaned.contains(".mpd", ignoreCase = true) -> "DASH"
                  else -> "MP4"
                }
              activeLocalPlayUri = null
              activeLocalTitle = null
              val customStream =
                MovieBoxStream(
                  source = "Custom Stream",
                  format = fmt,
                  quality = fmt,
                  qualityValue = 0,
                  resolutionTag = fmt,
                  url = cleaned,
                  sizeMb = 0.0,
                )
              streams = listOf(customStream) + streams.filterNot { it.url == cleaned }
              activeStream = customStream
              playerError = null
              pendingSeekMs = 0L
              resumePromptMs = null
              showCustomUrlDialog = false
              onNotify("Loading custom $fmt stream…")
            }
          },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("custom_stream_url_play"),
        ) { Text("Play") }
      },
      dismissButton = {
        TextButton(
          onClick = { showCustomUrlDialog = false },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) { Text("Cancel") }
      },
    )
  }

  if (showSubtitleSheet) {
    PlayerSubtitlesSheet(
      subtitles = subtitles,
      activeSubtitle = activeSubtitle,
      onDisableSubtitles = {
        activeSubtitle = null
        subtitleCues = emptyList()
        showSubtitleSheet = false
      },
      onSelectSubtitle = { sub ->
        activeSubtitle = sub
        showSubtitleSheet = false
        val localCues = offlineSubTracks[sub.url]
        if (localCues != null) {
          subtitleCues = localCues
          onNotify("Loaded ${sub.language} captions (${localCues.size} lines)")
        } else {
          scope.launch {
            subtitleCues = catalogRepository.fetchSubtitleCues(sub.url)
            onNotify("Loaded ${sub.language} captions (${subtitleCues.size} lines)")
          }
        }
      },
      onDownloadSubtitle = { sub ->
        StreamDownloadManager.enqueueSubtitleDownload(
          context = context,
          movieTitle = displayTitle,
          subtitle = sub,
          season = selectedSeason,
          episode = selectedEpisode,
          isSeries = seasons.isNotEmpty() || (selectedSeason > 0 && selectedEpisode > 0),
          allowMetered = appSettings.allowMeteredDownloads,
          allowRoaming = appSettings.allowRoamingDownloads,
          storageLocation = appSettings.storageLocation,
          movieId = movie?.id.orEmpty(),
          posterUrl = movie?.posterUrl.orEmpty(),
          backdropUrl = movie?.backdropUrl.orEmpty(),
          mediaType = movie?.mediaType ?: if (seasons.isNotEmpty()) "Series" else "Movie",
          genre = movie?.genre.orEmpty(),
          releaseYear = movie?.releaseYear.orEmpty(),
        ).onSuccess { onNotify("Downloading ${sub.language} (.srt)") }
          .onFailure { err -> onNotify(err.message ?: "Subtitle download unavailable") }
      },
      onDismiss = { showSubtitleSheet = false },
      subtitleOffsetMs = appSettings.subtitleOffsetMs,
      subtitleFontScale = appSettings.subtitleFontScale,
      subtitleTextColorArgb = appSettings.subtitleTextColorArgb,
      subtitleBgOpacity = appSettings.subtitleBgOpacity,
      onOffsetChange = onSetSubtitleOffsetMs,
      onFontScaleChange = onSetSubtitleFontScale,
      onTextColorChange = onSetSubtitleTextColorArgb,
      onBgOpacityChange = onSetSubtitleBgOpacity,
      onPickLocalSubtitleFile = {
        localSubtitlePickerLauncher.launch(
          arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*")
        )
      },
    )
  }

  val sheetMovie = movie
  if (showBatchDownloadSheet && sheetMovie != null) {
    BatchDownloadSheet(
      movie = sheetMovie,
      seasons = seasons,
      initialSeason = selectedSeason,
      currentStreams = streams,
      currentSubtitles = subtitles,
      catalogRepository = catalogRepository,
      allowMetered = appSettings.allowMeteredDownloads,
      defaultIncludeSubs = appSettings.includeSubtitlesInBatch,
      storageLocation = appSettings.storageLocation,
      notifyDownloads = appSettings.enableDownloadNotifications,
      allowRoaming = appSettings.allowRoamingDownloads,
      onDismiss = { showBatchDownloadSheet = false },
      onNotify = onNotify,
    )
  }
}

@Composable
private fun PlayerActionPill(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  enabled: Boolean = true,
  highlight: Boolean = false,
  onClick: () -> Unit,
  testTag: String? = null,
) {
  val bg =
    when {
      !enabled -> Color(0xFF171920)
      highlight -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
      else -> Color(0xFF1F222A)
    }
  val contentTint =
    when {
      !enabled -> Color(0xFF5D6370)
      highlight -> MaterialTheme.colorScheme.primary
      else -> Color(0xFFE8ECEF)
    }
  Surface(
    color = bg,
    shape = CircleShape,
    border =
      if (highlight) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
      else BorderStroke(0.5.dp, Color(0xFF2B2F3A)),
    modifier =
      Modifier.minimumInteractiveComponentSize()
        .heightIn(min = 38.dp)
        .clip(CircleShape)
        .clickable(enabled = enabled, onClick = onClick)
        .let { m -> if (testTag != null) m.testTag(testTag) else m },
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = contentTint,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
        color = contentTint,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun ResourceDropdownPill(
  label: String,
  onClick: () -> Unit,
) {
  val pillShape = RoundedCornerShape(8.dp)
  Surface(
    color = Color(0xFF151820),
    shape = pillShape,
    border = BorderStroke(1.dp, Color(0xFF282D38)),
    modifier =
      Modifier.minimumInteractiveComponentSize()
        .clip(pillShape)
        .clickable(onClick = onClick),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
      Icon(
        imageVector = Icons.Filled.KeyboardArrowDown,
        contentDescription = "Select $label",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

private fun resolveAdaptiveTargetQuality(context: Context, preferredQuality: Int): Int {
  if (preferredQuality > 0) return preferredQuality
  return runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
      ?: return@runCatching 480
    val net = cm.activeNetwork ?: return@runCatching 480
    val caps = cm.getNetworkCapabilities(net) ?: return@runCatching 480
    val downKbps = caps.linkDownstreamBandwidthKbps
    when {
      downKbps >= 10_000 -> 1080
      downKbps >= 4_000 -> 720
      downKbps >= 1_500 -> 480
      else -> 360
    }
  }.getOrDefault(480)
}

