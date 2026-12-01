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
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.download.DownloadTaskInfo
import com.example.data.download.StreamDownloadManager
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
import com.example.util.UrlValidator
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
@Composable
fun MediaPlayerScreen(
  movieId: String,
  initialSeason: Int = 0,
  initialEpisode: Int = 0,
  initialPositionMs: Long = 0L,
  localPlayUri: String? = null,
  localTitle: String? = null,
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
  var activeSubtitle by remember { mutableStateOf<MovieBoxSubtitle?>(null) }
  var subtitleCues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
  var offlineSubTracks by remember(localPlayUri) {
    mutableStateOf<Map<String, List<SubtitleCue>>>(emptyMap())
  }
  var offlineTaskMeta by remember(localPlayUri) { mutableStateOf<DownloadTaskInfo?>(null) }
  var isLoadingMedia by remember { mutableStateOf(localPlayUri.isNullOrBlank()) }

  val isInPipMode = rememberIsInPictureInPictureMode()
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
  var showBatchDownloadSheet by remember { mutableStateOf(false) }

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
  var videoWidth by remember { mutableIntStateOf(16) }
  var videoHeight by remember { mutableIntStateOf(9) }
  var seekFeedbackText by remember { mutableStateOf<String?>(null) }
  var upNextDismissed by remember(selectedSeason, selectedEpisode, activeMovieId) {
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
      localTitle?.takeIf { it.isNotBlank() }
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
      localUri = localPlayUri.orEmpty(),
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

  DisposableEffect(Unit) {
    onDispose {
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

  suspend fun resolveEpisodeOrMovieStreams(sid: String, se: Int, ep: Int, detailPath: String?) {
    if (sid.isBlank()) return
    isLoadingMedia = true
    playerError = null
    val streamsDef = scope.async { catalogRepository.getStreams(sid, se, ep, detailPath) }
    val subsDef = scope.async { catalogRepository.getSubtitles(sid, se, ep) }
    val resolvedStreams = streamsDef.await()
    val resolvedSubs = subsDef.await()
    streams = resolvedStreams
    val playableDirect = resolvedStreams.filter { it.isPlayableDirect }
    val candidates = playableDirect.ifEmpty { resolvedStreams }
    val preferred =
      candidates.firstOrNull { it.qualityValue == appSettings.preferredQuality }
        ?: candidates.minByOrNull { abs(it.qualityValue - appSettings.preferredQuality) }
        ?: candidates.firstOrNull()
    activeStream = preferred
    loadSubtitlesForEpisode(resolvedSubs)
    isLoadingMedia = false
    if (preferred == null && movie?.previewUrl.isNullOrBlank()) {
      playerError = "Stream unavailable right now."
    }
  }

  // Initial load for movie detail, streams, subtitles & recommendations
  LaunchedEffect(activeMovieId, localPlayUri) {
    if (!localPlayUri.isNullOrBlank()) {
      val matchedTask =
        StreamDownloadManager.queryAllDownloads(context).firstOrNull {
          it.localUri == localPlayUri
        }
      offlineTaskMeta = matchedTask
      if (matchedTask != null) {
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
              localUri = localPlayUri,
              relativePath = matchedTask.relativePath,
              title = matchedTask.title,
            )
          if (resumed != null && !resumed.isFinished && resumed.positionMs > 0L) {
            pendingSeekMs = resumed.positionMs
          }
        }
        if (movie == null && matchedTask.displayArtworkUrl.isNotBlank()) {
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
              previewUrl = localPlayUri,
              synopsis = "Downloaded offline in Decan Movie.",
              runtimeMinutes = 0,
              contentRating = "",
              mediaType = matchedTask.mediaType,
              sourceProvider = "Offline",
            )
        }
      }

      val targetTitle = localTitle?.takeIf { it.isNotBlank() } ?: movie?.title.orEmpty()
      val discovered =
        StreamDownloadManager.findOfflineSubtitlesForMedia(
          context = context,
          localUri = localPlayUri,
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
    localPlayUri?.takeIf { it.isNotBlank() } ?: activeStream?.url ?: movie?.previewUrl
  val playbackHeaders =
    if (!localPlayUri.isNullOrBlank()) emptyMap() else activeStream?.headers.orEmpty()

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
    val sid = movie?.subjectId.orEmpty()
    if (sid.isBlank()) return
    selectedSeason = newSeason
    selectedEpisode = newEpisode
    pendingSeekMs = 0L
    currentPositionMs = 0L
    scope.launch { resolveEpisodeOrMovieStreams(sid, newSeason, newEpisode, movie?.detailPath) }
  }

  fun goToNextEpisode() {
    val currentSeasonObj = seasons.firstOrNull { it.season == selectedSeason }
    if (currentSeasonObj != null) {
      if (selectedEpisode < currentSeasonObj.episodeCount) {
        switchToEpisode(selectedSeason, selectedEpisode + 1)
      } else {
        val nextSeason = seasons.firstOrNull { it.season > selectedSeason }
        if (nextSeason != null) {
          switchToEpisode(nextSeason.season, 1)
        } else if (localPlayUri.isNullOrBlank()) {
          upNextQueue.firstOrNull()?.let { nextItem ->
            switchToMovieInPlayer(nextItem.id, pushCurrentToHistory = true)
          }
        }
      }
    } else if (localPlayUri.isNullOrBlank()) {
      upNextQueue.firstOrNull()?.let { nextItem ->
        switchToMovieInPlayer(nextItem.id, pushCurrentToHistory = true)
      }
    }
  }

  fun goToPreviousEpisode() {
    val currentSeasonObj = seasons.firstOrNull { it.season == selectedSeason }
    if (currentSeasonObj != null && selectedEpisode > 1) {
      switchToEpisode(selectedSeason, selectedEpisode - 1)
    } else {
      val prevSeason = seasons.lastOrNull { it.season < selectedSeason }
      if (prevSeason != null) {
        switchToEpisode(prevSeason.season, prevSeason.episodeCount)
      } else if (localPlayUri.isNullOrBlank() && movieHistoryStack.isNotEmpty()) {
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

    val httpFactory =
      DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).apply {
        if (playbackHeaders.isNotEmpty()) setDefaultRequestProperties(playbackHeaders)
      }
    val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
    val player =
      ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .build()

    player.volume = if (isMuted) 0f else volume
    player.playbackParameters = PlaybackParameters(playbackSpeed)
    player.addListener(
      object : Player.Listener {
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
                player.seekTo(pendingSeekMs)
                currentPositionMs = pendingSeekMs
                pendingSeekMs = 0L
              }
            }
            Player.STATE_ENDED -> {
              isPlaying = false
              val completedDuration =
                durationMs.coerceAtLeast(player.duration.coerceAtLeast(0L)).coerceAtLeast(15_000L)
              durationMs = completedDuration
              currentPositionMs = completedDuration
              persistWatchProgress(completedDuration, completedDuration)
              val canAutoAdvance =
                appSettings.autoPlayNextEpisode &&
                  (seasons.isNotEmpty() || (localPlayUri.isNullOrBlank() && upNextQueue.isNotEmpty()))
              if (canAutoAdvance) goToNextEpisode()
              else controlsVisible = true
            }
            Player.STATE_IDLE -> isBuffering = false
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          isBuffering = false
          isPlaying = false
          playerError = "Playback unavailable on this stream. Try switching quality."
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

  LaunchedEffect(exoPlayer, isPlaying) {
    var tickCount = 0
    while (true) {
      val player = exoPlayer
      if (player != null) {
        bufferedFraction = (player.bufferedPercentage / 100f).coerceIn(0f, 1f)
        if (player.isPlaying) {
          currentPositionMs = player.currentPosition.coerceAtLeast(0L)
          if (durationMs <= 0L) durationMs = player.duration.coerceAtLeast(0L)
          tickCount++
          if (tickCount % 12 == 0 && currentPositionMs >= 2_000L) {
            persistWatchProgress(currentPositionMs, durationMs)
          }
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

  val displayTitle = localTitle?.takeIf { it.isNotBlank() } ?: movie?.title ?: "Decan Theater"
  val episodeBadge =
    if (selectedSeason > 0 && selectedEpisode > 0) "S${selectedSeason} E${selectedEpisode}" else null

  val currentSeasonObjForNext = seasons.firstOrNull { it.season == selectedSeason }
  val hasNextEpInSeries =
    seasons.isNotEmpty() &&
      ((currentSeasonObjForNext != null && selectedEpisode < currentSeasonObjForNext.episodeCount) ||
        seasons.any { it.season > selectedSeason })
  val hasNextQueuedItem = hasNextEpInSeries || (localPlayUri.isNullOrBlank() && upNextQueue.isNotEmpty())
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
    seasons.isNotEmpty() ||
      (localPlayUri.isNullOrBlank() && movieHistoryStack.isNotEmpty()) ||
      currentPositionMs > 2000L
  val canGoNext =
    seasons.isNotEmpty() || (localPlayUri.isNullOrBlank() && upNextQueue.isNotEmpty())

  val streamOnlyNoDownload =
    movie != null &&
      localPlayUri.isNullOrBlank() &&
      seasons.isEmpty() &&
      streams.isNotEmpty() &&
      streams.none { it.isPlayableDirect }
  val canDownloadStreams =
    movie != null && localPlayUri.isNullOrBlank() && !streamOnlyNoDownload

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
          onToggleControls = { controlsVisible = !controlsVisible },
          onDoubleTapSeek = { delta ->
            seekTo(currentPositionMs + delta)
            seekFeedbackText = if (delta < 0) "-10s" else "+10s"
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
          onGestureDragEnd = { gestureHudType = null },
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
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val sid = movie?.subjectId.orEmpty()
            if (sid.isNotBlank()) {
              FilledTonalButton(
                onClick = {
                  scope.launch {
                    resolveEpisodeOrMovieStreams(sid, selectedSeason, selectedEpisode, movie?.detailPath)
                  }
                }
              ) { Text("Retry") }
            }
            if (streams.isNotEmpty()) {
              FilledTonalButton(onClick = { showSettingsSheet = true }) { Text("Switch Quality") }
            }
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
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = displayTitle,
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
            val metaParts =
              listOfNotNull(
                episodeBadge,
                currentMovie?.releaseYear?.takeIf { it.isNotBlank() },
                currentMovie?.genre?.takeIf { it.isNotBlank() },
                currentMovie?.imdbRating?.let { "IMDb $it" },
              )
            if (metaParts.isNotEmpty()) {
              Text(
                text = metaParts.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            val activeSavedEntry =
              remember(savedLibraryMap, currentMovie, savedEntry, activeMovieId) {
                currentMovie?.let { cm ->
                  savedLibraryMap[cm.id] ?: savedLibraryMap[Movie.sanitizeId(cm.id)]
                } ?: (if (activeMovieId == movieId) savedEntry else null)
              }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                OutlinedButton(
                  onClick = { goToPreviousEpisode() },
                  enabled = canGoPrevious,
                  shape = MaterialTheme.shapes.large,
                  modifier = Modifier.testTag("player_quick_prev_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous stream",
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Prev")
                }
              }
              item {
                FilledTonalButton(
                  onClick = { goToNextEpisode() },
                  enabled = canGoNext,
                  shape = MaterialTheme.shapes.large,
                  modifier = Modifier.testTag("player_quick_next_button"),
                ) {
                  Text("Next")
                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next stream",
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
              item {
                FilledTonalButton(
                  onClick = { showSettingsSheet = true },
                  shape = MaterialTheme.shapes.large,
                ) {
                  Icon(imageVector = Icons.Filled.Hd, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(activeStream?.quality ?: "Quality")
                }
              }
              item {
                FilledTonalButton(
                  onClick = { showSubtitleSheet = true },
                  shape = MaterialTheme.shapes.large,
                ) {
                  Icon(
                    imageVector = Icons.Filled.ClosedCaption,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(activeSubtitle?.language ?: "CC (${subtitles.size})")
                }
              }
              item {
                FilledTonalButton(
                  onClick = { toggleMute() },
                  shape = MaterialTheme.shapes.large,
                ) {
                  Icon(
                    imageVector =
                      if (isMuted) Icons.AutoMirrored.Filled.VolumeOff
                      else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(if (isMuted) "Muted" else "${(volume * 100f).roundToInt()}%")
                }
              }
              if (currentMovie != null && localPlayUri.isNullOrBlank()) {
                item {
                  FilledTonalButton(
                    onClick = { showBatchDownloadSheet = true },
                    enabled = !streamOnlyNoDownload,
                    shape = MaterialTheme.shapes.large,
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Download,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      when {
                        streamOnlyNoDownload -> "Stream-Only"
                        seasons.isNotEmpty() -> "Batch Download"
                        else -> "Download"
                      }
                    )
                  }
                }
                item {
                  OutlinedButton(
                    onClick = { onToggleWatchlist(currentMovie) },
                    shape = MaterialTheme.shapes.large,
                  ) {
                    Icon(
                      imageVector =
                        if (activeSavedEntry != null) Icons.Filled.Bookmark
                        else Icons.Filled.BookmarkAdd,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (activeSavedEntry != null) "Saved" else "Watchlist")
                  }
                }
                item {
                  OutlinedButton(
                    onClick = {
                      val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                          type = "text/plain"
                          putExtra(Intent.EXTRA_TEXT, "Watching \"$displayTitle\" on Decan Movie!")
                        }
                      context.startActivity(Intent.createChooser(shareIntent, "Share"))
                    },
                    shape = MaterialTheme.shapes.large,
                  ) {
                    Icon(imageVector = Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
                  }
                }
              }
            }
          }
        }

        if (seasons.isNotEmpty()) {
          item {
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
            )
          }
        }

        if (dubs.isNotEmpty()) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "Audio Dubs",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(dubs, key = { it.subjectId }) { dub ->
                  FilterChip(
                    selected = dub.subjectId == currentMovie?.subjectId,
                    onClick = {
                      switchToMovieInPlayer(
                        targetId = "mbox_${dub.subjectId}",
                        pushCurrentToHistory = true,
                      )
                    },
                    label = { Text(dub.langName) },
                  )
                }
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
            recommendations.chunked(2),
            key = { row -> "rec_row_${row.joinToString("_") { it.id }}" },
          ) { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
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
              if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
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
      onDismiss = { showSettingsSheet = false },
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
