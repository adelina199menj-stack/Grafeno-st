package com.example.ui.navigation

import android.net.Uri
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeProviderId
import com.example.core.network.UrlSecurity
import com.example.ui.screens.economy.EconomyTab
import kotlinx.serialization.Serializable

/**
 * Closed contract for every navigation destination in Grafeno.
 * Concrete routes remain `@Serializable` for Navigation Compose type-safe backstack
 * serialization and process-death restoration.
 */
sealed interface AppRoute

@Serializable
data object HomeRoute : AppRoute

@Serializable
data object SearchRoute : AppRoute

@Serializable
data object CollectionRoute : AppRoute

@Serializable
data object StatsRoute : AppRoute

@Serializable
data object SettingsRoute : AppRoute

@Serializable
data object AppearanceStudioRoute : AppRoute

@Serializable
data object ProfileRoute : AppRoute

@Serializable
data object AdminConsoleRoute : AppRoute

@Serializable
data object AdminNotificationsRoute : AppRoute

@Serializable
data class EconomyHubRoute(
    val initialTab: EconomyTab = EconomyTab.OVERVIEW,
) : AppRoute

@Serializable
data class PublicProfileRoute(
    val userId: String,
) : AppRoute {
    fun validatedOrNull(): PublicProfileRoute? {
        val clean = userId.trim()
        if (clean.isEmpty() || clean.length > MAX_ID_LENGTH || clean == "guest") return null
        if (!SAFE_ID_REGEX.matches(clean)) return null
        return copy(userId = clean)
    }

    companion object {
        private const val MAX_ID_LENGTH = 128
        private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9._-]+$")
    }
}

@Serializable
data class AnimeDetailRoute(
    val slug: String,
    val providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    val canonicalUrl: String? = null,
) : AppRoute {
    fun validatedOrNull(): AnimeDetailRoute? {
        val clean = PlayerRoute.sanitizeSlug(slug) ?: return null
        val safeUrl = canonicalUrl?.let(UrlSecurity::validatePublicHttpsUrl)
        if (canonicalUrl != null && safeUrl == null) return null
        if (safeUrl != null && providerId != AnimeProviderId.ANIMEAV1 &&
            AnimeProviderId.fromUrl(safeUrl) != providerId
        ) return null
        return copy(slug = clean, canonicalUrl = safeUrl)
    }
}

/**
 * Player destination route.
 * [previewTitle] and [previewPosterUrl] are strictly optional UI previews shown while
 * authoritative anime metadata is loaded using [slug] and [episodeNumber].
 */
@Serializable
data class PlayerRoute(
    val slug: String,
    val episodeNumber: Int,
    val category: AnimeCategory = AnimeCategory.TV_ANIME,
    val previewTitle: String? = null,
    val previewPosterUrl: String? = null,
    val providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    val canonicalAnimeUrl: String? = null,
    val canonicalEpisodeUrl: String? = null,
) : AppRoute {
    fun validatedOrNull(): PlayerRoute? {
        val cleanSlug = sanitizeSlug(slug) ?: return null
        if (episodeNumber < 1 || episodeNumber > MAX_EPISODE_NUMBER) return null
        val safeAnimeUrl = canonicalAnimeUrl?.let(UrlSecurity::validatePublicHttpsUrl)
        val safeEpisodeUrl = canonicalEpisodeUrl?.let(UrlSecurity::validatePublicHttpsUrl)
        if ((canonicalAnimeUrl != null && safeAnimeUrl == null) ||
            (canonicalEpisodeUrl != null && safeEpisodeUrl == null)
        ) return null
        if (providerId != AnimeProviderId.ANIMEAV1 &&
            listOfNotNull(safeAnimeUrl, safeEpisodeUrl).any { AnimeProviderId.fromUrl(it) != providerId }
        ) return null
        val safeCategory = category.takeUnless { it == AnimeCategory.ALL } ?: AnimeCategory.TV_ANIME
        return PlayerRoute(
            slug = cleanSlug,
            episodeNumber = episodeNumber,
            category = safeCategory,
            previewTitle = sanitizePreviewTitle(previewTitle),
            previewPosterUrl = sanitizePreviewUrl(previewPosterUrl),
            providerId = providerId,
            canonicalAnimeUrl = safeAnimeUrl,
            canonicalEpisodeUrl = safeEpisodeUrl,
        )
    }

    companion object {
        const val MAX_SLUG_LENGTH = 160
        const val MAX_EPISODE_NUMBER = 10_000
        private const val MAX_TITLE_LENGTH = 200
        private const val MAX_URL_LENGTH = 1024
        private val SLUG_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")

        fun sanitizeSlug(raw: String?): String? {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty() || clean.length > MAX_SLUG_LENGTH) return null
            if (clean.contains("..") || clean.contains('/') || clean.contains('\\')) return null
            return if (SLUG_REGEX.matches(clean)) clean else null
        }

        fun sanitizePreviewTitle(raw: String?): String? {
            val clean = raw?.trim()?.take(MAX_TITLE_LENGTH).orEmpty()
            return clean.ifEmpty { null }
        }

        fun sanitizePreviewUrl(raw: String?): String? {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty() || clean.length > MAX_URL_LENGTH) return null
            val parsed = runCatching { Uri.parse(clean) }.getOrNull() ?: return null
            val scheme = parsed.scheme?.lowercase()
            if (scheme != "https" && scheme != "http") return null
            if (parsed.host.isNullOrBlank()) return null
            return clean
        }

        fun humanizedSlugTitle(slug: String): String =
            slug.split('-', '_', '.')
                .filter { it.isNotBlank() }
                .joinToString(" ") { part ->
                    part.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
                }
                .ifBlank { "Episodio" }
    }
}
