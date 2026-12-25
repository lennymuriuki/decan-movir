package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.admin.ContentSourceConfig
import com.example.data.admin.ContentSourceRegistry
import com.example.data.admin.StreamHealthResult

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSourcesTab(
  sources: List<ContentSourceConfig>,
  sourceHealthMap: Map<String, StreamHealthResult>,
  probingSourceId: String?,
  isSaving: Boolean,
  onSaveSource: (ContentSourceConfig) -> Unit,
  onToggleSource: (ContentSourceConfig, Boolean) -> Unit,
  onDeleteOrResetSource: (ContentSourceConfig) -> Unit,
  onProbeSource: (ContentSourceConfig) -> Unit,
  onRefreshSources: () -> Unit,
) {
  var editingSource by remember { mutableStateOf<ContentSourceConfig?>(null) }
  var isCreatingNew by remember { mutableStateOf(false) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Security notice about private API keys
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Icon(
          imageVector = Icons.Filled.Security,
          contentDescription = null,
          tint = Color(0xFFF59E0B),
          modifier = Modifier.size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            "Source Registry & Key Safety",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            "Built-in defaults remain intact and can be edited, toggled, or reset anytime. Never paste private API keys here—keep secrets in AI Studio Secrets (or a backend proxy) and enter only the header name and key alias (e.g. TMDB_API_KEY).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Header actions row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = {
          isCreatingNew = true
          editingSource =
            ContentSourceConfig(
              id = "",
              displayName = "",
              baseUrl = "https://",
              refererOrigin = "",
              role = ContentSourceConfig.ROLE_STREAM_MIRROR,
              priority = ((sources.maxOfOrNull { it.priority } ?: 80) + 10).coerceAtMost(999),
              enabled = true,
              isBuiltIn = false,
            )
        },
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("admin_add_source_button"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(" Add Source")
      }
      OutlinedButton(
        onClick = onRefreshSources,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_refresh_sources_button"),
      ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(" Sync")
      }
    }

    // Active summary chips
    val enabledCount = sources.count { it.enabled }
    val customCount = sources.count { !it.isBuiltIn }
    val editedCount = sources.count { it.isBuiltIn && it.isOverridden }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AdminMetricCard("Active", "$enabledCount/${sources.size}", Color(0xFF2EE59D), Modifier.weight(1f))
      AdminMetricCard("Edited", "$editedCount", Color(0xFF2D7FF9), Modifier.weight(1f))
      AdminMetricCard("Custom", "$customCount", Color(0xFFA78BFA), Modifier.weight(1f))
    }

    // Source cards
    sources.forEach { source ->
      val health = sourceHealthMap[source.id]
      val isProbingThis = probingSourceId == source.id
      SourceConfigCard(
        source = source,
        health = health,
        isProbing = isProbingThis,
        isSaving = isSaving,
        onToggle = { checked -> onToggleSource(source, checked) },
        onProbe = { onProbeSource(source) },
        onEdit = {
          isCreatingNew = false
          editingSource = source
        },
        onDeleteOrReset = { onDeleteOrResetSource(source) },
      )
    }
  }

  editingSource?.let { draft ->
    SourceEditorDialog(
      initial = draft,
      isCreating = isCreatingNew,
      isSaving = isSaving,
      onDismiss = { editingSource = null },
      onSave = { updated ->
        onSaveSource(updated)
        editingSource = null
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceConfigCard(
  source: ContentSourceConfig,
  health: StreamHealthResult?,
  isProbing: Boolean,
  isSaving: Boolean,
  onToggle: (Boolean) -> Unit,
  onProbe: () -> Unit,
  onEdit: () -> Unit,
  onDeleteOrReset: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("admin_source_card_${source.id}"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = source.displayName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color =
              if (source.enabled) MaterialTheme.colorScheme.onSurface
              else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = source.baseUrl,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Switch(
          checked = source.enabled,
          onCheckedChange = onToggle,
          enabled = !isSaving,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_source_toggle_${source.id}"),
        )
      }

      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SourceBadge(
          label = "#${source.priority}",
          tint = Color(0xFF2D7FF9),
        )
        SourceBadge(
          label = ContentSourceConfig.roleLabel(source.role),
          tint = Color(0xFF2EE59D),
        )
        SourceBadge(
          label =
            when {
              source.isBuiltIn && source.isOverridden -> "Built-in • Edited"
              source.isBuiltIn -> "Built-in"
              else -> "Custom"
            },
          tint =
            when {
              source.isBuiltIn && source.isOverridden -> Color(0xFFF59E0B)
              source.isBuiltIn -> MaterialTheme.colorScheme.onSurfaceVariant
              else -> Color(0xFFA78BFA)
            },
        )
        if (source.secretKeyRef.isNotBlank() || source.authHeaderName.isNotBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(6.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color(0xFFF59E0B))
              Text(
                text = listOf(source.authHeaderName, source.secretKeyRef).filter { it.isNotBlank() }.joinToString(": "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      if (source.notes.isNotBlank()) {
        Text(
          text = source.notes,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (health != null) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = if (health.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = if (health.ok) Color(0xFF2EE59D) else Color(0xFFEF4444),
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = "HTTP ${health.httpCode} • ${health.latencyMs}ms • ${health.detail}",
            style = MaterialTheme.typography.labelSmall,
            color = if (health.ok) Color(0xFF2EE59D) else Color(0xFFEF4444),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onProbe,
          enabled = !isProbing,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_source_probe_${source.id}"),
        ) {
          if (isProbing) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.Filled.NetworkCheck, contentDescription = "Test source health")
          }
        }
        IconButton(
          onClick = onEdit,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_source_edit_${source.id}"),
        ) {
          Icon(Icons.Filled.Edit, contentDescription = "Edit source")
        }
        if (!source.isBuiltIn) {
          IconButton(
            onClick = onDeleteOrReset,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_source_delete_${source.id}"),
          ) {
            Icon(
              Icons.Filled.DeleteOutline,
              contentDescription = "Delete custom source",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        } else if (source.isOverridden) {
          IconButton(
            onClick = onDeleteOrReset,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_source_reset_${source.id}"),
          ) {
            Icon(
              Icons.Filled.RestartAlt,
              contentDescription = "Reset built-in source to default",
              tint = Color(0xFFF59E0B),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SourceBadge(
  label: String,
  tint: Color,
) {
  Surface(
    color = tint.copy(alpha = 0.14f),
    shape = RoundedCornerShape(6.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = tint,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceEditorDialog(
  initial: ContentSourceConfig,
  isCreating: Boolean,
  isSaving: Boolean,
  onDismiss: () -> Unit,
  onSave: (ContentSourceConfig) -> Unit,
) {
  var displayName by remember(initial) { mutableStateOf(initial.displayName) }
  var baseUrl by remember(initial) { mutableStateOf(initial.baseUrl) }
  var refererOrigin by remember(initial) { mutableStateOf(initial.refererOrigin) }
  var role by remember(initial) { mutableStateOf(initial.role) }
  var priorityText by remember(initial) { mutableStateOf(initial.priority.toString()) }
  var authHeaderName by remember(initial) { mutableStateOf(initial.authHeaderName) }
  var secretKeyRef by remember(initial) { mutableStateOf(initial.secretKeyRef) }
  var notes by remember(initial) { mutableStateOf(initial.notes) }
  var enabled by remember(initial) { mutableStateOf(initial.enabled) }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (isCreating) "Add Source" else "Edit ${initial.displayName}",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = displayName,
          onValueChange = {
            displayName = it
            errorText = null
          },
          label = { Text("Display Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("source_editor_name"),
        )
        OutlinedTextField(
          value = baseUrl,
          onValueChange = {
            baseUrl = it
            errorText = null
          },
          label = { Text("Base URL (https://)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("source_editor_url"),
        )
        OutlinedTextField(
          value = refererOrigin,
          onValueChange = {
            refererOrigin = it
            errorText = null
          },
          label = { Text("Referer Origin (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("source_editor_referer"),
        )
        Text("Source Role", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ContentSourceConfig.ALL_ROLES.forEach { option ->
            FilterChip(
              selected = role == option,
              onClick = { role = option },
              label = { Text(ContentSourceConfig.roleLabel(option), style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        OutlinedTextField(
          value = priorityText,
          onValueChange = { priorityText = it.filter(Char::isDigit).take(3) },
          label = { Text("Priority (0 = tried first, max 999)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("source_editor_priority"),
        )
        OutlinedTextField(
          value = authHeaderName,
          onValueChange = {
            authHeaderName = it
            errorText = null
          },
          label = { Text("Header Name (optional, e.g. x-api-key)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("source_editor_header"),
        )
        OutlinedTextField(
          value = secretKeyRef,
          onValueChange = {
            secretKeyRef = it
            errorText = null
          },
          label = { Text("Key Alias Only (e.g. TMDB_API_KEY)") },
          supportingText = { Text("Do not paste raw secret keys or tokens here.") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("source_editor_key_ref"),
        )
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it.take(300) },
          label = { Text("Notes (optional)") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Enabled", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        errorText?.let { err ->
          Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isSaving,
        onClick = {
          val candidate =
            initial.copy(
              displayName = displayName.trim(),
              baseUrl = baseUrl.trim(),
              refererOrigin = refererOrigin.trim(),
              role = role,
              priority = priorityText.toIntOrNull()?.coerceIn(0, 999) ?: 100,
              authHeaderName = authHeaderName.trim(),
              secretKeyRef = secretKeyRef.trim(),
              notes = notes.trim(),
              enabled = enabled,
            )
          val validationErr = ContentSourceRegistry.validate(candidate)
          if (validationErr != null) {
            errorText = validationErr
          } else {
            onSave(candidate)
          }
        },
        modifier = Modifier.testTag("source_editor_save_button"),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}
