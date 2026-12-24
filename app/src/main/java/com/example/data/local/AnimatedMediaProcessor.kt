package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.example.core.concurrency.AppDispatchers
import com.example.core.media.ProfileMediaFormatUtils
import com.example.core.media.ProfileMediaLimits
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class AnimatedSourceKind(val label: String) {
    GIF("GIF"),
    WEBP("WebP animado"),
    HEIF("HEIF animado"),
    APNG("APNG"),
    VIDEO("Video → WebP animado"),
}

data class AnimatedMediaMetadata(
    val sourceUri: Uri,
    val sourceKind: AnimatedSourceKind,
    val mimeType: String,
    val rawBytes: ByteArray?,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val rawSizeBytes: Long,
    val frameCount: Int,
) {
    val isTrimmable: Boolean
        get() = durationMs > ProfileMediaLimits.MAX_ANIMATED_IMAGE_DURATION_MS
}

data class EncodedAnimatedMedia(
    val dataUri: String,
    val mimeType: String,
    val rawBytesSize: Int,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val frameCount: Int,
    val keptOriginal: Boolean,
    val summaryNote: String,
)

/**
 * Multi-format animated image & short-video compressor for Avatars, Frames, and animated Banners.
 * Supports GIF, Animated WebP, Animated HEIF/HEIC, APNG (pass-through when within budget),
 * and MP4/WebM/MOV clips converted into compact Animated WebP with full alpha support for frames.
 */
object AnimatedMediaProcessor {

    private const val MAX_INPUT_BYTES = 18 * 1024 * 1024 // 18 MB safety cap
    private const val MAX_DECODE_SIDE_PX = 2048
    private const val MAX_DECODE_PIXELS = 2048L * 2048L

    private data class CompressionStep(
        val sidePx: Int,
        val fps: Int,
        val qualities: List<Int>,
    )

    private val avatarLadder = listOf(
        CompressionStep(sidePx = 192, fps = 12, qualities = listOf(76, 62, 48)),
        CompressionStep(sidePx = 160, fps = 10, qualities = listOf(70, 56, 42)),
        CompressionStep(sidePx = 136, fps = 9, qualities = listOf(64, 50, 38)),
        CompressionStep(sidePx = 112, fps = 8, qualities = listOf(58, 44, 32)),
        CompressionStep(sidePx = 96, fps = 6, qualities = listOf(52, 38, 28)),
    )

    private val frameLadder = listOf(
        CompressionStep(sidePx = 192, fps = 12, qualities = listOf(80, 66, 52)),
        CompressionStep(sidePx = 160, fps = 10, qualities = listOf(72, 58, 44)),
        CompressionStep(sidePx = 136, fps = 9, qualities = listOf(66, 52, 38)),
        CompressionStep(sidePx = 112, fps = 8, qualities = listOf(58, 44, 32)),
        CompressionStep(sidePx = 96, fps = 6, qualities = listOf(52, 38, 28)),
    )

    private val bannerLadder = listOf(
        CompressionStep(sidePx = 420, fps = 12, qualities = listOf(72, 58, 44)),
        CompressionStep(sidePx = 360, fps = 10, qualities = listOf(66, 52, 38)),
        CompressionStep(sidePx = 300, fps = 8, qualities = listOf(58, 44, 32)),
        CompressionStep(sidePx = 240, fps = 7, qualities = listOf(52, 38, 28)),
    )

    suspend fun inspectAnimatedOrVideo(
        context: Context,
        uri: Uri,
    ): Result<AnimatedMediaMetadata?> = withContext(AppDispatchers.io) {
        runCatching {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri)?.trim()?.lowercase().orEmpty()

            if (ProfileMediaFormatUtils.isVideoMime(detectedMime)) {
                return@runCatching inspectVideoAsAnimated(context, uri, detectedMime)
            }

            val bytes = readBytesLimited(context, uri, MAX_INPUT_BYTES)
                ?: error("No se pudo leer el archivo multimedia seleccionado.")

            if (bytes.isEmpty()) error("El archivo seleccionado está vacío.")

            // Check actual container animation headers (handles wrong/generic MIME from file pickers)
            val isGif = bytes.size >= 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
            val isWebp = bytes.size >= 16 && bytes[0] == 'R'.code.toByte() && bytes[8] == 'W'.code.toByte()
            val isPng = bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()
            val isHeif = detectedMime.contains("heif") || detectedMime.contains("heic")

            val animated = ProfileMediaFormatUtils.hasAnimationHeader(bytes) ||
                (isHeif && isHeifAnimated(bytes))

            if (!animated) {
                return@runCatching null // Let static image pipeline handle it
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

            when {
                isGif -> {
                    val gifInfo = inspectGif(bytes)
                    AnimatedMediaMetadata(
                        sourceUri = uri,
                        sourceKind = AnimatedSourceKind.GIF,
                        mimeType = "image/gif",
                        rawBytes = bytes,
                        width = bounds.outWidth.coerceAtLeast(gifInfo.width).coerceAtLeast(1),
                        height = bounds.outHeight.coerceAtLeast(gifInfo.height).coerceAtLeast(1),
                        durationMs = gifInfo.durationMs.toLong().coerceAtLeast(500L),
                        rawSizeBytes = bytes.size.toLong(),
                        frameCount = gifInfo.frameCount.coerceAtLeast(2),
                    )
                }

                isWebp -> {
                    val webpInfo = AnimatedWebpEncoder.inspect(bytes)
                    AnimatedMediaMetadata(
                        sourceUri = uri,
                        sourceKind = AnimatedSourceKind.WEBP,
                        mimeType = "image/webp",
                        rawBytes = bytes,
                        width = webpInfo?.width ?: bounds.outWidth.coerceAtLeast(1),
                        height = webpInfo?.height ?: bounds.outHeight.coerceAtLeast(1),
                        durationMs = (webpInfo?.totalDurationMs ?: 2_000).toLong(),
                        rawSizeBytes = bytes.size.toLong(),
                        frameCount = webpInfo?.frameCount ?: 2,
                    )
                }

                isPng -> AnimatedMediaMetadata(
                    sourceUri = uri,
                    sourceKind = AnimatedSourceKind.APNG,
                    mimeType = "image/apng",
                    rawBytes = bytes,
                    width = bounds.outWidth.coerceAtLeast(1),
                    height = bounds.outHeight.coerceAtLeast(1),
                    durationMs = 3_000L,
                    rawSizeBytes = bytes.size.toLong(),
                    frameCount = 2,
                )

                else -> AnimatedMediaMetadata(
                    sourceUri = uri,
                    sourceKind = AnimatedSourceKind.HEIF,
                    mimeType = if (detectedMime.contains("heic")) "image/heic" else "image/heif",
                    rawBytes = bytes,
                    width = bounds.outWidth.coerceAtLeast(1),
                    height = bounds.outHeight.coerceAtLeast(1),
                    durationMs = 3_000L,
                    rawSizeBytes = bytes.size.toLong(),
                    frameCount = 2,
                )
            }
        }
    }

    suspend fun compressAnimatedMedia(
        context: Context,
        metadata: AnimatedMediaMetadata,
        kind: ProfileImageKind,
        alignX: Float = 0f,
        alignY: Float = 0f,
        zoom: Float = 1f,
        trimStartMs: Long = 0L,
        trimDurationMs: Long = ProfileMediaLimits.MAX_ANIMATED_IMAGE_DURATION_MS,
        onProgress: ((Float, String) -> Unit)? = null,
    ): Result<EncodedAnimatedMedia> = withContext(AppDispatchers.io) {
        runCatching {
            val maxChars = when (kind) {
                ProfileImageKind.AVATAR -> ProfileMediaLimits.MAX_AVATAR_DATA_URI_CHARS
                ProfileImageKind.FRAME -> ProfileMediaLimits.MAX_FRAME_DATA_URI_CHARS
                ProfileImageKind.BANNER -> ProfileMediaLimits.MAX_BANNER_IMAGE_DATA_URI_CHARS
            }
            val maxAllowedDurationMs = ProfileMediaLimits.maxDurationMsFor(
                isBanner = kind == ProfileImageKind.BANNER,
                isVideo = metadata.sourceKind == AnimatedSourceKind.VIDEO,
            )
            val clampedDurationMs = trimDurationMs.coerceIn(500L, maxAllowedDurationMs)
            val safeTrimStartMs = trimStartMs.coerceIn(0L, (metadata.durationMs - 500L).coerceAtLeast(0L))

            val raw = metadata.rawBytes
            val wantsCustomCrop = zoom > 1.03f || kotlin.math.abs(alignX) > 0.05f || kotlin.math.abs(alignY) > 0.05f

            // Instant lossless pass-through when the original animated file already fits Firestore limits
            if (raw != null &&
                metadata.sourceKind != AnimatedSourceKind.VIDEO &&
                metadata.durationMs <= maxAllowedDurationMs &&
                (!wantsCustomCrop || kind.preserveAlpha)
            ) {
                val directUri = "data:${metadata.mimeType};base64,${Base64.encodeToString(raw, Base64.NO_WRAP)}"
                if (directUri.length <= maxChars) {
                    onProgress?.invoke(1f, "Archivo ya optimizado")
                    return@runCatching EncodedAnimatedMedia(
                        dataUri = directUri,
                        mimeType = metadata.mimeType,
                        rawBytesSize = raw.size,
                        width = metadata.width,
                        height = metadata.height,
                        durationMs = metadata.durationMs,
                        frameCount = metadata.frameCount,
                        keptOriginal = true,
                        summaryNote = "Original ${metadata.sourceKind.label} conservado (${ProfileMediaFormatUtils.formatByteSize(raw.size.toLong())}).",
                    )
                }
            }

            // HEIF / APNG larger than Firestore cap cannot be frame-stepped natively on all APIs without third-party native libs.
            if (metadata.sourceKind == AnimatedSourceKind.APNG || metadata.sourceKind == AnimatedSourceKind.HEIF) {
                val bannerVideoSec = ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS / 1000L
                val maxClipSec = if (kind == ProfileImageKind.BANNER) bannerVideoSec else ProfileMediaLimits.MAX_ANIMATED_IMAGE_DURATION_MS / 1000L
                error("El archivo ${metadata.sourceKind.label} supera el límite de Firestore tras codificar. Usa GIF, WebP animado o un clip MP4/WebM de hasta $maxClipSec s para comprimirlo automáticamente.")
            }

            val ladder = when (kind) {
                ProfileImageKind.AVATAR -> avatarLadder
                ProfileImageKind.FRAME -> frameLadder
                ProfileImageKind.BANNER -> bannerLadder
            }

            val aspectRatio = if (kind == ProfileImageKind.BANNER) 2f else 1f
            val totalPasses = ladder.size
            val maxFramesCap = if (clampedDurationMs > ProfileMediaLimits.MAX_ANIMATED_IMAGE_DURATION_MS) 72 else 48

            ladder.forEachIndexed { idx, step ->
                val outW = step.sidePx
                val outH = (step.sidePx / aspectRatio).roundToInt().coerceAtLeast(48)
                val targetFrames = ((clampedDurationMs / 1000f) * step.fps).roundToInt().coerceIn(4, maxFramesCap)
                val stepProgressBase = idx.toFloat() / totalPasses.toFloat()
                onProgress?.invoke(
                    stepProgressBase.coerceIn(0.05f, 0.9f),
                    "Comprimiendo a ${outW}×${outH} @ ${step.fps} fps…",
                )

                val sampledFrames = when (metadata.sourceKind) {
                    AnimatedSourceKind.GIF -> sampleGifFrames(
                        gifBytes = requireNotNull(raw),
                        outW = outW,
                        outH = outH,
                        preserveAlpha = kind.preserveAlpha,
                        alignX = alignX,
                        alignY = alignY,
                        zoom = zoom,
                        startMs = safeTrimStartMs.toInt(),
                        durationMs = clampedDurationMs.toInt(),
                        targetFrameCount = targetFrames,
                    )

                    AnimatedSourceKind.WEBP -> sampleAnimatedWebpFrames(
                        webpBytes = requireNotNull(raw),
                        outW = outW,
                        outH = outH,
                        preserveAlpha = kind.preserveAlpha,
                        alignX = alignX,
                        alignY = alignY,
                        zoom = zoom,
                        startMs = safeTrimStartMs.toInt(),
                        maxDurationMs = clampedDurationMs.toInt(),
                        targetFrameCount = targetFrames,
                    )

                    AnimatedSourceKind.VIDEO -> sampleVideoFrames(
                        context = context,
                        uri = metadata.sourceUri,
                        outW = outW,
                        outH = outH,
                        preserveAlpha = kind.preserveAlpha,
                        alignX = alignX,
                        alignY = alignY,
                        zoom = zoom,
                        startMs = safeTrimStartMs,
                        durationMs = clampedDurationMs,
                        targetFrameCount = targetFrames,
                    )

                    else -> emptyList()
                }

                if (sampledFrames.isEmpty()) return@forEachIndexed

                try {
                    for (q in step.qualities) {
                        val webpBytes = AnimatedWebpEncoder.encode(
                            frames = sampledFrames,
                            canvasWidth = outW,
                            canvasHeight = outH,
                            quality = q,
                            preserveAlpha = kind.preserveAlpha,
                        )
                        val candidate = "data:image/webp;base64,${Base64.encodeToString(webpBytes, Base64.NO_WRAP)}"
                        if (candidate.length <= maxChars) {
                            onProgress?.invoke(1f, "WebP animado listo")
                            return@runCatching EncodedAnimatedMedia(
                                dataUri = candidate,
                                mimeType = "image/webp",
                                rawBytesSize = webpBytes.size,
                                width = outW,
                                height = outH,
                                durationMs = clampedDurationMs,
                                frameCount = sampledFrames.size,
                                keptOriginal = false,
                                summaryNote = "WebP animado ${outW}×${outH} • ${sampledFrames.size} fps/fotogramas • ${ProfileMediaFormatUtils.formatByteSize(webpBytes.size.toLong())} (calidad $q).",
                            )
                        }
                    }
                } finally {
                    sampledFrames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                }
            }

            error("No se pudo comprimir la animación por debajo de ${ProfileMediaFormatUtils.formatByteSize(maxChars * 3L / 4L)}. Prueba recortando a menos segundos.")
        }
    }

    private fun inspectVideoAsAnimated(
        context: Context,
        uri: Uri,
        mimeType: String,
    ): AnimatedMediaMetadata {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(500L) ?: 3_000L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 320
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 320
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val isRotated = rot == 90 || rot == 270
            val width = if (isRotated) rawH else rawW
            val height = if (isRotated) rawW else rawH
            val fileSize = queryFileSize(context, uri)

            return AnimatedMediaMetadata(
                sourceUri = uri,
                sourceKind = AnimatedSourceKind.VIDEO,
                mimeType = mimeType.ifBlank { "video/mp4" },
                rawBytes = null,
                width = width.coerceAtLeast(1),
                height = height.coerceAtLeast(1),
                durationMs = durationMs,
                rawSizeBytes = fileSize,
                frameCount = ((durationMs.coerceAtMost(ProfileMediaLimits.MAX_ANIMATED_IMAGE_DURATION_MS) / 1000f) * 10f).roundToInt().coerceAtLeast(4),
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun sampleVideoFrames(
        context: Context,
        uri: Uri,
        outW: Int,
        outH: Int,
        preserveAlpha: Boolean,
        alignX: Float,
        alignY: Float,
        zoom: Float,
        startMs: Long,
        durationMs: Long,
        targetFrameCount: Int,
    ): List<AnimatedFrame> {
        val retriever = MediaMetadataRetriever()
        val frames = ArrayList<AnimatedFrame>(targetFrameCount)
        try {
            retriever.setDataSource(context, uri)
            val perFrameMs = (durationMs.toFloat() / targetFrameCount.toFloat()).roundToInt().coerceAtLeast(50)
            for (i in 0 until targetFrameCount) {
                val timeUs = (startMs + (i * perFrameMs)).coerceAtMost(startMs + durationMs - 20L) * 1000L
                val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        max(outW, outH) * 2,
                        max(outW, outH) * 2,
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                } ?: continue
                try {
                    val prepared = transformBitmap(raw, outW, outH, preserveAlpha, alignX, alignY, zoom)
                    frames.add(AnimatedFrame(bitmap = prepared, durationMs = perFrameMs))
                } finally {
                    if (!raw.isRecycled) raw.recycle()
                }
            }
        } finally {
            runCatching { retriever.release() }
        }
        return frames
    }

    @Suppress("DEPRECATION")
    private fun sampleGifFrames(
        gifBytes: ByteArray,
        outW: Int,
        outH: Int,
        preserveAlpha: Boolean,
        alignX: Float,
        alignY: Float,
        zoom: Float,
        startMs: Int,
        durationMs: Int,
        targetFrameCount: Int,
    ): List<AnimatedFrame> {
        val movie = Movie.decodeByteArray(gifBytes, 0, gifBytes.size) ?: return emptyList()
        val mw = movie.width().coerceAtLeast(1)
        val mh = movie.height().coerceAtLeast(1)
        if (mw > MAX_DECODE_SIDE_PX || mh > MAX_DECODE_SIDE_PX || mw.toLong() * mh.toLong() > MAX_DECODE_PIXELS) {
            return emptyList()
        }
        val totalDur = movie.duration().takeIf { it > 0 } ?: durationMs.coerceAtLeast(1000)
        val windowDur = min(durationMs, totalDur).coerceAtLeast(200)
        val perFrameMs = (windowDur.toFloat() / targetFrameCount.toFloat()).roundToInt().coerceAtLeast(50)

        val scratch = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888)
        val scratchCanvas = Canvas(scratch)
        val frames = ArrayList<AnimatedFrame>(targetFrameCount)
        try {
            for (i in 0 until targetFrameCount) {
                val t = (startMs + (i * perFrameMs)) % totalDur
                scratch.eraseColor(Color.TRANSPARENT)
                movie.setTime(t)
                movie.draw(scratchCanvas, 0f, 0f)
                val prepared = transformBitmap(scratch, outW, outH, preserveAlpha, alignX, alignY, zoom)
                frames.add(AnimatedFrame(bitmap = prepared, durationMs = perFrameMs))
            }
        } finally {
            scratch.recycle()
        }
        return frames
    }

    private fun sampleAnimatedWebpFrames(
        webpBytes: ByteArray,
        outW: Int,
        outH: Int,
        preserveAlpha: Boolean,
        alignX: Float,
        alignY: Float,
        zoom: Float,
        startMs: Int,
        maxDurationMs: Int,
        targetFrameCount: Int,
    ): List<AnimatedFrame> {
        return AnimatedWebpEncoder.decodeFrames(
            bytes = webpBytes,
            maxDurationMs = maxDurationMs,
            maxSampleFrames = targetFrameCount,
            startMs = startMs,
        ) { fullFrame ->
            transformBitmap(fullFrame, outW, outH, preserveAlpha, alignX, alignY, zoom)
        }
    }

    private fun transformBitmap(
        source: Bitmap,
        outW: Int,
        outH: Int,
        preserveAlpha: Boolean,
        alignX: Float,
        alignY: Float,
        zoom: Float,
    ): Bitmap {
        if (preserveAlpha) {
            // Fit inside transparent square/rect so frames never clip corners
            val scale = min(outW.toFloat() / source.width.toFloat(), outH.toFloat() / source.height.toFloat())
            val drawW = (source.width * scale).roundToInt().coerceAtLeast(1)
            val drawH = (source.height * scale).roundToInt().coerceAtLeast(1)
            val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val scaled = Bitmap.createScaledBitmap(source, drawW, drawH, true)
            try {
                canvas.drawBitmap(scaled, (outW - drawW) / 2f, (outH - drawH) / 2f, null)
            } finally {
                if (scaled !== source) scaled.recycle()
            }
            return out
        }

        val targetRatio = outW.toFloat() / outH.toFloat()
        val srcRatio = source.width.toFloat() / source.height.toFloat()
        val baseCropW: Float
        val baseCropH: Float
        if (srcRatio > targetRatio) {
            baseCropH = source.height.toFloat()
            baseCropW = min(source.width.toFloat(), baseCropH * targetRatio)
        } else {
            baseCropW = source.width.toFloat()
            baseCropH = min(source.height.toFloat(), baseCropW / targetRatio)
        }

        val safeZoom = zoom.coerceIn(1f, 3f)
        val cropW = (baseCropW / safeZoom).roundToInt().coerceIn(1, source.width)
        val cropH = (baseCropH / safeZoom).roundToInt().coerceIn(1, source.height)
        val biasX = (alignX.coerceIn(-1f, 1f) + 1f) * 0.5f
        val biasY = (alignY.coerceIn(-1f, 1f) + 1f) * 0.5f
        val maxX = (source.width - cropW).coerceAtLeast(0)
        val maxY = (source.height - cropH).coerceAtLeast(0)
        val cropX = (maxX * biasX).roundToInt().coerceIn(0, maxX)
        val cropY = (maxY * biasY).roundToInt().coerceIn(0, maxY)

        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, outW, outH, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun isHeifAnimated(bytes: ByteArray): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return runCatching {
            val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
            val drawable = ImageDecoder.decodeDrawable(source)
            drawable is AnimatedImageDrawable
        }.getOrDefault(false)
    }

    private data class GifInfo(val width: Int, val height: Int, val frameCount: Int, val durationMs: Int)

    private fun inspectGif(bytes: ByteArray): GifInfo {
        if (bytes.size < 14) return GifInfo(1, 1, 0, 0)
        val w = (bytes[6].toInt() and 0xFF) or ((bytes[7].toInt() and 0xFF) shl 8)
        val h = (bytes[8].toInt() and 0xFF) or ((bytes[9].toInt() and 0xFF) shl 8)
        val packed = bytes[10].toInt() and 0xFF
        var pos = 13
        if ((packed and 0x80) != 0) {
            pos += 3 * (1 shl ((packed and 0x07) + 1))
        }
        var frames = 0
        var totalDelayMs = 0
        var lastDelayMs = 100

        while (pos < bytes.size) {
            val id = bytes[pos].toInt() and 0xFF
            when (id) {
                0x21 -> {
                    if (pos + 2 >= bytes.size) break
                    val label = bytes[pos + 1].toInt() and 0xFF
                    if (label == 0xF9 && pos + 6 < bytes.size && (bytes[pos + 2].toInt() and 0xFF) == 4) {
                        val cs = (bytes[pos + 4].toInt() and 0xFF) or ((bytes[pos + 5].toInt() and 0xFF) shl 8)
                        lastDelayMs = (cs * 10).coerceAtLeast(20)
                        pos += 8 // header (2) + blockSize (1) + data (4) + terminator (1)
                    } else {
                        pos += 2
                        pos = skipSubBlocks(bytes, pos)
                    }
                }
                0x2C -> {
                    if (pos + 10 >= bytes.size) break
                    val imgPacked = bytes[pos + 9].toInt() and 0xFF
                    pos += 10
                    if ((imgPacked and 0x80) != 0) {
                        pos += 3 * (1 shl ((imgPacked and 0x07) + 1))
                    }
                    if (pos >= bytes.size) break
                    pos++
                    pos = skipSubBlocks(bytes, pos)
                    frames++
                    totalDelayMs += lastDelayMs
                    lastDelayMs = 100
                }
                0x3B -> break
                else -> break
            }
        }
        return GifInfo(width = w, height = h, frameCount = frames, durationMs = totalDelayMs)
    }

    private fun skipSubBlocks(bytes: ByteArray, start: Int): Int {
        var pos = start
        while (pos < bytes.size) {
            val len = bytes[pos].toInt() and 0xFF
            pos++
            if (len == 0) return pos
            pos += len
        }
        return pos
    }

    private fun readBytesLimited(context: Context, uri: Uri, maxBytes: Int): ByteArray? {
        return context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    error("El archivo excede el máximo de ${ProfileMediaFormatUtils.formatByteSize(maxBytes.toLong())}.")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun queryFileSize(context: Context, uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)
}
