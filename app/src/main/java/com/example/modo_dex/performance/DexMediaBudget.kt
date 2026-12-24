package com.example.modo_dex.performance

import android.content.Context
import android.graphics.Bitmap
import coil.request.ImageRequest
import coil.size.Precision

/**
 * Applies deterministic Coil bitmap size and memory-format constraints scaled by the
 * active [DexPerformanceBudget] so large posters never trigger OOMs on 1–2 GB RAM TVs
 * or compact landscape phones.
 */
object DexMediaBudget {
    fun buildImageRequest(
        context: Context,
        url: String?,
        targetWidthPx: Int,
        targetHeightPx: Int,
        budget: DexPerformanceBudget,
    ): ImageRequest {
        val scale = budget.imageDecodeScale.coerceIn(0.6f, 1.0f)
        val scaledWidth = (targetWidthPx * scale).toInt().coerceAtLeast(64)
        val scaledHeight = (targetHeightPx * scale).toInt().coerceAtLeast(64)
        return ImageRequest.Builder(context)
            .data(url)
            .size(scaledWidth, scaledHeight)
            .precision(Precision.INEXACT)
            .allowRgb565(budget.coilAllowRgb565)
            .bitmapConfig(if (budget.coilAllowRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
            .crossfade(budget.coilCrossfadeMs)
            .build()
    }
}
