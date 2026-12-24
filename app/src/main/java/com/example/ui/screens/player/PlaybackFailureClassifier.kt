package com.example.ui.screens.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource

enum class PlaybackFailureKind {
    OFFLINE,
    NOT_FOUND_OR_GONE,
    ACCESS_DENIED_OR_RATE_LIMIT,
    TIMEOUT,
    SERVER_ERROR,
    DECODER_ERROR,
    NETWORK_ERROR,
    UNKNOWN,
}

enum class PlaybackFailureAction {
    WAIT_FOR_NETWORK,
    RETRY_ONCE,
    SOFT_FAILOVER,
    HARD_FAILOVER,
    DECODER_FALLBACK_NOTICE,
}

data class ClassifiedPlaybackFailure(
    val kind: PlaybackFailureKind,
    val action: PlaybackFailureAction,
    val statusCode: Int?,
    val invalidateCache: Boolean,
    val penalizeServer: Boolean,
    val userMessage: String,
    val technicalReason: String,
)

/**
 * Clasificador puro de errores de reproducción nativa (Media3) y WebView.
 * Evita penalizar servidores cuando el problema es red local/offline o decodificador.
 */
object PlaybackFailureClassifier {

    fun classifyExoPlayerError(
        errorCode: Int,
        errorCodeName: String,
        httpStatusCode: Int?,
        isOnline: Boolean,
        hasRetriedOnce: Boolean,
    ): ClassifiedPlaybackFailure {
        if (!isOnline) {
            return ClassifiedPlaybackFailure(
                kind = PlaybackFailureKind.OFFLINE,
                action = PlaybackFailureAction.WAIT_FOR_NETWORK,
                statusCode = null,
                invalidateCache = false,
                penalizeServer = false,
                userMessage = "Sin conexión a internet. Esperando red para reanudar.",
                technicalReason = "offline ($errorCodeName)",
            )
        }

        if (httpStatusCode != null) {
            return classifyHttpStatus(
                statusCode = httpStatusCode,
                sourceLabel = errorCodeName,
                hasRetriedOnce = hasRetriedOnce,
            )
        }

        return when (errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> ClassifiedPlaybackFailure(
                kind = PlaybackFailureKind.TIMEOUT,
                action = if (!hasRetriedOnce) PlaybackFailureAction.RETRY_ONCE else PlaybackFailureAction.SOFT_FAILOVER,
                statusCode = 408,
                invalidateCache = false,
                penalizeServer = hasRetriedOnce,
                userMessage = "Conexión lenta o interrumpida con el servidor.",
                technicalReason = errorCodeName,
            )

            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> ClassifiedPlaybackFailure(
                kind = PlaybackFailureKind.NETWORK_ERROR,
                action = PlaybackFailureAction.SOFT_FAILOVER,
                statusCode = null,
                invalidateCache = false,
                penalizeServer = true,
                userMessage = "El servidor respondió con un error HTTP.",
                technicalReason = errorCodeName,
            )

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            -> ClassifiedPlaybackFailure(
                kind = PlaybackFailureKind.DECODER_ERROR,
                action = PlaybackFailureAction.DECODER_FALLBACK_NOTICE,
                statusCode = null,
                invalidateCache = false,
                penalizeServer = false,
                userMessage = "Este dispositivo no pudo decodificar el formato de vídeo.",
                technicalReason = errorCodeName,
            )

            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> ClassifiedPlaybackFailure(
                kind = PlaybackFailureKind.NOT_FOUND_OR_GONE,
                action = PlaybackFailureAction.HARD_FAILOVER,
                statusCode = 404,
                invalidateCache = true,
                penalizeServer = true,
                userMessage = "El stream ya no está disponible en este servidor.",
                technicalReason = errorCodeName,
            )

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            -> ClassifiedPlaybackFailure(
                kind = PlaybackFailureKind.UNKNOWN,
                action = PlaybackFailureAction.SOFT_FAILOVER,
                statusCode = null,
                invalidateCache = false,
                penalizeServer = true,
                userMessage = "El stream recibido no tiene un formato compatible.",
                technicalReason = errorCodeName,
            )

            else -> ClassifiedPlaybackFailure(
                kind = PlaybackFailureKind.UNKNOWN,
                action = if (!hasRetriedOnce) PlaybackFailureAction.RETRY_ONCE else PlaybackFailureAction.SOFT_FAILOVER,
                statusCode = null,
                invalidateCache = false,
                penalizeServer = hasRetriedOnce,
                userMessage = "No se pudo reproducir el stream actual.",
                technicalReason = errorCodeName,
            )
        }
    }

    fun classifyPlaybackException(
        error: PlaybackException,
        isOnline: Boolean,
        hasRetriedOnce: Boolean,
    ): ClassifiedPlaybackFailure {
        val httpStatus = extractHttpStatusCode(error)
        return classifyExoPlayerError(
            errorCode = error.errorCode,
            errorCodeName = error.errorCodeName,
            httpStatusCode = httpStatus,
            isOnline = isOnline,
            hasRetriedOnce = hasRetriedOnce,
        )
    }

    fun classifyHttpStatus(
        statusCode: Int,
        sourceLabel: String = "HTTP $statusCode",
        hasRetriedOnce: Boolean = true,
    ): ClassifiedPlaybackFailure = when (statusCode) {
        404, 410 -> ClassifiedPlaybackFailure(
            kind = PlaybackFailureKind.NOT_FOUND_OR_GONE,
            action = PlaybackFailureAction.HARD_FAILOVER,
            statusCode = statusCode,
            invalidateCache = true,
            penalizeServer = true,
            userMessage = "El episodio no está disponible en este servidor (HTTP $statusCode).",
            technicalReason = "$sourceLabel HTTP $statusCode",
        )
        401, 403, 429 -> ClassifiedPlaybackFailure(
            kind = PlaybackFailureKind.ACCESS_DENIED_OR_RATE_LIMIT,
            action = PlaybackFailureAction.SOFT_FAILOVER,
            statusCode = statusCode,
            invalidateCache = false,
            penalizeServer = true,
            userMessage = "El servidor rechazó o limitó la solicitud (HTTP $statusCode).",
            technicalReason = "$sourceLabel HTTP $statusCode",
        )
        408 -> ClassifiedPlaybackFailure(
            kind = PlaybackFailureKind.TIMEOUT,
            action = if (!hasRetriedOnce) PlaybackFailureAction.RETRY_ONCE else PlaybackFailureAction.SOFT_FAILOVER,
            statusCode = 408,
            invalidateCache = false,
            penalizeServer = hasRetriedOnce,
            userMessage = "Tiempo de espera agotado en el servidor.",
            technicalReason = "$sourceLabel HTTP 408",
        )
        in 500..599 -> ClassifiedPlaybackFailure(
            kind = PlaybackFailureKind.SERVER_ERROR,
            action = if (!hasRetriedOnce) PlaybackFailureAction.RETRY_ONCE else PlaybackFailureAction.SOFT_FAILOVER,
            statusCode = statusCode,
            invalidateCache = false,
            penalizeServer = hasRetriedOnce,
            userMessage = "El servidor experimentó un error temporal (HTTP $statusCode).",
            technicalReason = "$sourceLabel HTTP $statusCode",
        )
        else -> ClassifiedPlaybackFailure(
            kind = PlaybackFailureKind.NETWORK_ERROR,
            action = PlaybackFailureAction.SOFT_FAILOVER,
            statusCode = statusCode,
            invalidateCache = false,
            penalizeServer = true,
            userMessage = "Error de respuesta del servidor (HTTP $statusCode).",
            technicalReason = "$sourceLabel HTTP $statusCode",
        )
    }

    fun extractHttpStatusCode(throwable: Throwable?): Int? {
        var cursor: Throwable? = throwable
        var depth = 0
        while (cursor != null && depth < 12) {
            if (cursor is HttpDataSource.InvalidResponseCodeException) {
                return cursor.responseCode
            }
            cursor = cursor.cause
            depth++
        }
        return null
    }
}
