package com.example.data.player

import com.example.core.concurrency.AppDispatchers
import com.example.data.local.KoriDao
import com.example.data.local.ServerHealthEntity
import com.example.data.scraper.AnimeAv1RemoteDataSource
import com.example.data.scraper.AnimeProviderRegistry
import com.example.data.scraper.ProviderEpisodeOptions
import com.example.data.scraper.filtered
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AudioTrackType
import com.example.domain.model.EpisodeSources
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

data class EpisodeCacheKey(
    val slug: String,
    val episodeNumber: Int,
    val providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    val canonicalEpisodeUrl: String? = null,
)

data class PreparedAudioKey(
    val slug: String,
    val episodeNumber: Int,
    val audio: AudioTrackType,
    val providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    val canonicalEpisodeUrl: String? = null,
)

class ServerPrewarmEngine(
    private val remote: AnimeAv1RemoteDataSource,
    private val dao: KoriDao,
    private val providerRegistry: AnimeProviderRegistry? = null,
    private val sourceResolver: suspend (String, VideoSource, Float) -> PreparedServerEntry = { baseUrl, source, score ->
        remote.resolveAndProbeSource(baseUrl, source, score)
    },
) {
    private val cacheTtlMs = 25L * 60L * 1000L
    private val cooldownDurationMs = 2L * 60L * 1000L
    private val probeTimeoutMs = 4_000L
    private val maxMemoryEntries = 64

    private data class CachedSources(
        val sources: EpisodeSources,
        val cachedAt: Long,
    )

    private data class CachedPreparedList(
        val entries: List<PreparedServerEntry>,
        val cachedAt: Long,
    )

    private class ActivePrewarm(
        val latestSnapshot: AtomicReference<List<PreparedServerEntry>>,
        val updates: MutableSharedFlow<List<PreparedServerEntry>>,
        val deferred: Deferred<List<PreparedServerEntry>>,
    )

    private val sourcesCache = ConcurrentHashMap<EpisodeCacheKey, CachedSources>()
    private val preparedCache = ConcurrentHashMap<PreparedAudioKey, CachedPreparedList>()
    private val inFlightSources = ConcurrentHashMap<EpisodeCacheKey, Deferred<EpisodeSources>>()
    private val inFlightPrepared = ConcurrentHashMap<PreparedAudioKey, ActivePrewarm>()
    private val cacheMutex = Mutex()
    private val preparedMutex = Mutex()
    private val healthMutex = Mutex()
    private val fetchScope = CoroutineScope(SupervisorJob() + AppDispatchers.io)

    fun getCachedEpisodeSources(
        slug: String,
        episodeNumber: Int,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ): EpisodeSources? {
        val key = EpisodeCacheKey(slug, episodeNumber, providerId, canonicalEpisodeUrl)
        val cached = sourcesCache[key] ?: return null
        if (System.currentTimeMillis() - cached.cachedAt > cacheTtlMs) {
            sourcesCache.remove(key, cached)
            return null
        }
        return cached.sources
    }

    private suspend fun fetchEpisodeSources(
        baseUrl: String,
        slug: String,
        episodeNumber: Int,
        providerId: AnimeProviderId,
        canonicalEpisodeUrl: String?,
        bypassCache: Boolean,
        options: ProviderEpisodeOptions,
    ): EpisodeSources = if (providerId == AnimeProviderId.ANIMEAV1) {
        remote.fetchEpisodeSources(
            baseUrl = baseUrl,
            slug = slug,
            episodeNumber = episodeNumber,
            bypassCache = bypassCache,
        ).filtered(options)
    } else {
        val url = canonicalEpisodeUrl
            ?: throw IllegalArgumentException("La URL canónica del episodio es obligatoria para ${providerId.key}.")
        val registry = providerRegistry
            ?: throw IllegalStateException("No se configuró el registro de proveedores.")
        registry.fetchEpisodeSources(providerId, url, bypassCache, options)
    }

    suspend fun getOrFetchEpisodeSources(
        baseUrl: String,
        slug: String,
        episodeNumber: Int,
        bypassCache: Boolean = false,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
        options: ProviderEpisodeOptions = ProviderEpisodeOptions(),
    ): EpisodeSources {
        val key = EpisodeCacheKey(slug, episodeNumber, providerId, canonicalEpisodeUrl)
        val now = System.currentTimeMillis()

        if (!bypassCache) {
            sourcesCache[key]?.let { cached ->
                if (now - cached.cachedAt < cacheTtlMs) {
                    return cached.sources
                }
            }
        }

        var immediateCached: EpisodeSources? = null
        val deferred = cacheMutex.withLock {
            if (!bypassCache) {
                sourcesCache[key]?.let { cached ->
                    if (System.currentTimeMillis() - cached.cachedAt < cacheTtlMs) {
                        immediateCached = cached.sources
                        return@withLock null
                    }
                }
            }
            val existing = if (!bypassCache) {
                inFlightSources[key]?.takeIf { !it.isCancelled }
            } else {
                inFlightSources.remove(key)?.cancel()
                null
            }
            if (existing != null) {
                existing
            } else {
                val createdRef = java.util.concurrent.atomic.AtomicReference<Deferred<EpisodeSources>?>(null)
                val created = fetchScope.async {
                    try {
                        fetchEpisodeSources(
                            baseUrl = baseUrl,
                            slug = slug,
                            episodeNumber = episodeNumber,
                            providerId = providerId,
                            canonicalEpisodeUrl = canonicalEpisodeUrl,
                            bypassCache = bypassCache,
                            options = options,
                        ).also { fetched ->
                            sourcesCache[key] = CachedSources(fetched, System.currentTimeMillis())
                            trimSourcesCache()
                        }
                    } finally {
                        createdRef.get()?.let { self ->
                            inFlightSources.remove(key, self)
                        }
                    }
                }
                createdRef.set(created)
                if (!created.isCompleted) {
                    inFlightSources[key] = created
                }
                created
            }
        }

        immediateCached?.let { return it }
        val activeDeferred = deferred ?: return sourcesCache[key]?.sources
            ?: fetchEpisodeSources(baseUrl, slug, episodeNumber, providerId, canonicalEpisodeUrl, bypassCache, options)

        return activeDeferred.await()
    }

    fun getCachedPrepared(
        slug: String,
        episodeNumber: Int,
        audio: AudioTrackType,
        preferredServer: String = "HLS",
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ): List<PreparedServerEntry>? {
        val key = PreparedAudioKey(slug, episodeNumber, audio, providerId, canonicalEpisodeUrl)
        val cached = preparedCache[key] ?: return null
        if (System.currentTimeMillis() - cached.cachedAt > cacheTtlMs) {
            preparedCache.remove(key, cached)
            return null
        }
        return ServerPriority.sortPreparedEntries(cached.entries, preferredServer)
    }

    /**
     * Sondea todos los servidores disponibles en paralelo deduplicando ejecuciones
     * concurrentes (p. ej. precarga desde Detalle + apertura inmediata en Player).
     * Emite actualizaciones ordenadas progresivamente y relega siempre UPNShare al final.
     */
    suspend fun prepareServersParallel(
        baseUrl: String,
        slug: String,
        episodeNumber: Int,
        audio: AudioTrackType,
        sources: List<VideoSource>,
        preferredServer: String,
        bypassCache: Boolean = false,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
        onProgressiveUpdate: suspend (List<PreparedServerEntry>) -> Unit,
    ): List<PreparedServerEntry> {
        if (sources.isEmpty()) return emptyList()
        val key = PreparedAudioKey(slug, episodeNumber, audio, providerId, canonicalEpisodeUrl)

        if (!bypassCache) {
            getCachedPrepared(slug, episodeNumber, audio, preferredServer, providerId, canonicalEpisodeUrl)?.let { cached ->
                if (cached.any { it.isPlayable }) {
                    onProgressiveUpdate(cached)
                    return cached
                }
            }
        }

        var immediateCached: List<PreparedServerEntry>? = null
        val active = preparedMutex.withLock {
            if (!bypassCache) {
                getCachedPrepared(slug, episodeNumber, audio, preferredServer, providerId, canonicalEpisodeUrl)?.let { cached ->
                    if (cached.any { it.isPlayable }) {
                        immediateCached = cached
                        return@withLock null
                    }
                }
            } else {
                preparedCache.remove(key)
                inFlightPrepared.remove(key)?.deferred?.cancel()
            }

            val existing = if (!bypassCache) {
                inFlightPrepared[key]?.takeIf { !it.deferred.isCancelled }
            } else {
                null
            }
            if (existing != null) {
                existing
            } else {
                createAndRegisterPrewarmJob(
                    key = key,
                    baseUrl = baseUrl,
                    sources = sources,
                    preferredServer = preferredServer,
                    providerId = providerId,
                )
            }
        }

        immediateCached?.let {
            onProgressiveUpdate(it)
            return it
        }
        val activeJob = active ?: return emptyList()

        activeJob.latestSnapshot.get().takeIf { it.isNotEmpty() }?.let { snapshot ->
            onProgressiveUpdate(snapshot)
        }

        return coroutineScope {
            val collector = launch {
                activeJob.updates.collect { snapshot ->
                    onProgressiveUpdate(snapshot)
                }
            }
            try {
                val finalList = activeJob.deferred.await()
                val sortedFinal = ServerPriority.sortPreparedEntries(finalList, preferredServer)
                onProgressiveUpdate(sortedFinal)
                sortedFinal
            } finally {
                collector.cancel()
            }
        }
    }

    private fun createAndRegisterPrewarmJob(
        key: PreparedAudioKey,
        baseUrl: String,
        sources: List<VideoSource>,
        preferredServer: String,
        providerId: AnimeProviderId,
    ): ActivePrewarm {
        val initialOrdered = ServerPriority.sortVideoSources(sources)
        val initialEntries = initialOrdered.map { src ->
            PreparedServerEntry(
                source = src,
                healthState = ServerHealthState.PROBING,
                healthScore = ServerPriority.defaultPriorityScore(src),
            )
        }
        val snapshotRef = AtomicReference(initialEntries)
        val updates = MutableSharedFlow<List<PreparedServerEntry>>(
            replay = 1,
            extraBufferCapacity = 32,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        ).apply {
            tryEmit(initialEntries)
        }

        val holderRef = AtomicReference<ActivePrewarm?>(null)
        val deferred = fetchScope.async {
            try {
                val healthMap = dao.getAllServerHealth().associateBy { it.serverKey }
                val now = System.currentTimeMillis()

                val orderedSources = sources.sortedWith(
                    compareBy<VideoSource> { src ->
                        if (ServerPriority.isLastResortServer(src)) 1 else 0
                    }.thenByDescending { src ->
                        if (ServerPriority.isLastResortServer(src)) {
                            0f
                        } else {
                            val health = healthMap[serverKeyFor(src)]
                            val baseScore = health?.computeHealthScore(now)
                                ?: ServerPriority.defaultPriorityScore(src)
                            val prefBoost = if (src.server.equals(preferredServer, ignoreCase = true)) 0.25f else 0f
                            val coolingPenalty = if ((health?.cooldownUntil ?: 0L) > now) -2.0f else 0f
                            baseScore + prefBoost + coolingPenalty
                        }
                    }.thenBy { ServerPriority.serverRank(it) },
                )

                val workingList = orderedSources.map { src ->
                    val prior = if (ServerPriority.isLastResortServer(src)) {
                        ServerPriority.defaultPriorityScore(src)
                    } else {
                        healthMap[serverKeyFor(src)]?.computeHealthScore(now)
                            ?: ServerPriority.defaultPriorityScore(src)
                    }
                    PreparedServerEntry(
                        source = src,
                        healthState = ServerHealthState.PROBING,
                        healthScore = prior,
                    )
                }.toMutableList()

                val initialSorted = ServerPriority.sortPreparedEntries(workingList, preferredServer)
                snapshotRef.set(initialSorted)
                updates.tryEmit(initialSorted)

                val listMutex = Mutex()
                supervisorScope {
                    val jobs = orderedSources.mapIndexed { idx, source ->
                        async {
                            val priorScore = if (ServerPriority.isLastResortServer(source)) {
                                ServerPriority.defaultPriorityScore(source)
                            } else {
                                healthMap[serverKeyFor(source)]?.computeHealthScore(now)
                                    ?: ServerPriority.defaultPriorityScore(source)
                            }
                            val timedOut = withTimeoutOrNull(probeTimeoutMs) {
                                sourceResolver(baseUrl, source, priorScore)
                            }
                            val resolved = timedOut ?: PreparedServerEntry(
                                source = source,
                                playback = ResolvedPlayback.WebEmbed(
                                    embedUrl = source.url,
                                    headers = mapOf("Referer" to "${baseUrl.trimEnd('/')}/"),
                                    source = source,
                                ),
                                healthState = ServerHealthState.EMBED_READY,
                                statusCode = null,
                                latencyMs = null,
                                healthScore = priorScore * 0.75f,
                                diagnosticNote = "Iframe listo (sondeo omitido)",
                            )

                            if (timedOut != null) {
                                recordProbeOutcome(resolved)
                            }

                            val sortedSnapshot = listMutex.withLock {
                                workingList[idx] = resolved
                                ServerPriority.sortPreparedEntries(workingList, preferredServer)
                            }
                            snapshotRef.set(sortedSnapshot)
                            updates.tryEmit(sortedSnapshot)
                        }
                    }
                    jobs.forEach { it.await() }
                }

                val finalRanked = ServerPriority.sortPreparedEntries(workingList, preferredServer)
                preparedCache[key] = CachedPreparedList(finalRanked, System.currentTimeMillis())
                trimPreparedCache()
                snapshotRef.set(finalRanked)
                updates.tryEmit(finalRanked)
                finalRanked
            } finally {
                holderRef.get()?.let { active ->
                    inFlightPrepared.remove(key, active)
                }
            }
        }

        val holder = ActivePrewarm(snapshotRef, updates, deferred)
        holderRef.set(holder)
        if (!deferred.isCompleted) {
            inFlightPrepared[key] = holder
        }
        return holder
    }

    suspend fun reportPlaybackFailure(
        slug: String,
        episodeNumber: Int,
        audio: AudioTrackType,
        failedSource: VideoSource,
        statusCode: Int = 404,
        reason: String = "Error de reproducción",
        invalidatePlaybackInCache: Boolean = (statusCode == 404 || statusCode == 410),
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ) {
        val serverKey = serverKeyFor(failedSource)
        val host = ServerPriority.extractHost(failedSource.url)
        val isSoftTimeout = statusCode == 408 && !invalidatePlaybackInCache
        val appliedCooldownMs = if (isSoftTimeout) 30_000L else cooldownDurationMs
        healthMutex.withLock {
            val existing = dao.getServerHealth(serverKey)
            val now = System.currentTimeMillis()
            dao.upsertServerHealth(
                ServerHealthEntity(
                    serverKey = serverKey,
                    serverName = failedSource.server,
                    host = host,
                    successCount = existing?.successCount ?: 0,
                    failureCount = (existing?.failureCount ?: 0) + 1,
                    lastStatusCode = statusCode,
                    avgLatencyMs = existing?.avgLatencyMs ?: 0L,
                    lastCheckedAt = now,
                    cooldownUntil = now + appliedCooldownMs,
                ),
            )
        }

        val key = PreparedAudioKey(slug, episodeNumber, audio, providerId, canonicalEpisodeUrl)
        preparedCache[key]?.let { cached ->
            val updated = cached.entries.map { entry ->
                if (entry.source.url == failedSource.url) {
                    if (invalidatePlaybackInCache) {
                        entry.copy(
                            playback = null,
                            healthState = ServerHealthState.UNHEALTHY,
                            statusCode = statusCode,
                            healthScore = 0f,
                            diagnosticNote = reason,
                        )
                    } else {
                        // Keep playback usable manually in case the soft timeout was transient
                        entry.copy(
                            statusCode = statusCode,
                            healthScore = (entry.healthScore * 0.5f).coerceAtLeast(0.15f),
                            diagnosticNote = "$reason (disponible manualmente)",
                        )
                    }
                } else {
                    entry
                }
            }
            preparedCache[key] = cached.copy(entries = updated)
        }
    }

    suspend fun reportPlaybackSuccess(source: VideoSource, latencyMs: Long = 0L) {
        val serverKey = serverKeyFor(source)
        val host = ServerPriority.extractHost(source.url)
        healthMutex.withLock {
            val existing = dao.getServerHealth(serverKey)
            val prevSuccess = existing?.successCount ?: 0
            val newAvg = if (latencyMs > 0L && prevSuccess > 0 && existing != null) {
                ((existing.avgLatencyMs * prevSuccess) + latencyMs) / (prevSuccess + 1)
            } else if (latencyMs > 0L) {
                latencyMs
            } else {
                existing?.avgLatencyMs ?: 0L
            }
            dao.upsertServerHealth(
                ServerHealthEntity(
                    serverKey = serverKey,
                    serverName = source.server,
                    host = host,
                    successCount = prevSuccess + 1,
                    failureCount = existing?.failureCount ?: 0,
                    lastStatusCode = 200,
                    avgLatencyMs = newAvg,
                    lastCheckedAt = System.currentTimeMillis(),
                    cooldownUntil = 0L,
                ),
            )
        }
    }

    /**
     * Cancels in-flight background server probes once playback starts so remaining servers
     * stop competing for network, CPU, and Room writes while ExoPlayer/WebView decodes.
     * Snapshots already received remain available in UI; cancelled runs are NOT cached as partial lists.
     */
    fun cancelPendingProbes(
        activeSlug: String? = null,
        activeEpisodeNumber: Int? = null,
        cancelActiveEpisodeRemaining: Boolean = false,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    ) {
        val sourcesIter = inFlightSources.entries.iterator()
        while (sourcesIter.hasNext()) {
            val (key, deferred) = sourcesIter.next()
            val matchesActive = activeSlug != null && activeEpisodeNumber != null &&
                key.slug == activeSlug && key.episodeNumber == activeEpisodeNumber &&
                key.providerId == providerId
            if (!matchesActive) {
                deferred.cancel()
                sourcesIter.remove()
            }
        }
        val preparedIter = inFlightPrepared.entries.iterator()
        while (preparedIter.hasNext()) {
            val (key, active) = preparedIter.next()
            val matchesActive = activeSlug != null && activeEpisodeNumber != null &&
                key.slug == activeSlug && key.episodeNumber == activeEpisodeNumber &&
                key.providerId == providerId
            if (!matchesActive || cancelActiveEpisodeRemaining) {
                val snapshot = active.latestSnapshot.get()
                if (cancelActiveEpisodeRemaining && snapshot.any { it.isPlayable }) {
                    // Preserve playable entries discovered so far without losing fallback options.
                    preparedCache.putIfAbsent(key, CachedPreparedList(snapshot, System.currentTimeMillis()))
                    trimPreparedCache()
                }
                active.deferred.cancel()
                preparedIter.remove()
            }
        }
    }

    fun clearMemoryCaches() {
        sourcesCache.clear()
        preparedCache.clear()
        inFlightSources.values.forEach { it.cancel() }
        inFlightSources.clear()
        inFlightPrepared.values.forEach { it.deferred.cancel() }
        inFlightPrepared.clear()
    }

    private fun trimSourcesCache() {
        val now = System.currentTimeMillis()
        sourcesCache.entries.removeIf { now - it.value.cachedAt > cacheTtlMs }
        while (sourcesCache.size > maxMemoryEntries) {
            val oldestKey = sourcesCache.entries.minByOrNull { it.value.cachedAt }?.key ?: break
            sourcesCache.remove(oldestKey)
        }
    }

    private fun trimPreparedCache() {
        val now = System.currentTimeMillis()
        preparedCache.entries.removeIf { now - it.value.cachedAt > cacheTtlMs }
        while (preparedCache.size > maxMemoryEntries) {
            val oldestKey = preparedCache.entries.minByOrNull { it.value.cachedAt }?.key ?: break
            preparedCache.remove(oldestKey)
        }
    }

    private suspend fun recordProbeOutcome(entry: PreparedServerEntry) {
        val serverKey = serverKeyFor(entry.source)
        val host = ServerPriority.extractHost(entry.source.url)
        healthMutex.withLock {
            val existing = dao.getServerHealth(serverKey)
            val now = System.currentTimeMillis()
            if (entry.healthState == ServerHealthState.UNHEALTHY) {
                dao.upsertServerHealth(
                    ServerHealthEntity(
                        serverKey = serverKey,
                        serverName = entry.source.server,
                        host = host,
                        successCount = existing?.successCount ?: 0,
                        failureCount = (existing?.failureCount ?: 0) + 1,
                        lastStatusCode = entry.statusCode ?: 404,
                        avgLatencyMs = existing?.avgLatencyMs ?: (entry.latencyMs ?: 0L),
                        lastCheckedAt = now,
                        cooldownUntil = now + cooldownDurationMs,
                    ),
                )
            } else if (entry.healthState == ServerHealthState.READY || entry.healthState == ServerHealthState.EMBED_READY) {
                val prevSuccess = existing?.successCount ?: 0
                val latency = entry.latencyMs ?: 0L
                val avg = if (prevSuccess > 0 && existing != null && existing.avgLatencyMs > 0L) {
                    ((existing.avgLatencyMs * prevSuccess) + latency) / (prevSuccess + 1)
                } else {
                    latency
                }
                dao.upsertServerHealth(
                    ServerHealthEntity(
                        serverKey = serverKey,
                        serverName = entry.source.server,
                        host = host,
                        successCount = prevSuccess + 1,
                        failureCount = existing?.failureCount ?: 0,
                        lastStatusCode = entry.statusCode ?: 200,
                        avgLatencyMs = avg,
                        lastCheckedAt = now,
                        cooldownUntil = 0L,
                    ),
                )
            }
        }
    }

    fun sortPreparedEntries(
        entries: List<PreparedServerEntry>,
        preferredServer: String,
    ): List<PreparedServerEntry> =
        ServerPriority.sortPreparedEntries(entries, preferredServer)

    private fun serverKeyFor(source: VideoSource): String =
        "${source.server.lowercase()}_${ServerPriority.extractHost(source.url)}"
}
