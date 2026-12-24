package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.media.ProfileMediaFormatUtils
import com.example.core.media.ProfileMediaLimits
import com.example.data.local.AnimatedMediaMetadata
import com.example.data.local.AnimatedSourceKind
import com.example.data.local.BannerVideoMetadata
import com.example.data.local.ProfileImageKind
import com.example.domain.model.CosmeticPlacementConfig
import com.example.domain.model.PublicUserProfile
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import java.util.Locale
import kotlin.math.min

@Composable
internal fun VideoBannerImportStudioBody(
    metadata: BannerVideoMetadata,
    initialPlacement: CosmeticPlacementConfig,
    isCompressing: Boolean,
    progressFraction: Float,
    progressLabel: String,
    saveError: String?,
    onCancel: () -> Unit,
    onCompressAndSave: (
        trimStartMs: Long,
        trimDurationMs: Long,
        includeAudio: Boolean,
        alignX: Float,
        alignY: Float,
        zoom: Float,
        finalPlacement: CosmeticPlacementConfig,
    ) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val maxBannerSec = ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS / 1000L
    val maxDurMs = min(metadata.durationMs, ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS).coerceAtLeast(500L)
    var trimStartMs by remember(metadata) { mutableFloatStateOf(0f) }
    var trimDurationMs by remember(metadata) { mutableFloatStateOf(maxDurMs.toFloat()) }
    var includeAudio by remember(metadata) { mutableStateOf(metadata.hasAudio) }
    var previewMuted by remember(metadata) { mutableStateOf(false) }

    var alignX by remember(initialPlacement) { mutableFloatStateOf(initialPlacement.bannerAlignX) }
    var alignY by remember(initialPlacement) { mutableFloatStateOf(initialPlacement.bannerAlignY) }
    var zoom by remember(initialPlacement) { mutableFloatStateOf(initialPlacement.bannerZoom.coerceIn(1f, 2.2f)) }

    val maxStartMs = (metadata.durationMs - trimDurationMs.toLong()).coerceAtLeast(0L)
    val safeStartMs = trimStartMs.toLong().coerceIn(0L, maxStartMs)
    val safeEndMs = (safeStartMs + trimDurationMs.toLong()).coerceAtMost(metadata.durationMs)

    val gestureMod = Modifier.pointerInput(alignX, alignY, zoom) {
        detectTransformGestures { _, pan, gestureZoom, _ ->
            if (isCompressing) return@detectTransformGestures
            val nextZoom = (zoom * gestureZoom).coerceIn(1f, 2.2f)
            val sensitivity = (1.6f / nextZoom).coerceIn(0.45f, 1.6f)
            alignX = (alignX - (pan.x / size.width.coerceAtLeast(1)) * sensitivity).coerceIn(-1f, 1f)
            alignY = (alignY - (pan.y / size.height.coerceAtLeast(1)) * sensitivity).coerceIn(-1f, 1f)
            zoom = nextZoom
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onCancel, enabled = !isCompressing) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancelar", tint = KoriPalette.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Banner de video (WebM)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Máx. $maxBannerSec s • Compresión VP8 + Opus optimizada",
                    style = MaterialTheme.typography.labelSmall,
                    color = presetTheme.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = presetTheme.primaryAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.35f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = presetTheme.primaryAccent,
                    modifier = Modifier.padding(8.dp).size(16.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Live looping video preview with crop/zoom gesture
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(RoundedCornerShape(18.dp))
                    .clipToBounds()
                    .background(presetTheme.bgBottom)
                    .border(1.dp, presetTheme.primaryAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .then(gestureMod),
            ) {
                ProfileBannerVideoSurface(
                    mediaValue = "",
                    directUri = metadata.uri,
                    enabled = !isCompressing,
                    muted = previewMuted || !includeAudio,
                    volume = 0.85f,
                    alignX = alignX,
                    alignY = alignY,
                    zoom = zoom,
                    trimStartMs = safeStartMs,
                    trimEndMs = safeEndMs,
                    modifier = Modifier.fillMaxSize(),
                )
                if (metadata.hasAudio && includeAudio) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(48.dp)
                            .clip(CircleShape),
                        shape = CircleShape,
                        color = presetTheme.glassSurfaceElevated.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, presetTheme.glassBorder),
                        onClick = { previewMuted = !previewMuted },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (previewMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (previewMuted) "Activar sonido" else "Silenciar",
                                tint = if (previewMuted) KoriPalette.TextSecondary else presetTheme.primaryAccent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = presetTheme.bgBottom.copy(alpha = 0.82f),
                ) {
                    Text(
                        text = String.format(Locale.US, "Fragmento: %.1fs (%.1fs → %.1fs)", trimDurationMs / 1000f, safeStartMs / 1000f, safeEndMs / 1000f),
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Source vs Target Specs card
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Origen: ${metadata.width}×${metadata.height} • ${String.format(Locale.US, "%.1fs", metadata.durationMs / 1000f)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                        if (metadata.fileSizeBytes > 0L) {
                            Text(
                                text = ProfileMediaFormatUtils.formatByteSize(metadata.fileSizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.BadgeAmber,
                            )
                        }
                    }
                    Text(
                        text = "Salida: WebM VP8${if (includeAudio && metadata.hasAudio) " + Opus" else ""} • Máx. ${ProfileMediaFormatUtils.formatByteSize(ProfileMediaLimits.MAX_BANNER_VIDEO_RAW_BYTES.toLong())}. Se ajusta automáticamente resolución, fps y bitrate para mantener nitidez sin pesar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = KoriPalette.TextSecondary,
                    )
                    Text(
                        text = "Arrastra o pellizca la vista previa para encuadrar el video.",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextMuted,
                    )
                }
            }

            // Trim controls
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Recorte (máximo $maxBannerSec segundos)",
                        style = MaterialTheme.typography.labelLarge,
                        color = KoriPalette.TextPrimary,
                    )
                    Text(
                        text = "Duración: ${String.format(Locale.US, "%.1f s", trimDurationMs / 1000f)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                    )
                    Slider(
                        value = trimDurationMs,
                        onValueChange = {
                            trimDurationMs = it.coerceIn(500f, maxDurMs.toFloat())
                            val newMaxStart = (metadata.durationMs - trimDurationMs.toLong()).coerceAtLeast(0L).toFloat()
                            if (trimStartMs > newMaxStart) trimStartMs = newMaxStart
                        },
                        enabled = !isCompressing && maxDurMs > 1000L,
                        valueRange = 1000f.coerceAtMost(maxDurMs.toFloat())..maxDurMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = presetTheme.primaryAccent,
                            activeTrackColor = presetTheme.primaryAccent,
                        ),
                    )

                    if (maxStartMs > 100L) {
                        Text(
                            text = "Inicio: ${String.format(Locale.US, "%.1f s", safeStartMs / 1000f)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                        Slider(
                            value = trimStartMs.coerceIn(0f, maxStartMs.toFloat()),
                            onValueChange = { trimStartMs = it },
                            enabled = !isCompressing,
                            valueRange = 0f..maxStartMs.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = presetTheme.primaryAccent,
                                activeTrackColor = presetTheme.primaryAccent,
                            ),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Incluir audio comprimido (Opus)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (metadata.hasAudio) KoriPalette.TextPrimary else KoriPalette.TextMuted,
                            )
                            Text(
                                text = if (metadata.hasAudio) {
                                    "Sustituye la pista de audio separada del banner."
                                } else {
                                    "Este video no contiene pista de audio."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextMuted,
                            )
                        }
                        com.example.ui.theme.StyledSwitch(
                            checked = includeAudio && metadata.hasAudio,
                            enabled = metadata.hasAudio && !isCompressing,
                            onCheckedChange = { includeAudio = it },
                        )
                    }
                }
            }

            if (isCompressing) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    borderColor = presetTheme.primaryAccent.copy(alpha = 0.5f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { progressFraction.coerceIn(0.05f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = presetTheme.primaryAccent,
                            trackColor = presetTheme.glassSurfaceElevated,
                        )
                        Text(
                            text = progressLabel.ifBlank { "Comprimiendo video a WebM…" },
                            style = MaterialTheme.typography.labelSmall,
                            color = presetTheme.primaryAccent,
                        )
                    }
                }
            }

            saveError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.ErrorRed,
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !isCompressing,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, presetTheme.glassBorder),
            ) {
                Text("Cancelar", color = KoriPalette.TextSecondary)
            }
            Button(
                onClick = {
                    val finalPlacement = initialPlacement.copy(
                        bannerAlignX = alignX.coerceIn(-1f, 1f),
                        bannerAlignY = alignY.coerceIn(-1f, 1f),
                        bannerZoom = zoom.coerceIn(1f, 2.2f),
                    ).clamped()
                    onCompressAndSave(
                        safeStartMs,
                        trimDurationMs.toLong(),
                        includeAudio && metadata.hasAudio,
                        alignX,
                        alignY,
                        zoom,
                        finalPlacement,
                    )
                },
                enabled = !isCompressing,
                modifier = Modifier
                    .weight(1.4f)
                    .heightIn(min = 48.dp)
                    .testTag("studio_compress_video_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = presetTheme.primaryAccent,
                    contentColor = presetTheme.onPrimaryAccent,
                ),
            ) {
                if (isCompressing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = presetTheme.onPrimaryAccent)
                } else {
                    Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isCompressing) "Comprimiendo…" else "Comprimir a WebM", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun AnimatedImageImportStudioBody(
    kind: ProfileImageKind,
    metadata: AnimatedMediaMetadata,
    profileContext: PublicUserProfile,
    initialPlacement: CosmeticPlacementConfig,
    isCompressing: Boolean,
    progressFraction: Float,
    progressLabel: String,
    saveError: String?,
    onCancel: () -> Unit,
    onCompressAndSave: (
        alignX: Float,
        alignY: Float,
        zoom: Float,
        trimStartMs: Long,
        trimDurationMs: Long,
        finalPlacement: CosmeticPlacementConfig,
    ) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val context = LocalContext.current
    val maxAllowedDurationMs = ProfileMediaLimits.maxDurationMsFor(
        isBanner = kind == ProfileImageKind.BANNER,
        isVideo = metadata.sourceKind == AnimatedSourceKind.VIDEO,
    )
    val maxAllowedSec = maxAllowedDurationMs / 1000L
    val maxDurMs = min(metadata.durationMs, maxAllowedDurationMs).coerceAtLeast(500L)
    var trimStartMs by remember(metadata) { mutableFloatStateOf(0f) }
    var trimDurationMs by remember(metadata) { mutableFloatStateOf(maxDurMs.toFloat()) }
    var alignX by remember(initialPlacement) { mutableFloatStateOf(0f) }
    var alignY by remember(initialPlacement) { mutableFloatStateOf(0f) }
    var zoom by remember(initialPlacement) { mutableFloatStateOf(1f) }
    val maxStartMs = (metadata.durationMs - trimDurationMs.toLong()).coerceAtLeast(0L)
    val safeStartMs = trimStartMs.toLong().coerceIn(0L, maxStartMs)
    val safeEndMs = (safeStartMs + trimDurationMs.toLong()).coerceAtMost(metadata.durationMs)

    val title = when (kind) {
        ProfileImageKind.AVATAR -> "Avatar en movimiento"
        ProfileImageKind.FRAME -> "Marco en movimiento"
        ProfileImageKind.BANNER -> "Banner animado"
    }
    val maxRawBytes = when (kind) {
        ProfileImageKind.AVATAR -> ProfileMediaLimits.MAX_AVATAR_RAW_BYTES
        ProfileImageKind.FRAME -> ProfileMediaLimits.MAX_FRAME_RAW_BYTES
        ProfileImageKind.BANNER -> ProfileMediaLimits.MAX_BANNER_IMAGE_RAW_BYTES
    }

    val previewShape = if (kind == ProfileImageKind.AVATAR) CircleShape else RoundedCornerShape(18.dp)
    val previewModifier = when (kind) {
        ProfileImageKind.AVATAR -> Modifier.size(180.dp)
        ProfileImageKind.FRAME -> Modifier.size(192.dp)
        ProfileImageKind.BANNER -> Modifier.fillMaxWidth().aspectRatio(2f)
    }

    val gestureMod = Modifier.pointerInput(alignX, alignY, zoom) {
        detectTransformGestures { _, pan, gestureZoom, _ ->
            if (isCompressing || kind == ProfileImageKind.FRAME) return@detectTransformGestures
            val nextZoom = (zoom * gestureZoom).coerceIn(1f, 3f)
            val sensitivity = (1.6f / nextZoom).coerceIn(0.45f, 1.6f)
            alignX = (alignX - (pan.x / size.width.coerceAtLeast(1)) * sensitivity).coerceIn(-1f, 1f)
            alignY = (alignY - (pan.y / size.height.coerceAtLeast(1)) * sensitivity).coerceIn(-1f, 1f)
            zoom = nextZoom
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onCancel, enabled = !isCompressing) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancelar", tint = KoriPalette.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${metadata.sourceKind.label} • Compresión automática a WebP animado",
                    style = MaterialTheme.typography.labelSmall,
                    color = presetTheme.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = presetTheme.primaryAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.35f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Animation,
                    contentDescription = null,
                    tint = presetTheme.primaryAccent,
                    modifier = Modifier.padding(8.dp).size(16.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Animated Preview Box
            Box(
                modifier = previewModifier
                    .clip(previewShape)
                    .clipToBounds()
                    .background(presetTheme.bgBottom)
                    .border(1.5.dp, presetTheme.primaryAccent.copy(alpha = 0.55f), previewShape)
                    .then(gestureMod),
                contentAlignment = Alignment.Center,
            ) {
                if (kind == ProfileImageKind.FRAME) {
                    ProfileAvatarImage(
                        avatarType = profileContext.avatarType,
                        avatarValue = profileContext.avatarValue,
                        username = profileContext.username,
                        sizeHintDp = 152.dp,
                        modifier = Modifier.size(152.dp).clip(CircleShape),
                    )
                }

                if (metadata.sourceKind == AnimatedSourceKind.VIDEO) {
                    ProfileBannerVideoSurface(
                        mediaValue = "",
                        directUri = metadata.sourceUri,
                        enabled = !isCompressing,
                        muted = true,
                        alignX = alignX,
                        alignY = alignY,
                        zoom = zoom,
                        trimStartMs = safeStartMs,
                        trimEndMs = safeEndMs,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (metadata.rawBytes != null) {
                    val req = remember(metadata.rawBytes, context) {
                        ImageRequest.Builder(context)
                            .data(metadata.rawBytes)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = title,
                        contentScale = if (kind == ProfileImageKind.FRAME) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Format & Compression Summary
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${metadata.sourceKind.label} • ${metadata.width}×${metadata.height}",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                        Text(
                            text = ProfileMediaFormatUtils.formatByteSize(metadata.rawSizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.BadgeAmber,
                        )
                    }
                    Text(
                        text = "Formatos admitidos: GIF, WebP animado, HEIF/HEIC, APNG y clips MP4/WebM/MOV (≤ $maxAllowedSec s). Si supera ${ProfileMediaFormatUtils.formatByteSize(maxRawBytes.toLong())}, se comprime automáticamente a WebP animado${if (kind.preserveAlpha) " con transparencia" else ""}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = KoriPalette.TextSecondary,
                    )
                }
            }

            if (metadata.isTrimmable || metadata.sourceKind == AnimatedSourceKind.VIDEO) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Recorte de animación (máx. $maxAllowedSec s)",
                            style = MaterialTheme.typography.labelLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = String.format(Locale.US, "Duración: %.1f s (%.1f → %.1f s)", trimDurationMs / 1000f, safeStartMs / 1000f, safeEndMs / 1000f),
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                        Slider(
                            value = trimDurationMs,
                            onValueChange = {
                                trimDurationMs = it.coerceIn(500f, maxDurMs.toFloat())
                                val newMax = (metadata.durationMs - trimDurationMs.toLong()).coerceAtLeast(0L).toFloat()
                                if (trimStartMs > newMax) trimStartMs = newMax
                            },
                            enabled = !isCompressing && maxDurMs > 1000L,
                            valueRange = 1000f.coerceAtMost(maxDurMs.toFloat())..maxDurMs.toFloat(),
                            colors = SliderDefaults.colors(thumbColor = presetTheme.primaryAccent, activeTrackColor = presetTheme.primaryAccent),
                        )
                        if (maxStartMs > 100L) {
                            Slider(
                                value = trimStartMs.coerceIn(0f, maxStartMs.toFloat()),
                                onValueChange = { trimStartMs = it },
                                enabled = !isCompressing,
                                valueRange = 0f..maxStartMs.toFloat(),
                                colors = SliderDefaults.colors(thumbColor = presetTheme.primaryAccent, activeTrackColor = presetTheme.primaryAccent),
                            )
                        }
                    }
                }
            }

            if (isCompressing) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    borderColor = presetTheme.primaryAccent.copy(alpha = 0.5f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { progressFraction.coerceIn(0.05f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = presetTheme.primaryAccent,
                            trackColor = presetTheme.glassSurfaceElevated,
                        )
                        Text(
                            text = progressLabel.ifBlank { "Comprimiendo animación…" },
                            style = MaterialTheme.typography.labelSmall,
                            color = presetTheme.primaryAccent,
                        )
                    }
                }
            }

            saveError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.ErrorRed,
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !isCompressing,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, presetTheme.glassBorder),
            ) {
                Text("Cancelar", color = KoriPalette.TextSecondary)
            }
            Button(
                onClick = {
                    val finalPlacement = if (kind == ProfileImageKind.BANNER) {
                        initialPlacement.copy(
                            bannerAlignX = alignX.coerceIn(-1f, 1f),
                            bannerAlignY = alignY.coerceIn(-1f, 1f),
                            bannerZoom = zoom.coerceIn(1f, 2.2f),
                        ).clamped()
                    } else {
                        initialPlacement.clamped()
                    }
                    onCompressAndSave(alignX, alignY, zoom, safeStartMs, trimDurationMs.toLong(), finalPlacement)
                },
                enabled = !isCompressing,
                modifier = Modifier
                    .weight(1.4f)
                    .heightIn(min = 48.dp)
                    .testTag("studio_compress_animated_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = presetTheme.primaryAccent,
                    contentColor = presetTheme.onPrimaryAccent,
                ),
            ) {
                if (isCompressing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = presetTheme.onPrimaryAccent)
                } else {
                    Icon(Icons.Rounded.Animation, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isCompressing) "Optimizando…" else "Comprimir y guardar", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
