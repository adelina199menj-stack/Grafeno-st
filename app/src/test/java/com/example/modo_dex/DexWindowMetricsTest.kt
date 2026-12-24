package com.example.modo_dex

import com.example.modo_dex.core.DexProfile
import com.example.modo_dex.platform.DexWindowMetrics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DexWindowMetricsTest {
    @Test
    fun `compact phone landscape produces smaller hero and compact cards`() {
        val metrics = DexWindowMetrics.compute(
            availableWidthDp = 800,
            availableHeightDp = 392,
            profile = DexProfile.LANDSCAPE_COMPACT,
        )
        assertTrue(metrics.isCompactHeight)
        assertTrue(metrics.heroHeight.value <= 240f)
        assertTrue(metrics.posterCardWidth.value <= 130f)
        assertTrue(metrics.gridColumns in 4..5)
        assertFalse(metrics.useStackedLayout)
    }

    @Test
    fun `narrow free-form DeX window enables stacked layout and hides hero poster when ultra narrow`() {
        val metrics = DexWindowMetrics.compute(
            availableWidthDp = 420,
            availableHeightDp = 640,
            profile = DexProfile.DEX_DESKTOP,
        )
        assertTrue(metrics.useStackedLayout)
        assertFalse(metrics.showHeroPoster)
        assertFalse(metrics.showHeroSynopsis)
    }

    @Test
    fun `TV 10ft 960x540 content pane scales appropriately`() {
        val metrics = DexWindowMetrics.compute(
            availableWidthDp = 748,
            availableHeightDp = 486,
            profile = DexProfile.TV_10FT,
        )
        assertFalse(metrics.isCompactHeight)
        assertTrue(metrics.gridColumns in 3..5)
        assertTrue(metrics.heroHeight.value in 230f..360f)
    }
}
