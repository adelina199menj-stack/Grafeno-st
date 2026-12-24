package com.example.domain.model

enum class ReportType(val label: String) {
    COMMENT("Comentario"),
    PROFILE("Perfil"),
    EPISODE("Episodio"),
    SUPPORT("Soporte");

    companion object {
        fun fromRaw(raw: String): ReportType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SUPPORT
    }
}

enum class ReportPriority(val label: String, val weight: Int) {
    LOW("Baja", 0),
    NORMAL("Normal", 1),
    HIGH("Alta", 2),
    URGENT("Urgente", 3);

    companion object {
        fun fromRaw(raw: String): ReportPriority =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class ReportStatus(val label: String) {
    OPEN("Abierto"),
    IN_REVIEW("En revisión"),
    RESOLVED("Resuelto"),
    DISMISSED("Descartado");

    companion object {
        fun fromRaw(raw: String): ReportStatus = when (raw.uppercase()) {
            "OPEN" -> OPEN
            "IN_REVIEW" -> IN_REVIEW
            "RESOLVED", "REVIEWED" -> RESOLVED
            "DISMISSED" -> DISMISSED
            else -> OPEN
        }
    }
}

enum class ReportReason(val label: String, val supportedTypes: Set<ReportType>) {
    SPAM("Spam o promoción", setOf(ReportType.COMMENT, ReportType.PROFILE)),
    SPOILER("Spoiler sin aviso", setOf(ReportType.COMMENT)),
    HARASSMENT("Acoso u ofensa", setOf(ReportType.COMMENT, ReportType.PROFILE)),
    INJECTION("Contenido malicioso", setOf(ReportType.COMMENT, ReportType.PROFILE)),
    IMPERSONATION("Suplantación", setOf(ReportType.PROFILE)),
    BROKEN_LINK("Enlace caído", setOf(ReportType.EPISODE)),
    WRONG_EPISODE("Episodio incorrecto", setOf(ReportType.EPISODE)),
    ACCOUNT_ISSUE("Problema de cuenta", setOf(ReportType.SUPPORT)),
    BUG("Fallo en la app", setOf(ReportType.SUPPORT, ReportType.EPISODE)),
    OTHER("Otro motivo", ReportType.entries.toSet());

    companion object {
        fun forType(type: ReportType): List<ReportReason> =
            entries.filter { type in it.supportedTypes }

        fun fromRaw(raw: String): ReportReason =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
    }
}

data class ModerationReport(
    val reportId: String = "",
    val reportType: ReportType = ReportType.COMMENT,
    val targetId: String = "",
    val targetLabel: String = "",
    val targetUserId: String = "",
    val episodeKey: String = "",
    val serverName: String = "",
    val reporterId: String = "",
    val reporterHandle: String = "",
    val reason: ReportReason = ReportReason.OTHER,
    val details: String = "",
    val priority: ReportPriority = ReportPriority.NORMAL,
    val status: ReportStatus = ReportStatus.OPEN,
    val resolutionNote: String = "",
    val resolvedBy: String = "",
    val resolvedAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
    val isLegacyCommentReport: Boolean = false,
)

enum class EventTargetAudience(val label: String) {
    ALL("Todos"),
    SIGNED_IN("Registrados"),
    GUESTS_ONLY("Invitados");

    companion object {
        fun fromRaw(raw: String): EventTargetAudience = when (raw.trim().uppercase()) {
            "SIGNED_IN" -> SIGNED_IN
            "GUESTS_ONLY" -> GUESTS_ONLY
            // Legacy NEW_USERS mixed guests and new accounts; fall back safely to ALL.
            else -> ALL
        }
    }
}

enum class EventType(val label: String) {
    ANNOUNCEMENT("Anuncio"),
    UPDATE("Actualización");

    companion object {
        fun fromRaw(raw: String): EventType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: ANNOUNCEMENT
    }
}

enum class EventDisplayLocation(val label: String) {
    HOME("Inicio"),
    PROFILE("Perfil"),
    STORE("Tienda"),
    SEARCH("Buscar"),
    COLLECTION("Colección"),
    STATS("Estadísticas");

    companion object {
        val defaultLocations: Set<EventDisplayLocation> = setOf(HOME, PROFILE)

        fun fromRawOrNull(raw: String): EventDisplayLocation? =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }

        fun parseList(raw: List<String>?): Set<EventDisplayLocation> {
            if (raw.isNullOrEmpty()) return defaultLocations
            val parsed = raw.mapNotNull(::fromRawOrNull).toSet()
            return parsed.ifEmpty { defaultLocations }
        }
    }
}

enum class EventCtaType(val label: String) {
    NONE("Sin botón"),
    STORE("Ir a tienda"),
    PROFILE("Ir a perfil"),
    ANIME("Abrir anime"),
    EXTERNAL_URL("Enlace externo");

    companion object {
        fun fromRaw(raw: String): EventCtaType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class EventOperationalStatus(val label: String) {
    ACTIVE_NOW("Activo ahora"),
    SCHEDULED("Programado"),
    PAUSED("Pausado"),
    EXPIRED("Expirado"),
}

enum class NotificationAudience(val label: String) {
    ALL("Todos"),
    SIGNED_IN("Registrados"),
    GUESTS_ONLY("Invitados"),
    SPECIFIC_USER("Usuario"),
    ;

    val isBroadcast: Boolean get() = this != SPECIFIC_USER

    companion object {
        fun fromRaw(raw: String): NotificationAudience =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: ALL
    }
}

enum class RemoteNotificationSeverity(val label: String) {
    INFO("Info"),
    SUCCESS("Éxito"),
    WARNING("Aviso"),
    ERROR("Crítica"),
    UPDATE("Actualización");

    companion object {
        fun fromRaw(raw: String): RemoteNotificationSeverity =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: INFO
    }
}

enum class NotificationStylePreset(val label: String) {
    THEME_DEFAULT("Según tema"),
    TOP_ISLAND("Isla superior"),
    TOP_BANNER("Banner superior"),
    BOTTOM_SNACKBAR("Barra inferior"),
    SIDE_PANEL("Panel lateral"),
    TILTED_STICKER("Sticker");

    companion object {
        fun fromRaw(raw: String): NotificationStylePreset =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: THEME_DEFAULT
    }
}

enum class NotificationCtaType(val label: String) {
    NONE("Sin acción"),
    EXTERNAL_URL("Enlace HTTPS"),
    HOME("Ir a Inicio"),
    PROFILE("Ir a Perfil"),
    STORE("Ir a Tienda"),
    ANIME("Abrir anime");

    companion object {
        fun fromRaw(raw: String): NotificationCtaType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class NotificationCampaignStatus(val label: String) {
    ACTIVE("Activa"),
    SCHEDULED("Programada"),
    STOPPED("Detenida"),
    EXPIRED("Expirada"),
}

data class RemoteNotificationCampaign(
    val notificationId: String = "",
    val title: String = "",
    val message: String = "",
    val updateDetails: String = "",
    val severity: RemoteNotificationSeverity = RemoteNotificationSeverity.INFO,
    val stylePreset: NotificationStylePreset = NotificationStylePreset.THEME_DEFAULT,
    val audience: NotificationAudience = NotificationAudience.ALL,
    val targetUserId: String = "",
    val targetUserHandle: String = "",
    val durationMs: Long = 4_500L,
    val persistent: Boolean = false,
    val allowInFullscreenPlayer: Boolean = false,
    val repeatCount: Int = 1,
    val repeatIntervalMs: Long = 5_000L,
    val ctaType: NotificationCtaType = NotificationCtaType.NONE,
    val ctaLabel: String = "",
    val ctaTarget: String = "",
    val targetVersionName: String = "",
    val targetVersionCode: Int = 0,
    val hideIfUpToDate: Boolean = true,
    val active: Boolean = true,
    val stopped: Boolean = false,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val createdBy: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    val isDirect: Boolean get() = audience == NotificationAudience.SPECIFIC_USER

    fun operationalStatusAt(nowMs: Long = System.currentTimeMillis()): NotificationCampaignStatus = when {
        stopped || !active -> NotificationCampaignStatus.STOPPED
        endsAtMs > 0L && nowMs >= endsAtMs -> NotificationCampaignStatus.EXPIRED
        startsAtMs > 0L && nowMs < startsAtMs -> NotificationCampaignStatus.SCHEDULED
        else -> NotificationCampaignStatus.ACTIVE
    }

    fun isDeliverableTo(
        nowMs: Long = System.currentTimeMillis(),
        currentUserId: String,
        installedVersionName: String = "",
        installedVersionCode: Int = 0,
    ): Boolean {
        if (operationalStatusAt(nowMs) != NotificationCampaignStatus.ACTIVE) return false
        val isSignedIn = currentUserId.isNotBlank() && currentUserId != "guest"
        val audienceMatch = when (audience) {
            NotificationAudience.ALL -> true
            NotificationAudience.SIGNED_IN -> isSignedIn
            NotificationAudience.GUESTS_ONLY -> !isSignedIn
            NotificationAudience.SPECIFIC_USER -> isSignedIn && targetUserId == currentUserId
        }
        if (!audienceMatch) return false
        if (severity == RemoteNotificationSeverity.UPDATE && hideIfUpToDate &&
            (targetVersionCode > 0 || targetVersionName.isNotBlank()) &&
            AppVersionMatcher.isDeviceUpToDate(
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
                targetVersionName = targetVersionName,
                targetVersionCode = targetVersionCode,
            )
        ) {
            return false
        }
        return true
    }

    companion object {
        const val MIN_DURATION_MS = 2_000L
        const val MAX_DURATION_MS = 30_000L
        const val MAX_REPEAT_COUNT = 5
        const val MIN_REPEAT_INTERVAL_MS = 3_000L
        const val MAX_REPEAT_INTERVAL_MS = 30_000L
        const val ADMIN_COOLDOWN_MS = 4_000L
    }
}

/**
 * Pure Kotlin version comparison helper supporting numeric versionCode priority
 * and tolerant multi-segment versionName comparison (e.g., "19.2" vs "19.10", "v2.4.0").
 */
object AppVersionMatcher {
    private val segmentRegex = Regex("\\d+")

    fun parseNumericSegments(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return segmentRegex.findAll(cleaned)
            .mapNotNull { it.value.toIntOrNull() }
            .take(6)
            .toList()
    }

    fun compareVersionNames(installed: String, target: String): Int {
        val a = parseNumericSegments(installed)
        val b = parseNumericSegments(target)
        if (a.isEmpty() && b.isEmpty()) return 0
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun isDeviceUpToDate(
        installedVersionName: String,
        installedVersionCode: Int,
        targetVersionName: String,
        targetVersionCode: Int = 0,
    ): Boolean {
        if (targetVersionCode > 0 && installedVersionCode > 0) {
            return installedVersionCode >= targetVersionCode
        }
        if (targetVersionName.isBlank()) return false
        if (installedVersionName.isBlank()) return false
        return compareVersionNames(installedVersionName, targetVersionName) >= 0
    }
}

data class AdminRoleTemplate(
    val templateId: String = "",
    val name: String = "",
    val description: String = "",
    val accentColorHex: String = "#33C9FF",
    val roleLevel: Int = StaffRoleLevel.MODERATOR.level,
    val canManageCatalog: Boolean = false,
    val canManageEvents: Boolean = false,
    val canManageEconomy: Boolean = false,
    val canGrantRewards: Boolean = false,
    val canModerateUsers: Boolean = false,
    val canManageReports: Boolean = false,
    val canCustomizeIdentity: Boolean = false,
    val canViewAuditLogs: Boolean = false,
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L,
) {
    val activeCapabilitiesCount: Int
        get() = listOf(
            canManageCatalog,
            canManageEvents,
            canManageEconomy,
            canGrantRewards,
            canModerateUsers,
            canManageReports,
            canCustomizeIdentity,
            canViewAuditLogs,
        ).count { it }
}

enum class ModerationNoteKind(val label: String) {
    WARNING("Advertencia formal"),
    INTERNAL_NOTE("Nota interna");

    companion object {
        fun fromRaw(raw: String): ModerationNoteKind =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INTERNAL_NOTE
    }
}

enum class WarningSeverity(val label: String) {
    LOW("Leve"),
    NORMAL("Media"),
    HIGH("Grave");

    companion object {
        fun fromRaw(raw: String): WarningSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

data class UserWarningRecord(
    val warningId: String = "",
    val targetUserId: String = "",
    val kind: ModerationNoteKind = ModerationNoteKind.WARNING,
    val severity: WarningSeverity = WarningSeverity.NORMAL,
    val message: String = "",
    val createdBy: String = "",
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
)

data class RedeemCode(
    val code: String = "",
    val label: String = "",
    val bonusPoints: Int = 0,
    val itemIds: List<String> = emptyList(),
    val maxUses: Int = 0,
    val usedCount: Int = 0,
    val expiresAtMs: Long = 0L,
    val active: Boolean = true,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
) {
    fun isExpiredAt(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs > 0L && nowMs >= expiresAtMs

    val isExhausted: Boolean
        get() = maxUses > 0 && usedCount >= maxUses

    fun isRedeemableAt(nowMs: Long = System.currentTimeMillis()): Boolean =
        active && !isExpiredAt(nowMs) && !isExhausted

    val remainingUsesLabel: String
        get() = if (maxUses <= 0) "Ilimitado" else "${(maxUses - usedCount).coerceAtLeast(0)} / $maxUses"
}

data class CodeRedemption(
    val redemptionId: String = "",
    val code: String = "",
    val userId: String = "",
    val userHandle: String = "",
    val bonusPoints: Int = 0,
    val itemIds: List<String> = emptyList(),
    val redeemedAtMs: Long = 0L,
)

enum class SecurityAlertCategory(val label: String) {
    SENSITIVE_ACTION("Acción sensible"),
    GIFT_SPIKE("Pico de regalos"),
    MASS_BAN("Suspensiones múltiples"),
    MULTI_REPORT("Cuenta con múltiples reportes"),
    ECONOMY_CHANGE("Cambio de economía"),
    CODE_DEPLETION("Código por agotarse"),
    ROLE_CHANGE("Cambio de permisos");

    companion object {
        fun fromRaw(raw: String): SecurityAlertCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SENSITIVE_ACTION
    }
}

enum class AlertSeverity(val label: String) {
    INFO("Info"),
    WARNING("Aviso"),
    CRITICAL("Crítica");

    companion object {
        fun fromRaw(raw: String): AlertSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INFO
    }
}

data class AdminSecurityAlert(
    val alertId: String = "",
    val category: SecurityAlertCategory = SecurityAlertCategory.SENSITIVE_ACTION,
    val severity: AlertSeverity = AlertSeverity.INFO,
    val title: String = "",
    val summary: String = "",
    val actorUid: String = "",
    val targetId: String = "",
    val acknowledged: Boolean = false,
    val acknowledgedBy: String = "",
    val acknowledgedAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
)

data class AccountPointsBreakdown(
    val userId: String = "",
    val welcomeBonus: Int = 0,
    val activityEarned: Int = 0,
    val adminBonusPoints: Int = 0,
    val redeemedBonusPoints: Int = 0,
    val spentPoints: Int = 0,
    val penaltyPoints: Int = 0,
    val ownedItemsCount: Int = 0,
    val giftedItemIds: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val totalEarned: Int
        get() = welcomeBonus + activityEarned + adminBonusPoints + redeemedBonusPoints

    val availablePoints: Int
        get() = totalEarned - spentPoints - penaltyPoints
}

data class GiftPackPreset(
    val packId: String,
    val title: String,
    val subtitle: String,
    val bonusPoints: Int,
    val note: String,
    val preferredCategory: StoreCategory? = null,
)

object AdminGiftPacks {
    val presets: List<GiftPackPreset> = listOf(
        GiftPackPreset(
            packId = "welcome_boost",
            title = "Bienvenida",
            subtitle = "+150 pts para comenzar en la tienda",
            bonusPoints = 150,
            note = "Paquete de bienvenida",
        ),
        GiftPackPreset(
            packId = "event_reward",
            title = "Evento comunitario",
            subtitle = "+300 pts por participación",
            bonusPoints = 300,
            note = "Recompensa de evento",
        ),
        GiftPackPreset(
            packId = "compensation",
            title = "Compensación",
            subtitle = "+250 pts por incidencia resuelta",
            bonusPoints = 250,
            note = "Compensación de soporte",
        ),
        GiftPackPreset(
            packId = "creator_thanks",
            title = "Agradecimiento",
            subtitle = "+500 pts por aporte destacado",
            bonusPoints = 500,
            note = "Reconocimiento de la comunidad",
        ),
    )
}
