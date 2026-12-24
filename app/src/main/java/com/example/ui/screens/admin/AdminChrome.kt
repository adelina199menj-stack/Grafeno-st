package com.example.ui.screens.admin

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AdminAccessState
import com.example.ui.theme.FrostedBackdropOverlay
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

enum class AdminConsoleTab(
    val label: String,
    val icon: ImageVector,
) {
    REPORTS("Reportes", Icons.Rounded.Flag),
    CATALOG("Catálogo", Icons.Rounded.Storefront),
    EVENTS("Eventos", Icons.Rounded.Campaign),
    GIFTS("Regalos", Icons.Rounded.CardGiftcard),
    MODERATION("Cuentas", Icons.Rounded.Block),
    ECONOMY("Economía", Icons.Rounded.Savings),
    ROLES("Roles", Icons.Rounded.Security),
    CUSTOMIZE("Personalizar", Icons.Rounded.AutoAwesome),
    AUDIT("Auditoría", Icons.Rounded.History),
    ;

    companion object {
        fun availableFor(adminAccess: AdminAccessState): List<AdminConsoleTab> = buildList {
            if (adminAccess.canManageReports) add(REPORTS)
            if (adminAccess.canManageCatalog) add(CATALOG)
            if (adminAccess.canManageEvents) add(EVENTS)
            if (adminAccess.canGrantRewards) add(GIFTS)
            if (adminAccess.canModerateUsers) add(MODERATION)
            if (adminAccess.canManageEconomy) add(ECONOMY)
            if (adminAccess.canManageRoles) add(ROLES)
            if (adminAccess.canCustomizeIdentity) add(CUSTOMIZE)
            if (adminAccess.canViewAuditLogs) add(AUDIT)
        }
    }
}

internal data class AdminKpiStat(
    val label: String,
    val value: String,
    val accent: Color,
)

@Composable
internal fun AdminTopFloatingChrome(
    backdropLayer: GraphicsLayer?,
    rootOriginInWindow: Offset,
    glassTint: Color,
    glassBorderBrush: Brush,
    stats: List<AdminKpiStat>,
    onBack: () -> Unit,
    backOnRight: Boolean = false,
    backTestTag: String = "admin_console_back",
    modifier: Modifier = Modifier,
) {
    var backOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }
    var kpiOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }
    var logoOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val backButton: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .onGloballyPositioned { backOriginInWindow = it.positionInWindow() }
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    FrostedBackdropOverlay(
                        backdropLayer = backdropLayer,
                        rootOriginInWindow = { rootOriginInWindow },
                        targetOriginInWindow = { backOriginInWindow },
                        tintColor = glassTint,
                        borderBrush = glassBorderBrush,
                    )
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(backTestTag),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = KoriPalette.TextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            val logoBadge: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .onGloballyPositioned { logoOriginInWindow = it.positionInWindow() }
                        .clip(CircleShape)
                        .testTag("admin_console_logo"),
                    contentAlignment = Alignment.Center,
                ) {
                    FrostedBackdropOverlay(
                        backdropLayer = backdropLayer,
                        rootOriginInWindow = { rootOriginInWindow },
                        targetOriginInWindow = { logoOriginInWindow },
                        tintColor = glassTint,
                        borderBrush = Brush.verticalGradient(
                            listOf(
                                KoriPalette.BadgeAmber.copy(alpha = 0.72f),
                                KoriPalette.BadgeAmber.copy(alpha = 0.30f),
                            ),
                        ),
                        extraOverlay = Brush.radialGradient(
                            listOf(
                                KoriPalette.BadgeAmber.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = stringResource(R.string.admin_store_title),
                        tint = KoriPalette.BadgeAmber,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            if (backOnRight) {
                logoBadge()
            } else {
                backButton()
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .onGloballyPositioned { kpiOriginInWindow = it.positionInWindow() }
                    .clip(CircleShape)
                    .testTag("admin_kpi_pill"),
                contentAlignment = Alignment.Center,
            ) {
                FrostedBackdropOverlay(
                    backdropLayer = backdropLayer,
                    rootOriginInWindow = { rootOriginInWindow },
                    targetOriginInWindow = { kpiOriginInWindow },
                    tintColor = glassTint,
                    borderBrush = glassBorderBrush,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    stats.forEachIndexed { index, stat ->
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(20.dp)
                                    .background(Color.White.copy(alpha = 0.12f)),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = stat.value,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 14.sp,
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = stat.accent,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = stat.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.sp,
                                ),
                                color = KoriPalette.TextSecondary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (backOnRight) {
                backButton()
            } else {
                logoBadge()
            }
        }
    }
}

@Composable
internal fun AdminBottomFloatingNavPill(
    availableTabs: List<AdminConsoleTab>,
    selectedTab: AdminConsoleTab,
    openReportsCount: Int,
    unackedAlertsCount: Int,
    backdropLayer: GraphicsLayer?,
    rootOriginInWindow: Offset,
    glassTint: Color,
    glassBorderBrush: Brush,
    onSelectTab: (AdminConsoleTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    var bottomPillOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .onGloballyPositioned { bottomPillOriginInWindow = it.positionInWindow() }
                .clip(CircleShape)
                .testTag("admin_bottom_nav_pill"),
            contentAlignment = Alignment.Center,
        ) {
            FrostedBackdropOverlay(
                backdropLayer = backdropLayer,
                rootOriginInWindow = { rootOriginInWindow },
                targetOriginInWindow = { bottomPillOriginInWindow },
                tintColor = glassTint,
                borderBrush = glassBorderBrush,
                shape = CircleShape,
            )

            val useEqualWeights = availableTabs.size <= 4
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (useEqualWeights) Modifier else Modifier.horizontalScroll(rememberScrollState()),
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                availableTabs.forEach { tab ->
                    val active = selectedTab == tab
                    val tabBg by animateColorAsState(
                        targetValue = if (active) KoriPalette.BadgeAmber.copy(alpha = 0.94f) else Color.Transparent,
                        animationSpec = tween(durationMillis = 190),
                        label = "admin_tab_bg",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (active) {
                            presetTheme.onPrimaryAccent
                        } else {
                            KoriPalette.TextPrimary.copy(alpha = 0.78f)
                        },
                        animationSpec = tween(durationMillis = 190),
                        label = "admin_tab_fg",
                    )
                    val badgeCount = when (tab) {
                        AdminConsoleTab.REPORTS -> openReportsCount
                        AdminConsoleTab.AUDIT -> unackedAlertsCount
                        else -> 0
                    }

                    Box(
                        modifier = Modifier
                            .then(
                                if (useEqualWeights) Modifier.weight(1f) else Modifier.widthIn(min = 70.dp),
                            )
                            .heightIn(min = 50.dp)
                            .clip(CircleShape)
                            .background(tabBg)
                            .then(
                                if (active) {
                                    Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("admin_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Box {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(17.dp),
                                )
                                if (badgeCount > 0 && !active) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(KoriPalette.ErrorRed),
                                    )
                                }
                            }
                            Text(
                                text = if (badgeCount > 0) "${tab.label} ($badgeCount)" else tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
