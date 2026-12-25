package com.example.data.scraper

import android.net.Uri
import com.example.core.concurrency.AppDispatchers
import com.example.core.network.AnimeAv1HttpClient
import com.example.core.network.ScraperException
import com.example.core.network.UrlSecurity
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeDetail
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogPage
import com.example.domain.model.CatalogSortOrder
import com.example.domain.model.EpisodeSources
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.net.URI

class AnimeAv1RemoteDataSource(
    private val httpClient: AnimeAv1HttpClient,
) {
    private data class CachedCatalog(val page: CatalogPage, val cachedAtMs: Long)
    private data class CachedDetail(val detail: AnimeDetail, val cachedAtMs: Long)

    private val catalogCache = ConcurrentHashMap<String, CachedCatalog>()
    private val detailCache = ConcurrentHashMap<String, CachedDetail>()

    private fun allowedPageRedirectHosts(baseUrl: String): Set<String> =
        AnimeProviderId.ANIMEAV1.domains + listOfNotNull(
            runCatching { URI(baseUrl).host?.lowercase() }.getOrNull(),
        )

    fun getCachedAnimeDetail(slug: String, baseUrl: String? = null): AnimeDetail? {
        val cleanSlug = UrlSecurity.sanitizeSlug(slug) ?: return null
        val now = System.currentTimeMillis()
        if (baseUrl != null) {
            val cleanBase = UrlSecurity.normalizePublicBaseUrl(baseUrl) ?: return null
            val key = "$cleanBase|$cleanSlug"
            val entry = detailCache[key] ?: return null
            return if (now - entry.cachedAtMs < DETAIL_CACHE_TTL_MS) entry.detail else {
                detailCache.remove(key, entry)
                null
            }
        }
        return detailCache.entries.firstOrNull { (k, v) ->
            k.endsWith("|$cleanSlug") && (now - v.cachedAtMs) < DETAIL_CACHE_TTL_MS
        }?.value?.detail
    }

    fun clearMemoryCaches() {
        catalogCache.clear()
        detailCache.clear()
    }

    suspend fun fetchCatalog(
        baseUrl: String,
        filter: CatalogFilterQuery,
        bypassCache: Boolean = false,
    ): CatalogPage {
        val cleanBase = UrlSecurity.normalizePublicBaseUrl(baseUrl)
            ?: throw ScraperException.Network("Dominio base inválido para catálogo.")
        val url = buildCatalogUrl(cleanBase, filter)
        if (!bypassCache) {
            catalogCache[url]?.let { cached ->
                if (System.currentTimeMillis() - cached.cachedAtMs < CATALOG_CACHE_TTL_MS) {
                    return cached.page
                }
                catalogCache.remove(url, cached)
            }
        }
        val result = httpClient.fetchText(
            url = url,
            referer = "$cleanBase/catalogo",
            bypassCache = bypassCache,
            allowedRedirectHosts = allowedPageRedirectHosts(cleanBase),
        )
        val parsed = withContext(AppDispatchers.compute) {
            NuxtHtmlParser.parseCatalogResults(
                html = result.body,
                baseUrl = cleanBase,
                filterQuery = filter,
            )
        }
        if (parsed.items.isNotEmpty()) {
            val now = System.currentTimeMillis()
            catalogCache[url] = CachedCatalog(parsed, now)
            trimCache(catalogCache, MAX_CATALOG_CACHE_ENTRIES, CATALOG_CACHE_TTL_MS) { it.cachedAtMs }
        }
        return parsed
    }

    suspend fun fetchCatalog(
        baseUrl: String,
        query: String = "",
        category: AnimeCategory = AnimeCategory.ALL,
        genre: AnimeGenreFilter = AnimeGenreFilter.ALL,
        statusFilter: AnimeStatusFilter = AnimeStatusFilter.ALL,
        sortOrder: CatalogSortOrder = CatalogSortOrder.DEFAULT,
        year: Int? = null,
        page: Int = 1,
        bypassCache: Boolean = false,
    ): CatalogPage = fetchCatalog(
        baseUrl = baseUrl,
        filter = CatalogFilterQuery(
            query = query,
            category = category,
            genre = genre,
            year = year,
            status = statusFilter,
            sortOrder = sortOrder,
            page = page,
        ),
        bypassCache = bypassCache,
    )

    companion object {
        private const val CATALOG_CACHE_TTL_MS = 5L * 60L * 1000L
        private const val DETAIL_CACHE_TTL_MS = 15L * 60L * 1000L
        private const val MAX_CATALOG_CACHE_ENTRIES = 32
        private const val MAX_DETAIL_CACHE_ENTRIES = 48

        private fun <T> trimCache(
            map: ConcurrentHashMap<String, T>,
            maxEntries: Int,
            ttlMs: Long,
            timestampOf: (T) -> Long,
        ) {
            val now = System.currentTimeMillis()
            map.entries.removeIf { now - timestampOf(it.value) >= ttlMs }
            while (map.size > maxEntries) {
                val oldestKey = map.entries.minByOrNull { timestampOf(it.value) }?.key ?: break
                map.remove(oldestKey)
            }
        }

        fun buildCatalogUrl(cleanBase: String, filter: CatalogFilterQuery): String {
            val safeBase = UrlSecurity.normalizePublicBaseUrl(cleanBase) ?: UrlSecurity.DEFAULT_BASE_URL
            val uriBuilder = Uri.parse("$safeBase/catalogo").buildUpon()
            if (filter.query.isNotBlank()) {
                uriBuilder.appendQueryParameter("search", filter.query.trim())
            }
            if (filter.category != AnimeCategory.ALL && filter.category.querySlug != null) {
                uriBuilder.appendQueryParameter("category", filter.category.querySlug)
            }
            if (filter.genre != AnimeGenreFilter.ALL && filter.genre.querySlug != null) {
                uriBuilder.appendQueryParameter("genre", filter.genre.querySlug)
            }
            if (filter.status != AnimeStatusFilter.ALL && filter.status.queryParam != null) {
                uriBuilder.appendQueryParameter("status", filter.status.queryParam)
            }
            if (filter.year != null) {
                uriBuilder.appendQueryParameter("minYear", filter.year.toString())
                uriBuilder.appendQueryParameter("maxYear", filter.year.toString())
            }
            if (filter.sortOrder != CatalogSortOrder.DEFAULT && filter.sortOrder.queryParam != null) {
                uriBuilder.appendQueryParameter("order", filter.sortOrder.queryParam)
            }
            if (filter.page > 1) {
                uriBuilder.appendQueryParameter("page", filter.page.toString())
            }
            return uriBuilder.build().toString()
        }
    }

    suspend fun fetchAnimeDetail(
        baseUrl: String,
        slug: String,
        bypassCache: Boolean = false,
    ): AnimeDetail {
        val cleanBase = UrlSecurity.normalizePublicBaseUrl(baseUrl)
            ?: throw ScraperException.Network("Dominio base inválido.")
        val cleanSlug = UrlSecurity.sanitizeSlug(slug)
            ?: throw ScraperException.NotFound("Identificador de anime inválido.")
        val cacheKey = "$cleanBase|$cleanSlug"
        if (!bypassCache) {
            detailCache[cacheKey]?.let { cached ->
                if (System.currentTimeMillis() - cached.cachedAtMs < DETAIL_CACHE_TTL_MS) {
                    return cached.detail
                }
                detailCache.remove(cacheKey, cached)
            }
        }
        val url = "$cleanBase/media/$cleanSlug"
        val result = httpClient.fetchText(
            url = url,
            referer = "$cleanBase/catalogo",
            bypassCache = bypassCache,
            allowedRedirectHosts = allowedPageRedirectHosts(cleanBase),
        )
        val parsed = withContext(AppDispatchers.compute) {
            NuxtHtmlParser.parseAnimeDetail(result.body, cleanSlug, cleanBase)
        }
        detailCache[cacheKey] = CachedDetail(parsed, System.currentTimeMillis())
        trimCache(detailCache, MAX_DETAIL_CACHE_ENTRIES, DETAIL_CACHE_TTL_MS) { it.cachedAtMs }
        return parsed
    }

    /**
     * Fetches episode embeds with automatic 404 fallbacks:
     * 1) /media/{slug}/{number}
     * 2) /media/{slug} (for movies/OVAs with embeds on the media page itself)
     * 3) /media/{slug}/0 (specials indexed at 0)
     */
    suspend fun fetchEpisodeSources(
        baseUrl: String,
        slug: String,
        episodeNumber: Int,
        bypassCache: Boolean = false,
    ): EpisodeSources {
        val cleanBase = UrlSecurity.normalizePublicBaseUrl(baseUrl)
            ?: throw ScraperException.Network("Dominio base inválido.")
        val cleanSlug = UrlSecurity.sanitizeSlug(slug)
            ?: throw ScraperException.NotFound("Identificador de anime inválido.")
        val safeEpisodeNumber = episodeNumber.coerceAtLeast(0)
        val primaryUrl = "$cleanBase/media/$cleanSlug/$safeEpisodeNumber"

        try {
            val result = httpClient.fetchText(
                url = primaryUrl,
                referer = "$cleanBase/media/$cleanSlug",
                bypassCache = bypassCache,
                allowedRedirectHosts = allowedPageRedirectHosts(cleanBase),
            )
            val parsed = withContext(AppDispatchers.compute) {
                NuxtHtmlParser.parseEpisodeSources(result.body)
            }
            if (parsed.hasAnySources) return parsed
        } catch (e: ScraperException.NotFound) {
            // Try media root page (movies / single-episode entries)
            val rootSources = try {
                val rootRes = httpClient.fetchText(
                    url = "$cleanBase/media/$cleanSlug",
                    referer = "$cleanBase/catalogo",
                    bypassCache = bypassCache,
                    allowedRedirectHosts = allowedPageRedirectHosts(cleanBase),
                )
                withContext(AppDispatchers.compute) {
                    NuxtHtmlParser.parseEpisodeSources(rootRes.body)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            if (rootSources != null && rootSources.hasAnySources) return rootSources

            if (episodeNumber == 1) {
                val epZeroSources = try {
                    val zeroRes = httpClient.fetchText(
                        url = "$cleanBase/media/$cleanSlug/0",
                        referer = "$cleanBase/media/$cleanSlug",
                        bypassCache = bypassCache,
                        allowedRedirectHosts = allowedPageRedirectHosts(cleanBase),
                    )
                    withContext(AppDispatchers.compute) {
                        NuxtHtmlParser.parseEpisodeSources(zeroRes.body)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                if (epZeroSources != null && epZeroSources.hasAnySources) return epZeroSources
            }
            throw e
        }

        // Primary URL returned 200 without embeds; try media root once
        val fallbackRes = try {
            httpClient.fetchText(
                url = "$cleanBase/media/$cleanSlug",
                referer = "$cleanBase/catalogo",
                bypassCache = bypassCache,
                allowedRedirectHosts = allowedPageRedirectHosts(cleanBase),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
        return fallbackRes?.let {
            withContext(AppDispatchers.compute) {
                NuxtHtmlParser.parseEpisodeSources(it.body)
            }
        } ?: EpisodeSources(emptyList(), emptyList(), emptyList(), emptyList())
    }

    /**
     * Resolves a VideoSource preserving the exact iframe embed URL unmodified.
     * Uses a lightweight HTTP check only for server health/latency ranking and 404/410 detection,
     * while always providing the unmodified WebEmbed fallback so WebView never blocks the player.
     */
    suspend fun resolveAndProbeSource(
        baseUrl: String,
        source: VideoSource,
        priorHealthScore: Float = 0.5f,
    ): PreparedServerEntry {
        val cleanBase = UrlSecurity.normalizePublicBaseUrl(baseUrl) ?: UrlSecurity.DEFAULT_BASE_URL
        val safeSourceUrl = UrlSecurity.validatePublicHttpsUrl(source.url)
            ?: return PreparedServerEntry(
                source = source,
                playback = null,
                healthState = ServerHealthState.UNHEALTHY,
                statusCode = 400,
                healthScore = 0f,
                diagnosticNote = "URL bloqueada (requiere HTTPS público)",
            )
        val defaultHeaders = mapOf(
            "User-Agent" to httpClient.activeUserAgent,
            "Referer" to "$cleanBase/",
        )
        val lowerUrl = safeSourceUrl.lowercase()

        // Direct raw video files (.m3u8 / .mp4) can be probed directly
        if (lowerUrl.endsWith(".m3u8") || lowerUrl.contains(".m3u8?") ||
            lowerUrl.endsWith(".mp4") || lowerUrl.contains(".mp4?")
        ) {
            val probe = httpClient.probeUrl(safeSourceUrl, defaultHeaders, useRangeHeader = true)
            return if (probe.isReachable) {
                PreparedServerEntry(
                    source = source,
                    playback = ResolvedPlayback.DirectStream(
                        streamUrl = probe.finalUrl,
                        isHls = lowerUrl.contains(".m3u8"),
                        headers = defaultHeaders,
                        source = source,
                    ),
                    healthState = ServerHealthState.READY,
                    statusCode = probe.statusCode,
                    latencyMs = probe.latencyMs,
                    healthScore = priorHealthScore,
                    diagnosticNote = "Stream directo (${probe.latencyMs} ms)",
                )
            } else {
                PreparedServerEntry(
                    source = source,
                    playback = ResolvedPlayback.WebEmbed(
                        embedUrl = source.url,
                        headers = defaultHeaders,
                        source = source,
                        note = "HTTP ${probe.statusCode}; abriendo reproductor directo.",
                    ),
                    healthState = if (probe.statusCode == 404 || probe.statusCode == 410) {
                        ServerHealthState.UNHEALTHY
                    } else {
                        ServerHealthState.EMBED_READY
                    },
                    statusCode = probe.statusCode,
                    latencyMs = probe.latencyMs,
                    healthScore = 0.1f,
                    diagnosticNote = "HTTP ${probe.statusCode}",
                )
            }
        }

        // All embed links (HLS, UPNShare, PDrain, Mega, MP4Upload, TeraBox, etc.)
        // are loaded as unmodified iframe players with exact source.url.
        val probe = httpClient.probeUrl(safeSourceUrl, defaultHeaders, useRangeHeader = true)
        val exactEmbedPlayback = ResolvedPlayback.WebEmbed(
            embedUrl = source.url,
            headers = defaultHeaders,
            source = source,
            note = null,
        )

        val isConfirmedNotFound = probe.statusCode == 404 || probe.statusCode == 410
        return if (isConfirmedNotFound) {
            PreparedServerEntry(
                source = source,
                playback = exactEmbedPlayback,
                healthState = ServerHealthState.UNHEALTHY,
                statusCode = probe.statusCode,
                latencyMs = probe.latencyMs,
                healthScore = 0.05f,
                diagnosticNote = "HTTP ${probe.statusCode} (disponible manualmente)",
            )
        } else {
            val note = when {
                probe.isReachable -> "Iframe listo (${probe.latencyMs} ms)"
                probe.statusCode > 0 -> "Iframe listo (HTTP ${probe.statusCode})"
                else -> "Iframe listo"
            }
            PreparedServerEntry(
                source = source,
                playback = exactEmbedPlayback,
                healthState = ServerHealthState.EMBED_READY,
                statusCode = probe.statusCode.takeIf { it > 0 },
                latencyMs = probe.latencyMs.takeIf { it > 0L },
                healthScore = if (probe.isReachable) priorHealthScore else (priorHealthScore * 0.8f),
                diagnosticNote = note,
            )
        }
    }

    suspend fun testConnection(baseUrl: String): Result<Int> = runCatching {
        val cleanBase = baseUrl.trimEnd('/')
        val page = fetchCatalog(baseUrl = cleanBase, page = 1, bypassCache = true)
        page.items.size
    }
}
