package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import coil.request.repeatCount
import coil.size.Precision
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.concurrency.AppDispatchers
import com.example.core.media.ProfileMediaFormatUtils
import com.example.core.network.UrlSecurity
import com.example.domain.model.BannerGradientConfig
import com.example.domain.model.FrameOrnament
import com.example.domain.model.FrameShape
import com.example.domain.model.FrameStrokeStyle
import com.example.domain.model.MediaSourceType
import com.example.domain.model.ModularEffectConfig
import com.example.domain.model.ModularFrameConfig
import com.example.domain.model.ProfileArtworkCatalog
import com.example.domain.model.PublicUserProfile
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private object DataUriBitmapCache {
    // Cap decoded static data-URI bitmaps at 6 MB total to stay safe on low-RAM devices
    private const val MAX_BYTES_KB = 6 * 1024
    private val cache = object : android.util.LruCache<String, ImageBitmap>(MAX_BYTES_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            val bytes = value.width.toLong() * value.height.toLong() * 4L
            return (bytes / 1024L).toInt().coerceAtLeast(1)
        }
    }

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, value: ImageBitmap) {
        cache.put(key, value)
    }

    fun configure(maxBytesKb: Int) {
        cache.resize(maxBytesKb.coerceAtLeast(1024))
    }

    fun clear() {
        cache.evictAll()
    }
}

private fun calculateInSampleSize(
    outWidth: Int,
    outHeight: Int,
    maxDimensionPx: Int,
): Int {
    var sampleSize = 1
    if (outHeight > maxDimensionPx || outWidth > maxDimensionPx) {
        val halfHeight = outHeight / 2
        val halfWidth = outWidth / 2
        while ((halfHeight / sampleSize) >= maxDimensionPx && (halfWidth / sampleSize) >= maxDimensionPx) {
            sampleSize *= 2
        }
    }
    return sampleSize.coerceAtLeast(1)
}

@Composable
fun rememberDecodedDataUriBitmap(
    dataUri: String,
    maxDimensionPx: Int = 512,
): ImageBitmap? {
    val cacheKey = remember(dataUri, maxDimensionPx) { "$maxDimensionPx|$dataUri" }
    val cached = remember(cacheKey) { DataUriBitmapCache.get(cacheKey) }
    val state by produceState<ImageBitmap?>(initialValue = cached, key1 = cacheKey) {
        if (value != null || !dataUri.startsWith("data:image/", ignoreCase = true)) return@produceState
        val decoded = withContext(AppDispatchers.compute) {
            runCatching {
                val base64Part = dataUri.substringAfter("base64,", "")
                if (base64Part.isBlank()) return@runCatching null
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
                    inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)?.asImageBitmap()
            }.getOrNull()
        }
        if (decoded != null) {
            DataUriBitmapCache.put(cacheKey, decoded)
            value = decoded
        }
    }
    return state
}

private object DataUriBytesCache {
    // Cap raw animated data-URI byte payloads at 4 MB total
    private const val MAX_BYTES_KB = 4 * 1024
    private val cache = object : android.util.LruCache<String, ByteArray>(MAX_BYTES_KB) {
        override fun sizeOf(key: String, value: ByteArray): Int = (value.size / 1024).coerceAtLeast(1)
    }

    fun get(key: String): ByteArray? = cache.get(key)

    fun put(key: String, value: ByteArray) {
        cache.put(key, value)
    }

    fun configure(maxBytesKb: Int) {
        cache.resize(maxBytesKb.coerceAtLeast(1024))
    }

    fun clear() {
        cache.evictAll()
    }
}

fun configureCosmeticCaches(context: android.content.Context) {
    val profile = com.example.core.device.DevicePerformance.profile(context)
    DataUriBitmapCache.configure(profile.dataUriBitmapCacheKb)
    DataUriBytesCache.configure(profile.dataUriBytesCacheKb)
}

fun clearCosmeticCaches() {
    DataUriBitmapCache.clear()
    DataUriBytesCache.clear()
    clearVideoPosterCache()
}

@Composable
fun rememberDecodedDataUriBytes(dataUri: String): ByteArray? {
    val cached = remember(dataUri) { DataUriBytesCache.get(dataUri) }
    val state by produceState<ByteArray?>(initialValue = cached, key1 = dataUri) {
        if (value != null || !dataUri.startsWith("data:image/", ignoreCase = true)) return@produceState
        val decoded = withContext(AppDispatchers.compute) {
            runCatching {
                val base64Part = dataUri.substringAfter("base64,", "")
                if (base64Part.isBlank()) return@runCatching null
                Base64.decode(base64Part, Base64.DEFAULT)
            }.getOrNull()
        }
        if (decoded != null) {
            DataUriBytesCache.put(dataUri, decoded)
            value = decoded
        }
    }
    return state
}

fun parseHexColorOrFallback(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrElse { fallback }
}

private val HexagonPolygonShape: Shape = regularPolygonShape(sides = 6, rotationDeg = -90f)
private val OctagonPolygonShape: Shape = regularPolygonShape(sides = 8, rotationDeg = -22.5f)

fun frameShapeFor(shape: FrameShape, sizeDp: Dp): Shape = when (shape) {
    FrameShape.CIRCLE -> CircleShape
    FrameShape.SQUIRCLE -> RoundedCornerShape(sizeDp * 0.27f)
    FrameShape.HEXAGON -> HexagonPolygonShape
    FrameShape.OCTAGON -> OctagonPolygonShape
}

private fun regularPolygonShape(sides: Int, rotationDeg: Float): Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val radius = min(size.width, size.height) / 2f
    val startRad = Math.toRadians(rotationDeg.toDouble())
    val stepRad = (2.0 * PI) / sides
    for (i in 0 until sides) {
        val angle = startRad + (i * stepRad)
        val x = (cx + radius * cos(angle)).toFloat()
        val y = (cy + radius * sin(angle)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
fun ProfileAvatarImage(
    avatarType: MediaSourceType,
    avatarValue: String,
    username: String,
    modifier: Modifier = Modifier,
    sizeHintDp: Dp = 72.dp,
) {
    val presetTheme = LocalArcticTheme.current
    val fallbackPreset = remember(avatarValue) { ProfileArtworkCatalog.findAvatar(avatarValue) }
    val bgBrush = remember(
        fallbackPreset.gradientStartHex,
        fallbackPreset.gradientEndHex,
        presetTheme.bgTop,
        presetTheme.primaryAccent,
    ) {
        val gradStart = parseHexColorOrFallback(fallbackPreset.gradientStartHex, presetTheme.bgTop)
        val gradEnd = parseHexColorOrFallback(fallbackPreset.gradientEndHex, presetTheme.primaryAccent)
        Brush.linearGradient(colors = listOf(gradStart, gradEnd))
    }
    val initialText = remember(username, avatarType, fallbackPreset) {
        if (avatarType == MediaSourceType.PRESET && fallbackPreset.drawableRes == null) {
            fallbackPreset.glyphTag
        } else {
            username.trim().firstOrNull()?.uppercase() ?: "G"
        }
    }

    Box(
        modifier = modifier.background(bgBrush),
        contentAlignment = Alignment.Center,
    ) {
        // Fallback monogram underneath remote/decoded layers
        Text(
            text = initialText,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = (sizeHintDp.value * 0.34f).coerceIn(13f, 34f).sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            color = KoriPalette.TextPrimary,
        )

        when (avatarType) {
            MediaSourceType.PRESET -> {
                val resId = fallbackPreset.drawableRes
                if (resId != null) {
                    val context = LocalContext.current
                    val request = remember(resId, context) {
                        ImageRequest.Builder(context)
                            .data(resId)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            MediaSourceType.DATA_URI -> {
                if (ProfileMediaFormatUtils.isPotentiallyAnimatedImageValue(avatarValue)) {
                    val bytes = rememberDecodedDataUriBytes(avatarValue)
                    if (bytes != null) {
                        val context = LocalContext.current
                        val request = remember(bytes, context) {
                            ImageRequest.Builder(context)
                                .data(bytes)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    val bitmap = rememberDecodedDataUriBitmap(avatarValue)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            MediaSourceType.HTTPS_URL -> {
                val safeUrl = remember(avatarValue) { UrlSecurity.validatePublicHttpsUrl(avatarValue) }
                if (safeUrl != null) {
                    val context = LocalContext.current
                    val request = remember(safeUrl, context) {
                        ImageRequest.Builder(context)
                            .data(safeUrl)
                            .crossfade(true)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/**
 * Computes the horizontal spacing needed between a [ModularFramedAvatar] layout box
 * and adjacent identity text so scaled or offset frames do not overlap the text.
 */
fun framedAvatarEndSpacing(
    avatarSize: Dp,
    frameScale: Float,
    frameOffsetX: Float,
    frameMediaType: MediaSourceType,
    frameMediaValue: String,
    baseGapNoFrame: Dp = 16.dp,
    baseGapPresetFrame: Dp = 20.dp,
    baseGapCustomFrame: Dp = 24.dp,
    maxTotalGap: Dp = 48.dp,
): Dp {
    val isNoFrame = ModularFrameConfig.isNoFrame(frameMediaType, frameMediaValue)
    if (isNoFrame) return baseGapNoFrame

    val hasCustomFrameMedia = frameMediaType != MediaSourceType.PRESET && frameMediaValue.isNotBlank()
    val clampedScale = frameScale.coerceIn(
        com.example.domain.model.CosmeticPlacementBounds.MIN_FRAME_SCALE,
        com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_SCALE,
    )
    val clampedOffsetX = frameOffsetX.coerceIn(
        -com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_OFFSET,
        com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_OFFSET,
    )
    val overflowRatio = ((clampedScale - 1f) * 0.5f + clampedOffsetX).coerceAtLeast(0f)
    val baseGap = if (hasCustomFrameMedia) baseGapCustomFrame else baseGapPresetFrame
    val overflowDp = avatarSize * overflowRatio
    return (baseGap + overflowDp).coerceAtMost(maxTotalGap)
}

@Composable
fun ModularFramedAvatar(
    avatarType: MediaSourceType,
    avatarValue: String,
    username: String,
    frameConfig: ModularFrameConfig,
    size: Dp = 76.dp,
    frameScale: Float = 1.0f,
    frameOffsetX: Float = 0f,
    frameOffsetY: Float = 0f,
    frameMediaType: MediaSourceType = MediaSourceType.PRESET,
    frameMediaValue: String = "",
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    onClick: (() -> Unit)? = null,
    contentDescriptionText: String? = null,
) {
    val presetTheme = LocalArcticTheme.current
    val cfg = remember(frameConfig) { frameConfig.clamped() }
    val c1 = parseHexColorOrFallback(cfg.primaryColorHex, presetTheme.primaryAccent)
    val c2 = parseHexColorOrFallback(cfg.secondaryColorHex, KoriPalette.BadgePurple)
    val c3 = parseHexColorOrFallback(cfg.tertiaryColorHex, KoriPalette.BadgeTeal)

    val isNoFrame = ModularFrameConfig.isNoFrame(frameMediaType, frameMediaValue)
    val hasCustomFrameMedia = frameMediaType != MediaSourceType.PRESET && frameMediaValue.isNotBlank()

    val reducedMotion = com.example.ui.theme.LocalAppDesign.current.reducedMotion
    val phaseState: State<Float> = if (animate && !reducedMotion && !hasCustomFrameMedia && !isNoFrame) {
        val transition = rememberInfiniteTransition(label = "avatar_frame_anim")
        val durationMs = (3200f / cfg.speedMultiplier).toInt().coerceIn(850, 9000)
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "frame_phase",
        )
    } else {
        remember { mutableFloatStateOf(0.25f) }
    }

    val clampedScale = frameScale.coerceIn(
        com.example.domain.model.CosmeticPlacementBounds.MIN_FRAME_SCALE,
        com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_SCALE,
    )
    val safeOffsetX = frameOffsetX.coerceIn(
        -com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_OFFSET,
        com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_OFFSET,
    )
    val safeOffsetY = frameOffsetY.coerceIn(
        -com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_OFFSET,
        com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_OFFSET,
    )
    val baseSize = size.coerceAtLeast(32.dp)
    val paddingForFrame = when {
        isNoFrame -> 0.dp
        hasCustomFrameMedia -> (baseSize * 0.08f).coerceIn(2.dp, 8.dp)
        else -> (cfg.strokeWidthDp + if (cfg.doubleRing) 4f else 2f).dp
    }
    val innerSize = (baseSize - (paddingForFrame * 2)).coerceAtLeast(22.dp)
    val innerShape = remember(cfg.shape, innerSize, isNoFrame, hasCustomFrameMedia) {
        if (isNoFrame || hasCustomFrameMedia) {
            CircleShape
        } else {
            frameShapeFor(cfg.shape, innerSize)
        }
    }

    val clickModifier = if (onClick != null) {
        Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }

    val semanticMod = if (!contentDescriptionText.isNullOrBlank()) {
        Modifier.semantics { contentDescription = contentDescriptionText }
    } else {
        Modifier
    }

    val frameLayerModifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
            scaleX = clampedScale
            scaleY = clampedScale
            translationX = safeOffsetX * this.size.width
            translationY = safeOffsetY * this.size.height
        }

    Box(
        modifier = modifier
            .then(clickModifier)
            .then(semanticMod)
            .size(baseSize),
        contentAlignment = Alignment.Center,
    ) {
        ProfileAvatarImage(
            avatarType = avatarType,
            avatarValue = avatarValue,
            username = username,
            sizeHintDp = innerSize,
            modifier = Modifier
                .size(innerSize)
                .clip(innerShape),
        )

        if (isNoFrame) {
            // Explicitly unequipped: render clean avatar with no border, glow, or image overlay.
        } else if (hasCustomFrameMedia) {
            when (frameMediaType) {
                MediaSourceType.DATA_URI -> {
                    if (ProfileMediaFormatUtils.isPotentiallyAnimatedImageValue(frameMediaValue)) {
                        val bytes = rememberDecodedDataUriBytes(frameMediaValue)
                        if (bytes != null) {
                            val context = LocalContext.current
                            val request = remember(bytes, context) {
                                ImageRequest.Builder(context)
                                    .data(bytes)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = request,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = frameLayerModifier,
                            )
                        }
                    } else {
                        val bitmap = rememberDecodedDataUriBitmap(frameMediaValue)
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = frameLayerModifier,
                            )
                        }
                    }
                }

                MediaSourceType.HTTPS_URL -> {
                    val safeUrl = remember(frameMediaValue) { UrlSecurity.validatePublicHttpsUrl(frameMediaValue) }
                    if (safeUrl != null) {
                        val context = LocalContext.current
                        val request = remember(safeUrl, context) {
                            ImageRequest.Builder(context)
                                .data(safeUrl)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = frameLayerModifier,
                        )
                    }
                }

                MediaSourceType.PRESET -> Unit
            }
        } else {
            Canvas(modifier = frameLayerModifier) {
                val phase = phaseState.value
                val strokePx = cfg.strokeWidthDp.dp.toPx()
                val inset = strokePx / 2f + 2.dp.toPx()
                val glowStrength = (cfg.glowRadiusDp / 24f).coerceIn(0f, 1f)
                val pulseWave = 0.55f + 0.45f * sin(phase * 2.0 * PI).toFloat()

                // Outer ambient glow ring
                if (glowStrength > 0.04f) {
                    val glowStroke = strokePx * (1.8f + glowStrength * 2.2f)
                    val glowColor = if (cfg.strokeStyle == FrameStrokeStyle.NEON_PULSE) {
                        c1.copy(alpha = 0.14f + 0.24f * glowStrength * pulseWave)
                    } else {
                        c1.copy(alpha = 0.22f * glowStrength)
                    }
                    drawFrameGeometry(
                        shape = cfg.shape,
                        inset = inset,
                        brush = Brush.sweepGradient(listOf(glowColor, c2.copy(alpha = glowColor.alpha), glowColor)),
                        strokeWidth = glowStroke,
                    )
                }

                // Primary border stroke
                val primaryBrush = when (cfg.strokeStyle) {
                    FrameStrokeStyle.SOLID -> Brush.linearGradient(listOf(c1, c1))
                    FrameStrokeStyle.ROTATING_GRADIENT -> Brush.sweepGradient(
                        colors = listOf(c1, c2, c3, c1),
                    )
                    FrameStrokeStyle.NEON_PULSE -> {
                        val alpha = 0.65f + 0.35f * pulseWave
                        Brush.linearGradient(listOf(c1.copy(alpha = alpha), c2.copy(alpha = alpha)))
                    }
                    FrameStrokeStyle.DOUBLE_PRISM -> Brush.sweepGradient(
                        colors = listOf(c1, c3, c2, c1),
                    )
                }

                val rotationDeg = when (cfg.strokeStyle) {
                    FrameStrokeStyle.ROTATING_GRADIENT -> phase * 360f
                    FrameStrokeStyle.DOUBLE_PRISM -> -phase * 360f
                    else -> 0f
                }

                rotate(degrees = rotationDeg, pivot = center) {
                    drawFrameGeometry(
                        shape = cfg.shape,
                        inset = inset,
                        brush = primaryBrush,
                        strokeWidth = strokePx,
                    )
                }

                // Optional inner/outer double ring
                if (cfg.doubleRing || cfg.strokeStyle == FrameStrokeStyle.DOUBLE_PRISM) {
                    val secondInset = inset + strokePx * 0.95f + 1.5.dp.toPx()
                    drawFrameGeometry(
                        shape = cfg.shape,
                        inset = secondInset,
                        brush = Brush.linearGradient(listOf(c2.copy(alpha = 0.78f), c3.copy(alpha = 0.78f))),
                        strokeWidth = (strokePx * 0.42f).coerceAtLeast(1.2.dp.toPx()),
                    )
                }

                // Modular ornaments
                drawFrameOrnament(
                    ornament = cfg.ornament,
                    phase = phase,
                    c1 = c1,
                    c2 = c2,
                    c3 = c3,
                    inset = inset,
                )
            }
        }
    }
}

private fun DrawScope.drawFrameGeometry(
    shape: FrameShape,
    inset: Float,
    brush: Brush,
    strokeWidth: Float,
) {
    val style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val availW = (size.width - inset * 2f).coerceAtLeast(4f)
    val availH = (size.height - inset * 2f).coerceAtLeast(4f)
    when (shape) {
        FrameShape.CIRCLE -> {
            drawCircle(
                brush = brush,
                radius = min(availW, availH) / 2f,
                center = center,
                style = style,
            )
        }

        FrameShape.SQUIRCLE -> {
            val radius = min(availW, availH) * 0.27f
            drawRoundRect(
                brush = brush,
                topLeft = Offset(inset, inset),
                size = Size(availW, availH),
                cornerRadius = CornerRadius(radius, radius),
                style = style,
            )
        }

        FrameShape.HEXAGON -> {
            val path = buildPolygonPath(
                cx = center.x,
                cy = center.y,
                radius = min(availW, availH) / 2f,
                sides = 6,
                rotationDeg = -90f,
            )
            drawPath(path = path, brush = brush, style = style)
        }

        FrameShape.OCTAGON -> {
            val path = buildPolygonPath(
                cx = center.x,
                cy = center.y,
                radius = min(availW, availH) / 2f,
                sides = 8,
                rotationDeg = -22.5f,
            )
            drawPath(path = path, brush = brush, style = style)
        }
    }
}

private fun buildPolygonPath(
    cx: Float,
    cy: Float,
    radius: Float,
    sides: Int,
    rotationDeg: Float,
): Path {
    val path = Path()
    val startRad = Math.toRadians(rotationDeg.toDouble())
    val step = (2.0 * PI) / sides
    for (i in 0 until sides) {
        val angle = startRad + (i * step)
        val x = (cx + radius * cos(angle)).toFloat()
        val y = (cy + radius * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun DrawScope.drawFrameOrnament(
    ornament: FrameOrnament,
    phase: Float,
    c1: Color,
    c2: Color,
    c3: Color,
    inset: Float,
) {
    val radius = (min(size.width, size.height) / 2f) - inset * 0.45f
    val dotR = (size.minDimension * 0.036f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
    when (ornament) {
        FrameOrnament.NONE -> Unit

        FrameOrnament.CARDINAL_DOTS -> {
            val angles = listOf(0.0, 90.0, 180.0, 270.0)
            angles.forEachIndexed { idx, deg ->
                val rad = Math.toRadians(deg)
                val pos = Offset(
                    x = (center.x + radius * cos(rad)).toFloat(),
                    y = (center.y + radius * sin(rad)).toFloat(),
                )
                val color = if (idx % 2 == 0) c1 else c2
                drawCircle(color = color.copy(alpha = 0.32f), radius = dotR * 1.9f, center = pos)
                drawCircle(color = color, radius = dotR, center = pos)
            }
        }

        FrameOrnament.CORNER_SPARKS -> {
            val sparkAngles = listOf(45.0, 135.0, 225.0, 315.0)
            val pulse = 0.7f + 0.3f * sin(phase * 2.0 * PI).toFloat()
            sparkAngles.forEachIndexed { idx, deg ->
                val rad = Math.toRadians(deg)
                val cx = (center.x + radius * cos(rad)).toFloat()
                val cy = (center.y + radius * sin(rad)).toFloat()
                val arm = dotR * 2.1f * pulse
                val color = if (idx % 2 == 0) c1 else c3
                drawLine(color, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                drawLine(color, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
            }
        }

        FrameOrnament.ORBIT_GEMS -> {
            val baseAngle = phase * 360.0
            listOf(0.0 to c1, 120.0 to c2, 240.0 to c3).forEach { (offsetDeg, color) ->
                val rad = Math.toRadians(baseAngle + offsetDeg)
                val pos = Offset(
                    x = (center.x + radius * cos(rad)).toFloat(),
                    y = (center.y + radius * sin(rad)).toFloat(),
                )
                drawCircle(color = color.copy(alpha = 0.35f), radius = dotR * 2.1f, center = pos)
                drawCircle(color = Color.White, radius = dotR * 0.65f, center = pos)
                drawCircle(color = color, radius = dotR, center = pos, style = Stroke(width = 1.2.dp.toPx()))
            }
        }

        FrameOrnament.CYBER_BRACKETS -> {
            val bracketLen = size.minDimension * 0.14f
            val stroke = 2.2.dp.toPx()
            val edge = inset * 0.45f
            val right = size.width - edge
            val bottom = size.height - edge
            // Top-left
            drawLine(c1, Offset(edge, edge + bracketLen), Offset(edge, edge), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(c1, Offset(edge, edge), Offset(edge + bracketLen, edge), strokeWidth = stroke, cap = StrokeCap.Round)
            // Top-right
            drawLine(c2, Offset(right - bracketLen, edge), Offset(right, edge), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(c2, Offset(right, edge), Offset(right, edge + bracketLen), strokeWidth = stroke, cap = StrokeCap.Round)
            // Bottom-left
            drawLine(c2, Offset(edge, bottom - bracketLen), Offset(edge, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(c2, Offset(edge, bottom), Offset(edge + bracketLen, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
            // Bottom-right
            drawLine(c1, Offset(right - bracketLen, bottom), Offset(right, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(c1, Offset(right, bottom - bracketLen), Offset(right, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun ProfileBannerBackdrop(
    bannerType: MediaSourceType,
    bannerValue: String,
    effectConfig: ModularEffectConfig = ModularEffectConfig(),
    modifier: Modifier = Modifier,
    bannerAlignX: Float = 0f,
    bannerAlignY: Float = 0f,
    bannerZoom: Float = 1.0f,
    animate: Boolean = true,
    drawBottomScrim: Boolean = true,
    seamlessEdgeFade: Boolean = false,
    playVideo: Boolean = true,
    videoMuted: Boolean = true,
    videoVolume: Float = 0.8f,
    preferWarmPlayer: Boolean = false,
    commentMode: Boolean = false,
) {
    val presetTheme = LocalArcticTheme.current
    val bannerPreset = remember(bannerValue) { ProfileArtworkCatalog.findBanner(bannerValue) }
    val gradStart = parseHexColorOrFallback(bannerPreset.gradientStartHex, presetTheme.bgTop)
    val gradMid = parseHexColorOrFallback(bannerPreset.gradientMidHex, presetTheme.bgMid)
    val gradEnd = parseHexColorOrFallback(bannerPreset.gradientEndHex, presetTheme.bgBottom)
    val focalAlignment = remember(bannerAlignX, bannerAlignY) {
        BiasAlignment(
            horizontalBias = bannerAlignX.coerceIn(-1f, 1f),
            verticalBias = bannerAlignY.coerceIn(-1f, 1f),
        )
    }
    val safeZoom = bannerZoom.coerceIn(
        com.example.domain.model.CosmeticPlacementBounds.MIN_BANNER_ZOOM,
        com.example.domain.model.CosmeticPlacementBounds.MAX_BANNER_ZOOM,
    )

    Box(
        modifier = modifier
            .clipToBounds()
            .then(
                if (seamlessEdgeFade) {
                    Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black,
                                        0.58f to Color.Black,
                                        0.84f to Color.Black.copy(alpha = 0.42f),
                                        1.0f to Color.Transparent,
                                    ),
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                } else {
                    Modifier
                },
            )
            .background(
                Brush.linearGradient(colors = listOf(gradStart, gradMid, gradEnd)),
            ),
    ) {
        val mediaZoomModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = safeZoom
                scaleY = safeZoom
            }

        val isVideoBanner = (bannerType == MediaSourceType.DATA_URI && ProfileMediaFormatUtils.isVideoDataUri(bannerValue)) ||
            (bannerType == MediaSourceType.HTTPS_URL && ProfileMediaFormatUtils.isVideoUrl(bannerValue))

        when {
            isVideoBanner -> {
                val context = LocalContext.current
                val poster by rememberVideoBannerPoster(context, bannerValue)
                if (poster != null) {
                    Image(
                        bitmap = poster!!,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = focalAlignment,
                        modifier = mediaZoomModifier,
                    )
                }
                if (playVideo) {
                    if (commentMode) {
                        CommentBannerVideoSurface(
                            mediaValue = bannerValue,
                            enabled = true,
                            alignX = bannerAlignX,
                            alignY = bannerAlignY,
                            zoom = safeZoom,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        ProfileBannerVideoSurface(
                            mediaValue = bannerValue,
                            enabled = true,
                            muted = videoMuted,
                            volume = videoVolume,
                            alignX = bannerAlignX,
                            alignY = bannerAlignY,
                            zoom = safeZoom,
                            preferWarmPlayer = preferWarmPlayer,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            bannerType == MediaSourceType.PRESET -> {
                val resId = bannerPreset.drawableRes
                if (resId != null) {
                    val context = LocalContext.current
                    val request = remember(resId, context, commentMode) {
                        ImageRequest.Builder(context)
                            .data(resId)
                            .crossfade(false)
                            .apply {
                                if (commentMode) {
                                    size(480, 144)
                                    precision(Precision.INEXACT)
                                }
                            }
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = focalAlignment,
                        modifier = mediaZoomModifier,
                    )
                }
            }

            bannerType == MediaSourceType.DATA_URI -> {
                if (ProfileMediaFormatUtils.isPotentiallyAnimatedImageValue(bannerValue)) {
                    val bytes = rememberDecodedDataUriBytes(bannerValue)
                    if (bytes != null) {
                        val context = LocalContext.current
                        val request = remember(bytes, context, commentMode, animate) {
                            ImageRequest.Builder(context)
                                .data(bytes)
                                .crossfade(false)
                                .apply {
                                    if (commentMode) {
                                        size(480, 144)
                                        precision(Precision.INEXACT)
                                        repeatCount(if (animate) -1 else 0)
                                    }
                                }
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = focalAlignment,
                            modifier = mediaZoomModifier,
                        )
                    }
                } else {
                    val bitmap = rememberDecodedDataUriBitmap(
                        dataUri = bannerValue,
                        maxDimensionPx = if (commentMode) 480 else 512,
                    )
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = focalAlignment,
                            modifier = mediaZoomModifier,
                        )
                    }
                }
            }

            bannerType == MediaSourceType.HTTPS_URL -> {
                val safeUrl = remember(bannerValue) { UrlSecurity.validatePublicHttpsUrl(bannerValue) }
                if (safeUrl != null) {
                    val context = LocalContext.current
                    val request = remember(safeUrl, context, commentMode, animate) {
                        ImageRequest.Builder(context)
                            .data(safeUrl)
                            .crossfade(!commentMode)
                            .apply {
                                if (commentMode) {
                                    size(480, 144)
                                    precision(Precision.INEXACT)
                                    repeatCount(if (animate) -1 else 0)
                                }
                            }
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = focalAlignment,
                        modifier = mediaZoomModifier,
                    )
                }
            }
        }

        if (drawBottomScrim) {
            // Readability scrim over banner artwork
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to presetTheme.bgTop.copy(alpha = 0.22f),
                                0.55f to presetTheme.bgMid.copy(alpha = 0.45f),
                                1.0f to presetTheme.bgBottom.copy(alpha = 0.88f),
                            ),
                        ),
                    ),
            )
        }
    }
}

@Composable
fun ProfileBannerGradientOverlay(
    config: BannerGradientConfig,
    modifier: Modifier = Modifier,
    transitionYFraction: Float = 0.54f,
    animate: Boolean = true,
) {
    val safe = remember(config) { config.clamped() }
    if (!safe.enabled) return
    val presetTheme = LocalArcticTheme.current
    val topColor = parseHexColorOrFallback(safe.topColorHex, presetTheme.bgTop)
    val midColor = parseHexColorOrFallback(safe.midColorHex, presetTheme.bgMid)
    val bottomColor = parseHexColorOrFallback(safe.bottomColorHex, presetTheme.bgBottom)
    val accentColor = parseHexColorOrFallback(safe.accentColorHex, presetTheme.primaryAccent)

    val reducedMotion = com.example.ui.theme.LocalAppDesign.current.reducedMotion
    val phaseState: State<Float> = if (animate && !reducedMotion && safe.animated) {
        val transition = rememberInfiniteTransition(label = "banner_gradient_anim")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "gradient_phase",
        )
    } else {
        remember { mutableFloatStateOf(0.28f) }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawBannerGradientBackdrop(
            safe = safe,
            topColor = topColor,
            midColor = midColor,
            bottomColor = bottomColor,
            accentColor = accentColor,
            phase = phaseState.value,
            anchor = transitionYFraction.coerceIn(0.24f, 0.78f),
        )
    }
}

/**
 * Foreground depth pass rendered strictly ABOVE foreground profile content
 * (buttons, badges, bio text) so realistic liquid drips, frost shards, molten
 * embers, ink splatters, and smoke physically overlap and stain UI elements.
 *
 * Strictly non-clickable so touch targets and ripple feedback underneath remain
 * 100% responsive.
 */
@Composable
fun ProfileBannerForegroundOverlay(
    config: BannerGradientConfig,
    modifier: Modifier = Modifier,
    transitionYFraction: Float = 0.54f,
    animate: Boolean = true,
) {
    val safe = remember(config) { config.clamped() }
    if (!safe.enabled || !safe.foregroundOverlay) return
    val presetTheme = LocalArcticTheme.current
    val midColor = parseHexColorOrFallback(safe.midColorHex, presetTheme.bgMid)
    val bottomColor = parseHexColorOrFallback(safe.bottomColorHex, presetTheme.bgBottom)
    val accentColor = parseHexColorOrFallback(safe.accentColorHex, presetTheme.primaryAccent)

    val reducedMotion = com.example.ui.theme.LocalAppDesign.current.reducedMotion
    val phaseState: State<Float> = if (animate && !reducedMotion && safe.animated) {
        val transition = rememberInfiniteTransition(label = "banner_gradient_fg_anim")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "gradient_fg_phase",
        )
    } else {
        remember { mutableFloatStateOf(0.28f) }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawBannerGradientForeground(
            safe = safe,
            midColor = midColor,
            bottomColor = bottomColor,
            accentColor = accentColor,
            phase = phaseState.value,
            anchor = transitionYFraction.coerceIn(0.24f, 0.78f),
        )
    }
}

/**
 * Compact global identity header designed to render a user's equipped banner,
 * effect, frame, username, and primary badge across anime comments and social feeds.
 */
@Composable
fun GlobalCommentIdentityHeader(
    profile: PublicUserProfile,
    subtitle: String = "Hace un momento",
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    playCommentVideo: Boolean = false,
    animateCommentGif: Boolean = animate,
    shape: Shape = RoundedCornerShape(14.dp),
    showBorder: Boolean = true,
    compactCommentMode: Boolean = false,
    isKnownAdmin: Boolean = false,
    identityOverride: com.example.domain.model.AdminIdentityStyle? = null,
    rankBadge: com.example.domain.model.economy.EconomicRank? = null,
    rankLabel: String = "",
    nameColorOverrideHex: String = "",
    useLightweightCommentPool: Boolean = true,
    onAuthorClick: (() -> Unit)? = null,
) {
    val presetTheme = LocalArcticTheme.current
    val identity = remember(profile, identityOverride, isKnownAdmin) {
        identityOverride ?: com.example.domain.model.AdminIdentityCatalog.resolveEffective(profile, isKnownAdmin)
    }
    val primaryColor = remember(identity.commentHeaderAccentHex, profile.activeFrame.primaryColorHex, presetTheme.primaryAccent) {
        if (identity.commentHeaderAccentHex.isNotBlank()) {
            parseIdentityHex(identity.commentHeaderAccentHex, presetTheme.primaryAccent)
        } else {
            parseHexColorOrFallback(profile.activeFrame.primaryColorHex, presetTheme.primaryAccent)
        }
    }
    val veilTint = remember(identity.bannerVeilHex, identity.bannerVeilAlpha) {
        if (identity.bannerVeilHex.isNotBlank() && identity.bannerVeilAlpha > 0.01f) {
            parseIdentityHex(identity.bannerVeilHex, Color.Transparent).copy(alpha = identity.bannerVeilAlpha)
        } else {
            Color.Transparent
        }
    }
    val placement = remember(profile.placementConfig, profile.frameScale, profile.bannerAlignX, profile.bannerAlignY) {
        profile.effectiveProfilePlacement
    }
    val handleText = remember(profile.formattedHandle, profile.username) {
        profile.formattedHandle.ifBlank { profile.username }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (showBorder) {
                    Modifier.border(0.75.dp, primaryColor.copy(alpha = 0.24f), shape)
                } else {
                    Modifier
                },
            )
            .then(
                if (onAuthorClick != null) {
                    Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onAuthorClick)
                } else {
                    Modifier
                },
            ),
    ) {
        if (profile.hasCommentBanner) {
            ProfileBannerBackdrop(
                bannerType = profile.commentBannerType,
                bannerValue = profile.commentBannerValue,
                effectConfig = profile.activeEffect,
                bannerAlignX = placement.commentBannerAlignX,
                bannerAlignY = placement.commentBannerAlignY,
                bannerZoom = placement.commentBannerZoom,
                animate = animateCommentGif,
                playVideo = playCommentVideo,
                videoMuted = true,
                videoVolume = 0f,
                commentMode = useLightweightCommentPool,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to presetTheme.bgBottom.copy(alpha = 0.84f),
                                0.55f to presetTheme.bgMid.copy(alpha = 0.62f),
                                1.0f to presetTheme.bgTop.copy(alpha = 0.42f),
                            ),
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to presetTheme.glassSurfaceElevated.copy(alpha = 0.36f),
                                1.0f to presetTheme.bgBottom.copy(alpha = 0.14f),
                            ),
                        ),
                    ),
            )
        }
        if (veilTint != Color.Transparent) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(veilTint),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (compactCommentMode) 8.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModularFramedAvatar(
                avatarType = profile.avatarType,
                avatarValue = profile.avatarValue,
                username = profile.username,
                frameConfig = profile.activeFrame,
                size = 32.dp,
                frameScale = placement.commentScale,
                frameOffsetX = placement.commentOffsetX,
                frameOffsetY = placement.commentOffsetY,
                frameMediaType = profile.frameMediaType,
                frameMediaValue = profile.frameMediaValue,
                animate = animate,
            )
            val effectiveNameDefaultColor = if (nameColorOverrideHex.isNotBlank()) {
                parseHexColorOrFallback(nameColorOverrideHex, KoriPalette.TextPrimary)
            } else {
                KoriPalette.TextPrimary
            }
            if (compactCommentMode) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VerifiedIdentityName(
                        text = handleText,
                        profile = profile,
                        styleOverride = identity,
                        isKnownAdmin = isKnownAdmin,
                        textStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
                        defaultColor = effectiveNameDefaultColor,
                        fontWeight = FontWeight.SemiBold,
                        badgeSize = 14.dp,
                        animateBadge = animate,
                        showPresenceDot = false,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (rankBadge != null) {
                        com.example.ui.components.economy.CompactRankChip(
                            rank = rankBadge,
                            rankLabel = rankLabel.ifBlank { rankBadge.displayName },
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VerifiedIdentityName(
                            text = handleText,
                            profile = profile,
                            styleOverride = identity,
                            isKnownAdmin = isKnownAdmin,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            defaultColor = effectiveNameDefaultColor,
                            fontWeight = FontWeight.SemiBold,
                            badgeSize = 14.dp,
                            animateBadge = animate,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (rankBadge != null) {
                            com.example.ui.components.economy.CompactRankChip(
                                rank = rankBadge,
                                rankLabel = rankLabel.ifBlank { rankBadge.displayName },
                            )
                        }
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = KoriPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
