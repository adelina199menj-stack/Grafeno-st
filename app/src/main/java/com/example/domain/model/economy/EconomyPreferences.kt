package com.example.domain.model.economy

/**
 * User-configurable economy privacy and notification preferences stored locally.
 */
data class EconomyUserSettings(
    val showBalancePublicly: Boolean = true,
    val notifyGiftReceived: Boolean = true,
    val notifyAuctionOutbid: Boolean = true,
    val notifyMissionComplete: Boolean = true,
    val reduceMotionOverride: Boolean = false,
)

/**
 * Neutral Grafeno ST starter definitions used when Firestore collections are empty
 * or before an administrator creates custom content. Zero third-party brand names.
 */
object StarterEconomyCatalog {
    val starterSeason = EconomySeason(
        seasonId = EconomyWalletExt.DEFAULT_SEASON_ID,
        name = "Temporada Aurora",
        description = "Completa misiones, participa en eventos y escala en el Salón de la Fama.",
        themeAccentHex = "#38BDF8",
        bonusMultiplier = 1.0f,
        targetPoints = 5_000,
        status = EconomySeasonStatus.ACTIVE,
    )

    val starterMissions: List<MissionDefinition> = listOf(
        MissionDefinition(
            missionId = "mission_event_participation",
            title = "Participar en un evento",
            description = "Inscríbete en cualquier actividad activa de la comunidad.",
            period = MissionPeriod.WEEKLY,
            triggerType = MissionTriggerType.EVENT_PARTICIPATED,
            targetCount = 1,
            rewardPoints = 100,
            seasonPointsReward = 120,
            badgeRewardLabel = "Participante",
            isPreview = true,
        ),
        MissionDefinition(
            missionId = "mission_complete_collection",
            title = "Completar una colección",
            description = "Reúne al menos 10 títulos guardados en tu biblioteca.",
            period = MissionPeriod.CONTRACT,
            triggerType = MissionTriggerType.COLLECTION_SIZE,
            targetCount = 10,
            rewardPoints = 250,
            seasonPointsReward = 200,
            badgeRewardLabel = "Archivista",
            minRankRequired = EconomicRank.PLATA,
            isPreview = true,
        ),
        MissionDefinition(
            missionId = "mission_weekly_episodes",
            title = "Maratón semanal",
            description = "Registra al menos 5 episodios vistos para mantener tu ritmo.",
            period = MissionPeriod.WEEKLY,
            triggerType = MissionTriggerType.EPISODES_WATCHED,
            targetCount = 5,
            rewardPoints = 300,
            seasonPointsReward = 240,
            isPreview = true,
        ),
        MissionDefinition(
            missionId = "mission_earn_badge",
            title = "Conseguir insignias",
            description = "Desbloquea o equipa 2 insignias o cosméticos en tu perfil.",
            period = MissionPeriod.CONTRACT,
            triggerType = MissionTriggerType.BADGES_EARNED,
            targetCount = 2,
            rewardPoints = 150,
            seasonPointsReward = 140,
            minRankRequired = EconomicRank.ORO,
            isPreview = true,
        ),
        MissionDefinition(
            missionId = "mission_community_gift",
            title = "Reconocimiento comunitario",
            description = "Envía 1 regalo o reconocimiento a otro miembro.",
            period = MissionPeriod.WEEKLY,
            triggerType = MissionTriggerType.GIFTS_SENT,
            targetCount = 1,
            rewardPoints = 30,
            seasonPointsReward = 60,
            isPreview = true,
        ),
        MissionDefinition(
            missionId = "mission_join_club",
            title = "Vida de club",
            description = "Únete a un club comunitario activo o funda el tuyo.",
            period = MissionPeriod.CONTRACT,
            triggerType = MissionTriggerType.CLUB_JOINED,
            targetCount = 1,
            rewardPoints = 80,
            seasonPointsReward = 90,
            isPreview = true,
        ),
    )

    val starterPolls: List<CommunityPoll> = listOf(
        CommunityPoll(
            pollId = "poll_season_frame",
            title = "Siguiente marco de temporada",
            description = "Elige el estilo visual del próximo marco limitado en tienda.",
            category = PollCategory.SEASON_FRAME,
            costPerVote = 25,
            maxVotesPerUser = 3,
            totalVotes = 0,
            options = listOf(
                PollOption("opt_celestial", "Órbita Celestial", "Azul profundo con partículas discretas", 0),
                PollOption("opt_obsidian", "Forja Obsidiana", "Bordes metálicos oscuros con destello ámbar", 0),
                PollOption("opt_emerald", "Prisma Esmeralda", "Trazos geométricos luminosos verdes", 0),
            ),
            active = true,
        ),
        CommunityPoll(
            pollId = "poll_next_event",
            title = "Próximo evento especial",
            description = "Define la temática del siguiente torneo comunitario.",
            category = PollCategory.EVENT,
            costPerVote = 20,
            maxVotesPerUser = 2,
            totalVotes = 0,
            options = listOf(
                PollOption("opt_collectors", "Desafío de Coleccionistas", "Premios por catálogos curados", 0),
                PollOption("opt_predictions", "Torneo de Predicciones", "Acierta estrenos destacados", 0),
            ),
            active = true,
        ),
    )

    val starterEvents: List<ExclusiveEvent> = listOf(
        ExclusiveEvent(
            eventId = "event_season_marathon",
            title = "Encuentro de Temporada",
            description = "Inscríbete para participar en los desafíos y obtener la insignia de temporada.",
            type = ExclusiveEventType.SEASONAL,
            entryCostPoints = 0,
            rewardPointsHint = 150,
            rewardBadgeLabel = "Temporada Aurora",
            maxParticipants = 500,
            accentColorHex = "#38BDF8",
            minRankRequired = EconomicRank.BRONCE,
            active = true,
        ),
        ExclusiveEvent(
            eventId = "event_collectors_cup",
            title = "Copa de Coleccionistas",
            description = "Competición para usuarios con al menos rango Plata. Reconocimiento exclusivo.",
            type = ExclusiveEventType.COLLECTORS,
            entryCostPoints = 100,
            rewardPointsHint = 400,
            rewardBadgeLabel = "Curador Destacado",
            maxParticipants = 200,
            accentColorHex = "#F59E0B",
            minRankRequired = EconomicRank.PLATA,
            active = true,
        ),
        ExclusiveEvent(
            eventId = "event_prediction_round",
            title = "Ronda de Predicciones",
            description = "Comparte tu apuesta sobre los estrenos más comentados del ciclo.",
            type = ExclusiveEventType.PREDICTION,
            entryCostPoints = 50,
            rewardPointsHint = 280,
            rewardBadgeLabel = "Analista",
            maxParticipants = 300,
            accentColorHex = "#A78BFA",
            minRankRequired = EconomicRank.BRONCE,
            active = true,
        ),
    )

    val starterClubs: List<CommunityClub> = listOf(
        CommunityClub(
            clubId = "club_coleccionistas",
            name = "Club de Coleccionistas",
            description = "Espacio para compartir bibliotecas curadas, marcos y ediciones limitadas.",
            badgeLabel = "CO",
            accentColorHex = "#38BDF8",
            ownerId = "system",
            ownerName = "Grafeno ST",
            membersCount = 1,
            maxMembers = 50,
            active = true,
            internalEventNote = "Exhibición mensual de colecciones destacadas.",
        ),
        CommunityClub(
            clubId = "club_temporada",
            name = "Club de Temporada",
            description = "Seguimiento semanal de emisiones, reseñas breves y predicciones.",
            badgeLabel = "TP",
            accentColorHex = "#22C55E",
            ownerId = "system",
            ownerName = "Grafeno ST",
            membersCount = 1,
            maxMembers = 50,
            active = true,
            internalEventNote = "Debate semanal sin spoilers sobre estrenos.",
        ),
        CommunityClub(
            clubId = "club_nocturno",
            name = "Club Nocturno",
            description = "Para quienes disfrutan clásicos, misterio y thrillers en maratones nocturnos.",
            badgeLabel = "NC",
            accentColorHex = "#A78BFA",
            ownerId = "system",
            ownerName = "Grafeno ST",
            membersCount = 1,
            maxMembers = 40,
            active = true,
            internalEventNote = "Ciclo especial de misterio y ciencia ficción.",
        ),
    )

    val cardStyles: List<Pair<String, String>> = listOf(
        "AURORA_GLASS" to "Cristal Aurora",
        "OBSIDIAN_EDGE" to "Obsidiana",
        "AMBER_FOLIO" to "Ámbar Editorial",
        "VIOLET_MIST" to "Bruma Violeta",
    )
}
