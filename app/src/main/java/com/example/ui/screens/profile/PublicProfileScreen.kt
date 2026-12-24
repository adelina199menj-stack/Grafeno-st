package com.example.ui.screens.profile

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.sqrt
import com.example.R
import com.example.data.remote.firebase.CommunityLoadState
import com.example.domain.model.GenreAffinityCalculator
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.WatchStatus
import com.example.ui.components.ProfileBannerAudioPlayer
import com.example.ui.components.ProfileGenreTasteSection
import com.example.ui.components.ProfileHeroShowcaseCard
import com.example.ui.components.ProfilePinnedShowcaseSection
import com.example.ui.components.ProfileRecentActivityCard
import com.example.ui.components.ProfileStatsSection
import com.example.ui.components.PublicLibraryBrowserSheet
import com.example.ui.components.PublicLibraryCarouselRow
import com.example.ui.components.PublicLibraryViewAllButton
import com.example.ui.components.toPublicLibraryEntry
import com.example.domain.model.economy.RankCalculator
import com.example.ui.components.economy.ThreeDimensionEconomyCard
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalArcticTheme

@Composable
fun PublicProfileScreen(
    userId: String,
    viewModel: ProfileViewModel,
    onBack: () -> Unit,
    onOpenAnime: (String) -> Unit,
    isOwnProfile: Boolean = false,
    onReportProfile: ((PublicUserProfile) -> Unit)? = null,
    onSendGiftClick: ((PublicUserProfile) -> Unit)? = null,
) {
    val presetTheme = LocalArcticTheme.current
    val design = LocalAppDesign.current
    val profileFlow = remember(userId) { viewModel.observePublicUser(userId) }
    val libraryFlow = remember(userId) { viewModel.observePublicLibrary(userId) }
    val economyFlow = remember(userId) { viewModel.observeUserEconomyStats(userId) }
    val profileState by profileFlow.collectAsStateWithLifecycle(initialValue = CommunityLoadState.Loading)
    val libraryState by libraryFlow.collectAsStateWithLifecycle(initialValue = CommunityLoadState.Loading)
    val economyStats by economyFlow.collectAsStateWithLifecycle(initialValue = null)
    var selectedStatus by remember { mutableStateOf<WatchStatus?>(null) }
    var showLibrarySheet by remember { mutableStateOf(false) }
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(modifier = Modifier.fillMaxSize()) {
        when (val st = profileState) {
            is CommunityLoadState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = presetTheme.primaryAccent)
                }
            }

            is CommunityLoadState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassCard(contentPadding = PaddingValues(20.dp)) {
                        Text(
                            text = st.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.ErrorRed,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            is CommunityLoadState.Success -> {
                val user = st.data
                if (user == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassCard(contentPadding = PaddingValues(20.dp)) {
                            Text(
                                text = "Este perfil público aún no está disponible.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = KoriPalette.TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    var isBannerAudioMuted by remember(userId) { mutableStateOf(false) }
                    ProfileBannerAudioPlayer(
                        audioConfig = user.bannerAudio,
                        enabled = true,
                        muted = isBannerAudioMuted,
                    )

                    val rawItems = (libraryState as? CommunityLoadState.Success)?.data.orEmpty()
                    val allEntries = remember(rawItems) {
                        rawItems.map { it.toPublicLibraryEntry() }
                    }
                    val filteredEntries = remember(allEntries, selectedStatus) {
                        if (selectedStatus == null) allEntries
                        else allEntries.filter { it.watchStatus == selectedStatus }
                    }
                    val sanitizedGenreStats = remember(user.genreStats) {
                        GenreAffinityCalculator.sanitizeGenreStats(user.genreStats)
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("public_profile_grid"),
                        contentPadding = PaddingValues(top = 0.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // 1. Edge-to-Edge Hero Showcase
                        item(key = "public_hero") {
                            ProfileHeroShowcaseCard(
                                profile = user,
                                isOwnProfile = false,
                                isAudioMuted = isBannerAudioMuted,
                                onToggleAudioMute = { isBannerAudioMuted = !isBannerAudioMuted },
                                topInsetPadding = statusBarTopPadding + 64.dp,
                            )
                        }

                        // 2. Stats Row
                        item(key = "public_stats") {
                            ProfileStatsSection(
                                profile = user,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }

                        // 2b. Economy Prestige, Club & Gift Action
                        if (economyStats != null || (!isOwnProfile && onSendGiftClick != null && !viewModel.isGuest)) {
                            item(key = "public_economy_prestige") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    economyStats?.let { stats ->
                                        val rankProg = remember(stats) {
                                            RankCalculator.computeProgress(
                                                lifetimePoints = stats.lifetimeEarned,
                                                collectiblesCount = stats.collectiblesCount,
                                                badgesCount = stats.receivedGiftsCount,
                                                seasonPoints = stats.seasonPoints,
                                                giftedPointsTotal = stats.giftedPointsTotal,
                                            )
                                        }
                                        ThreeDimensionEconomyCard(
                                            availablePoints = stats.availableBalance,
                                            rankProgress = rankProg,
                                            showBalance = stats.showBalancePublicly,
                                        )
                                        if (stats.equippedTitle.isNotBlank() || stats.activeClubName.isNotBlank() || stats.giftedPointsTotal > 0) {
                                            GlassCard(contentPadding = PaddingValues(12.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    if (stats.activeClubName.isNotBlank()) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Groups,
                                                                contentDescription = "Club activo",
                                                                tint = design.colors.primaryAccent,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                            Text(
                                                                text = stats.activeClubName,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                color = design.colors.textPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                    if (stats.equippedTitle.isNotBlank()) {
                                                        Text(
                                                            text = "«${stats.equippedTitle}»",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = design.colors.textSecondary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (!isOwnProfile && onSendGiftClick != null && !viewModel.isGuest) {
                                        Button(
                                            onClick = { onSendGiftClick(user) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("public_profile_send_gift_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CardGiftcard,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = "  Enviar regalo",
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Pinned Top Favorites
                        item(key = "public_pinned") {
                            ProfilePinnedShowcaseSection(
                                pinnedFavorites = user.pinnedFavorites,
                                isOwnProfile = false,
                                onOpenAnime = onOpenAnime,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }

                        // 4. Status & Recent Activity
                        item(key = "public_activity") {
                            ProfileRecentActivityCard(
                                profile = user,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }

                        // 5. Genre Taste Chart (real genres only; hides legacy format-only data)
                        if (sanitizedGenreStats.isNotEmpty()) {
                            item(key = "public_genre_chart") {
                                ProfileGenreTasteSection(
                                    genreStats = sanitizedGenreStats,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }

                        // 6. Public Library Section Header + Filter Chips
                        item(key = "public_library_header") {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.public_library_section),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = KoriPalette.TextPrimary,
                                    )
                                    if (user.showPublicLibrary && allEntries.isNotEmpty()) {
                                        PublicLibraryViewAllButton(
                                            totalCount = allEntries.size,
                                            onClick = { showLibrarySheet = true },
                                        )
                                    }
                                }
                                if (user.showPublicLibrary) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        item {
                                            StatusFilterChip(
                                                label = "Todo (${rawItems.size})",
                                                selected = selectedStatus == null,
                                                onClick = { selectedStatus = null },
                                            )
                                        }
                                        items(user.visibleStatuses) { status ->
                                            val count = rawItems.count { it.watchStatus == status }
                                            StatusFilterChip(
                                                label = "${status.label} ($count)",
                                                selected = selectedStatus == status,
                                                onClick = { selectedStatus = status },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!user.showPublicLibrary) {
                            item(key = "public_library_private") {
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    contentPadding = PaddingValues(20.dp),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = KoriPalette.TextSecondary,
                                        )
                                        Text(
                                            text = "Este usuario mantiene su biblioteca en privado.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = KoriPalette.TextSecondary,
                                        )
                                    }
                                }
                            }
                        } else if (libraryState is CommunityLoadState.Loading && rawItems.isEmpty()) {
                            item(key = "public_library_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(color = presetTheme.primaryAccent)
                                }
                            }
                        } else if (filteredEntries.isEmpty()) {
                            item(key = "public_library_empty") {
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    contentPadding = PaddingValues(20.dp),
                                ) {
                                    Text(
                                        text = "No hay títulos públicos en esta categoría.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = KoriPalette.TextSecondary,
                                    )
                                }
                            }
                        } else {
                            item(key = "public_library_carousel") {
                                PublicLibraryCarouselRow(
                                    items = filteredEntries,
                                    onOpenAnime = onOpenAnime,
                                    onOpenAll = { showLibrarySheet = true },
                                    cardTestTagPrefix = "public_anime",
                                )
                            }
                        }
                    }

                    if (showLibrarySheet && user.showPublicLibrary) {
                        PublicLibraryBrowserSheet(
                            title = stringResource(R.string.public_library_section),
                            entries = allEntries,
                            visibleStatuses = user.visibleStatuses,
                            initialStatus = selectedStatus,
                            onOpenAnime = onOpenAnime,
                            onDismiss = { showLibrarySheet = false },
                        )
                    }
                }
            }
        }

        // Floating Subtle Translucent Back Button Only
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.28f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("public_profile_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                    tint = Color.White.copy(alpha = 0.92f),
                )
            }
        }

        // Open report dialog by shaking the device (no top-right button blocking the banner)
        val reportableProfile = (profileState as? CommunityLoadState.Success)?.data
        if (!isOwnProfile && reportableProfile != null && onReportProfile != null) {
            ShakeToReportEffect(
                onShake = { onReportProfile(reportableProfile) },
            )
        }
    }
}

@Composable
private fun ShakeToReportEffect(
    onShake: () -> Unit,
    shakeThresholdG: Float = 2.35f,
    cooldownMs: Long = 1800L,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val currentOnShake by rememberUpdatedState(onShake)

    DisposableEffect(context, lifecycleOwner) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accelerometer == null) {
            return@DisposableEffect onDispose {}
        }

        var lastShakeAtMs = 0L
        var isRegistered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ACCELEROMETER || event.values.size < 3) return
                val gx = event.values[0] / SensorManager.GRAVITY_EARTH
                val gy = event.values[1] / SensorManager.GRAVITY_EARTH
                val gz = event.values[2] / SensorManager.GRAVITY_EARTH
                val gForce = sqrt(gx * gx + gy * gy + gz * gz)
                if (gForce > shakeThresholdG) {
                    val now = System.currentTimeMillis()
                    if (now - lastShakeAtMs > cooldownMs) {
                        lastShakeAtMs = now
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnShake()
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            if (!isRegistered) {
                sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
                isRegistered = true
            }
        }

        fun unregister() {
            if (isRegistered) {
                sensorManager.unregisterListener(listener)
                isRegistered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }
}

@Composable
private fun StatusFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurface,
        border = BorderStroke(1.dp, presetTheme.glassBorder),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
            )
        }
    }
}
