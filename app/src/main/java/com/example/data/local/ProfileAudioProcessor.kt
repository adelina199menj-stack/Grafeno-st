package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.core.concurrency.AppDispatchers
import com.example.domain.model.BannerAudioConfig
import com.example.domain.model.BannerAudioSourceType
import kotlinx.coroutines.withContext

object ProfileAudioProcessor {
    const val MAX_AUDIO_BYTES = 240 * 1024
    const val MAX_AUDIO_DATA_URI_CHARS = 350_000

    suspend fun encodePickerUriToBannerAudio(
        context: Context,
        uri: Uri,
        volume: Float = 0.72f,
        loop: Boolean = true,
    ): Result<BannerAudioConfig> = withContext(AppDispatchers.io) {
        runCatching {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri)?.trim()?.lowercase().orEmpty()
            val cleanMime = when {
                detectedMime.startsWith("audio/") -> detectedMime
                else -> "audio/mpeg"
            }

            val rawTitle = queryDisplayName(context, uri)
                ?.substringBeforeLast('.')
                ?.trim()
                ?.take(60)
                ?.ifBlank { "Audio de banner" }
                ?: "Audio de banner"

            val bytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_AUDIO_BYTES) {
                        error("El archivo de audio excede el límite de 240 KB.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: error("No se pudo abrir el archivo de audio seleccionado.")

            if (bytes.isEmpty()) error("El archivo de audio está vacío.")

            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val dataUri = "data:$cleanMime;base64,$base64"
            if (dataUri.length > MAX_AUDIO_DATA_URI_CHARS) {
                error("El audio codificado excede el límite permitido en Firestore.")
            }

            BannerAudioConfig(
                sourceType = BannerAudioSourceType.DATA_URI,
                audioValue = dataUri,
                title = rawTitle,
                mimeType = cleanMime,
                volume = volume.coerceIn(0f, 1f),
                loop = loop,
            ).clamped()
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()
}
