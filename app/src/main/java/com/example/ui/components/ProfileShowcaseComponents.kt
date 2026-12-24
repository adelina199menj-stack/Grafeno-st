package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.network.UrlSecurity
import com.example.domain.model.GenreStatEntry
import com.example.domain.model.PinnedFavoriteAnime
import com.example.domain.model.PublicUserProfile
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

private val ChartPaletteColors: List<Color>
    @Composable
    @androidx.compose.runtime.ReadOnlyComposable
    get() = listOf(
        KoriPalette.BadgeCyan,
        KoriPalette.BadgePurple,
        KoriPalette.BadgeTeal,
        KoriPalette.BadgeAmber,
        KoriPalette.BadgeBlue,
        KoriPalette.BadgeEmerald,
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileHeroShowcaseCard(
    profile: PublicUserProfile,
    isOwnProfile: Boolean,
    isGuest: Boolean = false,
    onEditClick: (() -> Unit)? = null,
    onOpenStoreClick: (() -> Unit)? = null,
    onConnectGoogleClick: (() -> Unit)? = null,
    isConnectingGoogle: Boolean = false,
    authError: String? = null,
    isAudioMuted: Boolean = false,
    onToggleAudioMute: (() -> Unit)? = null,
    isKnownAdmin: Boolean = false,
    topInsetPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val primaryColor = parseHexColorOrFallback(profile.activeFrame.primaryColorHex, presetTheme.primaryAccent)
    val cleanBadges = remember(profile.badges) {
        profile.badges.filter { it.isNotBlank() && !it.equals("Otaku", ignoreCase = true) }.take(4)
    }
    val placement = remember(profile.placementConfig, profile.frameScale, profile.bannerAlignX, profile.bannerAlignY) {
        profile.effectiveProfilePlacement
    }
    val density = LocalDensity.current
    val bannerHeight = 204.dp + topInsetPadding
    val bannerHeightPx = with(density) { bannerHeight.toPx() }
    var heroHeightPx by remember { mutableIntStateOf(0) }
    val transitionYFraction = remember(bannerHeightPx, heroHeightPx) {
        if (heroHeightPx > 0) {
            (bannerHeightPx / heroHeightPx.toFloat()).coerceIn(0.28f, 0.78f)
        } else {
            0.54f
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { heroHeightPx = it.height }
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
            .testTag(if (isOwnProfile) "own_profile_hero_card" else "public_profile_hero_card"),
    ) {
        // 1. Edge-to-edge banner artwork with seamless soft bottom dissolve
        ProfileBannerBackdrop(
            bannerType = profile.bannerType,
            bannerValue = profile.bannerValue,
            effectConfig = profile.activeEffect,
            bannerAlignX = placement.bannerAlignX,
            bannerAlignY = placement.bannerAlignY,
            bannerZoom = placement.bannerZoom,
            drawBottomScrim = false,
            seamlessEdgeFade = true,
            playVideo = true,
            videoMuted = isAudioMuted || profile.bannerAudio.hasAudio,
            videoVolume = profile.bannerAudio.volume.takeIf { it > 0f } ?: 0.8f,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(bannerHeight),
        )

        // 2. Full-hero customizable gradient & artistic transition dissolving into screen background
        ProfileBannerGradientOverlay(
            config = profile.bannerGradient,
            transitionYFraction = transitionYFraction,
            modifier = Modifier.matchParentSize(),
        )

        // 3. Foreground Identity, Bio & Actions
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeight),
            ) {
                val showAudioToggle = profile.hasBannerAudioOrVideo && onToggleAudioMute != null
                var identityColumnHeightPx by remember { mutableIntStateOf(0) }
                var usernameLineHeightPx by remember { mutableIntStateOf(0) }

                // Bottom-anchored avatar + identity
                val avatarSize = 86.dp
                val identityStartSpacing = remember(
                    profile.frameMediaType,
                    profile.frameMediaValue,
                    placement.profileScale,
                    placement.profileOffsetX,
                ) {
                    framedAvatarEndSpacing(
                        avatarSize = avatarSize,
                        frameScale = placement.profileScale,
                        frameOffsetX = placement.profileOffsetX,
                        frameMediaType = profile.frameMediaType,
                        frameMediaValue = profile.frameMediaValue,
                        baseGapNoFrame = 16.dp,
                        baseGapPresetFrame = 20.dp,
                        baseGapCustomFrame = 24.dp,
                        maxTotalGap = 48.dp,
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(identityStartSpacing),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    ModularFramedAvatar(
                        avatarType = profile.avatarType,
                        avatarValue = profile.avatarValue,
                        username = profile.username,
                        frameConfig = profile.activeFrame,
                        size = avatarSize,
                        frameScale = placement.profileScale,
                        frameOffsetX = placement.profileOffsetX,
                        frameOffsetY = placement.profileOffsetY,
                        frameMediaType = profile.frameMediaType,
                        frameMediaValue = profile.frameMediaValue,
                        onClick = if (isOwnProfile) onEditClick else null,
                        contentDescriptionText = if (isOwnProfile) "Editar perfil" else "Avatar de ${profile.username}",
                    )
                    val effectiveIdentity = remember(profile, isKnownAdmin) {
                        com.example.domain.model.AdminIdentityCatalog.resolveEffective(profile, isKnownAdmin)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 2.dp)
                            .onSizeChanged { identityColumnHeightPx = it.height },
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        VerifiedIdentityName(
                            text = profile.displayIdentity,
                            profile = profile,
                            styleOverride = effectiveIdentity,
                            isKnownAdmin = isKnownAdmin,
                            textStyle = MaterialTheme.typography.titleLarge,
                            defaultColor = KoriPalette.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            badgeSize = 18.dp,
                            showPresenceDot = true,
                            modifier = Modifier
                                .padding(end = if (showAudioToggle) 32.dp else 0.dp)
                                .onSizeChanged { usernameLineHeightPx = it.height },
                        )
                        val hasStaffTitle = effectiveIdentity.staffTitle.isNotBlank()
                        if (hasStaffTitle || profile.currentStatus.isNotBlank()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (hasStaffTitle) {
                                    AdminStaffTitleChip(style = effectiveIdentity)
                                }
                                if (profile.currentStatus.isNotBlank()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = presetTheme.bgBottom.copy(alpha = 0.78f),
                                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.42f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(KoriPalette.BadgeEmerald),
                                            )
                                            Text(
                                                text = profile.currentStatus,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = KoriPalette.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (cleanBadges.isNotEmpty()) {
                            Text(
                                text = cleanBadges.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (hasStaffTitle && profile.currentStatus.isBlank() && cleanBadges.isNotEmpty()) {
                            Text(
                                text = cleanBadges.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (showAudioToggle) {
                    val audioButtonBottomPadding = remember(identityColumnHeightPx, usernameLineHeightPx, density) {
                        if (identityColumnHeightPx > 0 && usernameLineHeightPx > 0) {
                            val centerFromBottom = 14.dp + with(density) {
                                (identityColumnHeightPx - usernameLineHeightPx / 2f).toDp()
                            }
                            (centerFromBottom - 24.dp).coerceAtLeast(0.dp)
                        } else {
                            48.dp
                        }
                    }
                    IconButton(
                        onClick = onToggleAudioMute,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 4.dp, bottom = audioButtonBottomPadding)
                            .testTag("profile_banner_audio_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isAudioMuted) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = stringResource(
                                if (isAudioMuted) {
                                    R.string.profile_banner_audio_unmute
                                } else {
                                    R.string.profile_banner_audio_mute
                                },
                            ),
                            tint = if (isAudioMuted) {
                                KoriPalette.TextMuted.copy(alpha = 0.62f)
                            } else {
                                KoriPalette.TextSecondary.copy(alpha = 0.78f)
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Editorial Profile Details Body
            val showBio = profile.bio.isNotBlank() || isOwnProfile
            val showExtraBadgeChips = cleanBadges.isNotEmpty() && profile.currentStatus.isNotBlank()
            val showOwnerActions = isOwnProfile && (onEditClick != null || onOpenStoreClick != null || (isGuest && onConnectGoogleClick != null))

            if (showBio || showExtraBadgeChips || !authError.isNullOrBlank() || showOwnerActions) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showBio) {
                        Text(
                            text = profile.bio.ifBlank {
                                "Personaliza tu biografía, estado, vitrina de favoritos y estilo visual."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (profile.bio.isNotBlank()) KoriPalette.TextPrimary else KoriPalette.TextSecondary,
                        )
                    }

                    // When currentStatus occupies the banner subtitle, show badges cleanly here without duplication
                    if (showExtraBadgeChips) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            cleanBadges.forEachIndexed { idx, badge ->
                                val chipTint = ChartPaletteColors[idx % ChartPaletteColors.size]
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = chipTint.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, chipTint.copy(alpha = 0.36f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = chipTint,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = KoriPalette.TextPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!authError.isNullOrBlank()) {
                        Text(
                            text = authError,
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.ErrorRed,
                        )
                    }

                    if (showOwnerActions) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val design = com.example.ui.theme.LocalAppDesign.current
                            val isNeo = design.style == com.example.ui.theme.AppVisualStyle.NEOBRUTALISM
                            if (onEditClick != null) {
                                OutlinedButton(
                                    onClick = onEditClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("edit_profile_button"),
                                    shape = design.shapes.button,
                                    border = BorderStroke(
                                        if (isNeo) design.elevation.borderWidth else 1.dp,
                                        if (isNeo) design.colors.border else presetTheme.glassBorder,
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isNeo) design.colors.surface else Color.Transparent,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = null,
                                        tint = KoriPalette.TextPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Editar perfil",
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                        color = KoriPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (isGuest && onConnectGoogleClick != null) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !isConnectingGoogle, onClick = onConnectGoogleClick)
                                        .testTag("profile_connect_google_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    color = presetTheme.glassSurfaceElevated.copy(alpha = 0.85f),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                presetTheme.primaryAccent.copy(alpha = 0.48f),
                                                presetTheme.glassBorder,
                                            ),
                                        ),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (isConnectingGoogle) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = presetTheme.primaryAccent,
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            GoogleMultiColorGMark(modifier = Modifier.size(20.dp))
                                        }
                                        Text(
                                            text = if (isConnectingGoogle) "Conectando…" else "Conectar con Google",
                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = KoriPalette.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = KoriPalette.TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            } else if (onOpenStoreClick != null) {
                                Button(
                                    onClick = onOpenStoreClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("open_store_from_profile_button"),
                                    shape = design.shapes.button,
                                    border = if (isNeo) BorderStroke(design.elevation.borderWidth, design.colors.border) else null,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = presetTheme.primaryAccent,
                                        contentColor = presetTheme.onPrimaryAccent,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Palette,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Tienda y Estilo",
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                        fontWeight = FontWeight.Bold,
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

        // 4. Non-interactive foreground depth pass (drips, splatters, frost, embers,
        //    smoke) drawn strictly over buttons and badges so they physically stain UI.
        ProfileBannerForegroundOverlay(
            config = profile.bannerGradient,
            transitionYFraction = transitionYFraction,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
private fun GoogleMultiColorGMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.21f
        val inset = stroke * 0.55f
        val arcSize = Size(w - inset * 2f, h - inset * 2f)
        val topLeft = Offset(inset, inset)

        // Blue top-right & bar
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -10f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        // Green bottom-right
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 60f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        // Yellow bottom-left
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 150f,
            sweepAngle = 68f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        // Red top-left
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 216f,
            sweepAngle = 104f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        // Horizontal G crossbar
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(w * 0.50f, h * 0.52f),
            end = Offset(w - inset * 0.45f, h * 0.52f),
            strokeWidth = stroke,
            cap = StrokeCap.Butt,
        )
    }
}

@Composable
fun ProfileStatsSection(
    profile: PublicUserProfile,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val animatedEpisodes by animateIntAsState(
        targetValue = profile.watchedEpisodesCount,
        animationSpec = tween(durationMillis = 450),
        label = "stat_episodes",
    )
    val animatedCompleted by animateIntAsState(
        targetValue = profile.completedCount,
        animationSpec = tween(durationMillis = 450),
        label = "stat_completed",
    )
    val animatedSaved by animateIntAsState(
        targetValue = profile.savedCount,
        animationSpec = tween(durationMillis = 450),
        label = "stat_saved",
    )
    val animatedMinutes by animateIntAsState(
        targetValue = profile.totalWatchMinutes,
        animationSpec = tween(durationMillis = 450),
        label = "stat_minutes",
    )
    val watchHoursText = remember(animatedMinutes) {
        val h = animatedMinutes / 60
        val m = animatedMinutes % 60
        if (h > 0) "${h}h" else "${m}m"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_stats_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Estadísticas",
            style = MaterialTheme.typography.titleMedium,
            color = KoriPalette.TextPrimary,
        )

        val metricAccent = KoriPalette.AccentText
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProfileMetricTile(
                icon = Icons.Rounded.PlayCircleOutline,
                value = "$animatedEpisodes",
                label = "Episodios",
                accentColor = metricAccent,
                modifier = Modifier.weight(1f),
            )
            ProfileMetricTile(
                icon = Icons.Rounded.CheckCircleOutline,
                value = "$animatedCompleted",
                label = "Completados",
                accentColor = metricAccent,
                modifier = Modifier.weight(1f),
            )
            ProfileMetricTile(
                icon = Icons.Rounded.FormatListBulleted,
                value = "$animatedSaved",
                label = "En lista",
                accentColor = metricAccent,
                modifier = Modifier.weight(1f),
            )
            ProfileMetricTile(
                icon = Icons.Rounded.Schedule,
                value = watchHoursText,
                label = "Tiempo",
                accentColor = metricAccent,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ProfileMetricTile(
    icon: ImageVector,
    value: String,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val design = com.example.ui.theme.LocalAppDesign.current
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(design.shapes.badge)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = KoriPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ProfilePinnedShowcaseSection(
    pinnedFavorites: List<PinnedFavoriteAnime>,
    isOwnProfile: Boolean,
    onOpenAnime: (String) -> Unit,
    onEditFavorites: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val maxSlots = 5

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_pinned_showcase"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = KoriPalette.AccentText,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Vitrina de Favoritos",
                    style = MaterialTheme.typography.titleMedium,
                    color = KoriPalette.TextPrimary,
                )
            }
            if (isOwnProfile && onEditFavorites != null) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onEditFavorites)
                        .padding(horizontal = 8.dp)
                        .testTag("edit_pinned_favorites_link"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                Text(
                    text = if (pinnedFavorites.isEmpty()) "Editar" else "Editar (${pinnedFavorites.size}/$maxSlots)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = KoriPalette.AccentText,
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = KoriPalette.AccentText,
                    modifier = Modifier.size(16.dp),
                )
                }
            }
        }

        if (isOwnProfile) {
            val shownPinned = pinnedFavorites.take(maxSlots)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                shownPinned.forEachIndexed { idx, fav ->
                    CompactPinnedSlotCard(
                        rank = idx + 1,
                        favorite = fav,
                        onClick = { onOpenAnime(fav.slug) },
                        modifier = Modifier.weight(1f),
                    )
                }
                val emptyCount = (maxSlots - shownPinned.size).coerceAtLeast(0)
                repeat(emptyCount) { slotIdx ->
                    AddPinnedSlotCard(
                        isPrimaryAdd = slotIdx == 0,
                        onClick = onEditFavorites ?: {},
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else if (pinnedFavorites.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(16.dp),
            ) {
                Text(
                    text = "Este usuario aún no ha fijado favoritos en su vitrina.",
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.TextSecondary,
                )
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(pinnedFavorites, key = { _, item -> item.slug }) { index, fav ->
                    PinnedFavoriteCard(
                        rank = index + 1,
                        favorite = fav,
                        onClick = { onOpenAnime(fav.slug) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactPinnedSlotCard(
    rank: Int,
    favorite: PinnedFavoriteAnime,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val context = LocalContext.current
    val safeUrl = remember(favorite.posterUrl) { UrlSecurity.validatePublicHttpsUrl(favorite.posterUrl) }
    val rankColor = when (rank) {
        1 -> KoriPalette.BadgeAmber
        2 -> presetTheme.primaryAccent
        3 -> KoriPalette.BadgePurple
        else -> KoriPalette.TextSecondary
    }

    Surface(
        modifier = modifier
            .aspectRatio(0.68f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("pinned_favorite_${favorite.slug}"),
        shape = RoundedCornerShape(14.dp),
        color = presetTheme.glassSurfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (rank == 1) rankColor.copy(alpha = 0.55f) else presetTheme.glassBorder,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (safeUrl != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(safeUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = favorite.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = KoriPalette.TextMuted,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(22.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                            startY = 60f,
                        ),
                    ),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp),
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.72f),
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    fontWeight = FontWeight.Bold,
                    color = rankColor,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            Text(
                text = favorite.title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 5.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun AddPinnedSlotCard(
    isPrimaryAdd: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val borderColor = if (isPrimaryAdd) {
        presetTheme.primaryAccent.copy(alpha = 0.35f)
    } else {
        presetTheme.glassBorder.copy(alpha = 0.55f)
    }
    Box(
        modifier = modifier
            .aspectRatio(0.68f)
            .clip(RoundedCornerShape(14.dp))
            .background(
                presetTheme.glassSurface.copy(alpha = if (isPrimaryAdd) 0.78f else 0.38f),
            )
            .clickable(onClick = onClick)
            .testTag(if (isPrimaryAdd) "add_pinned_favorite_slot" else "empty_pinned_favorite_slot"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = borderColor,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = if (isPrimaryAdd) null else PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                ),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Añadir favorito",
                tint = if (isPrimaryAdd) KoriPalette.TextSecondary else KoriPalette.TextMuted,
                modifier = Modifier.size(20.dp),
            )
            if (isPrimaryAdd) {
                Text(
                    text = "Añadir",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = KoriPalette.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PinnedFavoriteCard(
    rank: Int,
    favorite: PinnedFavoriteAnime,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val context = LocalContext.current
    val safeUrl = remember(favorite.posterUrl) { UrlSecurity.validatePublicHttpsUrl(favorite.posterUrl) }
    val rankColor = when (rank) {
        1 -> KoriPalette.BadgeAmber
        2 -> presetTheme.primaryAccent
        3 -> KoriPalette.BadgePurple
        else -> KoriPalette.TextSecondary
    }

    GlassCard(
        modifier = Modifier
            .width(114.dp)
            .testTag("pinned_favorite_${favorite.slug}"),
        shape = RoundedCornerShape(16.dp),
        borderColor = if (rank == 1) rankColor.copy(alpha = 0.55f) else presetTheme.glassBorder,
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .background(presetTheme.glassSurfaceElevated),
        ) {
            if (safeUrl != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(safeUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = favorite.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = KoriPalette.TextMuted,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                            startY = 80f,
                        ),
                    ),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, rankColor.copy(alpha = 0.75f)),
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = rankColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            favorite.score?.let { sc ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = KoriPalette.BadgeAmber,
                            modifier = Modifier.size(10.dp),
                        )
                        Text(
                            text = String.format("%.1f", sc),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color.White,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = favorite.title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (favorite.categoryName.isNotBlank()) {
                    Text(
                        text = favorite.categoryName,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileRecentActivityCard(
    profile: PublicUserProfile,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val hasActivity = profile.recentActivityTitle.isNotBlank() || profile.currentStatus.isNotBlank()
    val watchHoursText = remember(profile.totalWatchMinutes) {
        val h = profile.totalWatchMinutes / 60
        val m = profile.totalWatchMinutes % 60
        when {
            h > 0 -> "${h}h ${m}m"
            else -> "${m}m"
        }
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_activity_card"),
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TintedIconBadgeCompact(
                        icon = Icons.Rounded.History,
                        tint = KoriPalette.AccentText,
                    )
                    Text(
                        text = "Estado y Actividad",
                        style = MaterialTheme.typography.titleMedium,
                        color = KoriPalette.TextPrimary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val design = com.example.ui.theme.LocalAppDesign.current
                    Surface(
                        shape = design.shapes.badge,
                        color = presetTheme.activePillBg,
                        border = if (design.style == com.example.ui.theme.AppVisualStyle.NEOBRUTALISM) {
                            BorderStroke(1.5.dp, design.colors.border)
                        } else {
                            null
                        },
                    ) {
                        Text(
                            text = "$watchHoursText vistos",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = KoriPalette.OnActivePill,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (onClick != null) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Ver actividad",
                            tint = KoriPalette.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (!hasActivity) {
                Text(
                    text = "Sin actividad reciente registrada todavía.",
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.TextSecondary,
                )
            } else {
                if (profile.recentActivityTitle.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(presetTheme.glassSurfaceElevated.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleOutline,
                            contentDescription = null,
                            tint = presetTheme.primaryAccent,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = profile.recentActivityTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = KoriPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (profile.recentActivityDetail.isNotBlank()) {
                                Text(
                                    text = profile.recentActivityDetail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KoriPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                } else if (profile.currentStatus.isNotBlank()) {
                    Text(
                        text = profile.currentStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoriPalette.TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileTasteAndStatsSection(
    profile: PublicUserProfile,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ProfileStatsSection(profile = profile)
        if (profile.genreStats.isNotEmpty()) {
            ProfileGenreTasteSection(genreStats = profile.genreStats)
        }
    }
}

@Composable
fun ProfileGenreTasteSection(
    genreStats: List<GenreStatEntry>,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    GenreDistributionChartCard(
        genreStats = genreStats,
        accentColor = presetTheme.primaryAccent,
        modifier = modifier,
    )
}

@Composable
private fun GenreDistributionChartCard(
    genreStats: List<GenreStatEntry>,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val cleanStats = remember(genreStats) {
        com.example.domain.model.GenreAffinityCalculator.sanitizeGenreStats(genreStats)
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_genre_chart_card"),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Afinidad por género",
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                )
                if (cleanStats.isNotEmpty()) {
                    Text(
                        text = "Top ${cleanStats.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextMuted,
                    )
                }
            }
            if (cleanStats.isEmpty()) {
                Text(
                    text = "Agrega y mira títulos para calcular tu afinidad real por género.",
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.TextSecondary,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Donut chart driven by rounded affinity percentages so ring and bars stay aligned
                    val chartColors = ChartPaletteColors
                    Box(
                        modifier = Modifier.size(104.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val totalPct = cleanStats.sumOf { it.percentage }.coerceAtLeast(1).toFloat()
                            val strokeW = 14.dp.toPx()
                            val inset = strokeW / 2f + 2.dp.toPx()
                            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                            var startAngle = -90f
                            cleanStats.forEachIndexed { idx, entry ->
                                val sweep = (entry.percentage / totalPct) * 360f
                                val gap = if (cleanStats.size > 1) 4f else 0f
                                drawArc(
                                    color = chartColors[idx % chartColors.size],
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - gap).coerceAtLeast(4f),
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                )
                                startAngle += sweep
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        ) {
                            Text(
                                text = "${cleanStats.first().percentage}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                            )
                            Text(
                                text = cleanStats.first().genre,
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Horizontal progress bars
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        cleanStats.forEachIndexed { idx, entry ->
                            val barColor = ChartPaletteColors[idx % ChartPaletteColors.size]
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = entry.genre,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${entry.percentage}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = barColor,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(presetTheme.glassSurfaceElevated),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((entry.percentage / 100f).coerceIn(0.06f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(barColor),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TintedIconBadgeCompact(
    icon: ImageVector,
    tint: Color,
) {
    val design = com.example.ui.theme.LocalAppDesign.current
    val isNeo = design.style == com.example.ui.theme.AppVisualStyle.NEOBRUTALISM
    Surface(
        shape = design.shapes.badge,
        color = tint.copy(alpha = 0.16f),
        border = BorderStroke(
            width = if (isNeo) 1.5.dp else 1.dp,
            color = if (isNeo) design.colors.border else tint.copy(alpha = 0.25f),
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(6.dp)
                .size(16.dp),
        )
    }
}
