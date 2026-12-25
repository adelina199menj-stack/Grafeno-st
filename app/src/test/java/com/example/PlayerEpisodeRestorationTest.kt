package com.example

import com.example.domain.model.AnimeProviderId
import com.example.domain.model.EpisodeItem
import com.example.ui.screens.player.resolveCanonicalEpisodeUrl
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerEpisodeRestorationTest {
    @Test
    fun `restored non-initial episode waits for canonical provider episode list`() = runTest {
        val delayedEpisodes = CompletableDeferred<List<EpisodeItem>>()
        val loadingStarted = CompletableDeferred<Unit>()
        val restoredUrl = "https://jkanime.net/blue-season/4/"
        val result = async {
            resolveCanonicalEpisodeUrl(
                providerId = AnimeProviderId.JKANIME,
                episodeNumber = 4,
                requestedInitialEpisode = 1,
                initialCanonicalEpisodeUrl = "https://jkanime.net/blue-season/1/",
                loadedEpisodes = emptyList(),
            ) {
                loadingStarted.complete(Unit)
                delayedEpisodes.await()
            }
        }

        loadingStarted.await()
        assertFalse(result.isCompleted)
        delayedEpisodes.complete(listOf(EpisodeItem(id = 4, number = 4, canonicalUrl = restoredUrl)))

        assertEquals(restoredUrl, result.await())
    }

    @Test
    fun `AnimeAV1 restoration retains its legacy generated episode path`() = runTest {
        var episodeFetchCalled = false
        val result = resolveCanonicalEpisodeUrl(
            providerId = AnimeProviderId.ANIMEAV1,
            episodeNumber = 4,
            requestedInitialEpisode = 1,
            initialCanonicalEpisodeUrl = null,
            loadedEpisodes = emptyList(),
        ) {
            episodeFetchCalled = true
            emptyList()
        }

        assertNull(result)
        assertFalse(episodeFetchCalled)
    }
}
