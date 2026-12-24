package com.example.modo_dex.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.modo_dex.focus.dexFocusable
import com.example.modo_dex.performance.DexMediaBudget
import com.example.modo_dex.performance.LocalDexBudget
import com.example.modo_dex.performance.dexGlassSurfaceColor
import com.example.ui.theme.LocalAppDesign

/**
 * Translucent pill/button preserving Grafeno ST identity with wrap-content width
 * (never stretches across a 16:9 TV screen) and crisp D-pad + mouse hover states.
 */
@Composable
fun DexActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
    enableHover: Boolean = true,
    testTag: String? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
) {
    val tokens = LocalAppDesign.current
    val shape = tokens.shapes.pill
    val containerColor = when {
        !enabled -> tokens.colors.surfaceContainerLow.copy(alpha = 0.5f)
        primary -> tokens.colors.primaryAccent
        else -> dexGlassSurfaceColor(tokens, elevated = true)
    }
    val contentColor = when {
        !enabled -> tokens.colors.textMuted
        primary -> tokens.colors.onPrimaryAccent
        else -> tokens.colors.textPrimary
    }
    val unfocusedBorder = if (primary) Color.Transparent else tokens.colors.border

    Surface(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .dexFocusable(
                shape = shape,
                onClick = onClick,
                enabled = enabled,
                enableHover = enableHover,
                focusedScale = 1.04f,
                accentColor = if (primary) tokens.colors.textPrimary else tokens.colors.primaryAccent,
                unfocusedBorderColor = unfocusedBorder,
                onFocusChange = onFocusChange,
            ),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Compact filter/category pill designed for D-pad rows without stretching edge-to-edge.
 */
@Composable
fun DexFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enableHover: Boolean = true,
    icon: ImageVector? = null,
    testTag: String? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
) {
    val tokens = LocalAppDesign.current
    val shape = tokens.shapes.pill
    val bgColor = if (selected) {
        tokens.colors.primaryAccent.copy(alpha = 0.22f)
    } else {
        dexGlassSurfaceColor(tokens, elevated = false)
    }
    val borderColor = if (selected) {
        tokens.colors.primaryAccent.copy(alpha = 0.72f)
    } else {
        tokens.colors.border
    }
    val contentColor = if (selected) tokens.colors.primaryAccent else tokens.colors.textSecondary

    Surface(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .dexFocusable(
                shape = shape,
                onClick = onClick,
                enableHover = enableHover,
                focusedScale = 1.035f,
                unfocusedBorderColor = borderColor,
                onFocusChange = onFocusChange,
            ),
        shape = shape,
        color = bgColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Memory-bounded poster card for Home carousels, Search grids, and Collection.
 * Displays an explicit D-pad focus border, play indicator badge on focus, and crisp 2:3 ratio.
 */
@Composable
fun DexPosterCard(
    title: String,
    posterUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    score: Double? = null,
    progressFraction: Float? = null,
    showPlayOnFocus: Boolean = false,
    enableHover: Boolean = true,
    testTag: String? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
) {
    val tokens = LocalAppDesign.current
    val budget = LocalDexBudget.current
    val context = LocalContext.current
    val cardShape = tokens.shapes.cardCompact
    var isFocused by remember { mutableStateOf(false) }

    val imageRequest = remember(posterUrl, budget.coilAllowRgb565, budget.coilCrossfadeMs) {
        DexMediaBudget.buildImageRequest(
            context = context,
            url = posterUrl,
            targetWidthPx = 320,
            targetHeightPx = 480,
            budget = budget,
        )
    }

    Column(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .dexFocusable(
                shape = cardShape,
                onClick = onClick,
                enableHover = enableHover,
                focusedScale = 1.035f,
                unfocusedBorderColor = tokens.colors.border.copy(alpha = 0.6f),
                onFocusChange = { focused ->
                    isFocused = focused
                    onFocusChange?.invoke(focused)
                },
            )
            .background(dexGlassSurfaceColor(tokens, elevated = false)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(tokens.colors.surfaceContainerLow),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                        ),
                    ),
            )

            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = tokens.colors.mediaOverlaySurface,
                    border = BorderStroke(1.dp, tokens.colors.mediaOverlayBorder),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            if (score != null && score > 0.0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = tokens.colors.mediaOverlaySurface,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = tokens.colors.badgeAmber,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = String.format("%.1f", score),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (isFocused) {
                if (showPlayOnFocus) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = tokens.colors.primaryAccent,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Reanudar $title",
                                tint = tokens.colors.onPrimaryAccent,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = tokens.colors.mediaOverlaySurface.copy(alpha = 0.92f),
                        border = BorderStroke(1.2.dp, tokens.colors.primaryAccent),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Ver ficha de $title",
                                tint = tokens.colors.primaryAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Ver ficha",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.colors.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            if (progressFraction != null && progressFraction > 0.02f) {
                LinearProgressIndicator(
                    progress = { progressFraction.coerceIn(0f, 1f) },
                    color = tokens.colors.primaryAccent,
                    trackColor = Color.White.copy(alpha = 0.24f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 18.sp,
                ),
                color = if (isFocused) tokens.colors.primaryAccent else tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Translucent glass container surface obeying Modo DEX performance budgets
 * (replaces GPU blur with calibrated translucent fill on TVs).
 */
@Composable
fun DexGlassPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    elevated: Boolean = false,
    content: @Composable () -> Unit,
) {
    val tokens = LocalAppDesign.current
    Surface(
        modifier = modifier,
        shape = tokens.shapes.panel,
        color = dexGlassSurfaceColor(tokens, elevated = elevated),
        border = BorderStroke(1.dp, tokens.colors.border),
    ) {
        Box(modifier = Modifier.padding(contentPadding)) {
            content()
        }
    }
}

/**
 * Compact header title + optional metadata pill row for Modo DEX sections.
 */
@Composable
fun DexSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val tokens = LocalAppDesign.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 1480.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                ),
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}
