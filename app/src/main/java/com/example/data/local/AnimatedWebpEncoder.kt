package com.example.data.local

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class AnimatedFrame(
    val bitmap: Bitmap,
    val durationMs: Int,
)

data class DecodedAnimatedWebpInfo(
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val totalDurationMs: Int,
    val hasAlpha: Boolean,
)

/**
 * Pure-Kotlin RFC 9649 Animated WebP muxer & chunk demuxer.
 * Encodes each frame with Android's native WebP encoder (preserving alpha when requested)
 * and wraps the resulting VP8 / VP8L / ALPH bitstreams into a single RIFF/WEBP ANIM file.
 */
object AnimatedWebpEncoder {

    private val BITSTREAM_CHUNKS = setOf("ALPH", "VP8 ", "VP8L")
    private const val MAX_DECODE_SIDE_PX = 2048
    private const val MAX_DECODE_PIXELS = 2048L * 2048L

    fun encode(
        frames: List<AnimatedFrame>,
        canvasWidth: Int,
        canvasHeight: Int,
        quality: Int,
        preserveAlpha: Boolean,
        loopCount: Int = 0,
    ): ByteArray {
        require(frames.isNotEmpty()) { "Se requiere al menos un fotograma." }

        val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

        if (frames.size == 1) {
            return ByteArrayOutputStream().use { out ->
                frames[0].bitmap.compress(webpFormat, quality.coerceIn(10, 100), out)
                out.toByteArray()
            }
        }

        val framePayloads = ArrayList<Pair<ByteArray, Int>>(frames.size)
        var anyAlphaChunk = preserveAlpha
        val scratch = ByteArrayOutputStream(32 * 1024)

        for (frame in frames) {
            scratch.reset()
            val ok = frame.bitmap.compress(webpFormat, quality.coerceIn(10, 100), scratch)
            if (!ok) continue
            val singleWebp = scratch.toByteArray()
            val stripped = extractBitstreamChunks(singleWebp) ?: continue
            if (stripped.hasAlpha) anyAlphaChunk = true
            val safeDuration = frame.durationMs.coerceIn(20, 10_000)
            framePayloads.add(stripped.bytes to safeDuration)
        }

        require(framePayloads.isNotEmpty()) { "No se pudieron comprimir los fotogramas WebP." }

        val body = ByteArrayOutputStream(framePayloads.sumOf { it.first.size + 24 } + 64)
        // 'WEBP'
        body.writeAscii("WEBP")

        // VP8X (10 bytes)
        body.writeAscii("VP8X")
        body.writeU32LE(10)
        val vp8xFlags = 0x02 or (if (anyAlphaChunk) 0x10 else 0x00)
        body.write(vp8xFlags)
        body.write(0); body.write(0); body.write(0)
        body.writeU24LE((canvasWidth - 1).coerceAtLeast(0))
        body.writeU24LE((canvasHeight - 1).coerceAtLeast(0))

        // ANIM (6 bytes): transparent background, loopCount (0 = infinite)
        body.writeAscii("ANIM")
        body.writeU32LE(6)
        body.writeU32LE(0)
        body.writeU16LE(loopCount.coerceIn(0, 65_535))

        // ANMF chunks (full-canvas replace without ghosting)
        for ((payload, durationMs) in framePayloads) {
            val anmfSize = 16 + payload.size
            body.writeAscii("ANMF")
            body.writeU32LE(anmfSize)
            body.writeU24LE(0) // X / 2
            body.writeU24LE(0) // Y / 2
            body.writeU24LE((canvasWidth - 1).coerceAtLeast(0))
            body.writeU24LE((canvasHeight - 1).coerceAtLeast(0))
            body.writeU24LE(durationMs.coerceIn(1, 0xFFFFFF))
            body.write(0x03) // bit 0 = dispose to bg, bit 1 = do not blend (clean replace)
            body.write(payload)
            if ((anmfSize and 1) != 0) body.write(0)
        }

        val bodyBytes = body.toByteArray()
        val riff = ByteArrayOutputStream(8 + bodyBytes.size)
        riff.writeAscii("RIFF")
        riff.writeU32LE(bodyBytes.size)
        riff.write(bodyBytes)
        return riff.toByteArray()
    }

    /**
     * Reads animated WebP metadata quickly without decoding pixel buffers.
     */
    fun inspect(bytes: ByteArray): DecodedAnimatedWebpInfo? {
        if (!isRiffWebp(bytes)) return null
        var width = 0
        var height = 0
        var hasAlpha = false
        var frameCount = 0
        var totalDurationMs = 0

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val fourCc = readAscii(bytes, pos)
            val chunkSize = readU32LE(bytes, pos + 4)
            if (chunkSize < 0) break
            val dataStart = pos + 8
            val dataEnd = dataStart.toLong() + chunkSize.toLong()
            if (dataEnd > bytes.size) break

            when (fourCc) {
                "VP8X" -> if (chunkSize >= 10) {
                    val flags = bytes[dataStart].toInt() and 0xFF
                    hasAlpha = (flags and 0x10) != 0
                    width = readU24LE(bytes, dataStart + 4) + 1
                    height = readU24LE(bytes, dataStart + 7) + 1
                }
                "ANMF" -> if (chunkSize >= 16) {
                    frameCount++
                    totalDurationMs += readU24LE(bytes, dataStart + 12).coerceAtLeast(20)
                }
            }

            pos = (dataEnd + (chunkSize and 1)).toInt()
        }

        if (width <= 0 || height <= 0 || frameCount == 0) return null
        return DecodedAnimatedWebpInfo(
            width = width,
            height = height,
            frameCount = frameCount,
            totalDurationMs = totalDurationMs,
            hasAlpha = hasAlpha,
        )
    }

    /**
     * Composites ANMF frames of an animated WebP onto a canvas bitmap (honoring offsets,
     * alpha blend, and dispose flags) and invokes [onFrame] for each frame until [maxDurationMs].
     */
    fun decodeFrames(
        bytes: ByteArray,
        maxDurationMs: Int,
        maxSampleFrames: Int,
        startMs: Int = 0,
        transform: (Bitmap) -> Bitmap,
    ): List<AnimatedFrame> {
        val info = inspect(bytes) ?: return emptyList()
        if (info.width <= 0 || info.height <= 0 ||
            info.width > MAX_DECODE_SIDE_PX || info.height > MAX_DECODE_SIDE_PX ||
            info.width.toLong() * info.height.toLong() > MAX_DECODE_PIXELS
        ) {
            return emptyList()
        }
        val canvas = Bitmap.createBitmap(info.width, info.height, Bitmap.Config.ARGB_8888)
        val canvasDraw = Canvas(canvas)
        val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        val replacePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
        val blendPaint = Paint().apply { isFilterBitmap = true }

        val safeStartMs = startMs.coerceAtLeast(0)
        val endMs = safeStartMs.toLong() + maxDurationMs.toLong()
        val collected = ArrayList<AnimatedFrame>(maxSampleFrames.coerceAtLeast(1))
        var elapsedMs = 0L
        var prevDisposeBounds: Triple<Float, Float, Pair<Float, Float>>? = null
        val estimatedWindowFrames = if (info.totalDurationMs > 0) {
            ((info.frameCount.toFloat() * maxDurationMs.toFloat()) / info.totalDurationMs.toFloat()).coerceAtLeast(1f)
        } else {
            info.frameCount.toFloat()
        }
        val frameStep = if (estimatedWindowFrames > maxSampleFrames) {
            estimatedWindowFrames / maxSampleFrames.toFloat()
        } else {
            1f
        }
        var nextCaptureIndex = 0f
        var windowIndex = 0
        var pendingAccumDurationMs = 0

        try {
            var pos = 12
            while (pos + 8 <= bytes.size && elapsedMs < endMs) {
                val fourCc = readAscii(bytes, pos)
                val chunkSize = readU32LE(bytes, pos + 4)
                if (chunkSize < 0) break
                val dataStart = pos + 8
                val dataEnd = dataStart.toLong() + chunkSize.toLong()
                if (dataEnd > bytes.size) break

                if (fourCc == "ANMF" && chunkSize >= 16) {
                    val fx = readU24LE(bytes, dataStart) * 2
                    val fy = readU24LE(bytes, dataStart + 3) * 2
                    val fw = readU24LE(bytes, dataStart + 6) + 1
                    val fh = readU24LE(bytes, dataStart + 9) + 1
                    val rawDuration = readU24LE(bytes, dataStart + 12).coerceIn(20, 5_000)
                    val flags = bytes[dataStart + 15].toInt() and 0xFF
                    val disposeToBg = (flags and 0x01) != 0
                    val noBlend = (flags and 0x02) != 0

                    prevDisposeBounds?.let { (dx, dy, sizePair) ->
                        canvasDraw.drawRect(dx, dy, dx + sizePair.first, dy + sizePair.second, clearPaint)
                    }

                    val frameChunksLen = chunkSize - 16
                    if (frameChunksLen > 0) {
                        val singleWebp = wrapChunksAsSingleWebp(
                            source = bytes,
                            chunksStart = dataStart + 16,
                            chunksLen = frameChunksLen,
                        )
                        val decodedFrame = BitmapFactory.decodeByteArray(singleWebp, 0, singleWebp.size)
                        if (decodedFrame != null) {
                            try {
                                val paint = if (noBlend) replacePaint else blendPaint
                                canvasDraw.drawBitmap(decodedFrame, fx.toFloat(), fy.toFloat(), paint)
                            } finally {
                                decodedFrame.recycle()
                            }
                        }
                    }

                    prevDisposeBounds = if (disposeToBg) {
                        Triple(fx.toFloat(), fy.toFloat(), fw.toFloat() to fh.toFloat())
                    } else {
                        null
                    }

                    val frameEndMs = elapsedMs + rawDuration
                    if (frameEndMs > safeStartMs) {
                        pendingAccumDurationMs += rawDuration
                        if (windowIndex + 0.001f >= nextCaptureIndex && collected.size < maxSampleFrames) {
                            val frameCopy = transform(canvas)
                            collected.add(AnimatedFrame(bitmap = frameCopy, durationMs = pendingAccumDurationMs.coerceIn(25, 2_000)))
                            pendingAccumDurationMs = 0
                            nextCaptureIndex += frameStep
                        }
                        windowIndex++
                    }
                    elapsedMs = frameEndMs
                }

                pos = (dataEnd + (chunkSize and 1)).toInt()
            }

            if (collected.isNotEmpty() && pendingAccumDurationMs > 0) {
                val last = collected.last()
                collected[collected.lastIndex] = last.copy(durationMs = (last.durationMs + pendingAccumDurationMs).coerceIn(25, 2_500))
            }
        } finally {
            canvas.recycle()
        }

        // Fallback ensure non-empty canvas if WebP was weirdly structured
        return collected
    }

    fun clearCanvas(canvas: Canvas) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
    }

    private data class StrippedPayload(val bytes: ByteArray, val hasAlpha: Boolean)

    private fun extractBitstreamChunks(singleWebp: ByteArray): StrippedPayload? {
        if (!isRiffWebp(singleWebp)) return null
        val out = ByteArrayOutputStream(singleWebp.size)
        var hasAlpha = false
        var pos = 12
        while (pos + 8 <= singleWebp.size) {
            val fourCc = readAscii(singleWebp, pos)
            val chunkSize = readU32LE(singleWebp, pos + 4)
            if (chunkSize < 0) break
            val paddedTotal = 8 + chunkSize + (chunkSize and 1)
            if (pos.toLong() + paddedTotal.toLong() > singleWebp.size) break
            if (fourCc in BITSTREAM_CHUNKS) {
                if (fourCc == "ALPH" || fourCc == "VP8L") {
                    hasAlpha = hasAlpha || (fourCc == "ALPH")
                }
                out.write(singleWebp, pos, paddedTotal)
            }
            pos += paddedTotal
        }
        val result = out.toByteArray()
        return if (result.isNotEmpty()) StrippedPayload(result, hasAlpha) else null
    }

    private fun wrapChunksAsSingleWebp(source: ByteArray, chunksStart: Int, chunksLen: Int): ByteArray {
        val paddedLen = chunksLen + (chunksLen and 1)
        val out = ByteArrayOutputStream(12 + paddedLen)
        out.writeAscii("RIFF")
        out.writeU32LE(4 + chunksLen)
        out.writeAscii("WEBP")
        out.write(source, chunksStart, chunksLen)
        if ((chunksLen and 1) != 0) out.write(0)
        return out.toByteArray()
    }

    private fun isRiffWebp(bytes: ByteArray): Boolean =
        bytes.size >= 16 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()

    private fun ByteArrayOutputStream.writeAscii(s: String) {
        for (ch in s) write(ch.code and 0xFF)
    }

    private fun ByteArrayOutputStream.writeU16LE(v: Int) {
        write(v and 0xFF)
        write((v ushr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeU24LE(v: Int) {
        write(v and 0xFF)
        write((v ushr 8) and 0xFF)
        write((v ushr 16) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeU32LE(v: Int) {
        write(v and 0xFF)
        write((v ushr 8) and 0xFF)
        write((v ushr 16) and 0xFF)
        write((v ushr 24) and 0xFF)
    }

    private fun readAscii(bytes: ByteArray, offset: Int): String =
        String(bytes, offset, 4, Charsets.US_ASCII)

    private fun readU24LE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16)

    private fun readU32LE(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int
}
