package com.example

import com.example.data.admin.ContentSourceConfig
import com.example.data.admin.ContentSourceRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContentSourceRegistryTest {

  @After
  fun tearDown() {
    ContentSourceRegistry.resetToDefaults()
  }

  @Test
  fun defaultSources_excludeMovieboxHdNet_andPreserveExistingMirrors() {
    val urls = ContentSourceRegistry.DEFAULT_SOURCES.map { it.baseUrl }
    assertFalse("movieboxhd.net should be removed", urls.any { it.contains("movieboxhd.net") })
    assertTrue(urls.contains("https://h5-api.aoneroom.com"))
    assertTrue(urls.contains("https://api6.aoneroom.com"))
    assertTrue(urls.contains("https://123moviesfree.club"))
    assertTrue(urls.contains("https://netnaija.film"))
    assertTrue(urls.contains("https://api3.aoneroom.com"))
  }

  @Test
  fun applyRemoteOverrides_mergesPriorityDisableAndCustomSources_andResetsCleanly() {
    val overrides =
      listOf(
        ContentSourceConfig(
          id = "builtin_netnaija",
          displayName = "NetNaija Priority",
          baseUrl = "https://netnaija.film",
          refererOrigin = "https://netnaija.film",
          role = ContentSourceConfig.ROLE_STREAM_MIRROR,
          priority = 1,
          enabled = true,
        ),
        ContentSourceConfig(
          id = "builtin_123moviesfree",
          displayName = "123MoviesFree Mirror",
          baseUrl = "https://123moviesfree.club",
          role = ContentSourceConfig.ROLE_STREAM_MIRROR,
          priority = 30,
          enabled = false,
        ),
        ContentSourceConfig(
          id = "custom_cdn",
          displayName = "Licensed CDN",
          baseUrl = "https://cdn.example.org/",
          refererOrigin = "https://example.org/",
          role = ContentSourceConfig.ROLE_STREAM_MIRROR,
          priority = 5,
          enabled = true,
        ),
      )

    ContentSourceRegistry.applyRemoteOverrides(overrides)
    val streamDomains = ContentSourceRegistry.activeStreamDomains()
    assertEquals("https://netnaija.film", streamDomains[0])
    assertEquals("https://cdn.example.org", streamDomains[1])
    assertFalse(streamDomains.contains("https://123moviesfree.club"))
    assertEquals("https://example.org", ContentSourceRegistry.refererFor("https://cdn.example.org"))

    val merged = ContentSourceRegistry.sources.value
    assertTrue(merged.first { it.id == "builtin_netnaija" }.isOverridden)
    assertFalse(merged.first { it.id == "custom_cdn" }.isBuiltIn)

    ContentSourceRegistry.resetToDefaults()
    assertTrue(ContentSourceRegistry.activeStreamDomains().contains("https://123moviesfree.club"))
    assertFalse(ContentSourceRegistry.activeStreamDomains().contains("https://cdn.example.org"))
  }

  @Test
  fun validate_blocksRawSecretsUnsafeHeadersAndInsecureUrls() {
    assertNull(
      ContentSourceRegistry.validate(
        ContentSourceConfig(
          displayName = "TMDB Official",
          baseUrl = "https://api.themoviedb.org/3",
          role = ContentSourceConfig.ROLE_METADATA_API,
          priority = 60,
          authHeaderName = "Authorization",
          secretKeyRef = "TMDB_API_KEY",
        )
      )
    )

    assertNotNull(
      ContentSourceRegistry.validate(
        ContentSourceConfig(
          displayName = "Bad URL",
          baseUrl = "http://example.com",
          role = ContentSourceConfig.ROLE_DIRECT_STREAM,
          priority = 10,
        )
      )
    )

    assertNotNull(
      ContentSourceRegistry.validate(
        ContentSourceConfig(
          displayName = "Bad Header",
          baseUrl = "https://example.com",
          role = ContentSourceConfig.ROLE_DIRECT_STREAM,
          priority = 10,
          authHeaderName = "Cookie",
        )
      )
    )

    assertTrue(ContentSourceRegistry.looksLikeRawSecret("Bearer abc.def.ghi"))
    assertTrue(ContentSourceRegistry.looksLikeRawSecret("AIzaSyD1234567890abcdefghijklmnop"))
    assertTrue(ContentSourceRegistry.looksLikeRawSecret("sk-proj-1234567890"))
    assertTrue(ContentSourceRegistry.looksLikeRawSecret("0123456789abcdef0123456789abcdef"))
    assertFalse(ContentSourceRegistry.looksLikeRawSecret("TMDB_API_KEY"))
  }
}
