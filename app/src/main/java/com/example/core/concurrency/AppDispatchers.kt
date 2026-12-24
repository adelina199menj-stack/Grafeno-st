package com.example.core.concurrency

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Dispatchers acotados para evitar proliferación descontrolada de hilos
 * y mantener red, E/S en disco, parsing HTML y cálculo fuera del hilo principal.
 */
object AppDispatchers {
    val io: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(8)
    val compute: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(
        Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
    )
}
