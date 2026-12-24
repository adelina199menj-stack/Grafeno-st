package com.example.modo_dex.focus

import androidx.compose.runtime.Stable

/**
 * Tracks the last focused index/ID per section, lane, or episode block so returning
 * from a detail screen, modal panel, or rail always restores the user's exact position
 * instead of jumping back to index 0.
 */
@Stable
class DexFocusMemory {
    private val lastIndexByKey = LinkedHashMap<String, Int>()
    private val lastIdByKey = LinkedHashMap<String, String>()

    fun recordIndex(sectionKey: String, index: Int) {
        if (sectionKey.isBlank() || index < 0) return
        lastIndexByKey[sectionKey] = index
        trimIfNeeded(lastIndexByKey)
    }

    fun getIndex(sectionKey: String, fallback: Int = 0): Int =
        lastIndexByKey[sectionKey] ?: fallback

    fun recordId(sectionKey: String, itemId: String) {
        if (sectionKey.isBlank() || itemId.isBlank()) return
        lastIdByKey[sectionKey] = itemId
        trimIfNeeded(lastIdByKey)
    }

    fun getId(sectionKey: String): String? = lastIdByKey[sectionKey]

    fun clearSection(sectionKey: String) {
        lastIndexByKey.remove(sectionKey)
        lastIdByKey.remove(sectionKey)
    }

    fun clearAll() {
        lastIndexByKey.clear()
        lastIdByKey.clear()
    }

    private fun <V> trimIfNeeded(map: LinkedHashMap<String, V>) {
        while (map.size > MAX_ENTRIES) {
            val iterator = map.entries.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            } else {
                break
            }
        }
    }

    private companion object {
        const val MAX_ENTRIES = 64
    }
}
