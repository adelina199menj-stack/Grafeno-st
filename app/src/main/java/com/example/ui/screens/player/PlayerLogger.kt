package com.example.ui.screens.player

import android.util.Log
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Logger estructurado para diagnóstico del reproductor.
 * Redacta automáticamente query strings, fragmentos, tokens y nunca registra cabeceras ni cookies.
 */
object PlayerLogger {
    private const val TAG = "GrafenoPlayer"

    /** Sink reemplazable en pruebas unitarias para verificar eventos y redacción sin depender de Logcat. */
    @Volatile
    var sink: ((level: Int, tag: String, message: String) -> Unit)? = null

    fun redactUrl(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return "<empty>"
        val parsed = trimmed.toHttpUrlOrNull() ?: return "<invalid-url>"
        val path = parsed.encodedPath.take(120)
        return "${parsed.scheme}://${parsed.host}$path"
    }

    fun redactHeaders(headers: Map<String, String>): String {
        if (headers.isEmpty()) return "[]"
        return headers.keys
            .filterNot { it.equals("Cookie", ignoreCase = true) || it.equals("Authorization", ignoreCase = true) }
            .sorted()
            .joinToString(prefix = "[", postfix = "]")
    }

    fun d(event: String, fields: Map<String, Any?> = emptyMap()) {
        emit(Log.DEBUG, formatEvent(event, fields))
    }

    fun i(event: String, fields: Map<String, Any?> = emptyMap()) {
        emit(Log.INFO, formatEvent(event, fields))
    }

    fun w(event: String, fields: Map<String, Any?> = emptyMap()) {
        emit(Log.WARN, formatEvent(event, fields))
    }

    fun e(event: String, fields: Map<String, Any?> = emptyMap(), throwable: Throwable? = null) {
        val base = formatEvent(event, fields)
        val detail = throwable?.let { " err=${it::class.java.simpleName}" }.orEmpty()
        emit(Log.ERROR, "$base$detail")
    }

    private fun formatEvent(event: String, fields: Map<String, Any?>): String {
        if (fields.isEmpty()) return "event=$event"
        return buildString {
            append("event=").append(event)
            fields.forEach { (key, value) ->
                val lower = key.lowercase()
                val safeValue = when {
                    lower.contains("cookie") || lower.contains("token") || lower.contains("authorization") -> "<redacted>"
                    lower.contains("url") -> redactUrl(value?.toString())
                    else -> value?.toString()?.replace('\n', ' ')?.take(160) ?: "null"
                }
                append(' ').append(key).append('=').append(safeValue)
            }
        }
    }

    private fun emit(level: Int, message: String) {
        val customSink = sink
        if (customSink != null) {
            customSink(level, TAG, message)
            return
        }
        runCatching {
            when (level) {
                Log.DEBUG -> Log.d(TAG, message)
                Log.INFO -> Log.i(TAG, message)
                Log.WARN -> Log.w(TAG, message)
                else -> Log.e(TAG, message)
            }
        }
    }
}
