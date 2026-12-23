package com.decanmovie.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.decanmovie.desktop.model.DesktopSettings
import com.decanmovie.desktop.platform.WindowsSystemHelper
import com.decanmovie.desktop.ui.theme.DecanDesktopColors

@Composable
fun SettingsScreen(
  settings: DesktopSettings,
  onUpdateSettings: ((DesktopSettings) -> DesktopSettings) -> Unit,
  onChooseDownloadFolder: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("settings_screen"),
    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    item {
      Text(
        "Settings",
        style = MaterialTheme.typography.headlineMedium,
        color = DecanDesktopColors.Mist,
      )
    }

    // Download Directory Card
    item {
      Surface(
        color = DecanDesktopColors.Surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, DecanDesktopColors.Outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Downloads & Subtitles Folder", style = MaterialTheme.typography.titleLarge, color = DecanDesktopColors.Mist)
          Text(settings.downloadDirectory, style = MaterialTheme.typography.bodyMedium, color = DecanDesktopColors.Slate)
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onChooseDownloadFolder, colors = ButtonDefaults.buttonColors(containerColor = DecanDesktopColors.Crimson)) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Change Folder…")
            }
            OutlinedButton(
              onClick = { WindowsSystemHelper.openFolderInExplorer(settings.downloadDirectory) },
              border = BorderStroke(1.dp, DecanDesktopColors.OutlineGlass),
            ) {
              Text("Open in Explorer")
            }
          }
          SettingsToggleRow(
            title = "Download matching .srt subtitles with videos",
            subtitle = "Saves English/default .srt captions beside episode video files",
            checked = settings.includeSubtitlesInDownloads,
            onCheckedChange = { v -> onUpdateSettings { it.copy(includeSubtitlesInDownloads = v) } },
          )
        }
      }
    }

    // Playback Preferences
    item {
      Surface(
        color = DecanDesktopColors.Surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, DecanDesktopColors.Outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Playback & Quality", style = MaterialTheme.typography.titleLarge, color = DecanDesktopColors.Mist)
          Text("Preferred Stream Resolution", style = MaterialTheme.typography.labelMedium, color = DecanDesktopColors.Slate)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(480, 720, 1080).forEach { q ->
              FilterPillChip(
                label = "${q}p",
                selected = settings.preferredQuality == q,
                onClick = { onUpdateSettings { it.copy(preferredQuality = q) } },
              )
            }
          }
          Text("Default Playback Speed", style = MaterialTheme.typography.labelMedium, color = DecanDesktopColors.Slate)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1.0f, 1.25f, 1.5f).forEach { spd ->
              FilterPillChip(
                label = "${spd}x",
                selected = settings.defaultPlaybackSpeed == spd,
                accentSky = true,
                onClick = { onUpdateSettings { it.copy(defaultPlaybackSpeed = spd) } },
              )
            }
          }
          SettingsToggleRow(
            title = "Auto-play next episode",
            subtitle = "Automatically advances to the next episode when playback ends",
            checked = settings.autoPlayNextEpisode,
            onCheckedChange = { v -> onUpdateSettings { it.copy(autoPlayNextEpisode = v) } },
          )
          SettingsToggleRow(
            title = "Auto-load subtitles during playback",
            subtitle = "Enables CC captions by default when available",
            checked = settings.autoLoadSubtitles,
            onCheckedChange = { v -> onUpdateSettings { it.copy(autoLoadSubtitles = v) } },
          )
        }
      }
    }

    // Windows Desktop Integration
    item {
      Surface(
        color = DecanDesktopColors.Surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, DecanDesktopColors.Outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Windows Desktop Integration", style = MaterialTheme.typography.titleLarge, color = DecanDesktopColors.Mist)
          SettingsToggleRow(
            title = "Launch Decan Movie at Windows startup",
            subtitle = "Adds/removes HKCU Windows Run entry (no admin privileges required)",
            checked = settings.launchAtStartup,
            onCheckedChange = { v ->
              WindowsSystemHelper.setWindowsStartupEnabled(v)
              onUpdateSettings { it.copy(launchAtStartup = v) }
            },
          )
          SettingsToggleRow(
            title = "Minimize to Windows System Tray on close",
            subtitle = "Keep background downloads active in the system tray",
            checked = settings.minimizeToTrayOnClose,
            onCheckedChange = { v -> onUpdateSettings { it.copy(minimizeToTrayOnClose = v) } },
          )
          SettingsToggleRow(
            title = "Show Windows desktop notifications",
            subtitle = "Alerts when downloads finish",
            checked = settings.enableDesktopNotifications,
            onCheckedChange = { v -> onUpdateSettings { it.copy(enableDesktopNotifications = v) } },
          )
          SettingsToggleRow(
            title = "Compact movie poster grid",
            subtitle = "Display more titles per row on widescreen monitors",
            checked = settings.compactCards,
            onCheckedChange = { v -> onUpdateSettings { it.copy(compactCards = v) } },
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = DecanDesktopColors.Mist)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DecanDesktopColors.Slate)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = DecanDesktopColors.Crimson),
    )
  }
}
