package com.example.data.remote.firebase

internal suspend fun <T> deleteQueryWithVerification(
    path: String,
    loadPage: suspend () -> List<T>,
    deleteBatch: suspend (List<T>) -> Unit,
    hasRemaining: suspend () -> Boolean,
    batchSize: Int = 400,
    maxPasses: Int = 100,
): Int {
    require(batchSize > 0) { "batchSize must be positive." }
    require(maxPasses > 0) { "maxPasses must be positive." }

    var deletedCount = 0
    repeat(maxPasses) {
        val page = loadPage()
        if (page.isEmpty()) {
            check(!hasRemaining()) { "No se pudo verificar la limpieza de $path." }
            return deletedCount
        }
        page.chunked(batchSize).forEach { batch ->
            deleteBatch(batch)
            deletedCount += batch.size
        }
    }

    check(!hasRemaining()) {
        "La limpieza de $path excede el límite por intento. Vuelve a intentarlo."
    }
    return deletedCount
}
