package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.admin.AdminAppConfig
import com.example.data.admin.CatalogOverride
import com.example.data.admin.MovieReview
import com.example.data.admin.StreamHealthResult
import com.example.data.admin.StreamReport
import com.example.data.cache.MediaResourceCacheManager
import com.example.data.model.Movie

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminOverviewTab(
  cachedMovieCount: Int,
  topSearches: List<Pair<String, Int>>,
  zeroSearches: List<Pair<String, Int>>,
  reports: List<StreamReport>,
  reviews: List<MovieReview>,
  overrides: List<CatalogOverride>,
  config: AdminAppConfig,
  measuredCacheLabel: String,
  healthResults: List<StreamHealthResult>,
  isCheckingHealth: Boolean,
  onRunHealthCheck: () -> Unit,
  onUpdateCacheCapMb: (Int) -> Unit,
  onClearCaches: () -> Unit,
) {
  val openReports = reports.count { it.status == StreamReport.STATUS_OPEN }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AdminMetricCard("Cached Titles", "$cachedMovieCount", Color(0xFF2EE59D), Modifier.weight(1f))
      AdminMetricCard("Open Reports", "$openReports", Color(0xFFF59E0B), Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AdminMetricCard("Reviews", "${reviews.size}", Color(0xFF2D7FF9), Modifier.weight(1f))
      AdminMetricCard("Overrides", "${overrides.size}", Color(0xFFA78BFA), Modifier.weight(1f))
    }

    // Storage / Cache cap control (60 MB default)
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Storage, contentDescription = null, tint = Color(0xFF2EE59D))
            Text("App Cache & Storage Cap", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          }
          Text(measuredCacheLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Text(
          "Default cap is 60 MB to keep Decan Movie fast and lean across all Android phones.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MediaResourceCacheManager.ALLOWED_BUDGET_MB_OPTIONS.forEach { mb ->
            FilterChip(
              selected = config.cacheBudgetMb == mb,
              onClick = { onUpdateCacheCapMb(mb) },
              label = { Text(if (mb >= 1024) "1 GB" else "$mb MB") },
              modifier = Modifier.testTag("admin_cache_cap_$mb"),
            )
          }
        }
        OutlinedButton(onClick = onClearCaches, modifier = Modifier.fillMaxWidth()) {
          Text("Purge Device Disk Cache")
        }
      }
    }

    // Live Stream & API Health Check
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.NetworkCheck, contentDescription = null, tint = Color(0xFF2D7FF9))
            Text("Live Stream & API Health", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          }
          Button(
            onClick = onRunHealthCheck,
            enabled = !isCheckingHealth,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_run_health_check"),
          ) {
            if (isCheckingHealth) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Text("Probe")
            }
          }
        }
        if (healthResults.isEmpty()) {
          Text(
            "Tap Probe to test live MovieBox /subject/download endpoints and CDN Range responses.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          healthResults.forEach { res ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Icon(
                  imageVector = if (res.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                  contentDescription = null,
                  tint = if (res.ok) Color(0xFF2EE59D) else Color(0xFFEF4444),
                  modifier = Modifier.size(18.dp),
                )
                Column {
                  Text(res.label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(res.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              Text("HTTP ${res.httpCode}", style = MaterialTheme.typography.labelSmall, color = if (res.ok) Color(0xFF2EE59D) else Color(0xFFEF4444))
            }
          }
        }
      }
    }

    // Search Analytics
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Search Analytics (Session)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        Text("Top Queries", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (topSearches.isEmpty()) {
          Text("No searches recorded yet.", style = MaterialTheme.typography.bodySmall)
        } else {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            topSearches.take(8).forEach { (q, count) ->
              FilterChip(selected = false, onClick = {}, label = { Text("$q ($count)") })
            }
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text("Zero-Result Searches", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (zeroSearches.isEmpty()) {
          Text("None yet.", style = MaterialTheme.typography.bodySmall)
        } else {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            zeroSearches.take(8).forEach { (q, count) ->
              FilterChip(selected = false, onClick = {}, label = { Text("$q ($count)") })
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun AdminMetricCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = accent)
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminCatalogTab(
  overrides: List<CatalogOverride>,
  searchResults: List<Movie>,
  isSearching: Boolean,
  onSearchImport: (String) -> Unit,
  onSaveOverride: (CatalogOverride) -> Unit,
  onDeleteOverride: (String) -> Unit,
) {
  var importQuery by remember { mutableStateOf("") }
  var title by remember { mutableStateOf("") }
  var movieId by remember { mutableStateOf("") }
  var posterUrl by remember { mutableStateOf("") }
  var backdropUrl by remember { mutableStateOf("") }
  var genre by remember { mutableStateOf("Action") }
  var releaseYear by remember { mutableStateOf("2025") }
  var ageRating by remember { mutableStateOf("PG-13") }
  var synopsis by remember { mutableStateOf("") }
  var streamUrl by remember { mutableStateOf("") }
  var streamFormat by remember { mutableStateOf("MP4") }
  var subtitleUrl by remember { mutableStateOf("") }
  var subtitleLang by remember { mutableStateOf("English") }
  var audioLang by remember { mutableStateOf("Original") }
  var status by remember { mutableStateOf(CatalogOverride.STATUS_PUBLISHED) }
  var featured by remember { mutableStateOf(false) }
  var pickedPosterPreview by remember { mutableStateOf<String?>(null) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pickedPosterPreview = uri.toString()
      }
    }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // One-Click Importer
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("One-Click API Importer", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = importQuery,
            onValueChange = { importQuery = it },
            label = { Text("Search TMDB / MovieBox / Jikan / iTunes") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("admin_import_query_input"),
          )
          Button(
            onClick = { onSearchImport(importQuery.trim()) },
            enabled = importQuery.trim().length >= 2 && !isSearching,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            if (isSearching) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.Search, contentDescription = "Search catalog")
          }
        }
        searchResults.take(5).forEach { hit ->
          OutlinedButton(
            onClick = {
              movieId = hit.id
              title = hit.title
              posterUrl = hit.posterUrl
              backdropUrl = hit.backdropUrl
              genre = hit.genre
              releaseYear = hit.releaseYear
              ageRating = hit.contentRating.ifBlank { "PG-13" }
              synopsis = hit.synopsis
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              "Import: ${hit.title} (${hit.releaseYear.ifBlank { "—" }}) • ${hit.sourceProvider}",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }

    // Catalog Override Editor
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Create / Update Title", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = releaseYear, onValueChange = { releaseYear = it }, label = { Text("Year") }, singleLine = true, modifier = Modifier.width(88.dp))
          OutlinedTextField(value = ageRating, onValueChange = { ageRating = it }, label = { Text("Rating") }, singleLine = true, modifier = Modifier.width(88.dp))
        }
        OutlinedTextField(value = synopsis, onValueChange = { synopsis = it }, label = { Text("Synopsis") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = posterUrl, onValueChange = { posterUrl = it }, label = { Text("Poster URL (2:3)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = backdropUrl, onValueChange = { backdropUrl = it }, label = { Text("Backdrop URL (16:9)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        OutlinedButton(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Preview Local Poster (Photo Picker)")
        }

        val previewImg = pickedPosterPreview ?: posterUrl.takeIf { it.isNotBlank() }
        if (previewImg != null) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              AsyncImage(
                model = previewImg,
                contentDescription = "2:3 Poster Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(72.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)),
              )
              Text("2:3 Poster", style = MaterialTheme.typography.labelSmall)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
              AsyncImage(
                model = backdropUrl.takeIf { it.isNotBlank() } ?: previewImg,
                contentDescription = "16:9 Backdrop Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)),
              )
              Text("16:9 Hero", style = MaterialTheme.typography.labelSmall)
            }
          }
        }

        OutlinedTextField(value = streamUrl, onValueChange = { streamUrl = it }, label = { Text("External Stream URL (MP4 / HLS / DASH)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("MP4", "HLS", "DASH").forEach { fmt ->
            FilterChip(selected = streamFormat == fmt, onClick = { streamFormat = fmt }, label = { Text(fmt) })
          }
        }
        OutlinedTextField(value = subtitleUrl, onValueChange = { subtitleUrl = it }, label = { Text("Subtitle URL (.srt / .vtt)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = subtitleLang, onValueChange = { subtitleLang = it }, label = { Text("Sub Lang") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = audioLang, onValueChange = { audioLang = it }, label = { Text("Audio Lang") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(CatalogOverride.STATUS_DRAFT, CatalogOverride.STATUS_SCHEDULED, CatalogOverride.STATUS_PUBLISHED).forEach { st ->
            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Featured in Hero Carousel", style = MaterialTheme.typography.bodySmall)
          Switch(checked = featured, onCheckedChange = { featured = it })
        }
        Button(
          enabled = title.trim().isNotEmpty(),
          onClick = {
            onSaveOverride(
              CatalogOverride(
                movieId = movieId.ifBlank { title.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_") },
                title = title.trim(),
                posterUrl = posterUrl.trim(),
                backdropUrl = backdropUrl.trim(),
                synopsis = synopsis.trim(),
                genre = genre.trim(),
                releaseYear = releaseYear.trim(),
                ageRating = ageRating.trim(),
                streamUrl = streamUrl.trim(),
                streamFormat = streamFormat,
                subtitleUrl = subtitleUrl.trim(),
                subtitleLang = subtitleLang.trim(),
                audioLang = audioLang.trim(),
                status = status,
                featured = featured,
              )
            )
          },
          modifier = Modifier.fillMaxWidth().testTag("admin_save_catalog_override"),
        ) {
          Text("Save Title Override")
        }
      }
    }

    if (overrides.isNotEmpty()) {
      Text("Saved Catalog Overrides (${overrides.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
      overrides.forEach { item ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(item.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("${item.status} • ${item.genre} • ${item.streamFormat}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { onDeleteOverride(item.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
              Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete override")
            }
          }
        }
      }
    }
  }
}
