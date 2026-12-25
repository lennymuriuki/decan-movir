package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.admin.AdminAccess
import com.example.data.admin.AdminAppConfig
import com.example.data.admin.AdminRepository
import com.example.data.admin.CatalogOverride
import com.example.data.admin.ContentSourceConfig
import com.example.data.admin.ContentSourceRegistry
import com.example.data.admin.HomeAnnouncement
import com.example.data.admin.ManagedUserRole
import com.example.data.admin.MovieReview
import com.example.data.admin.StreamHealthResult
import com.example.data.admin.StreamReport
import com.example.data.cache.MediaResourceCacheManager
import com.example.data.model.Movie
import com.example.data.remote.MovieCatalogRepository
import com.example.util.AppCrashLogStore
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

private enum class AdminTab(val label: String) {
  OVERVIEW("Overview & Health"),
  SOURCES("Sources"),
  CATALOG("Catalog & Import"),
  MERCHANDISING("Merchandising"),
  MODERATION("Users & Alerts"),
  LOGS("Plans & Logs"),
}

@Composable
fun AdminConsoleScreen(
  catalogRepository: MovieCatalogRepository,
  currentCacheBudgetMb: Int,
  onApplyCacheBudgetMb: (Int) -> Unit,
  onClearCaches: () -> Unit,
  onBack: () -> Unit,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser =
    remember(context) {
      if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth.currentUser else null
    }
  val isAuthorized = AdminAccess.isAdmin(currentUser)

  if (!isAuthorized) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(Icons.Filled.Lock, contentDescription = "Access denied", tint = MaterialTheme.colorScheme.error)
        Text("Admin Access Required", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        Text(
          "This console is restricted exclusively to the verified administrator account.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onBack, modifier = Modifier.testTag("admin_denied_back_button")) {
          Text("Go Back")
        }
      }
    }
    return
  }

  val adminRepo = remember(context) { AdminRepository(context) }
  var activeTab by remember { mutableStateOf(AdminTab.OVERVIEW) }
  var reports by remember { mutableStateOf<List<StreamReport>>(emptyList()) }
  var bugReports by remember { mutableStateOf<List<com.example.data.admin.BugReport>>(emptyList()) }
  var reviews by remember { mutableStateOf<List<MovieReview>>(emptyList()) }
  var overrides by remember { mutableStateOf<List<CatalogOverride>>(emptyList()) }
  var roles by remember { mutableStateOf<List<ManagedUserRole>>(emptyList()) }
  var announcements by remember { mutableStateOf<List<HomeAnnouncement>>(emptyList()) }
  var config by remember { mutableStateOf(AdminAppConfig(cacheBudgetMb = currentCacheBudgetMb)) }
  var sources by remember { mutableStateOf(ContentSourceRegistry.sources.value) }
  var sourceHealthMap by remember { mutableStateOf<Map<String, StreamHealthResult>>(emptyMap()) }
  var probingSourceId by remember { mutableStateOf<String?>(null) }
  var isSavingSource by remember { mutableStateOf(false) }
  var healthResults by remember { mutableStateOf<List<StreamHealthResult>>(emptyList()) }
  var isCheckingHealth by remember { mutableStateOf(false) }
  var importResults by remember { mutableStateOf<List<Movie>>(emptyList()) }
  var isSearchingImport by remember { mutableStateOf(false) }
  var cacheTick by remember { mutableLongStateOf(0L) }

  val measuredCacheLabel =
    remember(cacheTick, currentCacheBudgetMb) {
      MediaResourceCacheManager.formatCacheSize(MediaResourceCacheManager.measureCacheSizeBytes(context))
    }
  val (topSearches, zeroSearches) = remember(activeTab) { catalogRepository.getSearchAnalytics() }
  val diagnosticReport = remember(activeTab) { AppCrashLogStore.exportDiagnosticReport(context) }

  suspend fun reloadAdminData() {
    val reportsDef = scope.async { adminRepo.loadAllReports() }
    val bugsDef = scope.async { adminRepo.loadAllBugReports() }
    val reviewsDef = scope.async { adminRepo.loadRecentReviews() }
    val overridesDef = scope.async { adminRepo.loadCatalogOverrides() }
    val rolesDef = scope.async { adminRepo.loadUserRoles() }
    val annDef = scope.async { adminRepo.loadAnnouncements() }
    val cfgDef = scope.async { adminRepo.loadAdminAppConfig() }
    val srcDef = scope.async { adminRepo.loadContentSources() }
    reports = reportsDef.await()
    bugReports = bugsDef.await()
    reviews = reviewsDef.await()
    overrides = overridesDef.await()
    roles = rolesDef.await()
    announcements = annDef.await()
    sources = srcDef.await()
    config = cfgDef.await().copy(cacheBudgetMb = cfgDef.await().cacheBudgetMb.takeIf { it > 0 } ?: currentCacheBudgetMb)
  }

  LaunchedEffect(Unit) { reloadAdminData() }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("admin_console_screen"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_back_button")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
      }
      Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = Color(0xFF2EE59D))
      Column(modifier = Modifier.weight(1f)) {
        Text("Admin Console", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        Text(
          AdminAccess.ADMIN_EMAIL,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(AdminTab.entries, key = { it.name }) { tab ->
        FilterChip(
          selected = activeTab == tab,
          onClick = { activeTab = tab },
          label = { Text(tab.label) },
          modifier = Modifier.testTag("admin_tab_${tab.name}"),
        )
      }
    }

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        when (activeTab) {
          AdminTab.OVERVIEW ->
            AdminOverviewTab(
              cachedMovieCount = catalogRepository.getCachedMovieCount(),
              topSearches = topSearches,
              zeroSearches = zeroSearches,
              reports = reports,
              reviews = reviews,
              overrides = overrides,
              config = config,
              measuredCacheLabel = measuredCacheLabel,
              healthResults = healthResults,
              isCheckingHealth = isCheckingHealth,
              onRunHealthCheck = {
                scope.launch {
                  isCheckingHealth = true
                  val targets = ContentSourceRegistry.healthCheckTargets()
                  val checks = targets.map { src -> adminRepo.probeSourceHealth(src) }
                  healthResults = checks
                  sourceHealthMap =
                    sourceHealthMap + targets.zip(checks).associate { (src, res) -> src.id to res }
                  isCheckingHealth = false
                }
              },
              onUpdateCacheCapMb = { mb ->
                onApplyCacheBudgetMb(mb)
                val updated = config.copy(cacheBudgetMb = mb)
                config = updated
                cacheTick = System.currentTimeMillis()
                scope.launch {
                  adminRepo.saveAdminAppConfig(updated, currentUser?.uid.orEmpty())
                    .onSuccess { onNotify("Global cache cap updated to ${if (mb >= 1024) "1 GB" else "$mb MB"}") }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Saved locally") }
                }
              },
              onClearCaches = {
                onClearCaches()
                cacheTick = System.currentTimeMillis()
              },
            )

          AdminTab.SOURCES ->
            AdminSourcesTab(
              sources = sources,
              sourceHealthMap = sourceHealthMap,
              probingSourceId = probingSourceId,
              isSaving = isSavingSource,
              onSaveSource = { candidate ->
                scope.launch {
                  isSavingSource = true
                  adminRepo.saveContentSource(candidate, currentUser?.uid.orEmpty())
                    .onSuccess {
                      sources = ContentSourceRegistry.sources.value
                      onNotify("Saved source ${candidate.displayName}")
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Failed to save source") }
                  isSavingSource = false
                }
              },
              onToggleSource = { source, enabled ->
                scope.launch {
                  isSavingSource = true
                  adminRepo.saveContentSource(source.copy(enabled = enabled), currentUser?.uid.orEmpty())
                    .onSuccess {
                      sources = ContentSourceRegistry.sources.value
                      onNotify("${source.displayName} ${if (enabled) "enabled" else "disabled"}")
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Update failed") }
                  isSavingSource = false
                }
              },
              onDeleteOrResetSource = { source ->
                scope.launch {
                  isSavingSource = true
                  adminRepo.deleteContentSource(source.id)
                    .onSuccess {
                      sources = ContentSourceRegistry.sources.value
                      val verb = if (source.isBuiltIn) "Reset to default" else "Deleted"
                      onNotify("$verb: ${source.displayName}")
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Action failed") }
                  isSavingSource = false
                }
              },
              onProbeSource = { source ->
                scope.launch {
                  probingSourceId = source.id
                  val res = adminRepo.probeSourceHealth(source)
                  sourceHealthMap = sourceHealthMap + (source.id to res)
                  probingSourceId = null
                }
              },
              onRefreshSources = {
                scope.launch {
                  sources = adminRepo.loadContentSources()
                  onNotify("Sources synced")
                }
              },
            )

          AdminTab.CATALOG ->
            AdminCatalogTab(
              overrides = overrides,
              searchResults = importResults,
              isSearching = isSearchingImport,
              onSearchImport = { q ->
                scope.launch {
                  isSearchingImport = true
                  importResults = catalogRepository.searchCatalogWithSuggestions(q).first
                  isSearchingImport = false
                }
              },
              onSaveOverride = { item ->
                scope.launch {
                  adminRepo.saveCatalogOverride(item, currentUser?.uid.orEmpty())
                    .onSuccess {
                      onNotify("Saved override for ${item.title}")
                      overrides = adminRepo.loadCatalogOverrides()
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Save failed") }
                }
              },
              onDeleteOverride = { id ->
                scope.launch {
                  adminRepo.deleteCatalogOverride(id)
                    .onSuccess {
                      onNotify("Deleted catalog override")
                      overrides = adminRepo.loadCatalogOverrides()
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Delete failed") }
                }
              },
            )

          AdminTab.MERCHANDISING ->
            AdminMerchandisingTab(
              config = config,
              onSaveConfig = { next ->
                scope.launch {
                  adminRepo.saveAdminAppConfig(next, currentUser?.uid.orEmpty())
                    .onSuccess {
                      config = next
                      onNotify("Published home merchandising config")
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Publish failed") }
                }
              },
            )

          AdminTab.MODERATION ->
            AdminModerationTab(
              reviews = reviews,
              reports = reports,
              bugReports = bugReports,
              roles = roles,
              announcements = announcements,
              onFlagReview = { id, flagged ->
                scope.launch {
                  adminRepo.setReviewFlagged(id, flagged)
                    .onSuccess { reviews = adminRepo.loadRecentReviews() }
                }
              },
              onDeleteReview = { id ->
                scope.launch {
                  adminRepo.deleteReview(id)
                    .onSuccess {
                      onNotify("Review deleted")
                      reviews = adminRepo.loadRecentReviews()
                    }
                }
              },
              onUpdateReportStatus = { id, st ->
                scope.launch {
                  adminRepo.updateReportStatus(id, st)
                    .onSuccess {
                      onNotify("Report marked $st")
                      reports = adminRepo.loadAllReports()
                    }
                }
              },
              onUpdateBugReportStatus = { id, st ->
                scope.launch {
                  adminRepo.updateBugReportStatus(id, st)
                    .onSuccess {
                      onNotify("Bug report marked $st")
                      bugReports = adminRepo.loadAllBugReports()
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Failed to update bug report") }
                }
              },
              onUpsertRole = { uid, name, role, banned ->
                scope.launch {
                  adminRepo.upsertUserRole(uid, name, role, banned)
                    .onSuccess {
                      onNotify("Role updated")
                      roles = adminRepo.loadUserRoles()
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Role save failed") }
                }
              },
              onPublishAnnouncement = { title, msg, targetId ->
                scope.launch {
                  adminRepo.publishAnnouncement(title, msg, targetId)
                    .onSuccess {
                      onNotify("In-app alert published")
                      announcements = adminRepo.loadAnnouncements()
                    }
                    .onFailure { err -> onNotify(err.localizedMessage ?: "Failed to publish alert") }
                }
              },
            )

          AdminTab.LOGS -> AdminPlansAndLogsTab(diagnosticReport = diagnosticReport)
        }
      }
    }
  }
}
