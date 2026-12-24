package com.example.modo_dex.platform

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.modo_dex.core.DexProfile

/**
 * Dynamic layout metrics computed strictly from the **actual content pane** size
 * (after subtracting overscan margins and side rail width) so free-form DeX resizing,
 * foldables, rotated phones, and TVs maintain balanced proportions with zero stretching
 * or clipping.
 */
data class DexWindowMetrics(
    val availableWidthDp: Int,
    val availableHeightDp: Int,
    val aspectRatio: Float,
    val gridColumns: Int,
    val posterCardWidth: Dp,
    val cardSpacing: Dp,
    val sectionSpacing: Dp,
    val heroHeight: Dp,
    val showHeroSynopsis: Boolean,
    val showHeroPoster: Boolean,
    val contentMaxWidth: Dp,
    val sidePanelWidthFraction: Float,
    val filterDrawerWidth: Dp,
    val useStackedLayout: Boolean,
    val isCompactHeight: Boolean,
) {
    companion object {
        fun compute(
            availableWidthDp: Int,
            availableHeightDp: Int,
            profile: DexProfile,
        ): DexWindowMetrics {
            val safeW = availableWidthDp.coerceAtLeast(240)
            val safeH = availableHeightDp.coerceAtLeast(200)
            val aspectRatio = safeW.toFloat() / safeH.toFloat()
            val isCompactHeight = safeH < 460
            val useStackedLayout = safeW < 620

            val targetCardWidthDp = when (profile) {
                DexProfile.TV_10FT -> when {
                    safeW >= 1100 -> 178
                    safeW >= 820 -> 166
                    else -> 148
                }

                DexProfile.DEX_DESKTOP -> when {
                    safeW >= 1200 -> 168
                    safeW >= 860 -> 154
                    safeW >= 620 -> 140
                    else -> 126
                }

                DexProfile.LANDSCAPE_COMPACT -> when {
                    safeH <= 360 -> 114
                    safeW >= 720 -> 130
                    else -> 120
                }
            }

            val cardSpacingDp = when (profile) {
                DexProfile.TV_10FT -> if (safeW >= 960) 16 else 14
                DexProfile.DEX_DESKTOP -> if (safeW >= 860) 14 else 12
                DexProfile.LANDSCAPE_COMPACT -> 10
            }

            val computedCols = ((safeW + cardSpacingDp) / (targetCardWidthDp + cardSpacingDp))
                .coerceIn(
                    minimumValue = when {
                        safeW < 420 -> 2
                        else -> 3
                    },
                    maximumValue = when (profile) {
                        DexProfile.TV_10FT -> 6
                        DexProfile.DEX_DESKTOP -> 7
                        DexProfile.LANDSCAPE_COMPACT -> 5
                    },
                )

            val heroHeightDp = when (profile) {
                DexProfile.TV_10FT -> (safeH * 0.54f).coerceIn(230f, 360f)
                DexProfile.DEX_DESKTOP -> (safeH * 0.48f).coerceIn(220f, 370f)
                DexProfile.LANDSCAPE_COMPACT -> (safeH * 0.58f).coerceIn(176f, 240f)
            }

            val sectionSpacingDp = when (profile) {
                DexProfile.TV_10FT -> if (isCompactHeight) 18 else 26
                DexProfile.DEX_DESKTOP -> if (isCompactHeight) 16 else 22
                DexProfile.LANDSCAPE_COMPACT -> 14
            }

            val panelFraction = when {
                safeW >= 1200 -> 0.31f
                profile == DexProfile.TV_10FT -> 0.37f
                profile == DexProfile.DEX_DESKTOP -> 0.35f
                else -> 0.45f
            }

            val filterDrawerWidthDp = (safeW * 0.44f).coerceIn(268f, 430f)

            return DexWindowMetrics(
                availableWidthDp = safeW,
                availableHeightDp = safeH,
                aspectRatio = aspectRatio,
                gridColumns = computedCols,
                posterCardWidth = targetCardWidthDp.dp,
                cardSpacing = cardSpacingDp.dp,
                sectionSpacing = sectionSpacingDp.dp,
                heroHeight = heroHeightDp.dp,
                showHeroSynopsis = safeH >= 360 && safeW >= 540,
                showHeroPoster = safeW >= 460,
                contentMaxWidth = 1480.dp,
                sidePanelWidthFraction = panelFraction,
                filterDrawerWidth = filterDrawerWidthDp.dp,
                useStackedLayout = useStackedLayout,
                isCompactHeight = isCompactHeight,
            )
        }
    }
}
