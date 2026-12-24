package com.example

import com.example.core.device.DevicePerformance
import com.example.core.device.DeviceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePerformanceTest {

    private val mb = 1024L * 1024L

    @Test
    fun `isLowRamFlag always classifies as LOW`() {
        val tier = DevicePerformance.classifyTier(
            isLowRamFlag = true,
            totalMemBytes = 8_192L * mb,
            memoryClassMb = 512,
            cpuCores = 8,
        )
        assertEquals(DeviceTier.LOW, tier)
    }

    @Test
    fun `small memoryClass classifies as LOW even with more total RAM`() {
        val tier = DevicePerformance.classifyTier(
            isLowRamFlag = false,
            totalMemBytes = 4_096L * mb,
            memoryClassMb = 192,
            cpuCores = 8,
        )
        assertEquals(DeviceTier.LOW, tier)
    }

    @Test
    fun `budget 3gb device classifies as LOW`() {
        val tier = DevicePerformance.classifyTier(
            isLowRamFlag = false,
            totalMemBytes = 3_072L * mb,
            memoryClassMb = 256,
            cpuCores = 8,
        )
        assertEquals(DeviceTier.LOW, tier)
    }

    @Test
    fun `quad-core 4gb device classifies as LOW`() {
        val tier = DevicePerformance.classifyTier(
            isLowRamFlag = false,
            totalMemBytes = 4_096L * mb,
            memoryClassMb = 256,
            cpuCores = 4,
        )
        assertEquals(DeviceTier.LOW, tier)
    }

    @Test
    fun `mid-range 6gb octa-core device classifies as MEDIUM`() {
        val tier = DevicePerformance.classifyTier(
            isLowRamFlag = false,
            totalMemBytes = 5_800L * mb,
            memoryClassMb = 256,
            cpuCores = 8,
        )
        assertEquals(DeviceTier.MEDIUM, tier)
    }

    @Test
    fun `flagship 8gb octa-core device classifies as HIGH`() {
        val tier = DevicePerformance.classifyTier(
            isLowRamFlag = false,
            totalMemBytes = 7_680L * mb,
            memoryClassMb = 512,
            cpuCores = 8,
        )
        assertEquals(DeviceTier.HIGH, tier)
    }

    @Test
    fun `high RAM with only 4 CPU cores degrades to MEDIUM`() {
        val tier = DevicePerformance.classifyTier(
            isLowRamFlag = false,
            totalMemBytes = 8_192L * mb,
            memoryClassMb = 512,
            cpuCores = 4,
        )
        assertEquals(DeviceTier.MEDIUM, tier)
    }

    @Test
    fun `unknown total RAM falls back conservatively to MEDIUM`() {
        val tier = DevicePerformance.classifyTier(
            isLowRamFlag = false,
            totalMemBytes = 0L,
            memoryClassMb = 256,
            cpuCores = 8,
        )
        assertEquals(DeviceTier.MEDIUM, tier)
    }

    @Test
    fun `budgets scale monotonically across LOW MEDIUM HIGH tiers`() {
        val low = DevicePerformance.profileFor(DeviceTier.LOW)
        val med = DevicePerformance.profileFor(DeviceTier.MEDIUM)
        val high = DevicePerformance.profileFor(DeviceTier.HIGH)

        assertTrue(low.coilMemoryCachePercent < med.coilMemoryCachePercent)
        assertTrue(med.coilMemoryCachePercent < high.coilMemoryCachePercent)

        assertTrue(low.coilDiskCacheBytes < med.coilDiskCacheBytes)
        assertTrue(med.coilDiskCacheBytes < high.coilDiskCacheBytes)

        assertTrue(low.exoTargetBufferBytes < med.exoTargetBufferBytes)
        assertTrue(med.exoTargetBufferBytes < high.exoTargetBufferBytes)

        assertTrue(low.videoPreloadDiskCacheBytes < med.videoPreloadDiskCacheBytes)
        assertTrue(med.videoPreloadDiskCacheBytes < high.videoPreloadDiskCacheBytes)

        assertTrue(low.bannerDiskCacheBytes < med.bannerDiskCacheBytes)
        assertTrue(med.bannerDiskCacheBytes < high.bannerDiskCacheBytes)

        assertTrue(low.commentVideoPoolMaxPlayers < med.commentVideoPoolMaxPlayers)
        assertTrue(med.commentVideoPoolMaxPlayers < high.commentVideoPoolMaxPlayers)

        assertTrue(low.okHttpCacheBytes < med.okHttpCacheBytes)
        assertTrue(med.okHttpCacheBytes < high.okHttpCacheBytes)

        assertTrue(low.dataUriBitmapCacheKb < med.dataUriBitmapCacheKb)
        assertTrue(med.dataUriBitmapCacheKb < high.dataUriBitmapCacheKb)

        assertFalse(low.allowRealtimeOpticalBlur)
        assertTrue(med.allowRealtimeOpticalBlur)
        assertTrue(high.allowRealtimeOpticalBlur)

        assertEquals(0, low.coilCrossfadeMs)
        assertEquals(0, low.videoPreloadHlsSegments)
        assertEquals(0, low.commentVideoPoolMaxPlayers)
    }
}
