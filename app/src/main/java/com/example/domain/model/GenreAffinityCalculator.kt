package com.example.domain.model

import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure domain helper that normalizes raw genre tags, removes format labels
 * ("TV Anime", "Película", "OVA", etc.), deduplicates accent/case variants
 * ("Acción" vs "accion"), and computes engagement-weighted genre affinity.
 */
object GenreAffinityCalculator {

    private val CombiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val SeparatorRegex = Regex("[_\\-]+")
    private val MultiSpaceRegex = Regex("\\s+")

    /**
     * Format / media category labels that must never appear inside genre affinity charts.
     */
    private val ExcludedFormatKeys = setOf(
        "tv",
        "tv anime",
        "anime",
        "serie",
        "series",
        "series tv",
        "serie tv",
        "pelicula",
        "peliculas",
        "movie",
        "movies",
        "film",
        "ova",
        "ovas",
        "ona",
        "especial",
        "especiales",
        "special",
        "specials",
        "ovas / esp",
        "ova / esp",
        "sin clasificar",
        "desconocido",
        "unknown",
        "other",
        "otro",
        "otros",
        "disponible",
        "en emision",
        "finalizado",
        "proximamente",
    )

    fun canonicalKey(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return ""
        val decomposed = Normalizer.normalize(cleaned, Normalizer.Form.NFD)
        val stripped = CombiningMarksRegex.replace(decomposed, "")
        return MultiSpaceRegex.replace(
            SeparatorRegex.replace(stripped.lowercase(Locale.ROOT), " "),
            " ",
        ).trim()
    }

    fun isFormatLabel(raw: String): Boolean {
        val key = canonicalKey(raw)
        return key.isEmpty() || key in ExcludedFormatKeys
    }

    /**
     * Removes format labels and merges case/accent duplicates while preserving the best
     * display label (preferring accented / capitalized forms like "Acción" over "accion").
     */
    fun normalizeGenres(raw: Iterable<String>): List<String> {
        val bestByKey = linkedMapOf<String, String>()
        for (item in raw) {
            val trimmed = item.trim()
            if (trimmed.isEmpty()) continue
            val key = canonicalKey(trimmed)
            if (key.isEmpty() || key in ExcludedFormatKeys) continue

            val existing = bestByKey[key]
            if (existing == null || scoreDisplayQuality(trimmed) > scoreDisplayQuality(existing)) {
                bestByKey[key] = polishDisplayLabel(trimmed)
            }
        }
        return bestByKey.values.toList()
    }

    /**
     * Sanitizes persisted or remote [GenreStatEntry] lists (e.g., from older Firestore docs)
     * by removing format labels, merging accent/case duplicates, and recalculating percentages
     * so they sum to 100%.
     */
    fun sanitizeGenreStats(
        stats: List<GenreStatEntry>,
        maxEntries: Int = 5,
    ): List<GenreStatEntry> {
        if (stats.isEmpty()) return emptyList()
        data class Bucket(var display: String, var weight: Double)
        val buckets = linkedMapOf<String, Bucket>()
        for (entry in stats) {
            val rawName = entry.genre.trim()
            val key = canonicalKey(rawName)
            if (key.isEmpty() || key in ExcludedFormatKeys) continue
            val value = entry.count.coerceAtLeast(1).toDouble()
            val existing = buckets[key]
            if (existing == null) {
                buckets[key] = Bucket(polishDisplayLabel(rawName), value)
            } else {
                existing.weight += value
                if (scoreDisplayQuality(rawName) > scoreDisplayQuality(existing.display)) {
                    existing.display = polishDisplayLabel(rawName)
                }
            }
        }
        if (buckets.isEmpty()) return emptyList()
        val top = buckets.values
            .sortedByDescending { it.weight }
            .take(maxEntries)
        return toStatEntries(top.map { it.display to it.weight })
    }

    /**
     * Computes engagement-weighted genre affinity from saved titles, watch history,
     * cached real genres, and pinned favorites. Never falls back to format names
     * ("TV Anime", "Película", "OVA").
     */
    fun computeAffinity(
        saved: List<SavedAnimeEntity>,
        history: List<WatchHistoryEntity>,
        genresMap: Map<String, List<String>>,
        pinnedSlugs: Set<String> = emptySet(),
        maxEntries: Int = 5,
    ): List<GenreStatEntry> {
        if (genresMap.isEmpty()) return emptyList()

        val historyBySlug = history.groupBy { it.slug }
        val savedBySlug = saved.associateBy { it.slug }
        val candidateSlugs = (savedBySlug.keys + historyBySlug.keys).distinct()
        if (candidateSlugs.isEmpty()) return emptyList()

        val weightedScores = linkedMapOf<String, Double>()
        val bestDisplay = linkedMapOf<String, String>()

        for (slug in candidateSlugs) {
            val genres = normalizeGenres(genresMap[slug].orEmpty())
            if (genres.isEmpty()) continue

            val savedEntity = savedBySlug[slug]
            val epHistory = historyBySlug[slug].orEmpty()
            val distinctWatchedEps = epHistory.map { it.episodeNumber }.toSet().size
            val effectiveWatchedEps = maxOf(distinctWatchedEps, savedEntity?.lastWatchedEpisode ?: 0)
            val completedEps = epHistory.count { it.completed }

            val statusBase = if (savedEntity != null) {
                when (WatchStatus.fromName(savedEntity.watchStatus)) {
                    WatchStatus.COMPLETED -> 1.85
                    WatchStatus.WATCHING -> 1.40
                    WatchStatus.PLAN_TO_WATCH -> 0.45
                }
            } else {
                // Watched without being explicitly saved in Mi Lista
                0.95
            }

            val episodeBonus = effectiveWatchedEps.coerceAtMost(24) * 0.14 +
                completedEps.coerceAtMost(12) * 0.08
            val favoriteMultiplier = if (slug in pinnedSlugs) 1.55 else 1.0
            val titleWeight = (statusBase + episodeBonus) * favoriteMultiplier

            genres.forEachIndexed { index, genreLabel ->
                // Primary genres listed first carry stronger defining weight than incidental tags
                val positionFactor = when (index) {
                    0 -> 1.00
                    1 -> 0.88
                    2 -> 0.76
                    3 -> 0.66
                    else -> 0.58
                }
                val contribution = titleWeight * positionFactor
                val key = canonicalKey(genreLabel)
                weightedScores[key] = (weightedScores[key] ?: 0.0) + contribution
                val existing = bestDisplay[key]
                if (existing == null || scoreDisplayQuality(genreLabel) > scoreDisplayQuality(existing)) {
                    bestDisplay[key] = genreLabel
                }
            }
        }

        if (weightedScores.isEmpty()) return emptyList()

        val sorted = weightedScores.entries
            .sortedByDescending { it.value }
            .take(maxEntries)
            .map { (key, weight) ->
                (bestDisplay[key] ?: key) to weight
            }

        return toStatEntries(sorted)
    }

    /**
     * Checks if two [GenreStatEntry] lists represent substantially different results
     * (ignoring minor display ordering edge cases), used to guard cloud sync updates.
     */
    fun hasMeaningfulDifference(
        first: List<GenreStatEntry>,
        second: List<GenreStatEntry>,
    ): Boolean {
        if (first.size != second.size) return true
        return first.zip(second).any { (a, b) ->
            canonicalKey(a.genre) != canonicalKey(b.genre) ||
                a.genre != b.genre ||
                a.percentage != b.percentage
        }
    }

    private fun toStatEntries(scored: List<Pair<String, Double>>): List<GenreStatEntry> {
        val total = scored.sumOf { it.second }.coerceAtLeast(1e-6)
        // Largest-remainder rounding so percentages cleanly sum to 100%
        val exactPercents = scored.map { (it.second / total) * 100.0 }
        val floorPercents = exactPercents.map { it.toInt() }.toMutableList()
        var remainder = (100 - floorPercents.sum()).coerceAtLeast(0)
        val order = exactPercents.indices.sortedByDescending { idx ->
            exactPercents[idx] - floorPercents[idx]
        }
        var cursor = 0
        while (remainder > 0 && order.isNotEmpty()) {
            floorPercents[order[cursor % order.size]] += 1
            remainder -= 1
            cursor += 1
        }
        return scored.mapIndexed { idx, (label, weight) ->
            GenreStatEntry(
                genre = label.take(32),
                count = (weight * 10.0).roundToInt().coerceAtLeast(1),
                percentage = floorPercents[idx].coerceIn(1, 100),
            )
        }
    }

    private fun scoreDisplayQuality(value: String): Int {
        var score = 0
        if (value.any { it.code > 127 }) score += 10 // Prefer accented forms ("Acción" > "accion")
        if (value.firstOrNull()?.isUpperCase() == true) score += 4
        if (value.contains(' ')) score += 1
        return score
    }

    private fun polishDisplayLabel(value: String): String {
        val trimmed = MultiSpaceRegex.replace(value.trim(), " ")
        return if (trimmed.all { it.isLowerCase() || !it.isLetter() }) {
            trimmed.split(' ').joinToString(" ") { word ->
                word.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                }
            }
        } else {
            trimmed
        }
    }
}
