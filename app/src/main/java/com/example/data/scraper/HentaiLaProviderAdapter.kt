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
import org.json.JSONArray
import org.json.JSONObject

class HentaiLaProviderAdapter(
    private val httpClient: AnimeAv1HttpClient,
) : AnimeProviderAdapter {
    override val providerId = AnimeProviderId.HENTAILA

    override suspend fun fetchCatalog(filter: CatalogFilterQuery, bypassCache: Boolean): CatalogPage {
        if (filter.query.isBlank()) {
            throw UnsupportedProviderOperationException(providerId, "catalog")
        }
        return fetchSearch(filter, bypassCache)
    }

    private suspend fun fetchSearch(filter: CatalogFilterQuery, bypassCache: Boolean): CatalogPage {
        val url = ProviderHtmlSupport.pageUrl(
            providerId,
            "/catalogo/__data.json?search=${ProviderHtmlSupport.encoded(filter.query.trim())}",
        )
        val body = ProviderHtmlSupport.fetchPage(httpClient, providerId, url, bypassCache = bypassCache)
        val records = HentaiSvelteDataParser.records(body, "results")
        val results = records.mapNotNull { item ->
            val title = item.string("title")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val slug = item.string("slug")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val canonical = ProviderHtmlSupport.canonicalAnimeUrl(
                providerId,
                "/media/${ProviderHtmlSupport.encodedPathSegment(slug)}",
            ) ?: return@mapNotNull null
            val id = item.string("id") ?: item.number("id")?.toString()
            AnimeSummary(
                id = id ?: slug.hashCode().toString(),
                slug = slug,
                title = title,
                synopsis = item.string("synopsis").orEmpty(),
                categoryId = AnimeCategory.TV_ANIME.categoryId,
                categoryName = AnimeCategory.TV_ANIME.label,
                malId = item.number("malId")?.toInt(),
                posterUrl = item.string("poster")?.let { ProviderHtmlSupport.providerUrl(providerId, it) }
                    ?: id?.let { "https://cdn.hentaila.com/covers/${ProviderHtmlSupport.encodedPathSegment(it)}.jpg" }
                    .orEmpty(),
                score = item.number("score"),
                status = item.string("status"),
                providerId = providerId,
                canonicalUrl = canonical,
            )
        }.distinctBy(AnimeSummary::canonicalUrl)
        return CatalogPage(
            results,
            PaginationInfo(1, 20, 1, results.size),
        )
    }

    override suspend fun fetchAnimeDetail(canonicalUrl: String, bypassCache: Boolean): AnimeDetail {
        val safeUrl = ProviderHtmlSupport.canonicalAnimeUrl(providerId, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica inválida para HentaiLA.")
        val slug = safeUrl.substringAfterLast('/')
        val jsonUrl = "$safeUrl/__data.json"
        val body = ProviderHtmlSupport.fetchPage(httpClient, providerId, jsonUrl, bypassCache = bypassCache)
        val media = HentaiSvelteDataParser.firstObject(body) { it.containsKey("title") && it.containsKey("slug") }
            ?: throw ScraperException.NotFound("La respuesta de ficha de HentaiLA no contiene datos de media.")
        val resolvedSlug = media.string("slug") ?: slug
        val episodeValues = media.list("episodes").orEmpty()
        val episodes = episodeValues.mapNotNull { item ->
            val episode = item.asMap() ?: return@mapNotNull null
            val number = episode.number("number")?.toInt()
                ?: episode.number("episode")?.toInt()
                ?: return@mapNotNull null
            val rawUrl = episode.string("url")
            val episodeUrl = rawUrl?.let { ProviderHtmlSupport.providerUrl(providerId, it) }
                ?: "${providerId.baseUrl}/ver/${ProviderHtmlSupport.encodedPathSegment(resolvedSlug)}-$number"
            EpisodeItem(
                id = episode.number("id")?.toInt() ?: number,
                number = number,
                canonicalUrl = ProviderHtmlSupport.canonicalEpisodeUrl(providerId, episodeUrl),
            )
        }.distinctBy(EpisodeItem::number).sortedBy(EpisodeItem::number)
        val id = media.string("id") ?: media.number("id")?.toString()
        val category = media.string("category")
        return AnimeDetail(
            slug = resolvedSlug,
            id = id ?: resolvedSlug.hashCode().toString(),
            title = media.string("title") ?: resolvedSlug,
            synopsis = media.string("synopsis") ?: media.string("description").orEmpty(),
            score = media.number("score"),
            votes = media.number("votes")?.toInt(),
            malId = media.number("malId")?.toInt(),
            episodesCount = media.number("episodesCount")?.toInt() ?: episodes.size,
            categoryId = AnimeCategory.fromRawLabelOrSlug(category)?.categoryId ?: AnimeCategory.TV_ANIME.categoryId,
            categoryName = AnimeCategory.fromRawLabelOrSlug(category)?.label ?: AnimeCategory.TV_ANIME.label,
            posterUrl = media.string("poster")?.let { UrlSecurity.resolvePublicHttpsUrl(it, providerId.baseUrl) }
                ?: id?.let { "https://cdn.hentaila.com/covers/${ProviderHtmlSupport.encodedPathSegment(it)}.jpg" }
                .orEmpty(),
            status = media.string("status"),
            genres = media.list("genres").orEmpty().mapNotNull { it.asString() }.distinct(),
            episodes = episodes,
            providerId = providerId,
            canonicalUrl = safeUrl,
        )
    }

    override suspend fun fetchEpisodeSources(
        canonicalUrl: String,
        bypassCache: Boolean,
        options: ProviderEpisodeOptions,
    ): EpisodeSources {
        val safeUrl = ProviderHtmlSupport.canonicalEpisodeUrl(providerId, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica de episodio inválida para HentaiLA.")
        val body = ProviderHtmlSupport.fetchPage(
            httpClient,
            providerId,
            "$safeUrl/__data.json",
            bypassCache = bypassCache,
        )
        val episode = HentaiSvelteDataParser.firstObject(body) {
            it.containsKey("embeds") || it.containsKey("downloads")
        } ?: throw ScraperException.Network("La respuesta de episodio de HentaiLA no contiene embeds ni descargas.")
        val embeds = episode["embeds"].asMap().orEmpty()
        val downloads = episode["downloads"].asMap().orEmpty()
        return EpisodeSources(
            subEmbeds = links(embeds["SUB"], AudioTrackType.SUB, false),
            dubEmbeds = links(embeds["DUB"], AudioTrackType.DUB, false),
            subDownloads = links(downloads["SUB"], AudioTrackType.SUB, true),
            dubDownloads = links(downloads["DUB"], AudioTrackType.DUB, true),
        )
    }

    private fun links(value: Any?, audio: AudioTrackType, isDownload: Boolean): List<VideoSource> =
        value.asList().orEmpty().mapNotNull { raw ->
            val item = raw.asMap() ?: return@mapNotNull null
            val url = item.string("url")?.let { UrlSecurity.resolvePublicHttpsUrl(it, providerId.baseUrl) }
                ?: return@mapNotNull null
            VideoSource(
                server = item.string("server") ?: "HentaiLA",
                url = url,
                audioType = audio,
                isDownload = isDownload,
            )
        }.distinctBy(VideoSource::url)

}

internal object HentaiSvelteDataParser {
    fun records(payload: String, fieldName: String): List<Map<String, Any?>> {
        val dataArrays = dataArrays(payload)
        for (values in dataArrays) {
            val schema = values.optJSONObject(0) ?: continue
            if (!schema.has(fieldName)) continue
            val fieldIndex = schema.optInt(fieldName, -1)
            if (fieldIndex !in 0 until values.length()) {
                throw ScraperException.Network("La respuesta SvelteKit de HentaiLA tiene un índice $fieldName inválido.")
            }
            val refs = values.optJSONArray(fieldIndex)
                ?: throw ScraperException.Network("La respuesta SvelteKit de HentaiLA no contiene la lista $fieldName.")
            return (0 until refs.length()).mapNotNull { ref ->
                resolveIndex(values, refs.optInt(ref, -1), mutableSetOf(), 0).asMap()
            }
        }
        throw ScraperException.Network("La respuesta SvelteKit de HentaiLA no contiene el campo $fieldName.")
    }

    fun firstObject(payload: String, predicate: (Map<String, Any?>) -> Boolean): Map<String, Any?>? {
        dataArrays(payload).forEach { values ->
            for (index in 0 until values.length()) {
                val resolved = resolveIndex(values, index, mutableSetOf(), 0).asMap() ?: continue
                if (predicate(resolved)) return resolved
                resolved.values.forEach { nested ->
                    val map = nested.asMap()
                    if (map != null && predicate(map)) return map
                    nested.asList()?.firstNotNullOfOrNull { it.asMap()?.takeIf(predicate) }?.let { return it }
                }
            }
        }
        return null
    }

    private fun dataArrays(payload: String): List<JSONArray> {
        val root = runCatching { JSONObject(payload) }.getOrNull()
            ?: throw ScraperException.Network("La respuesta de HentaiLA no es JSON válido.")
        val nodes = root.optJSONArray("nodes")
            ?: throw ScraperException.Network("La respuesta de HentaiLA no contiene nodos SvelteKit.")
        return (0 until nodes.length()).mapNotNull { index ->
            nodes.optJSONObject(index)?.optJSONArray("data")
        }
    }

    private fun resolveIndex(
        values: JSONArray,
        index: Int,
        visited: MutableSet<Int>,
        depth: Int,
    ): Any? {
        if (index !in 0 until values.length() || depth > 16 || !visited.add(index)) return null
        return when (val value = values.opt(index)) {
            is JSONObject -> buildMap<String, Any?> {
                value.keys().forEach { key ->
                    val reference = value.optInt(key, -1)
                    put(key, if (reference in 0 until values.length()) {
                        resolveIndex(values, reference, visited.toMutableSet(), depth + 1)
                    } else {
                        value.opt(key)
                    })
                }
            }
            is JSONArray -> (0 until value.length()).mapNotNull { offset ->
                val reference = value.optInt(offset, -1)
                if (reference in 0 until values.length()) {
                    resolveIndex(values, reference, visited.toMutableSet(), depth + 1)
                } else {
                    value.opt(offset)
                }
            }
            JSONObject.NULL -> null
            else -> value
        }
    }
}

private fun Any?.asMap(): Map<String, Any?>? = this as? Map<String, Any?>
private fun Any?.asList(): List<Any?>? = this as? List<Any?>
private fun Any?.asString(): String? = this as? String
private fun Map<String, Any?>.list(key: String): List<Any?>? = this[key].asList()
private fun Map<String, Any?>.string(key: String): String? =
    this[key] as? String ?: (this[key] as? Number)?.toString()
private fun Map<String, Any?>.number(key: String): Double? =
    (this[key] as? Number)?.toDouble() ?: (this[key] as? String)?.toDoubleOrNull()
