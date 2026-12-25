package com.example.data.scraper

import android.util.Base64
import com.example.core.network.AnimeAv1HttpClient
import com.example.core.network.ScraperException
import com.example.core.network.UrlSecurity
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeDetail
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeSummary
import com.example.domain.model.AudioTrackType
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogPage
import com.example.domain.model.EpisodeItem
import com.example.domain.model.EpisodeSources
import com.example.domain.model.PaginationInfo
import com.example.domain.model.VideoSource

class JkAnimeProviderAdapter(
    private val httpClient: AnimeAv1HttpClient,
) : AnimeProviderAdapter {
    override val providerId = AnimeProviderId.JKANIME
    private val episodePath = Regex("""/[a-z0-9-]+/\d+/?$""", RegexOption.IGNORE_CASE)

    override suspend fun fetchCatalog(filter: CatalogFilterQuery, bypassCache: Boolean): CatalogPage {
        val query = filter.query.trim()
        if (query.isNotEmpty()) {
            val searchUrl = ProviderHtmlSupport.pageUrl(
                providerId,
                "/ajax/ajax_search/?q=${ProviderHtmlSupport.encoded(query)}",
            )
            val json = ProviderHtmlSupport.fetchPage(
                httpClient,
                providerId,
                searchUrl,
                bypassCache = bypassCache,
            )
            return JkAnimeHtmlParser.parseSearch(json)
        }

        val targetPage = filter.page.coerceAtLeast(1)
        val genrePath = JkAnimeHtmlParser.genrePath(filter.genre)
        var currentPage = 1
        var html = ProviderHtmlSupport.fetchPage(
            httpClient,
            providerId,
            ProviderHtmlSupport.pageUrl(
                providerId,
                if (genrePath == null) "/directorio/$targetPage" else "/directorio/$genrePath",
            ),
            bypassCache = bypassCache,
        )
        while (currentPage < targetPage) {
            val nextUrl = JkAnimeHtmlParser.nextPageUrl(html)
                ?: return JkAnimeHtmlParser.emptyCatalog(targetPage)
            html = ProviderHtmlSupport.fetchPage(
                httpClient,
                providerId,
                nextUrl,
                bypassCache = bypassCache,
            )
            currentPage++
        }
        return JkAnimeHtmlParser.parseDirectory(html, targetPage)
    }

    override suspend fun fetchAnimeDetail(canonicalUrl: String, bypassCache: Boolean): AnimeDetail {
        val safeUrl = ProviderHtmlSupport.canonicalAnimeUrl(providerId, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica inválida para JKAnime.")
        val html = ProviderHtmlSupport.fetchPage(httpClient, providerId, safeUrl, bypassCache = bypassCache)
        return JkAnimeHtmlParser.parseDetail(html, safeUrl, episodePath)
    }

    override suspend fun fetchEpisodeSources(
        canonicalUrl: String,
        bypassCache: Boolean,
        options: ProviderEpisodeOptions,
    ): EpisodeSources {
        val safeUrl = ProviderHtmlSupport.canonicalEpisodeUrl(providerId, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica de episodio inválida para JKAnime.")
        val html = ProviderHtmlSupport.fetchPage(httpClient, providerId, safeUrl, bypassCache = bypassCache)
        val found = mutableListOf<VideoSource>()
        val serversBlock = Regex("""\bservers\s*=\s*(\[[\s\S]*?]);""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
        val servers = serversBlock?.let { runCatching { org.json.JSONArray(it.replace("""\/""", "/")) }.getOrNull() }
        if (servers != null) {
            for (index in 0 until servers.length()) {
                val server = servers.optJSONObject(index) ?: continue
                val remote = server.optString("remote").takeIf(String::isNotBlank) ?: continue
                val decoded = runCatching {
                    Base64.decode(remote, Base64.DEFAULT).toString(Charsets.UTF_8)
                }.getOrNull() ?: continue
                val safe = UrlSecurity.resolvePublicHttpsUrl(decoded, providerId.baseUrl) ?: continue
                val lang = listOf("lang", "language", "type").firstNotNullOfOrNull { key ->
                    server.optString(key).takeIf(String::isNotBlank)
                }.orEmpty()
                val audio = if (lang.contains("dub", true) || lang.contains("latino", true)) {
                    AudioTrackType.DUB
                } else {
                    AudioTrackType.SUB
                }
                found += VideoSource(
                    server = server.optString("server").ifBlank { server.optString("name").ifBlank { "JKAnime" } },
                    url = safe,
                    audioType = audio,
                )
            }
        }
        ProviderHtmlSupport.anchors(html).forEach { anchor ->
            val iframeUrl = ProviderHtmlSupport.attribute(anchor.attributes, "src") ?: return@forEach
            val safe = UrlSecurity.resolvePublicHttpsUrl(iframeUrl, providerId.baseUrl) ?: return@forEach
            if (anchor.attributes.contains("iframe", true)) {
                found += VideoSource("Embed", safe, AudioTrackType.SUB)
            }
        }
        Regex("""<iframe\b[^>]*(?:src|data-src)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { match ->
                UrlSecurity.resolvePublicHttpsUrl(match.groupValues[1], providerId.baseUrl)?.let { safe ->
                    found += VideoSource("Embed", safe, AudioTrackType.SUB)
                }
            }
        return sources(found).filtered(options)
    }
}

class TioAnimeProviderAdapter(
    private val httpClient: AnimeAv1HttpClient,
) : AnimeProviderAdapter {
    override val providerId = AnimeProviderId.TIOANIME
    private val animePath = Regex("""/anime/[a-z0-9-]+/?$""", RegexOption.IGNORE_CASE)
    private val episodePath = Regex("""/ver/[a-z0-9-]+-\d+/?$""", RegexOption.IGNORE_CASE)

    override suspend fun fetchCatalog(filter: CatalogFilterQuery, bypassCache: Boolean): CatalogPage {
        val path = if (filter.query.isNotBlank()) {
            "/directorio?q=${ProviderHtmlSupport.encoded(filter.query.trim())}"
        } else {
            buildString {
                append("/directorio?p=${filter.page.coerceAtLeast(1)}")
                filter.genre.querySlug?.let { append("&genero%5B%5D=${ProviderHtmlSupport.encoded(it)}") }
            }
        }
        val html = ProviderHtmlSupport.fetchPage(
            httpClient,
            providerId,
            ProviderHtmlSupport.pageUrl(providerId, path),
            bypassCache = bypassCache,
        )
        val page = ProviderHtmlSupport.listPage(providerId, html, filter.page, animePath)
        return if (filter.query.isNotBlank()) ProviderHtmlSupport.singlePage(page) else page
    }

    override suspend fun fetchAnimeDetail(canonicalUrl: String, bypassCache: Boolean): AnimeDetail {
        val safeUrl = ProviderHtmlSupport.canonicalAnimeUrl(providerId, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica inválida para TioAnime.")
        val html = ProviderHtmlSupport.fetchPage(httpClient, providerId, safeUrl, bypassCache = bypassCache)
        return ProviderHtmlSupport.detailFromEpisodeAnchors(
            providerId,
            html,
            safeUrl,
            episodePath,
        ) { slug, number -> "${providerId.baseUrl}/ver/$slug-$number" }
    }

    override suspend fun fetchEpisodeSources(
        canonicalUrl: String,
        bypassCache: Boolean,
        options: ProviderEpisodeOptions,
    ): EpisodeSources {
        val safeUrl = ProviderHtmlSupport.canonicalEpisodeUrl(providerId, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica de episodio inválida para TioAnime.")
        val html = ProviderHtmlSupport.fetchPage(httpClient, providerId, safeUrl, bypassCache = bypassCache)
        return sources(ProviderHtmlSupport.parseTioVideos(html, providerId.baseUrl)).filtered(options)
    }
}

class MonosChinosProviderAdapter(
    private val httpClient: AnimeAv1HttpClient,
) : AnimeProviderAdapter {
    override val providerId = AnimeProviderId.MONOSCHINOS
    private val animePath = Regex("""/anime/[a-z0-9-]+/?$""", RegexOption.IGNORE_CASE)
    private val episodePath = Regex("""/ver/[a-z0-9-]*episodio-\d+/?$""", RegexOption.IGNORE_CASE)

    override suspend fun fetchCatalog(filter: CatalogFilterQuery, bypassCache: Boolean): CatalogPage {
        val path = if (filter.query.isNotBlank()) {
            "/buscar?q=${ProviderHtmlSupport.encoded(filter.query.trim())}"
        } else {
            buildString {
                append("/animes?p=${filter.page.coerceAtLeast(1)}")
                filter.genre.querySlug?.let { append("&genero=${ProviderHtmlSupport.encoded(it)}") }
            }
        }
        val html = ProviderHtmlSupport.fetchPage(
            httpClient,
            providerId,
            ProviderHtmlSupport.pageUrl(providerId, path),
            bypassCache = bypassCache,
        )
        val page = ProviderHtmlSupport.listPage(providerId, html, filter.page, animePath)
        return if (filter.query.isNotBlank()) ProviderHtmlSupport.singlePage(page) else page
    }

    override suspend fun fetchAnimeDetail(canonicalUrl: String, bypassCache: Boolean): AnimeDetail {
        val safeUrl = ProviderHtmlSupport.canonicalAnimeUrl(providerId, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica inválida para MonosChinos.")
        val html = ProviderHtmlSupport.fetchPage(httpClient, providerId, safeUrl, bypassCache = bypassCache)
        return ProviderHtmlSupport.detailFromEpisodeAnchors(
            providerId,
            html,
            safeUrl,
            episodePath,
        ) { slug, number -> "${providerId.baseUrl}/ver/$slug-episodio-$number" }
    }

    override suspend fun fetchEpisodeSources(
        canonicalUrl: String,
        bypassCache: Boolean,
        options: ProviderEpisodeOptions,
    ): EpisodeSources {
        val safeUrl = ProviderHtmlSupport.canonicalEpisodeUrl(providerId, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica de episodio inválida para MonosChinos.")
        val html = ProviderHtmlSupport.fetchPage(httpClient, providerId, safeUrl, bypassCache = bypassCache)
        val found = ProviderHtmlSupport.anchors(html).mapNotNull { anchor ->
            val classes = ProviderHtmlSupport.attribute(anchor.attributes, "class").orEmpty()
            if (!classes.split(Regex("""\s+""")).contains("play-video")) return@mapNotNull null
            val server = ProviderHtmlSupport.text(anchor.innerHtml).ifBlank { "Unknown" }
            if ((!options.includeMega && server.contains("mega", true)) ||
                options.excludeServers.any { server.contains(it, true) }
            ) return@mapNotNull null
            val encoded = ProviderHtmlSupport.attribute(anchor.attributes, "data-player") ?: return@mapNotNull null
            val decoded = runCatching {
                Base64.decode(encoded, Base64.DEFAULT).toString(Charsets.UTF_8)
            }.getOrNull() ?: return@mapNotNull null
            val safe = UrlSecurity.resolvePublicHttpsUrl(decoded, providerId.baseUrl) ?: return@mapNotNull null
            VideoSource(server = server, url = safe, audioType = AudioTrackType.SUB)
        }
        return sources(found.distinctBy(VideoSource::url))
    }
}

internal fun sources(links: List<VideoSource>): EpisodeSources {
    val unique = links.filter { UrlSecurity.validatePublicHttpsUrl(it.url) != null }
        .distinctBy { "${it.audioType.name}|${it.isDownload}|${it.url}" }
    return EpisodeSources(
        subEmbeds = unique.filter { !it.isDownload && it.audioType == AudioTrackType.SUB },
        dubEmbeds = unique.filter { !it.isDownload && it.audioType == AudioTrackType.DUB },
        subDownloads = unique.filter { it.isDownload && it.audioType == AudioTrackType.SUB },
        dubDownloads = unique.filter { it.isDownload && it.audioType == AudioTrackType.DUB },
    )
}
