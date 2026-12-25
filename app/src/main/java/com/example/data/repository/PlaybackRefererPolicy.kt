package com.example.data.repository

import com.example.domain.model.AnimeProviderId

internal fun playbackRefererBaseFor(providerId: AnimeProviderId, animeAv1BaseUrl: String): String =
    if (providerId == AnimeProviderId.ANIMEAV1) animeAv1BaseUrl else providerId.baseUrl
