package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AdminIdentityCatalog
import com.example.domain.model.AdminIdentityStyle
import com.example.domain.model.PublicUserProfile
import com.example.ui.components.AdminStaffTitleChip
import com.example.ui.components.GlobalCommentIdentityHeader
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.components.ProfileBannerBackdrop
import com.example.ui.components.VerifiedBadgeGlyph
import com.example.ui.components.VerifiedIdentityName
import com.example.ui.components.parseIdentityHex
import com.example.ui.components.resolveAdminCardBorderStroke
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

internal enum class CustomizationModule(
    val label: String,
    val icon: ImageVector,
) {
    EMBLEM("Emblema", Icons.Rounded.Verified),
    FINISH("Acabado", Icons.Rounded.Palette),
    NAME("Nombre", Icons.Rounded.TextFields),
    MOTION("Animación", Icons.Rounded.AutoAwesome),
    CARD("Tarjeta", Icons.Rounded.Brush),
    TITLE("Sello", Icons.Rounded.Style),
}

private enum class IdentityPreviewContext(val label: String) {
    COMMENT("Comentario"),
    PROFILE("Perfil"),
    COMMUNITY("Comunidad"),
}

fun LazyListScope.adminCustomizationTabItems(
    ownProfile: PublicUserProfile,
    users: List<PublicUserProfile>,
    isSuperAdmin: Boolean,
    busy: Boolean,
    identitySyncStatus: AdminIdentitySyncStatus = AdminIdentitySyncStatus.Idle,
    onSaveIdentity: (
        targetUserId: String,
        style: AdminIdentityStyle,
        resetToGoldDefault: Boolean,
        onSaved: (AdminIdentityStyle) -> Unit,
    ) -> Unit,
) {
    item(key = "admin_customization_hub") {
        AdminCustomizationHubContent(
            ownProfile = ownProfile,
            users = users,
            isSuperAdmin = isSuperAdmin,
            busy = busy,
            identitySyncStatus = identitySyncStatus,
            onSaveIdentity = onSaveIdentity,
        )
    }
}

@Composable
private fun AdminCustomizationHubContent(
    ownProfile: PublicUserProfile,
    users: List<PublicUserProfile>,
    isSuperAdmin: Boolean,
    busy: Boolean,
    identitySyncStatus: AdminIdentitySyncStatus,
    onSaveIdentity: (String, AdminIdentityStyle, Boolean, (AdminIdentityStyle) -> Unit) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val availableTargets = remember(ownProfile, users, isSuperAdmin) {
        if (!isSuperAdmin) {
            listOf(ownProfile)
        } else {
            val others = users.filter { it.userId != ownProfile.userId }
            listOf(ownProfile) + others
        }
    }

    var selectedTargetUid by remember(ownProfile.userId) { mutableStateOf(ownProfile.userId) }
    val targetProfile = remember(selectedTargetUid, availableTargets, ownProfile) {
        availableTargets.firstOrNull { it.userId == selectedTargetUid } ?: ownProfile
    }

    var hasLocalEdits by remember(targetProfile.userId) { mutableStateOf(false) }
    var draft by remember(targetProfile.userId) {
        val resolved = AdminIdentityCatalog.resolveEffective(targetProfile, isKnownAdmin = true)
        mutableStateOf(resolved.copy(enabled = true, isAdminIdentity = true))
    }
    LaunchedEffect(targetProfile.userId, targetProfile.adminIdentity) {
        if (!hasLocalEdits) {
            val resolved = AdminIdentityCatalog.resolveEffective(targetProfile, isKnownAdmin = true)
            draft = resolved.copy(enabled = true, isAdminIdentity = true)
        }
    }

    var selectedModule by remember { mutableStateOf(CustomizationModule.EMBLEM) }
    var previewContext by remember { mutableStateOf(IdentityPreviewContext.COMMENT) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Target selector (Super Admin can style self or any delegated/community account)
        if (isSuperAdmin && availableTargets.size > 1) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = KoriPalette.BadgeAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Cuenta objetivo",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = KoriPalette.TextPrimary,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        availableTargets.take(20).forEach { target ->
                            val isSelected = target.userId == selectedTargetUid
                            val isSelf = target.userId == ownProfile.userId
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedTargetUid = target.userId },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) KoriPalette.BadgeAmber.copy(alpha = 0.20f) else presetTheme.glassSurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) KoriPalette.BadgeAmber else presetTheme.glassBorder,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ModularFramedAvatar(
                                        avatarType = target.avatarType,
                                        avatarValue = target.avatarValue,
                                        username = target.username,
                                        frameConfig = target.activeFrame,
                                        size = 26.dp,
                                        animate = false,
                                    )
                                    VerifiedIdentityName(
                                        text = if (isSelf) "Mi perfil" else target.formattedHandle.ifBlank { target.username },
                                        profile = target,
                                        isKnownAdmin = isSelf,
                                        textStyle = MaterialTheme.typography.labelMedium,
                                        defaultColor = if (isSelected) KoriPalette.BadgeAmber else KoriPalette.TextPrimary,
                                        badgeSize = 13.dp,
                                        animateBadge = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Live 3-Mode Preview Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_customize_preview_card"),
            shape = RoundedCornerShape(20.dp),
            borderColor = parseIdentityHex(draft.cardBorderHex, KoriPalette.BadgeAmber).copy(alpha = 0.35f),
            contentPadding = PaddingValues(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Vista previa en vivo",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = KoriPalette.TextPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IdentityPreviewContext.entries.forEach { mode ->
                            val active = previewContext == mode
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 34.dp)
                                    .clip(CircleShape)
                                    .clickable { previewContext = mode },
                                shape = CircleShape,
                                color = if (active) presetTheme.primaryAccent.copy(alpha = 0.22f) else Color.Transparent,
                                border = BorderStroke(
                                    0.75.dp,
                                    if (active) presetTheme.primaryAccent else presetTheme.glassBorder,
                                ),
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                val previewProfile = remember(targetProfile, draft) {
                    targetProfile.copy(adminIdentity = draft.sanitized(forceAdminFlag = true).copy(enabled = true))
                }
                val previewBorder = resolveAdminCardBorderStroke(draft, presetTheme.glassBorder)

                when (previewContext) {
                    IdentityPreviewContext.COMMENT -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = presetTheme.glassSurface.copy(alpha = 0.68f),
                            border = previewBorder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                GlobalCommentIdentityHeader(
                                    profile = previewProfile,
                                    subtitle = "",
                                    animate = true,
                                    playCommentVideo = previewProfile.isVideoCommentBanner,
                                    animateCommentGif = true,
                                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                                    showBorder = false,
                                    compactCommentMode = true,
                                    isKnownAdmin = true,
                                    identityOverride = draft,
                                    useLightweightCommentPool = false,
                                )
                                Text(
                                    text = "Ejemplo de comentario con tu identidad exclusiva.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                    color = KoriPalette.TextPrimary,
                                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "♡ 12   Responder",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextSecondary,
                                    )
                                    Text(
                                        text = "Hace 2 min  ⋮",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextMuted,
                                    )
                                }
                            }
                        }
                    }

                    IdentityPreviewContext.PROFILE -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = presetTheme.bgBottom.copy(alpha = 0.85f),
                            border = previewBorder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(modifier = Modifier.fillMaxWidth().height(98.dp)) {
                                ProfileBannerBackdrop(
                                    bannerType = previewProfile.bannerType,
                                    bannerValue = previewProfile.bannerValue,
                                    effectConfig = previewProfile.activeEffect,
                                    animate = false,
                                    playVideo = false,
                                    modifier = Modifier.matchParentSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.35f)),
                                            ),
                                        ),
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ModularFramedAvatar(
                                        avatarType = previewProfile.avatarType,
                                        avatarValue = previewProfile.avatarValue,
                                        username = previewProfile.username,
                                        frameConfig = previewProfile.activeFrame,
                                        size = 54.dp,
                                        frameMediaType = previewProfile.frameMediaType,
                                        frameMediaValue = previewProfile.frameMediaValue,
                                        animate = true,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        VerifiedIdentityName(
                                            text = previewProfile.formattedHandle.ifBlank { "@admin" },
                                            profile = previewProfile,
                                            styleOverride = draft,
                                            isKnownAdmin = true,
                                            textStyle = MaterialTheme.typography.titleMedium,
                                            badgeSize = 17.dp,
                                            showPresenceDot = true,
                                            animateBadge = true,
                                        )
                                        if (draft.staffTitle.isNotBlank()) {
                                            AdminStaffTitleChip(style = draft)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    IdentityPreviewContext.COMMUNITY -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = presetTheme.glassSurfaceElevated,
                            border = previewBorder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ModularFramedAvatar(
                                    avatarType = previewProfile.avatarType,
                                    avatarValue = previewProfile.avatarValue,
                                    username = previewProfile.username,
                                    frameConfig = previewProfile.activeFrame,
                                    size = 46.dp,
                                    animate = false,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    VerifiedIdentityName(
                                        text = previewProfile.formattedHandle.ifBlank { "@admin" },
                                        profile = previewProfile,
                                        styleOverride = draft,
                                        isKnownAdmin = true,
                                        textStyle = MaterialTheme.typography.titleSmall,
                                        badgeSize = 15.dp,
                                        showPresenceDot = true,
                                        animateBadge = true,
                                    )
                                    if (draft.staffTitle.isNotBlank()) {
                                        AdminStaffTitleChip(style = draft)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. One-tap Admin Signature Presets
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Firmas rápidas de administrador",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = KoriPalette.TextPrimary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AdminIdentityCatalog.presets.forEach { preset ->
                        val accent = parseIdentityHex(preset.style.iconPrimaryHex, KoriPalette.BadgeAmber)
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    hasLocalEdits = true
                                    draft = preset.style.copy(enabled = true, isAdminIdentity = true)
                                }
                                .testTag("admin_preset_${preset.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(0.9.dp, accent.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                VerifiedBadgeGlyph(style = preset.style, size = 16.dp, animate = false)
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KoriPalette.TextPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Extensible Module Category Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CustomizationModule.entries.forEach { module ->
                val active = selectedModule == module
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable { selectedModule = module }
                        .testTag("admin_custom_mod_${module.name.lowercase()}"),
                    shape = CircleShape,
                    color = if (active) KoriPalette.BadgeAmber.copy(alpha = 0.92f) else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (active) Color.White.copy(alpha = 0.30f) else presetTheme.glassBorder,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = module.icon,
                            contentDescription = module.label,
                            tint = if (active) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = module.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                        )
                    }
                }
            }
        }

        // 5. Active Customization Module Card
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(14.dp),
        ) {
            when (selectedModule) {
                CustomizationModule.EMBLEM -> EmblemCatalogModule(draft = draft, onDraftChange = { hasLocalEdits = true; draft = it })
                CustomizationModule.FINISH -> EmblemFinishModule(draft = draft, onDraftChange = { hasLocalEdits = true; draft = it })
                CustomizationModule.NAME -> NameTypographyModule(draft = draft, onDraftChange = { hasLocalEdits = true; draft = it })
                CustomizationModule.MOTION -> MotionAndPresenceModule(draft = draft, onDraftChange = { hasLocalEdits = true; draft = it })
                CustomizationModule.CARD -> CardAndAtmosphereModule(draft = draft, onDraftChange = { hasLocalEdits = true; draft = it })
                CustomizationModule.TITLE -> StaffTitleModule(draft = draft, onDraftChange = { hasLocalEdits = true; draft = it })
            }
        }

        // 6. Cloud sync status chip
        if (identitySyncStatus !is AdminIdentitySyncStatus.Idle) {
            val (statusText, statusColor) = when (identitySyncStatus) {
                is AdminIdentitySyncStatus.Saving -> "Guardando en la nube…" to KoriPalette.BadgeAmber
                is AdminIdentitySyncStatus.Saved -> "Sincronizado en la nube" to KoriPalette.BadgeEmerald
                is AdminIdentitySyncStatus.Error -> "Error al guardar: ${identitySyncStatus.message}" to KoriPalette.ErrorRed
                AdminIdentitySyncStatus.Idle -> "" to KoriPalette.TextMuted
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_customize_sync_status"),
                shape = RoundedCornerShape(12.dp),
                color = statusColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (identitySyncStatus is AdminIdentitySyncStatus.Error) {
                        TextButtonLikeChip(
                            label = "Reintentar",
                            accent = KoriPalette.ErrorRed,
                            enabled = !busy,
                            onClick = {
                                onSaveIdentity(
                                    targetProfile.userId,
                                    draft.sanitized(forceAdminFlag = true).copy(enabled = true),
                                    false,
                                ) { saved ->
                                    hasLocalEdits = false
                                    draft = saved
                                }
                            },
                        )
                    }
                }
            }
        }

        // 7. Save / Restore Gold Default Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val gold = AdminIdentityCatalog.goldDefault()
                    draft = gold.copy(enabled = true, isAdminIdentity = true)
                    hasLocalEdits = false
                    onSaveIdentity(targetProfile.userId, gold, true) { saved ->
                        hasLocalEdits = false
                        draft = saved.copy(enabled = true, isAdminIdentity = true)
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("admin_customize_reset_btn"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, KoriPalette.BadgeAmber.copy(alpha = 0.55f)),
            ) {
                Icon(
                    Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = KoriPalette.BadgeAmber,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text("Dorado base", color = KoriPalette.BadgeAmber, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Button(
                onClick = {
                    onSaveIdentity(
                        targetProfile.userId,
                        draft.sanitized(forceAdminFlag = true).copy(enabled = true),
                        false,
                    ) { saved ->
                        hasLocalEdits = false
                        draft = saved
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .weight(1.35f)
                    .heightIn(min = 50.dp)
                    .testTag("admin_customize_save_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KoriPalette.BadgeAmber,
                    contentColor = presetTheme.onPrimaryAccent,
                ),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Guardar estilo", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TextButtonLikeChip(
    label: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
