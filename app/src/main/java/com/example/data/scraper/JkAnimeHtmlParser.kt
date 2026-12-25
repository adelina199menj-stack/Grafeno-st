package com.example.data.scraper

import com.example.core.network.ScraperException
import com.example.core.network.UrlSecurity
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeDetail
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeSummary
import com.example.domain.model.CatalogPage
import com.example.domain.model.EpisodeItem
import com.example.domain.model.PaginationInfo
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI

internal object JkAnimeHtmlParser {
    private val adultGenreTokens = setOf("hentai", "adult", "nsfw")

    fun parseDirectory(html: String, page: Int): CatalogPage {
        val document = Jsoup.parse(html, "${AnimeProviderId.JKANIME.baseUrl}/")
        val container = document.selectFirst(".page_directorio")
            ?: throw ScraperException.Network("La respuesta de JKAnime no contiene el directorio esperado.")
        val cards = container.select(".card, .anime__item")
        val items = cards.mapNotNull(::parseDirectoryCard)
            .distinctBy(AnimeSummary::canonicalUrl)
        val nextUrl = nextPageUrl(document)
        val linkedPageCount = document.select(".pagination a[href], a.page-link[href]")
            .mapNotNull { it.text().trim().toIntOrNull() }
            .maxOrNull()
        val currentPage = page.coerceAtLeast(1)
        val totalPages = maxOf(
            currentPage,
            linkedPageCount ?: currentPage,
            if (nextUrl != null) currentPage + 1 else currentPage,
        )
        return CatalogPage(
            items = items,
            pagination = PaginationInfo(
                currentPage = currentPage,
                recordsPerPage = 20,
                totalPages = totalPages,
                totalRecords = items.size,
            ),
        )
    }

    fun nextPageUrl(html: String): String? =
        nextPageUrl(Jsoup.parse(html, "${AnimeProviderId.JKANIME.baseUrl}/"))

    fun emptyCatalog(page: Int): CatalogPage = CatalogPage(
        items = emptyList(),
        pagination = PaginationInfo(
            currentPage = page.coerceAtLeast(1),
            recordsPerPage = 20,
            totalPages = page.coerceAtLeast(1),
            totalRecords = 0,
        ),
    )

    fun parseSearch(json: String): CatalogPage {
        val response = try {
            JSONObject(json)
        } catch (error: org.json.JSONException) {
            throw ScraperException.Network("La respuesta de búsqueda de JKAnime no es JSON válido.", error)
        }
        val animeArray = response.optJSONArray("animes")
            ?: throw ScraperException.Network("La respuesta de búsqueda de JKAnime no contiene animes.")
        val types = response.optJSONObject("anime_types")
        val results = (0 until animeArray.length()).mapNotNull { index ->
            val anime = animeArray.optJSONObject(index) ?: return@mapNotNull null
            val slug = jsonText(anime, "slug")?.trim()?.trim('/')
                ?.takeIf { it.matches(Regex("""[A-Za-z0-9][A-Za-z0-9-]*""")) }
                ?: return@mapNotNull null
            val title = jsonText(anime, "title")?.trim()?.takeIf(String::isNotEmpty)
                ?: return@mapNotNull null
            val typeKey = jsonText(anime, "type")
            val type = typeKey?.let { types?.optString(it)?.takeIf(String::isNotBlank) } ?: typeKey
            val genres = jsonStringList(anime.opt("genres") ?: anime.opt("genre"))
            if (isAdultContent(type, genres)) return@mapNotNull null
            val poster = listOf("image", "thumbnail")
                .firstNotNullOfOrNull { key -> jsonText(anime, key)?.let(::publicImageUrl) }
                .orEmpty()
            val category = categoryFor(type)
            val canonicalUrl = canonicalAnimeUrlForSlug(slug)
            AnimeSummary(
                id = jsonText(anime, "id") ?: slug,
                slug = slug,
                title = title,
                synopsis = jsonText(anime, "synopsis").orEmpty(),
                categoryId = category.categoryId,
                categoryName = categoryName(category, type),
                malId = null,
                posterUrl = poster,
                status = normalizeStatus(jsonText(anime, "status")),
                genres = genres,
                providerId = AnimeProviderId.JKANIME,
                canonicalUrl = canonicalUrl,
            )
        }.distinctBy(AnimeSummary::canonicalUrl)
        return CatalogPage(
            items = results,
            pagination = PaginationInfo(
                currentPage = 1,
                recordsPerPage = results.size.coerceAtLeast(1),
                totalPages = 1,
                totalRecords = results.size,
            ),
        )
    }

    fun parseDetail(
        html: String,
        canonicalUrl: String,
        episodePath: Regex,
    ): AnimeDetail {
        val safeUrl = ProviderHtmlSupport.canonicalAnimeUrl(AnimeProviderId.JKANIME, canonicalUrl)
            ?: throw ScraperException.Network("URL canónica inválida para JKAnime.")
        val slug = URI(safeUrl).path.trim('/').substringAfterLast('/')
        val document = Jsoup.parse(html, safeUrl)
        val info = extractInfo(document)
        val title = document.selectFirst("h1")?.text()?.trim()?.takeIf(String::isNotEmpty)
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                ?.takeIf(String::isNotEmpty)
            ?: throw ScraperException.Network("La ficha de JKAnime no contiene un título.")
        val synopsis = document.selectFirst(".synopsis, .description, .anime-description")
            ?.text()?.trim()?.takeIf(String::isNotEmpty)
            ?: document.selectFirst("meta[name=description]")?.attr("content")?.trim().orEmpty()
        val poster = document.selectFirst("meta[property=og:image]")?.attr("content")
            ?.let(::publicImageUrl)
            ?: document.selectFirst(".custom_thumb2 img, .img-fluid, img[alt]")
                ?.let(::imageFrom)
                .orEmpty()
        val category = categoryFor(info.type)
        val genres = info.genres
        val declaredEpisodeCount = info.episodeCount?.let(::firstNumber)?.coerceIn(0, 10_000)
        val extractedEpisodes = document.select("a[href]").mapNotNull { anchor ->
            val rawUrl = anchor.attr("href")
            if (!episodePath.containsMatchIn(rawUrl)) return@mapNotNull null
            val safeEpisodeUrl = ProviderHtmlSupport.canonicalEpisodeUrl(AnimeProviderId.JKANIME, rawUrl)
                ?: return@mapNotNull null
            val path = URI(safeEpisodeUrl).path.trimEnd('/')
            val segments = path.split('/').filter(String::isNotBlank)
            if (segments.size != 2 || segments[0] != slug) return@mapNotNull null
            val number = segments[1].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            number to safeEpisodeUrl
        }.distinctBy(Pair<Int, String>::first).toMap()
        val episodeCount = maxOf(declaredEpisodeCount ?: 0, extractedEpisodes.keys.maxOrNull() ?: 0)
        val episodes = if (declaredEpisodeCount != null && declaredEpisodeCount > 0) {
            (1..episodeCount).map { number ->
                EpisodeItem(
                    id = number,
                    number = number,
                    canonicalUrl = extractedEpisodes[number] ?: canonicalEpisodeUrlForSlug(slug, number),
                )
            }
        } else {
            extractedEpisodes.toSortedMap().map { (number, url) ->
                EpisodeItem(id = number, number = number, canonicalUrl = url)
            }
        }
        val explicitId = document.selectFirst("[data-anime]")?.attr("data-anime")
            ?: document.selectFirst("[data-id]")?.attr("data-id")
        return AnimeDetail(
            slug = slug,
            id = explicitId?.takeIf(String::isNotBlank) ?: slug,
            title = title,
            synopsis = synopsis,
            score = null,
            votes = null,
            malId = null,
            episodesCount = episodeCount,
            categoryId = category.categoryId,
            categoryName = category.label,
            posterUrl = poster,
            status = info.status,
            genres = genres,
            episodes = episodes,
            providerId = AnimeProviderId.JKANIME,
            canonicalUrl = safeUrl,
        )
    }

    fun genrePath(genre: AnimeGenreFilter): String? = when (genre) {
        AnimeGenreFilter.ALL -> null
        AnimeGenreFilter.ACTION -> "accion"
        AnimeGenreFilter.ADVENTURE -> "aventura"
        AnimeGenreFilter.SCIFI -> "sci-fi"
        AnimeGenreFilter.COMEDY -> "comedia"
        AnimeGenreFilter.SPORTS -> "deportes"
        AnimeGenreFilter.DRAMA -> "drama"
        AnimeGenreFilter.ECCHI -> "ecchi"
        AnimeGenreFilter.SCHOOL -> "colegial"
        AnimeGenreFilter.FANTASY -> "fantasia"
        AnimeGenreFilter.HAREM -> "harem"
        AnimeGenreFilter.HISTORICAL -> "historico"
        AnimeGenreFilter.ISEKAI -> "isekai"
        AnimeGenreFilter.JOSEI -> "josei"
        AnimeGenreFilter.MAGIC -> "magia"
        AnimeGenreFilter.MECHA -> "mecha"
        AnimeGenreFilter.MILITARY -> "militar"
        AnimeGenreFilter.MYSTERY -> "misterio"
        AnimeGenreFilter.MUSIC -> "musica"
        AnimeGenreFilter.PSYCHOLOGICAL -> "psicologico"
        AnimeGenreFilter.ROMANCE -> "romance"
        AnimeGenreFilter.SEINEN -> "seinen"
        AnimeGenreFilter.SHOJO -> "shoujo"
        AnimeGenreFilter.SHONEN -> "shounen"
        AnimeGenreFilter.SLICE_OF_LIFE -> "cosas-de-la-vida"
        AnimeGenreFilter.SUPERNATURAL -> "sobrenatural"
        AnimeGenreFilter.THRILLER -> "thriller"
        AnimeGenreFilter.HORROR -> "terror"
    }

    private fun parseDirectoryCard(card: Element): AnimeSummary? {
        val titleAnchor = card.selectFirst(
            ".card-title a[href], .anime__item__text h5 a[href], .anime__item__text h3 a[href], h5 a[href], h3 a[href]",
        ) ?: card.selectFirst("a[href]") ?: return null
        val canonicalUrl = ProviderHtmlSupport.canonicalAnimeUrl(
            AnimeProviderId.JKANIME,
            titleAnchor.attr("href"),
        ) ?: return null
        val slug = URI(canonicalUrl).path.trim('/').substringAfterLast('/')
            .takeIf { it.matches(Regex("""[A-Za-z0-9][A-Za-z0-9-]*""")) }
            ?: return null
        val title = titleAnchor.attr("title").trim().ifBlank { titleAnchor.text().trim() }
            .ifBlank { card.selectFirst(".card-title")?.text()?.trim().orEmpty() }
            .takeIf(String::isNotEmpty)
            ?: return null
        val type = card.selectFirst("p.card-txt, .card-txt, li.anime, .anime__item__text .anime")
            ?.text()?.trim()
        val genres = card.select(
            ".genre, .genres a, [data-genre], a[href*=/genero/], a[href*=/genre/]",
        )
            .mapNotNull { it.attr("data-genre").ifBlank { it.text() }.trim().takeIf(String::isNotEmpty) }
        if (isAdultContent(type, genres)) return null
        val category = categoryFor(type)
        val image = card.selectFirst(
            ".img-fluid, .custom_thumb2 img, .custom_thumb2, .anime__item__pic, img",
        )?.let(::imageFrom).orEmpty()
        val synopsis = card.selectFirst(".synopsis, .card-text.synopsis")
            ?.text()?.trim().orEmpty()
        val year = card.selectFirst(".year, [data-year], time[datetime]")?.let { element ->
            (element.attr("data-year") + " " + element.attr("datetime") + " " + element.text())
                .let { Regex("""\b(19\d{2}|20\d{2})\b""").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
        }
        return AnimeSummary(
            id = card.attr("data-id").ifBlank { slug },
            slug = slug,
            title = title,
            synopsis = synopsis,
            categoryId = category.categoryId,
            categoryName = categoryName(category, type),
            malId = null,
            posterUrl = image,
            status = card.selectFirst(".card-status, .status")?.text()?.trim()?.takeIf(String::isNotEmpty),
            genres = genres,
            year = year,
            providerId = AnimeProviderId.JKANIME,
            canonicalUrl = canonicalUrl,
        )
    }

    private fun nextPageUrl(document: org.jsoup.nodes.Document): String? {
        val next = document.selectFirst(".text.nav-next[href], a[rel~=next][href], a.next[href]")
            ?: return null
        return ProviderHtmlSupport.providerUrl(
            AnimeProviderId.JKANIME,
            next.attr("href"),
        ) ?: throw ScraperException.Network("El enlace de paginación de JKAnime salió del dominio del proveedor.")
    }

    private data class AnimeInfo(
        val type: String? = null,
        val status: String? = null,
        val genres: List<String> = emptyList(),
        val episodeCount: String? = null,
    )

    private fun extractInfo(document: org.jsoup.nodes.Document): AnimeInfo {
        var type: String? = null
        var status: String? = null
        var episodeCount: String? = null
        val genres = mutableListOf<String>()
        document.select(".aninfo ul li").forEach { item ->
            val labelElement = item.selectFirst("span") ?: return@forEach
            val label = labelElement.text().trim().trimEnd(':').normalizeLabel()
            val value = item.text().removePrefix(labelElement.text()).trim().trim(':', ' ')
            when (label) {
                "tipo" -> type = value.ifBlank { null }
                "estado" -> status = value.ifBlank { null }
                "episodios" -> episodeCount = value.ifBlank { null }
                "genero" -> genres += item.select("a").map(Element::text).map(String::trim)
            }
        }
        return AnimeInfo(type, status, genres.filter(String::isNotEmpty).distinct(), episodeCount)
    }

    private fun categoryFor(type: String?): AnimeCategory {
        val normalized = type?.trim()?.lowercase().orEmpty()
        return when {
            normalized.contains("pel") || normalized.contains("movie") -> AnimeCategory.MOVIE
            normalized.contains("ova") -> AnimeCategory.OVA
            normalized.contains("ona") -> AnimeCategory.ONA
            normalized.contains("especial") || normalized.contains("special") -> AnimeCategory.SPECIAL
            normalized.contains("anime") || normalized.contains("serie") || normalized == "tv" ->
                AnimeCategory.TV_ANIME
            else -> AnimeCategory.ALL
        }
    }

    private fun categoryName(category: AnimeCategory, rawType: String?): String =
        if (category == AnimeCategory.ALL) rawType?.trim().orEmpty() else category.label

    private fun isAdultContent(type: String?, genres: List<String>): Boolean =
        listOfNotNull(type).plus(genres).any { value ->
            value.lowercase().split(Regex("""[^a-z0-9]+""")).any(adultGenreTokens::contains)
        }

    private fun normalizeStatus(raw: String?): String? = when (raw?.trim()?.lowercase()) {
        "finished", "finalizado", "finalizados", "concluido", "concluido." -> "Concluido"
        "ongoing", "emision", "en emision" -> "En emisión"
        else -> raw?.trim()?.takeIf(String::isNotEmpty)
    }

    private fun jsonText(json: JSONObject, key: String): String? =
        json.opt(key)?.toString()?.takeIf { it != "null" && it.isNotBlank() }

    private fun jsonStringList(value: Any?): List<String> = when (value) {
        is JSONArray -> (0 until value.length()).mapNotNull { index ->
            value.opt(index)?.toString()?.takeIf(String::isNotBlank)
        }
        is String -> value.split(',', '|').map(String::trim).filter(String::isNotEmpty)
        else -> emptyList()
    }

    private fun imageFrom(element: Element): String? {
        val source = listOf("data-src", "data-lazy-src", "src", "data-setbg")
            .firstNotNullOfOrNull { key -> element.attr(key).takeIf(String::isNotBlank) }
            ?: Regex("""url\((['"]?)(.*?)\1\)""")
                .find(element.attr("style"))
                ?.groupValues
                ?.getOrNull(2)
        return source?.let(::publicImageUrl)
    }

    private fun publicImageUrl(raw: String): String? =
        UrlSecurity.resolvePublicHttpsUrl(raw, AnimeProviderId.JKANIME.baseUrl)

    private fun canonicalAnimeUrlForSlug(slug: String): String =
        "${AnimeProviderId.JKANIME.baseUrl}/$slug"

    private fun canonicalEpisodeUrlForSlug(slug: String, number: Int): String =
        "${AnimeProviderId.JKANIME.baseUrl}/$slug/$number"

    private fun firstNumber(value: String): Int? =
        Regex("""\d+""").find(value)?.value?.toIntOrNull()

    private fun String.normalizeLabel(): String =
        lowercase().replace('í', 'i').replace('ó', 'o').replace('é', 'e')
}
