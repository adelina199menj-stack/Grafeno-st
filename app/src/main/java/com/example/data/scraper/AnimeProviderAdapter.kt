package com.example.data.scraper

import com.example.core.network.ScraperException
import com.example.core.network.UrlSecurity
import com.example.domain.model.AnimeDetail
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogPage
import com.example.domain.model.EpisodeSources
import com.example.domain.model.VideoSource
import java.io.IOException

interface AnimeProviderAdapter {
    val providerId: AnimeProviderId

    suspend fun canonicalAnimeUrlForSlug(slug: String): String {
        val path = when (providerId) {
            AnimeProviderId.ANIMEAV1, AnimeProviderId.HENTAILA -> "/media/$slug"
            AnimeProviderId.JKANIME -> "/$slug/"
            AnimeProviderId.TIOANIME, AnimeProviderId.MONOSCHINOS -> "/anime/$slug"
        }
        return "${providerId.baseUrl}$path"
    }

    suspend fun fetchCatalog(
        filter: CatalogFilterQuery,
        bypassCache: Boolean = false,
    ): CatalogPage

    suspend fun fetchAnimeDetail(
        canonicalUrl: String,
        bypassCache: Boolean = false,
    ): AnimeDetail

    suspend fun fetchEpisodeSources(
        canonicalUrl: String,
        bypassCache: Boolean = false,
        options: ProviderEpisodeOptions = ProviderEpisodeOptions(),
    ): EpisodeSources
}

data class ProviderEpisodeOptions(
    val includeMega: Boolean = false,
    val excludeServers: Set<String> = emptySet(),
)

class ProviderUnavailableException(
    val providerId: AnimeProviderId,
    val statusCode: Int,
    cause: Throwable,
) : IOException("${providerId.key} no está disponible (HTTP $statusCode).", cause)

class UnsupportedProviderOperationException(
    val providerId: AnimeProviderId,
    operation: String,
) : IOException("${providerId.key} no implementa la operación $operation.")

class UnknownAnimeProviderException(message: String) : IOException(message)

class AnimeProviderRegistry(adapters: List<AnimeProviderAdapter>) {
    private val adaptersById = adapters.associateBy(AnimeProviderAdapter::providerId)

    init {
        require(adaptersById.size == adapters.size) { "Hay adaptadores duplicados para un proveedor." }
        require(AnimeProviderId.entries.all(adaptersById::containsKey)) {
            "Cada proveedor registrado debe tener exactamente un adaptador."
        }
    }

    fun adapter(providerId: AnimeProviderId): AnimeProviderAdapter =
        adaptersById[providerId] ?: throw UnknownAnimeProviderException(
            "No existe adaptador para ${providerId.key}.",
        )

    fun adapterForUrl(url: String): AnimeProviderAdapter {
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(url)
            ?: throw UnknownAnimeProviderException("La URL del proveedor no es HTTPS pública.")
        val providerId = AnimeProviderId.fromUrl(safeUrl)
            ?: throw UnknownAnimeProviderException("No se reconoce el proveedor de la URL.")
        return adapter(providerId)
    }

    suspend fun fetchCatalog(
        providerId: AnimeProviderId,
        filter: CatalogFilterQuery,
        bypassCache: Boolean = false,
    ): CatalogPage = runProviderOperation(providerId) {
        adapter(providerId).fetchCatalog(providerId.catalogFilterCapabilities.normalize(filter), bypassCache)
    }

    suspend fun fetchAnimeDetail(
        canonicalUrl: String,
        bypassCache: Boolean = false,
    ): AnimeDetail {
        val target = adapterForUrl(canonicalUrl)
        return fetchAnimeDetail(target.providerId, canonicalUrl, bypassCache)
    }

    suspend fun fetchAnimeDetail(
        providerId: AnimeProviderId,
        canonicalUrl: String,
        bypassCache: Boolean = false,
    ): AnimeDetail {
        return runProviderOperation(providerId) {
            adapter(providerId).fetchAnimeDetail(canonicalUrl, bypassCache)
        }
    }

    suspend fun fetchAnimeDetailBySlug(
        providerId: AnimeProviderId,
        slug: String,
        bypassCache: Boolean = false,
    ): AnimeDetail {
        val target = adapter(providerId)
        return fetchAnimeDetail(providerId, target.canonicalAnimeUrlForSlug(slug), bypassCache)
    }

    suspend fun fetchEpisodeSources(
        canonicalUrl: String,
        bypassCache: Boolean = false,
        options: ProviderEpisodeOptions = ProviderEpisodeOptions(),
    ): EpisodeSources {
        val target = adapterForUrl(canonicalUrl)
        return fetchEpisodeSources(target.providerId, canonicalUrl, bypassCache, options)
    }

    suspend fun fetchEpisodeSources(
        providerId: AnimeProviderId,
        canonicalUrl: String,
        bypassCache: Boolean = false,
        options: ProviderEpisodeOptions = ProviderEpisodeOptions(),
    ): EpisodeSources {
        return runProviderOperation(providerId) {
            adapter(providerId).fetchEpisodeSources(canonicalUrl, bypassCache, options)
        }
    }

    private suspend fun <T> runProviderOperation(
        providerId: AnimeProviderId,
        operation: suspend () -> T,
    ): T = try {
        operation()
    } catch (e: ScraperException.Blocked) {
        throw ProviderUnavailableException(providerId, e.statusCode, e)
    }
}

class AnimeAv1ProviderAdapter(
        private val remote: AnimeAv1RemoteDataSource,
        private val baseUrlProvider: suspend () -> String = { AnimeProviderId.ANIMEAV1.baseUrl },
    ) : AnimeProviderAdapter {
        override val providerId = AnimeProviderId.ANIMEAV1

        override suspend fun canonicalAnimeUrlForSlug(slug: String): String {
            val base = UrlSecurity.normalizePublicBaseUrl(baseUrlProvider())
                ?: throw ScraperException.Network("Dominio base inválido para AnimeAV1.")
            return "$base/media/$slug"
        }

        override suspend fun fetchCatalog(filter: CatalogFilterQuery, bypassCache: Boolean): CatalogPage =
            remote.fetchCatalog(baseUrlProvider(), filter, bypassCache)

        override suspend fun fetchAnimeDetail(canonicalUrl: String, bypassCache: Boolean): AnimeDetail {
            val baseUrl = UrlSecurity.normalizePublicBaseUrl(baseUrlProvider())
                ?: throw ScraperException.Network("Dominio base inválido para AnimeAV1.")
            val safeUrl = UrlSecurity.validatePublicHttpsUrl(canonicalUrl)
                ?: throw ScraperException.Network("URL canónica inválida para AnimeAV1.")
            val uri = java.net.URI(safeUrl)
            val baseHost = java.net.URI(baseUrl).host
            if (!uri.host.equals(baseHost, ignoreCase = true) || !uri.path.matches(Regex("""/media/[a-zA-Z0-9_-]+/?"""))) {
                throw UnknownAnimeProviderException("La URL no corresponde a una ficha AnimeAV1.")
            }
            val slug = uri.path.trimEnd('/').substringAfterLast('/')
            val detail = remote.fetchAnimeDetail(baseUrl, slug, bypassCache)
            return detail.copy(
                providerId = providerId,
                canonicalUrl = safeUrl,
                episodes = detail.episodes.map { episode ->
                    episode.copy(canonicalUrl = "$baseUrl/media/$slug/${episode.number}")
                },
            )
        }

        override suspend fun fetchEpisodeSources(
            canonicalUrl: String,
            bypassCache: Boolean,
            options: ProviderEpisodeOptions,
        ): EpisodeSources {
            val baseUrl = UrlSecurity.normalizePublicBaseUrl(baseUrlProvider())
                ?: throw ScraperException.Network("Dominio base inválido para AnimeAV1.")
            val safeUrl = UrlSecurity.validatePublicHttpsUrl(canonicalUrl)
                ?: throw ScraperException.Network("URL canónica de episodio inválida para AnimeAV1.")
            val uri = java.net.URI(safeUrl)
            if (!uri.host.equals(java.net.URI(baseUrl).host, ignoreCase = true)) {
                throw UnknownAnimeProviderException("La URL no corresponde a un episodio AnimeAV1.")
            }
            val segments = uri.path.split('/').filter(String::isNotBlank)
            if (segments.size < 3 || segments[0] != "media") {
                throw UnknownAnimeProviderException("La URL no corresponde a un episodio AnimeAV1.")
            }
            val episode = segments.last().toIntOrNull()
                ?: throw UnknownAnimeProviderException("No se reconoce el número de episodio AnimeAV1.")
            val fetched = remote.fetchEpisodeSources(baseUrl, segments[1], episode, bypassCache)
            return fetched.filtered(options)
        }
}

internal fun EpisodeSources.filtered(options: ProviderEpisodeOptions): EpisodeSources {
    val excluded = options.excludeServers.map(String::trim).filter(String::isNotEmpty)
    fun List<VideoSource>.applyFilters(): List<VideoSource> = filter { source ->
        (options.includeMega || !source.server.contains("mega", ignoreCase = true)) &&
            excluded.none { source.server.contains(it, ignoreCase = true) }
    }
    return copy(
        subEmbeds = subEmbeds.applyFilters(),
        dubEmbeds = dubEmbeds.applyFilters(),
        subDownloads = subDownloads.applyFilters(),
        dubDownloads = dubDownloads.applyFilters(),
    )
}
