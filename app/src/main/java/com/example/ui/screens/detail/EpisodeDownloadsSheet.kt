package com.example.ui.screens.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AudioTrackType
import com.example.domain.model.VideoSource
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import java.net.URI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeDownloadsSheet(
    state: EpisodeDownloadsState,
    onSelectAudio: (AudioTrackType) -> Unit,
    onRetry: () -> Unit,
    onOpenDownload: (VideoSource) -> Unit,
    onDismiss: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = design.colors.surfaceContainerHigh,
        contentColor = KoriPalette.TextPrimary,
        shape = design.shapes.sheet,
        dragHandle = { com.example.ui.theme.StyledSheetDragHandle() },
        modifier = Modifier.testTag("episode_downloads_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(preset.activePillBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = preset.primaryAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Descargas",
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Episodio ${state.episodeNumber}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                            ),
                            color = preset.primaryAccent,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("downloads_sheet_close"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar descargas",
                        tint = KoriPalette.TextSecondary,
                    )
                }
            }

            com.example.ui.theme.StyledDivider()

            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = preset.primaryAccent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "Buscando enlaces de descarga…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                }

                state.errorMessage != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextSecondary,
                        )
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("downloads_sheet_retry"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = preset.primaryAccent,
                                contentColor = preset.onPrimaryAccent,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Reintentar", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                else -> {
                    val sources = state.sources
                    val subCount = sources?.downloadsFor(AudioTrackType.SUB)?.size ?: 0
                    val dubCount = sources?.downloadsFor(AudioTrackType.DUB)?.size ?: 0

                    if (subCount > 0 || dubCount > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            listOf(AudioTrackType.SUB to subCount, AudioTrackType.DUB to dubCount)
                                .forEach { (audio, count) ->
                                    val selected = state.selectedAudio == audio
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) preset.primaryAccent else preset.glassSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) preset.primaryAccent else preset.glassBorder,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable(enabled = count > 0) { onSelectAudio(audio) }
                                            .testTag("downloads_audio_${audio.name.lowercase()}"),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Text(
                                                text = "${audio.label} ($count)",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = when {
                                                    count == 0 -> KoriPalette.TextMuted
                                                    selected -> preset.onPrimaryAccent
                                                    else -> KoriPalette.TextPrimary
                                                },
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                        }
                    }

                    val downloads = sources?.downloadsFor(state.selectedAudio).orEmpty()
                    if (downloads.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = KoriPalette.TextMuted,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = "Sin enlaces de descarga disponibles",
                                style = MaterialTheme.typography.bodyMedium,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            downloads.forEach { dl ->
                                DownloadServerRow(
                                    source = dl,
                                    onClick = { onOpenDownload(dl) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadServerRow(
    source: VideoSource,
    onClick: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val hostLabel = remember(source.url) {
        runCatching { URI(source.url).host?.removePrefix("www.") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: source.url
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = preset.glassSurfaceElevated,
        border = BorderStroke(1.dp, preset.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("download_server_${source.server}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(preset.activePillBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = preset.primaryAccent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = source.server,
                        style = MaterialTheme.typography.titleSmall,
                        color = KoriPalette.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = hostLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                        ),
                        color = KoriPalette.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Abrir descarga en ${source.server}",
                tint = KoriPalette.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
