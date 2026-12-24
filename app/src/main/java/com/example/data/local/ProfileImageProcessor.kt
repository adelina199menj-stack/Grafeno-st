package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.example.core.concurrency.AppDispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ProfileImageKind(
    val targetWidth: Int,
    val targetHeight: Int,
    val maxDataUriChars: Int,
    val preserveAlpha: Boolean,
) {
    AVATAR(targetWidth = 224, targetHeight = 224, maxDataUriChars = 135_000, preserveAlpha = false),
    BANNER(targetWidth = 640, targetHeight = 320, maxDataUriChars = 175_000, preserveAlpha = false),
    FRAME(targetWidth = 256, targetHeight = 256, maxDataUriChars = 175_000, preserveAlpha = true),
}

object ProfileImageProcessor {

    suspend fun encodePickerUriToDataUri(
        context: Context,
        uri: Uri,
        kind: ProfileImageKind,
    ): Result<String> = withContext(AppDispatchers.io) {
        runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = resolver.openInputStream(uri)
                ?: error("No se pudo abrir la imagen seleccionada.")
            boundsStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) error("Formato de imagen inválido.")

            val sampleSize = computeInSampleSize(
                srcWidth = srcW,
                srcHeight = srcH,
                reqWidth = kind.targetWidth * 2,
                reqHeight = kind.targetHeight * 2,
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decodeStream = resolver.openInputStream(uri)
                ?: error("No se pudo abrir la imagen seleccionada.")
            val rawDecoded = decodeStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("No se pudo decodificar la imagen seleccionada.")

            val exifRotation = readExifRotationDegrees(context, uri)
            val oriented = rotateBitmapIfNeeded(rawDecoded, exifRotation)
            if (oriented !== rawDecoded) rawDecoded.recycle()

            val prepared = if (kind.preserveAlpha) {
                fitInsideSquare(oriented, kind.targetWidth, kind.targetHeight)
            } else {
                centerCropAndScale(oriented, kind.targetWidth, kind.targetHeight)
            }
            if (prepared !== oriented) oriented.recycle()

            val resultDataUri: String? = try {
                if (kind.preserveAlpha) {
                    encodeAlphaBitmap(prepared, kind.maxDataUriChars)
                } else {
                    encodeOpaqueBitmap(prepared, kind.maxDataUriChars)
                }
            } finally {
                prepared.recycle()
            }

            resultDataUri ?: error("La imagen excede el tamaño máximo permitido tras comprimir.")
        }
    }

    /**
     * Loads an EXIF-oriented preview bitmap without cropping so the user can manually frame,
     * zoom, and position the imported asset before encoding the final payload.
     */
    suspend fun loadPreviewBitmap(
        context: Context,
        uri: Uri,
        kind: ProfileImageKind,
        maxSidePx: Int = 1280,
    ): Result<Bitmap> = withContext(AppDispatchers.io) {
        runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = resolver.openInputStream(uri)
                ?: error("No se pudo abrir la imagen seleccionada.")
            boundsStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) error("Formato de imagen inválido.")

            val targetMax = if (kind.preserveAlpha) maxSidePx.coerceAtMost(768) else maxSidePx
            val sampleSize = computeInSampleSize(
                srcWidth = srcW,
                srcHeight = srcH,
                reqWidth = targetMax,
                reqHeight = targetMax,
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decodeStream = resolver.openInputStream(uri)
                ?: error("No se pudo abrir la imagen seleccionada.")
            val rawDecoded = decodeStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("No se pudo decodificar la imagen seleccionada.")

            val exifRotation = readExifRotationDegrees(context, uri)
            val oriented = rotateBitmapIfNeeded(rawDecoded, exifRotation)
            if (oriented !== rawDecoded) rawDecoded.recycle()

            if (max(oriented.width, oriented.height) > targetMax) {
                val fitted = fitInsideSquare(oriented, targetMax, targetMax)
                if (fitted !== oriented) oriented.recycle()
                fitted
            } else {
                oriented
            }
        }
    }

    /**
     * Crops an uncropped preview bitmap using Compose-equivalent BiasAlignment + zoom math,
     * scales to [kind] target dimensions, and encodes as JPEG data URI.
     */
    suspend fun encodeCroppedAvatarOrBanner(
        source: Bitmap,
        kind: ProfileImageKind,
        alignX: Float,
        alignY: Float,
        zoom: Float,
    ): Result<String> = withContext(AppDispatchers.io) {
        runCatching {
            val prepared = cropAndScaleWithAlignment(
                source = source,
                targetW = kind.targetWidth,
                targetH = kind.targetHeight,
                alignX = alignX.coerceIn(-1f, 1f),
                alignY = alignY.coerceIn(-1f, 1f),
                zoom = zoom.coerceIn(1.0f, 3.0f),
            )
            val dataUri = try {
                encodeOpaqueBitmap(prepared, kind.maxDataUriChars)
            } finally {
                if (prepared !== source) prepared.recycle()
            }
            dataUri ?: error("La imagen excede el tamaño máximo permitido tras comprimir.")
        }
    }

    /**
     * Encodes an imported transparent frame bitmap fitting inside 256×256 while preserving alpha.
     */
    suspend fun encodeFrameBitmap(
        source: Bitmap,
        maxDataUriChars: Int = ProfileImageKind.FRAME.maxDataUriChars,
    ): Result<String> = withContext(AppDispatchers.io) {
        runCatching {
            val prepared = fitInsideSquare(
                source = source,
                maxW = ProfileImageKind.FRAME.targetWidth,
                maxH = ProfileImageKind.FRAME.targetHeight,
            )
            val dataUri = try {
                encodeAlphaBitmap(prepared, maxDataUriChars)
            } finally {
                if (prepared !== source) prepared.recycle()
            }
            dataUri ?: error("El marco excede el tamaño máximo permitido tras comprimir.")
        }
    }

    private fun cropAndScaleWithAlignment(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        alignX: Float,
        alignY: Float,
        zoom: Float,
    ): Bitmap {
        val targetRatio = targetW.toFloat() / targetH.toFloat()
        val srcRatio = source.width.toFloat() / source.height.toFloat()

        // Base crop window matching ContentScale.Crop at zoom = 1.0f
        val baseCropW: Float
        val baseCropH: Float
        if (srcRatio > targetRatio) {
            baseCropH = source.height.toFloat()
            baseCropW = min(source.width.toFloat(), baseCropH * targetRatio)
        } else {
            baseCropW = source.width.toFloat()
            baseCropH = min(source.height.toFloat(), baseCropW / targetRatio)
        }

        val safeZoom = zoom.coerceIn(1.0f, 3.0f)
        val cropW = (baseCropW / safeZoom).roundToInt().coerceIn(1, source.width)
        val cropH = (baseCropH / safeZoom).roundToInt().coerceIn(1, source.height)

        // BiasAlignment maps -1..1 -> 0..1 across remaining slack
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

    private fun encodeOpaqueBitmap(bitmap: Bitmap, maxDataUriChars: Int): String? {
        val qualities = listOf(86, 74, 62, 50)
        for (q in qualities) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, q, out)
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            val candidate = "data:image/jpeg;base64,$encoded"
            if (candidate.length <= maxDataUriChars) {
                return candidate
            }
        }
        return null
    }

    private fun encodeAlphaBitmap(bitmap: Bitmap, maxDataUriChars: Int): String? {
        // First try lossless PNG for crisp transparent overlays
        val pngOut = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
        val pngCandidate = "data:image/png;base64,${Base64.encodeToString(pngOut.toByteArray(), Base64.NO_WRAP)}"
        if (pngCandidate.length <= maxDataUriChars) {
            return pngCandidate
        }

        // Fall back to alpha-preserving WebP with progressive quality
        val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        for (q in listOf(90, 78, 66, 52, 38)) {
            val out = ByteArrayOutputStream()
            bitmap.compress(webpFormat, q, out)
            val candidate = "data:image/webp;base64,${Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)}"
            if (candidate.length <= maxDataUriChars) {
                return candidate
            }
        }
        return null
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
    }

    private fun rotateBitmapIfNeeded(source: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun computeInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        reqWidth: Int,
        reqHeight: Int,
    ): Int {
        var inSampleSize = 1
        if (srcHeight > reqHeight || srcWidth > reqWidth) {
            val halfH = srcHeight / 2
            val halfW = srcWidth / 2
            while ((halfH / inSampleSize) >= reqHeight && (halfW / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun centerCropAndScale(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
    ): Bitmap {
        val targetRatio = targetW.toFloat() / targetH.toFloat()
        val srcRatio = source.width.toFloat() / source.height.toFloat()

        val cropW: Int
        val cropH: Int
        val cropX: Int
        val cropY: Int
        if (srcRatio > targetRatio) {
            cropH = source.height
            cropW = min(source.width, (cropH * targetRatio).roundToInt().coerceAtLeast(1))
            cropX = max(0, (source.width - cropW) / 2)
            cropY = 0
        } else {
            cropW = source.width
            cropH = min(source.height, (cropW / targetRatio).roundToInt().coerceAtLeast(1))
            cropX = 0
            cropY = max(0, (source.height - cropH) / 2)
        }

        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun fitInsideSquare(
        source: Bitmap,
        maxW: Int,
        maxH: Int,
    ): Bitmap {
        val scale = min(maxW.toFloat() / source.width.toFloat(), maxH.toFloat() / source.height.toFloat())
            .coerceAtMost(1f)
        val outW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val outH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, outW, outH, true)
    }
}
