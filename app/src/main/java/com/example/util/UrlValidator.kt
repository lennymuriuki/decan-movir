package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

object UrlValidator {
  private val ALLOWED_UPDATE_HOSTS =
    setOf(
      "github.com",
      "www.github.com",
      "api.github.com",
      "objects.githubusercontent.com",
      "release-assets.githubusercontent.com",
      "raw.githubusercontent.com",
    )

  fun isSafeHttpsUrl(rawUrl: String?): Boolean {
    val clean = rawUrl?.trim().orEmpty()
    if (clean.isEmpty()) return false
    val uri = runCatching { URI_PARSE(clean) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
    val host = uri.host?.lowercase(Locale.US) ?: return false
    return scheme == "https" && host.isNotBlank() && !host.contains("..")
  }

  fun isAllowedGitHubUpdateUrl(rawUrl: String?): Boolean {
    val clean = rawUrl?.trim().orEmpty()
    if (!isSafeHttpsUrl(clean)) return false
    val host =
      runCatching { URI_PARSE(clean).host?.lowercase(Locale.US) }.getOrNull()
        ?: return false
    return host in ALLOWED_UPDATE_HOSTS || host.endsWith(".githubusercontent.com")
  }

  fun openExternalUrl(
    context: Context,
    rawUrl: String?,
    requireGitHubUpdateHost: Boolean = false,
  ): Result<Unit> {
    val clean = rawUrl?.trim().orEmpty()
    val allowed =
      if (requireGitHubUpdateHost) isAllowedGitHubUpdateUrl(clean) else isSafeHttpsUrl(clean)
    if (!allowed) {
      return Result.failure(IllegalArgumentException("Blocked unsafe or non-HTTPS URL."))
    }
    return runCatching {
      val intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
          addCategory(Intent.CATEGORY_BROWSABLE)
        }
      context.startActivity(intent)
    }
  }

  private fun URI_PARSE(raw: String): java.net.URI = java.net.URI(raw)
}
