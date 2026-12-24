package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.media.MediaLinkKind
import com.example.core.media.MediaUrlNormalizer
import com.example.core.media.ProfileMediaFormatUtils
import com.example.core.media.ProfileMediaLimits
import com.example.core.media.RemoteMediaDurationProbe
import com.example.core.media.RemoteMediaDurationResult
import kotlinx.coroutines.delay
import com.example.domain.model.BannerAudioConfig
import com.example.domain.model.CosmeticPlacementBounds
import com.example.domain.model.CosmeticPlacementConfig
import com.example.domain.model.MediaSourceType
import com.example.domain.model.ModularFrameConfig
import com.example.domain.model.StoreCategory
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

internal enum class AdminCosmeticPreviewTarget(val label: String) {
    PROFILE("Perfil de usuario"),
    COMMENTS("Comentarios"),
}

internal data class CosmeticSlotDraft(
    val mediaType: MediaSourceType = MediaSourceType.PRESET,
    val mediaValue: String = "",
    val httpsUrlInput: String = "",
    val frameConfig: ModularFrameConfig = ModularFrameConfig(),
    val bannerAudio: BannerAudioConfig = BannerAudioConfig(),
    val audioUrlInput: String = "",
    val placementConfig: CosmeticPlacementConfig = CosmeticPlacementConfig(),
) {
    /**
     * Resolves the effective media value for preview & validation.
     * Automatically prefers normalized direct URLs for HTTPS inputs while preserving draft text.
     */
    fun effectiveMediaValue(allowVideoHint: Boolean = false): String = when (mediaType) {
        MediaSourceType.HTTPS_URL -> {
            val raw = httpsUrlInput.trim()
            if (raw.isEmpty()) {
                ""
            } else {
                val normalized = MediaUrlNormalizer.normalize(raw, expectAudio = false)
                normalized.resolvedUrl ?: raw
            }
        }
        MediaSourceType.DATA_URI -> mediaValue
        MediaSourceType.PRESET -> mediaValue
    }.let { v ->
        if (allowVideoHint && mediaType == MediaSourceType.HTTPS_URL && MediaUrlNormalizer.hasVideoHint(httpsUrlInput)) {
            MediaUrlNormalizer.applyVideoHint(v, true)
        } else {
            v
        }
    }
}

@Composable
internal fun AdminMediaUrlInputField(
    value: String,
    label: String,
    expectAudio: Boolean,
    allowVideoToggle: Boolean,
    testTag: String,
    onDurationProbeChange: (RemoteMediaDurationResult) -> Unit = {},
    onValueChange: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val analysis = remember(value, expectAudio) {
        MediaUrlNormalizer.normalize(value, expectAudio = expectAudio)
    }
    val hasInput = value.trim().isNotEmpty()
    val videoHintActive = allowVideoToggle &&
        value.isNotBlank() &&
        (MediaUrlNormalizer.hasVideoHint(value) || ProfileMediaFormatUtils.hasVideoFileExtension(analysis.resolvedUrl ?: value))

    val probeTargetUrl = analysis.resolvedUrl
    val shouldProbe = probeTargetUrl != null && RemoteMediaDurationProbe.shouldProbeUrl(
        url = probeTargetUrl,
        expectAudio = expectAudio,
        allowDirectProbe = allowVideoToggle || expectAudio,
    )
    var isProbingDuration by remember(probeTargetUrl, shouldProbe) { mutableStateOf(false) }
    var durationResult by remember(probeTargetUrl, shouldProbe) {
        mutableStateOf<RemoteMediaDurationResult>(
            if (shouldProbe && probeTargetUrl != null) {
                RemoteMediaDurationProbe.getCached(probeTargetUrl.substringBefore('#'))
                    ?: RemoteMediaDurationResult.Skipped
            } else {
                RemoteMediaDurationResult.Skipped
            },
        )
    }

    LaunchedEffect(probeTargetUrl, shouldProbe, expectAudio, allowVideoToggle) {
        if (!shouldProbe || probeTargetUrl == null) {
            isProbingDuration = false
            durationResult = RemoteMediaDurationResult.Skipped
            onDurationProbeChange(RemoteMediaDurationResult.Skipped)
            return@LaunchedEffect
        }
        val cached = RemoteMediaDurationProbe.getCached(probeTargetUrl.substringBefore('#'))
        if (cached != null) {
            isProbingDuration = false
            durationResult = cached
            onDurationProbeChange(cached)
            return@LaunchedEffect
        }
        isProbingDuration = true
        onDurationProbeChange(RemoteMediaDurationResult.Skipped)
        delay(450L)
        val probed = RemoteMediaDurationProbe.probe(
            rawUrl = probeTargetUrl,
            expectAudio = expectAudio,
            allowDirectProbe = allowVideoToggle || expectAudio,
        )
        durationResult = probed
        isProbingDuration = false
        onDurationProbeChange(probed)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = { Text("https://... (directo, GitHub, Dropbox, Drive)") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = presetTheme.primaryAccent,
                )
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            shape = RoundedCornerShape(14.dp),
            colors = adminInputColors(),
        )

        if (hasInput) {
            val badgeColor = when (analysis.detectedKind) {
                MediaLinkKind.IMAGE, MediaLinkKind.GIF, MediaLinkKind.VIDEO, MediaLinkKind.AUDIO -> KoriPalette.BadgeEmerald
                MediaLinkKind.DIRECT_URL -> presetTheme.primaryAccent
                MediaLinkKind.PAGE_WARNING -> KoriPalette.BadgeAmber
                MediaLinkKind.INVALID -> KoriPalette.ErrorRed
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = when (analysis.detectedKind) {
                                MediaLinkKind.PAGE_WARNING, MediaLinkKind.INVALID -> Icons.Rounded.WarningAmber
                                else -> Icons.Rounded.Check
                            },
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = when {
                                analysis.warning != null -> analysis.warning
                                analysis.wasRewritten -> analysis.rewriteNote ?: "Enlace directo listo."
                                analysis.detectedKind == MediaLinkKind.DIRECT_URL ->
                                    "URL https:// pública válida. Verifica que devuelva el archivo directo."
                                else -> "Enlace directo listo (${analysis.detectedKind.label})."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeColor.copy(alpha = 0.2f),
                        ) {
                            Text(
                                text = analysis.detectedKind.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }

                    if (analysis.wasRewritten && analysis.resolvedUrl != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = analysis.resolvedUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onValueChange(analysis.resolvedUrl) }
                                    .testTag("${testTag}_apply_rewrite"),
                                shape = RoundedCornerShape(10.dp),
                                color = presetTheme.primaryAccent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.5f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoFixHigh,
                                        contentDescription = null,
                                        tint = presetTheme.primaryAccent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Aplicar",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = presetTheme.primaryAccent,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (shouldProbe && (isProbingDuration || durationResult !is RemoteMediaDurationResult.Skipped)) {
            val maxLabel = ProfileMediaLimits.formatDurationShort(ProfileMediaLimits.MAX_EXTERNAL_MEDIA_DURATION_MS)
            val (statusText, statusColor) = when {
                isProbingDuration -> "Verificando duración (máx. $maxLabel)..." to KoriPalette.TextSecondary
                durationResult is RemoteMediaDurationResult.WithinLimit -> {
                    val d = (durationResult as RemoteMediaDurationResult.WithinLimit).durationMs
                    "Duración: ${ProfileMediaLimits.formatDurationShort(d)} / $maxLabel" to KoriPalette.BadgeEmerald
                }
                durationResult is RemoteMediaDurationResult.ExceedsLimit -> {
                    val d = (durationResult as RemoteMediaDurationResult.ExceedsLimit).durationMs
                    "Excede el máximo de $maxLabel (dura ${ProfileMediaLimits.formatDurationShort(d)}). Usa un archivo más corto." to KoriPalette.ErrorRed
                }
                else -> "Duración no reportada; la reproducción se limitará a $maxLabel." to KoriPalette.TextSecondary
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        if (allowVideoToggle && analysis.isValidPublicHttps && !ProfileMediaFormatUtils.hasVideoFileExtension(analysis.resolvedUrl ?: value)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        val base = analysis.resolvedUrl ?: value.trim()
                        onValueChange(MediaUrlNormalizer.applyVideoHint(base, !videoHintActive))
                    }
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tratar enlace como video",
                        style = MaterialTheme.typography.labelMedium,
                        color = KoriPalette.TextPrimary,
                    )
                    Text(
                        text = "Actívalo si la URL no termina en .mp4 o .webm.",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                    )
                }
                com.example.ui.theme.StyledSwitch(
                    checked = videoHintActive,
                    onCheckedChange = { enabled ->
                        val base = analysis.resolvedUrl ?: value.trim()
                        onValueChange(MediaUrlNormalizer.applyVideoHint(base, enabled))
                    },
                )
            }
        }
    }
}

@Composable
internal fun AdminPlacementCalibrationCard(
    activeSlotCategory: StoreCategory,
    isBundleMode: Boolean,
    previewTarget: AdminCosmeticPreviewTarget,
    placementConfig: CosmeticPlacementConfig,
    onSelectPreviewTarget: (AdminCosmeticPreviewTarget) -> Unit,
    onChange: (CosmeticPlacementConfig) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val isCommentBannerOnly = !isBundleMode && activeSlotCategory == StoreCategory.COMMENT_BANNER
    val isProfileMode = !isCommentBannerOnly && previewTarget == AdminCosmeticPreviewTarget.PROFILE
    val showFrameControls = isBundleMode || activeSlotCategory == StoreCategory.FRAME || activeSlotCategory == StoreCategory.AVATAR
    val showBannerControls = isBundleMode || activeSlotCategory == StoreCategory.BANNER || isCommentBannerOnly

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isCommentBannerOnly) "Encuadre en Comentarios" else "Calibrar Tamaño y Posición",
                        style = MaterialTheme.typography.titleMedium,
                        color = KoriPalette.TextPrimary,
                    )
                    Text(
                        text = when {
                            isCommentBannerOnly -> "Ajuste exclusivo del banner en la cabecera de comentarios"
                            isProfileMode -> "Editando cómo se verá en Perfil de usuario"
                            else -> "Editando cómo se verá en Comentarios"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = presetTheme.primaryAccent,
                    )
                }

                if (!isProfileMode && !isCommentBannerOnly) {
                    OutlinedButton(
                        onClick = {
                            onChange(
                                placementConfig.copy(
                                    commentScale = placementConfig.profileScale,
                                    commentOffsetX = placementConfig.profileOffsetX,
                                    commentOffsetY = placementConfig.profileOffsetY,
                                    commentBannerAlignX = placementConfig.bannerAlignX,
                                    commentBannerAlignY = placementConfig.bannerAlignY,
                                    commentBannerZoom = placementConfig.bannerZoom,
                                ),
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, presetTheme.glassBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = presetTheme.primaryAccent)
                        Spacer(Modifier.width(4.dp))
                        Text("Copiar perfil", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextPrimary)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            if (isCommentBannerOnly) {
                                onChange(
                                    placementConfig.copy(
                                        commentBannerAlignX = 0f,
                                        commentBannerAlignY = 0f,
                                        commentBannerZoom = 1f,
                                    ),
                                )
                            } else {
                                onChange(CosmeticPlacementConfig())
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, presetTheme.glassBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp), tint = KoriPalette.TextSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text("Restablecer", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary)
                    }
                }
            }

            if (!isCommentBannerOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AdminCosmeticPreviewTarget.entries.forEach { target ->
                        val selected = previewTarget == target
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectPreviewTarget(target) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                            border = BorderStroke(1.dp, if (selected) presetTheme.primaryAccent else presetTheme.glassBorder),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = target.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            if (showFrameControls) {
                val scale = if (isProfileMode) placementConfig.profileScale else placementConfig.commentScale
                val offsetX = if (isProfileMode) placementConfig.profileOffsetX else placementConfig.commentOffsetX
                val offsetY = if (isProfileMode) placementConfig.profileOffsetY else placementConfig.commentOffsetY

                CalibrationSlider(
                    label = "Tamaño del marco (${(scale * 100).toInt()}%)",
                    value = scale,
                    valueRange = CosmeticPlacementBounds.MIN_FRAME_SCALE..CosmeticPlacementBounds.MAX_FRAME_SCALE,
                    onValueChange = { v ->
                        onChange(
                            if (isProfileMode) placementConfig.copy(profileScale = v)
                            else placementConfig.copy(commentScale = v),
                        )
                    },
                )
                CalibrationSlider(
                    label = "Posición horizontal X (${(offsetX * 100).toInt()}%)",
                    value = offsetX,
                    valueRange = -CosmeticPlacementBounds.MAX_FRAME_OFFSET..CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                    onValueChange = { v ->
                        onChange(
                            if (isProfileMode) placementConfig.copy(profileOffsetX = v)
                            else placementConfig.copy(commentOffsetX = v),
                        )
                    },
                )
                CalibrationSlider(
                    label = "Posición vertical Y (${(offsetY * 100).toInt()}%)",
                    value = offsetY,
                    valueRange = -CosmeticPlacementBounds.MAX_FRAME_OFFSET..CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                    onValueChange = { v ->
                        onChange(
                            if (isProfileMode) placementConfig.copy(profileOffsetY = v)
                            else placementConfig.copy(commentOffsetY = v),
                        )
                    },
                )
            }

            if (showBannerControls) {
                val zoom = if (isProfileMode) placementConfig.bannerZoom else placementConfig.commentBannerZoom
                val alignX = if (isProfileMode) placementConfig.bannerAlignX else placementConfig.commentBannerAlignX
                val alignY = if (isProfileMode) placementConfig.bannerAlignY else placementConfig.commentBannerAlignY

                CalibrationSlider(
                    label = "Zoom del banner (${String.format("%.2fx", zoom)})",
                    value = zoom,
                    valueRange = CosmeticPlacementBounds.MIN_BANNER_ZOOM..CosmeticPlacementBounds.MAX_BANNER_ZOOM,
                    onValueChange = { v ->
                        onChange(
                            if (isProfileMode) placementConfig.copy(bannerZoom = v)
                            else placementConfig.copy(commentBannerZoom = v),
                        )
                    },
                )
                CalibrationSlider(
                    label = "Encuadre horizontal (${(alignX * 100).toInt()}%)",
                    value = alignX,
                    valueRange = -1.0f..1.0f,
                    onValueChange = { v ->
                        onChange(
                            if (isProfileMode) placementConfig.copy(bannerAlignX = v)
                            else placementConfig.copy(commentBannerAlignX = v),
                        )
                    },
                )
                CalibrationSlider(
                    label = "Encuadre vertical (${(alignY * 100).toInt()}%)",
                    value = alignY,
                    valueRange = -1.0f..1.0f,
                    onValueChange = { v ->
                        onChange(
                            if (isProfileMode) placementConfig.copy(bannerAlignY = v)
                            else placementConfig.copy(commentBannerAlignY = v),
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun CalibrationSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = KoriPalette.TextSecondary,
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = presetTheme.primaryAccent,
                activeTrackColor = presetTheme.primaryAccent,
            ),
        )
    }
}

@Composable
internal fun BundleSlotIncludeChip(
    label: String,
    included: Boolean,
    testTag: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (included) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
        border = BorderStroke(
            1.dp,
            if (included) presetTheme.primaryAccent else presetTheme.glassBorder,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (included) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = presetTheme.primaryAccent,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (included) FontWeight.Bold else FontWeight.Medium,
                color = if (included) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun BundlePartEditorTabs(
    includedSlots: List<StoreCategory>,
    selectedSlot: StoreCategory,
    onSelectSlot: (StoreCategory) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        includedSlots.forEach { slot ->
            val selected = selectedSlot == slot
            Surface(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectSlot(slot) }
                    .testTag("admin_bundle_edit_${slot.name.lowercase()}"),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Editar ${slot.singularLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
