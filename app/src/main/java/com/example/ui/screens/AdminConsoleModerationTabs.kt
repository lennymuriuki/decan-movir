package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.admin.AdminAppConfig
import com.example.data.admin.BugReport
import com.example.data.admin.HomeAnnouncement
import com.example.data.admin.ManagedUserRole
import com.example.data.admin.MovieReview
import com.example.data.admin.StreamReport

@Composable
fun AdminMerchandisingTab(
  config: AdminAppConfig,
  onSaveConfig: (AdminAppConfig) -> Unit,
) {
  var heroTitle by remember(config) { mutableStateOf(config.heroTitleOverride) }
  var heroMovieId by remember(config) { mutableStateOf(config.heroMovieId) }
  var collectionTitle by remember(config) { mutableStateOf(config.customCollectionTitle) }
  var collectionGenre by remember(config) { mutableStateOf(config.customCollectionGenre) }
  var banner by remember(config) { mutableStateOf(config.maintenanceBanner) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Hero Banner Scheduler", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        OutlinedTextField(value = heroTitle, onValueChange = { heroTitle = it }, label = { Text("Hero Spotlight Title Override") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = heroMovieId, onValueChange = { heroMovieId = it }, label = { Text("Hero Target Movie ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Custom Collection Row Builder", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        OutlinedTextField(value = collectionTitle, onValueChange = { collectionTitle = it }, label = { Text("Row Title (e.g. Weekend Picks)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = collectionGenre, onValueChange = { collectionGenre = it }, label = { Text("Filter Genre (e.g. Sci-Fi, Action)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = banner, onValueChange = { banner = it }, label = { Text("Home Notice / Maintenance Banner") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
        Button(
          onClick = {
            onSaveConfig(
              config.copy(
                heroTitleOverride = heroTitle.trim(),
                heroMovieId = heroMovieId.trim(),
                customCollectionTitle = collectionTitle.trim(),
                customCollectionGenre = collectionGenre.trim(),
                maintenanceBanner = banner.trim(),
              )
            )
          },
          modifier = Modifier.fillMaxWidth().testTag("admin_save_merchandising"),
        ) {
          Text("Publish Home Merchandising")
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminModerationTab(
  reviews: List<MovieReview>,
  reports: List<StreamReport>,
  bugReports: List<BugReport> = emptyList(),
  roles: List<ManagedUserRole>,
  announcements: List<HomeAnnouncement>,
  onFlagReview: (String, Boolean) -> Unit,
  onDeleteReview: (String) -> Unit,
  onUpdateReportStatus: (String, String) -> Unit,
  onUpdateBugReportStatus: (String, String) -> Unit = { _, _ -> },
  onUpsertRole: (uid: String, name: String, role: String, banned: Boolean) -> Unit,
  onPublishAnnouncement: (title: String, msg: String, targetId: String) -> Unit,
) {
  var annTitle by remember { mutableStateOf("") }
  var annBody by remember { mutableStateOf("") }
  var annTarget by remember { mutableStateOf("") }

  var roleUid by remember { mutableStateOf("") }
  var roleName by remember { mutableStateOf("") }
  var roleValue by remember { mutableStateOf("MODERATOR") }
  var roleBanned by remember { mutableStateOf(false) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Announcement composer
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Filled.Campaign, contentDescription = null, tint = Color(0xFFF59E0B))
          Text("In-App Alert Composer", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
        OutlinedTextField(value = annTitle, onValueChange = { annTitle = it }, label = { Text("Alert Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = annBody, onValueChange = { annBody = it }, label = { Text("Alert Message") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = annTarget, onValueChange = { annTarget = it }, label = { Text("Target Movie ID (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(
          enabled = annTitle.trim().isNotEmpty() && annBody.trim().isNotEmpty(),
          onClick = {
            onPublishAnnouncement(annTitle.trim(), annBody.trim(), annTarget.trim())
            annTitle = ""
            annBody = ""
            annTarget = ""
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Publish In-App Alert")
        }
        Text(
          "Note: Remote background FCM push alerts require Firebase Cloud Messaging server setup.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (announcements.isNotEmpty()) {
          announcements.take(3).forEach { a ->
            Text("• ${a.title}: ${a.message}", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }

    // Broken-link Reports
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Broken-Link Reports (${reports.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        if (reports.isEmpty()) {
          Text("No broken-stream reports submitted.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          reports.take(15).forEach { r ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 4.dp)) {
              Text("${r.movieTitle} • ${r.status}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
              Text(r.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onUpdateReportStatus(r.id, StreamReport.STATUS_RESOLVED) }) {
                  Icon(Icons.Filled.Check, contentDescription = null)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Resolve")
                }
                OutlinedButton(onClick = { onUpdateReportStatus(r.id, StreamReport.STATUS_DISMISSED) }) {
                  Text("Dismiss")
                }
              }
            }
          }
        }
      }
    }

    // User Bug Reports Queue
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("admin_bug_reports_card"),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Bug Reports (${bugReports.count { it.status == StreamReport.STATUS_OPEN }} open / ${bugReports.size})",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
        if (bugReports.isEmpty()) {
          Text(
            "No bug reports submitted yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          bugReports.take(15).forEach { bug ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                "${bug.category} • ${bug.reporterName} [${bug.status}]",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                bug.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (bug.diagnosticsSummary.isNotBlank()) {
                Text(
                  text = bug.diagnosticsSummary.take(260),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { onUpdateBugReportStatus(bug.id, StreamReport.STATUS_RESOLVED) },
                ) {
                  Icon(Icons.Filled.Check, contentDescription = null)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Resolve")
                }
                OutlinedButton(
                  onClick = { onUpdateBugReportStatus(bug.id, StreamReport.STATUS_DISMISSED) },
                ) {
                  Text("Dismiss")
                }
              }
            }
          }
        }
      }
    }

    // Community Reviews Moderation
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Review Moderation (${reviews.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        if (reviews.isEmpty()) {
          Text("No user reviews yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          reviews.take(15).forEach { rev ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${rev.movieTitle} • ${rev.rating}/10 (${rev.userName})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Text(rev.reviewText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              IconButton(onClick = { onFlagReview(rev.id, !rev.flagged) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.Flag, contentDescription = "Toggle flag", tint = if (rev.flagged) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant)
              }
              IconButton(onClick = { onDeleteReview(rev.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete review")
              }
            }
          }
        }
      }
    }

    // Role & Ban Management
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("User Roles & Access", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        OutlinedTextField(value = roleUid, onValueChange = { roleUid = it }, label = { Text("Firebase User UID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = roleName, onValueChange = { roleName = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("VIEWER", "MODERATOR", "EDITOR").forEach { r ->
            FilterChip(selected = roleValue == r, onClick = { roleValue = r }, label = { Text(r) })
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Restrict / Ban Account", style = MaterialTheme.typography.bodySmall)
          Switch(checked = roleBanned, onCheckedChange = { roleBanned = it })
        }
        Button(
          enabled = roleUid.trim().isNotEmpty(),
          onClick = {
            onUpsertRole(roleUid.trim(), roleName.trim(), roleValue, roleBanned)
            roleUid = ""
            roleName = ""
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Save Role")
        }
        roles.take(10).forEach { u ->
          Text("• ${u.displayName.ifBlank { u.uid }} — ${u.role}${if (u.banned) " (BANNED)" else ""}", style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
fun AdminPlansAndLogsTab(diagnosticReport: String) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Subscription Plans (Schema Only)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        Text(
          "Live M-Pesa STK Push and Google Play Billing require a secure server-side payment backend and merchant verification. No real charges or simulated payments are processed in-app.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("• Free Tier: Full streaming, downloads, 60 MB cache cap", style = MaterialTheme.typography.labelSmall)
        Text("• Future Supporter Tier: Planned backend hook", style = MaterialTheme.typography.labelSmall)
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Device Diagnostics Summary", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        Text(
          text = diagnosticReport.take(2500),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
