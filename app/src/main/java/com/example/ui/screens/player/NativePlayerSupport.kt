package com.example.ui.screens.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import java.util.Locale

@Composable
fun NativeCueSubtitleOverlay(
    cues: List<String>,
    bottomPadding: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    if (cues.isEmpty()) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = bottomPadding),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            cues.forEach { line ->
                if (line.isNotBlank()) {
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(vertical = 2.dp)
                            .background(Color(0xB3000000), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
fun extractNativeTrackSelections(
    tracks: Tracks,
    parameters: TrackSelectionParameters? = null,
): NativeTrackSelections {
    val audioOptions = mutableListOf<NativeTrackOption>()
    val textOptions = mutableListOf<NativeTrackOption>()
    val videoOptions = mutableListOf<NativeTrackOption>()
    var anyTextSelected = false
    var activeVideoHeight = 0

    // Determine whether a real manual video override is active (ABR selects 1 track automatically).
    val hasManualVideoOverride = parameters?.overrides?.values?.any {
        it.mediaTrackGroup.type == C.TRACK_TYPE_VIDEO
    } == true

    tracks.groups.forEachIndexed { groupIndex, group ->
        when (group.type) {
            C.TRACK_TYPE_AUDIO -> {
                for (trackIndex in 0 until group.length) {
                    if (!group.isTrackSupported(trackIndex)) continue
                    val fmt = group.getTrackFormat(trackIndex)
                    val label = buildString {
                        val lang = fmt.language?.takeIf { it.isNotBlank() && it != "und" }
                        append(
                            lang?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()) }
                                ?.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
                                ?: fmt.label?.takeIf { it.isNotBlank() }
                                ?: "Pista ${audioOptions.size + 1}",
                        )
                        if (fmt.channelCount > 0) append(" · ${fmt.channelCount}ch")
                    }
                    audioOptions.add(
                        NativeTrackOption(
                            id = "a_${groupIndex}_$trackIndex",
                            label = label,
                            selected = group.isTrackSelected(trackIndex),
                            groupIndex = groupIndex,
                            trackIndex = trackIndex,
                        ),
                    )
                }
            }

            C.TRACK_TYPE_TEXT -> {
                for (trackIndex in 0 until group.length) {
                    if (!group.isTrackSupported(trackIndex)) continue
                    val fmt = group.getTrackFormat(trackIndex)
                    val selected = group.isTrackSelected(trackIndex)
                    if (selected) anyTextSelected = true
                    val lang = fmt.language?.takeIf { it.isNotBlank() && it != "und" }
                    val label = lang?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()) }
                        ?.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
                        ?: fmt.label?.takeIf { it.isNotBlank() }
                        ?: "Subtítulo ${textOptions.size + 1}"
                    textOptions.add(
                        NativeTrackOption(
                            id = "t_${groupIndex}_$trackIndex",
                            label = label,
                            selected = selected,
                            groupIndex = groupIndex,
                            trackIndex = trackIndex,
                        ),
                    )
                }
            }

            C.TRACK_TYPE_VIDEO -> {
                for (trackIndex in 0 until group.length) {
                    if (!group.isTrackSupported(trackIndex)) continue
                    val fmt = group.getTrackFormat(trackIndex)
                    if (fmt.height <= 0) continue
                    val isSelected = group.isTrackSelected(trackIndex)
                    if (isSelected) {
                        activeVideoHeight = fmt.height
                    }
                    val label = if (fmt.bitrate > 0) {
                        "${fmt.height}p · ${fmt.bitrate / 1000} kbps"
                    } else {
                        "${fmt.height}p"
                    }
                    videoOptions.add(
                        NativeTrackOption(
                            id = "v_${groupIndex}_$trackIndex",
                            label = label,
                            selected = if (parameters != null) {
                                hasManualVideoOverride && isSelected
                            } else {
                                isSelected
                            },
                            groupIndex = groupIndex,
                            trackIndex = trackIndex,
                        ),
                    )
                }
            }
        }
    }

    if (textOptions.isNotEmpty()) {
        textOptions.add(
            0,
            NativeTrackOption(
                id = "t_off",
                label = "Desactivados",
                selected = !anyTextSelected,
                groupIndex = -1,
                trackIndex = -1,
                isDisableOption = true,
            ),
        )
    }

    val activeQualityLabel = when {
        hasManualVideoOverride && activeVideoHeight > 0 -> "${activeVideoHeight}p"
        activeVideoHeight > 0 -> "Auto · ${activeVideoHeight}p"
        else -> null
    }

    if (videoOptions.isNotEmpty()) {
        val isAutoSelected = if (parameters != null) {
            !hasManualVideoOverride
        } else {
            videoOptions.count { it.selected } != 1
        }
        val autoLabel = if (isAutoSelected && activeVideoHeight > 0) {
            "Automática (${activeVideoHeight}p)"
        } else {
            "Automática"
        }
        videoOptions.add(
            0,
            NativeTrackOption(
                id = "v_auto",
                label = autoLabel,
                selected = isAutoSelected,
                groupIndex = -1,
                trackIndex = -1,
                isDisableOption = true,
            ),
        )
    }

    return NativeTrackSelections(
        audioTracks = audioOptions,
        textTracks = textOptions,
        videoQualities = videoOptions,
        activeVideoQualityLabel = activeQualityLabel,
    )
}

@OptIn(UnstableApi::class)
fun applyNativeTrackOption(
    player: Player,
    trackType: @C.TrackType Int,
    option: NativeTrackOption,
) {
    val builder = player.trackSelectionParameters.buildUpon()
    if (option.isDisableOption) {
        if (trackType == C.TRACK_TYPE_TEXT) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            builder.clearOverridesOfType(trackType)
        }
    } else {
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        builder.setTrackTypeDisabled(trackType, false)
        builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
    }
    player.trackSelectionParameters = builder.build()
}
