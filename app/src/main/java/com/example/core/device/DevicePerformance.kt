package com.example.core.device

import android.app.ActivityManager
import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Automatic hardware capability tier used to tune memory, cache, network,
 * rendering, and decoder budgets without removing features or changing UI layout.
 */
enum class DeviceTier {
    /** Low-RAM devices, <=3.75 GB RAM, low heap class, or constrained CPU+RAM. */
    LOW,

    /** Mid-range devices (~4–6.5 GB RAM) balancing visual fidelity and memory safety. */
    MEDIUM,

    /** High-memory, multi-core devices (>6.5 GB RAM) with headroom for larger buffers. */
    HIGH,
}

/**
 * Single immutable source of truth for per-tier runtime budgets across the app.
 */
data class DevicePerformanceProfile(
    val tier: DeviceTier,
    // Coil image loader
    val coilMemoryCachePercent: Double,
    val coilDiskCacheBytes: Long,
    val coilCrossfadeMs: Int,
    val coilAllowRgb565: Boolean,
    val coilDecodeParallelism: Int,
    // ExoPlayer main stream buffers
    val exoMinBufferMs: Int,
    val exoMaxBufferMs: Int,
    val exoBufferForPlaybackMs: Int,
    val exoBufferForPlaybackAfterRebufferMs: Int,
    val exoTargetBufferBytes: Int,
    val exoBackBufferMs: Int,
    // Video preloader cache
    val videoPreloadDiskCacheBytes: Long,
    val videoPreloadHeadBytes: Long,
    val videoPreloadHlsSegments: Int,
    // Animated profile/comment banners
    val bannerDiskCacheBytes: Long,
    val bannerPrefetchWifiBytes: Long,
    val bannerPrefetchMeteredBytes: Long,
    val bannerPrefetchConcurrency: Int,
    val commentVideoPoolMaxPlayers: Int,
    // OkHttp cache & dispatcher
    val okHttpCacheBytes: Long,
    val okHttpMaxRequests: Int,
    val okHttpMaxRequestsPerHost: Int,
    // Cosmetic data-URI LRU caches
    val dataUriBitmapCacheKb: Int,
    val dataUriBytesCacheKb: Int,
    // Visual effects
    val allowRealtimeOpticalBlur: Boolean,
)

/**
 * Lightweight cached device tier and accessibility motion helpers.
 * Never disables features—only guides cache/buffer budgets and honors
 * system "Remove animations" (ANIMATOR_DURATION_SCALE == 0).
 */
object DevicePerformance {
    private const val MB = 1024L * 1024L
    private const val CONSTRAINED_RAM_THRESHOLD_BYTES = 3_750L * MB // ~3.5–3.75 GB
    private const val HIGH_RAM_THRESHOLD_BYTES = 6_656L * MB        // ~6.5 GB (covers 8 GB+ marketed devices)
    private const val LOW_MEMORY_CLASS_MB = 192
    private const val HIGH_MIN_CPU_CORES = 6
    private const val LOW_CPU_CORE_CEILING = 4

    @Volatile
    private var cachedIsLowRam: Boolean? = null

    @Volatile
    private var cachedIsConstrainedRam: Boolean? = null

    @Volatile
    private var cachedProfile: DevicePerformanceProfile? = null

    /**
     * Pure classification function exposed for deterministic JVM unit testing.
     */
    fun classifyTier(
        isLowRamFlag: Boolean,
        totalMemBytes: Long,
        memoryClassMb: Int,
        cpuCores: Int,
    ): DeviceTier {
        if (isLowRamFlag) return DeviceTier.LOW
        if (memoryClassMb in 1..LOW_MEMORY_CLASS_MB) return DeviceTier.LOW
        if (totalMemBytes in 1L..CONSTRAINED_RAM_THRESHOLD_BYTES) return DeviceTier.LOW

        // If totalMem couldn't be read (0), fall back conservatively to MEDIUM.
        if (totalMemBytes <= 0L) return DeviceTier.MEDIUM

        if (totalMemBytes > HIGH_RAM_THRESHOLD_BYTES && cpuCores >= HIGH_MIN_CPU_CORES) {
            return DeviceTier.HIGH
        }

        // Constrained quad-core devices in the 4 GB range stay on MEDIUM; very small heap handled above.
        if (totalMemBytes <= 4_300L * MB && cpuCores in 1..LOW_CPU_CORE_CEILING) {
            return DeviceTier.LOW
        }

        return DeviceTier.MEDIUM
    }

    /**
     * Pure budget mapping for a given [DeviceTier].
     */
    fun profileFor(tier: DeviceTier): DevicePerformanceProfile = when (tier) {
        DeviceTier.LOW -> DevicePerformanceProfile(
            tier = DeviceTier.LOW,
            coilMemoryCachePercent = 0.08,
            coilDiskCacheBytes = 20L * MB,
            coilCrossfadeMs = 0,
            coilAllowRgb565 = true,
            coilDecodeParallelism = 2,
            exoMinBufferMs = 15_000,
            exoMaxBufferMs = 35_000,
            exoBufferForPlaybackMs = 2_000,
            exoBufferForPlaybackAfterRebufferMs = 4_000,
            exoTargetBufferBytes = 24 * 1024 * 1024,
            exoBackBufferMs = 15_000,
            videoPreloadDiskCacheBytes = 40L * MB,
            videoPreloadHeadBytes = 256L * 1024L,
            videoPreloadHlsSegments = 0,
            bannerDiskCacheBytes = 20L * MB,
            bannerPrefetchWifiBytes = 256L * 1024L,
            bannerPrefetchMeteredBytes = 192L * 1024L,
            bannerPrefetchConcurrency = 1,
            commentVideoPoolMaxPlayers = 0,
            okHttpCacheBytes = 12L * MB,
            okHttpMaxRequests = 16,
            okHttpMaxRequestsPerHost = 4,
            dataUriBitmapCacheKb = 3 * 1024,
            dataUriBytesCacheKb = 2 * 1024,
            allowRealtimeOpticalBlur = false,
        )

        DeviceTier.MEDIUM -> DevicePerformanceProfile(
            tier = DeviceTier.MEDIUM,
            coilMemoryCachePercent = 0.13,
            coilDiskCacheBytes = 32L * MB,
            coilCrossfadeMs = 140,
            coilAllowRgb565 = true,
            coilDecodeParallelism = 3,
            exoMinBufferMs = 25_000,
            exoMaxBufferMs = 50_000,
            exoBufferForPlaybackMs = 2_500,
            exoBufferForPlaybackAfterRebufferMs = 5_000,
            exoTargetBufferBytes = 40 * 1024 * 1024,
            exoBackBufferMs = 25_000,
            videoPreloadDiskCacheBytes = 72L * MB,
            videoPreloadHeadBytes = 512L * 1024L,
            videoPreloadHlsSegments = 1,
            bannerDiskCacheBytes = 36L * MB,
            bannerPrefetchWifiBytes = 768L * 1024L,
            bannerPrefetchMeteredBytes = 320L * 1024L,
            bannerPrefetchConcurrency = 2,
            commentVideoPoolMaxPlayers = 1,
            okHttpCacheBytes = 20L * MB,
            okHttpMaxRequests = 24,
            okHttpMaxRequestsPerHost = 6,
            dataUriBitmapCacheKb = 6 * 1024,
            dataUriBytesCacheKb = 4 * 1024,
            allowRealtimeOpticalBlur = true,
        )

        DeviceTier.HIGH -> DevicePerformanceProfile(
            tier = DeviceTier.HIGH,
            coilMemoryCachePercent = 0.18,
            coilDiskCacheBytes = 48L * MB,
            coilCrossfadeMs = 180,
            coilAllowRgb565 = false,
            coilDecodeParallelism = 4,
            exoMinBufferMs = 30_000,
            exoMaxBufferMs = 65_000,
            exoBufferForPlaybackMs = 2_500,
            exoBufferForPlaybackAfterRebufferMs = 5_000,
            exoTargetBufferBytes = 64 * 1024 * 1024,
            exoBackBufferMs = 35_000,
            videoPreloadDiskCacheBytes = 128L * MB,
            videoPreloadHeadBytes = 1_024L * 1024L,
            videoPreloadHlsSegments = 1,
            bannerDiskCacheBytes = 56L * MB,
            bannerPrefetchWifiBytes = 1_280L * 1024L,
            bannerPrefetchMeteredBytes = 384L * 1024L,
            bannerPrefetchConcurrency = 2,
            commentVideoPoolMaxPlayers = 2,
            okHttpCacheBytes = 28L * MB,
            okHttpMaxRequests = 32,
            okHttpMaxRequestsPerHost = 8,
            dataUriBitmapCacheKb = 10 * 1024,
            dataUriBytesCacheKb = 6 * 1024,
            allowRealtimeOpticalBlur = true,
        )
    }

    fun profile(context: Context): DevicePerformanceProfile {
        cachedProfile?.let { return it }
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRamFlag = am?.isLowRamDevice == true
        val memoryClassMb = runCatching { am?.memoryClass ?: 0 }.getOrDefault(0)
        val totalMem = runCatching {
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info.totalMem
        }.getOrDefault(0L)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val tier = classifyTier(
            isLowRamFlag = isLowRamFlag,
            totalMemBytes = totalMem,
            memoryClassMb = memoryClassMb,
            cpuCores = cores,
        )
        return profileFor(tier).also {
            cachedProfile = it
            cachedIsLowRam = isLowRamFlag
            cachedIsConstrainedRam = (tier == DeviceTier.LOW)
        }
    }

    fun tier(context: Context): DeviceTier = profile(context).tier

    fun supportsRealtimeOpticalBlur(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && profile(context).allowRealtimeOpticalBlur

    fun isLowRamDevice(context: Context): Boolean {
        cachedIsLowRam?.let { return it }
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return (am?.isLowRamDevice == true).also { cachedIsLowRam = it }
    }

    /**
     * True on Android Go / low-RAM flagged devices OR phones classified in [DeviceTier.LOW].
     */
    fun isConstrainedMemoryDevice(context: Context): Boolean {
        cachedIsConstrainedRam?.let { return it }
        return (profile(context).tier == DeviceTier.LOW).also { cachedIsConstrainedRam = it }
    }

    fun isReducedMotionEnabled(context: Context): Boolean {
        return runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun rememberDevicePerformanceProfile(): DevicePerformanceProfile {
    val context = LocalContext.current
    return remember(context) { DevicePerformance.profile(context) }
}

/**
 * Observes the system animation scale so infinite decorative animations respect
 * Android's "Remove animations" accessibility setting.
 */
@Composable
fun rememberPrefersReducedMotion(): Boolean {
    val context = LocalContext.current
    var reduced by remember(context) {
        mutableStateOf(DevicePerformance.isReducedMotionEnabled(context))
    }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = DevicePerformance.isReducedMotionEnabled(context)
            }
        }
        runCatching {
            resolver.registerContentObserver(uri, false, observer)
        }
        onDispose {
            runCatching {
                resolver.unregisterContentObserver(observer)
            }
        }
    }
    return reduced
}
