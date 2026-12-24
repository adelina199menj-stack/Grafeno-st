package com.example.data.player

import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import java.net.URI

/**
 * Política centralizada de prioridad de servidores.
 * UPNShare queda siempre relegado a última opción de respaldo,
 * independientemente de su latencia o puntuación de salud.
 */
object ServerPriority {

    const val LAST_RESORT_RANK = 999

    fun isLastResortServer(source: VideoSource): Boolean =
        isLastResortServer(source.server, source.url)

    fun isLastResortServer(serverName: String, url: String = ""): Boolean {
        val normalized = serverName.trim().lowercase()
        if (normalized == "upnshare" || normalized == "upn") return true
        if (normalized.contains("upnshare")) return true
        val host = extractHost(url)
        return host == "uns.bio" ||
            host.endsWith(".uns.bio") ||
            host.contains("upnshare")
    }

    fun serverRank(source: VideoSource): Int = serverRank(source.server, source.url)

    fun serverRank(serverName: String, url: String = ""): Int {
        if (isLastResortServer(serverName, url)) return LAST_RESORT_RANK
        return when (serverName.trim().lowercase()) {
            "hls" -> 0
            "pdrain", "pixeldrain" -> 1
            "mp4upload" -> 2
            "streamwish", "filemoon", "yourupload", "voe" -> 3
            "mega" -> 4
            "terabox" -> 5
            else -> 50
        }
    }

    fun defaultPriorityScore(source: VideoSource): Float =
        defaultPriorityScore(source.server, source.url)

    fun defaultPriorityScore(serverName: String, url: String = ""): Float {
        if (isLastResortServer(serverName, url)) return 0.10f
        return when (serverName.trim().lowercase()) {
            "hls" -> 0.92f
            "pdrain", "pixeldrain" -> 0.85f
            "mp4upload" -> 0.78f
            "streamwish", "filemoon", "yourupload", "voe" -> 0.70f
            "mega" -> 0.65f
            "terabox" -> 0.58f
            else -> 0.55f
        }
    }

    fun sortVideoSources(sources: List<VideoSource>): List<VideoSource> =
        sources.sortedBy { serverRank(it) }

    fun sortPreparedEntries(
        entries: List<PreparedServerEntry>,
        preferredServer: String,
    ): List<PreparedServerEntry> {
        return entries.sortedWith(
            compareByDescending<PreparedServerEntry> { entry ->
                when {
                    entry.isPlayable -> 2
                    entry.healthState == ServerHealthState.PROBING -> 1
                    else -> 0
                }
            }.thenBy { entry ->
                // Cualquier servidor operativo/sondeando va antes que UPNShare
                if (isLastResortServer(entry.source)) 1 else 0
            }.thenByDescending { entry ->
                if (!isLastResortServer(entry.source) &&
                    entry.source.server.equals(preferredServer, ignoreCase = true) &&
                    entry.isPlayable
                ) {
                    1
                } else {
                    0
                }
            }.thenByDescending { entry ->
                when (entry.healthState) {
                    ServerHealthState.READY -> 3
                    ServerHealthState.EMBED_READY -> 2
                    ServerHealthState.PROBING -> 1
                    ServerHealthState.UNHEALTHY -> 0
                }
            }.thenByDescending { entry ->
                if (isLastResortServer(entry.source)) 0f else entry.healthScore
            }.thenBy { entry ->
                serverRank(entry.source)
            }.thenBy { entry ->
                entry.latencyMs ?: Long.MAX_VALUE
            },
        )
    }

    fun extractHost(url: String): String {
        if (url.isBlank()) return "unknown"
        return runCatching {
            URI(url).host?.lowercase().orEmpty()
        }.getOrDefault("").ifBlank { "unknown" }
    }
}
