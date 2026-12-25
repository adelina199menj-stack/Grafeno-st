package com.example.domain.model

data class StoreCatalogConfig(
    val docId: String = CONFIG_DOC_ID,
    val deletedItemIds: Set<String> = emptySet(),
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L,
) {
    companion object {
        const val CONFIG_DOC_ID = "catalog"
    }
}

data class GlobalEventAnnouncement(
    val eventId: String = "",
    val title: String = "",
    val message: String = "",
    val badgeLabel: String = "Evento",
    val accentColorHex: String = "#33C9FF",
    val bonusPointsHint: Int = 0,
    val active: Boolean = true,
    val pinned: Boolean = false,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val priority: Int = 0,
    val targetAudience: EventTargetAudience = EventTargetAudience.ALL,
    val ctaType: EventCtaType = EventCtaType.NONE,
    val ctaTarget: String = "",
    val eventType: EventType = EventType.ANNOUNCEMENT,
    val displayLocations: Set<EventDisplayLocation> = EventDisplayLocation.defaultLocations,
    val targetVersionName: String = "",
    val targetVersionCode: Int = 0,
    val hideIfUpToDate: Boolean = true,
    val githubUrl: String = "",
    val secondaryCtaLabel: String = "MediaFire",
    val secondaryCtaUrl: String = "",
    val createdBy: String = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
    val updatedAtMs: Long = 0L,
) {
    val hasUpdateButtons: Boolean
        get() = eventType == EventType.UPDATE && (githubUrl.isNotBlank() || secondaryCtaUrl.isNotBlank())

    fun effectiveLocations(): Set<EventDisplayLocation> =
        displayLocations.ifEmpty { EventDisplayLocation.defaultLocations }

    fun operationalStatusAt(nowMs: Long = System.currentTimeMillis()): EventOperationalStatus = when {
        !active -> EventOperationalStatus.PAUSED
        endsAtMs > 0L && nowMs >= endsAtMs -> EventOperationalStatus.EXPIRED
        startsAtMs > 0L && nowMs < startsAtMs -> EventOperationalStatus.SCHEDULED
        else -> EventOperationalStatus.ACTIVE_NOW
    }

    fun isVisibleToUser(
        nowMs: Long = System.currentTimeMillis(),
        isSignedIn: Boolean,
        location: EventDisplayLocation? = null,
        installedVersionName: String = "",
        installedVersionCode: Int = 0,
    ): Boolean {
        if (operationalStatusAt(nowMs) != EventOperationalStatus.ACTIVE_NOW) return false
        val audienceAllowed = when (targetAudience) {
            EventTargetAudience.ALL -> true
            EventTargetAudience.SIGNED_IN -> isSignedIn
            EventTargetAudience.GUESTS_ONLY -> !isSignedIn
        }
        if (!audienceAllowed) return false
        if (location != null && location !in effectiveLocations()) return false
        if (eventType == EventType.UPDATE &&
            hideIfUpToDate &&
            (targetVersionCode > 0 || targetVersionName.isNotBlank()) &&
            (installedVersionCode > 0 || installedVersionName.isNotBlank()) &&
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
}

enum class StaffRoleLevel(
    val level: Int,
    val label: String,
    val accentHex: String,
) {
    USER(0, "Usuario", "#94A3B8"),
    SUPPORT(20, "Soporte", "#38D4B8"),
    MODERATOR(50, "Moderador", "#33C9FF"),
    ADMIN(80, "Admin", "#A77BFF"),
    SUPER_ADMIN(100, "Super Admin", "#F59E0B");

    companion object {
        val assignableLevels: List<StaffRoleLevel> = listOf(SUPPORT, MODERATOR, ADMIN)

        fun fromLevel(rawLevel: Int): StaffRoleLevel = when {
            rawLevel >= SUPER_ADMIN.level -> SUPER_ADMIN
            rawLevel >= ADMIN.level -> ADMIN
            rawLevel >= MODERATOR.level -> MODERATOR
            rawLevel >= SUPPORT.level -> SUPPORT
            else -> USER
        }

        fun normalizeDelegated(rawLevel: Int): Int = when {
            rawLevel >= ADMIN.level -> ADMIN.level
            rawLevel >= MODERATOR.level -> MODERATOR.level
            rawLevel >= SUPPORT.level -> SUPPORT.level
            else -> MODERATOR.level
        }
    }
}

enum class SanctionLevel(
    val label: String,
    val accentHex: String,
    val summary: String,
    val defaultBlockAppAccess: Boolean,
    val defaultBlockComments: Boolean,
    val defaultHidePublicProfile: Boolean,
    val defaultBlockPointEarning: Boolean,
    val defaultBlockStoreAccess: Boolean,
) {
    NONE(
        label = "Sin sanción",
        accentHex = "#38D4B8",
        summary = "Sin restricciones activas",
        defaultBlockAppAccess = false,
        defaultBlockComments = false,
        defaultHidePublicProfile = false,
        defaultBlockPointEarning = false,
        defaultBlockStoreAccess = false,
    ),
    LOW(
        label = "Leve",
        accentHex = "#33C9FF",
        summary = "Bloquea comentarios. Mantiene acceso a la app.",
        defaultBlockAppAccess = false,
        defaultBlockComments = true,
        defaultHidePublicProfile = false,
        defaultBlockPointEarning = false,
        defaultBlockStoreAccess = false,
    ),
    MEDIUM(
        label = "Medio",
        accentHex = "#F59E0B",
        summary = "Bloquea comentarios, perfil público, puntos y tienda.",
        defaultBlockAppAccess = false,
        defaultBlockComments = true,
        defaultHidePublicProfile = true,
        defaultBlockPointEarning = true,
        defaultBlockStoreAccess = true,
    ),
    HIGH(
        label = "Alto",
        accentHex = "#F43F5E",
        summary = "Bloquea acceso a la app y todas las funciones.",
        defaultBlockAppAccess = true,
        defaultBlockComments = true,
        defaultHidePublicProfile = true,
        defaultBlockPointEarning = true,
        defaultBlockStoreAccess = true,
    );

    companion object {
        val selectableTiers: List<SanctionLevel> = listOf(LOW, MEDIUM, HIGH)

        fun fromRaw(raw: String): SanctionLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

data class GiftBannerAck(
    val bonusPoints: Int = 0,
    val giftedItemIds: Set<String> = emptySet(),
)

data class UserAdminGrant(
    val userId: String = "",
    val bonusPoints: Int = 0,
    val penaltyPoints: Int = 0,
    val giftedItemIds: Set<String> = emptySet(),
    val lastGiftNote: String = "",
    val updatedBy: String = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
    val updatedAtMs: Long = 0L,
) {
    val hasGiftReward: Boolean
        get() = bonusPoints > 0 || giftedItemIds.any { it.isNotBlank() }

    /** Excludes sanction penalty notes that AdminControlRepository writes into the same field. */
    val displayGiftNote: String?
        get() = lastGiftNote.trim().takeIf {
            it.isNotEmpty() && !it.startsWith("Penalización", ignoreCase = true)
        }

    fun toGiftBannerAck(): GiftBannerAck = GiftBannerAck(
        bonusPoints = bonusPoints.coerceAtLeast(0),
        giftedItemIds = giftedItemIds.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet(),
    )

    /**
     * Returns true when this grant contains bonus points or gifted cosmetics not yet acknowledged.
     * Revocations (lower points / fewer items) and sanction updates do not re-trigger the banner.
     */
    fun shouldShowGiftBanner(ack: GiftBannerAck?): Boolean {
        if (!hasGiftReward) return false
        if (ack == null) return true
        val hasNewPoints = bonusPoints > ack.bonusPoints
        val hasNewItems = giftedItemIds.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .any { it !in ack.giftedItemIds }
        return hasNewPoints || hasNewItems
    }
}

data class UserBanRecord(
    val userId: String = "",
    val username: String = "",
    val banned: Boolean = false,
    val sanctionLevel: SanctionLevel = SanctionLevel.NONE,
    val blockAppAccess: Boolean = false,
    val blockComments: Boolean = false,
    val hidePublicProfile: Boolean = false,
    val blockPointEarning: Boolean = false,
    val blockStoreAccess: Boolean = false,
    val penaltyPoints: Int = 0,
    val reason: String = "",
    val bannedBy: String = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
    val expiresAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    private val isLegacyFullBan: Boolean
        get() = banned &&
            sanctionLevel == SanctionLevel.NONE &&
            !blockAppAccess &&
            !blockComments &&
            !hidePublicProfile &&
            !blockPointEarning &&
            !blockStoreAccess

    val hasAnyRestriction: Boolean
        get() = blockAppAccess || blockComments || hidePublicProfile || blockPointEarning || blockStoreAccess

    val effectiveSanctionLevel: SanctionLevel
        get() = when {
            !banned -> SanctionLevel.NONE
            isLegacyFullBan -> SanctionLevel.HIGH
            sanctionLevel != SanctionLevel.NONE -> sanctionLevel
            blockAppAccess -> SanctionLevel.HIGH
            hidePublicProfile || blockPointEarning || blockStoreAccess -> SanctionLevel.MEDIUM
            blockComments -> SanctionLevel.LOW
            else -> SanctionLevel.HIGH
        }

    val blocksAppAccess: Boolean
        get() = banned && (blockAppAccess || isLegacyFullBan)

    val blocksComments: Boolean
        get() = banned && (blockComments || isLegacyFullBan)

    val hidesPublicProfile: Boolean
        get() = banned && (hidePublicProfile || isLegacyFullBan)

    val blocksPointEarning: Boolean
        get() = banned && (blockPointEarning || isLegacyFullBan)

    val blocksStoreAccess: Boolean
        get() = banned && (blockStoreAccess || isLegacyFullBan)

    val activeRestrictionLabels: List<String>
        get() = buildList {
            if (!banned) return@buildList
            if (blocksAppAccess) add("Acceso app")
            if (blocksComments) add("Comentarios")
            if (hidesPublicProfile) add("Perfil oculto")
            if (blocksPointEarning) add("Sin puntos")
            if (blocksStoreAccess) add("Sin tienda")
            if (penaltyPoints > 0) add("-$penaltyPoints pts")
        }

    fun isActiveAt(nowMs: Long = System.currentTimeMillis()): Boolean =
        banned && (expiresAtMs <= 0L || nowMs < expiresAtMs)

    fun hidesPublicProfileAt(nowMs: Long = System.currentTimeMillis()): Boolean =
        isActiveAt(nowMs) && hidesPublicProfile
}

enum class BanDurationOption(val label: String, val durationMs: Long) {
    HOURS_24("24 horas", 24L * 60L * 60L * 1000L),
    DAYS_7("7 días", 7L * 24L * 60L * 60L * 1000L),
    DAYS_30("30 días", 30L * 24L * 60L * 60L * 1000L),
    PERMANENT("Permanente", 0L),
}

data class AdminRoleRecord(
    val userId: String = "",
    val email: String = "",
    val displayLabel: String = "",
    val roleLevel: Int = StaffRoleLevel.MODERATOR.level,
    val canManageCatalog: Boolean = false,
    val canManageEvents: Boolean = false,
    val canManageEconomy: Boolean = false,
    val canGrantRewards: Boolean = false,
    val canModerateUsers: Boolean = false,
    val canManageReports: Boolean = false,
    val canCustomizeIdentity: Boolean = false,
    val canViewAuditLogs: Boolean = false,
    val templateId: String = "",
    val templateName: String = "",
    val active: Boolean = true,
    val grantedBy: String = "",
    val updatedAtMs: Long = 0L,
) {
    val staffLevel: StaffRoleLevel
        get() = if (active) StaffRoleLevel.fromLevel(roleLevel) else StaffRoleLevel.USER

    val hasAnyCapability: Boolean
        get() = active && (
            canManageCatalog ||
                canManageEvents ||
                canManageEconomy ||
                canGrantRewards ||
                canModerateUsers ||
                canManageReports ||
                canCustomizeIdentity ||
                canViewAuditLogs
            )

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

data class AdminAccessState(
    val isSuperAdmin: Boolean = false,
    val delegatedRole: AdminRoleRecord? = null,
    val actorEmail: String = "",
) {
    val actorLevel: Int
        get() = when {
            isSuperAdmin -> StaffRoleLevel.SUPER_ADMIN.level
            delegatedRole?.hasAnyCapability == true ->
                StaffRoleLevel.normalizeDelegated(delegatedRole.roleLevel)
            else -> StaffRoleLevel.USER.level
        }

    val actorStaffLevel: StaffRoleLevel
        get() = StaffRoleLevel.fromLevel(actorLevel)

    val canManageCatalog: Boolean
        get() = isSuperAdmin || (delegatedRole?.active == true && delegatedRole.canManageCatalog)

    val canManageEvents: Boolean
        get() = isSuperAdmin || (delegatedRole?.active == true && delegatedRole.canManageEvents)

    val canManageEconomy: Boolean
        get() = isSuperAdmin || (delegatedRole?.active == true && delegatedRole.canManageEconomy)

    val canGrantRewards: Boolean
        get() = isSuperAdmin || (delegatedRole?.active == true && delegatedRole.canGrantRewards)

    val canModerateUsers: Boolean
        get() = isSuperAdmin || (delegatedRole?.active == true && delegatedRole.canModerateUsers)

    val canManageReports: Boolean
        get() = isSuperAdmin || (delegatedRole?.active == true && (delegatedRole.canManageReports || delegatedRole.canModerateUsers))

    val canCustomizeIdentity: Boolean
        get() = isSuperAdmin || (delegatedRole?.active == true && delegatedRole.canCustomizeIdentity)

    val canViewAuditLogs: Boolean
        get() = isSuperAdmin || (delegatedRole?.active == true && delegatedRole.canViewAuditLogs)

    val canReadUserBalances: Boolean
        get() = isSuperAdmin || canGrantRewards || canModerateUsers

    val canManageRoles: Boolean get() = isSuperAdmin

    val hasAnyAccess: Boolean
        get() = isSuperAdmin || (delegatedRole?.hasAnyCapability == true)

    fun canModerateTarget(
        targetRole: AdminRoleRecord?,
        isTargetSuperAdmin: Boolean = false,
        isTargetSelf: Boolean = false,
    ): Boolean {
        if (isTargetSelf || isTargetSuperAdmin) return false
        if (isSuperAdmin) return true
        if (!canModerateUsers && !canGrantRewards) return false
        val targetLevel = if (targetRole?.active == true && targetRole.hasAnyCapability) {
            StaffRoleLevel.normalizeDelegated(targetRole.roleLevel)
        } else {
            StaffRoleLevel.USER.level
        }
        return actorLevel > targetLevel
    }

    val roleLabel: String
        get() = when {
            isSuperAdmin -> "Super Admin"
            delegatedRole?.hasAnyCapability == true -> delegatedRole.displayLabel.ifBlank {
                delegatedRole.templateName.ifBlank { actorStaffLevel.label }
            }
            else -> "Sin permisos"
        }
}

data class AdminAuditLogEntry(
    val logId: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetId: String = "",
    val summary: String = "",
    val createdAtMs: Long = 0L,
)

object AdminBatchCatalogFactory {
    private val batchTemplates: List<StoreCosmeticItem> = listOf(
        StoreCosmeticItem(
            category = StoreCategory.FRAME,
            title = "Prisma Glacial",
            description = "Marco cristalino con aristas luminosas y doble anillo.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 140,
            frameConfig = ModularFrameConfig(
                shape = FrameShape.OCTAGON,
                strokeStyle = FrameStrokeStyle.DOUBLE_PRISM,
                primaryColorHex = "#33C9FF",
                secondaryColorHex = "#56B4FF",
                tertiaryColorHex = "#38D4B8",
                strokeWidthDp = 3.6f,
                glowRadiusDp = 16f,
                doubleRing = true,
                ornament = FrameOrnament.CORNER_SPARKS,
                speedMultiplier = 1.2f,
            ),
            featured = true,
        ),
        StoreCosmeticItem(
            category = StoreCategory.FRAME,
            title = "Sello Carmesí",
            description = "Contorno hexagonal con pulso neón y visor táctico.",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 220,
            frameConfig = ModularFrameConfig(
                shape = FrameShape.HEXAGON,
                strokeStyle = FrameStrokeStyle.NEON_PULSE,
                primaryColorHex = "#F43F5E",
                secondaryColorHex = "#F59E0B",
                tertiaryColorHex = "#FF6B9E",
                strokeWidthDp = 4.2f,
                glowRadiusDp = 18f,
                doubleRing = true,
                ornament = FrameOrnament.CYBER_BRACKETS,
                speedMultiplier = 1.35f,
            ),
            featured = true,
        ),
        StoreCosmeticItem(
            category = StoreCategory.BANNER,
            title = "Horizonte Nocturno",
            description = "Cabecera urbana oscura con reflejos de neón azul.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 150,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "banner_tokyo_rain",
            featured = true,
        ),
        StoreCosmeticItem(
            category = StoreCategory.BANNER,
            title = "Eclipse Carmesí",
            description = "Atmósfera profunda en tonos magenta y borgoña.",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 190,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "banner_crimson_moon",
        ),
        StoreCosmeticItem(
            category = StoreCategory.COMMENT_BANNER,
            title = "Franja Nocturna",
            description = "Cabecera horizontal silenciosa optimizada para comentarios.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 110,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "banner_tokyo_rain",
            featured = true,
        ),
        StoreCosmeticItem(
            category = StoreCategory.COMMENT_BANNER,
            title = "Pulso Carmesí",
            description = "Fondo compacto de comentarios en tonos magenta y borgoña.",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 140,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "banner_crimson_moon",
        ),
        StoreCosmeticItem(
            category = StoreCategory.AVATAR,
            title = "Centinela Astral",
            description = "Retrato luminoso en tonos violeta para tu tarjeta global.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 130,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "avatar_astral_mage",
        ),
        StoreCosmeticItem(
            category = StoreCategory.AVATAR,
            title = "Emblema Solar",
            description = "Monograma dorado de alto contraste.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 85,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "avatar_solar_mecha",
        ),
    )

    fun buildBatchItems(
        categoryFilter: StoreCategory,
        count: Int,
        prefix: String,
        priceOverride: Int?,
        rarityOverride: StoreItemRarity?,
    ): List<StoreCosmeticItem> {
        val pool = if (categoryFilter == StoreCategory.ALL) {
            batchTemplates
        } else {
            batchTemplates.filter { it.category == categoryFilter }.ifEmpty { batchTemplates }
        }
        val cleanPrefix = prefix.trim().take(18)
        val now = System.currentTimeMillis()
        return (0 until count.coerceIn(1, 10)).map { idx ->
            val base = pool[idx % pool.size]
            val titleRaw = if (cleanPrefix.isNotEmpty()) {
                "$cleanPrefix ${base.title}".take(50)
            } else {
                if (idx >= pool.size) "${base.title} #${idx + 1}".take(50) else base.title
            }
            val uidSuffix = "${now}_${idx}"
            base.copy(
                itemId = "store_drop_${base.category.name.lowercase()}_$uidSuffix",
                title = titleRaw,
                pricePoints = (priceOverride ?: base.pricePoints).coerceIn(0, 100_000),
                rarity = rarityOverride ?: base.rarity,
                active = true,
                createdBy = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
                updatedAtMs = now + idx,
            )
        }
    }
}
