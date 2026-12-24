package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.admin.AdminRepository
import com.example.util.AppCrashLogStore
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private data class HelpFaqItem(
  val question: String,
  val answer: String,
  val keywords: String,
)

private val DEFAULT_FAQS =
  listOf(
    HelpFaqItem(
      question = "Why is a movie buffering or not playing?",
      answer =
        "The player automatically tries backup servers after 10 seconds if a stream stalls or returns HTTP 429. You can also tap Settings inside the player to pick a lower quality (360p/480p) or Auto adaptive quality, or use Report on the movie page so the admin team can inspect the link.",
      keywords = "stream buffering slow 429 error unavailable playback",
    ),
    HelpFaqItem(
      question = "Single vs. Multi-Download — which should I use?",
      answer =
        "Single (1 at a time) downloads files sequentially so each movie finishes faster on slower internet. Multi (Parallel) downloads multiple movies or episodes at the same time. Switch anytime in Settings or using the quick chip in Downloads.",
      keywords = "single multi download parallel queue slow internet",
    ),
    HelpFaqItem(
      question = "How do Wi-Fi Only downloads work?",
      answer =
        "Turn on Wi-Fi Only in Downloads or Settings. Active and queued downloads pause automatically on mobile data and resume once you connect to Wi-Fi.",
      keywords = "wifi metered cellular data pause resume",
    ),
    HelpFaqItem(
      question = "How do I share or export movies to another folder or phone?",
      answer =
        "Open Downloads, tap the ⋮ menu on any completed download or local phone video, and choose Share or Export File. To export multiple videos at once, tap Manage, select your titles, and press Export to pick a destination folder.",
      keywords = "export share fileprovider folder batch transfer usb",
    ),
    HelpFaqItem(
      question = "How do I load my own subtitles (.srt / .vtt)?",
      answer =
        "While watching a movie, tap CC (Subtitles) and choose Load Local .SRT / .VTT File. You can also adjust caption size, color, background opacity, and sync timing (-0.5s / +0.5s).",
      keywords = "subtitles captions srt vtt local timing sync",
    ),
    HelpFaqItem(
      question = "How do likes, comments, and reviews work?",
      answer =
        "Tap the heart on any movie detail page or long-press any movie poster to like, save to Watchlist, share, or report an issue. Likes work locally in Guest Mode; sign in with Google in Settings to sync likes, post comments/ratings, and like other viewers' comments at no cost.",
      keywords = "like heart comment review rating poster guest google sign in",
    ),
    HelpFaqItem(
      question = "How do I free up storage space?",
      answer =
        "The cache cap defaults to 60 MB. Open Settings → Storage & Media Cache to view your breakdown (Posters, HTTP Metadata, Catalog Snapshots, Partial Temp Downloads) and clear individual buckets anytime.",
      keywords = "storage cache 60mb clear space full cleanup",
    ),
  )

private val BUG_CATEGORIES = listOf("Playback", "Downloads", "Subtitles", "Crash/Freeze", "UI/Layout", "Other")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpAndSupportScreen(
  isSignedIn: Boolean,
  userDisplayName: String?,
  initialCategory: String = "Playback",
  initialDescription: String = "",
  onBack: () -> Unit,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val adminRepo = remember(context) { AdminRepository(context) }

  var faqSearch by remember { mutableStateOf("") }
  var expandedIndex by remember { mutableStateOf<Int?>(0) }

  var selectedCategory by remember {
    mutableStateOf(initialCategory.takeIf { it in BUG_CATEGORIES } ?: "Playback")
  }
  var bugDescription by remember { mutableStateOf(initialDescription) }
  var attachDiagnostics by remember { mutableStateOf(true) }
  var isSubmitting by remember { mutableStateOf(false) }
  var showLogsDialog by remember { mutableStateOf(false) }

  val filteredFaqs =
    remember(faqSearch) {
      val q = faqSearch.trim().lowercase()
      if (q.isBlank()) DEFAULT_FAQS
      else {
        DEFAULT_FAQS.filter {
          it.question.lowercase().contains(q) ||
            it.answer.lowercase().contains(q) ||
            it.keywords.contains(q)
        }
      }
    }

  val diagnosticsText =
    remember(showLogsDialog, attachDiagnostics) {
      AppCrashLogStore.exportDiagnosticReport(context)
    }

  if (showLogsDialog) {
    AlertDialog(
      onDismissRequest = { showLogsDialog = false },
      title = { Text("Device Diagnostics") },
      text = {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = 320.dp)
              .verticalScroll(rememberScrollState()),
        ) {
          Text(
            text = diagnosticsText,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            clipboardManager.setText(AnnotatedString(diagnosticsText))
            onNotify("Copied diagnostic summary")
          },
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Copy")
        }
      },
      dismissButton = {
        TextButton(onClick = { showLogsDialog = false }) { Text("Close") }
      },
    )
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("help_support_screen"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("help_back_button"),
      ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Help & Report Bug",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Decan Movie v${BuildConfig.VERSION_NAME} • Free built-in support",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Bug Report Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          shape = MaterialTheme.shapes.large,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().testTag("bug_report_card"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.BugReport,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
              )
              Text(
                text = "Report a Bug or Issue",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              BUG_CATEGORIES.forEach { cat ->
                FilterChip(
                  selected = selectedCategory == cat,
                  onClick = { selectedCategory = cat },
                  label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                  modifier = Modifier.testTag("bug_category_$cat"),
                )
              }
            }

            OutlinedTextField(
              value = bugDescription,
              onValueChange = { if (it.length <= 1000) bugDescription = it },
              label = { Text("What happened? (Steps, movie title, or error)") },
              minLines = 3,
              maxLines = 6,
              modifier = Modifier.fillMaxWidth().testTag("bug_description_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = "Attach device diagnostics",
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Helps spot crashes & playback errors (no passwords/keys)",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = attachDiagnostics,
                onCheckedChange = { attachDiagnostics = it },
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  val formatted =
                    buildString {
                      appendLine("[Decan Movie Bug Report]")
                      appendLine("Category: $selectedCategory")
                      appendLine("Details: ${bugDescription.trim().ifBlank { "(none)" }}")
                      if (attachDiagnostics) {
                        appendLine()
                        appendLine(diagnosticsText.take(1200))
                      }
                    }
                  clipboardManager.setText(AnnotatedString(formatted))
                  onNotify("Bug report copied to clipboard")
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("copy_bug_report_button"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Report")
              }
              Button(
                enabled = !isSubmitting && bugDescription.trim().isNotEmpty(),
                onClick = {
                  val user =
                    if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth.currentUser else null
                  if (!isSignedIn || user == null) {
                    onNotify("Sign in with Google in Settings to send directly, or tap Copy Report.")
                    return@Button
                  }
                  scope.launch {
                    isSubmitting = true
                    adminRepo
                      .submitBugReport(
                        reporterUid = user.uid,
                        reporterName = userDisplayName ?: user.displayName ?: user.email?.substringBefore("@") ?: "Viewer",
                        category = selectedCategory,
                        description = bugDescription.trim(),
                        diagnosticsSummary = if (attachDiagnostics) diagnosticsText.take(1500) else "",
                      )
                      .onSuccess {
                        bugDescription = ""
                        onNotify("Bug report sent to support. Thank you!")
                      }
                      .onFailure { err ->
                        onNotify(err.localizedMessage ?: "Failed to submit bug report")
                      }
                    isSubmitting = false
                  }
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("submit_bug_report_button"),
              ) {
                if (isSubmitting) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                  Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Send Report")
                }
              }
            }

            if (!isSignedIn) {
              Text(
                text = "Guest mode: sign in with Google in Settings to send directly, or use Copy Report.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            TextButton(
              onClick = { showLogsDialog = true },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Text("View Recent Diagnostic Logs")
            }
          }
        }
      }

      // Find Help / FAQ Search Header
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Find Help (FAQ)",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
          )
          OutlinedTextField(
            value = faqSearch,
            onValueChange = { faqSearch = it },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Search buffering, downloads, subtitles, likes…") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("help_faq_search_input"),
          )
        }
      }

      itemsIndexed(filteredFaqs, key = { idx, item -> "${idx}_${item.question}" }) { idx, faq ->
        val expanded = expandedIndex == idx
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          shape = MaterialTheme.shapes.medium,
          modifier =
            Modifier.fillMaxWidth()
              .clickable { expandedIndex = if (expanded) null else idx },
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = faq.question,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
              Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            AnimatedVisibility(visible = expanded) {
              Text(
                text = faq.answer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
