package com.example.ui.screens.admin.economy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.economy.AuctionListing
import com.example.domain.model.economy.AuctionStatus
import com.example.domain.model.economy.CommunityClub
import com.example.domain.model.economy.CommunityPoll
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EconomySeason
import com.example.domain.model.economy.EconomySeasonStatus
import com.example.domain.model.economy.ExclusiveEvent
import com.example.domain.model.economy.ExclusiveEventType
import com.example.domain.model.economy.MissionDefinition
import com.example.domain.model.economy.MissionPeriod
import com.example.domain.model.economy.MissionTriggerType
import com.example.domain.model.economy.PollCategory
import com.example.domain.model.economy.PollOption
import com.example.ui.components.economy.formatEconomyPoints
import com.example.ui.screens.admin.adminInputColors
import com.example.ui.theme.GlassCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalAppDesign

@Composable
fun AdminEconomyContentSection(
    seasons: List<EconomySeason>,
    missions: List<MissionDefinition>,
    polls: List<CommunityPoll>,
    events: List<ExclusiveEvent>,
    clubs: List<CommunityClub>,
    auctions: List<AuctionListing>,
    activeSeasonId: String,
    busy: Boolean,
    onSaveSeason: (EconomySeason) -> Unit,
    onSaveMission: (MissionDefinition) -> Unit,
    onDeleteMission: (String) -> Unit,
    onSavePoll: (CommunityPoll) -> Unit,
    onDeletePoll: (String) -> Unit,
    onSaveEvent: (ExclusiveEvent) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onDeleteClub: (String) -> Unit,
    onSaveAuction: (AuctionListing) -> Unit,
    onSetAuctionStatus: (AuctionListing, AuctionStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Seasons
        var seasonName by remember { mutableStateOf("") }
        var seasonTarget by remember { mutableStateOf("5000") }
        GlassCard(shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Temporadas (${seasons.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = design.colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = seasonName,
                        onValueChange = { if (it.length <= 48) seasonName = it },
                        label = { Text("Nombre temporada") },
                        singleLine = true,
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = seasonTarget,
                        onValueChange = { if (it.all(Char::isDigit) && it.length <= 6) seasonTarget = it },
                        label = { Text("Meta pts") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(
                    onClick = {
                        if (seasonName.trim().length >= 3) {
                            onSaveSeason(
                                EconomySeason(
                                    name = seasonName.trim(),
                                    description = "Temporada comunitaria de Grafeno ST",
                                    targetPoints = (seasonTarget.toIntOrNull() ?: 5_000).coerceIn(100, 500_000),
                                    status = EconomySeasonStatus.ACTIVE,
                                    startsAtMs = System.currentTimeMillis(),
                                    endsAtMs = System.currentTimeMillis() + 90L * 86_400_000L,
                                ),
                            )
                            seasonName = ""
                        }
                    },
                    enabled = !busy && seasonName.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Crear temporada")
                }
                seasons.take(4).forEach { s ->
                    Text(
                        text = "• ${s.name} (${s.status.label}) · Meta ${formatEconomyPoints(s.targetPoints)} pts",
                        style = MaterialTheme.typography.labelSmall,
                        color = design.colors.textSecondary,
                    )
                }
            }
        }

        // 2. Missions (strictly excludes comment-spam triggers)
        var missionTitle by remember { mutableStateOf("") }
        var missionReward by remember { mutableStateOf("100") }
        var missionTarget by remember { mutableStateOf("3") }
        var missionPeriod by remember { mutableStateOf(MissionPeriod.WEEKLY) }
        var missionTrigger by remember { mutableStateOf(MissionTriggerType.EPISODES_WATCHED) }
        var missionMinRank by remember { mutableStateOf(EconomicRank.BRONCE) }
        GlassCard(shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Misiones y contratos (${missions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = design.colors.textPrimary)
                OutlinedTextField(
                    value = missionTitle,
                    onValueChange = { if (it.length <= 60) missionTitle = it },
                    label = { Text("Título de la misión") },
                    singleLine = true,
                    colors = adminInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MissionPeriod.entries) { p ->
                        FilterChip(selected = missionPeriod == p, onClick = { missionPeriod = p }, label = { Text(p.label) })
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MissionTriggerType.entries) { t ->
                        FilterChip(selected = missionTrigger == t, onClick = { missionTrigger = t }, label = { Text(t.label) })
                    }
                }
                Text("Rango mínimo", style = MaterialTheme.typography.labelSmall, color = design.colors.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EconomicRank.entries) { r ->
                        FilterChip(selected = missionMinRank == r, onClick = { missionMinRank = r }, label = { Text(r.displayName) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = missionTarget,
                        onValueChange = { if (it.all(Char::isDigit) && it.length <= 3) missionTarget = it },
                        label = { Text("Objetivo") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = missionReward,
                        onValueChange = { if (it.all(Char::isDigit) && it.length <= 4) missionReward = it },
                        label = { Text("Recompensa pts") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(
                    onClick = {
                        if (missionTitle.trim().length >= 3) {
                            onSaveMission(
                                MissionDefinition(
                                    title = missionTitle.trim(),
                                    description = missionTrigger.label,
                                    period = missionPeriod,
                                    triggerType = missionTrigger,
                                    targetCount = (missionTarget.toIntOrNull() ?: 1).coerceIn(1, 500),
                                    rewardPoints = (missionReward.toIntOrNull() ?: 50).coerceIn(0, 5_000),
                                    seasonPointsReward = (missionReward.toIntOrNull() ?: 50).coerceIn(0, 5_000),
                                    seasonId = activeSeasonId,
                                    minRankRequired = missionMinRank,
                                    isPreview = false,
                                ),
                            )
                            missionTitle = ""
                        }
                    },
                    enabled = !busy && missionTitle.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Publicar misión")
                }
                missions.take(6).forEach { m ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.title, style = MaterialTheme.typography.labelMedium, color = design.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${m.period.label} · +${m.rewardPoints} pts · ${m.minRankRequired.displayName}+", style = MaterialTheme.typography.labelSmall, color = design.colors.textSecondary)
                        }
                        IconButton(onClick = { onDeleteMission(m.missionId) }, enabled = !busy) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar misión", tint = design.colors.errorRed)
                        }
                    }
                }
            }
        }

        // 3. Community Polls
        var pollTitle by remember { mutableStateOf("") }
        var pollCost by remember { mutableStateOf("25") }
        var pollOptionA by remember { mutableStateOf("") }
        var pollOptionB by remember { mutableStateOf("") }
        GlassCard(shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Votaciones comunitarias (${polls.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = design.colors.textPrimary)
                OutlinedTextField(
                    value = pollTitle,
                    onValueChange = { if (it.length <= 80) pollTitle = it },
                    label = { Text("Pregunta de la votación") },
                    singleLine = true,
                    colors = adminInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pollOptionA,
                        onValueChange = { if (it.length <= 40) pollOptionA = it },
                        label = { Text("Opción A") },
                        singleLine = true,
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = pollOptionB,
                        onValueChange = { if (it.length <= 40) pollOptionB = it },
                        label = { Text("Opción B") },
                        singleLine = true,
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = pollCost,
                    onValueChange = { if (it.all(Char::isDigit) && it.length <= 4) pollCost = it },
                    label = { Text("Costo por voto (pts)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = adminInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        if (pollTitle.trim().length >= 4 && pollOptionA.isNotBlank() && pollOptionB.isNotBlank()) {
                            onSavePoll(
                                CommunityPoll(
                                    title = pollTitle.trim(),
                                    description = "Elige el rumbo de la próxima temporada.",
                                    category = PollCategory.EVENT,
                                    costPerVote = (pollCost.toIntOrNull() ?: 25).coerceIn(0, 2_000),
                                    maxVotesPerUser = 3,
                                    options = listOf(
                                        PollOption(optionId = "opt_a", label = pollOptionA.trim()),
                                        PollOption(optionId = "opt_b", label = pollOptionB.trim()),
                                    ),
                                    startsAtMs = System.currentTimeMillis(),
                                    endsAtMs = System.currentTimeMillis() + 14L * 86_400_000L,
                                ),
                            )
                            pollTitle = ""
                            pollOptionA = ""
                            pollOptionB = ""
                        }
                    },
                    enabled = !busy && pollTitle.trim().length >= 4 && pollOptionA.isNotBlank() && pollOptionB.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Crear votación")
                }
                polls.take(4).forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${p.title} (${p.totalVotes} votos)", style = MaterialTheme.typography.labelSmall, color = design.colors.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { onDeletePoll(p.pollId) }, enabled = !busy) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar votación", tint = design.colors.errorRed)
                        }
                    }
                }
            }
        }

        // 4. Exclusive Events
        var eventTitle by remember { mutableStateOf("") }
        var eventEntry by remember { mutableStateOf("100") }
        GlassCard(shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Eventos exclusivos (${events.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = design.colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = eventTitle,
                        onValueChange = { if (it.length <= 60) eventTitle = it },
                        label = { Text("Título evento") },
                        singleLine = true,
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = eventEntry,
                        onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) eventEntry = it },
                        label = { Text("Entrada pts") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(
                    onClick = {
                        if (eventTitle.trim().length >= 3) {
                            onSaveEvent(
                                ExclusiveEvent(
                                    title = eventTitle.trim(),
                                    description = "Desafío comunitario por tiempo limitado.",
                                    type = ExclusiveEventType.COMMUNITY_CHALLENGE,
                                    entryCostPoints = (eventEntry.toIntOrNull() ?: 100).coerceIn(0, 20_000),
                                    rewardBadgeLabel = "Participante",
                                    startsAtMs = System.currentTimeMillis(),
                                    endsAtMs = System.currentTimeMillis() + 21L * 86_400_000L,
                                ),
                            )
                            eventTitle = ""
                        }
                    },
                    enabled = !busy && eventTitle.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Publicar evento")
                }
                events.take(4).forEach { e ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${e.title} · ${e.entryCostPoints} pts", style = MaterialTheme.typography.labelSmall, color = design.colors.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { onDeleteEvent(e.eventId) }, enabled = !busy) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar evento", tint = design.colors.errorRed)
                        }
                    }
                }
            }
        }

        // 5. Auctions lifecycle
        var aucTitle by remember { mutableStateOf("") }
        var aucStart by remember { mutableStateOf("500") }
        var aucMinRank by remember { mutableStateOf(EconomicRank.BRONCE) }
        GlassCard(shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Gavel, contentDescription = "Subastas", tint = design.colors.primaryAccent, modifier = Modifier.size(18.dp))
                    Text("Subastas (${auctions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = design.colors.textPrimary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = aucTitle,
                        onValueChange = { if (it.length <= 60) aucTitle = it },
                        label = { Text("Artículo a subastar") },
                        singleLine = true,
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = aucStart,
                        onValueChange = { if (it.all(Char::isDigit) && it.length <= 6) aucStart = it },
                        label = { Text("Puja inicial") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = adminInputColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                Text("Rango mínimo para ofertar", style = MaterialTheme.typography.labelSmall, color = design.colors.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EconomicRank.entries) { r ->
                        FilterChip(selected = aucMinRank == r, onClick = { aucMinRank = r }, label = { Text(r.displayName) })
                    }
                }
                Button(
                    onClick = {
                        if (aucTitle.trim().length >= 3) {
                            val startBid = (aucStart.toIntOrNull() ?: 500).coerceAtLeast(10)
                            onSaveAuction(
                                AuctionListing(
                                    title = aucTitle.trim(),
                                    description = "Edición limitada exclusiva por subasta.",
                                    itemCategory = "FRAME",
                                    rarityLabel = "Limitado",
                                    startingBid = startBid,
                                    currentBid = 0,
                                    minIncrement = (startBid * 0.1f).toInt().coerceAtLeast(25),
                                    status = AuctionStatus.ACTIVE,
                                    minRankRequired = aucMinRank,
                                    startsAtMs = System.currentTimeMillis(),
                                    endsAtMs = System.currentTimeMillis() + 72L * 3_600_000L,
                                ),
                            )
                            aucTitle = ""
                        }
                    },
                    enabled = !busy && aucTitle.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_create_auction_button"),
                ) {
                    Text("Abrir subasta (72h)")
                }

                auctions.take(8).forEachIndexed { idx, auc ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = design.colors.surfaceElevated.copy(alpha = 0.6f),
                        border = BorderStroke(0.75.dp, design.colors.dividerSubtle.copy(alpha = 0.5f)),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(auc.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = design.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(auc.status.label, style = MaterialTheme.typography.labelSmall, color = design.colors.primaryAccent)
                            }
                            Text(
                                text = "Puja: ${formatEconomyPoints(if (auc.currentBid > 0) auc.currentBid else auc.startingBid)} pts · ${auc.bidsCount} oferta(s) · ${auc.minRankRequired.displayName}+",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = design.colors.textSecondary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (auc.status == AuctionStatus.ACTIVE) {
                                    OutlinedButton(
                                        onClick = { onSetAuctionStatus(auc, AuctionStatus.PAUSED) },
                                        enabled = !busy,
                                        modifier = Modifier.heightIn(min = 48.dp).weight(1f),
                                    ) { Text("Pausar", maxLines = 1) }
                                } else if (auc.status == AuctionStatus.PAUSED) {
                                    OutlinedButton(
                                        onClick = { onSetAuctionStatus(auc, AuctionStatus.ACTIVE) },
                                        enabled = !busy,
                                        modifier = Modifier.heightIn(min = 48.dp).weight(1f),
                                    ) { Text("Reanudar", maxLines = 1) }
                                }
                                if (auc.status == AuctionStatus.ACTIVE || auc.status == AuctionStatus.PAUSED) {
                                    OutlinedButton(
                                        onClick = { onSetAuctionStatus(auc, AuctionStatus.ENDED) },
                                        enabled = !busy,
                                        modifier = Modifier.heightIn(min = 48.dp).weight(1f),
                                    ) { Text("Cerrar", maxLines = 1) }
                                    OutlinedButton(
                                        onClick = { onSetAuctionStatus(auc, AuctionStatus.CANCELLED) },
                                        enabled = !busy,
                                        modifier = Modifier.heightIn(min = 48.dp).weight(1f),
                                    ) { Text("Cancelar", color = design.colors.errorRed, maxLines = 1) }
                                }
                            }
                        }
                    }
                    if (idx < auctions.take(8).lastIndex) {
                        HorizontalDivider(color = Color.Transparent)
                    }
                }
            }
        }

        // 6. Clubs moderation
        GlassCard(shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Groups, contentDescription = "Clubes", tint = design.colors.primaryAccent, modifier = Modifier.size(18.dp))
                    Text("Moderación de clubes (${clubs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = design.colors.textPrimary)
                }
                if (clubs.isEmpty()) {
                    Text("No hay clubes registrados.", style = MaterialTheme.typography.bodySmall, color = design.colors.textSecondary)
                } else {
                    clubs.take(10).forEach { club ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(club.name, style = MaterialTheme.typography.labelMedium, color = design.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${club.membersCount}/${club.maxMembers} miembros · ${club.badgeLabel}", style = MaterialTheme.typography.labelSmall, color = design.colors.textSecondary)
                            }
                            IconButton(onClick = { onDeleteClub(club.clubId) }, enabled = !busy) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar club", tint = design.colors.errorRed)
                            }
                        }
                    }
                }
            }
        }
    }
}
