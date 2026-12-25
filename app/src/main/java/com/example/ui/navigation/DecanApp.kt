package com.example.ui.navigation

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.LocalMovies
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.LocalMovies
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.NotificationDeepLink
import com.example.R
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.admin.AdminRepository
import com.example.data.backup.BackupExportImportManager
import com.example.data.backup.BackupPayload
import com.example.data.cache.MediaResourceCacheManager
import com.example.data.download.StreamDownloadManager
import com.example.data.firebase.FirestoreClientProvider
import com.example.data.firebase.MovieLibraryRepository
import com.example.data.model.DramaExperienceDetector
import com.example.data.model.Movie
import com.example.data.model.SavedMovieEntry
import com.example.data.model.UserProfile
import com.example.data.model.WatchStatus
import com.example.data.remote.MovieCatalogRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.AppSettingsRepository
import com.example.data.settings.LocalLibraryStore
import com.example.data.settings.PlaybackProgressStore
import com.example.data.admin.AdminAccess
import com.example.notifications.DecanNotificationManager
import com.example.util.UrlValidator
import com.example.ui.components.CinemaSplashOverlay
import com.example.ui.components.NotificationCenterSheet
import com.example.ui.screens.AdminConsoleScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HelpAndSupportScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MediaPlayerScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VerticalDramaPlayerScreen
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralRose
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.VioletIndigo
import com.example.ui.viewmodel.DiscoverViewModel
import com.example.ui.viewmodel.LibraryFilter
import com.example.ui.viewmodel.LibraryUiState
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.SearchViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class TopTab(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val accentColor: Color,
) {
  DISCOVER("discover", R.string.nav_discover, Icons.Filled.LocalMovies, Icons.Outlined.LocalMovies, MintEmerald),
  SEARCH("search", R.string.nav_search, Icons.Filled.Search, Icons.Outlined.Search, CobaltBlue),
  DOWNLOADS("downloads", R.string.nav_downloads, Icons.Filled.DownloadForOffline, Icons.Outlined.DownloadForOffline, AmberGold),
  LIBRARY("library", R.string.nav_library, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks, CoralRose),
  SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, VioletIndigo),
}

private const val ROUTE_DETAIL = "detail/{movieId}"
private const val ROUTE_PLAYER =
  "player?movieId={movieId}&se={se}&ep={ep}&pos={pos}&localUri={localUri}&localTitle={localTitle}&seriesKey={seriesKey}&phoneFolderId={phoneFolderId}&safTreeUri={safTreeUri}&safDocId={safDocId}"
private const val ROUTE_DRAMA_PLAYER =
  "drama_player?movieId={movieId}&se={se}&ep={ep}&pos={pos}"
private const val ROUTE_ADMIN = "admin_console"
private const val ROUTE_HELP = "help_support"

private fun buildDetailRoute(movieId: String): String = "detail/${Uri.encode(movieId)}"

private fun buildPlayerRoute(
  movieId: String = "",
  season: Int = 0,
  episode: Int = 0,
  positionMs: Long = 0L,
  localUri: String = "",
  localTitle: String = "",
  seriesKey: String = "",
  phoneFolderId: String = "",
  safTreeUri: String = "",
  safDocId: String = "",
): String {
  return "player?movieId=${Uri.encode(movieId)}&se=$season&ep=$episode&pos=$positionMs&localUri=${Uri.encode(localUri)}&localTitle=${Uri.encode(localTitle)}&seriesKey=${Uri.encode(seriesKey)}&phoneFolderId=${Uri.encode(phoneFolderId)}&safTreeUri=${Uri.encode(safTreeUri)}&safDocId=${Uri.encode(safDocId)}"
}

private fun buildDramaPlayerRoute(
  movieId: String,
  season: Int = 1,
  episode: Int = 1,
  positionMs: Long = 0L,
): String {
  return "drama_player?movieId=${Uri.encode(movieId)}&se=${season.coerceAtLeast(1)}&ep=${episode.coerceAtLeast(1)}&pos=$positionMs"
}

@Composable
fun DecanApp(
  settingsRepository: AppSettingsRepository,
  pendingDeepLink: NotificationDeepLink? = null,
  onConsumedDeepLink: () -> Unit = {},
) {
  val context = LocalContext.current
  val isFirebaseReady = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
  val localLibraryStore = remember(context) { LocalLibraryStore(context) }
  val appSettings by settingsRepository.settings.collectAsStateWithLifecycle()

  if (!isFirebaseReady) {
    GuestDecanApp(
      isFirebaseConfigured = false,
      localLibraryStore = localLibraryStore,
      settingsRepository = settingsRepository,
      pendingDeepLink = pendingDeepLink,
      onConsumedDeepLink = onConsumedDeepLink,
      onAuthSuccess = {},
    )
    return
  }

  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

  LaunchedEffect(context) {
    runCatching { AdminRepository(context).loadContentSources() }
  }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  var showSplash by remember { mutableStateOf(true) }
  val user = currentUser
  Box(modifier = Modifier.fillMaxSize()) {
    when {
      user != null -> {
        key(user.uid) {
          AuthenticatedDecanApp(
            user = user,
            localLibraryStore = localLibraryStore,
            settingsRepository = settingsRepository,
            pendingDeepLink = pendingDeepLink,
            onConsumedDeepLink = onConsumedDeepLink,
          )
        }
      }
      appSettings.skippedSignIn -> {
        GuestDecanApp(
          isFirebaseConfigured = true,
          localLibraryStore = localLibraryStore,
          settingsRepository = settingsRepository,
          pendingDeepLink = pendingDeepLink,
          onConsumedDeepLink = onConsumedDeepLink,
          onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
      }
      else -> {
        AuthScreen(
          onAuthSuccess = { currentUser = Firebase.auth.currentUser },
          onSkipSignIn = { settingsRepository.setSkippedSignIn(true) },
        )
      }
    }
    CinemaSplashOverlay(
      visible = showSplash,
      onDismiss = { showSplash = false },
    )
  }
}

@Composable
private fun GuestDecanApp(
  isFirebaseConfigured: Boolean,
  localLibraryStore: LocalLibraryStore,
  settingsRepository: AppSettingsRepository,
  pendingDeepLink: NotificationDeepLink?,
  onConsumedDeepLink: () -> Unit,
  onAuthSuccess: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val catalogRepository = remember(context) {
    MovieCatalogRepository(
      snapshotPrefs =
        context.applicationContext.getSharedPreferences("decan_catalog_cache", Context.MODE_PRIVATE)
    )
  }
  val discoverViewModel: DiscoverViewModel =
    viewModel(
      key = "discover_guest",
      factory = viewModelFactory { initializer { DiscoverViewModel(catalogRepository) } },
    )
  val searchViewModel: SearchViewModel =
    viewModel(
      key = "search_guest",
      factory = viewModelFactory { initializer { SearchViewModel(catalogRepository, settingsRepository) } },
    )

  val localEntries by localLibraryStore.entries.collectAsStateWithLifecycle()
  var selectedLibraryFilter by remember { mutableStateOf(LibraryFilter.ALL) }
  val savedLibraryMap =
    remember(localEntries) {
      buildMap {
        localEntries.forEach { entry ->
          val keyId = entry.movieId.ifBlank { entry.id }
          if (keyId.isNotBlank()) {
            put(keyId, entry)
            put(Movie.sanitizeId(keyId), entry)
          }
        }
      }
    }

  val snackbarHostState = remember { SnackbarHostState() }
  fun notify(msg: String) {
    scope.launch { snackbarHostState.showSnackbar(msg) }
  }

  DecanMainShell(
    isFirebaseConfigured = isFirebaseConfigured,
    isSignedIn = false,
    userProfile = null,
    userDisplayName = "Guest Cinema",
    userEmail = null,
    userPhotoUrl = null,
    catalogRepository = catalogRepository,
    settingsRepository = settingsRepository,
    discoverViewModel = discoverViewModel,
    searchViewModel = searchViewModel,
    libraryState = LibraryUiState.Success(localEntries),
    savedLibraryMap = savedLibraryMap,
    selectedLibraryFilter = selectedLibraryFilter,
    isSavingLibrary = false,
    pendingDeepLink = pendingDeepLink,
    onConsumedDeepLink = onConsumedDeepLink,
    snackbarHostState = snackbarHostState,
    onNotify = ::notify,
    onSelectLibraryFilter = { selectedLibraryFilter = it },
    onToggleQuickWatchlist = { movie ->
      val existing = savedLibraryMap[movie.id] ?: savedLibraryMap[Movie.sanitizeId(movie.id)]
      notify(localLibraryStore.toggleQuickWatchlist(movie, existing))
    },
    onToggleFavorite = { entry ->
      notify(localLibraryStore.toggleFavorite(entry.toMovie(), entry))
    },
    onSaveEntryDetails = { movie, status, fav, rating, note ->
      notify(localLibraryStore.saveEntryDetails(movie, status, fav, rating, note))
    },
    onRemoveLibraryMovie = { movieId, title ->
      notify(localLibraryStore.removeMovie(movieId, title))
    },
    onRestoreBackup = { payload, store ->
      scope.launch {
        val summary =
          BackupExportImportManager.restoreBackup(
            payload = payload,
            settingsRepo = settingsRepository,
            progressStore = store,
            saveLibraryEntry = { entry ->
              localLibraryStore.saveEntryDetails(
                entry.toMovie(),
                entry.watchStatusEnum(),
                entry.favorite,
                entry.personalRating.toInt(),
                entry.personalNote.orEmpty(),
              )
            },
          )
        notify(
          "Restored ${summary.restoredLibraryItems} watchlist item(s) & ${summary.restoredProgressItems} progress item(s)"
        )
      }
    },
    onSignOut = null,
    onAuthSuccess = onAuthSuccess,
  )
}

@Composable
private fun AuthenticatedDecanApp(
  user: FirebaseUser,
  localLibraryStore: LocalLibraryStore,
  settingsRepository: AppSettingsRepository,
  pendingDeepLink: NotificationDeepLink?,
  onConsumedDeepLink: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val catalogRepository = remember(context) {
    MovieCatalogRepository(
      snapshotPrefs =
        context.applicationContext.getSharedPreferences("decan_catalog_cache", Context.MODE_PRIVATE)
    )
  }

  val discoverViewModel: DiscoverViewModel =
    viewModel(
      key = "discover_${user.uid}",
      factory = viewModelFactory { initializer { DiscoverViewModel(catalogRepository) } },
    )
  val searchViewModel: SearchViewModel =
    viewModel(
      key = "search_${user.uid}",
      factory = viewModelFactory { initializer { SearchViewModel(catalogRepository, settingsRepository) } },
    )
  val libraryViewModel: LibraryViewModel =
    viewModel(
      key = user.uid,
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val db = FirestoreClientProvider.getDatabase(app)
            LibraryViewModel(MovieLibraryRepository(db), user.uid)
          }
        },
    )

  LaunchedEffect(user.uid) {
    libraryViewModel.syncUserProfile(user)
    val guestEntries = localLibraryStore.entries.value
    if (guestEntries.isNotEmpty()) {
      libraryViewModel.importGuestEntries(guestEntries) { localLibraryStore.clearAll() }
    }
  }

  val libraryState by libraryViewModel.libraryState.collectAsStateWithLifecycle()
  val userProfile by libraryViewModel.userProfile.collectAsStateWithLifecycle()
  val selectedLibraryFilter by libraryViewModel.selectedFilter.collectAsStateWithLifecycle()
  val actionMessage by libraryViewModel.actionMessage.collectAsStateWithLifecycle()
  val isSaving by libraryViewModel.isSaving.collectAsStateWithLifecycle()
  val isSyncPending by libraryViewModel.isSyncPending.collectAsStateWithLifecycle()
  val isManualSyncing by libraryViewModel.isManualSyncing.collectAsStateWithLifecycle()

  val savedLibraryMap =
    remember(libraryState) {
      val list = (libraryState as? LibraryUiState.Success)?.entries.orEmpty()
      buildMap {
        list.forEach { entry ->
          val keyId = entry.movieId.ifBlank { entry.id }
          if (keyId.isNotBlank()) {
            put(keyId, entry)
            put(Movie.sanitizeId(keyId), entry)
          }
        }
      }
    }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(actionMessage) {
    val msg = actionMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      libraryViewModel.clearMessage()
    }
  }

  DecanMainShell(
    isFirebaseConfigured = true,
    isSignedIn = true,
    userProfile = userProfile,
    userDisplayName = user.displayName ?: "Cinema Viewer",
    userEmail = user.email.orEmpty(),
    userPhotoUrl = user.photoUrl?.toString(),
    catalogRepository = catalogRepository,
    settingsRepository = settingsRepository,
    discoverViewModel = discoverViewModel,
    searchViewModel = searchViewModel,
    libraryState = libraryState,
    savedLibraryMap = savedLibraryMap,
    selectedLibraryFilter = selectedLibraryFilter,
    isSavingLibrary = isSaving,
    isSyncPending = isSyncPending,
    isManualSyncing = isManualSyncing,
    onSyncBackupNow = libraryViewModel::syncBackupNow,
    pendingDeepLink = pendingDeepLink,
    onConsumedDeepLink = onConsumedDeepLink,
    snackbarHostState = snackbarHostState,
    onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
    onSelectLibraryFilter = libraryViewModel::selectFilter,
    onToggleQuickWatchlist = { movie ->
      val existing = savedLibraryMap[movie.id] ?: savedLibraryMap[Movie.sanitizeId(movie.id)]
      libraryViewModel.toggleQuickWatchlist(movie, existing)
    },
    onToggleFavorite = { entry ->
      libraryViewModel.toggleFavorite(entry.toMovie(), entry)
    },
    onSaveEntryDetails = libraryViewModel::saveEntryDetails,
    onRemoveLibraryMovie = libraryViewModel::removeMovie,
    onRestoreBackup = { payload, store ->
      libraryViewModel.restoreBackup(payload, settingsRepository, store)
    },
    onSignOut = {
      settingsRepository.setSkippedSignIn(false)
      signOut(
        credentialManager = credentialManager,
        scope = scope,
        context = context,
      )
    },
    onAuthSuccess = {},
  )
}

@Composable
private fun DecanMainShell(
  isFirebaseConfigured: Boolean,
  isSignedIn: Boolean,
  userProfile: UserProfile?,
  userDisplayName: String?,
  userEmail: String?,
  userPhotoUrl: String?,
  catalogRepository: MovieCatalogRepository,
  settingsRepository: AppSettingsRepository,
  discoverViewModel: DiscoverViewModel,
  searchViewModel: SearchViewModel,
  libraryState: LibraryUiState,
  savedLibraryMap: Map<String, SavedMovieEntry>,
  selectedLibraryFilter: LibraryFilter,
  isSavingLibrary: Boolean,
  isSyncPending: Boolean = false,
  isManualSyncing: Boolean = false,
  onSyncBackupNow: () -> Unit = {},
  pendingDeepLink: NotificationDeepLink?,
  onConsumedDeepLink: () -> Unit,
  snackbarHostState: SnackbarHostState,
  onNotify: (String) -> Unit,
  onSelectLibraryFilter: (LibraryFilter) -> Unit,
  onToggleQuickWatchlist: (Movie) -> Unit,
  onToggleFavorite: (SavedMovieEntry) -> Unit,
  onSaveEntryDetails: (Movie, WatchStatus, Boolean, Int, String) -> Unit,
  onRemoveLibraryMovie: (String, String) -> Unit,
  onRestoreBackup: (BackupPayload, PlaybackProgressStore) -> Unit = { _, _ -> },
  onSignOut: (() -> Unit)?,
  onAuthSuccess: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val adminRepo = remember(context) { AdminRepository(context) }
  val progressStore = remember(context) { PlaybackProgressStore(context) }

  val discoverState by discoverViewModel.uiState.collectAsStateWithLifecycle()
  val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
  val appSettings: AppSettings by settingsRepository.settings.collectAsStateWithLifecycle()
  val continueWatching by progressStore.items.collectAsStateWithLifecycle()
  val notifications by DecanNotificationManager.notifications.collectAsStateWithLifecycle()
  val unreadNotifications = remember(notifications) { notifications.count { !it.isRead } }

  // Hoist screen scroll/navigation states so pressing Back from Player restores exact folder, season & scroll
  val discoverListState = rememberLazyListState()
  val searchGridState = rememberLazyGridState()
  val offlineNavState = remember { OfflineLibraryNavState() }

  var showNotificationSheet by remember { mutableStateOf(false) }
  var helpInitialCategory by remember { mutableStateOf("Playback") }
  var helpInitialDescription by remember { mutableStateOf("") }

  val currentSettingsState by rememberUpdatedState(appSettings)

  // Listen for Android DownloadManager completion broadcasts for instant download alerts
  DisposableEffect(context) {
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
          if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
          val downloadId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
          if (downloadId <= 0L) return
          val task = StreamDownloadManager.queryDownloadById(context, downloadId) ?: return
          if (task.isCompleted) {
            DecanNotificationManager.notifyDownloadCompleted(
              context = context,
              downloadTitle = task.title,
              systemEnabled = currentSettingsState.enableDownloadNotifications,
            )
          }
        }
      }
    ContextCompat.registerReceiver(
      context,
      receiver,
      IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
      ContextCompat.RECEIVER_EXPORTED,
    )
    onDispose { runCatching { context.unregisterReceiver(receiver) } }
  }

  LaunchedEffect(Unit) {
    DecanNotificationManager.ensureInitialized(context)
  }

  // Trigger one rich cinema spotlight notification per day when live feed loads
  LaunchedEffect(discoverState.spotlight, appSettings.enableTrendingNotifications) {
    val spotlightMovie =
      discoverState.rankings.firstOrNull { it.posterUrl.isNotBlank() }
        ?: discoverState.spotlight.firstOrNull { it.posterUrl.isNotBlank() }
        ?: return@LaunchedEffect
    val prefs =
      context.applicationContext.getSharedPreferences("decan_promo_prefs", Context.MODE_PRIVATE)
    val todayBucket = System.currentTimeMillis() / (12L * 3600L * 1000L)
    val promoKey = "${todayBucket}_${spotlightMovie.id}"
    if (prefs.getString("last_promo_key", null) != promoKey) {
      prefs.edit().putString("last_promo_key", promoKey).apply()
      DecanNotificationManager.notifyTrendingPick(
        context = context,
        movieTitle = spotlightMovie.title,
        movieId = spotlightMovie.id,
        subtitle =
          listOfNotNull(
            spotlightMovie.genre.takeIf { it.isNotBlank() },
            spotlightMovie.releaseYear.takeIf { it.isNotBlank() },
            "Tap to watch in HD Theater Player",
          ).joinToString(" • "),
        systemEnabled = appSettings.enableTrendingNotifications,
        imageUrl = spotlightMovie.posterUrl,
      )
    }
  }

  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route
  val showTopLevelNav = TopTab.entries.any { it.route == currentRoute }

  fun navigateTopTab(tab: TopTab) {
    navController.navigate(tab.route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  // Handle Notification Deep-Links
  LaunchedEffect(pendingDeepLink) {
    val link = pendingDeepLink ?: return@LaunchedEffect
    if (!link.movieId.isNullOrBlank()) {
      navController.navigate(buildDetailRoute(link.movieId))
    } else if (!link.tab.isNullOrBlank()) {
      val tab = TopTab.entries.firstOrNull { it.route == link.tab }
      if (tab != null) navigateTopTab(tab)
    }
    onConsumedDeepLink()
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 840.dp

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (showTopLevelNav && !useNavRail) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(2.dp)
                  .background(
                    Brush.horizontalGradient(
                      colors = TopTab.entries.map { it.accentColor }
                    )
                  )
            )
            NavigationBar(
              containerColor = Color(0xFF10131A),
              tonalElevation = 4.dp,
              windowInsets = WindowInsets.navigationBars,
            ) {
              TopTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                val label = stringResource(tab.labelRes)
                val accent = tab.accentColor
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateTopTab(tab) },
                  icon = {
                    val iconNode: @Composable () -> Unit = {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                          Modifier.clip(RoundedCornerShape(8.dp))
                            .then(
                              if (selected) {
                                Modifier.background(accent.copy(alpha = 0.16f))
                                  .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                              } else {
                                Modifier
                              }
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                      ) {
                        Icon(
                          imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                          contentDescription = label,
                          tint = if (selected) accent else accent.copy(alpha = 0.62f),
                          modifier = Modifier.size(21.dp),
                        )
                      }
                    }
                    if (tab == TopTab.LIBRARY && unreadNotifications > 0) {
                      BadgedBox(
                        badge = {
                          Badge(
                            containerColor = CoralRose,
                            contentColor = Color.White,
                          ) {
                            Text(unreadNotifications.coerceAtMost(9).toString())
                          }
                        }
                      ) {
                        iconNode()
                      }
                    } else {
                      iconNode()
                    }
                  },
                  label = {
                    Text(
                      text = label,
                      style =
                        MaterialTheme.typography.labelMedium.copy(
                          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = accent,
                      selectedTextColor = accent,
                      indicatorColor = Color.Transparent,
                      unselectedIconColor = accent.copy(alpha = 0.62f),
                      unselectedTextColor = Color(0xFF94A0B4),
                    ),
                  modifier = Modifier.testTag("nav_tab_${tab.route}"),
                )
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (showTopLevelNav && useNavRail) {
          Row(modifier = Modifier.fillMaxHeight()) {
            NavigationRail(
              containerColor = Color(0xFF10131A),
              modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
            ) {
              Spacer(modifier = Modifier.height(8.dp))
              TopTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                val label = stringResource(tab.labelRes)
                val accent = tab.accentColor
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateTopTab(tab) },
                  icon = {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier =
                        Modifier.clip(RoundedCornerShape(8.dp))
                          .then(
                            if (selected) {
                              Modifier.background(accent.copy(alpha = 0.18f))
                                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            } else {
                              Modifier
                            }
                          )
                          .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                      Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = label,
                        tint = if (selected) accent else accent.copy(alpha = 0.65f),
                      )
                    }
                  },
                  label = {
                    Text(
                      text = label,
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                  },
                  colors =
                    NavigationRailItemDefaults.colors(
                      selectedIconColor = accent,
                      selectedTextColor = accent,
                      indicatorColor = Color.Transparent,
                      unselectedIconColor = accent.copy(alpha = 0.65f),
                      unselectedTextColor = Color(0xFF94A0B4),
                    ),
                  modifier = Modifier.testTag("rail_tab_${tab.route}"),
                )
              }
            }
            Box(
              modifier =
                Modifier.fillMaxHeight()
                  .width(2.dp)
                  .background(
                    Brush.verticalGradient(
                      colors = TopTab.entries.map { it.accentColor }
                    )
                  )
            )
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
          fun openDirectStream(targetMovie: com.example.data.model.Movie) {
            val isSeries =
              targetMovie.mediaType.equals("Series", ignoreCase = true) ||
                targetMovie.mediaType.equals("Anime", ignoreCase = true) ||
                targetMovie.mediaType.equals("Drama", ignoreCase = true)
            if (DramaExperienceDetector.isEpisodicDrama(targetMovie)) {
              navController.navigate(
                buildDramaPlayerRoute(movieId = targetMovie.id, season = 1, episode = 1)
              )
            } else {
              navController.navigate(
                buildPlayerRoute(
                  movieId = targetMovie.id,
                  season = if (isSeries) 1 else 0,
                  episode = if (isSeries) 1 else 0,
                )
              )
            }
          }

          fun openContinueWatching(cw: com.example.data.settings.ContinueWatchingEntry) {
            if (cw.localUri.isNotBlank()) {
              navController.navigate(
                buildPlayerRoute(
                  movieId = cw.movieId,
                  season = cw.season,
                  episode = cw.episode,
                  positionMs = cw.positionMs,
                  localUri = cw.localUri,
                  localTitle = cw.title,
                )
              )
            } else {
              val cachedMovie = catalogRepository.getCachedMovie(cw.movieId)
              val isDrama =
                DramaExperienceDetector.isEpisodicDrama(cachedMovie) ||
                  cw.mediaType.equals("Drama", ignoreCase = true)
              if (isDrama && cw.season > 0 && cw.episode > 0) {
                navController.navigate(
                  buildDramaPlayerRoute(
                    movieId = cw.movieId,
                    season = cw.season,
                    episode = cw.episode,
                    positionMs = cw.positionMs,
                  )
                )
              } else {
                navController.navigate(
                  buildPlayerRoute(
                    movieId = cw.movieId,
                    season = cw.season,
                    episode = cw.episode,
                    positionMs = cw.positionMs,
                  )
                )
              }
            }
          }

          NavHost(
            navController = navController,
            startDestination = TopTab.DISCOVER.route,
          ) {
            composable(TopTab.DISCOVER.route) {
              DiscoverScreen(
                uiState = discoverState,
                savedLibraryMap = savedLibraryMap,
                continueWatching = continueWatching,
                unreadNotifications = unreadNotifications,
                reducedMotion = appSettings.reducedMotion,
                listState = discoverListState,
                onRefresh = discoverViewModel::refreshCatalog,
                onSelectMediaFilter = discoverViewModel::selectMediaFilter,
                onSelectGenre = discoverViewModel::selectGenre,
                onSelectCategorySort = discoverViewModel::selectCategorySort,
                onSelectAnimeGenre = discoverViewModel::selectAnimeGenre,
                onSelectAnimeSort = discoverViewModel::selectAnimeSort,
                onOpenMovie = { movie -> openDirectStream(movie) },
                onPlayMovie = { movie -> openDirectStream(movie) },
                onResumeWatching = ::openContinueWatching,
                onMarkContinueWatchingWatched = { cw ->
                  progressStore.markAsWatched(
                    movieId = cw.movieId,
                    title = cw.title,
                    season = cw.season,
                    episode = cw.episode,
                    localUri = cw.localUri,
                  )
                  onNotify("Marked \"${cw.title}\" watched")
                },
                onRemoveContinueWatching = progressStore::removeProgress,
                onToggleWatchlist = onToggleQuickWatchlist,
                onLoadMore = discoverViewModel::loadMoreForActiveFilter,
                onOpenDownloads = { navigateTopTab(TopTab.DOWNLOADS) },
                onOpenNotifications = { showNotificationSheet = true },
                onOpenSettings = { navigateTopTab(TopTab.SETTINGS) },
                onOpenSearch = { navigateTopTab(TopTab.SEARCH) },
                likedMovieIds = appSettings.likedMovieIds,
                onToggleLike = { movie ->
                  val liked = settingsRepository.toggleLikedMovieId(movie.id)
                  if (isSignedIn && isFirebaseConfigured) {
                    Firebase.auth.currentUser?.uid?.let { uid ->
                      scope.launch { adminRepo.toggleMovieLike(uid, movie.id, liked) }
                    }
                  }
                  onNotify(if (liked) "Liked ${movie.title}" else "Removed like")
                },
                onReportIssue = { movie ->
                  helpInitialCategory = "Playback"
                  helpInitialDescription = "Issue with ${movie.title} (${movie.releaseYear}): "
                  navController.navigate(ROUTE_HELP)
                },
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
              )
            }

            composable(TopTab.SEARCH.route) {
              SearchScreen(
                uiState = searchState,
                savedLibraryMap = savedLibraryMap,
                onQueryChange = searchViewModel::onQueryChange,
                onSubmitSearch = searchViewModel::submitSearch,
                onSubmitKeyword = searchViewModel::submitKeyword,
                onSelectSuggestion = { sug ->
                  val sugId = "mbox_${sug.subjectId}"
                  val cached = catalogRepository.getCachedMovie(sugId)
                  if (cached != null) {
                    openDirectStream(cached)
                  } else {
                    navController.navigate(buildPlayerRoute(movieId = sugId))
                  }
                },
                onSelectGenre = searchViewModel::selectGenre,
                onSelectSort = searchViewModel::selectSortOption,
                onSelectMediaType = searchViewModel::selectMediaTypeFilter,
                onSelectYearFilter = searchViewModel::selectYearFilter,
                onSelectMinRating = searchViewModel::selectMinRating,
                onRemoveRecentSearch = searchViewModel::removeRecentSearch,
                onClearRecentSearches = searchViewModel::clearRecentSearches,
                onResetAllFilters = searchViewModel::resetAllFilters,
                onOpenMovie = { movie -> openDirectStream(movie) },
                onToggleWatchlist = onToggleQuickWatchlist,
                gridState = searchGridState,
                likedMovieIds = appSettings.likedMovieIds,
                onToggleLike = { movie ->
                  val liked = settingsRepository.toggleLikedMovieId(movie.id)
                  if (isSignedIn && isFirebaseConfigured) {
                    Firebase.auth.currentUser?.uid?.let { uid ->
                      scope.launch { adminRepo.toggleMovieLike(uid, movie.id, liked) }
                    }
                  }
                  onNotify(if (liked) "Liked ${movie.title}" else "Removed like")
                },
                onReportIssue = { movie ->
                  helpInitialCategory = "Playback"
                  helpInitialDescription = "Issue with ${movie.title} (${movie.releaseYear}): "
                  navController.navigate(ROUTE_HELP)
                },
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
              )
            }

            composable(TopTab.DOWNLOADS.route) {
              val forYouRecommendations =
                remember(discoverState.rankings, discoverState.allMovies) {
                  (discoverState.rankings + discoverState.allMovies).distinctBy { it.id }.take(12)
                }
              DownloadsScreen(
                storageLocation = appSettings.storageLocation,
                allowMeteredDownloads = appSettings.allowMeteredDownloads,
                downloadMode = appSettings.downloadMode,
                progressStore = progressStore,
                navState = offlineNavState,
                onChangeStorageLocation = settingsRepository::setStorageLocation,
                onSetAllowMeteredDownloads = settingsRepository::setAllowMeteredDownloads,
                onSetDownloadMode = settingsRepository::setDownloadMode,
                onPlayLocalFile = { localUri, title ->
                  navController.navigate(buildPlayerRoute(localUri = localUri, localTitle = title))
                },
                onPlayDownloadedTask = { task, resumeMs, seriesKey ->
                  navController.navigate(
                    buildPlayerRoute(
                      movieId = task.movieId,
                      season = task.seasonNumber,
                      episode = task.episodeNumber,
                      positionMs = resumeMs,
                      localUri = task.localUri.orEmpty(),
                      localTitle = task.title,
                      seriesKey = seriesKey.orEmpty(),
                    )
                  )
                },
                onPlayPhoneVideo = { video, resumeMs, _ ->
                  val safLast = offlineNavState.safBreadcrumbs.lastOrNull()
                  navController.navigate(
                    buildPlayerRoute(
                      positionMs = resumeMs,
                      localUri = video.contentUri,
                      localTitle = video.title,
                      phoneFolderId = if (safLast == null) offlineNavState.activePhoneFolderId.orEmpty() else "",
                      safTreeUri = safLast?.treeUri.orEmpty(),
                      safDocId = safLast?.documentId.orEmpty(),
                    )
                  )
                },
                onExploreMovies = { navigateTopTab(TopTab.DISCOVER) },
                onNotify = onNotify,
                forYouMovies = forYouRecommendations,
                onOpenForYouMovie = { movie -> openDirectStream(movie) },
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
              )
            }

            composable(TopTab.LIBRARY.route) {
              LibraryScreen(
                libraryState = libraryState,
                userProfile = userProfile,
                userDisplayName = userDisplayName ?: "Cinema Viewer",
                userEmail = userEmail.orEmpty(),
                userPhotoUrl = userPhotoUrl,
                isGuestMode = !isSignedIn,
                isFirebaseConfigured = isFirebaseConfigured,
                isSyncPending = isSyncPending,
                isManualSyncing = isManualSyncing,
                selectedFilter = selectedLibraryFilter,
                onSelectFilter = onSelectLibraryFilter,
                onOpenMovie = { entry ->
                  val entryMovieId = entry.movieId.ifBlank { entry.id }
                  val target = catalogRepository.getCachedMovie(entryMovieId) ?: entry.toMovie()
                  openDirectStream(target)
                },
                onToggleFavorite = onToggleFavorite,
                onRemoveEntry = { entry ->
                  onRemoveLibraryMovie(entry.movieId.ifBlank { entry.id }, entry.title)
                },
                onExploreMovies = { navigateTopTab(TopTab.DISCOVER) },
                onSyncBackupNow = onSyncBackupNow,
                onSignOut = { onSignOut?.invoke() },
                onAuthSuccess = onAuthSuccess,
                onAuthError = onNotify,
                continueWatching = continueWatching,
                unreadNotifications = unreadNotifications,
                onResumeContinueWatching = ::openContinueWatching,
                onOpenNotifications = { showNotificationSheet = true },
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
              )
            }

            composable(TopTab.SETTINGS.route) {
              val libraryEntries = (libraryState as? LibraryUiState.Success)?.entries.orEmpty()
              val watchlistCount = libraryEntries.size
              val likesCount = libraryEntries.count { it.favorite }
              SettingsScreen(
                appSettings = appSettings,
                isFirebaseConfigured = isFirebaseConfigured,
                isSignedIn = isSignedIn,
                userDisplayName = userDisplayName,
                userEmail = userEmail,
                userPhotoUrl = userPhotoUrl,
                isSyncPending = isSyncPending,
                isManualSyncing = isManualSyncing,
                savedWatchlistCount = watchlistCount,
                savedLikesCount = likesCount,
                continueWatching = continueWatching,
                unreadNotifications = unreadNotifications,
                onOpenLibraryFilter = { filter ->
                  onSelectLibraryFilter(filter)
                  navigateTopTab(TopTab.LIBRARY)
                },
                onResumeContinueWatching = ::openContinueWatching,
                onOpenNotifications = { showNotificationSheet = true },
                onSyncBackupNow = onSyncBackupNow,
                onSignOut = onSignOut,
                onAuthSuccess = onAuthSuccess,
                onSetThemeMode = settingsRepository::setThemeMode,
                onSetPreferredQuality = settingsRepository::setPreferredQuality,
                onSetAutoPlayNext = settingsRepository::setAutoPlayNextEpisode,
                onSetAutoLoadSubtitles = settingsRepository::setAutoLoadSubtitles,
                onSetDefaultPlaybackSpeed = settingsRepository::setDefaultPlaybackSpeed,
                onSetAllowMeteredDownloads = settingsRepository::setAllowMeteredDownloads,
                onSetAllowRoamingDownloads = settingsRepository::setAllowRoamingDownloads,
                onSetDownloadMode = settingsRepository::setDownloadMode,
                onSetIncludeSubtitlesInBatch = settingsRepository::setIncludeSubtitlesInBatch,
                onSetStorageLocation = settingsRepository::setStorageLocation,
                onSetCacheBudgetMb = { budgetMb ->
                  settingsRepository.setCacheBudgetMb(budgetMb)
                  MediaResourceCacheManager.installCoilImageLoader(
                    context = context,
                    budgetMb = budgetMb,
                    forceReinstall = true,
                  )
                },
                onClearCaches = {
                  MediaResourceCacheManager.clearAllCaches(context)
                  catalogRepository.clearCachedCatalog()
                  onNotify("Cleared image & catalog caches")
                },
                onSetReducedMotion = settingsRepository::setReducedMotion,
                onExportBackupJson = {
                  BackupExportImportManager.serializeBackup(libraryEntries, continueWatching, appSettings)
                },
                onImportBackupJson = { rawJson ->
                  BackupExportImportManager.parseBackup(rawJson)
                    .onSuccess { payload -> onRestoreBackup(payload, progressStore) }
                    .onFailure { err -> onNotify(err.message ?: "Invalid backup JSON file") }
                },
                onSetEnableDownloadNotifications = settingsRepository::setEnableDownloadNotifications,
                onSetEnableTrendingNotifications = settingsRepository::setEnableTrendingNotifications,
                onSendTestNotification = {
                  val topPick =
                    discoverState.rankings.firstOrNull { it.posterUrl.isNotBlank() }
                      ?: discoverState.rankings.firstOrNull()
                      ?: discoverState.spotlight.firstOrNull()
                  if (topPick != null) {
                    DecanNotificationManager.notifyTrendingPick(
                      context = context,
                      movieTitle = topPick.title,
                      movieId = topPick.id,
                      subtitle =
                        "${topPick.genre} • ${topPick.releaseYear} — Watch in HD Theater Player now.",
                      systemEnabled = appSettings.enableTrendingNotifications,
                      imageUrl = topPick.posterUrl,
                    )
                    onNotify("Sent alert for ${topPick.title}")
                  } else {
                    DecanNotificationManager.notifyTrendingPick(
                      context = context,
                      movieTitle = "Decan Cinema Spotlight",
                      movieId = "",
                      subtitle = "Notifications are active for downloads and top picks.",
                      systemEnabled = appSettings.enableTrendingNotifications,
                    )
                    onNotify("Sent test cinema alert")
                  }
                },
                onNotify = onNotify,
                isAdmin =
                  isSignedIn &&
                    AdminAccess.isAdmin(
                      if (isFirebaseConfigured) Firebase.auth.currentUser else null
                    ),
                onOpenAdminConsole = { navController.navigate(ROUTE_ADMIN) },
                onOpenHelpSupport = {
                  helpInitialCategory = "Playback"
                  helpInitialDescription = ""
                  navController.navigate(ROUTE_HELP)
                },
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
              )
            }

            composable(
              route = ROUTE_DETAIL,
              arguments = listOf(navArgument("movieId") { type = NavType.StringType }),
            ) { entry ->
              val movieId = Uri.decode(entry.arguments?.getString("movieId").orEmpty())
              MovieDetailScreen(
                movieId = movieId,
                savedEntry = savedLibraryMap[movieId] ?: savedLibraryMap[Movie.sanitizeId(movieId)],
                savedLibraryMap = savedLibraryMap,
                catalogRepository = catalogRepository,
                allowMeteredDownloads = appSettings.allowMeteredDownloads,
                allowRoamingDownloads = appSettings.allowRoamingDownloads,
                likedMovieIds = appSettings.likedMovieIds,
                onToggleLocalLike = settingsRepository::toggleLikedMovieId,
                onOpenHelpBugReport = { category, prefill ->
                  helpInitialCategory = category
                  helpInitialDescription = prefill
                  navController.navigate(ROUTE_HELP)
                },
                includeSubtitlesInBatch = appSettings.includeSubtitlesInBatch,
                storageLocation = appSettings.storageLocation,
                onChangeStorageLocation = settingsRepository::setStorageLocation,
                notifyDownloads = appSettings.enableDownloadNotifications,
                isSaving = isSavingLibrary,
                onBack = { navController.popBackStack() },
                onSwitchSubject = { targetId ->
                  navController.navigate(buildDetailRoute(targetId)) {
                    popUpTo(buildDetailRoute(movieId)) { inclusive = true }
                  }
                },
                onOpenPlayer = { movie, se, ep ->
                  navController.navigate(
                    buildPlayerRoute(movieId = movie.id, season = se, episode = ep)
                  )
                },
                onOpenDramaPlayer = { movie, se, ep ->
                  navController.navigate(
                    buildDramaPlayerRoute(movieId = movie.id, season = se, episode = ep)
                  )
                },
                onOpenMovie = { rec -> openDirectStream(rec) },
                onToggleQuickWatchlist = onToggleQuickWatchlist,
                onNotify = onNotify,
                onSaveEntry = onSaveEntryDetails,
                onRemoveEntry = { id, title ->
                  onRemoveLibraryMovie(id, title)
                  navController.popBackStack()
                },
              )
            }

            composable(
              route = ROUTE_PLAYER,
              arguments =
                listOf(
                  navArgument("movieId") {
                    type = NavType.StringType
                    defaultValue = ""
                  },
                  navArgument("se") {
                    type = NavType.IntType
                    defaultValue = 0
                  },
                  navArgument("ep") {
                    type = NavType.IntType
                    defaultValue = 0
                  },
                  navArgument("pos") {
                    type = NavType.LongType
                    defaultValue = 0L
                  },
                  navArgument("localUri") {
                    type = NavType.StringType
                    defaultValue = ""
                  },
                  navArgument("localTitle") {
                    type = NavType.StringType
                    defaultValue = ""
                  },
                  navArgument("seriesKey") {
                    type = NavType.StringType
                    defaultValue = ""
                  },
                  navArgument("phoneFolderId") {
                    type = NavType.StringType
                    defaultValue = ""
                  },
                  navArgument("safTreeUri") {
                    type = NavType.StringType
                    defaultValue = ""
                  },
                  navArgument("safDocId") {
                    type = NavType.StringType
                    defaultValue = ""
                  },
                ),
            ) { entry ->
              val rawMovieId = entry.arguments?.getString("movieId").orEmpty()
              val se = entry.arguments?.getInt("se") ?: 0
              val ep = entry.arguments?.getInt("ep") ?: 0
              val pos = entry.arguments?.getLong("pos") ?: 0L
              val rawLocalUri = entry.arguments?.getString("localUri").orEmpty()
              val rawLocalTitle = entry.arguments?.getString("localTitle").orEmpty()
              val rawSeriesKey = entry.arguments?.getString("seriesKey").orEmpty()
              val rawPhoneFolderId = entry.arguments?.getString("phoneFolderId").orEmpty()
              val rawSafTreeUri = entry.arguments?.getString("safTreeUri").orEmpty()
              val rawSafDocId = entry.arguments?.getString("safDocId").orEmpty()

              val decodedMovieId = remember(rawMovieId) { Uri.decode(rawMovieId) }
              val decodedLocalUri =
                remember(rawLocalUri) { Uri.decode(rawLocalUri).takeIf { it.isNotBlank() } }
              val decodedLocalTitle =
                remember(rawLocalTitle) { Uri.decode(rawLocalTitle).takeIf { it.isNotBlank() } }
              val decodedSeriesKey = remember(rawSeriesKey) { Uri.decode(rawSeriesKey) }
              val decodedPhoneFolderId = remember(rawPhoneFolderId) { Uri.decode(rawPhoneFolderId) }
              val decodedSafTreeUri = remember(rawSafTreeUri) { Uri.decode(rawSafTreeUri) }
              val decodedSafDocId = remember(rawSafDocId) { Uri.decode(rawSafDocId) }

              MediaPlayerScreen(
                movieId = decodedMovieId,
                initialSeason = se,
                initialEpisode = ep,
                initialPositionMs = pos,
                localPlayUri = decodedLocalUri,
                localTitle = decodedLocalTitle,
                offlineSeriesKey = decodedSeriesKey,
                phoneFolderId = decodedPhoneFolderId,
                safTreeUri = decodedSafTreeUri,
                safDocId = decodedSafDocId,
                savedEntry =
                  savedLibraryMap[decodedMovieId] ?: savedLibraryMap[Movie.sanitizeId(decodedMovieId)],
                savedLibraryMap = savedLibraryMap,
                catalogRepository = catalogRepository,
                appSettings = appSettings,
                progressStore = progressStore,
                onBack = { navController.popBackStack() },
                onSwitchMovie = { targetId ->
                  navController.navigate(buildPlayerRoute(movieId = targetId)) {
                    popUpTo(ROUTE_PLAYER) { inclusive = true }
                  }
                },
                onToggleWatchlist = onToggleQuickWatchlist,
                onSetSubtitleOffsetMs = settingsRepository::setSubtitleOffsetMs,
                onSetSubtitleFontScale = settingsRepository::setSubtitleFontScale,
                onSetSubtitleTextColorArgb = settingsRepository::setSubtitleTextColorArgb,
                onSetSubtitleBgOpacity = settingsRepository::setSubtitleBgOpacity,
                onNotify = onNotify,
              )
            }

            composable(
              route = ROUTE_DRAMA_PLAYER,
              arguments =
                listOf(
                  navArgument("movieId") {
                    type = NavType.StringType
                    defaultValue = ""
                  },
                  navArgument("se") {
                    type = NavType.IntType
                    defaultValue = 1
                  },
                  navArgument("ep") {
                    type = NavType.IntType
                    defaultValue = 1
                  },
                  navArgument("pos") {
                    type = NavType.LongType
                    defaultValue = 0L
                  },
                ),
            ) { entry ->
              val rawMovieId = entry.arguments?.getString("movieId").orEmpty()
              val se = entry.arguments?.getInt("se") ?: 1
              val ep = entry.arguments?.getInt("ep") ?: 1
              val pos = entry.arguments?.getLong("pos") ?: 0L
              val decodedMovieId = remember(rawMovieId) { Uri.decode(rawMovieId) }

              VerticalDramaPlayerScreen(
                movieId = decodedMovieId,
                initialSeason = se,
                initialEpisode = ep,
                initialPositionMs = pos,
                savedEntry =
                  savedLibraryMap[decodedMovieId] ?: savedLibraryMap[Movie.sanitizeId(decodedMovieId)],
                catalogRepository = catalogRepository,
                appSettings = appSettings,
                progressStore = progressStore,
                onBack = { navController.popBackStack() },
                onOpenStandardTheater = { targetId, season, episode, positionMs ->
                  navController.navigate(
                    buildPlayerRoute(
                      movieId = targetId,
                      season = season,
                      episode = episode,
                      positionMs = positionMs,
                    )
                  ) {
                    popUpTo(ROUTE_DRAMA_PLAYER) { inclusive = true }
                  }
                },
                onToggleWatchlist = onToggleQuickWatchlist,
                onSaveFavorite = onSaveEntryDetails,
                onSetSubtitleOffsetMs = settingsRepository::setSubtitleOffsetMs,
                onSetSubtitleFontScale = settingsRepository::setSubtitleFontScale,
                onSetSubtitleTextColorArgb = settingsRepository::setSubtitleTextColorArgb,
                onSetSubtitleBgOpacity = settingsRepository::setSubtitleBgOpacity,
                onNotify = onNotify,
              )
            }

            composable(ROUTE_ADMIN) {
              AdminConsoleScreen(
                catalogRepository = catalogRepository,
                currentCacheBudgetMb = appSettings.cacheBudgetMb,
                onApplyCacheBudgetMb = { budgetMb ->
                  settingsRepository.setCacheBudgetMb(budgetMb)
                  MediaResourceCacheManager.installCoilImageLoader(
                    context = context,
                    budgetMb = budgetMb,
                    forceReinstall = true,
                  )
                },
                onClearCaches = {
                  MediaResourceCacheManager.clearAllCaches(context)
                  catalogRepository.clearCachedCatalog()
                  onNotify("Cleared image & catalog caches")
                },
                onBack = { navController.popBackStack() },
                onNotify = onNotify,
              )
            }

            composable(ROUTE_HELP) {
              HelpAndSupportScreen(
                isSignedIn = isSignedIn,
                userDisplayName = userDisplayName,
                initialCategory = helpInitialCategory,
                initialDescription = helpInitialDescription,
                onBack = { navController.popBackStack() },
                onNotify = onNotify,
              )
            }
          }
        }
      }
    }
  }

  if (showNotificationSheet) {
    NotificationCenterSheet(
      notifications = notifications,
      onMarkAllRead = { DecanNotificationManager.markAllRead(context) },
      onClearAll = { DecanNotificationManager.clearAll(context) },
      onNotificationClick = { item ->
        DecanNotificationManager.markRead(context, item.id)
        showNotificationSheet = false
        when {
          !item.targetMovieId.isNullOrBlank() -> {
            val target = catalogRepository.getCachedMovie(item.targetMovieId)
            if (DramaExperienceDetector.isEpisodicDrama(target)) {
              navController.navigate(
                buildDramaPlayerRoute(movieId = item.targetMovieId, season = 1, episode = 1)
              )
            } else {
              val isSeries =
                target?.mediaType.equals("Series", ignoreCase = true) ||
                  target?.mediaType.equals("Anime", ignoreCase = true)
              navController.navigate(
                buildPlayerRoute(
                  movieId = item.targetMovieId,
                  season = if (isSeries) 1 else 0,
                  episode = if (isSeries) 1 else 0,
                )
              )
            }
          }
          !item.targetTab.isNullOrBlank() -> {
            val tab = TopTab.entries.firstOrNull { it.route == item.targetTab }
            if (tab != null) navigateTopTab(tab)
          }
          !item.externalUrl.isNullOrBlank() -> {
            UrlValidator.openExternalUrl(context, item.externalUrl)
              .onFailure { onNotify(it.message ?: "Blocked unsafe URL") }
          }
        }
      },
      onDismiss = { showNotificationSheet = false },
    )
  }
}
