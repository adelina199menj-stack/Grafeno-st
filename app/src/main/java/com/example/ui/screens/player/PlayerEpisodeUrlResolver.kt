package com.example.ui.screens.player

import com.example.domain.model.AnimeProviderId
import com.example.domain.model.EpisodeItem

internal suspend fun resolveCanonicalEpisodeUrl(
    providerId: AnimeProviderId,
    episodeNumber: Int,
    requestedInitialEpisode: Int,
    initialCanonicalEpisodeUrl: String?,
    loadedEpisodes: List<EpisodeItem>,
    loadEpisodes: suspend () -> List<EpisodeItem>,
): String? {
    loadedEpisodes.firstOrNull { it.number == episodeNumber }?.canonicalUrl
        ?.takeIf(String::isNotBlank)?.let { return it }
    initialCanonicalEpisodeUrl
        ?.takeIf { episodeNumber == requestedInitialEpisode && it.isNotBlank() }
        ?.let { return it }
    if (providerId == AnimeProviderId.ANIMEAV1) return null
    return loadEpisodes().firstOrNull { it.number == episodeNumber }?.canonicalUrl
        ?.takeIf(String::isNotBlank)
}
