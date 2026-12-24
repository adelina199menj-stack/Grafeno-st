package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import com.example.core.concurrency.AppDispatchers
import com.example.core.media.ProfileMediaFormatUtils
import com.example.core.media.ProfileMediaLimits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.CoroutineContext
import kotlin.math.min
import kotlin.math.roundToInt

data class BannerVideoMetadata(
    val uri: Uri,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val hasAudio: Boolean,
    val rotationDeg: Int,
) {
    val isAlreadyCompactWebm: Boolean
        get() = mimeType.contains("webm", ignoreCase = true) &&
            durationMs <= ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS &&
            fileSizeBytes in 1L..ProfileMediaLimits.MAX_BANNER_VIDEO_RAW_BYTES.toLong()
}

data class EncodedBannerVideo(
    val dataUri: String,
    val rawBytesSize: Int,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val hasAudio: Boolean,
    val videoBitrateKbps: Int,
    val audioBitrateKbps: Int,
    val statusNote: String,
)

/**
 * Compresses user/admin banner videos (max 10s) into compact WebM (VP8 + optional Opus audio)
 * using Android MediaExtractor + MediaCodec + MediaMuxer(MUXER_OUTPUT_WEBM).
 * Uses multi-pass adaptive resolution, frame rate, and bitrate scaling to keep output
 * well under Firestore document limits without excessive blurriness.
 */
object BannerVideoProcessor {

    private const val MIME_VP8 = MediaFormat.MIMETYPE_VIDEO_VP8
    private const val MIME_OPUS = MediaFormat.MIMETYPE_AUDIO_OPUS
    private const val TIMEOUT_US = 10_000L
    private const val MAX_PASS_DURATION_MS = 45_000L
    private const val MAX_EMPTY_OUTPUT_SPINS = 600

    private data class VideoPass(
        val width: Int,
        val height: Int,
        val fps: Int,
        val audioBitrateBps: Int,
        val audioSampleRate: Int,
        val allowAudio: Boolean,
        val bitrateScale: Double = 1.0,
    )

    private val compressionLadder = listOf(
        VideoPass(width = 480, height = 240, fps = 16, audioBitrateBps = 28_000, audioSampleRate = 24_000, allowAudio = true),
        VideoPass(width = 416, height = 208, fps = 14, audioBitrateBps = 22_000, audioSampleRate = 16_000, allowAudio = true),
        VideoPass(width = 352, height = 176, fps = 12, audioBitrateBps = 16_000, audioSampleRate = 16_000, allowAudio = true),
        VideoPass(width = 320, height = 160, fps = 10, audioBitrateBps = 0, audioSampleRate = 0, allowAudio = false),
        // Extra safety pass for high-motion 8–10s clips so VBR overshoot still fits inside 380k chars
        VideoPass(width = 320, height = 160, fps = 8, audioBitrateBps = 0, audioSampleRate = 0, allowAudio = false, bitrateScale = 0.78),
    )

    suspend fun inspectVideo(context: Context, uri: Uri): Result<BannerVideoMetadata> = withContext(AppDispatchers.io) {
        runCatching {
            val mime = context.contentResolver.getType(uri)?.trim()?.lowercase().orEmpty()
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(300L)
                    ?: error("No se pudo leer la duración del video.")
                val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                if (rawW <= 0 || rawH <= 0) error("El archivo no contiene una pista de video válida.")
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)?.equals("yes", true) == true
                val swapped = rot == 90 || rot == 270
                val fileSize = queryFileSize(context, uri)

                BannerVideoMetadata(
                    uri = uri,
                    mimeType = mime.ifBlank { "video/mp4" },
                    width = if (swapped) rawH else rawW,
                    height = if (swapped) rawW else rawH,
                    durationMs = durationMs,
                    fileSizeBytes = fileSize,
                    hasAudio = hasAudio,
                    rotationDeg = rot,
                )
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    suspend fun loadTrimPreviewFrame(
        context: Context,
        uri: Uri,
        timeMs: Long,
        maxSidePx: Int = 720,
    ): Bitmap? = withContext(AppDispatchers.io) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val timeUs = timeMs.coerceAtLeast(0L) * 1000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxSidePx,
                    maxSidePx,
                )
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun compressToWebmBanner(
        context: Context,
        metadata: BannerVideoMetadata,
        trimStartMs: Long,
        trimDurationMs: Long,
        includeAudio: Boolean,
        alignX: Float = 0f,
        alignY: Float = 0f,
        zoom: Float = 1f,
        onProgress: ((Float, String) -> Unit)? = null,
    ): Result<EncodedBannerVideo> = withContext(AppDispatchers.io) {
        runCatching {
            val safeDurationMs = trimDurationMs.coerceIn(500L, ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS)
            val safeStartMs = trimStartMs.coerceIn(0L, (metadata.durationMs - 500L).coerceAtLeast(0L))
            val actualDurationMs = min(safeDurationMs, (metadata.durationMs - safeStartMs).coerceAtLeast(500L))
            val durationSec = (actualDurationMs / 1000.0).coerceAtLeast(0.5)

            val wantsCustomFraming = zoom > 1.03f || kotlin.math.abs(alignX) > 0.05f || kotlin.math.abs(alignY) > 0.05f
            val wantsPassThrough = metadata.isAlreadyCompactWebm &&
                safeStartMs == 0L &&
                !wantsCustomFraming &&
                (!metadata.hasAudio || includeAudio)

            if (wantsPassThrough) {
                val raw = readBytesIfSmall(context, metadata.uri, ProfileMediaLimits.MAX_BANNER_VIDEO_RAW_BYTES)
                if (raw != null) {
                    val dataUri = "data:video/webm;base64,${Base64.encodeToString(raw, Base64.NO_WRAP)}"
                    if (dataUri.length <= ProfileMediaLimits.MAX_BANNER_VIDEO_DATA_URI_CHARS) {
                        onProgress?.invoke(1f, "WebM ya optimizado")
                        return@runCatching EncodedBannerVideo(
                            dataUri = dataUri,
                            rawBytesSize = raw.size,
                            durationMs = metadata.durationMs,
                            width = metadata.width,
                            height = metadata.height,
                            fps = 0,
                            hasAudio = metadata.hasAudio,
                            videoBitrateKbps = ((raw.size * 8L) / durationSec / 1000.0).roundToInt(),
                            audioBitrateKbps = 0,
                            statusNote = "WebM original conservado (${ProfileMediaFormatUtils.formatByteSize(raw.size.toLong())}).",
                        )
                    }
                }
            }

            if (!hasEncoderForMime(MIME_VP8)) {
                error("Este dispositivo no tiene un codificador de video WebM (VP8) disponible.")
            }

            val callerContext = currentCoroutineContext()
            val opusSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasEncoderForMime(MIME_OPUS)
            val targetRawBudgetBytes = (ProfileMediaLimits.MAX_BANNER_VIDEO_RAW_BYTES * 0.96).toInt()
            val cacheDir = File(context.cacheDir, "banner_video_transcode").apply { mkdirs() }
            var lastError: Throwable? = null

            compressionLadder.forEachIndexed { passIdx, pass ->
                callerContext.ensureActive()
                val tryAudio = includeAudio && metadata.hasAudio && pass.allowAudio && opusSupported
                val audioBps = if (tryAudio) pass.audioBitrateBps else 0
                val totalBps = ((targetRawBudgetBytes * 8.0) / durationSec).toInt()
                // Reserve ~12% container overhead for WebM EBML clusters & timestamps
                val videoBps = ((totalBps * 0.88 * pass.bitrateScale).toInt() - audioBps).coerceIn(85_000, 480_000)

                val outFile = File(cacheDir, "banner_pass_${System.currentTimeMillis()}_$passIdx.webm")
                try {
                    val label = if (tryAudio) {
                        "Codificando WebM ${pass.width}×${pass.height} @ ${pass.fps} fps (video + audio)…"
                    } else {
                        "Codificando WebM ${pass.width}×${pass.height} @ ${pass.fps} fps…"
                    }
                    onProgress?.invoke(
                        (passIdx.toFloat() / compressionLadder.size.toFloat()).coerceIn(0.05f, 0.85f),
                        label,
                    )

                    val encodedHasAudio = transcodeSinglePass(
                        context = context,
                        uri = metadata.uri,
                        outputFile = outFile,
                        startMs = safeStartMs,
                        durationMs = actualDurationMs,
                        outW = pass.width,
                        outH = pass.height,
                        fps = pass.fps,
                        videoBitrateBps = videoBps,
                        includeAudio = tryAudio,
                        audioBitrateBps = audioBps,
                        audioSampleRate = pass.audioSampleRate,
                        alignX = alignX,
                        alignY = alignY,
                        zoom = zoom,
                        coroutineContext = callerContext,
                    )

                    val bytes = if (outFile.exists()) outFile.readBytes() else ByteArray(0)
                    if (bytes.isNotEmpty()) {
                        val candidate = "data:video/webm;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
                        if (candidate.length <= ProfileMediaLimits.MAX_BANNER_VIDEO_DATA_URI_CHARS) {
                            onProgress?.invoke(1f, "WebM listo")
                            val audioNote = when {
                                encodedHasAudio -> "audio Opus ${(audioBps / 1000)} kbps"
                                includeAudio && metadata.hasAudio && !opusSupported -> "sin audio (codec Opus no disponible en este Android)"
                                includeAudio && metadata.hasAudio -> "sin audio para respetar el tamaño máximo"
                                else -> "sin audio"
                            }
                            return@runCatching EncodedBannerVideo(
                                dataUri = candidate,
                                rawBytesSize = bytes.size,
                                durationMs = actualDurationMs,
                                width = pass.width,
                                height = pass.height,
                                fps = pass.fps,
                                hasAudio = encodedHasAudio,
                                videoBitrateKbps = videoBps / 1000,
                                audioBitrateKbps = if (encodedHasAudio) audioBps / 1000 else 0,
                                statusNote = "WebM ${pass.width}×${pass.height} • ${pass.fps} fps • ${ProfileMediaFormatUtils.formatByteSize(bytes.size.toLong())} • $audioNote.",
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    lastError = t
                } finally {
                    runCatching { if (outFile.exists()) outFile.delete() }
                }
            }

            error(
                lastError?.localizedMessage
                    ?: "No se pudo comprimir el video por debajo de ${ProfileMediaFormatUtils.formatByteSize(ProfileMediaLimits.MAX_BANNER_VIDEO_RAW_BYTES.toLong())}. Intenta recortar a menos segundos.",
            )
        }
    }

    private fun transcodeSinglePass(
        context: Context,
        uri: Uri,
        outputFile: File,
        startMs: Long,
        durationMs: Long,
        outW: Int,
        outH: Int,
        fps: Int,
        videoBitrateBps: Int,
        includeAudio: Boolean,
        audioBitrateBps: Int,
        audioSampleRate: Int,
        alignX: Float,
        alignY: Float,
        zoom: Float,
        coroutineContext: CoroutineContext,
    ): Boolean {
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM)
        var muxerStarted = false
        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var audioSamplesReady: List<EncodedAudioSample> = emptyList()
        var addedAudioTrack = -1
        var addedVideoTrack = -1
        var audioTrackFormat: MediaFormat? = null

        try {
            // 1. Pre-encode audio samples first (10s mono Opus is tiny in RAM: < 40 KB)
            //    so we know exact MediaFormat (OpusHead CSD) before starting MediaMuxer.
            if (includeAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val pcmResult = decodeAndResampleAudioToMonoPcm(
                        context = context,
                        uri = uri,
                        startMs = startMs,
                        durationMs = durationMs,
                        targetSampleRate = audioSampleRate,
                        coroutineContext = coroutineContext,
                    )
                    if (pcmResult != null && pcmResult.isNotEmpty()) {
                        val encResult = encodeMonoPcmToOpus(
                            pcm = pcmResult,
                            sampleRate = audioSampleRate,
                            bitrateBps = audioBitrateBps,
                            coroutineContext = coroutineContext,
                        )
                        if (encResult != null && encResult.samples.isNotEmpty()) {
                            audioTrackFormat = encResult.format
                            audioSamplesReady = encResult.samples
                        }
                    }
                }
            }

            // 2. Configure VP8 encoder using flexible YUV420 Image planes
            val vFormat = MediaFormat.createVideoFormat(MIME_VP8, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, videoBitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                }
            }

            val vp8Encoder = MediaCodec.createEncoderByType(MIME_VP8)
            videoEncoder = vp8Encoder
            vp8Encoder.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            vp8Encoder.start()

            val retriever = MediaMetadataRetriever()
            val argbBuffer = IntArray(outW * outH)
            val bufferInfo = MediaCodec.BufferInfo()
            val maxFrameCap = ((ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS / 1000.0) * fps)
                .roundToInt()
                .coerceAtLeast(16)
            val frameCount = ((durationMs / 1000.0) * fps).roundToInt().coerceIn(4, maxFrameCap)
            val frameDurationUs = (1_000_000L / fps.toLong()).coerceAtLeast(16_666L)
            var lastWrittenVideoPtsUs = -1L

            try {
                retriever.setDataSource(context, uri)

                var videoInputDone = false
                var videoOutputDone = false
                var nextFrameIdx = 0
                var hasValidFrame = false
                val passStartMs = System.currentTimeMillis()
                var emptyOutSpins = 0

                while (!videoOutputDone) {
                    coroutineContext.ensureActive()
                    if (System.currentTimeMillis() - passStartMs > MAX_PASS_DURATION_MS) {
                        error("Tiempo de espera agotado al codificar video WebM.")
                    }
                    if (!videoInputDone) {
                        val inIdx = vp8Encoder.dequeueInputBuffer(TIMEOUT_US)
                        if (inIdx >= 0) {
                            if (nextFrameIdx >= frameCount) {
                                vp8Encoder.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    nextFrameIdx * frameDurationUs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                videoInputDone = true
                            } else {
                                val targetMs = (startMs + (nextFrameIdx * 1000L / fps))
                                    .coerceAtMost(startMs + durationMs - 15L)
                                val rawFrame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                    retriever.getScaledFrameAtTime(
                                        targetMs * 1000L,
                                        MediaMetadataRetriever.OPTION_CLOSEST,
                                        outW * 2,
                                        outH * 2,
                                    )
                                } else {
                                    retriever.getFrameAtTime(
                                        targetMs * 1000L,
                                        MediaMetadataRetriever.OPTION_CLOSEST,
                                    )
                                }

                                if (rawFrame != null) {
                                    val cropped = cropAndScaleOpaque(rawFrame, outW, outH, alignX, alignY, zoom)
                                    try {
                                        cropped.getPixels(argbBuffer, 0, outW, 0, 0, outW, outH)
                                        hasValidFrame = true
                                    } finally {
                                        if (cropped !== rawFrame) cropped.recycle()
                                        if (!rawFrame.isRecycled) rawFrame.recycle()
                                    }
                                } else if (!hasValidFrame) {
                                    argbBuffer.fill(0xFF000000.toInt())
                                }

                                val ptsUs = nextFrameIdx * frameDurationUs
                                val inputImage = vp8Encoder.getInputImage(inIdx)
                                if (inputImage != null) {
                                    fillImageFromArgb(inputImage, argbBuffer, outW, outH)
                                    vp8Encoder.queueInputBuffer(inIdx, 0, outW * outH * 3 / 2, ptsUs, 0)
                                } else {
                                    val inputBuf = vp8Encoder.getInputBuffer(inIdx)
                                    val needed = outW * outH * 3 / 2
                                    if (inputBuf != null && inputBuf.capacity() >= needed) {
                                        inputBuf.clear()
                                        val written = writeI420ToBuffer(inputBuf, argbBuffer, outW, outH)
                                        vp8Encoder.queueInputBuffer(inIdx, 0, written, ptsUs, 0)
                                    } else {
                                        error("El codificador VP8 no expone plano YUV420 compatible.")
                                    }
                                }
                                nextFrameIdx++
                            }
                        }
                    }

                    val outIdx = vp8Encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        emptyOutSpins++
                        if (videoInputDone && emptyOutSpins > MAX_EMPTY_OUTPUT_SPINS) {
                            error("El codificador VP8 no devolvió EOS a tiempo.")
                        }
                    } else {
                        emptyOutSpins = 0
                    }
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                addedVideoTrack = muxer.addTrack(vp8Encoder.outputFormat)
                                val aFmt = audioTrackFormat
                                if (aFmt != null) {
                                    addedAudioTrack = runCatching { muxer.addTrack(aFmt) }.getOrDefault(-1)
                                }
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = vp8Encoder.getOutputBuffer(outIdx)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (outBuf != null && bufferInfo.size > 0 && muxerStarted && addedVideoTrack >= 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                if (bufferInfo.presentationTimeUs <= lastWrittenVideoPtsUs) {
                                    bufferInfo.presentationTimeUs = lastWrittenVideoPtsUs + frameDurationUs
                                }
                                lastWrittenVideoPtsUs = bufferInfo.presentationTimeUs
                                muxer.writeSampleData(addedVideoTrack, outBuf, bufferInfo)
                            }
                            val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            vp8Encoder.releaseOutputBuffer(outIdx, false)
                            if (isEos) videoOutputDone = true
                        }
                    }
                }
            } finally {
                runCatching { retriever.release() }
            }

            // 3. Write pre-encoded Opus audio samples cleanly
            if (muxerStarted && addedAudioTrack >= 0 && audioSamplesReady.isNotEmpty()) {
                val aInfo = MediaCodec.BufferInfo()
                var lastAudioPtsUs = -1L
                for (sample in audioSamplesReady) {
                    val pts = if (sample.ptsUs <= lastAudioPtsUs) lastAudioPtsUs + 20_000L else sample.ptsUs
                    lastAudioPtsUs = pts
                    aInfo.set(0, sample.bytes.size, pts, sample.flags)
                    muxer.writeSampleData(addedAudioTrack, ByteBuffer.wrap(sample.bytes), aInfo)
                }
            }

            return muxerStarted && addedAudioTrack >= 0 && audioSamplesReady.isNotEmpty()
        } finally {
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            runCatching { audioEncoder?.stop() }
            runCatching { audioEncoder?.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private data class EncodedAudioSample(val bytes: ByteArray, val ptsUs: Long, val flags: Int)
    private data class OpusEncodeResult(val format: MediaFormat, val samples: List<EncodedAudioSample>)

    private fun decodeAndResampleAudioToMonoPcm(
        context: Context,
        uri: Uri,
        startMs: Long,
        durationMs: Long,
        targetSampleRate: Int,
        coroutineContext: CoroutineContext,
    ): ShortArray? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var srcFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    srcFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || srcFormat == null) return null

            val srcMime = srcFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val srcRate = if (srcFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                srcFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else {
                return null
            }
            val srcChannels = if (srcFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                srcFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            extractor.selectTrack(audioTrackIndex)
            if (startMs > 0L) {
                extractor.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            decoder = MediaCodec.createDecoderByType(srcMime)
            decoder.configure(srcFormat, null, null, 0)
            decoder.start()

            val startUs = startMs * 1000L
            val endUs = (startMs + durationMs) * 1000L
            val maxSamples = ((durationMs / 1000.0) * srcRate).roundToInt().coerceAtLeast(1000)
            val monoSrc = ShortArray(maxSamples)
            var monoCount = 0

            val info = MediaCodec.BufferInfo()
            var inputEos = false
            var outputEos = false
            val loopStartMs = System.currentTimeMillis()
            var emptyOutSpins = 0

            while (!outputEos && monoCount < maxSamples) {
                coroutineContext.ensureActive()
                if (System.currentTimeMillis() - loopStartMs > MAX_PASS_DURATION_MS) break
                if (!inputEos) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val sampleTime = extractor.sampleTime
                        if (sampleSize < 0 || sampleTime > endUs + 200_000L) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEos = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (outIdx >= 0) {
                    emptyOutSpins = 0
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && info.presentationTimeUs >= startUs - 50_000L) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frameCount = shortBuf.remaining() / srcChannels
                        for (f in 0 until frameCount) {
                            if (monoCount >= maxSamples) break
                            var sum = 0
                            for (c in 0 until srcChannels) {
                                sum += shortBuf.get().toInt()
                            }
                            monoSrc[monoCount++] = (sum / srcChannels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        }
                    }
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputEos = true
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    emptyOutSpins++
                    if (inputEos && emptyOutSpins > MAX_EMPTY_OUTPUT_SPINS) break
                }
            }

            if (monoCount < 160) return null
            if (srcRate == targetSampleRate) {
                return monoSrc.copyOf(monoCount)
            }
            val outLen = ((monoCount.toDouble() * targetSampleRate.toDouble()) / srcRate.toDouble())
                .roundToInt().coerceAtLeast(160)
            val resampled = ShortArray(outLen)
            val step = (monoCount - 1).toDouble() / (outLen - 1).coerceAtLeast(1).toDouble()
            for (i in 0 until outLen) {
                val pos = i * step
                val idx0 = pos.toInt().coerceIn(0, monoCount - 1)
                val idx1 = (idx0 + 1).coerceIn(0, monoCount - 1)
                val frac = pos - idx0
                resampled[i] = (monoSrc[idx0] * (1.0 - frac) + monoSrc[idx1] * frac).roundToInt().toShort()
            }
            return resampled
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun encodeMonoPcmToOpus(
        pcm: ShortArray,
        sampleRate: Int,
        bitrateBps: Int,
        coroutineContext: CoroutineContext,
    ): OpusEncodeResult? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        var encoder: MediaCodec? = null
        try {
            val fmt = MediaFormat.createAudioFormat(MIME_OPUS, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            encoder = MediaCodec.createEncoderByType(MIME_OPUS)
            encoder.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val pcmBytes = ByteArray(pcm.size * 2)
            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)

            var byteOffset = 0
            var inputDone = false
            var outputDone = false
            var totalSamplesFed = 0L
            val info = MediaCodec.BufferInfo()
            val samples = ArrayList<EncodedAudioSample>()
            var outputFormat: MediaFormat? = null
            val loopStartMs = System.currentTimeMillis()
            var emptyOutSpins = 0

            while (!outputDone) {
                coroutineContext.ensureActive()
                if (System.currentTimeMillis() - loopStartMs > MAX_PASS_DURATION_MS) return null
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx) ?: continue
                        inBuf.clear()
                        val remaining = pcmBytes.size - byteOffset
                        if (remaining <= 0) {
                            val ptsUs = (totalSamplesFed * 1_000_000L) / sampleRate.toLong()
                            encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val chunk = min(remaining, inBuf.remaining())
                            // Keep 2-byte PCM alignment
                            val alignedChunk = chunk - (chunk % 2)
                            if (alignedChunk <= 0) {
                                encoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                inBuf.put(pcmBytes, byteOffset, alignedChunk)
                                val ptsUs = (totalSamplesFed * 1_000_000L) / sampleRate.toLong()
                                encoder.queueInputBuffer(inIdx, 0, alignedChunk, ptsUs, 0)
                                byteOffset += alignedChunk
                                totalSamplesFed += (alignedChunk / 2).toLong()
                            }
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        emptyOutSpins++
                        if (inputDone && emptyOutSpins > MAX_EMPTY_OUTPUT_SPINS) return null
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        emptyOutSpins = 0
                        outputFormat = ensureOpusCsd(encoder.outputFormat, sampleRate)
                    }
                    outIdx >= 0 -> {
                        emptyOutSpins = 0
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val copy = ByteArray(info.size)
                            outBuf.position(info.offset)
                            outBuf.get(copy)
                            samples.add(EncodedAudioSample(copy, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME))
                        }
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                    }
                }
            }

            val finalFmt = outputFormat ?: ensureOpusCsd(encoder.outputFormat, sampleRate)
            return OpusEncodeResult(finalFmt, samples)
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
        }
    }

    private fun ensureOpusCsd(format: MediaFormat, sampleRate: Int): MediaFormat {
        if (!format.containsKey("csd-0")) {
            val opusHead = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("OpusHead".toByteArray(Charsets.US_ASCII))
                put(1.toByte()) // version
                put(1.toByte()) // mono channel
                putShort(312.toShort()) // pre-skip (6.5 ms @ 48 kHz)
                putInt(sampleRate)
                putShort(0.toShort()) // gain
                put(0.toByte()) // mapping family
                flip()
            }
            format.setByteBuffer("csd-0", opusHead)
        }
        if (!format.containsKey("csd-1")) {
            val codecDelay = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
                putLong(6_500_000L)
                flip()
            }
            format.setByteBuffer("csd-1", codecDelay)
        }
        if (!format.containsKey("csd-2")) {
            val seekPreRoll = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
                putLong(80_000_000L)
                flip()
            }
            format.setByteBuffer("csd-2", seekPreRoll)
        }
        return format
    }

    private fun fillImageFromArgb(image: Image, argb: IntArray, width: Int, height: Int) {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        for (y in 0 until height) {
            val yRowOffset = y * yRowStride
            val uvRowOffsetU = (y ushr 1) * uRowStride
            val uvRowOffsetV = (y ushr 1) * vRowStride
            val rowPixelOffset = y * width
            for (x in 0 until width) {
                val c = argb[rowPixelOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuf.put(yRowOffset + x * yPixelStride, yVal.coerceIn(0, 255).toByte())

                if ((x and 1) == 0 && (y and 1) == 0) {
                    val uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    val ux = x ushr 1
                    uBuf.put(uvRowOffsetU + ux * uPixelStride, uVal.coerceIn(0, 255).toByte())
                    vBuf.put(uvRowOffsetV + ux * vPixelStride, vVal.coerceIn(0, 255).toByte())
                }
            }
        }
    }

    private fun writeI420ToBuffer(buffer: ByteBuffer, argb: IntArray, width: Int, height: Int): Int {
        val frameSize = width * height
        val chromaSize = frameSize / 4
        var yPos = 0
        var uPos = frameSize
        var vPos = frameSize + chromaSize

        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val c = argb[rowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                buffer.put(yPos++, yVal.coerceIn(0, 255).toByte())
                if ((x and 1) == 0 && (y and 1) == 0) {
                    val uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    buffer.put(uPos++, uVal.coerceIn(0, 255).toByte())
                    buffer.put(vPos++, vVal.coerceIn(0, 255).toByte())
                }
            }
        }
        return frameSize + chromaSize * 2
    }

    private fun cropAndScaleOpaque(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        alignX: Float,
        alignY: Float,
        zoom: Float,
    ): Bitmap {
        val targetRatio = targetW.toFloat() / targetH.toFloat()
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
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun hasEncoderForMime(mime: String): Boolean = runCatching {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        list.codecInfos.any { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
        }
    }.getOrDefault(false)

    private fun readBytesIfSmall(context: Context, uri: Uri, maxBytes: Int): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return@runCatching null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }.getOrNull()

    private fun queryFileSize(context: Context, uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)
}
