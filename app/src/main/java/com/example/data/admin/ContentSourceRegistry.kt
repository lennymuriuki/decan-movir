package com.example.data.admin

import androidx.compose.runtime.Immutable
import com.example.util.UrlValidator
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class ContentSourceConfig(
  val id: String = "",
  val displayName: String = "",
  val baseUrl: String = "",
  val refererOrigin: String = "",
  val role: String = ROLE_STREAM_MIRROR,
  val priority: Int = 100,
  val enabled: Boolean = true,
  val isBuiltIn: Boolean = false,
  val isOverridden: Boolean = false,
  val authHeaderName: String = "",
  val secretKeyRef: String = "",
  val notes: String = "",
  val updatedAtMs: Long = 0L,
) {
  companion object {
    const val ROLE_WEB_MIRROR = "WEB_MIRROR"
    const val ROLE_STREAM_MIRROR = "STREAM_MIRROR"
    const val ROLE_NATIVE_API = "NATIVE_API"
    const val ROLE_METADATA_API = "METADATA_API"
    const val ROLE_DIRECT_STREAM = "DIRECT_STREAM"

    val ALL_ROLES =
      listOf(
        ROLE_STREAM_MIRROR,
        ROLE_WEB_MIRROR,
        ROLE_NATIVE_API,
        ROLE_METADATA_API,
        ROLE_DIRECT_STREAM,
      )

    fun roleLabel(role: String): String =
      when (role) {
        ROLE_WEB_MIRROR -> "Web Catalog"
        ROLE_STREAM_MIRROR -> "Stream & Catalog"
        ROLE_NATIVE_API -> "Native API"
        ROLE_METADATA_API -> "Metadata API"
        ROLE_DIRECT_STREAM -> "Direct Feed"
        else -> role
      }
  }
}

/**
 * In-memory runtime registry combining built-in default sources with admin-managed
 * Firestore overrides and custom HTTPS entries.
 *
 * Security invariant: raw secret API keys are never stored in this registry or in
 * public Firestore config documents; only optional header names and alias references
 * (e.g. `TMDB_API_KEY`) are permitted.
 */
object ContentSourceRegistry {
  val DEFAULT_SOURCES: List<ContentSourceConfig> =
    listOf(
      ContentSourceConfig(
        id = "builtin_h5_api",
        displayName = "H5 API Primary",
        baseUrl = "https://h5-api.aoneroom.com",
        refererOrigin = "https://moviebox.ph",
        role = ContentSourceConfig.ROLE_STREAM_MIRROR,
        priority = 10,
        enabled = true,
        isBuiltIn = true,
        notes = "Primary catalog & download endpoint cluster.",
      ),
      ContentSourceConfig(
        id = "builtin_api6_aoneroom",
        displayName = "API6 Cluster",
        baseUrl = "https://api6.aoneroom.com",
        refererOrigin = "https://moviebox.ph",
        role = ContentSourceConfig.ROLE_STREAM_MIRROR,
        priority = 20,
        enabled = true,
        isBuiltIn = true,
        notes = "Secondary API cluster backup.",
      ),
      ContentSourceConfig(
        id = "builtin_123moviesfree",
        displayName = "123MoviesFree Mirror",
        baseUrl = "https://123moviesfree.club",
        refererOrigin = "https://123moviesfree.club",
        role = ContentSourceConfig.ROLE_STREAM_MIRROR,
        priority = 30,
        enabled = true,
        isBuiltIn = true,
        notes = "Web mirror fallback.",
      ),
      ContentSourceConfig(
        id = "builtin_netnaija",
        displayName = "NetNaija Mirror",
        baseUrl = "https://netnaija.film",
        refererOrigin = "https://netnaija.film",
        role = ContentSourceConfig.ROLE_STREAM_MIRROR,
        priority = 40,
        enabled = true,
        isBuiltIn = true,
        notes = "Secondary web mirror fallback.",
      ),
      ContentSourceConfig(
        id = "builtin_api3_native",
        displayName = "Native API Cluster",
        baseUrl = "https://api3.aoneroom.com",
        refererOrigin = "https://api3.aoneroom.com",
        role = ContentSourceConfig.ROLE_NATIVE_API,
        priority = 50,
        enabled = true,
        isBuiltIn = true,
        notes = "Mobile BFF endpoint (subject-api/play-info, rankings, details).",
      ),
      ContentSourceConfig(
        id = "builtin_tmdb",
        displayName = "TMDB Metadata",
        baseUrl = "https://api.themoviedb.org/3",
        refererOrigin = "",
        role = ContentSourceConfig.ROLE_METADATA_API,
        priority = 60,
        enabled = true,
        isBuiltIn = true,
        authHeaderName = "Authorization",
        secretKeyRef = "TMDB_API_KEY",
        notes = "Official movie/TV metadata enrichment (key kept in Secrets).",
      ),
      ContentSourceConfig(
        id = "builtin_jikan",
        displayName = "Jikan Anime API",
        baseUrl = "https://api.jikan.moe/v4",
        refererOrigin = "",
        role = ContentSourceConfig.ROLE_METADATA_API,
        priority = 70,
        enabled = true,
        isBuiltIn = true,
        notes = "Public MyAnimeList metadata API (no key required).",
      ),
      ContentSourceConfig(
        id = "builtin_tvmaze",
        displayName = "TVMaze API",
        baseUrl = "https://api.tvmaze.com",
        refererOrigin = "",
        role = ContentSourceConfig.ROLE_METADATA_API,
        priority = 80,
        enabled = true,
        isBuiltIn = true,
        notes = "Public TV schedule & episode metadata API (no key required).",
      ),
    )

  private val builtInById: Map<String, ContentSourceConfig> =
    DEFAULT_SOURCES.associateBy { it.id }

  private val _sources = MutableStateFlow(DEFAULT_SOURCES)
  val sources: StateFlow<List<ContentSourceConfig>> = _sources.asStateFlow()

  private val BLOCKED_HEADERS =
    setOf("host", "cookie", "set-cookie", "content-length", "transfer-encoding", "connection")

  private val HEADER_NAME_REGEX = Regex("^[a-zA-Z0-9-]{0,64}$")
  private val KEY_REF_REGEX = Regex("^[A-Za-z0-9_.-]{0,48}$")

  fun isBuiltInId(id: String): Boolean = builtInById.containsKey(id)

  fun normalizeBaseUrl(rawUrl: String): String =
    rawUrl.trim().trimEnd('/')

  fun isSafeSourceHeaderName(rawHeader: String): Boolean {
    val clean = rawHeader.trim()
    if (clean.isEmpty()) return true
    if (!HEADER_NAME_REGEX.matches(clean)) return false
    return clean.lowercase(Locale.US) !in BLOCKED_HEADERS
  }

  /**
   * Blocks obvious raw API keys, JWTs, or bearer tokens from being accidentally stored
   * in the publicly readable `content_sources` Firestore collection.
   */
  fun looksLikeRawSecret(rawRef: String): Boolean {
    val clean = rawRef.trim()
    if (clean.isEmpty()) return false
    val lower = clean.lowercase(Locale.US)
    if (clean.length > 48 || clean.any { it.isWhitespace() }) return true
    if (lower.startsWith("bearer") || lower.startsWith("eyj") || lower.startsWith("aiza") ||
      lower.startsWith("sk-") || lower.startsWith("ghp_") || lower.startsWith("xox") ||
      lower.startsWith("ak_")
    ) {
      return true
    }
    // Reject long opaque hex/base64-like tokens (e.g. 32+ lowercase hex chars with no separator)
    if (clean.length >= 28 && !clean.contains('_') && clean.all { it.isLetterOrDigit() }) {
      return true
    }
    return !KEY_REF_REGEX.matches(clean)
  }

  fun validate(source: ContentSourceConfig): String? {
    val name = source.displayName.trim()
    if (name.isEmpty() || name.length > 80) return "Display name must be 1–80 characters."
    val url = normalizeBaseUrl(source.baseUrl)
    if (!UrlValidator.isSafeHttpsUrl(url)) return "Base URL must be a valid https:// address."
    val ref = source.refererOrigin.trim()
    if (ref.isNotEmpty() && !UrlValidator.isSafeHttpsUrl(ref)) {
      return "Referer origin must be empty or a valid https:// address."
    }
    if (source.role !in ContentSourceConfig.ALL_ROLES) return "Select a valid source role."
    if (source.priority !in 0..999) return "Priority must be between 0 and 999."
    if (!isSafeSourceHeaderName(source.authHeaderName)) {
      return "Header name contains invalid characters or a restricted header."
    }
    if (looksLikeRawSecret(source.secretKeyRef)) {
      return "Enter only a short key alias (like TMDB_API_KEY), never a raw secret key or token."
    }
    return null
  }

  fun mergeWithDefaults(remote: List<ContentSourceConfig>): List<ContentSourceConfig> {
    val merged = linkedMapOf<String, ContentSourceConfig>()
    DEFAULT_SOURCES.forEach { merged[it.id] = it }
    remote.forEach { entry ->
      val cleanUrl = normalizeBaseUrl(entry.baseUrl)
      if (entry.id.isBlank() || !UrlValidator.isSafeHttpsUrl(cleanUrl)) return@forEach
      val builtIn = builtInById[entry.id]
      merged[entry.id] =
        entry.copy(
          baseUrl = cleanUrl,
          refererOrigin = entry.refererOrigin.trim().trimEnd('/'),
          isBuiltIn = builtIn != null,
          isOverridden = builtIn != null,
          priority = entry.priority.coerceIn(0, 999),
        )
    }
    return merged.values.sortedWith(
      compareBy<ContentSourceConfig> { it.priority }.thenBy { it.displayName.lowercase(Locale.US) }
    )
  }

  fun applyRemoteOverrides(remote: List<ContentSourceConfig>) {
    _sources.value = mergeWithDefaults(remote)
  }

  fun resetToDefaults() {
    _sources.value = DEFAULT_SOURCES
  }

  fun activeWebDomains(): List<String> =
    _sources.value
      .filter {
        it.enabled &&
          (it.role == ContentSourceConfig.ROLE_STREAM_MIRROR ||
            it.role == ContentSourceConfig.ROLE_WEB_MIRROR)
      }
      .map { normalizeBaseUrl(it.baseUrl) }
      .distinct()

  fun activeStreamDomains(): List<String> =
    _sources.value
      .filter { it.enabled && it.role == ContentSourceConfig.ROLE_STREAM_MIRROR }
      .map { normalizeBaseUrl(it.baseUrl) }
      .distinct()

  fun activeNativeBaseUrl(): String? =
    _sources.value
      .firstOrNull { it.enabled && it.role == ContentSourceConfig.ROLE_NATIVE_API }
      ?.baseUrl
      ?.let(::normalizeBaseUrl)

  fun isNativeApiEnabled(): Boolean =
    _sources.value.any { it.enabled && it.role == ContentSourceConfig.ROLE_NATIVE_API }

  fun refererFor(domain: String): String? {
    val cleanDomain = normalizeBaseUrl(domain)
    return _sources.value
      .firstOrNull { normalizeBaseUrl(it.baseUrl).equals(cleanDomain, ignoreCase = true) }
      ?.refererOrigin
      ?.takeIf { it.isNotBlank() }
  }

  fun healthCheckTargets(): List<ContentSourceConfig> =
    _sources.value.filter { it.enabled && it.role != ContentSourceConfig.ROLE_NATIVE_API }
}
