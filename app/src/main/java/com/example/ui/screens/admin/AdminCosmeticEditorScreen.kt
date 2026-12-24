package com.example.ui.screens.admin

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.media.MediaUrlNormalizer
import com.example.core.media.ProfileMediaFormatUtils
import com.example.core.media.ProfileMediaLimits
import com.example.core.media.RemoteMediaDurationProbe
import com.example.core.media.RemoteMediaDurationResult
import com.example.data.local.AnimatedMediaProcessor
import com.example.data.local.BannerVideoProcessor
import com.example.data.local.ProfileAudioProcessor
import com.example.data.local.ProfileImageKind
import com.example.data.local.ProfileImageProcessor
import com.example.domain.model.AdminAccessPolicy
import com.example.domain.model.BannerAudioConfig
import com.example.domain.model.BannerAudioSourceType
import com.example.domain.model.CosmeticPlacementConfig
import com.example.domain.model.FrameOrnament
import com.example.domain.model.FrameShape
import com.example.domain.model.FrameStrokeStyle
import com.example.domain.model.MediaSourceType
import com.example.domain.model.ModularEffectConfig
import com.example.domain.model.ModularFrameConfig
import com.example.domain.model.ProfileArtworkCatalog
import com.example.domain.model.ProfileEffectType
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StoreBundleConfig
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.StoreItemRarity
import com.example.ui.components.GlobalCommentIdentityHeader
import com.example.ui.components.ImportedMediaDraft
import com.example.ui.components.MediaImportStudioDialog
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.components.ProfileBannerAudioPlayer
import com.example.ui.components.ProfileBannerBackdrop
import com.example.ui.components.ProfileBannerForegroundOverlay
import com.example.ui.components.ProfileBannerGradientOverlay
import com.example.ui.components.parseHexColorOrFallback
import com.example.ui.screens.profile.ColorSwatchPickerRow
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import kotlinx.coroutines.launch

@Composable
fun AdminCosmeticEditorScreen(
    initialItem: StoreCosmeticItem?,
    ownProfile: PublicUserProfile,
    busy: Boolean,
    onSave: (StoreCosmeticItem) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(enabled = true, onBack = onBack)

    val presetTheme = LocalArcticTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var category by remember(initialItem) {
        mutableStateOf(
            when (initialItem?.category) {
                null, StoreCategory.ALL, StoreCategory.EFFECT -> StoreCategory.FRAME
                else -> initialItem.category
            },
        )
    }
    var title by remember(initialItem) { mutableStateOf(initialItem?.title.orEmpty()) }
    var description by remember(initialItem) { mutableStateOf(initialItem?.description.orEmpty()) }
    var priceText by remember(initialItem) { mutableStateOf((initialItem?.pricePoints ?: 180).toString()) }
    var rarity by remember(initialItem) { mutableStateOf(initialItem?.rarity ?: StoreItemRarity.FEATURED) }
    var activeFlag by remember(initialItem) { mutableStateOf(initialItem?.active ?: true) }
    var featuredFlag by remember(initialItem) { mutableStateOf(initialItem?.featured ?: true) }

    // Independent per-slot drafts so switching between Banner, Avatar, Marco, and Paquete NEVER loses work.
    var avatarDraft by remember(initialItem) {
        val bundle = initialItem?.bundleConfig
        mutableStateOf(
            when (initialItem?.category) {
                StoreCategory.AVATAR -> CosmeticSlotDraft(
                    mediaType = initialItem.mediaType,
                    mediaValue = initialItem.mediaValue,
                    httpsUrlInput = if (initialItem.mediaType == MediaSourceType.HTTPS_URL) initialItem.mediaValue else "",
                    placementConfig = initialItem.placementConfig.clamped(),
                )
                StoreCategory.BUNDLE -> CosmeticSlotDraft(
                    mediaType = bundle?.avatarType ?: MediaSourceType.PRESET,
                    mediaValue = bundle?.avatarValue ?: ProfileArtworkCatalog.DEFAULT_AVATAR_ID,
                    httpsUrlInput = if (bundle?.avatarType == MediaSourceType.HTTPS_URL) bundle.avatarValue else "",
                    placementConfig = bundle?.placementConfig?.clamped() ?: CosmeticPlacementConfig(),
                )
                else -> CosmeticSlotDraft(
                    mediaType = MediaSourceType.PRESET,
                    mediaValue = ProfileArtworkCatalog.DEFAULT_AVATAR_ID,
                )
            },
        )
    }
    var bannerDraft by remember(initialItem) {
        val bundle = initialItem?.bundleConfig
        mutableStateOf(
            when (initialItem?.category) {
                StoreCategory.BANNER -> CosmeticSlotDraft(
                    mediaType = initialItem.mediaType,
                    mediaValue = initialItem.mediaValue,
                    httpsUrlInput = if (initialItem.mediaType == MediaSourceType.HTTPS_URL) initialItem.mediaValue else "",
                    bannerAudio = initialItem.bannerAudio.clamped(),
                    audioUrlInput = if (initialItem.bannerAudio.sourceType == BannerAudioSourceType.HTTPS_URL) {
                        initialItem.bannerAudio.audioValue
                    } else {
                        ""
                    },
                    placementConfig = initialItem.placementConfig.clamped(),
                )
                StoreCategory.BUNDLE -> CosmeticSlotDraft(
                    mediaType = bundle?.bannerType ?: MediaSourceType.PRESET,
                    mediaValue = bundle?.bannerValue ?: ProfileArtworkCatalog.DEFAULT_BANNER_ID,
                    httpsUrlInput = if (bundle?.bannerType == MediaSourceType.HTTPS_URL) bundle.bannerValue else "",
                    bannerAudio = bundle?.bannerAudio?.clamped() ?: BannerAudioConfig(),
                    audioUrlInput = if (bundle?.bannerAudio?.sourceType == BannerAudioSourceType.HTTPS_URL) {
                        bundle.bannerAudio.audioValue
                    } else {
                        ""
                    },
                    placementConfig = bundle?.placementConfig?.clamped() ?: CosmeticPlacementConfig(),
                )
                else -> CosmeticSlotDraft(
                    mediaType = MediaSourceType.PRESET,
                    mediaValue = ProfileArtworkCatalog.DEFAULT_BANNER_ID,
                )
            },
        )
    }
    var commentBannerDraft by remember(initialItem) {
        mutableStateOf(
            when (initialItem?.category) {
                StoreCategory.COMMENT_BANNER -> CosmeticSlotDraft(
                    mediaType = initialItem.mediaType,
                    mediaValue = initialItem.mediaValue,
                    httpsUrlInput = if (initialItem.mediaType == MediaSourceType.HTTPS_URL) initialItem.mediaValue else "",
                    placementConfig = initialItem.placementConfig.clamped(),
                )
                else -> CosmeticSlotDraft(
                    mediaType = MediaSourceType.PRESET,
                    mediaValue = ProfileArtworkCatalog.DEFAULT_BANNER_ID,
                )
            },
        )
    }
    var frameDraft by remember(initialItem) {
        val bundle = initialItem?.bundleConfig
        mutableStateOf(
            when (initialItem?.category) {
                StoreCategory.FRAME -> CosmeticSlotDraft(
                    mediaType = initialItem.mediaType,
                    mediaValue = initialItem.mediaValue,
                    httpsUrlInput = if (initialItem.mediaType == MediaSourceType.HTTPS_URL) initialItem.mediaValue else "",
                    frameConfig = initialItem.frameConfig.clamped(),
                    placementConfig = initialItem.placementConfig.clamped(),
                )
                StoreCategory.BUNDLE -> CosmeticSlotDraft(
                    mediaType = bundle?.frameMediaType ?: MediaSourceType.PRESET,
                    mediaValue = bundle?.frameMediaValue.orEmpty(),
                    httpsUrlInput = if (bundle?.frameMediaType == MediaSourceType.HTTPS_URL) bundle.frameMediaValue else "",
                    frameConfig = bundle?.frameConfig?.clamped() ?: ModularFrameConfig(),
                    placementConfig = bundle?.placementConfig?.clamped() ?: CosmeticPlacementConfig(),
                )
                else -> CosmeticSlotDraft(
                    mediaType = MediaSourceType.PRESET,
                    mediaValue = "",
                    frameConfig = ModularFrameConfig(),
                )
            },
        )
    }

    var probedDurations by remember(initialItem) {
        mutableStateOf<Map<String, RemoteMediaDurationResult>>(emptyMap())
    }

    // Shared placement state used during editing (synced into active slot on change)
    var bundleIncludeBanner by remember(initialItem) {
        mutableStateOf(
            if (initialItem?.category == StoreCategory.BUNDLE) initialItem.bundleConfig.includeBanner else true,
        )
    }
    var bundleIncludeAvatar by remember(initialItem) {
        mutableStateOf(
            if (initialItem?.category == StoreCategory.BUNDLE) initialItem.bundleConfig.includeAvatar else true,
        )
    }
    var bundleIncludeFrame by remember(initialItem) {
        mutableStateOf(
            if (initialItem?.category == StoreCategory.BUNDLE) initialItem.bundleConfig.includeFrame else true,
        )
    }
    var activeBundleSlot by remember(initialItem) {
        mutableStateOf(
            when {
                initialItem?.category == StoreCategory.BUNDLE && initialItem.bundleConfig.includeBanner -> StoreCategory.BANNER
                initialItem?.category == StoreCategory.BUNDLE && initialItem.bundleConfig.includeAvatar -> StoreCategory.AVATAR
                initialItem?.category == StoreCategory.BUNDLE && initialItem.bundleConfig.includeFrame -> StoreCategory.FRAME
                else -> StoreCategory.BANNER
            },
        )
    }
    var bundlePlacementConfig by remember(initialItem) {
        mutableStateOf(
            if (initialItem?.category == StoreCategory.BUNDLE) {
                initialItem.bundleConfig.placementConfig.clamped()
            } else {
                initialItem?.placementConfig?.clamped() ?: CosmeticPlacementConfig()
            },
        )
    }

    var previewTarget by remember(initialItem) {
        mutableStateOf(
            if (initialItem?.category == StoreCategory.COMMENT_BANNER) {
                AdminCosmeticPreviewTarget.COMMENTS
            } else {
                AdminCosmeticPreviewTarget.PROFILE
            },
        )
    }
    var isAudioPreviewPlaying by remember(initialItem) { mutableStateOf(false) }
    var isProcessingMedia by remember { mutableStateOf(false) }
    var formError by remember(initialItem) { mutableStateOf<String?>(null) }
    var pendingImportDraft by remember { mutableStateOf<ImportedMediaDraft?>(null) }
    var pendingImportTargetSlot by remember { mutableStateOf(StoreCategory.BANNER) }

    val isBundleMode = category == StoreCategory.BUNDLE
    val includedBundleSlots = remember(bundleIncludeBanner, bundleIncludeAvatar, bundleIncludeFrame) {
        buildList {
            if (bundleIncludeBanner) add(StoreCategory.BANNER)
            if (bundleIncludeAvatar) add(StoreCategory.AVATAR)
            if (bundleIncludeFrame) add(StoreCategory.FRAME)
        }
    }
    LaunchedEffect(isBundleMode, includedBundleSlots) {
        if (isBundleMode && includedBundleSlots.isNotEmpty() && activeBundleSlot !in includedBundleSlots) {
            activeBundleSlot = includedBundleSlots.first()
        }
    }

    val editingSlotCategory = when {
        !isBundleMode -> category
        includedBundleSlots.isEmpty() -> StoreCategory.BANNER
        activeBundleSlot in includedBundleSlots -> activeBundleSlot
        else -> includedBundleSlots.first()
    }

    fun draftFor(slot: StoreCategory): CosmeticSlotDraft = when (slot) {
        StoreCategory.AVATAR -> avatarDraft
        StoreCategory.BANNER -> bannerDraft
        StoreCategory.COMMENT_BANNER -> commentBannerDraft
        else -> frameDraft
    }

    fun updateDraft(slot: StoreCategory, transform: (CosmeticSlotDraft) -> CosmeticSlotDraft) {
        when (slot) {
            StoreCategory.AVATAR -> avatarDraft = transform(avatarDraft)
            StoreCategory.BANNER -> bannerDraft = transform(bannerDraft)
            StoreCategory.COMMENT_BANNER -> commentBannerDraft = transform(commentBannerDraft)
            else -> frameDraft = transform(frameDraft)
        }
    }

    val activeDraft = draftFor(editingSlotCategory)
    val effectiveBannerValue = remember(bannerDraft) { bannerDraft.effectiveMediaValue(allowVideoHint = true) }
    val effectiveCommentBannerValue = remember(commentBannerDraft) {
        commentBannerDraft.effectiveMediaValue(allowVideoHint = true)
    }
    val effectiveAvatarValue = remember(avatarDraft) { avatarDraft.effectiveMediaValue() }
    val effectiveFrameValue = remember(frameDraft) { frameDraft.effectiveMediaValue() }

    val isVideoBannerSelected = bannerDraft.mediaType != MediaSourceType.PRESET &&
        ProfileMediaFormatUtils.isVideoMediaValue(effectiveBannerValue)
    val activeBannerIncluded = category == StoreCategory.BANNER || (isBundleMode && bundleIncludeBanner)
    val effectiveAudioForPreview = remember(bannerDraft.bannerAudio, bannerDraft.audioUrlInput, isVideoBannerSelected) {
        if (isVideoBannerSelected) {
            BannerAudioConfig()
        } else if (bannerDraft.bannerAudio.sourceType == BannerAudioSourceType.HTTPS_URL) {
            val resolved = MediaUrlNormalizer.normalize(bannerDraft.audioUrlInput, expectAudio = true).resolvedUrl
            if (resolved != null) {
                bannerDraft.bannerAudio.copy(audioValue = resolved).clamped()
            } else {
                BannerAudioConfig()
            }
        } else {
            bannerDraft.bannerAudio.clamped()
        }
    }

    LaunchedEffect(previewTarget, activeBannerIncluded, effectiveAudioForPreview.hasAudio, isVideoBannerSelected) {
        val hasPlayableAudio = effectiveAudioForPreview.hasAudio || isVideoBannerSelected
        if (previewTarget != AdminCosmeticPreviewTarget.PROFILE || !activeBannerIncluded || !hasPlayableAudio) {
            isAudioPreviewPlaying = false
        }
    }

    ProfileBannerAudioPlayer(
        audioConfig = effectiveAudioForPreview,
        enabled = isAudioPreviewPlaying &&
            previewTarget == AdminCosmeticPreviewTarget.PROFILE &&
            activeBannerIncluded &&
            !isVideoBannerSelected,
        muted = false,
    )

    val safePlacement = remember(isBundleMode, editingSlotCategory, avatarDraft, bannerDraft, frameDraft, bundlePlacementConfig) {
        if (isBundleMode) bundlePlacementConfig.clamped()
        else draftFor(editingSlotCategory).placementConfig.clamped()
    }

    fun handlePickedMediaUri(uri: android.net.Uri?) {
        if (uri == null || isProcessingMedia) return
        val targetSlot = editingSlotCategory
        val kind = when (targetSlot) {
            StoreCategory.BANNER, StoreCategory.COMMENT_BANNER -> ProfileImageKind.BANNER
            StoreCategory.FRAME -> ProfileImageKind.FRAME
            else -> ProfileImageKind.AVATAR
        }
        val currentPlacement = if (isBundleMode) bundlePlacementConfig.clamped() else draftFor(targetSlot).placementConfig.clamped()
        pendingImportTargetSlot = targetSlot
        scope.launch {
            isProcessingMedia = true
            formError = null
            val mime = context.contentResolver.getType(uri)?.trim()?.lowercase().orEmpty()
            val handledAsSpecial = when {
                kind == ProfileImageKind.BANNER && ProfileMediaFormatUtils.isVideoMime(mime) -> {
                    BannerVideoProcessor.inspectVideo(context, uri)
                        .onSuccess { videoMeta ->
                            pendingImportDraft = ImportedMediaDraft.VideoBannerDraft(
                                metadata = videoMeta,
                                initialPlacement = currentPlacement,
                            )
                        }
                        .onFailure { err ->
                            formError = err.localizedMessage ?: "No se pudo leer el video seleccionado."
                        }
                    true
                }
                else -> {
                    val animResult = AnimatedMediaProcessor.inspectAnimatedOrVideo(context, uri)
                    if (animResult.isFailure) {
                        formError = animResult.exceptionOrNull()?.localizedMessage
                            ?: "No se pudo procesar el archivo animado seleccionado."
                        true
                    } else {
                        val animMeta = animResult.getOrNull()
                        if (animMeta != null) {
                            pendingImportDraft = ImportedMediaDraft.AnimatedImageDraft(
                                kind = kind,
                                metadata = animMeta,
                                initialPlacement = currentPlacement,
                            )
                            true
                        } else {
                            false
                        }
                    }
                }
            }
            if (!handledAsSpecial) {
                ProfileImageProcessor.loadPreviewBitmap(context, uri, kind)
                    .onSuccess { previewBitmap ->
                        pendingImportDraft = ImportedMediaDraft.ImageDraft(
                            kind = kind,
                            sourceBitmap = previewBitmap,
                            initialPlacement = currentPlacement,
                        )
                    }
                    .onFailure { err ->
                        formError = err.localizedMessage ?: "No se pudo procesar la imagen seleccionada."
                    }
            }
            isProcessingMedia = false
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> handlePickedMediaUri(uri) }

    val imageFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> handlePickedMediaUri(uri) }

    val audioFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingMedia = true
            formError = null
            ProfileAudioProcessor.encodePickerUriToBannerAudio(
                context = context,
                uri = uri,
                volume = bannerDraft.bannerAudio.volume,
                loop = bannerDraft.bannerAudio.loop,
            ).onSuccess { encoded ->
                pendingImportTargetSlot = StoreCategory.BANNER
                pendingImportDraft = ImportedMediaDraft.AudioDraft(audioConfig = encoded)
            }.onFailure { err ->
                formError = err.localizedMessage ?: "No se pudo importar el archivo de audio."
            }
            isProcessingMedia = false
        }
    }

    val applyAvatar = category == StoreCategory.AVATAR || (isBundleMode && bundleIncludeAvatar)
    val applyBanner = category == StoreCategory.BANNER || (isBundleMode && bundleIncludeBanner)
    val applyCommentBanner = category == StoreCategory.COMMENT_BANNER
    val applyFrame = category == StoreCategory.FRAME || (isBundleMode && bundleIncludeFrame)

    val previewProfile = remember(
        ownProfile,
        applyAvatar,
        applyBanner,
        applyCommentBanner,
        applyFrame,
        avatarDraft.mediaType,
        effectiveAvatarValue,
        bannerDraft.mediaType,
        effectiveBannerValue,
        commentBannerDraft.mediaType,
        effectiveCommentBannerValue,
        frameDraft.mediaType,
        effectiveFrameValue,
        frameDraft.frameConfig,
        safePlacement,
        effectiveAudioForPreview,
    ) {
        ownProfile.copy(
            avatarType = if (applyAvatar) avatarDraft.mediaType else ownProfile.avatarType,
            avatarValue = if (applyAvatar) effectiveAvatarValue.ifBlank { ProfileArtworkCatalog.DEFAULT_AVATAR_ID } else ownProfile.avatarValue,
            bannerType = if (applyBanner) bannerDraft.mediaType else ownProfile.bannerType,
            bannerValue = if (applyBanner) effectiveBannerValue.ifBlank { ProfileArtworkCatalog.DEFAULT_BANNER_ID } else ownProfile.bannerValue,
            commentBannerType = if (applyCommentBanner) commentBannerDraft.mediaType else ownProfile.commentBannerType,
            commentBannerValue = if (applyCommentBanner) {
                effectiveCommentBannerValue.ifBlank { ProfileArtworkCatalog.DEFAULT_BANNER_ID }
            } else {
                ownProfile.commentBannerValue
            },
            activeFrame = if (applyFrame && frameDraft.mediaType == MediaSourceType.PRESET) frameDraft.frameConfig.clamped() else ownProfile.activeFrame,
            frameMediaType = if (applyFrame) frameDraft.mediaType else ownProfile.frameMediaType,
            frameMediaValue = if (applyFrame && frameDraft.mediaType != MediaSourceType.PRESET) effectiveFrameValue else if (applyFrame) "" else ownProfile.frameMediaValue,
            activeEffect = ModularEffectConfig(effectType = ProfileEffectType.NONE),
            bannerAlignX = safePlacement.bannerAlignX,
            bannerAlignY = safePlacement.bannerAlignY,
            frameScale = safePlacement.profileScale,
            placementConfig = safePlacement,
            bannerAudio = if (applyBanner) effectiveAudioForPreview else BannerAudioConfig(),
        )
    }

    // Combined Firestore payload budget indicator in bundle mode
    val bundleEstimatedChars = remember(
        bundleIncludeAvatar,
        bundleIncludeBanner,
        bundleIncludeFrame,
        avatarDraft,
        bannerDraft,
        frameDraft,
        effectiveAvatarValue,
        effectiveBannerValue,
        effectiveFrameValue,
        effectiveAudioForPreview,
    ) {
        (if (bundleIncludeAvatar) effectiveAvatarValue.length else 0) +
            (if (bundleIncludeBanner) effectiveBannerValue.length else 0) +
            (if (bundleIncludeBanner && !isVideoBannerSelected) effectiveAudioForPreview.audioValue.length else 0) +
            (if (bundleIncludeFrame && frameDraft.mediaType != MediaSourceType.PRESET) effectiveFrameValue.length else 0)
    }

    pendingImportDraft?.let { activeDraftModal ->
        MediaImportStudioDialog(
            draft = activeDraftModal,
            profileContext = previewProfile,
            onDismiss = { pendingImportDraft = null },
            onCommitImage = { committedKind, dataUri, updatedPlacement ->
                val targetSlot = pendingImportTargetSlot
                updateDraft(targetSlot) { prev ->
                    prev.copy(
                        mediaType = MediaSourceType.DATA_URI,
                        mediaValue = dataUri,
                        bannerAudio = if (targetSlot == StoreCategory.COMMENT_BANNER ||
                            (committedKind == ProfileImageKind.BANNER && ProfileMediaFormatUtils.isVideoDataUri(dataUri))
                        ) {
                            BannerAudioConfig()
                        } else {
                            prev.bannerAudio
                        },
                        audioUrlInput = if (targetSlot == StoreCategory.COMMENT_BANNER ||
                            (committedKind == ProfileImageKind.BANNER && ProfileMediaFormatUtils.isVideoDataUri(dataUri))
                        ) {
                            ""
                        } else {
                            prev.audioUrlInput
                        },
                        placementConfig = updatedPlacement.clamped(),
                    )
                }
                if (isBundleMode) {
                    bundlePlacementConfig = updatedPlacement.clamped()
                }
                pendingImportDraft = null
            },
            onCommitAudio = { updatedAudio ->
                bannerDraft = bannerDraft.copy(bannerAudio = updatedAudio.clamped())
                pendingImportDraft = null
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(presetTheme.bgBottom)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("admin_cosmetic_editor_screen"),
    ) {
        // Focused Top Bar with Regresar button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !busy, onClick = onBack)
                    .testTag("admin_editor_back_button"),
                shape = CircleShape,
                color = presetTheme.glassSurfaceElevated,
                border = BorderStroke(1.dp, presetTheme.glassBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Regresar",
                        tint = KoriPalette.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Regresar",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = KoriPalette.TextPrimary,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (initialItem == null) "Nuevo artículo" else "Editar artículo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isBundleMode) {
                        val parts = includedBundleSlots.joinToString(" • ") { it.singularLabel }.ifBlank { "Sin partes" }
                        "Paquete • $parts"
                    } else {
                        "${category.singularLabel} • Tus borradores se conservan al cambiar"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = presetTheme.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (busy || isProcessingMedia) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = presetTheme.primaryAccent,
                trackColor = Color.Transparent,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Live Dual Context Preview Card
            item(key = "editor_live_preview") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    borderColor = presetTheme.primaryAccent.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { previewTarget = target }
                                        .testTag("admin_preview_target_${target.name.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) presetTheme.primaryAccent else presetTheme.glassBorder,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = if (target == AdminCosmeticPreviewTarget.PROFILE) {
                                                Icons.Rounded.Person
                                            } else {
                                                Icons.AutoMirrored.Rounded.Chat
                                            },
                                            contentDescription = null,
                                            tint = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = target.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        if (previewTarget == AdminCosmeticPreviewTarget.PROFILE) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(186.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(presetTheme.bgBottom)
                                    .border(1.dp, presetTheme.glassBorder, RoundedCornerShape(18.dp)),
                            ) {
                                ProfileBannerBackdrop(
                                    bannerType = previewProfile.bannerType,
                                    bannerValue = previewProfile.bannerValue,
                                    effectConfig = ModularEffectConfig(effectType = ProfileEffectType.NONE),
                                    bannerAlignX = safePlacement.bannerAlignX,
                                    bannerAlignY = safePlacement.bannerAlignY,
                                    bannerZoom = safePlacement.bannerZoom,
                                    drawBottomScrim = false,
                                    seamlessEdgeFade = true,
                                    playVideo = previewTarget == AdminCosmeticPreviewTarget.PROFILE,
                                    videoMuted = !isAudioPreviewPlaying || previewTarget != AdminCosmeticPreviewTarget.PROFILE,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(130.dp),
                                )
                                ProfileBannerGradientOverlay(
                                    config = previewProfile.bannerGradient,
                                    transitionYFraction = 0.65f,
                                    modifier = Modifier.matchParentSize(),
                                )
                                if (activeBannerIncluded && previewProfile.hasBannerAudioOrVideo) {
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(10.dp)
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .clickable { isAudioPreviewPlaying = !isAudioPreviewPlaying }
                                            .testTag("admin_preview_audio_toggle"),
                                        shape = CircleShape,
                                        color = presetTheme.glassSurfaceElevated.copy(alpha = 0.9f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isAudioPreviewPlaying) presetTheme.primaryAccent else presetTheme.glassBorder,
                                        ),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (isAudioPreviewPlaying) {
                                                    Icons.AutoMirrored.Rounded.VolumeUp
                                                } else {
                                                    Icons.AutoMirrored.Rounded.VolumeOff
                                                },
                                                contentDescription = if (isAudioPreviewPlaying) "Detener audio" else "Probar audio",
                                                tint = if (isAudioPreviewPlaying) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = if (isAudioPreviewPlaying) "Sonando" else "Probar audio",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isAudioPreviewPlaying) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    ModularFramedAvatar(
                                        avatarType = previewProfile.avatarType,
                                        avatarValue = previewProfile.avatarValue,
                                        username = previewProfile.displayIdentity,
                                        frameConfig = previewProfile.activeFrame,
                                        size = 78.dp,
                                        frameScale = safePlacement.profileScale,
                                        frameOffsetX = safePlacement.profileOffsetX,
                                        frameOffsetY = safePlacement.profileOffsetY,
                                        frameMediaType = previewProfile.frameMediaType,
                                        frameMediaValue = previewProfile.frameMediaValue,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = previewProfile.displayIdentity,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = KoriPalette.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = title.ifBlank {
                                                if (isBundleMode) "Vista previa del paquete" else "Vista previa en perfil"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = presetTheme.primaryAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                ProfileBannerForegroundOverlay(
                                    config = previewProfile.bannerGradient,
                                    transitionYFraction = 0.65f,
                                    modifier = Modifier.matchParentSize(),
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlobalCommentIdentityHeader(
                                    profile = previewProfile,
                                    subtitle = "",
                                    compactCommentMode = true,
                                    playCommentVideo = previewProfile.isVideoCommentBanner,
                                    animateCommentGif = true,
                                    useLightweightCommentPool = false,
                                )
                                if (applyCommentBanner) {
                                    Text(
                                        text = "Los banners de comentarios son siempre silenciosos (sin audio) y se optimizan automáticamente en listas largas.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextSecondary,
                                    )
                                } else if (activeBannerIncluded && previewProfile.hasBannerAudioOrVideo) {
                                    Text(
                                        text = "El banner de perfil no se muestra en comentarios; usa la categoría Comentarios para definir uno independiente.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.BadgeAmber,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Category Selector (preserves every draft when switching!) & General Info
            item(key = "editor_general_info") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Datos generales",
                            style = MaterialTheme.typography.titleMedium,
                            color = KoriPalette.TextPrimary,
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StoreCategory.purchasableCategories.forEach { cat ->
                                val selected = category == cat
                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            // Keep all per-category drafts untouched!
                                            category = cat
                                            if (cat == StoreCategory.COMMENT_BANNER) {
                                                previewTarget = AdminCosmeticPreviewTarget.COMMENTS
                                            } else if (cat == StoreCategory.BANNER) {
                                                previewTarget = AdminCosmeticPreviewTarget.PROFILE
                                            }
                                            formError = null
                                        }
                                        .testTag("admin_editor_cat_${cat.name.lowercase()}"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                                    border = if (cat == StoreCategory.BUNDLE && !selected) {
                                        BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.45f))
                                    } else {
                                        null
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (cat == StoreCategory.BUNDLE) {
                                            Icon(
                                                imageVector = Icons.Rounded.Inventory2,
                                                contentDescription = null,
                                                tint = if (selected) presetTheme.onPrimaryAccent else presetTheme.primaryAccent,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Text(
                                            text = if (cat == StoreCategory.BUNDLE) "Paquete (Combo)" else cat.singularLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                                        )
                                    }
                                }
                            }
                        }

                        if (isBundleMode) {
                            val ratio = (bundleEstimatedChars.toFloat() / StoreBundleConfig.MAX_COMBINED_MEDIA_CHARS.toFloat())
                                .coerceIn(0f, 1f)
                            val overBudget = bundleEstimatedChars > StoreBundleConfig.MAX_COMBINED_MEDIA_CHARS
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = presetTheme.glassSurfaceElevated.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    1.dp,
                                    if (overBudget) KoriPalette.ErrorRed.copy(alpha = 0.55f) else presetTheme.primaryAccent.copy(alpha = 0.35f),
                                ),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Incluye en este paquete",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = KoriPalette.TextPrimary,
                                    )
                                    Text(
                                        text = "Todo lo que editaste en Banner, Avatar y Marco se mantiene aquí y se publica como un solo artículo en la tienda.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextSecondary,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        BundleSlotIncludeChip(
                                            label = "Banner",
                                            included = bundleIncludeBanner,
                                            testTag = "admin_bundle_include_banner",
                                            onToggle = { bundleIncludeBanner = !bundleIncludeBanner },
                                            modifier = Modifier.weight(1f),
                                        )
                                        BundleSlotIncludeChip(
                                            label = "Avatar",
                                            included = bundleIncludeAvatar,
                                            testTag = "admin_bundle_include_avatar",
                                            onToggle = { bundleIncludeAvatar = !bundleIncludeAvatar },
                                            modifier = Modifier.weight(1f),
                                        )
                                        BundleSlotIncludeChip(
                                            label = "Marco",
                                            included = bundleIncludeFrame,
                                            testTag = "admin_bundle_include_frame",
                                            onToggle = { bundleIncludeFrame = !bundleIncludeFrame },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "Peso combinado",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = KoriPalette.TextSecondary,
                                            )
                                            Text(
                                                text = "${bundleEstimatedChars / 1024} / ${StoreBundleConfig.MAX_COMBINED_MEDIA_CHARS / 1024} KB",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (overBudget) KoriPalette.ErrorRed else KoriPalette.BadgeEmerald,
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { ratio },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape),
                                            color = if (overBudget) KoriPalette.ErrorRed else presetTheme.primaryAccent,
                                            trackColor = presetTheme.glassBorder.copy(alpha = 0.45f),
                                        )
                                        if (overBudget) {
                                            Text(
                                                text = "Excede el límite de un documento en Firestore. Usa enlaces https:// o archivos más ligeros.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = KoriPalette.ErrorRed,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { if (it.length <= 50) title = it },
                            label = { Text(if (isBundleMode) "Nombre del paquete" else "Título del artículo") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_editor_title_input"),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )

                        OutlinedTextField(
                            value = description,
                            onValueChange = { if (it.length <= 180) description = it },
                            label = { Text("Descripción") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )

                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 6) priceText = raw },
                            label = { Text("Precio (pts)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StoreItemRarity.entries.forEach { r ->
                                val selected = rarity == r
                                val rc = parseHexColorOrFallback(r.accentHex, presetTheme.primaryAccent)
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { rarity = r },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) rc.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) rc else presetTheme.glassBorder),
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                        Text(
                                            text = r.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) rc else KoriPalette.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Visual Asset & Direct File / HTTPS Import Card (uses active slot draft without resetting others)
            if (!isBundleMode || includedBundleSlots.isNotEmpty()) {
                item(key = "editor_visual_source") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (isBundleMode) {
                                BundlePartEditorTabs(
                                    includedSlots = includedBundleSlots,
                                    selectedSlot = editingSlotCategory,
                                    onSelectSlot = { activeBundleSlot = it },
                                )
                            }

                            Text(
                                text = when (editingSlotCategory) {
                                    StoreCategory.AVATAR -> "Imagen del Avatar"
                                    StoreCategory.BANNER -> "Arte del Banner"
                                    StoreCategory.COMMENT_BANNER -> "Arte del Banner de Comentarios"
                                    else -> "Diseño o Archivo del Marco"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = KoriPalette.TextPrimary,
                            )

                            val sourceModes = listOf(
                                MediaSourceType.PRESET to if (editingSlotCategory == StoreCategory.FRAME) "Procedural" else "Preset",
                                MediaSourceType.DATA_URI to "Importar archivo",
                                MediaSourceType.HTTPS_URL to "URL https://",
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                sourceModes.forEach { (mode, label) ->
                                    val selected = activeDraft.mediaType == mode
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                // Switching source mode keeps previously imported DATA_URI / URL intact inside draft!
                                                updateDraft(editingSlotCategory) { prev ->
                                                    val nextVal = when (mode) {
                                                        MediaSourceType.PRESET -> if (prev.mediaValue.startsWith("data:") || prev.mediaValue.startsWith("http")) {
                                                            when (editingSlotCategory) {
                                                                StoreCategory.AVATAR -> ProfileArtworkCatalog.DEFAULT_AVATAR_ID
                                                                StoreCategory.BANNER, StoreCategory.COMMENT_BANNER -> ProfileArtworkCatalog.DEFAULT_BANNER_ID
                                                                else -> ""
                                                            }
                                                        } else {
                                                            prev.mediaValue.ifBlank {
                                                                when (editingSlotCategory) {
                                                                    StoreCategory.AVATAR -> ProfileArtworkCatalog.DEFAULT_AVATAR_ID
                                                                    StoreCategory.BANNER, StoreCategory.COMMENT_BANNER -> ProfileArtworkCatalog.DEFAULT_BANNER_ID
                                                                    else -> ""
                                                                }
                                                            }
                                                        }
                                                        else -> prev.mediaValue
                                                    }
                                                    prev.copy(mediaType = mode, mediaValue = nextVal)
                                                }
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                                        border = BorderStroke(1.dp, if (selected) presetTheme.primaryAccent else presetTheme.glassBorder),
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            when (activeDraft.mediaType) {
                                MediaSourceType.PRESET -> {
                                    if (editingSlotCategory == StoreCategory.FRAME) {
                                        AdminChoiceChipsRow(
                                            label = "Geometría",
                                            items = FrameShape.entries.map { it to it.label },
                                            selected = frameDraft.frameConfig.shape,
                                            onSelect = { shape -> frameDraft = frameDraft.copy(frameConfig = frameDraft.frameConfig.copy(shape = shape)) },
                                        )
                                        AdminChoiceChipsRow(
                                            label = "Trazo",
                                            items = FrameStrokeStyle.entries.map { it to it.label },
                                            selected = frameDraft.frameConfig.strokeStyle,
                                            onSelect = { stroke -> frameDraft = frameDraft.copy(frameConfig = frameDraft.frameConfig.copy(strokeStyle = stroke)) },
                                        )
                                        AdminChoiceChipsRow(
                                            label = "Ornamento",
                                            items = FrameOrnament.entries.map { it to it.label },
                                            selected = frameDraft.frameConfig.ornament,
                                            onSelect = { orn -> frameDraft = frameDraft.copy(frameConfig = frameDraft.frameConfig.copy(ornament = orn)) },
                                        )
                                        ColorSwatchPickerRow(
                                            label = "Color primario",
                                            selectedHex = frameDraft.frameConfig.primaryColorHex,
                                            onSelectHex = { hex -> frameDraft = frameDraft.copy(frameConfig = frameDraft.frameConfig.copy(primaryColorHex = hex)) },
                                        )
                                        ColorSwatchPickerRow(
                                            label = "Color secundario",
                                            selectedHex = frameDraft.frameConfig.secondaryColorHex,
                                            onSelectHex = { hex -> frameDraft = frameDraft.copy(frameConfig = frameDraft.frameConfig.copy(secondaryColorHex = hex)) },
                                        )
                                        Text(
                                            text = "Grosor: ${String.format("%.1f", frameDraft.frameConfig.strokeWidthDp)} dp",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = KoriPalette.TextSecondary,
                                        )
                                        Slider(
                                            value = frameDraft.frameConfig.strokeWidthDp,
                                            onValueChange = { w -> frameDraft = frameDraft.copy(frameConfig = frameDraft.frameConfig.copy(strokeWidthDp = w)) },
                                            valueRange = 1.5f..8.0f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = presetTheme.primaryAccent,
                                                activeTrackColor = presetTheme.primaryAccent,
                                            ),
                                        )
                                    } else {
                                        val presets = if (editingSlotCategory == StoreCategory.AVATAR) {
                                            ProfileArtworkCatalog.avatarPresets.map { it.id to it.label }
                                        } else {
                                            ProfileArtworkCatalog.bannerPresets.map { it.id to it.label }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            presets.forEach { (id, label) ->
                                                val selected = activeDraft.mediaValue == id
                                                Surface(
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            updateDraft(editingSlotCategory) { it.copy(mediaValue = id) }
                                                        },
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                                                ) {
                                                    Box(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                MediaSourceType.DATA_URI -> {
                                    val isAnyBannerSlot = editingSlotCategory == StoreCategory.BANNER ||
                                        editingSlotCategory == StoreCategory.COMMENT_BANNER
                                    Text(
                                        text = when (editingSlotCategory) {
                                            StoreCategory.FRAME ->
                                                "Sube PNG/WebP transparente o formato animado (GIF, WebP, HEIF, APNG o clip ≤${ProfileMediaLimits.MAX_ANIMATED_IMAGE_DURATION_MS / 1000L}s). Se comprime para Firestore."
                                            StoreCategory.BANNER ->
                                                "Sube imagen, GIF/WebP o video (máx. ${ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS / 1000L}s). El video se convierte y comprime a WebM con audio opcional."
                                            StoreCategory.COMMENT_BANNER ->
                                                "Sube imagen, GIF/WebP o video horizontal (máx. ${ProfileMediaLimits.MAX_BANNER_VIDEO_DURATION_MS / 1000L}s). Siempre silencioso (sin audio)."
                                            else ->
                                                "Sube foto o imagen en movimiento (GIF, WebP, HEIF, APNG o clip ≤${ProfileMediaLimits.MAX_ANIMATED_IMAGE_DURATION_MS / 1000L}s). Se comprime para Firestore."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = KoriPalette.TextSecondary,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                                )
                                            },
                                            enabled = !isProcessingMedia && !busy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_import_gallery_button"),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = presetTheme.primaryAccent,
                                                contentColor = presetTheme.onPrimaryAccent,
                                            ),
                                        ) {
                                            if (isProcessingMedia) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(
                                                    imageVector = if (isAnyBannerSlot) Icons.Rounded.Videocam else Icons.Rounded.PhotoLibrary,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (isAnyBannerSlot) "Imagen / Video" else "Galería",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val mimes = if (isAnyBannerSlot) {
                                                    ProfileMediaFormatUtils.bannerPickerMimes
                                                } else {
                                                    ProfileMediaFormatUtils.avatarAndFramePickerMimes
                                                }
                                                imageFilePickerLauncher.launch(mimes)
                                            },
                                            enabled = !isProcessingMedia && !busy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_import_file_button"),
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, presetTheme.glassBorder),
                                        ) {
                                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = presetTheme.primaryAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Archivos", color = KoriPalette.TextPrimary, maxLines = 1)
                                        }
                                    }
                                    if (ProfileMediaFormatUtils.isValidVisualMediaDataUri(
                                            activeDraft.mediaValue,
                                            allowVideo = isAnyBannerSlot,
                                        )
                                    ) {
                                        val formatBadge = ProfileMediaFormatUtils.badgeLabelForMedia(activeDraft.mediaValue) ?: "IMG"
                                        val decodedKb = (ProfileMediaFormatUtils.estimateDataUriDecodedBytes(activeDraft.mediaValue) / 1024).coerceAtLeast(1)
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = KoriPalette.BadgeEmerald.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, KoriPalette.BadgeEmerald.copy(alpha = 0.4f)),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, tint = KoriPalette.BadgeEmerald, modifier = Modifier.size(16.dp))
                                                Text(
                                                    text = "Archivo listo • $formatBadge ($decodedKb KB reales, ${(activeDraft.mediaValue.length / 1024).coerceAtLeast(1)} KB doc)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = KoriPalette.BadgeEmerald,
                                                )
                                            }
                                        }
                                    }
                                }

                                MediaSourceType.HTTPS_URL -> {
                                    val isAnyBannerSlot = editingSlotCategory == StoreCategory.BANNER ||
                                        editingSlotCategory == StoreCategory.COMMENT_BANNER
                                    AdminMediaUrlInputField(
                                        value = activeDraft.httpsUrlInput,
                                        label = when (editingSlotCategory) {
                                            StoreCategory.FRAME -> "URL https:// del Marco (PNG/WebP/GIF, máx. 1:00)"
                                            StoreCategory.BANNER -> "URL https:// del Banner (imagen, GIF o video, máx. 1:00)"
                                            StoreCategory.COMMENT_BANNER -> "URL https:// de Comentarios (imagen, GIF o video sin audio)"
                                            else -> "URL https:// del Avatar (PNG/JPG/WebP/GIF, máx. 1:00)"
                                        },
                                        expectAudio = false,
                                        allowVideoToggle = isAnyBannerSlot,
                                        testTag = "admin_url_input_${editingSlotCategory.name.lowercase()}",
                                        onDurationProbeChange = { result ->
                                            val key = editingSlotCategory.name
                                            if (probedDurations[key] != result) {
                                                probedDurations = probedDurations + (key to result)
                                            }
                                        },
                                        onValueChange = { raw ->
                                            val slotKey = editingSlotCategory.name
                                            if (slotKey in probedDurations) {
                                                probedDurations = probedDurations - slotKey
                                            }
                                            updateDraft(editingSlotCategory) { prev ->
                                                val resolved = MediaUrlNormalizer.normalize(raw).resolvedUrl ?: raw.trim()
                                                val clearsAudio = editingSlotCategory == StoreCategory.BANNER &&
                                                    ProfileMediaFormatUtils.isVideoUrl(resolved)
                                                if (clearsAudio && "AUDIO" in probedDurations) {
                                                    probedDurations = probedDurations - "AUDIO"
                                                }
                                                prev.copy(
                                                    httpsUrlInput = raw,
                                                    bannerAudio = if (clearsAudio || editingSlotCategory == StoreCategory.COMMENT_BANNER) {
                                                        BannerAudioConfig()
                                                    } else {
                                                        prev.bannerAudio
                                                    },
                                                    audioUrlInput = if (clearsAudio || editingSlotCategory == StoreCategory.COMMENT_BANNER) {
                                                        ""
                                                    } else {
                                                        prev.audioUrlInput
                                                    },
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Banner Audio Section (Banner standalone or Bundle editing Banner)
            if (editingSlotCategory == StoreCategory.BANNER && activeBannerIncluded) {
                item(key = "editor_banner_audio") {
                    val bannerAudio = bannerDraft.bannerAudio
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        borderColor = if (bannerAudio.hasAudio) presetTheme.primaryAccent.copy(alpha = 0.45f) else presetTheme.glassBorder,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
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
                                    text = "Sonido del Banner (Solo en Perfil)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = KoriPalette.TextPrimary,
                                )
                            }
                            Text(
                                text = if (isVideoBannerSelected) {
                                    "Este banner usa video con audio integrado. La pista separada se desactiva para no duplicar sonido ni exceder el límite de Firestore."
                                } else {
                                    "Los usuarios escucharán esta pista al visitar el perfil. Nunca suena en comentarios."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isVideoBannerSelected) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                            )

                            if (!isVideoBannerSelected) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BannerAudioSourceType.entries.forEach { mode ->
                                        val selected = bannerAudio.sourceType == mode
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    bannerDraft = bannerDraft.copy(
                                                        bannerAudio = when (mode) {
                                                            BannerAudioSourceType.NONE -> BannerAudioConfig()
                                                            BannerAudioSourceType.DATA_URI -> bannerAudio.copy(sourceType = BannerAudioSourceType.DATA_URI)
                                                            BannerAudioSourceType.HTTPS_URL -> bannerAudio.copy(
                                                                sourceType = BannerAudioSourceType.HTTPS_URL,
                                                                audioValue = bannerDraft.audioUrlInput.trim(),
                                                            )
                                                        },
                                                    )
                                                },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                                            border = BorderStroke(1.dp, if (selected) presetTheme.primaryAccent else presetTheme.glassBorder),
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                                Text(
                                                    text = mode.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }

                                when (bannerAudio.sourceType) {
                                    BannerAudioSourceType.DATA_URI -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Button(
                                                onClick = { audioFilePickerLauncher.launch(arrayOf("audio/*")) },
                                                enabled = !isProcessingMedia && !busy,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_import_audio_button"),
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = presetTheme.primaryAccent,
                                                    contentColor = presetTheme.onPrimaryAccent,
                                                ),
                                            ) {
                                                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Elegir audio (≤ 240 KB)")
                                            }
                                            if (bannerAudio.hasAudio) {
                                                OutlinedButton(
                                                    onClick = { bannerDraft = bannerDraft.copy(bannerAudio = BannerAudioConfig()) },
                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                    shape = RoundedCornerShape(14.dp),
                                                ) {
                                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar audio", tint = KoriPalette.ErrorRed)
                                                }
                                            }
                                        }
                                        if (bannerAudio.hasAudio) {
                                            Text(
                                                text = "Pista lista: ${bannerAudio.title.ifBlank { "Audio importado" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = KoriPalette.BadgeEmerald,
                                            )
                                        }
                                    }

                                    BannerAudioSourceType.HTTPS_URL -> {
                                        AdminMediaUrlInputField(
                                            value = bannerDraft.audioUrlInput,
                                            label = "URL pública https:// (MP3/OGG/M4A, máx. 1:00)",
                                            expectAudio = true,
                                            allowVideoToggle = false,
                                            testTag = "admin_audio_url_input",
                                            onDurationProbeChange = { result ->
                                                if (probedDurations["AUDIO"] != result) {
                                                    probedDurations = probedDurations + ("AUDIO" to result)
                                                }
                                            },
                                            onValueChange = { raw ->
                                                if ("AUDIO" in probedDurations) {
                                                    probedDurations = probedDurations - "AUDIO"
                                                }
                                                bannerDraft = bannerDraft.copy(
                                                    audioUrlInput = raw,
                                                    bannerAudio = bannerAudio.copy(
                                                        sourceType = BannerAudioSourceType.HTTPS_URL,
                                                        audioValue = raw.trim(),
                                                        title = bannerAudio.title.ifBlank { "Audio externo" },
                                                    ),
                                                )
                                            },
                                        )
                                    }

                                    BannerAudioSourceType.NONE -> Unit
                                }

                                if (bannerAudio.hasAudio) {
                                    OutlinedTextField(
                                        value = bannerAudio.title,
                                        onValueChange = { next ->
                                            if (next.length <= 60) {
                                                bannerDraft = bannerDraft.copy(bannerAudio = bannerAudio.copy(title = next))
                                            }
                                        },
                                        label = { Text("Nombre de la pista") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = adminInputColors(),
                                    )
                                    Text(
                                        text = "Volumen predeterminado: ${(bannerAudio.volume * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextSecondary,
                                    )
                                    Slider(
                                        value = bannerAudio.volume,
                                        onValueChange = { vol -> bannerDraft = bannerDraft.copy(bannerAudio = bannerAudio.copy(volume = vol)) },
                                        valueRange = 0.05f..1.0f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = presetTheme.primaryAccent,
                                            activeTrackColor = presetTheme.primaryAccent,
                                        ),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Repetir en bucle", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                                        com.example.ui.theme.StyledSwitch(
                                            checked = bannerAudio.loop,
                                            onCheckedChange = { loop -> bannerDraft = bannerDraft.copy(bannerAudio = bannerAudio.copy(loop = loop)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Dual Placement Calibration Card
            item(key = "editor_placement_calibration") {
                AdminPlacementCalibrationCard(
                    activeSlotCategory = editingSlotCategory,
                    isBundleMode = isBundleMode,
                    previewTarget = previewTarget,
                    placementConfig = safePlacement,
                    onSelectPreviewTarget = { previewTarget = it },
                    onChange = { next ->
                        val clamped = next.clamped()
                        if (isBundleMode) {
                            bundlePlacementConfig = clamped
                        } else {
                            updateDraft(editingSlotCategory) { it.copy(placementConfig = clamped) }
                        }
                    },
                )
            }

            // 6. Publish & Visibility Actions Card
            item(key = "editor_publish_actions") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Visible en catálogo", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                            com.example.ui.theme.StyledSwitch(
                                checked = activeFlag,
                                onCheckedChange = { activeFlag = it },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Destacado arriba", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                            com.example.ui.theme.StyledSwitch(
                                checked = featuredFlag,
                                onCheckedChange = { featuredFlag = it },
                            )
                        }

                        formError?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Regresar", color = KoriPalette.TextSecondary)
                            }
                            Button(
                                onClick = {
                                    val cleanTitle = title.trim()
                                    if (cleanTitle.length < 2) {
                                        formError = "El título debe tener al menos 2 caracteres."
                                        return@Button
                                    }

                                    fun validateSlotMedia(slot: StoreCategory, draft: CosmeticSlotDraft): String? {
                                        val allowVideo = slot == StoreCategory.BANNER || slot == StoreCategory.COMMENT_BANNER
                                        return when (draft.mediaType) {
                                            MediaSourceType.DATA_URI -> {
                                                if (!ProfileMediaFormatUtils.isValidVisualMediaDataUri(draft.mediaValue, allowVideo)) {
                                                    formError = if (allowVideo) {
                                                        "Importa una imagen, animación o video WebM para el ${slot.singularLabel}."
                                                    } else {
                                                        "Importa un archivo de imagen o animación para el ${slot.singularLabel}."
                                                    }
                                                    null
                                                } else {
                                                    draft.mediaValue
                                                }
                                            }
                                            MediaSourceType.HTTPS_URL -> {
                                                val norm = MediaUrlNormalizer.normalize(draft.httpsUrlInput, expectAudio = false)
                                                val resolved = norm.resolvedUrl
                                                if (resolved == null) {
                                                    formError = norm.warning ?: "Ingresa una URL https:// válida y pública para el ${slot.singularLabel}."
                                                    null
                                                } else {
                                                    val probe = probedDurations[slot.name]
                                                        ?: RemoteMediaDurationProbe.getCached(resolved.substringBefore('#'))
                                                    if (probe is RemoteMediaDurationResult.ExceedsLimit) {
                                                        val maxLabel = ProfileMediaLimits.formatDurationShort(probe.maxMs)
                                                        val actualLabel = ProfileMediaLimits.formatDurationShort(probe.durationMs)
                                                        formError = "El archivo externo de ${slot.singularLabel} dura $actualLabel y supera el máximo de $maxLabel."
                                                        null
                                                    } else {
                                                        resolved
                                                    }
                                                }
                                            }
                                            MediaSourceType.PRESET -> draft.mediaValue
                                        }
                                    }

                                    fun validateBannerAudio(isVideo: Boolean): BannerAudioConfig? {
                                        if (isVideo) return BannerAudioConfig()
                                        val audio = bannerDraft.bannerAudio
                                        return when (audio.sourceType) {
                                            BannerAudioSourceType.NONE -> BannerAudioConfig()
                                            BannerAudioSourceType.DATA_URI -> {
                                                if (!audio.audioValue.startsWith("data:audio/")) {
                                                    formError = "Importa un archivo de audio válido o elige Sin sonido."
                                                    null
                                                } else {
                                                    audio.clamped()
                                                }
                                            }
                                            BannerAudioSourceType.HTTPS_URL -> {
                                                val norm = MediaUrlNormalizer.normalize(bannerDraft.audioUrlInput, expectAudio = true)
                                                val validAudioUrl = norm.resolvedUrl
                                                if (validAudioUrl == null) {
                                                    formError = norm.warning ?: "Ingresa una URL https:// válida para el audio del banner."
                                                    null
                                                } else {
                                                    val probe = probedDurations["AUDIO"]
                                                        ?: RemoteMediaDurationProbe.getCached(validAudioUrl.substringBefore('#'))
                                                    if (probe is RemoteMediaDurationResult.ExceedsLimit) {
                                                        val maxLabel = ProfileMediaLimits.formatDurationShort(probe.maxMs)
                                                        val actualLabel = ProfileMediaLimits.formatDurationShort(probe.durationMs)
                                                        formError = "El audio externo dura $actualLabel y supera el máximo de $maxLabel."
                                                        null
                                                    } else {
                                                        audio.copy(audioValue = validAudioUrl).clamped()
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val cleanPrice = priceText.toIntOrNull()?.coerceIn(0, 100_000) ?: 0
                                    if (isBundleMode) {
                                        if (includedBundleSlots.isEmpty()) {
                                            formError = "Selecciona al menos un componente (Banner, Avatar o Marco) para el paquete."
                                            return@Button
                                        }
                                        val finalBannerVal = if (bundleIncludeBanner) {
                                            validateSlotMedia(StoreCategory.BANNER, bannerDraft) ?: return@Button
                                        } else {
                                            ProfileArtworkCatalog.DEFAULT_BANNER_ID
                                        }
                                        val finalAvatarVal = if (bundleIncludeAvatar) {
                                            validateSlotMedia(StoreCategory.AVATAR, avatarDraft) ?: return@Button
                                        } else {
                                            ProfileArtworkCatalog.DEFAULT_AVATAR_ID
                                        }
                                        val finalFrameVal = if (bundleIncludeFrame) {
                                            validateSlotMedia(StoreCategory.FRAME, frameDraft) ?: return@Button
                                        } else {
                                            ""
                                        }
                                        val bundleIsVideoBanner = bundleIncludeBanner &&
                                            bannerDraft.mediaType != MediaSourceType.PRESET &&
                                            ProfileMediaFormatUtils.isVideoMediaValue(finalBannerVal)
                                        val finalAudio = if (bundleIncludeBanner) {
                                            validateBannerAudio(bundleIsVideoBanner) ?: return@Button
                                        } else {
                                            BannerAudioConfig()
                                        }
                                        val bundle = StoreBundleConfig(
                                            includeAvatar = bundleIncludeAvatar,
                                            avatarType = avatarDraft.mediaType,
                                            avatarValue = finalAvatarVal,
                                            includeBanner = bundleIncludeBanner,
                                            bannerType = bannerDraft.mediaType,
                                            bannerValue = finalBannerVal,
                                            bannerAudio = finalAudio,
                                            includeFrame = bundleIncludeFrame,
                                            frameMediaType = frameDraft.mediaType,
                                            frameMediaValue = if (frameDraft.mediaType == MediaSourceType.PRESET) "" else finalFrameVal,
                                            frameConfig = frameDraft.frameConfig.clamped(),
                                            placementConfig = bundlePlacementConfig.clamped(),
                                        ).clamped()

                                        if (bundle.estimatedMediaChars > StoreBundleConfig.MAX_COMBINED_MEDIA_CHARS) {
                                            formError = "El paquete supera el tamaño máximo combinado (${StoreBundleConfig.MAX_COMBINED_MEDIA_CHARS / 1024} KB). Usa enlaces https:// o archivos más ligeros."
                                            return@Button
                                        }

                                        formError = null
                                        onSave(
                                            StoreCosmeticItem(
                                                itemId = initialItem?.itemId.orEmpty(),
                                                category = StoreCategory.BUNDLE,
                                                title = cleanTitle,
                                                description = description.trim().ifBlank { "Paquete: ${bundle.summaryLabel}" },
                                                rarity = rarity,
                                                pricePoints = cleanPrice,
                                                mediaType = MediaSourceType.PRESET,
                                                mediaValue = "",
                                                frameConfig = bundle.frameConfig,
                                                effectConfig = ModularEffectConfig(effectType = ProfileEffectType.NONE),
                                                placementConfig = bundle.placementConfig,
                                                bannerAudio = BannerAudioConfig(),
                                                bundleConfig = bundle,
                                                active = activeFlag,
                                                featured = featuredFlag,
                                                createdBy = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
                                            ),
                                        )
                                    } else {
                                        val draft = draftFor(category)
                                        val validatedMedia = validateSlotMedia(category, draft) ?: return@Button
                                        val finalIsVideoBanner = category == StoreCategory.BANNER &&
                                            draft.mediaType != MediaSourceType.PRESET &&
                                            ProfileMediaFormatUtils.isVideoMediaValue(validatedMedia)
                                        val finalAudio = if (category == StoreCategory.BANNER) {
                                            validateBannerAudio(finalIsVideoBanner) ?: return@Button
                                        } else {
                                            BannerAudioConfig()
                                        }

                                        formError = null
                                        onSave(
                                            StoreCosmeticItem(
                                                itemId = initialItem?.itemId.orEmpty(),
                                                category = category,
                                                title = cleanTitle,
                                                description = description.trim(),
                                                rarity = rarity,
                                                pricePoints = cleanPrice,
                                                mediaType = draft.mediaType,
                                                mediaValue = validatedMedia,
                                                frameConfig = frameDraft.frameConfig.clamped(),
                                                effectConfig = ModularEffectConfig(effectType = ProfileEffectType.NONE),
                                                placementConfig = draft.placementConfig.clamped(),
                                                bannerAudio = finalAudio,
                                                active = activeFlag,
                                                featured = featuredFlag,
                                                createdBy = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
                                            ),
                                        )
                                    }
                                },
                                enabled = !busy && !isProcessingMedia,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_save_item_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = presetTheme.primaryAccent,
                                    contentColor = presetTheme.onPrimaryAccent,
                                ),
                            ) {
                                Text(
                                    text = if (isBundleMode) "Publicar paquete" else "Guardar artículo",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
