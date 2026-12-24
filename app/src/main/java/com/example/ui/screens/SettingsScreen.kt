package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.auth.GoogleSignInButton
import com.example.auth.isGoogleSignInConfigured
import com.example.data.cache.MediaResourceCacheManager
import com.example.data.download.StreamDownloadManager
import com.example.data.settings.AppSettings
import com.example.data.settings.AppThemeMode
import com.example.data.settings.ContinueWatchingEntry
import com.example.data.settings.DownloadMode
import com.example.data.settings.DownloadStorageLocation
import com.example.notifications.DecanNotificationManager
import com.example.ui.components.MoviePosterImage
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralRose
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.OceanSky
import com.example.ui.theme.VioletIndigo
import com.example.ui.viewmodel.LibraryFilter
import com.example.util.AppCrashLogStore
import com.example.util.UrlValidator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SETTINGS_WHATSAPP_GROUP_URL = "https://chat.whatsapp.com/GEIVBf7Mx21EBqZn2FOaHF"
private val RAW_HEX_ID_REGEX = Regex("^[0-9a-fA-F]{16,}(\\.[a-zA-Z0-9]{2,4})?$")

internal fun formatHistoryTitle(rawTitle: String): String {
  val trimmed = rawTitle.trim()
  return if (trimmed.isBlank() || RAW_HEX_ID_REGEX.matches(trimmed)) {
    "Local Video"
  } else {
    trimmed
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  appSettings: AppSettings,
  isFirebaseConfigured: Boolean,
  isSignedIn: Boolean,
  userDisplayName: String?,
  userEmail: String?,
  userPhotoUrl: String?,
  isSyncPending: Boolean = false,
  isManualSyncing: Boolean = false,
  savedWatchlistCount: Int = 0,
  onSyncBackupNow: () -> Unit = {},
  onSignOut: (() -> Unit)?,
  onAuthSuccess: () -> Unit,
  onSetThemeMode: (AppThemeMode) -> Unit,
  onSetPreferredQuality: (Int) -> Unit,
  onSetAutoPlayNext: (Boolean) -> Unit,
  onSetAutoLoadSubtitles: (Boolean) -> Unit,
  onSetDefaultPlaybackSpeed: (Float) -> Unit,
  onSetAllowMeteredDownloads: (Boolean) -> Unit,
  onSetAllowRoamingDownloads: (Boolean) -> Unit = {},
  onSetDownloadMode: (DownloadMode) -> Unit = {},
  onSetIncludeSubtitlesInBatch: (Boolean) -> Unit,
  onSetStorageLocation: (DownloadStorageLocation) -> Unit = {},
  onSetCacheBudgetMb: (Int) -> Unit = {},
  onClearCaches: () -> Unit = {},
  onSetReducedMotion: (Boolean) -> Unit = {},
  onExportBackupJson: () -> String = { "" },
  onImportBackupJson: (String) -> Unit = {},
  onSetEnableDownloadNotifications: (Boolean) -> Unit,
  onSetEnableTrendingNotifications: (Boolean) -> Unit,
  onSendTestNotification: () -> Unit,
  onNotify: (String) -> Unit,
  isAdmin: Boolean = false,
  onOpenAdminConsole: () -> Unit = {},
  onOpenHelpSupport: () -> Unit = {},
  savedLikesCount: Int = 0,
  continueWatching: List<ContinueWatchingEntry> = emptyList(),
  unreadNotifications: Int = 0,
  onOpenLibraryFilter: (LibraryFilter) -> Unit = {},
  onResumeContinueWatching: (ContinueWatchingEntry) -> Unit = {},
  onOpenNotifications: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val canSignIn = isGoogleSignInConfigured(context)
  val diagnosticEntries by AppCrashLogStore.entries.collectAsStateWithLifecycle()
  var showDiagnosticsDialog by remember { mutableStateOf(false) }
  var cacheSizeRefreshTick by remember { mutableLongStateOf(0L) }
  val cacheBreakdown =
    remember(cacheSizeRefreshTick, appSettings.cacheBudgetMb) {
      MediaResourceCacheManager.measureCacheBreakdown(context)
    }
  val measuredCacheBytes = cacheBreakdown.totalCacheBytes

  var hasNotifPerm by remember {
    mutableStateOf(DecanNotificationManager.hasPostPermission(context))
  }
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotifPerm = granted
      onNotify(
        if (granted) "System notifications enabled!"
        else "Notifications denied — alerts will still appear in the in-app bell."
      )
    }

  var pendingStorageLoc by remember { mutableStateOf<DownloadStorageLocation?>(null) }
  val legacyStorageLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val target = pendingStorageLoc
      pendingStorageLoc = null
      if (!granted) {
        onNotify("Storage permission denied. Choose App Folder or grant access in settings.")
      } else if (target != null) {
        onSetStorageLocation(target)
        onNotify("Downloads will save to ${target.pathHint}")
      }
    }

  val exportBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      runCatching {
        val json = onExportBackupJson()
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(json.toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open destination file")
      }.onSuccess {
        onNotify("Backup exported successfully")
      }.onFailure { err ->
        onNotify(err.localizedMessage ?: "Could not export backup JSON")
      }
    }

  val importBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
          ?: error("Unable to read selected file")
      }.onSuccess { raw ->
        onImportBackupJson(raw)
      }.onFailure { err ->
        onNotify(err.localizedMessage ?: "Could not read backup JSON")
      }
    }

  if (showDiagnosticsDialog) {
    val logText =
      remember(diagnosticEntries) { AppCrashLogStore.exportDiagnosticReport(context) }
    AlertDialog(
      onDismissRequest = { showDiagnosticsDialog = false },
      title = { Text("Diagnostics & Crash Logs") },
      text = {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = 360.dp)
              .verticalScroll(rememberScrollState()),
        ) {
          Text(
            text = logText,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            clipboardManager.setText(AnnotatedString(logText))
            onNotify("Diagnostic logs copied to clipboard")
          },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Copy")
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(
            onClick = {
              AppCrashLogStore.clear()
              onNotify("Cleared diagnostic logs")
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Text("Clear")
          }
          TextButton(
            onClick = { showDiagnosticsDialog = false },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Text("Close")
          }
        }
      },
    )
  }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("settings_list"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Column {
        Text(
          text = "Settings & Account",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Decan Movie v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (isAdmin) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier.fillMaxWidth().testTag("settings_admin_console_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.AdminPanelSettings,
              contentDescription = "Admin Console",
              tint = MintEmerald,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Admin Console",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Stream health, catalog overrides, moderation & 60 MB cap",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            FilledTonalButton(
              onClick = onOpenAdminConsole,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("open_admin_console_button"),
            ) {
              Text("Open")
            }
          }
        }
      }
    }

    // Account Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (!userPhotoUrl.isNullOrBlank()) {
              AsyncImage(
                model = userPhotoUrl,
                contentDescription = userDisplayName ?: "Account avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(50.dp).clip(CircleShape),
              )
            } else {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(50.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector =
                      if (isSignedIn) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  when {
                    isSignedIn -> userDisplayName?.ifBlank { "Google Account" } ?: "Signed In"
                    else -> "Guest Mode"
                  },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  when {
                    isSignedIn && isSyncPending ->
                      "$savedWatchlistCount title(s) in My Watchlist • Syncing offline edits…"
                    isSignedIn ->
                      buildString {
                        if (!userEmail.isNullOrBlank()) append("$userEmail • ")
                        append("$savedWatchlistCount title(s) backed up to Cloud")
                      }
                    isFirebaseConfigured ->
                      "Local watchlist, streaming & downloads active. Sign in anytime to back up to Cloud."
                    else ->
                      "Local watchlist, streaming & offline downloads are active on this device."
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          if (isSignedIn) {
            FilledTonalButton(
              onClick = onSyncBackupNow,
              enabled = !isManualSyncing,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth().testTag("settings_sync_backup_button"),
            ) {
              if (isManualSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Backing up My Watchlist…")
              } else {
                Icon(
                  imageVector = Icons.Filled.CloudSync,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sync & Back Up My Watchlist Now")
              }
            }
          }

          if (isSignedIn && onSignOut != null) {
            OutlinedButton(
              onClick = onSignOut,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth().testTag("settings_sign_out_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Sign Out of Google Account")
            }
          } else {
            if (isFirebaseConfigured && canSignIn) {
              GoogleSignInButton(
                onAuthSuccess = onAuthSuccess,
                onAuthError = { msg -> onNotify(msg) },
                modifier = Modifier.testTag("settings_sign_in_button"),
              )
            } else {
              Text(
                text = "Sign-in unavailable in this build",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("settings_sign_in_unavailable"),
              )
            }
          }
        }
      }
    }

    // Moved Library Hub Menu Card (My List / My Likes / Watch History / Messages / Community)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("settings_library_hub_card"),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          SettingsHubRow(
            icon = Icons.Filled.Bookmarks,
            title = "My List",
            countLabel = savedWatchlistCount.toString(),
            iconTint = MintEmerald,
            onClick = { onOpenLibraryFilter(LibraryFilter.WATCHLIST) },
            testTag = "settings_hub_my_list",
          )
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
          )
          SettingsHubRow(
            icon = Icons.Filled.ThumbUp,
            title = "My Likes",
            countLabel = savedLikesCount.toString(),
            iconTint = CoralRose,
            onClick = { onOpenLibraryFilter(LibraryFilter.FAVORITES) },
            testTag = "settings_hub_my_likes",
          )
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
          )
          SettingsHubRow(
            icon = Icons.Filled.History,
            title = "Watch History",
            countLabel = continueWatching.size.toString(),
            iconTint = CobaltBlue,
            onClick = { onOpenLibraryFilter(LibraryFilter.WATCHING) },
            testTag = "settings_hub_watch_history",
          )
          if (continueWatching.isNotEmpty()) {
            LazyRow(
              contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 14.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              items(continueWatching, key = { "settings_cw_${it.movieId}" }) { cw ->
                SettingsHistoryMiniCard(
                  entry = cw,
                  onClick = { onResumeContinueWatching(cw) },
                )
              }
            }
          }
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
          )
          SettingsHubRow(
            icon = Icons.Filled.Notifications,
            title = "Messages",
            countLabel = if (unreadNotifications > 0) unreadNotifications.toString() else null,
            iconTint = AmberGold,
            badgeHighlight = unreadNotifications > 0,
            onClick = onOpenNotifications,
            testTag = "settings_hub_messages",
          )
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
          )
          SettingsHubRow(
            icon = Icons.Filled.Groups,
            title = "Community",
            countLabel = "WhatsApp",
            iconTint = MintEmerald,
            onClick = {
              UrlValidator.openExternalUrl(
                context = context,
                rawUrl = SETTINGS_WHATSAPP_GROUP_URL,
              ).onFailure { onNotify("Unable to open community link") }
            },
            testTag = "settings_hub_community",
          )
        }
      }
    }

    // Notifications Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.NotificationsActive,
              contentDescription = null,
              tint = AmberGold,
            )
            Text(
              text = "Notifications & Alerts",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
            FilledTonalButton(
              onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth().testTag("grant_notifications_button"),
            ) {
              Text("Enable Android System Notifications")
            }
          }

          SettingToggleRow(
            title = "Download & Batch Alerts",
            subtitle = "Notify when queued movies, episodes, and .srt subtitles complete",
            checked = appSettings.enableDownloadNotifications,
            onCheckedChange = onSetEnableDownloadNotifications,
          )
          SettingToggleRow(
            title = "Trending Cinema Picks",
            subtitle = "Receive spotlight highlights from Top 10 rankings & anime drops",
            checked = appSettings.enableTrendingNotifications,
            onCheckedChange = onSetEnableTrendingNotifications,
          )

          OutlinedButton(
            onClick = {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              } else {
                onSendTestNotification()
              }
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("test_notification_button"),
          ) {
            Text(
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm)
                "Grant Permission & Test Notification"
              else "Send Test Cinema Alert"
            )
          }
        }
      }
    }

    // Playback & Theater Settings Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.PlayCircle,
              contentDescription = null,
              tint = CobaltBlue,
            )
            Text(
              text = "Theater Playback & Downloads",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          Text(
            text = "Preferred Stream Resolution",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Auto", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p").forEach { (res, label) ->
              FilterChip(
                selected = appSettings.preferredQuality == res,
                onClick = { onSetPreferredQuality(res) },
                label = { Text(label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                modifier = Modifier.testTag("quality_chip_$res"),
              )
            }
          }

          Text(
            text = "Default Playback Speed",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
              FilterChip(
                selected = appSettings.defaultPlaybackSpeed == spd,
                onClick = { onSetDefaultPlaybackSpeed(spd) },
                label = { Text("${spd}x") },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                  ),
              )
            }
          }

          SettingToggleRow(
            title = "Auto-Play Next Episode",
            subtitle = "Advance automatically with countdown when a TV or anime episode finishes",
            checked = appSettings.autoPlayNextEpisode,
            onCheckedChange = onSetAutoPlayNext,
          )
          SettingToggleRow(
            title = "Auto-Load English Subtitles (CC)",
            subtitle = "Automatically fetch synchronized .srt captions in the Theater Player",
            checked = appSettings.autoLoadSubtitles,
            onCheckedChange = onSetAutoLoadSubtitles,
          )
          SettingToggleRow(
            title = "Wi-Fi Only Downloads",
            subtitle = "Pause downloads on mobile data and automatically resume on Wi-Fi",
            checked = !appSettings.allowMeteredDownloads,
            onCheckedChange = { wifiOnly -> onSetAllowMeteredDownloads(!wifiOnly) },
            toggleTestTag = "wifi_only_downloads_switch",
          )
          SettingToggleRow(
            title = "Allow Roaming Downloads",
            subtitle = "Permit video & subtitle downloads while roaming outside home network",
            checked = appSettings.allowRoamingDownloads,
            onCheckedChange = onSetAllowRoamingDownloads,
            toggleTestTag = "allow_roaming_downloads_switch",
          )
          SettingToggleRow(
            title = "Include .srt Subtitles in Batch DL",
            subtitle = "Bundle English subtitles whenever multi-selecting episodes",
            checked = appSettings.includeSubtitlesInBatch,
            onCheckedChange = onSetIncludeSubtitlesInBatch,
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Text(
            text = "Download Queue Mode",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = appSettings.downloadMode == DownloadMode.SINGLE,
              onClick = {
                onSetDownloadMode(DownloadMode.SINGLE)
                onNotify("Single download queue: 1 file at a time")
              },
              label = { Text("Single (1 at a time)") },
              modifier = Modifier.testTag("settings_download_mode_single"),
            )
            FilterChip(
              selected = appSettings.downloadMode == DownloadMode.MULTI,
              onClick = {
                onSetDownloadMode(DownloadMode.MULTI)
                onNotify("Multi-download enabled: parallel queue")
              },
              label = { Text("Multi (Parallel)") },
              modifier = Modifier.testTag("settings_download_mode_multi"),
            )
          }
          Text(
            text =
              if (appSettings.downloadMode == DownloadMode.SINGLE) {
                "Downloads finish one by one for smoother speed on slower networks."
              } else {
                "Multiple movies and episodes download simultaneously."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.FolderOpen,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "Default Download Folder",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DownloadStorageLocation.entries.forEach { loc ->
              FilterChip(
                selected = appSettings.storageLocation == loc,
                onClick = {
                  if (
                    StreamDownloadManager.requiresLegacyStoragePermission(loc) &&
                      !StreamDownloadManager.hasLegacyStoragePermission(context)
                  ) {
                    pendingStorageLoc = loc
                    legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                  } else {
                    onSetStorageLocation(loc)
                  }
                },
                label = { Text(loc.label) },
                modifier = Modifier.testTag("settings_storage_${loc.name}"),
              )
            }
          }
          Text(
            text =
              "Series go into ${appSettings.storageLocation.pathHint}/Series/<Title>/ and movies into ${appSettings.storageLocation.pathHint}/Movies/<Title>/.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Storage & Cache Card (Fix 34)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("storage_cache_card"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                imageVector = Icons.Filled.Storage,
                contentDescription = null,
                tint = MintEmerald,
              )
              Text(
                text = "Storage & Media Cache",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(
              text = MediaResourceCacheManager.formatCacheSize(measuredCacheBytes),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("settings_cache_size_label"),
            )
          }

          Text(
            text = "Disk Cache Budget (80% artwork, 20% HTTP catalog)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MediaResourceCacheManager.ALLOWED_BUDGET_MB_OPTIONS.forEach { budgetMb ->
              val label = if (budgetMb >= 1024) "1 GB" else "$budgetMb MB"
              FilterChip(
                selected = appSettings.cacheBudgetMb == budgetMb,
                onClick = { onSetCacheBudgetMb(budgetMb) },
                label = { Text(label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                modifier = Modifier.testTag("cache_budget_$budgetMb"),
              )
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Cache Breakdown",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CacheBreakdownRow(
              label = "Posters & Artwork",
              bytes = cacheBreakdown.imageCacheBytes,
              onClear = {
                MediaResourceCacheManager.clearImageCache(context)
                cacheSizeRefreshTick = System.currentTimeMillis()
                onNotify("Cleared poster & artwork cache")
              },
            )
            CacheBreakdownRow(
              label = "HTTP Stream Metadata",
              bytes = cacheBreakdown.httpCacheBytes,
              onClear = {
                MediaResourceCacheManager.clearHttpCache(context)
                cacheSizeRefreshTick = System.currentTimeMillis()
                onNotify("Cleared HTTP metadata cache")
              },
            )
            CacheBreakdownRow(
              label = "Catalog Snapshots",
              bytes = cacheBreakdown.catalogCacheBytes,
              onClear = {
                MediaResourceCacheManager.clearCatalogCache(context)
                cacheSizeRefreshTick = System.currentTimeMillis()
                onNotify("Cleared catalog snapshot cache")
              },
            )
            CacheBreakdownRow(
              label = "Partial Temp Downloads",
              bytes = cacheBreakdown.tempDownloadBytes,
              onClear = {
                val removed = MediaResourceCacheManager.clearTempDownloads(context)
                cacheSizeRefreshTick = System.currentTimeMillis()
                onNotify(if (removed > 0) "Removed $removed temp download file(s)" else "No temp files to clear")
              },
            )
          }

          OutlinedButton(
            onClick = {
              onClearCaches()
              cacheSizeRefreshTick = System.currentTimeMillis()
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("clear_cache_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Clear All Caches")
          }
        }
      }
    }

    // Backup & Restore JSON Card (U5)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("backup_restore_card"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.SaveAlt,
              contentDescription = null,
              tint = OceanSky,
            )
            Text(
              text = "Backup & Restore (JSON)",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Text(
            text = "Export or restore My Watchlist, continue-watching positions, and player preferences.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FilledTonalButton(
              onClick = {
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                exportBackupLauncher.launch("decan-movie-backup-$stamp.json")
              },
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.weight(1f).testTag("export_backup_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.SaveAlt,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Export JSON")
            }
            OutlinedButton(
              onClick = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
              },
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.weight(1f).testTag("import_backup_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.UploadFile,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Import JSON")
            }
          }
        }
      }
    }

    // Help & Report Bug Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("help_support_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = "Help and Support",
            tint = OceanSky,
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Help & Report a Bug",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Search FAQs, troubleshoot streams, or send a bug report",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          FilledTonalButton(
            onClick = onOpenHelpSupport,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("open_help_support_button"),
          ) {
            Text("Open")
          }
        }
      }
    }

    // Diagnostics & Crash Logs Card (U10)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("diagnostics_logs_card"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                imageVector = Icons.Filled.BugReport,
                contentDescription = null,
                tint = CoralRose,
              )
              Text(
                text = "Diagnostics & Crash Logs",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(
              text = "${diagnosticEntries.size} event(s)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = { showDiagnosticsDialog = true },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("view_diagnostic_logs_button"),
          ) {
            Text("Inspect & Copy Redacted Logs")
          }
        }
      }
    }

    // Community & Official Links Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("community_links_card"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Language,
              contentDescription = null,
              tint = VioletIndigo,
            )
            Text(
              text = "Community & Official Links",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          FilledTonalButton(
            onClick = {
              UrlValidator.openExternalUrl(
                context = context,
                rawUrl = "https://www.decankonnect.co.ke/",
              ).onFailure { onNotify("Could not open website") }
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("link_decankonnect_website"),
          ) {
            Icon(
              imageVector = Icons.Filled.Language,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Main Website — decankonnect.co.ke")
            Spacer(modifier = Modifier.weight(1f))
            Icon(
              imageVector = Icons.AutoMirrored.Filled.OpenInNew,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          }

          OutlinedButton(
            onClick = {
              UrlValidator.openExternalUrl(
                context = context,
                rawUrl = "https://chat.whatsapp.com/GEIVBf7Mx21EBqZn2FOaHF",
              ).onFailure { onNotify("Could not open WhatsApp group") }
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("link_whatsapp_group"),
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_whatsapp),
              contentDescription = "WhatsApp Group",
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Main WhatsApp Group")
            Spacer(modifier = Modifier.weight(1f))
            Icon(
              imageVector = Icons.AutoMirrored.Filled.OpenInNew,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }

    // Appearance Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Palette,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "App Theme & Motion",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppThemeMode.entries.forEach { mode ->
              FilterChip(
                selected = appSettings.themeMode == mode,
                onClick = { onSetThemeMode(mode) },
                label = { Text(mode.label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                modifier = Modifier.testTag("theme_mode_${mode.name}"),
              )
            }
          }

          SettingToggleRow(
            title = "Reduced Motion",
            subtitle = "Minimize poster press scaling and extra animations",
            checked = appSettings.reducedMotion,
            onCheckedChange = onSetReducedMotion,
            toggleTestTag = "reduced_motion_switch",
          )
        }
      }
    }
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  toggleTestTag: String? = null,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = if (toggleTestTag != null) Modifier.testTag(toggleTestTag) else Modifier,
    )
  }
}

@Composable
private fun CacheBreakdownRow(
  label: String,
  bytes: Long,
  onClear: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = MediaResourceCacheManager.formatCacheSize(bytes),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      TextButton(
        onClick = onClear,
        enabled = bytes > 0L,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Text("Clear", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun SettingsHubRow(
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
private fun SettingsHistoryMiniCard(
  entry: ContinueWatchingEntry,
  onClick: () -> Unit,
) {
  val cleanTitle = formatHistoryTitle(entry.title)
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
          contentDescription = cleanTitle,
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
        if (entry.season > 0 && entry.episode > 0) "$cleanTitle S${entry.season}E${entry.episode}"
        else cleanTitle,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
