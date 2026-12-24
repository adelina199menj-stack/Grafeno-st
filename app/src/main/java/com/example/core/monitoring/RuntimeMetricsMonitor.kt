package com.example.core.monitoring

import android.os.Debug
import android.os.Process
import android.os.SystemClock
import com.example.core.concurrency.AppDispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class RuntimeMetricsSnapshot(
    val cpuUsagePercent: Float = 0f,
    val heapUsedMb: Double = 0.0,
    val heapMaxMb: Double = 0.0,
    val nativeHeapMb: Double = 0.0,
    val activeThreads: Int = 0,
)

object RuntimeMetricsMonitor {

    fun sampleOnce(): RuntimeMetricsSnapshot {
        val runtime = Runtime.getRuntime()
        val heapUsedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val heapMaxBytes = runtime.maxMemory().coerceAtLeast(1L)
        val nativeBytes = Debug.getNativeHeapAllocatedSize().coerceAtLeast(0L)
        return RuntimeMetricsSnapshot(
            cpuUsagePercent = 0f,
            heapUsedMb = heapUsedBytes / (1024.0 * 1024.0),
            heapMaxMb = heapMaxBytes / (1024.0 * 1024.0),
            nativeHeapMb = nativeBytes / (1024.0 * 1024.0),
            activeThreads = Thread.activeCount(),
        )
    }

    fun observeMetrics(intervalMs: Long = 2000L): Flow<RuntimeMetricsSnapshot> = flow {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        var prevCpuMs = Process.getElapsedCpuTime()
        var prevWallMs = SystemClock.elapsedRealtime()

        emit(sampleOnce())

        while (true) {
            delay(intervalMs)
            val nowCpuMs = Process.getElapsedCpuTime()
            val nowWallMs = SystemClock.elapsedRealtime()
            val wallDelta = (nowWallMs - prevWallMs).coerceAtLeast(1L)
            val cpuDelta = (nowCpuMs - prevCpuMs).coerceAtLeast(0L)
            prevCpuMs = nowCpuMs
            prevWallMs = nowWallMs

            val cpuPct = ((cpuDelta.toFloat() / (wallDelta.toFloat() * cores.toFloat())) * 100f)
                .coerceIn(0f, 100f)

            val runtime = Runtime.getRuntime()
            val heapUsedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
            val heapMaxBytes = runtime.maxMemory().coerceAtLeast(1L)
            val nativeBytes = Debug.getNativeHeapAllocatedSize().coerceAtLeast(0L)

            emit(
                RuntimeMetricsSnapshot(
                    cpuUsagePercent = cpuPct,
                    heapUsedMb = heapUsedBytes / (1024.0 * 1024.0),
                    heapMaxMb = heapMaxBytes / (1024.0 * 1024.0),
                    nativeHeapMb = nativeBytes / (1024.0 * 1024.0),
                    activeThreads = Thread.activeCount(),
                ),
            )
        }
    }.flowOn(AppDispatchers.compute)
}
