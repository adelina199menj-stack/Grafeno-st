package com.example.data.scraper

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
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal object ProviderHtmlSupport {
    private val anchorRegex = Regex("""<a\b([^>]*)>(.*?)</a\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val imageRegex = Regex("""<img\b([^>]*)>""", RegexOption.IGNORE_CASE)
    private val h1Regex = Regex("""<h1\b[^>]*>(.*?)</h1\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val headingRegex = Regex("""<h[2-5]\b[^>]*>(.*?)</h[2-5]\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val titleRegex = Regex("""<title\b[^>]*>(.*?)</title\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val paragraphRegex = Regex("""<(?:p|div)\b([^>]*)>(.*?)</(?:p|div)\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val tagsRegex = Regex("""<[^>]*>""")
    private val scriptStyleRegex = Regex("""<(?:script|style)\b[^>]*>.*?</(?:script|style)\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val episodeNumberRegex = Regex("""(?:episodio|episode|capitulo|capítulo|ver)[^0-9]*(\d+)|/(\d+)/?$""", RegexOption.IGNORE_CASE)

    data class Anchor(val attributes: String, val innerHtml: String, val start: Int)

    fun encoded(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    fun encodedPathSegment(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun pageUrl(provider: AnimeProviderId, pathAndQuery: String): String =
        "${provider.baseUrl.trimEnd('/')}/${pathAndQuery.trimStart('/')}"

    fun providerUrl(provider: AnimeProviderId, raw: String?, baseUrl: String = provider.baseUrl): String? {
        val resolved = UrlSecurity.resolvePublicHttpsUrl(raw, baseUrl) ?: return null
        val host = runCatching { java.net.URI(resolved).host }.getOrNull() ?: return null
        return resolved.takeIf { provider.acceptsHost(host) }
    }

    suspend fun fetchPage(
        httpClient: AnimeAv1HttpClient,
        provider: AnimeProviderId,
        url: String,
        referer: String? = provider.baseUrl,
        bypassCache: Boolean = false,
    ): String {
        providerUrl(provider, url) ?: throw ScraperException.Network("URL fuera del dominio registrado de ${provider.key}.")
        val result = httpClient.fetchText(
            url = url,
            referer = referer,
            bypassCache = bypassCache,
            allowedRedirectHosts = provider.domains,
        )
        val finalHost = runCatching { java.net.URI(result.finalUrl).host }.getOrNull()
        if (finalHost == null || !provider.acceptsHost(finalHost)) {
            throw ScraperException.Network("La redirección salió del dominio registrado de ${provider.key}.")
        }
        return result.body
    }

    fun anchors(html: String): List<Anchor> =
        anchorRegex.findAll(html).map { Anchor(it.groupValues[1], it.groupValues[2], it.range.first) }.toList()

    fun attribute(attributes: String, name: String): String? =
        Regex("""(?:^|\s)${Regex.escape(name)}\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
            .find(attributes)
            ?.let { it.groupValues.drop(1).firstOrNull(String::isNotEmpty) }
            ?.let(::decodeHtml)

    fun text(html: String): String = decodeHtml(
        scriptStyleRegex.replace(html, " ")
            .replace(tagsRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim(),
    )

    fun decodeHtml(value: String): String = value
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&#39;", "'", ignoreCase = true)
        .replace("&apos;", "'", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&nbsp;", " ")
        .replace(Regex("""&#(\d+);""")) { match ->
            match.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: match.value
        }

    fun firstHeading(html: String): String? =
        h1Regex.find(html)?.groupValues?.getOrNull(1)?.let(::text)?.takeIf(String::isNotBlank)
            ?: headingRegex.find(html)?.groupValues?.getOrNull(1)?.let(::text)?.takeIf(String::isNotBlank)
            ?: titleRegex.find(html)?.groupValues?.getOrNull(1)?.let(::text)?.takeIf(String::isNotBlank)

    fun firstImage(html: String, baseUrl: String, provider: AnimeProviderId): String? =
        imageRegex.findAll(html).mapNotNull { match ->
            val attrs = match.groupValues[1]
            val raw = attribute(attrs, "data-src")
                ?: attribute(attrs, "data-lazy-src")
                ?: attribute(attrs, "src")
            raw?.let { UrlSecurity.resolvePublicHttpsUrl(it, baseUrl) }
        }.firstOrNull()

    fun canonicalAnimeUrl(provider: AnimeProviderId, raw: String?, baseUrl: String = provider.baseUrl): String? {
        val safe = providerUrl(provider, raw, baseUrl) ?: return null
        val uri = runCatching { java.net.URI(safe) }.getOrNull() ?: return null
        val path = uri.path.trimEnd('/')
        if (path.isBlank() || path == "/") return null
        return "${uri.scheme}://${uri.rawAuthority}$path"
    }

    fun listPage(
        provider: AnimeProviderId,
        html: String,
        page: Int,
        linkPattern: Regex,
        synopsis: String = "",
    ): CatalogPage {
        val results = anchors(html).mapNotNull { anchor ->
            val href = attribute(anchor.attributes, "href") ?: return@mapNotNull null
            if (!linkPattern.containsMatchIn(href)) return@mapNotNull null
            val url = canonicalAnimeUrl(provider, href) ?: return@mapNotNull null
            val image = firstImage(anchor.innerHtml, provider.baseUrl, provider)
            val title = firstHeading(anchor.innerHtml)
                ?: attribute(anchor.attributes, "title")
                ?: imageAlt(anchor.innerHtml)
                ?: text(anchor.innerHtml).takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            val category = categoryFrom("${anchor.attributes} $anchor.innerHtml")
            AnimeSummary(
                id = extractNumericId(anchor.attributes) ?: url.hashCode().toString(),
                slug = url.substringAfterLast('/'),
                title = title,
                synopsis = synopsis,
                categoryId = category.first,
                categoryName = category.second,
                malId = null,
                posterUrl = image.orEmpty(),
                providerId = provider,
                canonicalUrl = url,
            )
        }.distinctBy { it.canonicalUrl }
        val current = page.coerceAtLeast(1)
        val pageSize = 20
        return CatalogPage(
            items = results,
            pagination = PaginationInfo(
                currentPage = current,
                recordsPerPage = pageSize,
                totalPages = if (results.size >= pageSize) current + 1 else current,
                totalRecords = results.size,
            ),
        )
    }

    fun singlePage(page: CatalogPage): CatalogPage =
        page.copy(
            pagination = page.pagination.copy(
                currentPage = 1,
                totalPages = 1,
            ),
        )

    fun detail(
        provider: AnimeProviderId,
        html: String,
        canonicalUrl: String,
        episodeLinks: List<Pair<String, String>>,
        generatedEpisodeUrl: (String, Int) -> String,
    ): AnimeDetail {
        val cleanUrl = canonicalAnimeUrl(provider, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica inválida para ${provider.key}.")
        val slug = cleanUrl.substringAfterLast('/')
        val title = firstHeading(html) ?: slug.replace('-', ' ').replaceFirstChar(Char::uppercase)
        val synopsis = paragraphRegex.findAll(html).firstOrNull { match ->
            val attrs = match.groupValues[1]
            val className = attribute(attrs, "class").orEmpty().lowercase()
            className.contains("sinopsis") || className.contains("description") || className.contains("desc")
        }?.groupValues?.getOrNull(2)?.let(::text)
            ?: metaContent(html, "description")
            ?: ""
        val canonicalEpisodes = episodeLinks.mapNotNull { (rawUrl, rawTitle) ->
            val safe = providerUrl(provider, rawUrl) ?: return@mapNotNull null
            val number = episodeNumber(rawUrl, rawTitle) ?: return@mapNotNull null
            EpisodeItem(
                id = number,
                number = number,
                canonicalUrl = canonicalEpisodeUrl(provider, safe),
            )
        }.distinctBy(EpisodeItem::number).sortedBy(EpisodeItem::number)
        val hintedNumbers = Regex("""episodes?\s*=\s*\[([^\]]*)]""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
            ?.let { block -> Regex("""\d+""").findAll(block).mapNotNull { it.value.toIntOrNull() }.toList() }
            .orEmpty()
        val episodes = if (canonicalEpisodes.isNotEmpty()) canonicalEpisodes else hintedNumbers.distinct().sorted().map { number ->
            EpisodeItem(number, number, canonicalUrl = generatedEpisodeUrl(slug, number))
        }
        val category = categoryFrom(html)
        val id = extractNumericId(html) ?: slug.hashCode().toString()
        val poster = metaContent(html, "og:image")
            ?.let { providerUrl(provider, it) }
            ?: firstImage(html, provider.baseUrl, provider)
            .orEmpty()
        val year = Regex("""\b(19\d{2}|20[0-3]\d)\b""").find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return AnimeDetail(
            slug = slug,
            id = id,
            title = title,
            synopsis = synopsis,
            score = null,
            votes = null,
            malId = null,
            episodesCount = maxOf(episodes.size, hintedNumbers.maxOrNull() ?: 0),
            categoryId = category.first,
            categoryName = category.second,
            posterUrl = poster,
            status = null,
            genres = genreNames(html),
            episodes = episodes,
            providerId = provider,
            canonicalUrl = cleanUrl,
        )
    }

    fun detailFromEpisodeAnchors(
        provider: AnimeProviderId,
        html: String,
        canonicalUrl: String,
        episodePath: Regex,
        generatedEpisodeUrl: (String, Int) -> String,
    ): AnimeDetail {
        val episodeLinks = anchors(html).mapNotNull { anchor ->
            val href = attribute(anchor.attributes, "href") ?: return@mapNotNull null
            if (!episodePath.containsMatchIn(href)) return@mapNotNull null
            href to text(anchor.innerHtml)
        }
        return detail(provider, html, canonicalUrl, episodeLinks, generatedEpisodeUrl)
    }

    fun episodeNumber(url: String, title: String = ""): Int? =
        episodeNumberRegex.find(url)?.let { it.groupValues.drop(1).firstNotNullOfOrNull(String::toIntOrNull) }
            ?: Regex("""\d+""").find(title)?.value?.toIntOrNull()

    fun canonicalEpisodeUrl(provider: AnimeProviderId, rawUrl: String): String? {
        val safe = providerUrl(provider, rawUrl) ?: return null
        val uri = runCatching { java.net.URI(safe) }.getOrNull() ?: return null
        val path = uri.path.trimEnd('/')
        return if (path.isBlank()) null else "${uri.scheme}://${uri.rawAuthority}$path"
    }

    fun parseTioVideos(html: String, baseUrl: String): List<VideoSource> {
        val block = Regex("""\bvideos\s*=\s*(\[[\s\S]*?]);""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1) ?: return emptyList()
        val json = block.replace("""\/""", "/").replace("""\\""", "\"")
        val array = runCatching { org.json.JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONArray(index) ?: return@mapNotNull null
            val rawUrl = item.optString(1).takeIf(String::isNotBlank) ?: return@mapNotNull null
            val safeUrl = UrlSecurity.resolvePublicHttpsUrl(rawUrl, baseUrl) ?: return@mapNotNull null
            VideoSource(
                server = item.optString(0).ifBlank { "Unknown" },
                url = safeUrl,
                audioType = AudioTrackType.SUB,
            )
        }.distinctBy(VideoSource::url)
    }

    private fun imageAlt(html: String): String? =
        imageRegex.findAll(html).mapNotNull { attribute(it.groupValues[1], "alt") }
            .firstOrNull(String::isNotBlank)

    private fun metaContent(html: String, key: String): String? {
        val regex = Regex(
            """<meta\b[^>]*(?:name|property)=["']${Regex.escape(key)}["'][^>]*content=["']([^"']+)["'][^>]*>""",
            RegexOption.IGNORE_CASE,
        )
        return regex.find(html)?.groupValues?.getOrNull(1)?.let(::decodeHtml)
    }

    private fun extractNumericId(raw: String): String? =
        Regex("""(?:data-id|id)\s*=\s*["']?(\d{1,12})""", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.getOrNull(1)

    private fun categoryFrom(raw: String): Pair<Int, String> {
        val label = Regex("""anime-type[-_ ]([a-z]+)|>\s*(TV|Serie|Pel[ií]cula|Movie|OVA|ONA)\s*<""", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.drop(1)?.firstOrNull(String::isNotBlank)
            .orEmpty()
        val category = AnimeCategory.fromRawLabelOrSlug(label) ?: AnimeCategory.TV_ANIME
        return category.categoryId to category.label
    }

    private fun genreNames(html: String): List<String> =
        anchors(html).mapNotNull { anchor ->
            val href = attribute(anchor.attributes, "href").orEmpty()
            if (href.contains("genero", true) || href.contains("genre", true)) {
                text(anchor.innerHtml).takeIf(String::isNotBlank)
            } else {
                null
            }
        }.distinct()
}
