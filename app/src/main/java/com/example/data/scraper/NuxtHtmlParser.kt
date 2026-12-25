package com.example.data.scraper

import android.util.Base64
import com.example.core.network.UrlSecurity
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeDetail
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.AnimeSummary
import com.example.domain.model.AudioTrackType
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogPage
import com.example.domain.model.CatalogSortOrder
import com.example.domain.model.EpisodeItem
import com.example.domain.model.EpisodeSources
import com.example.domain.model.PaginationInfo
import com.example.domain.model.VideoSource
import org.json.JSONArray
import org.json.JSONObject

object NuxtHtmlParser {

    private val categorySlugs = setOf("tv-anime", "movie", "ova", "ona", "special", "pelicula", "serie")
    private val h1Regex = Regex("""<h1[^>]*>([^<]+)</h1>""", RegexOption.IGNORE_CASE)
    private val titleRegex = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
    private val metaDescRegex = Regex("""<meta[^>]+name=["']description["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val nuxtScriptRegex = Regex("""<script[^>]+id=["']__NUXT_DATA__["'][^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val articleRegex = Regex("""<article\b[^>]*>(.*?)</article>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val anchorRegex = Regex(
        """<a[^>]+href=["'](?:https?://[^/]+)?/media/([a-z0-9-]+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val mainRegex = Regex("""<main\b[^>]*>(.*?)</main>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val stripTagRegexes = listOf("script", "style", "header", "nav", "aside", "footer").map { tag ->
        Regex("""<$tag\b[^>]*>.*?</$tag>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    }
    private val cardSlugHrefRegex = Regex(
        """href=["'](?:https?://[^/]+)?/media/([a-z0-9-]+)(?:\?[^"']*)?["']""",
        RegexOption.IGNORE_CASE,
    )
    private val headingRegex = Regex("""<(?:h1|h2|h3|h4)[^>]*>(.*?)</(?:h1|h2|h3|h4)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val imgAltRegex = Regex("""<img[^>]+alt=["']([^"']{2,140})["']""", RegexOption.IGNORE_CASE)
    private val htmlTagStripRegex = Regex("""<[^>]+>""")
    private val whitespaceCollapseRegex = Regex("""\s+""")
    private val imgSrcRegex = Regex("""<img[^>]+(?:data-src|src)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val cardScoreRegex = Regex("""\b([0-9]\.\d{1,2})\b""")
    private val cardYearRegex = Regex("""\b(19[89]\d|20[0-3]\d)\b""")
    private val pageParamRegex = Regex("""[?&]page=(\d+)""", RegexOption.IGNORE_CASE)
    private val quotedItemRegex = Regex("""["']([^"']+)["']""")
    private val intPropRegexCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    private val doublePropRegexCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    private val streamUrlPatterns = listOf(
        Regex("""(https?://[^\s"'\\<>]+\.m3u8(?:\?[^\s"'\\<>]*)?)""", RegexOption.IGNORE_CASE),
        Regex("""file\s*:\s*["']([^"']+\.(?:m3u8|mp4)[^"']*)["']""", RegexOption.IGNORE_CASE),
        Regex("""["']file["']\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""source[s]?\s*:\s*\[\s*\{\s*["']?(?:file|src)["']?\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""<source[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""(https?://[^\s"'\\<>]+\.mp4(?:\?[^\s"'\\<>]*)?)""", RegexOption.IGNORE_CASE),
    )
    private val atobRegex = Regex("""atob\(\s*["']([A-Za-z0-9+/=]{20,})["']\s*\)""")
    private val pixelDrainRegex = Regex("""pixeldrain\.com/(?:u|api/file)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
    private val iframeFallbackRegex = Regex("""<iframe[^>]+(?:src|data-src)=["'](https://[^"']+)["']""", RegexOption.IGNORE_CASE)
    private val dateYearRegex = Regex("""\b(19[7-9]\d|20[0-3]\d)\b""")
    private val episodePairRegex = Regex("""\{[^}]*?(?:id|"id")\s*:\s*(\d+)[^}]*?(?:number|num|"number"|"num")\s*:\s*(\d+)[^}]*?\}""")
    private val episodeReversedPairRegex = Regex("""\{[^}]*?(?:number|num|"number"|"num")\s*:\s*(\d+)[^}]*?(?:id|"id")\s*:\s*(\d+)[^}]*?\}""")
    private val episodeLinkRegex = Regex("""href=["']/media/[^/"']+/(\d+)["']""")
    private val episodeThumbLinkRegex = Regex("""href=["'](?:https?://[^/]+)?/media/[^/"']+/(\d+)["']""", RegexOption.IGNORE_CASE)
    private val ogImageRegex = Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private fun cdnBaseFor(baseUrl: String): String {
        val safeBase = UrlSecurity.normalizePublicBaseUrl(baseUrl) ?: UrlSecurity.DEFAULT_BASE_URL
        val host = runCatching { java.net.URI(safeBase).host?.lowercase() }.getOrNull().orEmpty()
        return if (host.isBlank() || host.startsWith("cdn.")) safeBase else "https://cdn.$host"
    }

    fun parseCatalogResults(
        html: String,
        baseUrl: String = "https://animeav1.com",
        filterQuery: CatalogFilterQuery? = null,
    ): CatalogPage {
        val allowLatestFallback = filterQuery == null || !filterQuery.hasAnyFilterOrQuery

        val resultsArray = extractCatalogArrayFromScript(html, allowLatestFallback)
        var parsedFromStructuredPayload = false

        var rawItems = if (resultsArray != null) {
            val fromScript = splitTopLevelObjects(resultsArray).mapNotNull { objLiteral ->
                parseAnimeSummaryObject(objLiteral, baseUrl)
            }
            if (fromScript.isNotEmpty()) {
                parsedFromStructuredPayload = true
            }
            fromScript
        } else {
            emptyList()
        }

        if (rawItems.isEmpty()) {
            val nuxtItems = parseCatalogFromNuxtDataJson(html, baseUrl, allowLatestFallback)
            if (nuxtItems.isNotEmpty()) {
                parsedFromStructuredPayload = true
                rawItems = nuxtItems
            } else {
                rawItems = parseCatalogFromScopedHtml(html, baseUrl)
            }
        }

        val paginationObj = extractBalancedObjectAfterToken(html, "pagination:")
            ?: extractBalancedObjectAfterToken(html, "\"pagination\":")
        val pagination = if (paginationObj != null) {
            PaginationInfo(
                currentPage = extractTopLevelIntProperty(paginationObj, "currentPage") ?: 1,
                recordsPerPage = extractTopLevelIntProperty(paginationObj, "recordsPerPage") ?: 20,
                totalPages = extractTopLevelIntProperty(paginationObj, "totalPages") ?: 1,
                totalRecords = extractTopLevelIntProperty(paginationObj, "totalRecords") ?: rawItems.size,
            )
        } else {
            parseHtmlPagination(html, rawItems.size, filterQuery?.page ?: 1)
        }

        val verifiedItems = applyPostParseFilterIntegrity(
            items = rawItems.distinctBy { it.slug },
            filterQuery = filterQuery,
            preserveServerOrder = parsedFromStructuredPayload,
        ).map { item ->
            val safeBase = UrlSecurity.normalizePublicBaseUrl(baseUrl) ?: UrlSecurity.DEFAULT_BASE_URL
            item.copy(
                providerId = AnimeProviderId.ANIMEAV1,
                canonicalUrl = item.canonicalUrl ?: "$safeBase/media/${item.slug}",
            )
        }

        return CatalogPage(
            items = verifiedItems,
            pagination = pagination,
        )
    }

    private fun extractCatalogArrayFromScript(
        html: String,
        allowLatestFallback: Boolean,
    ): String? {
        val primaryTokens = listOf(
            "results:",
            "\"results\":",
            "searchResults:",
            "\"searchResults\":",
            "catalog:",
            "\"catalog\":",
        )
        for (token in primaryTokens) {
            val block = extractBalancedArrayAfterToken(html, token)
            if (block != null && blockContainsAnimeObjects(block)) {
                return block
            }
        }

        val secondaryTokens = if (allowLatestFallback) {
            listOf("latest:", "\"latest\":", "media:", "\"media\":", "animes:", "\"animes\":")
        } else {
            listOf("media:", "\"media\":", "animes:", "\"animes\":")
        }
        for (token in secondaryTokens) {
            val block = extractBalancedArrayAfterToken(html, token)
            if (block != null && blockContainsAnimeObjects(block)) {
                return block
            }
        }
        return null
    }

    private fun blockContainsAnimeObjects(arrayBlock: String): Boolean {
        return arrayBlock.contains("slug") && arrayBlock.contains("title")
    }

    fun parseAnimeDetail(
        html: String,
        fallbackSlug: String,
        baseUrl: String = "https://animeav1.com",
    ): AnimeDetail {
        val cleanFallbackSlug = sanitizeSlug(fallbackSlug)
        val safeBase = UrlSecurity.normalizePublicBaseUrl(baseUrl) ?: UrlSecurity.DEFAULT_BASE_URL
        val episodesArray = extractBalancedArrayAfterToken(html, "episodes:")
            ?: extractBalancedArrayAfterToken(html, "\"episodes\":")
        val episodes = if (episodesArray != null) {
            parseEpisodesFromBlock(episodesArray)
        } else {
            parseEpisodesFallback(html)
        }

        // Scope strictly to the root media object so nested category/genre slugs never override anime slug
        val mediaScope = extractMediaDetailScope(html, cleanFallbackSlug)
        val topLevelScope = stripNestedContainers(mediaScope)

        val id = extractTopLevelStringProperty(topLevelScope, "id")
            ?: extractTopLevelIntProperty(topLevelScope, "id")?.toString()
            ?: extractTopLevelStringProperty(topLevelScope, "mediaId")
            ?: extractNumericIdNearSlug(html, cleanFallbackSlug)
            ?: "0"

        val parsedSlug = extractTopLevelStringProperty(topLevelScope, "slug")
        val resolvedSlug = when {
            cleanFallbackSlug.isNotBlank() && parsedSlug in categorySlugs -> cleanFallbackSlug
            !parsedSlug.isNullOrBlank() && parsedSlug !in categorySlugs -> sanitizeSlug(parsedSlug)
            else -> cleanFallbackSlug
        }

        val title = extractTopLevelStringProperty(topLevelScope, "title")
            ?: extractHtmlTitle(html)
            ?: resolvedSlug.replace('-', ' ').replaceFirstChar { it.uppercase() }

        val synopsis = extractTopLevelStringProperty(topLevelScope, "synopsis")
            ?: extractMetaDescription(html)
            ?: "Sin sinopsis disponible."

        val episodesCount = extractTopLevelIntProperty(topLevelScope, "episodesCount")
            ?: episodes.maxOfOrNull { it.number }
            ?: episodes.size

        val score = extractTopLevelDoubleProperty(topLevelScope, "score")
        val votes = extractTopLevelIntProperty(topLevelScope, "votes")
        val malId = extractTopLevelIntProperty(topLevelScope, "malId")
        val status = extractTopLevelStringProperty(topLevelScope, "status")

        val categoryObj = extractBalancedObjectAfterToken(mediaScope, "category:")
            ?: extractBalancedObjectAfterToken(mediaScope, "\"category\":")
        val categoryId = categoryObj?.let { extractTopLevelIntProperty(it, "id") }
            ?: extractTopLevelIntProperty(topLevelScope, "categoryId")
            ?: 1
        val categoryName = categoryObj?.let { extractTopLevelStringProperty(it, "name") }
            ?: AnimeCategory.fromId(categoryId).label

        val genres = extractNormalizedGenres(mediaScope)

        val explicitPoster = extractPosterUrl(mediaScope, baseUrl)
            ?: extractOgImage(html, baseUrl)
        val posterUrl = explicitPoster ?: buildDefaultPosterUrl(id, baseUrl)

        val htmlEpisodeThumbs = extractEpisodeThumbnailsFromHtml(html, baseUrl)
        val cdnBase = cdnBaseFor(baseUrl)
        val defaultScreenshotBase = if (id.isNotBlank() && id != "0" && id.all { it.isDigit() }) {
            "$cdnBase/screenshots/$id"
        } else {
            null
        }
        val enrichedEpisodes = episodes.sortedBy { it.number }.map { ep ->
            val resolvedThumb = ep.thumbnailUrl
                ?: htmlEpisodeThumbs[ep.number]
                ?: defaultScreenshotBase?.let { "$it/${ep.number}.jpg" }
            ep.copy(
                thumbnailUrl = resolvedThumb,
                canonicalUrl = ep.canonicalUrl ?: "$safeBase/media/$resolvedSlug/${ep.number}",
            )
        }

        return AnimeDetail(
            slug = resolvedSlug,
            id = id,
            title = title,
            synopsis = synopsis,
            score = score,
            votes = votes,
            malId = malId,
            episodesCount = episodesCount,
            categoryId = categoryId,
            categoryName = categoryName,
            posterUrl = posterUrl,
            status = status,
            genres = genres,
            episodes = enrichedEpisodes,
            providerId = AnimeProviderId.ANIMEAV1,
            canonicalUrl = "$safeBase/media/$resolvedSlug",
        )
    }

    fun parseEpisodeSources(html: String): EpisodeSources {
        val embedsBlock = extractBalancedObjectAfterToken(html, "embeds:")
            ?: extractBalancedObjectAfterToken(html, "\"embeds\":")
        val downloadsBlock = extractBalancedObjectAfterToken(html, "downloads:")
            ?: extractBalancedObjectAfterToken(html, "\"downloads\":")

        var subEmbeds = embedsBlock?.let {
            extractBalancedArrayAfterToken(it, "SUB:")
                ?: extractBalancedArrayAfterToken(it, "\"SUB\":")
        }?.let { parseVideoSourceList(it, AudioTrackType.SUB, isDownload = false) }.orEmpty()

        val dubEmbeds = embedsBlock?.let {
            extractBalancedArrayAfterToken(it, "DUB:")
                ?: extractBalancedArrayAfterToken(it, "\"DUB\":")
        }?.let { parseVideoSourceList(it, AudioTrackType.DUB, isDownload = false) }.orEmpty()

        val subDownloads = downloadsBlock?.let {
            extractBalancedArrayAfterToken(it, "SUB:")
                ?: extractBalancedArrayAfterToken(it, "\"SUB\":")
        }?.let { parseVideoSourceList(it, AudioTrackType.SUB, isDownload = true) }.orEmpty()

        val dubDownloads = downloadsBlock?.let {
            extractBalancedArrayAfterToken(it, "DUB:")
                ?: extractBalancedArrayAfterToken(it, "\"DUB\":")
        }?.let { parseVideoSourceList(it, AudioTrackType.DUB, isDownload = true) }.orEmpty()

        // Fallback if embeds are present directly as iframe/player URLs in HTML
        if (subEmbeds.isEmpty() && dubEmbeds.isEmpty()) {
            subEmbeds = parseEmbedIframesFallback(html)
        }

        return EpisodeSources(
            subEmbeds = sortSourcesByPreference(subEmbeds),
            dubEmbeds = sortSourcesByPreference(dubEmbeds),
            subDownloads = subDownloads,
            dubDownloads = dubDownloads,
        )
    }

    fun extractDirectStreamUrl(playerHtml: String): String? {
        if (playerHtml.trimStart().startsWith("#EXTM3U")) {
            return null
        }
        for (regex in streamUrlPatterns) {
            val match = regex.find(playerHtml) ?: continue
            val candidate = UrlSecurity.validatePublicHttpsUrl(unescapeJsString(match.groupValues[1]))
                ?: continue
            if (candidate.contains(".m3u8", ignoreCase = true) ||
                candidate.contains(".mp4", ignoreCase = true) ||
                candidate.contains("master", ignoreCase = true)
            ) {
                return candidate
            }
        }

        // Check base64-encoded stream hints like atob("aHR0cHM6...")
        for (match in atobRegex.findAll(playerHtml)) {
            val decoded = runCatching {
                String(Base64.decode(match.groupValues[1], Base64.DEFAULT))
            }.getOrNull()?.trim() ?: continue
            val safeDecoded = UrlSecurity.validatePublicHttpsUrl(decoded) ?: continue
            if (safeDecoded.contains(".m3u8", ignoreCase = true) ||
                safeDecoded.contains(".mp4", ignoreCase = true)
            ) {
                return safeDecoded
            }
        }
        return null
    }

    fun extractPixelDrainFileUrl(embedUrl: String): String? {
        val id = pixelDrainRegex.find(embedUrl)?.groupValues?.getOrNull(1) ?: return null
        return "https://pixeldrain.com/api/file/$id"
    }

    private fun parseEmbedIframesFallback(html: String): List<VideoSource> {
        val found = mutableListOf<VideoSource>()
        for (match in iframeFallbackRegex.findAll(html)) {
            val url = UrlSecurity.validatePublicHttpsUrl(match.groupValues[1]) ?: continue
            val server = when {
                url.contains("zilla-networks", ignoreCase = true) -> "HLS"
                url.contains("pixeldrain", ignoreCase = true) -> "PDrain"
                url.contains("uns.bio", ignoreCase = true) || url.contains("upn", ignoreCase = true) -> "UPNShare"
                url.contains("mp4upload", ignoreCase = true) -> "MP4Upload"
                url.contains("mega.nz", ignoreCase = true) -> "Mega"
                else -> "Embed"
            }
            found.add(VideoSource(server = server, url = url, audioType = AudioTrackType.SUB))
        }
        return found.distinctBy { it.url }
    }

    private fun sortSourcesByPreference(sources: List<VideoSource>): List<VideoSource> =
        com.example.data.player.ServerPriority.sortVideoSources(sources)

    private fun parseAnimeSummaryObject(obj: String, baseUrl: String): AnimeSummary? {
        val topLevel = stripNestedContainers(obj)
        val rawSlug = extractTopLevelStringProperty(topLevel, "slug") ?: return null
        val slug = sanitizeSlug(rawSlug)
        if (slug.isBlank() || slug in categorySlugs) return null
        val title = extractTopLevelStringProperty(topLevel, "title") ?: return null
        val id = extractTopLevelStringProperty(topLevel, "id")
            ?: extractTopLevelIntProperty(topLevel, "id")?.toString()
            ?: "0"
        val synopsis = extractTopLevelStringProperty(topLevel, "synopsis").orEmpty()

        val catObj = extractBalancedObjectAfterToken(obj, "category:")
            ?: extractBalancedObjectAfterToken(obj, "\"category\":")
        val categoryId = extractTopLevelIntProperty(topLevel, "categoryId")
            ?: catObj?.let { extractTopLevelIntProperty(it, "id") }
            ?: 1
        val categoryName = catObj?.let { extractTopLevelStringProperty(it, "name") }
            ?: AnimeCategory.fromId(categoryId).label
        val malId = extractTopLevelIntProperty(topLevel, "malId")
            ?: catObj?.let { extractTopLevelIntProperty(it, "malId") }
        val score = extractTopLevelDoubleProperty(topLevel, "score")
        val status = extractTopLevelStringProperty(topLevel, "status")
        val year = extractTopLevelIntProperty(topLevel, "year")
            ?: extractTopLevelIntProperty(topLevel, "releaseYear")
            ?: extractYearFromDateProperty(topLevel)
        val genres = extractNormalizedGenres(obj)
        val posterUrl = extractPosterUrl(obj, baseUrl) ?: buildDefaultPosterUrl(id, baseUrl)

        return AnimeSummary(
            id = id,
            slug = slug,
            title = title,
            synopsis = synopsis,
            categoryId = categoryId,
            categoryName = categoryName,
            malId = malId,
            posterUrl = posterUrl,
            score = score,
            status = status,
            genres = genres,
            year = year,
        )
    }

    private fun extractYearFromDateProperty(topLevel: String): Int? {
        val dateKeys = listOf("airedFrom", "startDate", "releaseDate", "aired", "createdAt")
        for (key in dateKeys) {
            val raw = extractTopLevelStringProperty(topLevel, key) ?: continue
            val year = dateYearRegex.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (year != null) return year
        }
        return null
    }

    private fun sanitizeSlug(raw: String): String {
        return UrlSecurity.sanitizeSlug(raw).orEmpty()
    }

    private fun parseEpisodesFromBlock(block: String): List<EpisodeItem> {
        val items = episodePairRegex.findAll(block).map { match ->
            EpisodeItem(
                id = match.groupValues[1].toIntOrNull() ?: 0,
                number = match.groupValues[2].toIntOrNull() ?: 0,
            )
        }.toList()
        if (items.isNotEmpty()) return items.filter { it.number >= 0 }.distinctBy { it.number }

        return episodeReversedPairRegex.findAll(block).map { match ->
            EpisodeItem(
                id = match.groupValues[2].toIntOrNull() ?: 0,
                number = match.groupValues[1].toIntOrNull() ?: 0,
            )
        }.filter { it.number >= 0 }.distinctBy { it.number }.toList()
    }

    private fun parseEpisodesFallback(html: String): List<EpisodeItem> {
        return episodeLinkRegex.findAll(html)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it > 0 }
            .distinct()
            .sorted()
            .map { EpisodeItem(id = it, number = it) }
            .toList()
    }

    private fun extractEpisodeThumbnailsFromHtml(html: String, baseUrl: String): Map<Int, String> {
        val thumbnails = mutableMapOf<Int, String>()

        for (match in articleRegex.findAll(html)) {
            val block = match.groupValues[1]
            val epNum = episodeThumbLinkRegex.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: continue
            val imgRaw = imgSrcRegex.find(block)?.groupValues?.getOrNull(1) ?: continue
            val safeImg = resolveUrl(imgRaw, baseUrl) ?: continue
            thumbnails.putIfAbsent(epNum, safeImg)
        }

        val cdnBaseEscaped = Regex.escape(cdnBaseFor(baseUrl))
        val screenshotRegex = Regex(
            """($cdnBaseEscaped/screenshots/\d+/(\d+)\.(?:jpg|jpeg|webp|png))""",
            RegexOption.IGNORE_CASE,
        )
        for (match in screenshotRegex.findAll(html)) {
            val epNum = match.groupValues[2].toIntOrNull() ?: continue
            val safeImg = UrlSecurity.validatePublicHttpsUrl(match.groupValues[1]) ?: continue
            thumbnails.putIfAbsent(epNum, safeImg)
        }
        return thumbnails
    }

    private fun parseVideoSourceList(
        arrayBlock: String,
        audioType: AudioTrackType,
        isDownload: Boolean,
    ): List<VideoSource> {
        return splitTopLevelObjects(arrayBlock).mapNotNull { obj ->
            val topLevel = stripNestedContainers(obj)
            val server = extractTopLevelStringProperty(topLevel, "server") ?: return@mapNotNull null
            val rawUrl = extractTopLevelStringProperty(topLevel, "url") ?: return@mapNotNull null
            val url = UrlSecurity.validatePublicHttpsUrl(rawUrl) ?: return@mapNotNull null
            VideoSource(
                server = server,
                url = url,
                audioType = audioType,
                isDownload = isDownload,
            )
        }
    }

    private fun extractMediaDetailScope(html: String, slug: String): String {
        val epCountIdx = html.indexOf("episodesCount:")
        if (epCountIdx >= 0) {
            // Find the enclosing object start '{' around episodesCount instead of arbitrary -2500 offset
            val openBraceIdx = findEnclosingObjectStart(html, epCountIdx)
            if (openBraceIdx >= 0) {
                val closeBraceIdx = findMatchingDelimiter(html, openBraceIdx, '{', '}')
                if (closeBraceIdx > openBraceIdx) {
                    return html.substring(openBraceIdx, closeBraceIdx + 1)
                }
            }
            val start = (epCountIdx - 600).coerceAtLeast(0)
            val end = (epCountIdx + 4000).coerceAtMost(html.length)
            return html.substring(start, end)
        }
        val slugIdx = html.indexOf("slug:\"$slug\"")
        if (slugIdx >= 0) {
            val openBraceIdx = findEnclosingObjectStart(html, slugIdx)
            if (openBraceIdx >= 0) {
                val closeBraceIdx = findMatchingDelimiter(html, openBraceIdx, '{', '}')
                if (closeBraceIdx > openBraceIdx) {
                    return html.substring(openBraceIdx, closeBraceIdx + 1)
                }
            }
        }
        return html
    }

    private fun findEnclosingObjectStart(text: String, pos: Int): Int {
        var braceDepth = 0
        var bracketDepth = 0
        var inQuote: Char? = null
        var i = pos
        while (i >= 0) {
            val c = text[i]
            if (inQuote != null) {
                if (c == inQuote && !isEscapedBackwards(text, i)) {
                    inQuote = null
                }
                i--
                continue
            }
            when (c) {
                '"', '\'' -> inQuote = c
                '}' -> braceDepth++
                '{' -> {
                    if (braceDepth == 0 && bracketDepth == 0) return i
                    if (braceDepth > 0) braceDepth--
                }
                ']' -> bracketDepth++
                '[' -> if (bracketDepth > 0) bracketDepth--
            }
            i--
        }
        return -1
    }

    private fun isEscapedBackwards(text: String, index: Int): Boolean {
        var backslashes = 0
        var j = index - 1
        while (j >= 0 && text[j] == '\\') {
            backslashes++
            j--
        }
        return (backslashes and 1) == 1
    }

    /**
     * Replaces nested `{...}` and `[...]` blocks inside an object literal with `{}` / `[]`
     * so top-level key searches never accidentally read nested keys like `category.slug`.
     */
    internal fun stripNestedContainers(objLiteral: String): String {
        val trimmed = objLiteral.trim()
        if (!trimmed.startsWith("{")) return objLiteral
        val sb = StringBuilder(trimmed.length)
        var depth = 0
        var inQuote: Char? = null
        var escaped = false
        for (i in trimmed.indices) {
            val c = trimmed[i]
            if (escaped) {
                if (depth <= 1) sb.append(c)
                escaped = false
                continue
            }
            if (inQuote != null) {
                if (depth <= 1) sb.append(c)
                if (c == '\\') escaped = true else if (c == inQuote) inQuote = null
                continue
            }
            when (c) {
                '"', '\'' -> {
                    inQuote = c
                    if (depth <= 1) sb.append(c)
                }
                '{', '[' -> {
                    depth++
                    if (depth <= 1) sb.append(c)
                }
                '}', ']' -> {
                    if (depth <= 1) sb.append(c)
                    if (depth > 0) depth--
                }
                else -> if (depth <= 1) sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun extractNumericIdNearSlug(html: String, slug: String): String? {
        val idx = html.indexOf("\"$slug\"")
        if (idx < 0) return null
        val window = html.substring((idx - 350).coerceAtLeast(0), (idx + 350).coerceAtMost(html.length))
        return extractTopLevelStringProperty(window, "id")
            ?: extractTopLevelIntProperty(window, "id")?.toString()
    }

    private fun extractPosterUrl(scope: String, baseUrl: String): String? {
        val topLevel = stripNestedContainers(scope)
        val keys = listOf("poster", "cover", "image", "thumbnail", "banner")
        for (key in keys) {
            val value = extractTopLevelStringProperty(topLevel, key)
            if (!value.isNullOrBlank()) {
                return resolveUrl(value, baseUrl)
            }
        }
        val cdnBaseEscaped = Regex.escape(cdnBaseFor(baseUrl))
        val cdnRegex = Regex("""($cdnBaseEscaped/covers/[^\s"'\\]+)""")
        return cdnRegex.find(scope)?.groupValues?.getOrNull(1)
            ?.let { UrlSecurity.validatePublicHttpsUrl(it) }
    }

    private fun buildDefaultPosterUrl(id: String, baseUrl: String): String {
        val cleanId = id.trim()
        val safeBase = UrlSecurity.normalizePublicBaseUrl(baseUrl) ?: UrlSecurity.DEFAULT_BASE_URL
        if (cleanId.isNotEmpty() && cleanId != "0" && cleanId.all { it.isDigit() }) {
            return "${cdnBaseFor(safeBase)}/covers/$cleanId.jpg"
        }
        return "$safeBase/covers/$cleanId.jpg"
    }

    private fun resolveUrl(raw: String, baseUrl: String): String? {
        return UrlSecurity.resolvePublicHttpsUrl(raw, baseUrl)
    }

    private fun extractOgImage(html: String, baseUrl: String): String? {
        val raw = ogImageRegex.find(html)?.groupValues?.getOrNull(1) ?: return null
        return resolveUrl(raw, baseUrl)
    }

    private fun extractHtmlTitle(html: String): String? {
        val h1 = h1Regex.find(html)?.groupValues?.getOrNull(1)?.trim()
        if (!h1.isNullOrBlank()) return h1
        return titleRegex.find(html)?.groupValues?.getOrNull(1)
            ?.substringBefore("—")
            ?.substringBefore("|")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractMetaDescription(html: String): String? {
        return metaDescRegex.find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun parseCatalogFromNuxtDataJson(
        html: String,
        baseUrl: String,
        allowLatestFallback: Boolean,
    ): List<AnimeSummary> {
        val jsonText = nuxtScriptRegex.find(html)?.groupValues?.getOrNull(1)?.trim() ?: return emptyList()
        return runCatching {
            val arr = JSONArray(jsonText)
            val targetKeys = if (allowLatestFallback) {
                listOf("results", "searchResults", "catalog", "latest")
            } else {
                listOf("results", "searchResults", "catalog")
            }

            // Follow explicit catalog container keys first so header/sidebar objects are never mixed in
            for (key in targetKeys) {
                for (i in 0 until arr.length()) {
                    val container = arr.optJSONObject(i) ?: continue
                    if (container.has(key)) {
                        val resolvedList = resolveNuxtIndex(arr, container.opt(key)) as? JSONArray ?: continue
                        val parsed = parseNuxtIndexedSummaryArray(arr, resolvedList, baseUrl)
                        if (parsed.isNotEmpty()) return@runCatching parsed
                    }
                }
            }

            if (!allowLatestFallback) return@runCatching emptyList()

            val collected = mutableListOf<AnimeSummary>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseNuxtSummaryObject(arr, obj, baseUrl)?.let { collected.add(it) }
            }
            collected
        }.getOrDefault(emptyList())
    }

    private fun parseNuxtIndexedSummaryArray(
        arr: JSONArray,
        refArray: JSONArray,
        baseUrl: String,
    ): List<AnimeSummary> {
        val result = mutableListOf<AnimeSummary>()
        for (idx in 0 until refArray.length()) {
            val itemObj = resolveNuxtIndex(arr, refArray.opt(idx)) as? JSONObject ?: continue
            parseNuxtSummaryObject(arr, itemObj, baseUrl)?.let { result.add(it) }
        }
        return result
    }

    private fun parseNuxtSummaryObject(
        arr: JSONArray,
        obj: JSONObject,
        baseUrl: String,
    ): AnimeSummary? {
        if (!obj.has("slug") || !obj.has("title")) return null
        val slug = resolveNuxtIndex(arr, obj.opt("slug")) as? String ?: return null
        val cleanSlug = sanitizeSlug(slug)
        if (cleanSlug.isBlank() || cleanSlug in categorySlugs) return null
        val title = resolveNuxtIndex(arr, obj.opt("title")) as? String ?: return null
        val idVal = resolveNuxtIndex(arr, obj.opt("id"))?.toString() ?: "0"
        val synopsis = resolveNuxtIndex(arr, obj.opt("synopsis")) as? String ?: ""
        val catObj = resolveNuxtIndex(arr, obj.opt("category")) as? JSONObject
        val catId = (resolveNuxtIndex(arr, obj.opt("categoryId")) as? Number)?.toInt()
            ?: (catObj?.let { resolveNuxtIndex(arr, it.opt("id")) as? Number })?.toInt()
            ?: 1
        val catName = (catObj?.let { resolveNuxtIndex(arr, it.opt("name")) as? String })
            ?: AnimeCategory.fromId(catId).label
        val malId = (resolveNuxtIndex(arr, obj.opt("malId")) as? Number)?.toInt()
        val score = (resolveNuxtIndex(arr, obj.opt("score")) as? Number)?.toDouble()
        val status = resolveNuxtIndex(arr, obj.opt("status")) as? String
        val year = (resolveNuxtIndex(arr, obj.opt("year")) as? Number)?.toInt()
        val posterRaw = resolveNuxtIndex(arr, obj.opt("poster")) as? String
        val poster = posterRaw?.let { resolveUrl(it, baseUrl) } ?: buildDefaultPosterUrl(idVal, baseUrl)
        return AnimeSummary(
            id = idVal,
            slug = cleanSlug,
            title = title,
            synopsis = synopsis,
            categoryId = catId,
            categoryName = catName,
            malId = malId,
            posterUrl = poster,
            score = score,
            status = status,
            year = year,
        )
    }

    private fun resolveNuxtIndex(arr: JSONArray, raw: Any?): Any? {
        return when (raw) {
            is Int -> if (raw in 0 until arr.length()) arr.opt(raw) else raw
            else -> raw
        }
    }

    /**
     * Scoped HTML fallback: strips header, nav, aside, footer, and scripts,
     * isolates <main> if present, and extracts structured <article> cards or /media/{slug} links.
     */
    private fun parseCatalogFromScopedHtml(html: String, baseUrl: String): List<AnimeSummary> {
        val scoped = isolateCatalogHtmlScope(html)
        val articles = articleRegex.findAll(scoped).toList()

        if (articles.isNotEmpty()) {
            val fromArticles = articles.mapNotNull { match ->
                parseCardHtmlBlock(match.groupValues[1], baseUrl)
            }.distinctBy { it.slug }
            if (fromArticles.isNotEmpty()) return fromArticles
        }

        return anchorRegex.findAll(scoped).mapNotNull { match ->
            val slug = match.groupValues[1]
            if (slug.contains("/") || slug in categorySlugs) return@mapNotNull null
            parseCardHtmlBlock(match.groupValues[2], baseUrl, forcedSlug = slug)
        }.distinctBy { it.slug }.toList()
    }

    private fun isolateCatalogHtmlScope(html: String): String {
        var scoped = mainRegex.find(html)?.groupValues?.getOrNull(1) ?: html
        for (regex in stripTagRegexes) {
            scoped = scoped.replace(regex, " ")
        }
        return scoped
    }

    private fun parseCardHtmlBlock(
        cardHtml: String,
        baseUrl: String,
        forcedSlug: String? = null,
    ): AnimeSummary? {
        val slug = forcedSlug ?: cardSlugHrefRegex.find(cardHtml)?.groupValues?.getOrNull(1) ?: return null

        if (slug.isBlank() || slug in categorySlugs) return null

        val rawTitle = headingRegex.find(cardHtml)?.groupValues?.getOrNull(1)
            ?.replace(htmlTagStripRegex, " ")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: imgAltRegex.find(cardHtml)?.groupValues?.getOrNull(1)?.trim()
            ?: slug.replace('-', ' ').replaceFirstChar { it.uppercase() }
        val title = decodeHtmlEntities(rawTitle).replace(whitespaceCollapseRegex, " ").trim()

        val posterUrl = imgSrcRegex.find(cardHtml)?.groupValues?.getOrNull(1)?.let { resolveUrl(it, baseUrl) }
            ?: "$baseUrl/covers/$slug.jpg"

        val plainText = decodeHtmlEntities(cardHtml.replace(htmlTagStripRegex, " "))
        val detectedCategory = AnimeCategory.fromRawLabelOrSlug(plainText) ?: AnimeCategory.TV_ANIME
        val score = cardScoreRegex.find(plainText)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?.takeIf { it in 1.0..10.0 }
        val year = cardYearRegex.find(plainText)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val status = when {
            plainText.contains("En emisión", ignoreCase = true) -> "En emisión"
            plainText.contains("Finalizado", ignoreCase = true) -> "Finalizado"
            plainText.contains("Próximamente", ignoreCase = true) -> "Próximamente"
            else -> null
        }

        return AnimeSummary(
            id = slug,
            slug = slug,
            title = title,
            synopsis = "",
            categoryId = detectedCategory.categoryId,
            categoryName = detectedCategory.label,
            malId = null,
            posterUrl = posterUrl,
            score = score,
            status = status,
            year = year,
        )
    }

    private fun decodeHtmlEntities(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    }

    private fun parseHtmlPagination(
        html: String,
        itemCount: Int,
        requestedPage: Int,
    ): PaginationInfo {
        val pageNumbers = pageParamRegex
            .findAll(html)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 1..500 }
            .toList()
        val maxPage = (pageNumbers.maxOrNull() ?: requestedPage).coerceAtLeast(requestedPage)
        return PaginationInfo(
            currentPage = requestedPage,
            recordsPerPage = itemCount.coerceAtLeast(20),
            totalPages = maxPage,
            totalRecords = (itemCount * maxPage).coerceAtLeast(itemCount),
        )
    }

    private fun applyPostParseFilterIntegrity(
        items: List<AnimeSummary>,
        filterQuery: CatalogFilterQuery?,
        preserveServerOrder: Boolean,
    ): List<AnimeSummary> {
        if (filterQuery == null || items.isEmpty()) return items
        var filtered = items

        if (filterQuery.category != AnimeCategory.ALL) {
            val matchingCategory = filtered.filter { it.categoryId == filterQuery.category.categoryId }
            if (matchingCategory.isNotEmpty()) {
                filtered = matchingCategory
            }
        }

        if (filterQuery.year != null) {
            val withYear = filtered.filter { it.year == filterQuery.year }
            if (withYear.isNotEmpty()) {
                filtered = withYear
            }
        }

        if (filterQuery.status != AnimeStatusFilter.ALL) {
            val needle = when (filterQuery.status) {
                AnimeStatusFilter.ONGOING -> "emisi"
                AnimeStatusFilter.FINISHED -> "finaliz"
                AnimeStatusFilter.UPCOMING -> "próxim"
                AnimeStatusFilter.ALL -> ""
            }
            val withStatus = filtered.filter { item ->
                val raw = item.status?.lowercase() ?: return@filter false
                raw.contains(needle) || (needle == "próxim" && raw.contains("proxim"))
            }
            if (withStatus.isNotEmpty()) {
                filtered = withStatus
            }
        }

        return when (filterQuery.sortOrder) {
            CatalogSortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
            CatalogSortOrder.SCORE -> {
                if (filtered.any { it.score != null && it.score > 0.0 }) {
                    filtered.sortedByDescending { it.score ?: -1.0 }
                } else {
                    filtered
                }
            }
            CatalogSortOrder.LATEST_RELEASES -> {
                if (!preserveServerOrder && filtered.any { it.year != null }) {
                    filtered.sortedByDescending { it.year ?: 0 }
                } else {
                    filtered
                }
            }
            CatalogSortOrder.DEFAULT,
            CatalogSortOrder.POPULAR,
            CatalogSortOrder.RECENTLY_ADDED,
            -> filtered
        }
    }

    internal fun extractBalancedArrayAfterToken(source: String, token: String): String? {
        return extractBalancedBlockAfterToken(source, token, '[', ']')
    }

    internal fun extractBalancedObjectAfterToken(source: String, token: String): String? {
        return extractBalancedBlockAfterToken(source, token, '{', '}')
    }

    private fun extractBalancedBlockAfterToken(
        source: String,
        token: String,
        openChar: Char,
        closeChar: Char,
    ): String? {
        var searchFrom = 0
        while (searchFrom < source.length) {
            val tokenIdx = source.indexOf(token, startIndex = searchFrom)
            if (tokenIdx < 0) return null
            var i = tokenIdx + token.length
            while (i < source.length && source[i].isWhitespace()) i++
            if (i < source.length && source[i] == openChar) {
                val endIdx = findMatchingDelimiter(source, i, openChar, closeChar)
                if (endIdx > i) {
                    return source.substring(i, endIdx + 1)
                }
            }
            searchFrom = tokenIdx + token.length
        }
        return null
    }

    private fun findMatchingDelimiter(
        text: String,
        startIdx: Int,
        openChar: Char,
        closeChar: Char,
    ): Int {
        var depth = 0
        var inQuote: Char? = null
        var escaped = false
        for (i in startIdx until text.length) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (inQuote != null) {
                if (c == '\\') {
                    escaped = true
                } else if (c == inQuote) {
                    inQuote = null
                }
                continue
            }
            when (c) {
                '"', '\'' -> inQuote = c
                openChar -> depth++
                closeChar -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun splitTopLevelObjects(arrayBlock: String): List<String> {
        val result = mutableListOf<String>()
        var i = 0
        while (i < arrayBlock.length) {
            if (arrayBlock[i] == '{') {
                val end = findMatchingDelimiter(arrayBlock, i, '{', '}')
                if (end > i) {
                    result.add(arrayBlock.substring(i, end + 1))
                    i = end + 1
                    continue
                }
            }
            i++
        }
        return result
    }

    private fun extractTopLevelStringProperty(obj: String, key: String): String? {
        val keyPatterns = listOf("$key:\"", "\"$key\":\"", "$key: \"", "\"$key\": \"")
        for (prefix in keyPatterns) {
            var idx = obj.indexOf(prefix)
            while (idx >= 0) {
                val validBoundary = idx == 0 || (!obj[idx - 1].isLetterOrDigit() && obj[idx - 1] != '_')
                if (validBoundary) {
                    val valueStart = idx + prefix.length
                    val valueEnd = findStringEnd(obj, valueStart, '"')
                    if (valueEnd >= valueStart) {
                        return unescapeJsString(obj.substring(valueStart, valueEnd))
                    }
                }
                idx = obj.indexOf(prefix, idx + prefix.length)
            }
        }
        val singleQuotePatterns = listOf("$key:'", "\"$key\":'")
        for (prefix in singleQuotePatterns) {
            val idx = obj.indexOf(prefix)
            if (idx >= 0) {
                val validBoundary = idx == 0 || (!obj[idx - 1].isLetterOrDigit() && obj[idx - 1] != '_')
                if (validBoundary) {
                    val valueStart = idx + prefix.length
                    val valueEnd = findStringEnd(obj, valueStart, '\'')
                    if (valueEnd >= valueStart) {
                        return unescapeJsString(obj.substring(valueStart, valueEnd))
                    }
                }
            }
        }
        return null
    }

    private fun extractTopLevelIntProperty(obj: String, key: String): Int? {
        val regex = intPropRegexCache.getOrPut(key) { Regex("""(?:^|[,{\s])"?${Regex.escape(key)}"?\s*:\s*(\d+)""") }
        return regex.find(obj)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractTopLevelDoubleProperty(obj: String, key: String): Double? {
        val regex = doublePropRegexCache.getOrPut(key) { Regex("""(?:^|[,{\s])"?${Regex.escape(key)}"?\s*:\s*(\d+(?:\.\d+)?)""") }
        return regex.find(obj)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    private fun extractStringArrayProperty(obj: String, key: String): List<String> {
        val array = extractBalancedArrayAfterToken(obj, "$key:")
            ?: extractBalancedArrayAfterToken(obj, "\"$key\":")
            ?: return emptyList()
        return quotedItemRegex.findAll(array).map { unescapeJsString(it.groupValues[1]) }.toList()
    }

    private fun extractNormalizedGenres(obj: String): List<String> {
        val raw = extractGenresFromObjectArray(obj)
            .ifEmpty { extractStringArrayProperty(obj, "genres") }
        return com.example.domain.model.GenreAffinityCalculator.normalizeGenres(raw)
    }

    private fun extractGenresFromObjectArray(obj: String): List<String> {
        val array = extractBalancedArrayAfterToken(obj, "genres:")
            ?: extractBalancedArrayAfterToken(obj, "\"genres\":")
            ?: return emptyList()
        if (!array.contains('{')) return emptyList()
        return splitTopLevelObjects(array).mapNotNull {
            extractTopLevelStringProperty(stripNestedContainers(it), "name")
        }
    }

    private fun findStringEnd(text: String, start: Int, quoteChar: Char): Int {
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\') {
                escaped = true
            } else if (c == quoteChar) {
                return i
            }
        }
        return -1
    }

    private fun unescapeJsString(raw: String): String {
        if (!raw.contains('\\')) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                val next = raw[i + 1]
                when (next) {
                    '"' -> { sb.append('"'); i += 2 }
                    '\'' -> { sb.append('\''); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    '/' -> { sb.append('/'); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < raw.length) {
                            val hex = raw.substring(i + 2, i + 6)
                            val code = hex.toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 6
                                continue
                            }
                        }
                        sb.append(c)
                        i++
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
