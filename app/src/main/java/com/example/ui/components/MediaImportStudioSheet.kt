package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import com.example.data.local.AnimatedMediaMetadata
import com.example.data.local.AnimatedMediaProcessor
import com.example.data.local.BannerVideoMetadata
import com.example.data.local.BannerVideoProcessor
import com.example.data.local.ProfileImageKind
import com.example.data.local.ProfileImageProcessor
import com.example.domain.model.BannerAudioConfig
import com.example.domain.model.CosmeticPlacementBounds
import com.example.domain.model.CosmeticPlacementConfig
import com.example.domain.model.PublicUserProfile
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface ImportedMediaDraft {
    data class ImageDraft(
        val kind: ProfileImageKind,
        val sourceBitmap: Bitmap,
        val initialPlacement: CosmeticPlacementConfig,
    ) : ImportedMediaDraft

    data class AnimatedImageDraft(
        val kind: ProfileImageKind,
        val metadata: AnimatedMediaMetadata,
        val initialPlacement: CosmeticPlacementConfig,
    ) : ImportedMediaDraft

    data class VideoBannerDraft(
        val metadata: BannerVideoMetadata,
        val initialPlacement: CosmeticPlacementConfig,
    ) : ImportedMediaDraft

    data class AudioDraft(
        val audioConfig: BannerAudioConfig,
    ) : ImportedMediaDraft
}

private enum class StudioPreviewTarget(val label: String) {
    PROFILE("Vista Perfil"),
    COMMENT("Vista Comentario"),
}

/**
 * Full-screen interactive adjustment studio opened immediately after importing media.
 * Uses a non-sheet Dialog so drag and pinch gestures never conflict with sheet dismissal.
 */
@Composable
fun MediaImportStudioDialog(
    draft: ImportedMediaDraft,
    profileContext: PublicUserProfile,
    onDismiss: () -> Unit,
    onCommitImage: (kind: ProfileImageKind, dataUri: String, placementConfig: CosmeticPlacementConfig) -> Unit,
    onCommitAudio: (audioConfig: BannerAudioConfig) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSaving by remember(draft) { mutableStateOf(false) }
    var saveError by remember(draft) { mutableStateOf<String?>(null) }
    var progressFraction by remember(draft) { mutableFloatStateOf(0f) }
    var progressLabel by remember(draft) { mutableStateOf("") }

    // Safely release uncropped preview bitmap when this draft leaves composition.
    if (draft is ImportedMediaDraft.ImageDraft) {
        DisposableEffect(draft.sourceBitmap) {
            onDispose {
                if (!draft.sourceBitmap.isRecycled) {
                    draft.sourceBitmap.recycle()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isSaving,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(presetTheme.bgBottom)
                .testTag("media_import_studio_dialog"),
            color = presetTheme.bgBottom,
        ) {
            when (draft) {
                is ImportedMediaDraft.ImageDraft -> {
                    ImageImportStudioBody(
                        draft = draft,
                        profileContext = profileContext,
                        isSaving = isSaving,
                        saveError = saveError,
                        onCancel = { if (!isSaving) onDismiss() },
                        onSaveFrame = { updatedPlacement ->
                            if (isSaving || draft.sourceBitmap.isRecycled) return@ImageImportStudioBody
                            scope.launch {
                                isSaving = true
                                saveError = null
                                ProfileImageProcessor.encodeFrameBitmap(draft.sourceBitmap).fold(
                                    onSuccess = { dataUri ->
                                        onCommitImage(draft.kind, dataUri, updatedPlacement.clamped())
                                        isSaving = false
                                    },
                                    onFailure = { err ->
                                        saveError = err.localizedMessage ?: "No se pudo codificar el marco."
                                        isSaving = false
                                    },
                                )
                            }
                        },
                        onSaveCrop = { alignX, alignY, zoom, finalPlacement ->
                            if (isSaving || draft.sourceBitmap.isRecycled) return@ImageImportStudioBody
                            scope.launch {
                                isSaving = true
                                saveError = null
                                ProfileImageProcessor.encodeCroppedAvatarOrBanner(
                                    source = draft.sourceBitmap,
                                    kind = draft.kind,
                                    alignX = alignX,
                                    alignY = alignY,
                                    zoom = zoom,
                                ).fold(
                                    onSuccess = { dataUri ->
                                        onCommitImage(draft.kind, dataUri, finalPlacement.clamped())
                                        isSaving = false
                                    },
                                    onFailure = { err ->
                                        saveError = err.localizedMessage ?: "No se pudo codificar la imagen."
                                        isSaving = false
                                    },
                                )
                            }
                        },
                    )
                }

                is ImportedMediaDraft.AnimatedImageDraft -> {
                    AnimatedImageImportStudioBody(
                        kind = draft.kind,
                        metadata = draft.metadata,
                        profileContext = profileContext,
                        initialPlacement = draft.initialPlacement,
                        isCompressing = isSaving,
                        progressFraction = progressFraction,
                        progressLabel = progressLabel,
                        saveError = saveError,
                        onCancel = { if (!isSaving) onDismiss() },
                        onCompressAndSave = { alignX, alignY, zoom, trimStartMs, trimDurationMs, finalPlacement ->
                            if (isSaving) return@AnimatedImageImportStudioBody
                            scope.launch {
                                isSaving = true
                                saveError = null
                                progressFraction = 0.08f
                                progressLabel = "Analizando fotogramas…"
                                AnimatedMediaProcessor.compressAnimatedMedia(
                                    context = context,
                                    metadata = draft.metadata,
                                    kind = draft.kind,
                                    alignX = alignX,
                                    alignY = alignY,
                                    zoom = zoom,
                                    trimStartMs = trimStartMs,
                                    trimDurationMs = trimDurationMs,
                                    onProgress = { frac, msg ->
                                        progressFraction = frac
                                        progressLabel = msg
                                    },
                                ).fold(
                                    onSuccess = { encoded ->
                                        onCommitImage(draft.kind, encoded.dataUri, finalPlacement.clamped())
                                        isSaving = false
                                    },
                                    onFailure = { err ->
                                        saveError = err.localizedMessage ?: "No se pudo comprimir la animación."
                                        isSaving = false
                                    },
                                )
                            }
                        },
                    )
                }

                is ImportedMediaDraft.VideoBannerDraft -> {
                    VideoBannerImportStudioBody(
                        metadata = draft.metadata,
                        initialPlacement = draft.initialPlacement,
                        isCompressing = isSaving,
                        progressFraction = progressFraction,
                        progressLabel = progressLabel,
                        saveError = saveError,
                        onCancel = { if (!isSaving) onDismiss() },
                        onCompressAndSave = { trimStartMs, trimDurationMs, includeAudio, alignX, alignY, zoom, finalPlacement ->
                            if (isSaving) return@VideoBannerImportStudioBody
                            scope.launch {
                                isSaving = true
                                saveError = null
                                progressFraction = 0.08f
                                progressLabel = "Preparando codificador WebM…"
                                BannerVideoProcessor.compressToWebmBanner(
                                    context = context,
                                    metadata = draft.metadata,
                                    trimStartMs = trimStartMs,
                                    trimDurationMs = trimDurationMs,
                                    includeAudio = includeAudio,
                                    alignX = alignX,
                                    alignY = alignY,
                                    zoom = zoom,
                                    onProgress = { frac, msg ->
                                        progressFraction = frac
                                        progressLabel = msg
                                    },
                                ).fold(
                                    onSuccess = { encoded ->
                                        onCommitImage(ProfileImageKind.BANNER, encoded.dataUri, finalPlacement.clamped())
                                        isSaving = false
                                    },
                                    onFailure = { err ->
                                        saveError = err.localizedMessage ?: "No se pudo comprimir el video a WebM."
                                        isSaving = false
                                    },
                                )
                            }
                        },
                    )
                }

                is ImportedMediaDraft.AudioDraft -> {
                    AudioImportStudioBody(
                        initialAudio = draft.audioConfig,
                        profileContext = profileContext,
                        onCancel = onDismiss,
                        onSave = { updatedAudio ->
                            onCommitAudio(updatedAudio.clamped())
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    title: String,
    subtitle: String,
    isSaving: Boolean,
    onCancel: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = onCancel,
            enabled = !isSaving,
            modifier = Modifier.testTag("studio_close_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancelar importación",
                tint = KoriPalette.TextPrimary,
            )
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
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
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
                imageVector = Icons.Rounded.OpenWith,
                contentDescription = null,
                tint = presetTheme.primaryAccent,
                modifier = Modifier
                    .padding(8.dp)
                    .size(16.dp),
            )
        }
    }
}

@Composable
private fun StudioPreviewToggle(
    selectedTarget: StudioPreviewTarget,
    onSelect: (StudioPreviewTarget) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StudioPreviewTarget.entries.forEach { target ->
            val selected = selectedTarget == target
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(target) }
                    .testTag("studio_target_${target.name.lowercase()}"),
                shape = RoundedCornerShape(14.dp),
                color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) presetTheme.primaryAccent else presetTheme.glassBorder,
                ),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = target.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageImportStudioBody(
    draft: ImportedMediaDraft.ImageDraft,
    profileContext: PublicUserProfile,
    isSaving: Boolean,
    saveError: String?,
    onCancel: () -> Unit,
    onSaveFrame: (CosmeticPlacementConfig) -> Unit,
    onSaveCrop: (alignX: Float, alignY: Float, zoom: Float, placement: CosmeticPlacementConfig) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val imageBitmap = remember(draft.sourceBitmap) { draft.sourceBitmap.asImageBitmap() }
    var target by remember(draft.kind) { mutableStateOf(StudioPreviewTarget.PROFILE) }

    // Frame placement state (independent for Perfil and Comentario)
    var placement by remember(draft) { mutableStateOf(draft.initialPlacement.clamped()) }

    // Manual uncropped pan/zoom state for Avatar and Banner
    var cropAlignX by remember(draft) { mutableFloatStateOf(0f) }
    var cropAlignY by remember(draft) { mutableFloatStateOf(0f) }
    var cropZoom by remember(draft) { mutableFloatStateOf(1f) }

    val (title, subtitle) = when (draft.kind) {
        ProfileImageKind.FRAME -> "Ajustar marco" to "Arrastra y pellizca para encajar tamaño y posición"
        ProfileImageKind.BANNER -> "Encuadrar banner" to "Mueve y acerca la imagen antes de recortar"
        ProfileImageKind.AVATAR -> "Encuadrar avatar" to "Centra tu imagen dentro del marco actual"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        StudioTopBar(
            title = title,
            subtitle = subtitle,
            isSaving = isSaving,
            onCancel = onCancel,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (draft.kind == ProfileImageKind.FRAME || draft.kind == ProfileImageKind.BANNER) {
                StudioPreviewToggle(
                    selectedTarget = target,
                    onSelect = { target = it },
                )
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                borderColor = presetTheme.primaryAccent.copy(alpha = 0.35f),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (draft.kind == ProfileImageKind.FRAME) {
                                "Arrastra sobre el marco o usa los deslizadores"
                            } else {
                                "Arrastra la imagen o pellizca para acercar"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    AnimatedContent(
                        targetState = if (draft.kind == ProfileImageKind.AVATAR) StudioPreviewTarget.PROFILE else target,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "studio_preview_switch",
                    ) { activeTarget ->
                        when (draft.kind) {
                            ProfileImageKind.FRAME -> FrameInteractivePreview(
                                frameBitmap = imageBitmap,
                                profile = profileContext,
                                target = activeTarget,
                                placement = placement,
                                onPlacementChange = { placement = it.clamped() },
                            )

                            ProfileImageKind.BANNER -> BannerInteractivePreview(
                                bannerBitmap = imageBitmap,
                                profile = profileContext,
                                target = activeTarget,
                                alignX = cropAlignX,
                                alignY = cropAlignY,
                                zoom = cropZoom,
                                onTransformChange = { nx, ny, nz ->
                                    cropAlignX = nx.coerceIn(-1f, 1f)
                                    cropAlignY = ny.coerceIn(-1f, 1f)
                                    cropZoom = nz.coerceIn(1f, 3f)
                                },
                            )

                            ProfileImageKind.AVATAR -> AvatarInteractivePreview(
                                avatarBitmap = imageBitmap,
                                profile = profileContext,
                                alignX = cropAlignX,
                                alignY = cropAlignY,
                                zoom = cropZoom,
                                onTransformChange = { nx, ny, nz ->
                                    cropAlignX = nx.coerceIn(-1f, 1f)
                                    cropAlignY = ny.coerceIn(-1f, 1f)
                                    cropZoom = nz.coerceIn(1f, 3f)
                                },
                            )
                        }
                    }
                }
            }

            // Fine-tuning sliders card
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (draft.kind == ProfileImageKind.FRAME) {
                        val isProfile = target == StudioPreviewTarget.PROFILE
                        val scale = if (isProfile) placement.profileScale else placement.commentScale
                        val offsetX = if (isProfile) placement.profileOffsetX else placement.commentOffsetX
                        val offsetY = if (isProfile) placement.profileOffsetY else placement.commentOffsetY

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isProfile) "Ajuste fino (Perfil)" else "Ajuste fino (Comentario)",
                                style = MaterialTheme.typography.titleSmall,
                                color = KoriPalette.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(
                                onClick = {
                                    placement = if (isProfile) {
                                        placement.copy(
                                            commentScale = placement.profileScale,
                                            commentOffsetX = placement.profileOffsetX,
                                            commentOffsetY = placement.profileOffsetY,
                                        ).clamped()
                                    } else {
                                        placement.copy(
                                            commentScale = placement.profileScale,
                                            commentOffsetX = placement.profileOffsetX,
                                            commentOffsetY = placement.profileOffsetY,
                                        ).clamped()
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                border = BorderStroke(1.dp, presetTheme.glassBorder),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = presetTheme.primaryAccent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isProfile) "Copiar a Coment." else "Copiar de Perfil",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = presetTheme.primaryAccent,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        StudioSlider(
                            label = "Tamaño del marco",
                            valueText = "${(scale * 100).roundToInt()}%",
                            value = scale,
                            valueRange = CosmeticPlacementBounds.MIN_FRAME_SCALE..CosmeticPlacementBounds.MAX_FRAME_SCALE,
                            onValueChange = { v ->
                                placement = (if (isProfile) {
                                    placement.copy(profileScale = v)
                                } else {
                                    placement.copy(commentScale = v)
                                }).clamped()
                            },
                        )
                        StudioSlider(
                            label = "Posición horizontal (X)",
                            valueText = "${(offsetX * 100).roundToInt()}%",
                            value = offsetX,
                            valueRange = -CosmeticPlacementBounds.MAX_FRAME_OFFSET..CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                            onValueChange = { v ->
                                placement = (if (isProfile) {
                                    placement.copy(profileOffsetX = v)
                                } else {
                                    placement.copy(commentOffsetX = v)
                                }).clamped()
                            },
                        )
                        StudioSlider(
                            label = "Posición vertical (Y)",
                            valueText = "${(offsetY * 100).roundToInt()}%",
                            value = offsetY,
                            valueRange = -CosmeticPlacementBounds.MAX_FRAME_OFFSET..CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                            onValueChange = { v ->
                                placement = (if (isProfile) {
                                    placement.copy(profileOffsetY = v)
                                } else {
                                    placement.copy(commentOffsetY = v)
                                }).clamped()
                            },
                        )
                    } else {
                        Text(
                            text = if (draft.kind == ProfileImageKind.BANNER) {
                                "Recorte manual del banner"
                            } else {
                                "Recorte manual del avatar"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = KoriPalette.TextPrimary,
                        )
                        StudioSlider(
                            label = "Zoom",
                            valueText = "${String.format("%.2fx", cropZoom)}",
                            value = cropZoom,
                            valueRange = 1.0f..3.0f,
                            onValueChange = { cropZoom = it.coerceIn(1f, 3f) },
                        )
                        StudioSlider(
                            label = "Posición horizontal (X)",
                            valueText = "${(cropAlignX * 100).roundToInt()}%",
                            value = cropAlignX,
                            valueRange = -1f..1f,
                            onValueChange = { cropAlignX = it.coerceIn(-1f, 1f) },
                        )
                        StudioSlider(
                            label = "Posición vertical (Y)",
                            valueText = "${(cropAlignY * 100).roundToInt()}%",
                            value = cropAlignY,
                            valueRange = -1f..1f,
                            onValueChange = { cropAlignY = it.coerceIn(-1f, 1f) },
                        )
                    }
                }
            }

            saveError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelMedium,
                    color = KoriPalette.ErrorRed,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        // Fixed bottom action bar
        Surface(
            color = presetTheme.glassSurfaceElevated,
            border = BorderStroke(1.dp, presetTheme.glassBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        if (draft.kind == ProfileImageKind.FRAME) {
                            placement = if (target == StudioPreviewTarget.PROFILE) {
                                placement.copy(profileScale = 1.0f, profileOffsetX = 0f, profileOffsetY = 0f)
                            } else {
                                placement.copy(commentScale = 1.0f, commentOffsetX = 0f, commentOffsetY = 0f)
                            }
                        } else {
                            cropAlignX = 0f
                            cropAlignY = 0f
                            cropZoom = 1f
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("studio_reset_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, presetTheme.glassBorder),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = null,
                        tint = KoriPalette.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Centrar", color = KoriPalette.TextSecondary, maxLines = 1, softWrap = false)
                }

                Button(
                    onClick = {
                        if (draft.kind == ProfileImageKind.FRAME) {
                            onSaveFrame(placement)
                        } else {
                            // Exact framing is baked into the encoded JPEG; reset banner align/zoom when banner is re-cropped.
                            val finalPlacement = if (draft.kind == ProfileImageKind.BANNER) {
                                placement.copy(
                                    bannerAlignX = 0f,
                                    bannerAlignY = 0f,
                                    bannerZoom = 1.0f,
                                    commentBannerAlignX = 0f,
                                    commentBannerAlignY = 0f,
                                    commentBannerZoom = 1.0f,
                                ).clamped()
                            } else {
                                placement
                            }
                            onSaveCrop(cropAlignX, cropAlignY, cropZoom, finalPlacement)
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("studio_save_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = presetTheme.primaryAccent,
                        contentColor = presetTheme.onPrimaryAccent,
                    ),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = presetTheme.onPrimaryAccent,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Guardar y aplicar",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameInteractivePreview(
    frameBitmap: androidx.compose.ui.graphics.ImageBitmap,
    profile: PublicUserProfile,
    target: StudioPreviewTarget,
    placement: CosmeticPlacementConfig,
    onPlacementChange: (CosmeticPlacementConfig) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val isProfile = target == StudioPreviewTarget.PROFILE
    val scale = if (isProfile) placement.profileScale else placement.commentScale
    val offsetX = if (isProfile) placement.profileOffsetX else placement.commentOffsetX
    val offsetY = if (isProfile) placement.profileOffsetY else placement.commentOffsetY
    val avatarSize: Dp = if (isProfile) 96.dp else 56.dp
    val innerPadding = (avatarSize * 0.08f).coerceIn(2.dp, 8.dp)
    val innerSize = (avatarSize - innerPadding * 2).coerceAtLeast(22.dp)
    val innerShape = CircleShape

    val gestureMod = Modifier.pointerInput(isProfile, placement) {
        detectTransformGestures { _, pan, zoom, _ ->
            val currentScale = if (isProfile) placement.profileScale else placement.commentScale
            val currentX = if (isProfile) placement.profileOffsetX else placement.commentOffsetX
            val currentY = if (isProfile) placement.profileOffsetY else placement.commentOffsetY
            val refPx = size.width.coerceAtLeast(1).toFloat() * 0.55f
            val nextScale = (currentScale * zoom).coerceIn(
                CosmeticPlacementBounds.MIN_FRAME_SCALE,
                CosmeticPlacementBounds.MAX_FRAME_SCALE,
            )
            val nextX = (currentX + pan.x / refPx).coerceIn(
                -CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                CosmeticPlacementBounds.MAX_FRAME_OFFSET,
            )
            val nextY = (currentY + pan.y / refPx).coerceIn(
                -CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                CosmeticPlacementBounds.MAX_FRAME_OFFSET,
            )
            onPlacementChange(
                if (isProfile) {
                    placement.copy(profileScale = nextScale, profileOffsetX = nextX, profileOffsetY = nextY)
                } else {
                    placement.copy(commentScale = nextScale, commentOffsetX = nextX, commentOffsetY = nextY)
                },
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isProfile) 230.dp else 132.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(presetTheme.bgBottom)
            .border(1.dp, presetTheme.glassBorder, RoundedCornerShape(18.dp))
            .then(gestureMod),
    ) {
        ProfileBannerBackdrop(
            bannerType = profile.bannerType,
            bannerValue = profile.bannerValue,
            effectConfig = profile.activeEffect,
            bannerAlignX = if (isProfile) placement.bannerAlignX else placement.commentBannerAlignX,
            bannerAlignY = if (isProfile) placement.bannerAlignY else placement.commentBannerAlignY,
            bannerZoom = if (isProfile) placement.bannerZoom else placement.commentBannerZoom,
            drawBottomScrim = !isProfile,
            seamlessEdgeFade = isProfile,
            playVideo = false,
            modifier = if (isProfile) {
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(148.dp)
            } else {
                Modifier.matchParentSize()
            },
        )
        if (isProfile) {
            ProfileBannerGradientOverlay(
                config = profile.bannerGradient,
                transitionYFraction = 0.65f,
                modifier = Modifier.matchParentSize(),
            )
        }

        // Interactive Avatar + Frame Overlay
        Row(
            modifier = Modifier
                .align(if (isProfile) Alignment.BottomStart else Alignment.CenterStart)
                .padding(horizontal = 18.dp, vertical = if (isProfile) 20.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(avatarSize),
                contentAlignment = Alignment.Center,
            ) {
                ProfileAvatarImage(
                    avatarType = profile.avatarType,
                    avatarValue = profile.avatarValue,
                    username = profile.username,
                    sizeHintDp = innerSize,
                    modifier = Modifier
                        .size(innerSize)
                        .clip(innerShape),
                )
                Image(
                    bitmap = frameBitmap,
                    contentDescription = "Vista previa del marco importado",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX * size.width
                            translationY = offsetY * size.height
                        },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                VerifiedIdentityName(
                    text = profile.displayIdentity,
                    profile = profile,
                    textStyle = if (isProfile) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    defaultColor = KoriPalette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    badgeSize = if (isProfile) 15.dp else 13.dp,
                    animateBadge = false,
                )
                Text(
                    text = if (isProfile) {
                        "Escala ${(scale * 100).roundToInt()}%  •  X ${(offsetX * 100).roundToInt()}%  •  Y ${(offsetY * 100).roundToInt()}%"
                    } else {
                        "Así se verá tu comentario"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = presetTheme.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BannerInteractivePreview(
    bannerBitmap: androidx.compose.ui.graphics.ImageBitmap,
    profile: PublicUserProfile,
    target: StudioPreviewTarget,
    alignX: Float,
    alignY: Float,
    zoom: Float,
    onTransformChange: (Float, Float, Float) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val isProfile = target == StudioPreviewTarget.PROFILE
    val gestureMod = Modifier.pointerInput(alignX, alignY, zoom) {
        detectTransformGestures { _, pan, gestureZoom, _ ->
            val nextZoom = (zoom * gestureZoom).coerceIn(1f, 3f)
            val sensitivity = (1.6f / nextZoom).coerceIn(0.45f, 1.6f)
            val nextX = (alignX - (pan.x / size.width.coerceAtLeast(1)) * sensitivity).coerceIn(-1f, 1f)
            val nextY = (alignY - (pan.y / size.height.coerceAtLeast(1)) * sensitivity).coerceIn(-1f, 1f)
            onTransformChange(nextX, nextY, nextZoom)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isProfile) Modifier.aspectRatio(2f) else Modifier.height(92.dp))
            .clip(RoundedCornerShape(18.dp))
            .clipToBounds()
            .background(presetTheme.bgBottom)
            .border(1.dp, presetTheme.primaryAccent.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .then(gestureMod),
    ) {
        CroppedBitmapCanvas(
            bitmap = bannerBitmap,
            targetAspect = 2f,
            alignX = alignX,
            alignY = alignY,
            zoom = zoom,
            modifier = Modifier.fillMaxSize(),
        )
        if (isProfile) {
            ProfileBannerGradientOverlay(
                config = profile.bannerGradient,
                transitionYFraction = 0.65f,
                modifier = Modifier.matchParentSize(),
            )
            // Ghost avatar + username guide so user doesn't hide key artwork behind avatar
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ModularFramedAvatar(
                    avatarType = profile.avatarType,
                    avatarValue = profile.avatarValue,
                    username = profile.username,
                    frameConfig = profile.activeFrame,
                    size = 54.dp,
                    frameScale = profile.effectiveProfilePlacement.profileScale,
                    frameOffsetX = profile.effectiveProfilePlacement.profileOffsetX,
                    frameOffsetY = profile.effectiveProfilePlacement.profileOffsetY,
                    frameMediaType = profile.frameMediaType,
                    frameMediaValue = profile.frameMediaValue,
                    animate = false,
                )
                VerifiedIdentityName(
                    text = profile.displayIdentity,
                    profile = profile,
                    textStyle = MaterialTheme.typography.titleSmall,
                    defaultColor = KoriPalette.TextPrimary.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Bold,
                    badgeSize = 14.dp,
                    animateBadge = false,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f)),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ModularFramedAvatar(
                    avatarType = profile.avatarType,
                    avatarValue = profile.avatarValue,
                    username = profile.username,
                    frameConfig = profile.activeFrame,
                    size = 44.dp,
                    frameScale = profile.effectiveProfilePlacement.commentScale,
                    frameOffsetX = profile.effectiveProfilePlacement.commentOffsetX,
                    frameOffsetY = profile.effectiveProfilePlacement.commentOffsetY,
                    frameMediaType = profile.frameMediaType,
                    frameMediaValue = profile.frameMediaValue,
                    animate = false,
                )
                VerifiedIdentityName(
                    text = profile.displayIdentity,
                    profile = profile,
                    textStyle = MaterialTheme.typography.labelLarge,
                    defaultColor = KoriPalette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    badgeSize = 14.dp,
                    animateBadge = false,
                )
            }
        }
    }
}

@Composable
private fun AvatarInteractivePreview(
    avatarBitmap: androidx.compose.ui.graphics.ImageBitmap,
    profile: PublicUserProfile,
    alignX: Float,
    alignY: Float,
    zoom: Float,
    onTransformChange: (Float, Float, Float) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val placement = profile.effectiveProfilePlacement
    val avatarSize = 168.dp
    val isNoFrame = com.example.domain.model.ModularFrameConfig.isNoFrame(
        profile.frameMediaType,
        profile.frameMediaValue,
    )
    val hasCustomFrame = profile.frameMediaType != com.example.domain.model.MediaSourceType.PRESET &&
        profile.frameMediaValue.isNotBlank()
    val paddingForFrame = when {
        isNoFrame -> 0.dp
        hasCustomFrame -> (avatarSize * 0.08f).coerceIn(4.dp, 12.dp)
        else -> (profile.activeFrame.strokeWidthDp + if (profile.activeFrame.doubleRing) 4f else 2f).dp
    }
    val innerSize = (avatarSize - paddingForFrame * 2).coerceAtLeast(80.dp)
    val innerShape = remember(profile.activeFrame.shape, innerSize, isNoFrame, hasCustomFrame) {
        if (isNoFrame || hasCustomFrame) {
            CircleShape
        } else {
            frameShapeFor(profile.activeFrame.shape, innerSize)
        }
    }

    val gestureMod = Modifier.pointerInput(alignX, alignY, zoom) {
        detectTransformGestures { _, pan, gestureZoom, _ ->
            val nextZoom = (zoom * gestureZoom).coerceIn(1f, 3f)
            val sensitivity = (1.8f / nextZoom).coerceIn(0.45f, 1.8f)
            val nextX = (alignX - (pan.x / size.width.coerceAtLeast(1)) * sensitivity).coerceIn(-1f, 1f)
            val nextY = (alignY - (pan.y / size.height.coerceAtLeast(1)) * sensitivity).coerceIn(-1f, 1f)
            onTransformChange(nextX, nextY, nextZoom)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(avatarSize + 24.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(presetTheme.bgBottom)
                .border(1.dp, presetTheme.glassBorder, RoundedCornerShape(22.dp))
                .then(gestureMod),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.size(avatarSize),
                contentAlignment = Alignment.Center,
            ) {
                CroppedBitmapCanvas(
                    bitmap = avatarBitmap,
                    targetAspect = 1f,
                    alignX = alignX,
                    alignY = alignY,
                    zoom = zoom,
                    modifier = Modifier
                        .size(innerSize)
                        .clip(innerShape),
                )
                if (isNoFrame) {
                    // Clean unframed preview
                } else if (hasCustomFrame && profile.frameMediaType == com.example.domain.model.MediaSourceType.DATA_URI) {
                    val frameBmp = rememberDecodedDataUriBitmap(profile.frameMediaValue)
                    if (frameBmp != null) {
                        Image(
                            bitmap = frameBmp,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = placement.profileScale
                                    scaleY = placement.profileScale
                                    translationX = placement.profileOffsetX * size.width
                                    translationY = placement.profileOffsetY * size.height
                                },
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(innerSize)
                            .border(2.dp, presetTheme.primaryAccent.copy(alpha = 0.7f), innerShape),
                    )
                }
            }
        }
        Text(
            text = "Zoom ${String.format("%.2fx", zoom)}  •  X ${(alignX * 100).roundToInt()}%  •  Y ${(alignY * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = presetTheme.primaryAccent,
        )
    }
}

/**
 * Draws the exact source rectangle that [ProfileImageProcessor.encodeCroppedAvatarOrBanner]
 * will crop and encode, ensuring WYSIWYG parity between preview and saved JPEG.
 */
@Composable
private fun CroppedBitmapCanvas(
    bitmap: androidx.compose.ui.graphics.ImageBitmap,
    targetAspect: Float,
    alignX: Float,
    alignY: Float,
    zoom: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val srcW = bitmap.width.toFloat()
        val srcH = bitmap.height.toFloat()
        if (srcW <= 0f || srcH <= 0f) return@Canvas
        val srcRatio = srcW / srcH

        val baseCropW: Float
        val baseCropH: Float
        if (srcRatio > targetAspect) {
            baseCropH = srcH
            baseCropW = min(srcW, baseCropH * targetAspect)
        } else {
            baseCropW = srcW
            baseCropH = min(srcH, baseCropW / targetAspect)
        }

        val safeZoom = zoom.coerceIn(1f, 3f)
        val cropW = (baseCropW / safeZoom).roundToInt().coerceIn(1, bitmap.width)
        val cropH = (baseCropH / safeZoom).roundToInt().coerceIn(1, bitmap.height)
        val biasX = (alignX.coerceIn(-1f, 1f) + 1f) * 0.5f
        val biasY = (alignY.coerceIn(-1f, 1f) + 1f) * 0.5f
        val maxX = (bitmap.width - cropW).coerceAtLeast(0)
        val maxY = (bitmap.height - cropH).coerceAtLeast(0)
        val cropX = (maxX * biasX).roundToInt().coerceIn(0, maxX)
        val cropY = (maxY * biasY).roundToInt().coerceIn(0, maxY)

        drawImage(
            image = bitmap,
            srcOffset = IntOffset(cropX, cropY),
            srcSize = IntSize(cropW, cropH),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
        )
    }
}

@Composable
private fun AudioImportStudioBody(
    initialAudio: BannerAudioConfig,
    profileContext: PublicUserProfile,
    onCancel: () -> Unit,
    onSave: (BannerAudioConfig) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var audio by remember(initialAudio) { mutableStateOf(initialAudio.clamped()) }
    var isPlaying by remember { mutableStateOf(false) }

    ProfileBannerAudioPlayer(
        audioConfig = audio,
        enabled = isPlaying,
        muted = false,
    )

    Column(modifier = Modifier.fillMaxSize()) {
        StudioTopBar(
            title = "Configurar audio de banner",
            subtitle = "Ajusta nombre, volumen y reproducción antes de guardar",
            isSaving = false,
            onCancel = {
                isPlaying = false
                onCancel()
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live Banner Preview with Audio Trigger
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                borderColor = presetTheme.primaryAccent.copy(alpha = 0.35f),
                contentPadding = PaddingValues(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(presetTheme.bgBottom)
                        .border(1.dp, presetTheme.glassBorder, RoundedCornerShape(18.dp)),
                ) {
                    ProfileBannerBackdrop(
                        bannerType = profileContext.bannerType,
                        bannerValue = profileContext.bannerValue,
                        effectConfig = profileContext.activeEffect,
                        bannerAlignX = profileContext.effectiveProfilePlacement.bannerAlignX,
                        bannerAlignY = profileContext.effectiveProfilePlacement.bannerAlignY,
                        bannerZoom = profileContext.effectiveProfilePlacement.bannerZoom,
                        drawBottomScrim = true,
                        playVideo = false,
                        modifier = Modifier.matchParentSize(),
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable { isPlaying = !isPlaying }
                            .testTag("studio_audio_preview_toggle"),
                        shape = CircleShape,
                        color = presetTheme.glassSurfaceElevated.copy(alpha = 0.9f),
                        border = BorderStroke(
                            1.dp,
                            if (isPlaying) presetTheme.primaryAccent else presetTheme.glassBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = if (isPlaying) "Detener audio" else "Probar audio",
                                tint = if (isPlaying) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (isPlaying) "Detener" else "Probar audio",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isPlaying) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = presetTheme.primaryAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = audio.title.ifBlank { "Audio del banner" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = KoriPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = audio.title,
                        onValueChange = { raw -> audio = audio.copy(title = raw.take(60)) },
                        label = { Text("Nombre del sonido") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_audio_title_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = presetTheme.primaryAccent,
                            unfocusedBorderColor = presetTheme.glassBorder,
                            focusedTextColor = KoriPalette.TextPrimary,
                            unfocusedTextColor = KoriPalette.TextPrimary,
                        ),
                    )

                    StudioSlider(
                        label = "Volumen",
                        valueText = "${(audio.volume * 100).roundToInt()}%",
                        value = audio.volume,
                        valueRange = 0.05f..1.0f,
                        onValueChange = { audio = audio.copy(volume = it).clamped() },
                    )

                    com.example.ui.theme.StyledDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { audio = audio.copy(loop = !audio.loop) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Reproducir en bucle (solo Perfil)",
                            style = MaterialTheme.typography.labelLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        com.example.ui.theme.StyledSwitch(
                            checked = audio.loop,
                            onCheckedChange = { audio = audio.copy(loop = it) },
                        )
                    }
                }
            }
        }

        Surface(
            color = presetTheme.glassSurfaceElevated,
            border = BorderStroke(1.dp, presetTheme.glassBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        isPlaying = false
                        onCancel()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, presetTheme.glassBorder),
                ) {
                    Text("Cancelar", color = KoriPalette.TextSecondary, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = {
                        isPlaying = false
                        onSave(audio.clamped())
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("studio_audio_save_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = presetTheme.primaryAccent,
                        contentColor = presetTheme.onPrimaryAccent,
                    ),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar y aplicar", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun StudioSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = KoriPalette.TextSecondary,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = presetTheme.primaryAccent,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = presetTheme.primaryAccent,
                activeTrackColor = presetTheme.primaryAccent,
                inactiveTrackColor = presetTheme.glassSurfaceElevated,
            ),
        )
    }
}
