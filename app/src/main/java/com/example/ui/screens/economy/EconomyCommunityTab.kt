package com.example.ui.screens.economy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.economy.CommunityPoll
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EventEntryRecord
import com.example.domain.model.economy.ExclusiveEvent
import com.example.domain.model.economy.ExclusiveEventType
import com.example.domain.model.economy.PollVoteRecord
import com.example.ui.components.economy.EconomyAnimatedProgressBar
import com.example.ui.components.economy.EconomyCountdownChip
import com.example.ui.components.economy.EconomyEmptyState
import com.example.ui.components.economy.formatEconomyPoints
import com.example.ui.components.economy.parseEconomyHex
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledButton
import com.example.ui.theme.StyledCard
import kotlinx.coroutines.delay

@Composable
fun EconomyCommunityTab(
    polls: List<CommunityPoll>,
    userVotes: Map<String, PollVoteRecord>,
    events: List<ExclusiveEvent>,
    userEventEntries: Map<String, EventEntryRecord>,
    userRank: EconomicRank,
    isSignedIn: Boolean,
    isBusy: Boolean,
    reduceMotion: Boolean,
    contentPadding: PaddingValues,
    onVote: (poll: CommunityPoll, optionId: String, votes: Int) -> Unit,
    onJoinEvent: (event: ExclusiveEvent, predictionNote: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "polls_header") {
            Column(
                modifier = Modifier.padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Votaciones comunitarias",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = design.colors.textPrimary,
                )
                Text(
                    text = "Participa con límites justos por cuenta para decidir los próximos marcos y eventos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = design.colors.textSecondary,
                )
            }
        }

        if (polls.isEmpty()) {
            item(key = "polls_empty") {
                EconomyEmptyState(
                    icon = Icons.Rounded.HowToVote,
                    title = "Sin votaciones activas",
                    subtitle = "Pronto abriremos nuevas encuestas para la comunidad.",
                )
            }
        } else {
            items(polls, key = { it.pollId }) { poll ->
                val myVote = userVotes[poll.pollId]
                val usedVotes = myVote?.votesCast ?: 0
                val remainingVotes = (poll.maxVotesPerUser - usedVotes).coerceAtLeast(0)
                val open = poll.isOpenAt(nowMs)

                StyledCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = design.shapes.badge,
                                color = design.colors.primaryAccent.copy(alpha = if (design.isDark) 0.18f else 0.13f),
                                border = if (design.style == AppVisualStyle.NEOBRUTALISM) {
                                    BorderStroke(1.5.dp, design.colors.border)
                                } else {
                                    null
                                },
                            ) {
                                Text(
                                    text = poll.category.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = design.colors.primaryAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            if (poll.endsAtMs > 0L) {
                                EconomyCountdownChip(remainingMs = (poll.endsAtMs - nowMs).coerceAtLeast(0L))
                            }
                        }

                        Text(
                            text = poll.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = design.colors.textPrimary,
                        )
                        Text(
                            text = poll.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = design.colors.textSecondary,
                        )
                        Text(
                            text = "Usados $usedVotes/${poll.maxVotesPerUser} · ${poll.costPerVote} pts/voto · ${poll.totalVotes} votos totales",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = design.colors.textMuted,
                        )

                        poll.options.forEach { option ->
                            val share = poll.voteShareFor(option)
                            val pct = (share * 100).toInt()
                            val canVoteOption = isSignedIn && !isBusy && open && remainingVotes > 0
                            val isMyChoice = myVote?.optionId == option.optionId

                            StyledCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("econ_vote_${poll.pollId}_${option.optionId}"),
                                shape = design.shapes.cardCompact,
                                selected = isMyChoice,
                                containerColor = design.colors.surfaceElevated.copy(
                                    alpha = if (design.style == AppVisualStyle.GLASSMORPHISM) 0.62f else 1f,
                                ),
                                contentPadding = PaddingValues(12.dp),
                                onClick = if (canVoteOption) {
                                    { onVote(poll, option.optionId, 1) }
                                } else {
                                    null
                                },
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = design.colors.textPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "$pct% (${option.votesCount})",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = design.colors.primaryAccent,
                                        )
                                    }
                                    if (option.description.isNotBlank()) {
                                        Text(
                                            text = option.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = design.colors.textSecondary,
                                        )
                                    }
                                    EconomyAnimatedProgressBar(
                                        progress = share,
                                        color = if (isMyChoice) design.colors.badgeEmerald else design.colors.primaryAccent,
                                        reduceMotion = reduceMotion,
                                        height = 6.dp,
                                    )
                                }
                            }
                        }

                        if (!open) {
                            Text(
                                text = "Esta votación ya finalizó.",
                                style = MaterialTheme.typography.labelSmall,
                                color = design.colors.textMuted,
                            )
                        } else if (!isSignedIn) {
                            Text(
                                text = "Inicia sesión para emitir tu voto.",
                                style = MaterialTheme.typography.labelSmall,
                                color = design.colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        item(key = "events_header") {
            Column(
                modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Eventos exclusivos",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = design.colors.textPrimary,
                )
                Text(
                    text = "Actividades de temporada, competiciones de coleccionistas y rondas de predicciones.",
                    style = MaterialTheme.typography.bodySmall,
                    color = design.colors.textSecondary,
                )
            }
        }

        if (events.isEmpty()) {
            item(key = "events_empty") {
                EconomyEmptyState(
                    icon = Icons.Rounded.Celebration,
                    title = "No hay eventos activos",
                    subtitle = "Vuelve pronto para nuevos torneos y celebraciones de Grafeno ST.",
                )
            }
        } else {
            items(events, key = { it.eventId }) { event ->
                val accent = remember(event.accentColorHex, design.colors.badgeCyan) {
                    parseEconomyHex(event.accentColorHex, design.colors.badgeCyan)
                }
                val enrolled = userEventEntries.containsKey(event.eventId)
                val meetsRank = userRank.ordinal >= event.minRankRequired.ordinal
                val open = event.isOpenAt(nowMs)
                var predictionText by remember(event.eventId) { mutableStateOf("") }

                StyledCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (design.style == AppVisualStyle.NEOBRUTALISM) design.colors.border else accent.copy(alpha = 0.36f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = design.shapes.badge,
                                color = accent.copy(alpha = if (design.isDark) 0.18f else 0.14f),
                                border = if (design.style == AppVisualStyle.NEOBRUTALISM) {
                                    BorderStroke(1.5.dp, design.colors.border)
                                } else {
                                    null
                                },
                            ) {
                                Text(
                                    text = event.type.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = event.statusLabel(nowMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (open) design.colors.badgeEmerald else design.colors.textMuted,
                            )
                        }

                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = design.colors.textPrimary,
                        )
                        Text(
                            text = event.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = design.colors.textSecondary,
                        )
                        Text(
                            text = buildString {
                                append("Entrada: ")
                                append(if (event.entryCostPoints == 0) "Gratis" else "${formatEconomyPoints(event.entryCostPoints)} pts")
                                append(" · Premio ref.: ${formatEconomyPoints(event.rewardPointsHint)} pts")
                                append(" · Mín.: ${event.minRankRequired.displayName}")
                                if (event.maxParticipants > 0) append(" · Cupo ${event.participantsCount}/${event.maxParticipants}")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = design.colors.textSecondary,
                        )

                        if (enrolled) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Inscrito",
                                    tint = design.colors.badgeEmerald,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Ya estás inscrito en este evento",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = design.colors.badgeEmerald,
                                )
                            }
                        } else {
                            if (event.type == ExclusiveEventType.PREDICTION) {
                                OutlinedTextField(
                                    value = predictionText,
                                    onValueChange = { predictionText = it.take(180) },
                                    label = { Text("Tu predicción (opcional)") },
                                    singleLine = true,
                                    shape = design.shapes.input,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            StyledButton(
                                onClick = { onJoinEvent(event, predictionText) },
                                enabled = isSignedIn && !isBusy && open && meetsRank,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("econ_join_event_${event.eventId}"),
                            ) {
                                val label = when {
                                    !isSignedIn -> "Inicia sesión para participar"
                                    !meetsRank -> "Requiere rango ${event.minRankRequired.displayName}"
                                    !open -> "No disponible"
                                    event.entryCostPoints == 0 -> "Inscribirme gratis"
                                    else -> "Inscribirme (${formatEconomyPoints(event.entryCostPoints)} pts)"
                                }
                                Text(text = label, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
