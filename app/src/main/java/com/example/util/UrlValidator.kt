package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

object UrlValidator {
  fun isSafeHttpsUrl(rawUrl: String?): Boolean {
    val clean = rawUrl?.trim().orEmpty()
    if (clean.isEmpty()) return false
    val uri = runCatching { java.net.URI(clean) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
    val host = uri.host?.lowercase(Locale.US) ?: return false
    return scheme == "https" && host.isNotBlank() && !host.contains("..")
  }

  fun openExternalUrl(
    context: Context,
    rawUrl: String?,
  ): Result<Unit> {
    val clean = rawUrl?.trim().orEmpty()
    if (!isSafeHttpsUrl(clean)) {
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
}
