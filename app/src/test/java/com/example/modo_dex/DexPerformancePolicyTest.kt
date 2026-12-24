package com.example.modo_dex

import com.example.core.device.DeviceTier
import com.example.modo_dex.core.DexProfile
import com.example.modo_dex.performance.DexPerformancePolicy
import com.example.modo_dex.performance.DexPerformanceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DexPerformancePolicyTest {
    @Test
    fun `low RAM TV disables blur, transparency, shadows, animations, and caps video at 720p`() {
        val budget = DexPerformancePolicy.resolve(
            profile = DexProfile.TV_10FT,
            deviceTier = DeviceTier.LOW,
            isLowRamDevice = true,
            prefersReducedMotion = false,
            supportsRenderEffect = false,
        )
        assertEquals(DexPerformanceTier.TV_LOW, budget.tier)
        assertFalse(budget.allowOpticalBlur)
        assertFalse(budget.allowTransparency)
        assertFalse(budget.allowShadows)
        assertFalse(budget.allowFocusScaleAnimation)
        assertFalse(budget.allowInfiniteDecorativeMotion)
        assertEquals(0, budget.animationDurationMs)
        assertEquals(0, budget.coilCrossfadeMs)
        assertTrue(budget.coilAllowRgb565)
        assertTrue(budget.imageDecodeScale < 0.8f)
        assertEquals(1280, budget.maxVideoWidthPx)
        assertEquals(720, budget.maxVideoHeightPx)
    }

    @Test
    fun `high-end DeX desktop with RenderEffect keeps blur, shadows, and uncapped video`() {
        val budget = DexPerformancePolicy.resolve(
            profile = DexProfile.DEX_DESKTOP,
            deviceTier = DeviceTier.HIGH,
            isLowRamDevice = false,
            prefersReducedMotion = false,
            supportsRenderEffect = true,
        )
        assertEquals(DexPerformanceTier.DESKTOP_HIGH, budget.tier)
        assertTrue(budget.allowOpticalBlur)
        assertTrue(budget.allowTransparency)
        assertTrue(budget.allowShadows)
        assertNull(budget.maxVideoHeightPx)
        assertEquals(1.0f, budget.imageDecodeScale, 0.001f)
    }

    @Test
    fun `device without RenderEffect disables optical blur even on high tier`() {
        val budget = DexPerformancePolicy.resolve(
            profile = DexProfile.DEX_DESKTOP,
            deviceTier = DeviceTier.HIGH,
            isLowRamDevice = false,
            prefersReducedMotion = false,
            supportsRenderEffect = false,
        )
        assertFalse(budget.allowOpticalBlur)
        assertTrue(budget.allowTransparency)
    }

    @Test
    fun `low available RAM forces conservative TV_LOW budget automatically`() {
        val budget = DexPerformancePolicy.resolve(
            profile = DexProfile.DEX_DESKTOP,
            deviceTier = DeviceTier.HIGH,
            isLowRamDevice = false,
            prefersReducedMotion = false,
            supportsRenderEffect = true,
            availableRamBytes = 200L * 1024L * 1024L,
        )
        assertEquals(DexPerformanceTier.TV_LOW, budget.tier)
        assertFalse(budget.allowOpticalBlur)
        assertFalse(budget.allowShadows)
    }
}
