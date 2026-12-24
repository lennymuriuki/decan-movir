package com.example.data.remote.moviebox

import com.example.data.model.Movie
import com.example.data.model.MovieRail
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class MovieBoxEngine(
  private val client: OkHttpClient = createDefaultClient(),
) {
  private val deviceId = MovieBoxCrypto.generateDeviceId()
  private val tokenMutex = Mutex()
  private val webTokenMutex = Mutex()
  private val streamIdCache = ConcurrentHashMap<String, String>()
  private val detailPathCache = ConcurrentHashMap<String, String>()
  private val captionsCache = ConcurrentHashMap<String, List<MovieBoxSubtitle>>()
  private val hostBlockedUntilMs = ConcurrentHashMap<String, Long>()
  @Volatile private var bearerToken: String? = null
  @Volatile private var webBearerToken: String? = null
  @Volatile private var nativeBlockedUntilMs: Long = 0L
  @Volatile private var detailRecBlockedUntilMs: Long = 0L
  @Volatile private var searchWebCooldownUntilMs: Long = 0L

  private fun isHostBlocked(domain: String): Boolean {
    val until = hostBlockedUntilMs[domain] ?: return false
    return System.currentTimeMillis() < until
  }

  private fun markHostBlocked(domain: String, cooldownMs: Long = HOST_COOLDOWN_MS) {
    hostBlockedUntilMs[domain] = System.currentTimeMillis() + cooldownMs
  }

  private fun refererOriginForDomain(domain: String): String =
    if (domain.contains("aoneroom.com", ignoreCase = true)) "https://moviebox.ph" else domain

  private fun cleanTitleForSlugSearch(raw: String): String =
    raw
      .replace(Regex("\\[[^\\]]*]"), " ")
      .replace(Regex("\\((?:19|20)\\d{2}\\)|\\([^)]*(?:dub|sub|eng|hindi|cam|hd)[^)]*\\)", RegexOption.IGNORE_CASE), " ")
      .replace(Regex("\\s+"), " ")
      .trim()

  private fun captureWebTokenFromHeader(xUserHeader: String?) {
    if (xUserHeader.isNullOrBlank()) return
    val token = safeParseJsonObject(xUserHeader)?.optString("token").orEmpty().trim()
    if (token.isNotBlank()) {
      webBearerToken = token
    }
  }

  private suspend fun bootstrapWebToken(force: Boolean = false): String =
    webTokenMutex.withLock {
      val current = webBearerToken
      if (!current.isNullOrBlank() && !force) return@withLock current
      withContext(Dispatchers.IO) {
        val urls =
          listOf(
            "$API_BASE/home?host=moviebox.ph" to "https://moviebox.ph/",
            "https://api6.aoneroom.com/wefeed-h5api-bff/home?host=moviebox.ph" to "https://moviebox.ph/",
            "https://123moviesfree.club/wefeed-h5api-bff/subject/trending?page=1&perPage=1" to "https://123moviesfree.club/",
          )
        for ((url, ref) in urls) {
          val grabbed =
            runCatching {
              val req =
                Request.Builder()
                  .url(url)
                  .get()
                  .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
                  .addHeader("Referer", ref)
                  .addHeader("Accept", "application/json")
                  .build()
              client.newCall(req).execute().use { resp ->
                captureWebTokenFromHeader(resp.header("x-user"))
                webBearerToken.orEmpty()
              }
            }.getOrDefault("")
          if (grabbed.isNotBlank()) return@withContext grabbed
        }
        webBearerToken.orEmpty()
      }
    }

  internal fun isNativeTemporarilyBlocked(): Boolean =
    System.currentTimeMillis() < nativeBlockedUntilMs

  private fun markNativeBlocked(statusCode: Int) {
    if (statusCode == 403 || statusCode == 404) {
      nativeBlockedUntilMs = System.currentTimeMillis() + NATIVE_BACKOFF_MS
    }
  }

  private fun logApiFailure(endpointTag: String, statusCode: Int, detail: String = "") {
    val suffix = if (detail.isNotBlank()) " ($detail)" else ""
    com.example.util.AppCrashLogStore.record(
      tag = "MovieBoxAPI",
      level = if (statusCode in listOf(403, 404, 429)) "WARN" else "ERROR",
      message = "$endpointTag failed: HTTP $statusCode$suffix",
    )
  }

  internal fun safeParseJsonObject(raw: String): JSONObject? {
    val trimmed = raw.trimStart()
    if (!trimmed.startsWith("{")) return null
    return runCatching { JSONObject(trimmed) }.getOrNull()
  }

  suspend fun bootstrapToken(force: Boolean = false): String =
    tokenMutex.withLock {
      val current = bearerToken
      if (!current.isNullOrBlank() && !force) return@withLock current

      withContext(Dispatchers.IO) {
        val headers =
          MovieBoxCrypto.buildAuthHeaders("GET", BOOTSTRAP_URL, deviceId = deviceId)
        val reqBuilder = Request.Builder().url(BOOTSTRAP_URL).get()
        headers.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

        client.newCall(reqBuilder.build()).execute().use { resp ->
          if (resp.code == 403 || resp.code == 404) {
            markNativeBlocked(resp.code)
            logApiFailure("bootstrapToken", resp.code, "region/host unavailable")
            throw IllegalStateException("Service temporarily unavailable")
          }
          val xUser = resp.header("x-user")
            ?: run {
              logApiFailure("bootstrapToken", resp.code, "missing x-user")
              throw IllegalStateException("Service temporarily unavailable")
            }
          val token = safeParseJsonObject(xUser)?.optString("token").orEmpty()
          if (token.isBlank()) {
            throw IllegalStateException("Service temporarily unavailable")
          }
          bearerToken = token
          token
        }
      }
    }

  private suspend fun apiRequest(
    method: String,
    pathOrUrl: String,
    bodyJson: JSONObject? = null,
    useToken: Boolean = true,
    retryAuth: Boolean = true,
  ): JSONObject {
    val fullUrl =
      if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) pathOrUrl
      else "$NATIVE_API_BASE$pathOrUrl"

    val token = if (useToken) bootstrapToken(force = false) else null
    val bodyStr = bodyJson?.toString()
    val headers =
      MovieBoxCrypto.buildAuthHeaders(
        method = method,
        url = fullUrl,
        body = bodyStr,
        token = token,
        deviceId = deviceId,
      )

    val (statusCode, responseText) =
      withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder().url(fullUrl)
        headers.forEach { (k, v) -> reqBuilder.addHeader(k, v) }
        if (method.equals("POST", ignoreCase = true)) {
          val mediaType = "application/json; charset=utf-8".toMediaType()
          reqBuilder.post((bodyStr ?: "{}").toRequestBody(mediaType))
        } else {
          reqBuilder.get()
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
          resp.code to (resp.body?.string().orEmpty())
        }
      }

    if ((statusCode == 401 || statusCode == 441) && retryAuth) {
      bootstrapToken(force = true)
      return apiRequest(method, pathOrUrl, bodyJson, useToken, retryAuth = false)
    }
    if (statusCode != 200) {
      val isDetailRec404 = statusCode == 404 && pathOrUrl.contains("detail-rec", ignoreCase = true)
      if (isDetailRec404) {
        detailRecBlockedUntilMs = System.currentTimeMillis() + DETAIL_REC_BACKOFF_MS
      } else {
        markNativeBlocked(statusCode)
      }
      logApiFailure(pathOrUrl.substringBefore("?"), statusCode)
      throw IllegalStateException("Catalog service unavailable")
    }
    return safeParseJsonObject(responseText)
      ?: throw IllegalStateException("Invalid catalog response")
  }

  suspend fun getHome(): MovieBoxHomeFeed =
    withContext(Dispatchers.IO) {
      val url = "$API_BASE/home?host=moviebox.ph"
      val req =
        Request.Builder()
          .url(url)
          .get()
          .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
          .addHeader("Referer", "https://moviebox.ph/")
          .build()

      val root =
        client.newCall(req).execute().use { resp ->
          captureWebTokenFromHeader(resp.header("x-user"))
          if (!resp.isSuccessful) {
            logApiFailure("web/home", resp.code)
            throw IllegalStateException("Catalog service unavailable")
          }
          safeParseJsonObject(resp.body?.string().orEmpty())
            ?: throw IllegalStateException("Invalid catalog response")
        }

      val data = root.optJSONObject("data") ?: JSONObject()
      val spotlight = mutableListOf<Movie>()
      val rails = mutableListOf<MovieRail>()
      val allMovies = LinkedHashMap<String, Movie>()

      val operatingList = data.optJSONArray("operatingList") ?: JSONArray()
      for (i in 0 until operatingList.length()) {
        val op = operatingList.optJSONObject(i) ?: continue
        val type = op.optString("type")
        val title = op.optString("title").ifBlank { "Featured Selection" }

        if (type.equals("BANNER", ignoreCase = true)) {
          val bannerItems = op.optJSONObject("banner")?.optJSONArray("items") ?: JSONArray()
          for (j in 0 until bannerItems.length()) {
            val b = bannerItems.optJSONObject(j) ?: continue
            val sub = b.optJSONObject("subject") ?: b
            parseSubjectToMovie(sub)?.let { m ->
              spotlight.add(m)
              allMovies[m.id] = m
            }
          }
        } else {
          val subjects =
            op.optJSONArray("subjects")
              ?: op.optJSONObject("subjectList")?.optJSONArray("items")
              ?: op.optJSONArray("items")
              ?: JSONArray()
          val list = mutableListOf<Movie>()
          for (j in 0 until subjects.length()) {
            val item = subjects.optJSONObject(j) ?: continue
            val sub = item.optJSONObject("subject") ?: item
            parseSubjectToMovie(sub)?.let { m ->
              list.add(m)
              allMovies[m.id] = m
            }
          }
          if (list.isNotEmpty()) {
            rails.add(
              MovieRail(
                id = "mbox_op_$i",
                title = title,
                subtitle = "Curated collection",
                movies = list,
              )
            )
          }
        }
      }

      MovieBoxHomeFeed(
        spotlight = spotlight.distinctBy { it.id }.take(8),
        rails = rails,
        allMovies = allMovies.values.toList(),
      )
    }

  suspend fun getRankings(page: Int = 1, perPage: Int = 30): List<Movie> {
    if (!isNativeTemporarilyBlocked()) {
      val nativeRanked =
        runCatching {
          val path =
            "/wefeed-mobile-bff/tab/ranking-list?tabId=0&categoryType=4516404531735022304&page=$page&perPage=$perPage"
          val data = apiRequest("GET", path).optJSONObject("data") ?: JSONObject()
          val raw =
            data.optJSONArray("items")
              ?: data.optJSONArray("subjects")
              ?: data.optJSONArray("list")
              ?: JSONArray()
          val ranked = mutableListOf<Movie>()
          for (i in 0 until raw.length()) {
            val item = raw.optJSONObject(i) ?: continue
            val sub = item.optJSONObject("subject") ?: item
            parseSubjectToMovie(sub)?.let { movie ->
              ranked.add(movie.copy(rankPosition = ((page - 1) * perPage) + ranked.size + 1))
            }
          }
          ranked
        }.getOrElse { err ->
          if (err is CancellationException) throw err
          emptyList()
        }
      if (nativeRanked.isNotEmpty()) return nativeRanked
    }

    // Verified live web fallback for rankings when native mobile API is geo-blocked (HTTP 403)
    return withContext(Dispatchers.IO) {
      for (domain in WORKING_WEB_DOMAINS) {
        if (isHostBlocked(domain)) continue
        val refOrigin = refererOriginForDomain(domain)
        val parsed =
          runCatching {
            val url = "$domain/wefeed-h5api-bff/subject/trending?page=$page&perPage=$perPage"
            val req =
              Request.Builder()
                .url(url)
                .get()
                .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
                .addHeader("Referer", "$refOrigin/")
                .addHeader("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
              captureWebTokenFromHeader(resp.header("x-user"))
              if (!resp.isSuccessful) {
                if (resp.code == 403 || resp.code == 404) {
                  markHostBlocked(domain)
                }
                logApiFailure("web/trending", resp.code, domain)
                return@use emptyList()
              }
              val root = safeParseJsonObject(resp.body?.string().orEmpty()) ?: return@use emptyList()
              parseTrendingSubjectsJson(root, page = page, perPage = perPage)
            }
          }.getOrElse { err ->
            if (err is java.net.UnknownHostException) markHostBlocked(domain)
            emptyList()
          }
        if (parsed.isNotEmpty()) return@withContext parsed
      }
      emptyList()
    }
  }

  internal fun parseTrendingSubjectsJson(
    root: JSONObject,
    page: Int = 1,
    perPage: Int = 30,
  ): List<Movie> {
    val data = root.optJSONObject("data") ?: root
    val raw =
      data.optJSONArray("subjectList")
        ?: data.optJSONArray("items")
        ?: data.optJSONArray("subjects")
        ?: data.optJSONArray("list")
        ?: JSONArray()
    val ranked = mutableListOf<Movie>()
    for (i in 0 until raw.length()) {
      val item = raw.optJSONObject(i) ?: continue
      val sub = item.optJSONObject("subject") ?: item
      parseSubjectToMovie(sub)?.let { movie ->
        ranked.add(movie.copy(rankPosition = ((page - 1) * perPage) + ranked.size + 1))
      }
    }
    return ranked
  }

  suspend fun getFilteredFeed(
    tabId: Int,
    page: Int = 1,
    perPage: Int = 24,
    sort: String = "RECOMMEND",
    genre: String = "ALL",
    country: String = "ALL",
    year: String = "ALL",
    language: String = "ALL",
    overrideMediaType: String? = null,
  ): List<Movie> =
    withContext(Dispatchers.IO) {
      // Verified live contract: channelId=1 returns Movies (subjectType=1), channelId=2 returns TV Series (subjectType=2).
      // Passing tabId=2 returned music/ghazal (subjectType=6).
      val channelId = if (tabId == 5) 2 else 1
      val payload =
        JSONObject().apply {
          put("channelId", channelId)
          if (genre != "ALL") put("genre", genre)
          if (country != "ALL") put("country", country)
          if (year != "ALL") put("year", year)
          if (language != "ALL") put("language", language)
          if (sort != "RECOMMEND") put("sort", sort)
          put("page", page)
          put("perPage", perPage)
        }
      val hosts = (listOf(API_BASE) + WORKING_WEB_DOMAINS.map { "$it/wefeed-h5api-bff" }).distinct()
      for (base in hosts) {
        val hostDomain = base.substringBefore("/wefeed-")
        if (isHostBlocked(hostDomain)) continue
        val refOrigin = refererOriginForDomain(hostDomain)
        val parsed =
          runCatching {
            val req =
              Request.Builder()
                .url("$base/subject/filter")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
                .addHeader("Referer", "$refOrigin/")
                .addHeader("Origin", refOrigin)
                .addHeader("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
              captureWebTokenFromHeader(resp.header("x-user"))
              if (!resp.isSuccessful) {
                if (resp.code == 403 || resp.code == 404) {
                  markHostBlocked(hostDomain)
                }
                logApiFailure("web/filter", resp.code, base)
                return@use emptyList()
              }
              val root = safeParseJsonObject(resp.body?.string().orEmpty()) ?: return@use emptyList()
              parseFilteredFeedJson(root, defaultIsSeries = (tabId == 5), overrideMediaType = overrideMediaType)
            }
          }.getOrElse { err ->
            if (err is java.net.UnknownHostException) markHostBlocked(hostDomain)
            emptyList()
          }
        if (parsed.isNotEmpty()) return@withContext parsed
      }
      emptyList()
    }

  internal fun parseFilteredFeedJson(
    root: JSONObject,
    defaultIsSeries: Boolean = false,
    overrideMediaType: String? = null,
  ): List<Movie> {
    val data = root.optJSONObject("data") ?: JSONObject()
    val raw = data.optJSONArray("items") ?: data.optJSONArray("subjects") ?: JSONArray()
    val out = mutableListOf<Movie>()
    for (i in 0 until raw.length()) {
      val obj = raw.optJSONObject(i) ?: continue
      parseSubjectToMovie(
        sub = obj,
        defaultIsSeries = defaultIsSeries,
        overrideMediaType = overrideMediaType,
      )?.let { movie ->
        if (overrideMediaType != "Anime" || isAnimeMovie(movie)) {
          out.add(movie)
        }
      }
    }
    return out
  }

  suspend fun getMovies(
    page: Int = 1,
    perPage: Int = 24,
    sort: String = "RECOMMEND",
    genre: String = "ALL",
  ): List<Movie> = getFilteredFeed(tabId = 2, page = page, perPage = perPage, sort = sort, genre = genre)

  suspend fun getTvSeries(
    page: Int = 1,
    perPage: Int = 24,
    sort: String = "RECOMMEND",
    genre: String = "ALL",
  ): List<Movie> = getFilteredFeed(tabId = 5, page = page, perPage = perPage, sort = sort, genre = genre)

  suspend fun getAnime(page: Int = 1, perPage: Int = 24): List<Movie> = coroutineScope {
    val animeSearchDef = async {
      runCatching {
        search(query = "anime", page = page, perPage = perPage).filter(::isAnimeMovie)
      }.getOrDefault(emptyList())
    }
    val japanSeriesDef = async {
      runCatching {
        getFilteredFeed(
          tabId = 5,
          page = page,
          perPage = perPage,
          sort = "RECOMMEND",
          genre = "Animation",
          country = "Japan",
        ).filter(::isAnimeMovie)
      }.getOrDefault(emptyList())
    }
    val animeMoviesDef = async {
      runCatching {
        getFilteredFeed(
          tabId = 2,
          page = page,
          perPage = perPage / 2,
          sort = "RECOMMEND",
          genre = "Animation",
          country = "Japan",
        ).filter(::isAnimeMovie)
      }.getOrDefault(emptyList())
    }
    (animeSearchDef.await() + japanSeriesDef.await() + animeMoviesDef.await()).distinctBy { it.id }
  }

  internal fun isAnimeMovie(movie: Movie): Boolean {
    if (movie.genre.contains("Anime", ignoreCase = true)) return true
    if (!movie.genre.contains("Animation", ignoreCase = true)) return false
    val country = movie.country.orEmpty()
    val nonAnimeLiveCountries = setOf("united states", "usa", "south africa", "nigeria", "united kingdom", "uk")
    if (country.lowercase() in nonAnimeLiveCountries) return false
    return country.equals("Japan", ignoreCase = true) ||
      country.equals("China", ignoreCase = true) ||
      country.equals("South Korea", ignoreCase = true) ||
      movie.language.orEmpty().contains("Japanese", ignoreCase = true) ||
      country.isBlank()
  }

  suspend fun getRecommendations(subjectId: String, page: Int = 1, perPage: Int = 12): List<Movie> {
    if (!isNativeTemporarilyBlocked() && System.currentTimeMillis() >= detailRecBlockedUntilMs) {
      val nativeRecs =
        runCatching {
          val path =
            "/wefeed-mobile-bff/subject-api/detail-rec?subjectId=$subjectId&page=$page&perPage=$perPage"
          val data = apiRequest("GET", path).optJSONObject("data") ?: JSONObject()
          val raw =
            data.optJSONArray("items")
              ?: data.optJSONArray("subjects")
              ?: data.optJSONArray("list")
              ?: JSONArray()
          val list = mutableListOf<Movie>()
          for (i in 0 until raw.length()) {
            val item = raw.optJSONObject(i) ?: continue
            val sub = item.optJSONObject("subject") ?: item
            parseSubjectToMovie(sub)?.let { list.add(it) }
          }
          list
        }.getOrElse { err ->
          if (err is CancellationException) throw err
          emptyList()
        }
      if (nativeRecs.isNotEmpty()) return nativeRecs
    }

    return withContext(Dispatchers.IO) {
      for (domain in WORKING_WEB_DOMAINS) {
        if (isHostBlocked(domain)) continue
        val refOrigin = refererOriginForDomain(domain)
        val parsed =
          runCatching {
            val url = "$domain/wefeed-h5api-bff/subject/detail-rec?subjectId=$subjectId&page=$page&perPage=$perPage"
            val req =
              Request.Builder()
                .url(url)
                .get()
                .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
                .addHeader("Referer", "$refOrigin/")
                .addHeader("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
              if (resp.code == 403 || resp.code == 404) {
                markHostBlocked(domain)
                return@use emptyList()
              }
              if (!resp.isSuccessful) return@use emptyList()
              val root = safeParseJsonObject(resp.body?.string().orEmpty()) ?: return@use emptyList()
              val data = root.optJSONObject("data") ?: JSONObject()
              val raw =
                data.optJSONArray("items")
                  ?: data.optJSONArray("subjects")
                  ?: data.optJSONArray("list")
                  ?: JSONArray()
              buildList {
                for (i in 0 until raw.length()) {
                  val item = raw.optJSONObject(i) ?: continue
                  val sub = item.optJSONObject("subject") ?: item
                  parseSubjectToMovie(sub)?.let { add(it) }
                }
              }
            }
          }.getOrDefault(emptyList())
        if (parsed.isNotEmpty()) return@withContext parsed
      }
      emptyList()
    }
  }

  suspend fun getTrendingKeywords(): List<String> =
    withContext(Dispatchers.IO) {
      val fromHotSearch =
        runCatching {
          val url = "$API_BASE/subject/hot-search"
          val req =
            Request.Builder()
              .url(url)
              .get()
              .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
              .addHeader("Referer", "https://moviebox.ph/")
              .addHeader("Accept", "application/json")
              .build()
          client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val root = safeParseJsonObject(resp.body?.string().orEmpty()) ?: return@use emptyList()
            val data = root.optJSONObject("data") ?: JSONObject()
            val arr =
              data.optJSONArray("everyoneSearch")
                ?: data.optJSONArray("items")
                ?: data.optJSONArray("hot")
                ?: JSONArray()
            buildList {
              for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i)
                val word =
                  if (obj != null) obj.optString("title").ifBlank { obj.optString("word") }
                  else arr.optString(i)
                if (word.isNotBlank()) add(word)
              }
            }.distinct().take(10)
          }
        }.getOrDefault(emptyList())
      if (fromHotSearch.isNotEmpty()) return@withContext fromHotSearch

      // Fallback when /subject/hot-search returns 404: use top trending titles
      runCatching {
        getRankings(page = 1, perPage = 10).map { it.title }.filter { it.isNotBlank() }.distinct().take(10)
      }.getOrDefault(emptyList())
    }

  suspend fun search(query: String, page: Int = 1, perPage: Int = 24): List<Movie> = coroutineScope {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return@coroutineScope emptyList()

    val webDeferred = async {
      runCatching { searchWeb(cleanQuery, page, perPage) }.getOrElse { err ->
        if (err is CancellationException) throw err
        emptyList()
      }
    }
    val mobileDeferred = async {
      runCatching { searchMobile(cleanQuery, page, perPage) }.getOrElse { err ->
        if (err is CancellationException) throw err
        emptyList()
      }
    }

    (webDeferred.await() + mobileDeferred.await()).distinctBy { it.id }
  }

  private suspend fun searchWeb(
    query: String,
    page: Int,
    perPage: Int,
    retryAuth: Boolean = true,
  ): List<Movie> =
    withContext(Dispatchers.IO) {
      if (System.currentTimeMillis() < searchWebCooldownUntilMs) {
        return@withContext emptyList()
      }
      val webToken = bootstrapWebToken(force = false)
      val payload =
        JSONObject().apply {
          put("keyword", query)
          put("page", page)
          put("perPage", perPage)
          put("subjectType", 0)
        }
      val endpoints =
        WORKING_WEB_DOMAINS.map { domain ->
          "$domain/wefeed-h5api-bff/subject/search" to refererOriginForDomain(domain)
        }
      var needsTokenRetry = false
      var badRequestCount = 0
      for ((url, origin) in endpoints) {
        val hostDomain = url.substringBefore("/wefeed-")
        if (isHostBlocked(hostDomain)) continue
        val parsed =
          runCatching {
            val req =
              Request.Builder()
                .url(url)
                .post(
                  payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
                .addHeader("Referer", "$origin/")
                .addHeader("Origin", origin)
                .addHeader("Accept", "application/json")
                .addHeader("x-client-info", """{"timezone":"UTC"}""")
                .addHeader("x-request-lang", "en")
                .apply {
                  if (webToken.isNotBlank()) addHeader("Authorization", "Bearer $webToken")
                }
                .build()
            client.newCall(req).execute().use { resp ->
              captureWebTokenFromHeader(resp.header("x-user"))
              val bodyStr = resp.body?.string().orEmpty()
              if (!resp.isSuccessful) {
                if (resp.code == 403 || resp.code == 404) {
                  markHostBlocked(hostDomain)
                }
                if (resp.code == 400) {
                  badRequestCount++
                }
                if ((resp.code == 400 || resp.code == 401 || resp.code == 403) &&
                  (bodyStr.contains("invalid token", true) || bodyStr.contains("token", true))
                ) {
                  needsTokenRetry = true
                }
                logApiFailure("web/search", resp.code, origin)
                emptyList()
              } else {
                val json = safeParseJsonObject(bodyStr) ?: return@use emptyList()
                parseSearchResultsJson(json)
              }
            }
          }.getOrElse { err ->
            if (err is java.net.UnknownHostException) markHostBlocked(hostDomain)
            emptyList()
          }
        if (parsed.isNotEmpty()) return@withContext parsed
      }
      if (needsTokenRetry && retryAuth) {
        bootstrapWebToken(force = true)
        return@withContext searchWeb(query, page, perPage, retryAuth = false)
      }
      if (badRequestCount >= 2 && (!retryAuth || !needsTokenRetry)) {
        searchWebCooldownUntilMs = System.currentTimeMillis() + SEARCH_BAD_REQ_COOLDOWN_MS
      }
      emptyList()
    }

  private suspend fun searchMobile(query: String, page: Int, perPage: Int): List<Movie> {
    val payload =
      JSONObject().apply {
        put("keyword", query)
        put("page", page)
        put("perPage", perPage)
        put("subjectType", 0)
      }
    val root = apiRequest("POST", "/wefeed-mobile-bff/subject-api/search", bodyJson = payload)
    return parseSearchResultsJson(root)
  }

  internal fun parseSearchResultsJson(root: JSONObject): List<Movie> {
    val data = root.optJSONObject("data") ?: root
    val raw =
      data.optJSONArray("items")
        ?: data.optJSONArray("subjects")
        ?: data.optJSONArray("list")
        ?: data.optJSONArray("results")
        ?: data.optJSONObject("pager")?.optJSONArray("items")
        ?: JSONArray()
    val results = mutableListOf<Movie>()
    for (i in 0 until raw.length()) {
      val item = raw.optJSONObject(i) ?: continue
      val sub = item.optJSONObject("subject") ?: item
      parseSubjectToMovie(sub)?.let { results.add(it) }
    }
    return results.distinctBy { it.id }
  }

  suspend fun searchSuggest(query: String): List<MovieBoxSuggestion> =
    searchSuggestFull(query).first

  suspend fun searchSuggestFull(
    query: String,
    retryAuth: Boolean = true,
  ): Pair<List<MovieBoxSuggestion>, List<Movie>> =
    withContext(Dispatchers.IO) {
      val cleanQuery = query.trim()
      if (cleanQuery.isBlank()) return@withContext emptyList<MovieBoxSuggestion>() to emptyList()
      val webToken = bootstrapWebToken(force = false)

      val payload =
        JSONObject().apply {
          put("keyword", cleanQuery)
          put("perPage", 12)
        }
      val endpoints =
        WORKING_WEB_DOMAINS.map { domain ->
          "$domain/wefeed-h5api-bff/subject/search-suggest" to refererOriginForDomain(domain)
        }
      var needsTokenRetry = false
      for ((url, origin) in endpoints) {
        val hostDomain = url.substringBefore("/wefeed-")
        if (isHostBlocked(hostDomain)) continue
        val parsed =
          runCatching {
            val req =
              Request.Builder()
                .url(url)
                .post(
                  payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
                .addHeader("Referer", "$origin/")
                .addHeader("Origin", origin)
                .addHeader("Accept", "application/json")
                .addHeader("x-request-lang", "en")
                .apply {
                  if (webToken.isNotBlank()) addHeader("Authorization", "Bearer $webToken")
                }
                .build()
            client.newCall(req).execute().use { resp ->
              captureWebTokenFromHeader(resp.header("x-user"))
              val bodyStr = resp.body?.string().orEmpty()
              if (!resp.isSuccessful) {
                if (resp.code == 403 || resp.code == 404) {
                  markHostBlocked(hostDomain)
                }
                if ((resp.code == 400 || resp.code == 401) && bodyStr.contains("invalid token", true)) {
                  needsTokenRetry = true
                }
                null
              } else {
                val json = safeParseJsonObject(bodyStr) ?: return@use null
                parseSearchSuggestPayload(json)
              }
            }
          }.getOrElse { err ->
            if (err is java.net.UnknownHostException) markHostBlocked(hostDomain)
            null
          }
        if (parsed != null && (parsed.first.isNotEmpty() || parsed.second.isNotEmpty())) {
          return@withContext parsed
        }
      }
      if (needsTokenRetry && retryAuth) {
        bootstrapWebToken(force = true)
        return@withContext searchSuggestFull(cleanQuery, retryAuth = false)
      }
      emptyList<MovieBoxSuggestion>() to emptyList()
    }

  internal fun parseSearchSuggestPayload(
    root: JSONObject,
  ): Pair<List<MovieBoxSuggestion>, List<Movie>> {
    val data = root.optJSONObject("data") ?: root
    val raw =
      data.optJSONArray("items")
        ?: data.optJSONArray("suggestions")
        ?: data.optJSONArray("list")
        ?: JSONArray()
    val suggestions = mutableListOf<MovieBoxSuggestion>()
    val movies = mutableListOf<Movie>()
    for (i in 0 until raw.length()) {
      val item = raw.optJSONObject(i) ?: continue
      val sub = item.optJSONObject("subject")
      val title =
        sub?.optString("title")?.takeIf { it.isNotBlank() }
          ?: item.optString("word").ifBlank { item.optString("title") }
      val sid = sub?.optString("subjectId")?.takeIf { it.isNotBlank() }
        ?: item.optString("subjectId")
      val slug = sub?.optString("detailPath")?.takeIf { it.isNotBlank() }
        ?: item.optString("detailPath")
      if (title.isNotBlank()) {
        suggestions.add(MovieBoxSuggestion(title = title, slug = slug, subjectId = sid))
      }
      if (sub != null) {
        parseSubjectToMovie(sub)?.let { movies.add(it) }
      } else {
        parseSubjectToMovie(item)?.let { movies.add(it) }
      }
    }
    return suggestions.distinctBy { "${it.subjectId}_${it.title.lowercase()}" } to movies.distinctBy { it.id }
  }

  suspend fun getDetails(subjectId: String, detailPathOverride: String? = null): MovieBoxRichDetail {
    if (!detailPathOverride.isNullOrBlank()) {
      detailPathCache[subjectId] = detailPathOverride
    }
    if (!isNativeTemporarilyBlocked()) {
      val nativeDetail =
        runCatching {
          val data =
            apiRequest("GET", "/wefeed-mobile-bff/subject-api/get?subjectId=$subjectId")
              .optJSONObject("data") ?: JSONObject()

          val detailUrl = data.optString("detailUrl")
          val detailPath =
            (if (detailUrl.contains("/")) detailUrl.substringAfterLast("/") else detailUrl)
              .ifBlank { detailPathOverride ?: detailPathCache[subjectId].orEmpty() }
          if (detailPath.isNotBlank()) detailPathCache[subjectId] = detailPath

          val dubsArr = data.optJSONArray("dubs") ?: JSONArray()
          val dubs = mutableListOf<MovieBoxDub>()
          for (i in 0 until dubsArr.length()) {
            val d = dubsArr.optJSONObject(i) ?: continue
            val sid = d.optString("subjectId")
            if (sid.isNotBlank()) {
              dubs.add(
                MovieBoxDub(
                  subjectId = sid,
                  langName = d.optString("lanName").ifBlank { d.optString("language", "Audio") },
                  language = d.optString("language"),
                )
              )
            }
          }

          val movie =
            parseSubjectToMovie(data, overrideDetailPath = detailPath)
              ?: throw IllegalStateException("Title unavailable")

          val seasons =
            if (movie.mediaType.equals("Series", ignoreCase = true) ||
              movie.mediaType.equals("Anime", ignoreCase = true) ||
              movie.mediaType.equals("Drama", ignoreCase = true)
            ) {
              runCatching { getEpisodes(subjectId) }.getOrDefault(emptyList())
            } else {
              emptyList()
            }

          MovieBoxRichDetail(
            movie = movie,
            subjectId = subjectId,
            detailPath = detailPath,
            dubs = dubs,
            seasons = seasons,
          )
        }.getOrElse { err ->
          if (err is CancellationException) throw err
          null
        }
      if (nativeDetail != null) return nativeDetail
    }

    // Verified live web fallback: GET /wefeed-h5api-bff/detail?detailPath=<slug> (or ?subjectId=<id>)
    val slug = (detailPathOverride ?: detailPathCache[subjectId]).orEmpty().trim()
    val queryParam =
      if (slug.isNotBlank()) "detailPath=${URLEncoder.encode(slug, "UTF-8")}"
      else "subjectId=${URLEncoder.encode(subjectId, "UTF-8")}"
    val webToken = bootstrapWebToken(force = false)
    return withContext(Dispatchers.IO) {
      for (domain in WORKING_WEB_DOMAINS) {
        if (isHostBlocked(domain)) continue
        val refOrigin = refererOriginForDomain(domain)
        val parsed =
          runCatching {
            val url = "$domain/wefeed-h5api-bff/detail?$queryParam"
            val referer =
              if (slug.isNotBlank()) "$refOrigin/movies/${URLEncoder.encode(slug, "UTF-8")}"
              else "$refOrigin/"
            val req =
              Request.Builder()
                .url(url)
                .get()
                .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
                .addHeader("Referer", referer)
                .addHeader("Accept", "application/json")
                .addHeader("x-client-info", """{"timezone":"UTC"}""")
                .addHeader("x-request-lang", "en")
                .apply {
                  if (webToken.isNotBlank()) addHeader("Authorization", "Bearer $webToken")
                }
                .build()
            client.newCall(req).execute().use { resp ->
              captureWebTokenFromHeader(resp.header("x-user"))
              if (!resp.isSuccessful) {
                if (resp.code == 403 || resp.code == 404) {
                  markHostBlocked(domain)
                }
                logApiFailure("web/detail", resp.code, domain)
                return@use null
              }
              val root = safeParseJsonObject(resp.body?.string().orEmpty()) ?: return@use null
              parseWebDetailJson(root, fallbackSubjectId = subjectId, fallbackDetailPath = slug)
            }
          }.getOrElse { err ->
            if (err is java.net.UnknownHostException) markHostBlocked(domain)
            null
          }
        if (parsed != null) return@withContext parsed
      }
      if (slug.isNotBlank()) {
        val htmlDetail =
          runCatching { fetchDetailsFromHtml(subjectId = subjectId, detailPath = slug) }.getOrNull()
        if (htmlDetail != null) return@withContext htmlDetail
      }
      throw IllegalStateException("Title unavailable")
    }
  }

  private fun fetchDetailsFromHtml(subjectId: String, detailPath: String): MovieBoxRichDetail? {
    val encodedSlug = URLEncoder.encode(detailPath, "UTF-8")
    for (domain in STREAM_WEB_DOMAINS) {
      if (isHostBlocked(domain)) continue
      val refOrigin = refererOriginForDomain(domain)
      val parsed =
        runCatching {
          val url = "$domain/movies/$encodedSlug?id=$subjectId&type=/movie/detail&lang=en"
          val req =
            Request.Builder()
              .url(url)
              .get()
              .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
              .addHeader("Referer", "$refOrigin/")
              .addHeader("Accept", "text/html,application/xhtml+xml")
              .build()
          client.newCall(req).execute().use { resp ->
            if (resp.code == 403 || resp.code == 404) {
              markHostBlocked(domain)
              return@use null
            }
            if (!resp.isSuccessful) return@use null
            val html = resp.body?.string().orEmpty()
            if (html.length < 200) return@use null
            parseSeasonsFromHtml(html, subjectId, detailPath)
          }
        }.getOrElse { err ->
          if (err is java.net.UnknownHostException) markHostBlocked(domain)
          null
        }
      if (parsed != null) return parsed
    }
    return null
  }

  internal fun parseSeasonsFromHtml(
    html: String,
    subjectId: String,
    detailPath: String,
  ): MovieBoxRichDetail? {
    val seasonMatches =
      Regex("\"se\"\\s*:\\s*(\\d+)[^{}]*?\"maxEp\"\\s*:\\s*(\\d+)")
        .findAll(html)
        .mapNotNull { m ->
          val se = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
          val maxEp = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
          if (se in 1..40 && maxEp in 1..2000) se to maxEp else null
        }
        .toList()
        .groupBy { it.first }
        .map { (se, pairs) ->
          MovieBoxSeason(season = se, episodeCount = pairs.maxOf { it.second })
        }
        .sortedBy { it.season }

    if (seasonMatches.isEmpty()) return null
    val cleanTitle =
      detailPath
        .substringBeforeLast('-')
        .replace('-', ' ')
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        .ifBlank { "Series" }
    val stubMovie =
      com.example.data.model.Movie(
        id = "mbox_$subjectId",
        trackId = subjectId.toLongOrNull() ?: 0L,
        title = cleanTitle,
        director = "Decan",
        genre = "Series",
        releaseYear = "",
        releaseDateLabel = "",
        posterUrl = "",
        backdropUrl = "",
        previewUrl = null,
        synopsis = "",
        runtimeMinutes = 0,
        contentRating = "TV",
        subjectId = subjectId,
        detailPath = detailPath,
        mediaType = "Series",
        sourceProvider = "Decan",
      )
    return MovieBoxRichDetail(
      movie = stubMovie,
      subjectId = subjectId,
      detailPath = detailPath,
      dubs = emptyList(),
      seasons = seasonMatches,
    )
  }

  internal fun parseWebDetailJson(
    root: JSONObject,
    fallbackSubjectId: String,
    fallbackDetailPath: String,
  ): MovieBoxRichDetail? {
    val data = root.optJSONObject("data") ?: return null
    val subject = data.optJSONObject("subject") ?: return null
    val resolvedSlug = subject.optString("detailPath").ifBlank { fallbackDetailPath }
    val resolvedId = subject.optString("subjectId").ifBlank { fallbackSubjectId }
    if (resolvedSlug.isNotBlank() && resolvedId.isNotBlank()) {
      detailPathCache[resolvedId] = resolvedSlug
    }
    val movie = parseSubjectToMovie(subject, overrideDetailPath = resolvedSlug) ?: return null

    val dubsArr = subject.optJSONArray("dubs") ?: data.optJSONArray("dubs") ?: JSONArray()
    val dubs = mutableListOf<MovieBoxDub>()
    for (i in 0 until dubsArr.length()) {
      val d = dubsArr.optJSONObject(i) ?: continue
      val sid = d.optString("subjectId")
      if (sid.isNotBlank()) {
        dubs.add(
          MovieBoxDub(
            subjectId = sid,
            langName = d.optString("lanName").ifBlank { d.optString("language", "Audio") },
            language = d.optString("language"),
          )
        )
      }
    }

    val resourceSeasons = data.optJSONObject("resource")?.optJSONArray("seasons") ?: JSONArray()
    val seasons = mutableListOf<MovieBoxSeason>()
    for (i in 0 until resourceSeasons.length()) {
      val s = resourceSeasons.optJSONObject(i) ?: continue
      val resArr = s.optJSONArray("resolutions") ?: JSONArray()
      val resolutions = mutableListOf<Int>()
      for (r in 0 until resArr.length()) {
        val v = resArr.optInt(r, 0)
        if (v > 0) resolutions.add(v)
      }
      seasons.add(
        MovieBoxSeason(
          season = s.optInt("se", 1),
          episodeCount = s.optInt("maxEp", 1).coerceAtLeast(1),
          resolutions = resolutions,
        )
      )
    }

    return MovieBoxRichDetail(
      movie = movie,
      subjectId = resolvedId,
      detailPath = resolvedSlug,
      dubs = dubs,
      seasons = seasons,
    )
  }

  suspend fun getEpisodes(subjectId: String): List<MovieBoxSeason> {
    val res =
      apiRequest("GET", "/wefeed-mobile-bff/subject-api/season-info?subjectId=$subjectId")
    val seasonsArr = res.optJSONObject("data")?.optJSONArray("seasons") ?: JSONArray()
    val list = mutableListOf<MovieBoxSeason>()
    for (i in 0 until seasonsArr.length()) {
      val s = seasonsArr.optJSONObject(i) ?: continue
      val resArr = s.optJSONArray("resolutions") ?: JSONArray()
      val resolutions = mutableListOf<Int>()
      for (r in 0 until resArr.length()) {
        val v = resArr.optInt(r, 0)
        if (v > 0) resolutions.add(v)
      }
      list.add(
        MovieBoxSeason(
          season = s.optInt("se", 1),
          episodeCount = s.optInt("maxEp", 1).coerceAtLeast(1),
          resolutions = resolutions,
        )
      )
    }
    return list
  }

  suspend fun getStreams(
    subjectId: String,
    season: Int = 0,
    episode: Int = 0,
    detailPath: String? = null,
    titleHint: String? = null,
  ): List<MovieBoxStream> = coroutineScope {
    val knownDetailPath =
      detailPath?.takeIf { it.isNotBlank() }?.also { detailPathCache[subjectId] = it }
        ?: detailPathCache[subjectId]

    val detailPathDeferred =
      if (!knownDetailPath.isNullOrBlank()) null
      else async {
        val fromDetail = runCatching { getDetails(subjectId).detailPath }.getOrDefault("")
        if (fromDetail.isNotBlank()) return@async fromDetail
        val rawHint = titleHint?.trim().orEmpty()
        val cleanedHint = cleanTitleForSlugSearch(rawHint)
        val hintQueries = listOf(cleanedHint, rawHint).filter { it.isNotBlank() }.distinct()
        for (hint in hintQueries) {
          val matches = runCatching { search(hint, page = 1, perPage = 8) }.getOrDefault(emptyList())
          val best =
            matches.firstOrNull { it.subjectId == subjectId && !it.detailPath.isNullOrBlank() }
              ?: matches.firstOrNull {
                !it.detailPath.isNullOrBlank() &&
                  cleanTitleForSlugSearch(it.title).equals(cleanedHint, true)
              }
          if (!best?.detailPath.isNullOrBlank()) return@async best!!.detailPath!!
        }
        ""
      }

    val tokenDeferred = async { runCatching { bootstrapWebToken(force = false) }.getOrDefault("") }

    val nativeDeferred = async {
      if (isNativeTemporarilyBlocked()) return@async emptyList()
      runCatching {
        val nativeUrl =
          "/wefeed-mobile-bff/subject-api/play-info?subjectId=$subjectId&se=$season&ep=$episode"
        val nativeData = apiRequest("GET", nativeUrl).optJSONObject("data") ?: JSONObject()
        parseNativeStreamsJson(nativeData, subjectId, season, episode)
      }.getOrElse { err ->
        if (err is CancellationException) throw err
        emptyList()
      }
    }

    val webDeferred = async {
      val resolvedDetailPath = knownDetailPath ?: detailPathDeferred?.await().orEmpty()
      if (resolvedDetailPath.isNotBlank()) {
        detailPathCache[subjectId] = resolvedDetailPath
      }
      var webToken = tokenDeferred.await()
      val encodedDetailPath =
        if (resolvedDetailPath.isNotBlank()) URLEncoder.encode(resolvedDetailPath, "UTF-8") else ""
      val accumulated = mutableListOf<MovieBoxStream>()

      // Verified live working endpoint: /wefeed-h5api-bff/subject/download returns signed direct MP4s + captions
      for (domain in STREAM_WEB_DOMAINS) {
        if (isHostBlocked(domain)) continue
        val (hasDirect, items) =
          withContext(Dispatchers.IO) {
            queryWebDownloadsFromDomain(
              domain = domain,
              subjectId = subjectId,
              season = season,
              episode = episode,
              resolvedDetailPath = resolvedDetailPath,
              encodedDetailPath = encodedDetailPath,
              webToken = webToken,
            )
          }
        if (items.isNotEmpty()) {
          accumulated.addAll(items)
        }
        if (hasDirect) break
      }

      // Retry once with a freshly bootstrapped web token if all hosts failed
      if (accumulated.none { it.isPlayableDirect }) {
        val freshToken = runCatching { bootstrapWebToken(force = true) }.getOrDefault("")
        if (freshToken.isNotBlank() && freshToken != webToken) {
          webToken = freshToken
          for (domain in STREAM_WEB_DOMAINS) {
            if (isHostBlocked(domain)) continue
            val (hasDirect, items) =
              withContext(Dispatchers.IO) {
                queryWebDownloadsFromDomain(
                  domain = domain,
                  subjectId = subjectId,
                  season = season,
                  episode = episode,
                  resolvedDetailPath = resolvedDetailPath,
                  encodedDetailPath = encodedDetailPath,
                  webToken = webToken,
                )
              }
            if (items.isNotEmpty()) accumulated.addAll(items)
            if (hasDirect) break
          }
        }
      }

      // Secondary fallback to legacy /subject/play in case upstream re-enables it
      if (accumulated.none { it.isPlayableDirect } && resolvedDetailPath.isNotBlank()) {
        for (wave in WORKING_WEB_DOMAINS.filterNot(::isHostBlocked).chunked(3)) {
          val waveResults =
            wave.map { domain ->
              async(Dispatchers.IO) {
                queryWebStreamsFromDomain(
                  domain = domain,
                  subjectId = subjectId,
                  season = season,
                  episode = episode,
                  resolvedDetailPath = resolvedDetailPath,
                  encodedDetailPath = encodedDetailPath,
                  token = webToken,
                )
              }
            }
          var foundDirectInWave = false
          for (def in waveResults) {
            val (hasDirect, items) = def.await()
            if (items.isNotEmpty()) accumulated.addAll(items)
            if (hasDirect) foundDirectInWave = true
          }
          if (foundDirectInWave) break
        }
      }
      accumulated
    }

    val seenUrls = HashSet<String>()
    (webDeferred.await() + nativeDeferred.await())
      .filter { seenUrls.add(it.url) }
      .sortedWith(compareByDescending<MovieBoxStream> { it.isPlayableDirect }.thenByDescending { it.qualityValue })
  }

  private fun queryWebDownloadsFromDomain(
    domain: String,
    subjectId: String,
    season: Int,
    episode: Int,
    resolvedDetailPath: String,
    encodedDetailPath: String,
    webToken: String,
  ): Pair<Boolean, List<MovieBoxStream>> {
    val refOrigin = refererOriginForDomain(domain)
    val detailSuffix = if (encodedDetailPath.isNotBlank()) "&detailPath=$encodedDetailPath" else ""
    val url =
      "$domain/wefeed-h5api-bff/subject/download?" +
        "subjectId=$subjectId&se=$season&ep=$episode$detailSuffix"
    val referer =
      if (resolvedDetailPath.isNotBlank()) {
        "$refOrigin/movies/$resolvedDetailPath?id=$subjectId&type=/movie/detail&detailSe=&detailEp=&lang=en"
      } else {
        "$refOrigin/"
      }
    val req =
      Request.Builder()
        .url(url)
        .get()
        .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
        .addHeader("Referer", referer)
        .addHeader("Accept", "application/json")
        .addHeader("x-client-info", """{"timezone":"UTC"}""")
        .addHeader("x-request-lang", "en")
        .apply { if (webToken.isNotBlank()) addHeader("Authorization", "Bearer $webToken") }
        .build()

    return runCatching {
      client.newCall(req).execute().use { resp ->
        captureWebTokenFromHeader(resp.header("x-user"))
        if (!resp.isSuccessful) {
          if (resp.code == 403 || resp.code == 404) {
            markHostBlocked(domain)
          }
          logApiFailure("web/download", resp.code, domain)
          return@use false to emptyList()
        }
        val body = resp.body?.string().orEmpty()
        val root = safeParseJsonObject(body) ?: run {
          logApiFailure("web/download", resp.code, "$domain non-JSON")
          return@use false to emptyList()
        }
        parseWebDownloadsJson(refOrigin, root, subjectId, season, episode)
      }
    }.getOrElse { err ->
      if (err is java.net.UnknownHostException) {
        markHostBlocked(domain)
      }
      logApiFailure("web/download", 0, "$domain ${err::class.java.simpleName}")
      false to emptyList()
    }
  }

  internal fun parseWebDownloadsJson(
    domain: String,
    root: JSONObject,
    subjectId: String,
    season: Int,
    episode: Int,
  ): Pair<Boolean, List<MovieBoxStream>> {
    val data = root.optJSONObject("data") ?: return false to emptyList()
    val rawDownloads = data.optJSONArray("downloads") ?: JSONArray()
    val rawCaptions = data.optJSONArray("captions") ?: JSONArray()

    // Cache embedded subtitles from /subject/download so caption loading is instantaneous
    if (rawCaptions.length() > 0) {
      val parsedSubs = mutableListOf<MovieBoxSubtitle>()
      val seenSubUrls = HashSet<String>()
      for (i in 0 until rawCaptions.length()) {
        val c = rawCaptions.optJSONObject(i) ?: continue
        val subUrl = c.optString("url")
        if (subUrl.isNotBlank() && seenSubUrls.add(subUrl)) {
          parsedSubs.add(
            MovieBoxSubtitle(
              id = c.optString("id"),
              language =
                c.optString("lanName").ifBlank {
                  c.optString("language").ifBlank { "English" }
                },
              code = c.optString("lan"),
              url = subUrl,
              sizeBytes = c.optLong("size", 0L).takeIf { it > 0L },
            )
          )
        }
      }
      if (parsedSubs.isNotEmpty()) {
        captionsCache["${subjectId}_${season}_${episode}"] = parsedSubs
      }
    }

    if (rawDownloads.length() == 0) return false to emptyList()

    val streamHeaders =
      mapOf(
        "User-Agent" to MovieBoxCrypto.WEB_USER_AGENT,
        "Referer" to "$domain/",
        "Origin" to domain,
      )
    val foundList = mutableListOf<MovieBoxStream>()
    for (i in 0 until rawDownloads.length()) {
      val dl = rawDownloads.optJSONObject(i) ?: continue
      val vipLocked = dl.optBoolean("vipLocked", false)
      val url = dl.optString("url").trim()
      if (vipLocked || url.isBlank()) continue
      val stId = dl.optString("id")
      if (stId.isNotBlank()) {
        streamIdCache.putIfAbsent("${subjectId}_${season}_${episode}", stId)
      }
      val resolutionInt = dl.optInt("resolution", 0)
      val resStr = if (resolutionInt > 0) "${resolutionInt}p" else dl.optString("resolutions", "Default")
      val qualityVal = if (resolutionInt > 0) resolutionInt else parseQualityValue(resStr)
      val sizeBytes = dl.optLong("size", 0L)
      val sizeMb =
        if (sizeBytes > 0L) ((sizeBytes / (1024.0 * 1024.0)) * 10.0).roundToInt() / 10.0
        else 0.0
      val fmt = dl.optString("format", "MP4").ifBlank { "MP4" }
      foundList.add(
        MovieBoxStream(
          source = "Direct HD Stream",
          format = fmt,
          quality = if (qualityVal > 0) "${qualityVal}p" else resStr,
          qualityValue = qualityVal,
          resolutionTag = resStr,
          url = url,
          sizeMb = sizeMb,
          codec = dl.optString("codecName").takeIf { it.isNotBlank() },
          durationSec = dl.optLong("duration", 0L).takeIf { it > 0L },
          cookie = dl.optString("signCookie").takeIf { it.isNotBlank() },
          headers = streamHeaders,
        )
      )
    }
    return foundList.isNotEmpty() to foundList
  }

  internal fun parseNativeStreamsJson(
    nativeData: JSONObject,
    subjectId: String,
    season: Int,
    episode: Int,
  ): List<MovieBoxStream> {
    val rawNative = nativeData.optJSONArray("streams") ?: JSONArray()
    val nativeList = mutableListOf<MovieBoxStream>()
    for (i in 0 until rawNative.length()) {
      val st = rawNative.optJSONObject(i) ?: continue
      val stId = st.optString("id")
      if (stId.isNotBlank()) {
        streamIdCache.putIfAbsent("${subjectId}_${season}_${episode}", stId)
      }
      val rawUrl = st.optString("url")
      if (rawUrl.isBlank() || rawUrl.contains("b164fbfb4347792950bdfbfb563d39d9")) continue
      val cookie = st.optString("signCookie").takeIf { it.isNotBlank() }
      val policyUrl = MovieBoxCrypto.extractPolicyResource(cookie)
      val resStr = st.optString("resolutions", "")
      val qualityVal = parseQualityValue(resStr)
      val sizeBytes = st.optLong("size", 0L)
      val sizeMb =
        if (sizeBytes > 0L) ((sizeBytes / (1024.0 * 1024.0)) * 10.0).roundToInt() / 10.0
        else 0.0
      val baseHeaders =
        mapOf(
          "User-Agent" to MovieBoxCrypto.MODERN_USER_AGENT,
          "Referer" to "https://api3.aoneroom.com/",
        )
      // Preserve direct downloadable MP4 separately instead of overwriting with policyUrl (.mpd)
      val rawIsAdaptive = rawUrl.contains(".mpd", ignoreCase = true) || rawUrl.contains(".m3u8", ignoreCase = true)
      nativeList.add(
        MovieBoxStream(
          source = if (rawIsAdaptive) "Fast Mirror Stream (Adaptive)" else "Fast Mirror Stream",
          format = if (rawIsAdaptive) "DASH" else st.optString("format", "MP4").ifBlank { "MP4" },
          quality = if (qualityVal > 0) "${qualityVal}p" else resStr.ifBlank { "Default" },
          qualityValue = qualityVal,
          resolutionTag = resStr,
          url = rawUrl,
          sizeMb = sizeMb,
          codec = st.optString("codecName").takeIf { it.isNotBlank() },
          durationSec = st.optLong("duration", 0L).takeIf { it > 0L },
          cookie = cookie,
          headers = baseHeaders,
        )
      )
      if (!policyUrl.isNullOrBlank() && policyUrl != rawUrl) {
        nativeList.add(
          MovieBoxStream(
            source = "Fast Mirror Adaptive",
            format = "DASH",
            quality = if (qualityVal > 0) "${qualityVal}p (Adaptive)" else "Adaptive",
            qualityValue = qualityVal,
            resolutionTag = resStr,
            url = policyUrl,
            sizeMb = 0.0,
            codec = st.optString("codecName").takeIf { it.isNotBlank() },
            durationSec = st.optLong("duration", 0L).takeIf { it > 0L },
            cookie = cookie,
            headers = baseHeaders,
          )
        )
      }
    }
    return nativeList
  }

  private fun queryWebStreamsFromDomain(
    domain: String,
    subjectId: String,
    season: Int,
    episode: Int,
    resolvedDetailPath: String,
    encodedDetailPath: String,
    token: String,
  ): Pair<Boolean, List<MovieBoxStream>> {
    val refOrigin = refererOriginForDomain(domain)
    val playUrl =
      "$domain/wefeed-h5api-bff/subject/play?" +
        "subjectId=$subjectId&se=$season&ep=$episode&detailPath=$encodedDetailPath&" +
        "streamSignType=1&supportCodecs%5Bhevc%5D=1&supportCodecs%5Bh264%5D=1"
    val referer =
      "$refOrigin/movies/$resolvedDetailPath?id=$subjectId&type=/movie/detail&detailSe=&detailEp=&lang=en"
    val req =
      Request.Builder()
        .url(playUrl)
        .get()
        .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
        .addHeader("Referer", referer)
        .addHeader("Origin", refOrigin)
        .addHeader("Accept", "application/json")
        .addHeader("x-client-info", """{"timezone":"UTC"}""")
        .addHeader("x-request-lang", "en")
        .addHeader("x-vip-restrict", "0")
        .addHeader("x-no-high-risk-restrict", "0")
        .apply { if (token.isNotBlank()) addHeader("Authorization", "Bearer $token") }
        .build()

    return runCatching {
      client.newCall(req).execute().use { resp ->
        captureWebTokenFromHeader(resp.header("x-user"))
        if (!resp.isSuccessful) {
          if (resp.code == 403 || resp.code == 404) {
            markHostBlocked(domain)
          }
          logApiFailure("web/play", resp.code, domain)
          return@use false to emptyList()
        }
        val body = resp.body?.string().orEmpty()
        val root = safeParseJsonObject(body) ?: run {
          logApiFailure("web/play", resp.code, "$domain non-JSON")
          return@use false to emptyList()
        }
        parseWebStreamsJson(refOrigin, root, subjectId, season, episode)
      }
    }.getOrElse { err ->
      if (err is java.net.UnknownHostException) {
        markHostBlocked(domain)
      }
      logApiFailure("web/play", 0, "$domain ${err::class.java.simpleName}")
      false to emptyList()
    }
  }

  internal fun parseWebStreamsJson(
    domain: String,
    root: JSONObject,
    subjectId: String,
    season: Int,
    episode: Int,
  ): Pair<Boolean, List<MovieBoxStream>> {
    val data = root.optJSONObject("data") ?: return false to emptyList()
    val rawStreams = data.optJSONArray("streams") ?: JSONArray()
    val dashItems = data.optJSONArray("dash") ?: JSONArray()
    if (rawStreams.length() == 0 && dashItems.length() == 0) return false to emptyList()

    val foundList = mutableListOf<MovieBoxStream>()
    val streamHeaders =
      mapOf(
        "User-Agent" to MovieBoxCrypto.WEB_USER_AGENT,
        "Referer" to "$domain/",
        "Origin" to domain,
      )

    for (i in 0 until rawStreams.length()) {
      val st = rawStreams.optJSONObject(i) ?: continue
      val stId = st.optString("id")
      if (stId.isNotBlank()) {
        streamIdCache.putIfAbsent("${subjectId}_${season}_${episode}", stId)
      }
      val url = st.optString("url")
      if (url.isBlank()) continue
      val cookie = st.optString("signCookie").takeIf { it.isNotBlank() }
      val resStr = st.optString("resolutions", "unknown")
      val qualityVal = parseQualityValue(resStr)
      val sizeBytes = st.optLong("size", 0L)
      val sizeMb =
        if (sizeBytes > 0L) ((sizeBytes / (1024.0 * 1024.0)) * 10.0).roundToInt() / 10.0
        else 0.0
      foundList.add(
        MovieBoxStream(
          source = "Direct HD Stream",
          format = st.optString("format", "MP4").ifBlank { "MP4" },
          quality = if (qualityVal > 0) "${qualityVal}p" else resStr,
          qualityValue = qualityVal,
          resolutionTag = resStr,
          url = url,
          sizeMb = sizeMb,
          codec = st.optString("codecName").takeIf { it.isNotBlank() },
          durationSec = st.optLong("duration", 0L).takeIf { it > 0L },
          cookie = cookie,
          headers = streamHeaders,
        )
      )
    }

    for (i in 0 until dashItems.length()) {
      val d = dashItems.optJSONObject(i) ?: continue
      val rawUrl = d.optString("url")
      val cookie = d.optString("signCookie").takeIf { it.isNotBlank() }
      val extracted = MovieBoxCrypto.extractPolicyResource(cookie)
      val finalUrl = extracted ?: rawUrl
      if (finalUrl.isBlank()) continue
      val resTag = d.optString("resolutions", "adaptive")
      val is1080 = resTag.contains("1080")
      foundList.add(
        MovieBoxStream(
          source = "Adaptive HD Stream",
          format = "DASH",
          quality = if (is1080) "1080p (Adaptive)" else "Adaptive",
          qualityValue = if (is1080) 1080 else 999,
          resolutionTag = resTag,
          url = finalUrl,
          sizeMb = 0.0,
          codec = "hevc/h264",
          cookie = cookie,
          headers = streamHeaders,
        )
      )
    }
    return (rawStreams.length() > 0) to foundList
  }

  suspend fun getSubtitles(
    subjectId: String,
    streamId: String? = null,
    season: Int = 0,
    episode: Int = 0,
    detailPath: String? = null,
  ): List<MovieBoxSubtitle> = coroutineScope {
    val subs = mutableListOf<MovieBoxSubtitle>()
    val seenUrls = HashSet<String>()
    var resolvedStreamId =
      streamId?.takeIf { it.isNotBlank() } ?: streamIdCache["${subjectId}_${season}_${episode}"]
    val resolvedDetailPath =
      detailPath?.takeIf { it.isNotBlank() }?.also { detailPathCache[subjectId] = it }
        ?: detailPathCache[subjectId].orEmpty()

    if (resolvedStreamId.isNullOrBlank() && !isNativeTemporarilyBlocked()) {
      runCatching {
        val nativeUrl =
          "/wefeed-mobile-bff/subject-api/play-info?subjectId=$subjectId&se=$season&ep=$episode"
        val raw =
          apiRequest("GET", nativeUrl).optJSONObject("data")?.optJSONArray("streams")
        if (raw != null && raw.length() > 0) {
          val fetchedId = raw.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
          if (fetchedId != null) {
            resolvedStreamId = fetchedId
            streamIdCache["${subjectId}_${season}_${episode}"] = fetchedId
          }
        }
      }
    }

    // Check embedded captions already captured by /subject/download first
    captionsCache["${subjectId}_${season}_${episode}"]?.let { cachedSubs ->
      if (cachedSubs.isNotEmpty()) return@coroutineScope cachedSubs
    }

    fun addSub(item: JSONObject) {
      val url = item.optString("url")
      if (url.isNotBlank() && seenUrls.add(url)) {
        subs.add(
          MovieBoxSubtitle(
            id = item.optString("id"),
            language =
              item.optString("lanName").ifBlank {
                item.optString("language").ifBlank { "English" }
              },
            code = item.optString("lan"),
            url = url,
            sizeBytes = item.optLong("size", 0L).takeIf { it > 0L },
          )
        )
      }
    }

    // Verified live web caption fallback: GET /wefeed-h5api-bff/subject/caption
    if (!resolvedStreamId.isNullOrBlank() && resolvedDetailPath.isNotBlank()) {
      val webCaptions =
        withContext(Dispatchers.IO) {
          val encodedDp = URLEncoder.encode(resolvedDetailPath, "UTF-8")
          for (domain in WORKING_WEB_DOMAINS) {
            if (isHostBlocked(domain)) continue
            val refOrigin = refererOriginForDomain(domain)
            val found =
              runCatching {
                val url =
                  "$domain/wefeed-h5api-bff/subject/caption?format=MP4&id=$resolvedStreamId&subjectId=$subjectId&detailPath=$encodedDp"
                val req =
                  Request.Builder()
                    .url(url)
                    .get()
                    .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
                    .addHeader("Referer", "$refOrigin/")
                    .addHeader("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                  if (resp.code == 403 || resp.code == 404) {
                    markHostBlocked(domain)
                    return@use emptyList()
                  }
                  if (!resp.isSuccessful) return@use emptyList()
                  val root = safeParseJsonObject(resp.body?.string().orEmpty()) ?: return@use emptyList()
                  extractCaptionsArray(root)
                }
              }.getOrElse { err ->
                if (err is java.net.UnknownHostException) markHostBlocked(domain)
                emptyList()
              }
            if (found.isNotEmpty()) return@withContext found
          }
          emptyList()
        }
      webCaptions.forEach { addSub(it) }
    }

    if (subs.isNotEmpty() || isNativeTemporarilyBlocked()) return@coroutineScope subs

    val streamCaptionsDef = async {
      if (!resolvedStreamId.isNullOrBlank()) {
        runCatching {
          val url =
            "/wefeed-mobile-bff/subject-api/get-stream-captions?subjectId=$subjectId&streamId=$resolvedStreamId"
          extractCaptionsArray(apiRequest("GET", url))
        }.getOrDefault(emptyList())
      } else {
        emptyList()
      }
    }

    val extCaptionsDef = async {
      runCatching {
        val resId = resolvedStreamId ?: "0"
        val url =
          "/wefeed-mobile-bff/subject-api/get-ext-captions?subjectId=$subjectId&resourceId=$resId&episode=$episode"
        extractCaptionsArray(apiRequest("GET", url))
      }.getOrDefault(emptyList())
    }

    (streamCaptionsDef.await() + extCaptionsDef.await()).forEach { addSub(it) }
    subs
  }

  suspend fun fetchSubtitleCues(subtitleUrl: String): List<SubtitleCue> =
    withContext(Dispatchers.IO) {
      val req =
        Request.Builder()
          .url(subtitleUrl)
          .get()
          .addHeader("User-Agent", MovieBoxCrypto.WEB_USER_AGENT)
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@withContext emptyList()
        SrtParser.parse(resp.body?.string().orEmpty())
      }
    }

  private fun extractCaptionsArray(root: JSONObject): List<JSONObject> {
    val dataObj = root.optJSONObject("data")
    val arr =
      if (dataObj != null) {
        dataObj.optJSONArray("extCaptions") ?: dataObj.optJSONArray("captions") ?: JSONArray()
      } else {
        root.optJSONArray("data") ?: JSONArray()
      }
    val list = mutableListOf<JSONObject>()
    for (i in 0 until arr.length()) {
      arr.optJSONObject(i)?.let { list.add(it) }
    }
    return list
  }

  private fun parseQualityValue(resStr: String): Int {
    for (q in listOf(2160, 1440, 1080, 720, 480, 360, 240)) {
      if (resStr.contains(q.toString())) return q
    }
    return 0
  }

  private fun parseSubjectToMovie(
    sub: JSONObject,
    defaultIsSeries: Boolean = false,
    overrideDetailPath: String? = null,
    overrideMediaType: String? = null,
  ): Movie? {
    val subjectId = sub.optString("subjectId").trim()
    val title = sub.optString("title").trim()
    if (subjectId.isBlank() || subjectId == "0" || !subjectId.all(Char::isDigit) || title.isBlank()) return null
    if (title.contains("Premium for Free", ignoreCase = true) || title.contains("Get 7 Days", ignoreCase = true)) return null

    val subjectType = sub.optInt("subjectType", if (defaultIsSeries) 2 else 1)
    val rawGenre = sub.optString("genre").trim()
    val durationRaw = sub.optInt("duration", 0)
    if (isMusicOrAudioSubject(subjectType, title, rawGenre, durationRaw)) return null

    val country = sub.optString("countryName").takeIf { it.isNotBlank() }
    val lang = sub.optString("language").takeIf { it.isNotBlank() }
    val inferredAnime =
      rawGenre.contains("Anime", ignoreCase = true) ||
        (rawGenre.contains("Animation", ignoreCase = true) &&
          (country.equals("Japan", ignoreCase = true) ||
            lang.orEmpty().contains("Japanese", ignoreCase = true)))
    val mediaType =
      when {
        overrideMediaType == "Anime" && inferredAnime -> "Anime"
        overrideMediaType != null && overrideMediaType != "Anime" -> overrideMediaType
        inferredAnime -> "Anime"
        subjectType == 1 -> "Movie"
        else -> "Series"
      }
    val coverObj = sub.optJSONObject("cover")
    val coverUrl = coverObj?.optString("url").orEmpty().trim()
    val releaseDate = sub.optString("releaseDate")
    val year =
      releaseDate.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) } ?: "2025"
    val primaryGenre =
      rawGenre
        .split(",", "/")
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .take(3)
        .joinToString(", ")
        .ifBlank { "Cinema" }
    val imdb = sub.optString("imdbRatingValue").takeIf { it.isNotBlank() && it != "0" }
    val runtimeMin =
      when {
        durationRaw > 600 -> (durationRaw / 60).coerceIn(0, 1000)
        durationRaw > 0 -> durationRaw.coerceIn(0, 1000)
        else -> 0
      }
    val detailPath =
      overrideDetailPath?.takeIf { it.isNotBlank() } ?: sub.optString("detailPath").takeIf {
        it.isNotBlank()
      }
    val description =
      sub.optString("description").trim().ifBlank {
        "$mediaType streaming in HD on Decan Movie."
      }
    val directorLabel =
      listOfNotNull(country, lang).joinToString(" • ").ifBlank { "Decan Cinema • $mediaType" }

    return Movie(
      id = Movie.sanitizeId("mbox_$subjectId"),
      trackId = subjectId.toLongOrNull() ?: 0L,
      title = title.take(200),
      director = directorLabel.take(120),
      genre = primaryGenre.take(60),
      releaseYear = year,
      releaseDateLabel = releaseDate.take(10).ifBlank { year },
      posterUrl = coverUrl.take(500),
      backdropUrl = coverUrl.take(500),
      previewUrl = null,
      synopsis = description.take(2000),
      runtimeMinutes = runtimeMin,
      contentRating = mediaType.uppercase(),
      subjectId = subjectId,
      mediaType = mediaType,
      imdbRating = imdb,
      country = country,
      language = lang,
      detailPath = detailPath,
      sourceProvider = "Decan",
    )
  }

  internal fun isMusicOrAudioSubject(
    subjectType: Int,
    title: String,
    rawGenre: String,
    durationRaw: Int,
  ): Boolean {
    // MovieBox subjectType: 1 = Movie, 2 = Series/Anime, >= 3 = Music / Audio / Short Clip / Podcast
    if (subjectType !in 0..2) return true
    val genres =
      rawGenre.split(",", "/", "&", "|").map { it.trim().lowercase() }.filter { it.isNotBlank() }
    val musicGenres = setOf("music", "song", "songs", "music video", "mv", "audio", "podcast", "karaoke", "single", "ost", "soundtrack", "radio")
    if (genres.any { it in musicGenres }) return true
    val lowerTitle = title.lowercase()
    if (
      lowerTitle.contains("(official music video)") ||
        lowerTitle.contains("(official video)") ||
        lowerTitle.contains("(official audio)") ||
        lowerTitle.contains("(lyric video)") ||
        lowerTitle.contains("(lyrics)") ||
        lowerTitle.contains("[mv]") ||
        lowerTitle.contains("(mv)") ||
        lowerTitle.endsWith(" - mv")
    ) {
      return true
    }
    if (durationRaw in 1..420 && genres.any { it.contains("music") || it.contains("song") || it.contains("concert") }) {
      return true
    }
    return false
  }

  companion object {
    private const val API_BASE = "https://h5-api.aoneroom.com/wefeed-h5api-bff"
    private const val NATIVE_API_BASE = "https://api3.aoneroom.com"
    private const val BOOTSTRAP_HOST = "https://apig.inmoviebox.com"
    private const val BOOTSTRAP_URL =
      "$BOOTSTRAP_HOST/wefeed-mobile-bff/tab/ranking-list?tabId=0&categoryType=4516404531735022304&page=1&perPage=1"
    private const val NATIVE_BACKOFF_MS = 5 * 60_000L
    private const val DETAIL_REC_BACKOFF_MS = 30 * 60_000L
    private const val HOST_COOLDOWN_MS = 3 * 60_000L
    private const val SEARCH_BAD_REQ_COOLDOWN_MS = 60_000L

    // Prioritize official API clusters first, with mirror fallbacks
    private val WORKING_WEB_DOMAINS =
      listOf(
        "https://h5-api.aoneroom.com",
        "https://api6.aoneroom.com",
        "https://123moviesfree.club",
        "https://netnaija.film",
        "https://movieboxhd.net",
      )

    // Prioritize official API clusters first for /wefeed-h5api-bff/subject/download
    private val STREAM_WEB_DOMAINS =
      listOf(
        "https://h5-api.aoneroom.com",
        "https://api6.aoneroom.com",
        "https://123moviesfree.club",
        "https://netnaija.film",
        "https://movieboxhd.net",
      )

    fun createDefaultClient(): OkHttpClient =
      com.example.DecanApplication.sharedHttpClient
        .newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()
  }
}
