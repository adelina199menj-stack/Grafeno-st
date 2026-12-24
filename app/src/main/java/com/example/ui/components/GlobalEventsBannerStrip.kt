package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.network.UrlSecurity
import com.example.domain.model.EventCtaType
import com.example.domain.model.EventDisplayLocation
import com.example.domain.model.EventType
import com.example.domain.model.GlobalEventAnnouncement
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

@Composable
fun GlobalEventsBannerStrip(
    events: List<GlobalEventAnnouncement>,
    modifier: Modifier = Modifier,
    maxItems: Int = 2,
    isSignedIn: Boolean = true,
    location: EventDisplayLocation? = null,
    installedVersionName: String = BuildConfig.VERSION_NAME,
    installedVersionCode: Int = BuildConfig.VERSION_CODE,
    ignoreScheduleFilter: Boolean = false,
    onEventCtaClick: ((GlobalEventAnnouncement) -> Unit)? = null,
    onExternalLinkRejected: (() -> Unit)? = null,
) {
    val visibleEvents = remember(
        events,
        isSignedIn,
        location,
        installedVersionName,
        installedVersionCode,
        ignoreScheduleFilter,
        maxItems,
    ) {
        val filtered = if (ignoreScheduleFilter) {
            events
        } else {
            events.filter {
                it.isVisibleToUser(
                    isSignedIn = isSignedIn,
                    location = location,
                    installedVersionName = installedVersionName,
                    installedVersionCode = installedVersionCode,
                )
            }
        }
        filtered
            .sortedWith(
                compareByDescending<GlobalEventAnnouncement> { it.eventType == EventType.UPDATE }
                    .thenByDescending { it.priority }
                    .thenByDescending { it.pinned }
                    .thenByDescending { it.updatedAtMs },
            )
            .take(maxItems)
    }
    if (visibleEvents.isEmpty()) return

    val context = LocalContext.current
    val presetTheme = LocalArcticTheme.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        visibleEvents.forEach { evt ->
            val accent = parseHexColorOrFallback(evt.accentColorHex, presetTheme.primaryAccent)
            val isUpdate = evt.eventType == EventType.UPDATE
            val safeGithubUrl = remember(evt.githubUrl) {
                UrlSecurity.validatePublicHttpsUrl(evt.githubUrl)
            }
            val safeSecondaryUrl = remember(evt.secondaryCtaUrl) {
                UrlSecurity.validatePublicHttpsUrl(evt.secondaryCtaUrl)
            }
            val showUpdateButtons = isUpdate && (safeGithubUrl != null || safeSecondaryUrl != null || (ignoreScheduleFilter && (evt.githubUrl.isNotBlank() || evt.secondaryCtaUrl.isNotBlank())))
            val showSingleCta = !showUpdateButtons && evt.ctaType != EventCtaType.NONE && onEventCtaClick != null

            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_event_banner_${evt.eventId}"),
                shape = RoundedCornerShape(18.dp),
                containerColor = presetTheme.glassSurfaceElevated.copy(alpha = 0.94f),
                borderColor = accent.copy(alpha = if (isUpdate) 0.7f else 0.55f),
                contentPadding = PaddingValues(13.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.Campaign,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                            ) {
                                Text(
                                    text = if (isUpdate) evt.badgeLabel.ifBlank { "Actualización" } else evt.badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            if (isUpdate && evt.targetVersionName.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = KoriPalette.BadgeEmerald.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, KoriPalette.BadgeEmerald.copy(alpha = 0.4f)),
                                ) {
                                    Text(
                                        text = "v${evt.targetVersionName.removePrefix("v").removePrefix("V")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = KoriPalette.BadgeEmerald,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        if (!isUpdate && evt.bonusPointsHint > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = KoriPalette.BadgeAmber.copy(alpha = 0.16f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stars,
                                        contentDescription = null,
                                        tint = KoriPalette.BadgeAmber,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = "+${evt.bonusPointsHint} pts",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = KoriPalette.BadgeAmber,
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = evt.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = KoriPalette.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = evt.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = KoriPalette.TextSecondary,
                        maxLines = if (isUpdate) 4 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (showUpdateButtons) {
                        val hasGithub = safeGithubUrl != null || (ignoreScheduleFilter && evt.githubUrl.isNotBlank())
                        val hasSecondary = safeSecondaryUrl != null || (ignoreScheduleFilter && evt.secondaryCtaUrl.isNotBlank())
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (hasGithub) {
                                Button(
                                    onClick = {
                                        if (!ignoreScheduleFilter) {
                                            val opened = UrlSecurity.openExternalHttpsUrl(context, safeGithubUrl)
                                            if (!opened) onExternalLinkRejected?.invoke()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("global_event_github_${evt.eventId}"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = KoriPalette.TextPrimary,
                                        contentColor = presetTheme.glassSurfaceElevated,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_github_mark),
                                        contentDescription = "GitHub",
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "GITHUB",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                            }
                            if (hasSecondary) {
                                OutlinedButton(
                                    onClick = {
                                        if (!ignoreScheduleFilter) {
                                            val opened = UrlSecurity.openExternalHttpsUrl(context, safeSecondaryUrl)
                                            if (!opened) onExternalLinkRejected?.invoke()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("global_event_secondary_${evt.eventId}"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = accent.copy(alpha = 0.14f),
                                        contentColor = accent,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Text(
                                        text = evt.secondaryCtaLabel.ifBlank { "Descargar" },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                            }
                        }
                    } else if (showSingleCta) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = accent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onEventCtaClick?.invoke(evt) }
                                    .testTag("global_event_cta_${evt.eventId}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = evt.ctaType.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = evt.ctaType.label,
                                        tint = accent,
                                        modifier = Modifier.size(14.dp),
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
