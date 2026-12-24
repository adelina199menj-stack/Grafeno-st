package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class VerifiedIconCategory(val label: String) {
    VERIFICACION("Verificación"),
    REALEZA("Realeza"),
    ESCUDOS("Escudos"),
    ESTRELLAS("Estrellas"),
    TEMATICOS("Temáticos"),
    TECH("Tech"),
    ALAS("Alas y Sellos"),
}

enum class VerifiedIconId(
    val id: String,
    val label: String,
    val category: VerifiedIconCategory,
) {
    // Verificación (6)
    CHECK_SEAL("check_seal", "Sello Clásico", VerifiedIconCategory.VERIFICACION),
    CHECK_CIRCLE("check_circle", "Círculo Check", VerifiedIconCategory.VERIFICACION),
    CHECK_DOUBLE("check_double", "Doble Check", VerifiedIconCategory.VERIFICACION),
    CHECK_ROSETTE("check_rosette", "Roseta", VerifiedIconCategory.VERIFICACION),
    CHECK_HEX("check_hex", "Hexágono", VerifiedIconCategory.VERIFICACION),
    CHECK_DIAMOND("check_diamond", "Rombo Check", VerifiedIconCategory.VERIFICACION),

    // Realeza (5)
    CROWN_CLASSIC("crown_classic", "Corona Real", VerifiedIconCategory.REALEZA),
    CROWN_TRIPLE("crown_triple", "Triple Punta", VerifiedIconCategory.REALEZA),
    CROWN_TIARA("crown_tiara", "Tiara", VerifiedIconCategory.REALEZA),
    LAUREL("laurel", "Laurel", VerifiedIconCategory.REALEZA),
    TROPHY("trophy", "Trofeo", VerifiedIconCategory.REALEZA),

    // Escudos (5)
    SHIELD_CHECK("shield_check", "Escudo Check", VerifiedIconCategory.ESCUDOS),
    SHIELD_STAR("shield_star", "Escudo Estrella", VerifiedIconCategory.ESCUDOS),
    SHIELD_BOLT("shield_bolt", "Escudo Rayo", VerifiedIconCategory.ESCUDOS),
    BLADE("blade", "Espada", VerifiedIconCategory.ESCUDOS),
    CREST("crest", "Blasón", VerifiedIconCategory.ESCUDOS),

    // Estrellas (6)
    SPARKLE("sparkle", "Destello", VerifiedIconCategory.ESTRELLAS),
    NOVA("nova", "Nova", VerifiedIconCategory.ESTRELLAS),
    STAR_FOUR("star_four", "Estrella 4P", VerifiedIconCategory.ESTRELLAS),
    COMET("comet", "Cometa", VerifiedIconCategory.ESTRELLAS),
    ECLIPSE("eclipse", "Eclipse", VerifiedIconCategory.ESTRELLAS),
    CRYSTAL("crystal", "Cristal", VerifiedIconCategory.ESTRELLAS),

    // Temáticos (6)
    TORII("torii", "Arco Torii", VerifiedIconCategory.TEMATICOS),
    FLAME("flame", "Llama", VerifiedIconCategory.TEMATICOS),
    BOLT("bolt", "Rayo", VerifiedIconCategory.TEMATICOS),
    SAKURA("sakura", "Pétalo", VerifiedIconCategory.TEMATICOS),
    CRESCENT("crescent", "Luna", VerifiedIconCategory.TEMATICOS),
    WAVE("wave", "Ola", VerifiedIconCategory.TEMATICOS),

    // Tech (4)
    TERMINAL("terminal", "Código", VerifiedIconCategory.TECH),
    COMPASS("compass", "Brújula", VerifiedIconCategory.TECH),
    ATOM("atom", "Órbita", VerifiedIconCategory.TECH),
    INFINITY("infinity", "Infinito", VerifiedIconCategory.TECH),

    // Alas y Sellos (4)
    WING("wing", "Ala", VerifiedIconCategory.ALAS),
    PHOENIX("phoenix", "Emblema Fénix", VerifiedIconCategory.ALAS),
    HEART_GEM("heart_gem", "Gema Corazón", VerifiedIconCategory.ALAS),
    KEY_MASTER("key_master", "Llave", VerifiedIconCategory.ALAS);

    companion object {
        val allIds: Set<String> = entries.map { it.id }.toSet()

        fun fromId(raw: String?): VerifiedIconId =
            entries.firstOrNull { it.id == raw } ?: CHECK_SEAL
    }
}

enum class VerifiedContainerStyle(val id: String, val label: String) {
    NONE("NONE", "Solo icono"),
    SOLID_DISC("SOLID_DISC", "Disco"),
    OUTLINE_RING("OUTLINE_RING", "Anillo"),
    GLOW_HALO("GLOW_HALO", "Halo"),
    DIAMOND_BADGE("DIAMOND_BADGE", "Rombo"),
    PILL_SEAL("PILL_SEAL", "Sello");

    companion object {
        fun fromId(raw: String?): VerifiedContainerStyle =
            entries.firstOrNull { it.id == raw } ?: NONE
    }
}

enum class VerifiedAnimationStyle(val id: String, val label: String) {
    STATIC("STATIC", "Estático"),
    SOFT_PULSE("SOFT_PULSE", "Pulso suave"),
    SHIMMER_SWEEP("SHIMMER_SWEEP", "Brillo"),
    BREATHING_GLOW("BREATHING_GLOW", "Aura"),
    SLOW_SPIN("SLOW_SPIN", "Rotación"),
    DOUBLE_BEAT("DOUBLE_BEAT", "Latido");

    companion object {
        fun fromId(raw: String?): VerifiedAnimationStyle =
            entries.firstOrNull { it.id == raw } ?: STATIC
    }
}

enum class NameColorMode(val id: String, val label: String) {
    DEFAULT("DEFAULT", "Estándar"),
    SOLID("SOLID", "Sólido"),
    GRADIENT("GRADIENT", "Degradado");

    companion object {
        fun fromId(raw: String?): NameColorMode =
            entries.firstOrNull { it.id == raw } ?: DEFAULT
    }
}

enum class CardBorderStyle(val id: String, val label: String) {
    DEFAULT("DEFAULT", "Estándar"),
    GOLD_METALLIC("GOLD_METALLIC", "Dorado metálico"),
    PRISMATIC_GLASS("PRISMATIC_GLASS", "Cristal prismático"),
    DUAL_GRADIENT("DUAL_GRADIENT", "Dúo degradado"),
    SUBTLE_NEON("SUBTLE_NEON", "Contorno luminoso"),
    DOUBLE_LINE("DOUBLE_LINE", "Doble trazo");

    companion object {
        fun fromId(raw: String?): CardBorderStyle =
            entries.firstOrNull { it.id == raw } ?: DEFAULT
    }
}

enum class StaffTitleStyle(val id: String, val label: String) {
    SOLID_PILL("SOLID_PILL", "Cápsula"),
    METALLIC_OUTLINE("METALLIC_OUTLINE", "Contorno"),
    MINIMAL_TEXT("MINIMAL_TEXT", "Minimal");

    companion object {
        fun fromId(raw: String?): StaffTitleStyle =
            entries.firstOrNull { it.id == raw } ?: SOLID_PILL
    }
}

enum class PresenceStyle(val id: String, val label: String) {
    OFF("OFF", "Oculto"),
    SOLID_DOT("SOLID_DOT", "Punto"),
    PULSING_DOT("PULSING_DOT", "Pulso");

    companion object {
        fun fromId(raw: String?): PresenceStyle =
            entries.firstOrNull { it.id == raw } ?: OFF
    }
}

@Immutable
data class AdminIdentityStyle(
    val enabled: Boolean = false,
    val isAdminIdentity: Boolean = false,
    val iconId: String = VerifiedIconId.CHECK_SEAL.id,
    val iconPrimaryHex: String = DEFAULT_ADMIN_GOLD_HEX,
    val iconSecondaryHex: String = "#FFE082",
    val iconUseGradient: Boolean = false,
    val iconContainer: String = VerifiedContainerStyle.NONE.id,
    val iconScale: Float = 1.0f,
    val iconAnimation: String = VerifiedAnimationStyle.STATIC.id,
    val nameColorMode: String = NameColorMode.DEFAULT.id,
    val namePrimaryHex: String = DEFAULT_ADMIN_GOLD_HEX,
    val nameSecondaryHex: String = "#FFE082",
    val nameGlowStrength: Float = 0.0f,
    val nameBoldBoost: Boolean = false,
    val handleAccentHex: String = "",
    val handleHighlight: Boolean = false,
    val cardBorderStyle: String = CardBorderStyle.DEFAULT.id,
    val cardBorderHex: String = DEFAULT_ADMIN_GOLD_HEX,
    val cardBorderSecondaryHex: String = "#5BD5FF",
    val bannerVeilHex: String = "",
    val bannerVeilAlpha: Float = 0.0f,
    val commentHeaderAccentHex: String = "",
    val staffTitle: String = "",
    val staffTitleStyle: String = StaffTitleStyle.SOLID_PILL.id,
    val staffTitleHex: String = DEFAULT_ADMIN_GOLD_HEX,
    val presenceStyle: String = PresenceStyle.OFF.id,
    val presenceColorHex: String = "#34D399",
    val presenceLabel: String = "",
) {
    val resolvedIcon: VerifiedIconId get() = VerifiedIconId.fromId(iconId)
    val resolvedContainer: VerifiedContainerStyle get() = VerifiedContainerStyle.fromId(iconContainer)
    val resolvedAnimation: VerifiedAnimationStyle get() = VerifiedAnimationStyle.fromId(iconAnimation)
    val resolvedNameMode: NameColorMode get() = NameColorMode.fromId(nameColorMode)
    val resolvedCardBorder: CardBorderStyle get() = CardBorderStyle.fromId(cardBorderStyle)
    val resolvedTitleStyle: StaffTitleStyle get() = StaffTitleStyle.fromId(staffTitleStyle)
    val resolvedPresence: PresenceStyle get() = PresenceStyle.fromId(presenceStyle)

    fun sanitized(forceAdminFlag: Boolean = isAdminIdentity): AdminIdentityStyle = copy(
        isAdminIdentity = forceAdminFlag,
        iconId = VerifiedIconId.fromId(iconId).id,
        iconPrimaryHex = sanitizeHexColor(iconPrimaryHex, DEFAULT_ADMIN_GOLD_HEX),
        iconSecondaryHex = sanitizeHexColor(iconSecondaryHex, "#FFE082"),
        iconContainer = VerifiedContainerStyle.fromId(iconContainer).id,
        iconScale = iconScale.coerceIn(0.80f, 1.40f),
        iconAnimation = VerifiedAnimationStyle.fromId(iconAnimation).id,
        nameColorMode = NameColorMode.fromId(nameColorMode).id,
        namePrimaryHex = sanitizeHexColor(namePrimaryHex, DEFAULT_ADMIN_GOLD_HEX),
        nameSecondaryHex = sanitizeHexColor(nameSecondaryHex, "#FFE082"),
        nameGlowStrength = nameGlowStrength.coerceIn(0f, 1f),
        handleAccentHex = sanitizeOptionalHexColor(handleAccentHex),
        cardBorderStyle = CardBorderStyle.fromId(cardBorderStyle).id,
        cardBorderHex = sanitizeHexColor(cardBorderHex, DEFAULT_ADMIN_GOLD_HEX),
        cardBorderSecondaryHex = sanitizeHexColor(cardBorderSecondaryHex, "#5BD5FF"),
        bannerVeilHex = sanitizeOptionalHexColor(bannerVeilHex),
        bannerVeilAlpha = bannerVeilAlpha.coerceIn(0f, 0.45f),
        commentHeaderAccentHex = sanitizeOptionalHexColor(commentHeaderAccentHex),
        staffTitle = staffTitle.trim().take(20),
        staffTitleStyle = StaffTitleStyle.fromId(staffTitleStyle).id,
        staffTitleHex = sanitizeHexColor(staffTitleHex, DEFAULT_ADMIN_GOLD_HEX),
        presenceStyle = PresenceStyle.fromId(presenceStyle).id,
        presenceColorHex = sanitizeHexColor(presenceColorHex, "#34D399"),
        presenceLabel = presenceLabel.trim().take(16),
    )

    fun toFirestoreMap(): Map<String, Any> {
        val s = sanitized()
        return mapOf(
            "enabled" to s.enabled,
            "isAdminIdentity" to s.isAdminIdentity,
            "iconId" to s.iconId,
            "iconPrimaryHex" to s.iconPrimaryHex,
            "iconSecondaryHex" to s.iconSecondaryHex,
            "iconUseGradient" to s.iconUseGradient,
            "iconContainer" to s.iconContainer,
            "iconScale" to s.iconScale.toDouble(),
            "iconAnimation" to s.iconAnimation,
            "nameColorMode" to s.nameColorMode,
            "namePrimaryHex" to s.namePrimaryHex,
            "nameSecondaryHex" to s.nameSecondaryHex,
            "nameGlowStrength" to s.nameGlowStrength.toDouble(),
            "nameBoldBoost" to s.nameBoldBoost,
            "handleAccentHex" to s.handleAccentHex,
            "handleHighlight" to s.handleHighlight,
            "cardBorderStyle" to s.cardBorderStyle,
            "cardBorderHex" to s.cardBorderHex,
            "cardBorderSecondaryHex" to s.cardBorderSecondaryHex,
            "bannerVeilHex" to s.bannerVeilHex,
            "bannerVeilAlpha" to s.bannerVeilAlpha.toDouble(),
            "commentHeaderAccentHex" to s.commentHeaderAccentHex,
            "staffTitle" to s.staffTitle,
            "staffTitleStyle" to s.staffTitleStyle,
            "staffTitleHex" to s.staffTitleHex,
            "presenceStyle" to s.presenceStyle,
            "presenceColorHex" to s.presenceColorHex,
            "presenceLabel" to s.presenceLabel,
        )
    }

    companion object {
        const val DEFAULT_USER_CYAN_HEX = "#38BDF8"
        const val DEFAULT_ADMIN_GOLD_HEX = "#F5B942"
        private val HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

        fun sanitizeHexColor(raw: String, fallback: String): String {
            val cleaned = raw.trim().uppercase()
            return if (HEX_REGEX.matches(cleaned)) cleaned else fallback
        }

        fun sanitizeOptionalHexColor(raw: String): String {
            val cleaned = raw.trim().uppercase()
            return if (cleaned.isEmpty()) "" else if (HEX_REGEX.matches(cleaned)) cleaned else ""
        }

        fun fromMap(map: Map<String, Any?>?): AdminIdentityStyle {
            if (map.isNullOrEmpty()) return AdminIdentityStyle()
            return AdminIdentityStyle(
                enabled = map["enabled"] as? Boolean ?: false,
                isAdminIdentity = map["isAdminIdentity"] as? Boolean ?: false,
                iconId = map["iconId"] as? String ?: VerifiedIconId.CHECK_SEAL.id,
                iconPrimaryHex = map["iconPrimaryHex"] as? String ?: DEFAULT_ADMIN_GOLD_HEX,
                iconSecondaryHex = map["iconSecondaryHex"] as? String ?: "#FFE082",
                iconUseGradient = map["iconUseGradient"] as? Boolean ?: false,
                iconContainer = map["iconContainer"] as? String ?: VerifiedContainerStyle.NONE.id,
                iconScale = (map["iconScale"] as? Number)?.toFloat() ?: 1.0f,
                iconAnimation = map["iconAnimation"] as? String ?: VerifiedAnimationStyle.STATIC.id,
                nameColorMode = map["nameColorMode"] as? String ?: NameColorMode.DEFAULT.id,
                namePrimaryHex = map["namePrimaryHex"] as? String ?: DEFAULT_ADMIN_GOLD_HEX,
                nameSecondaryHex = map["nameSecondaryHex"] as? String ?: "#FFE082",
                nameGlowStrength = (map["nameGlowStrength"] as? Number)?.toFloat() ?: 0f,
                nameBoldBoost = map["nameBoldBoost"] as? Boolean ?: false,
                handleAccentHex = map["handleAccentHex"] as? String ?: "",
                handleHighlight = map["handleHighlight"] as? Boolean ?: false,
                cardBorderStyle = map["cardBorderStyle"] as? String ?: CardBorderStyle.DEFAULT.id,
                cardBorderHex = map["cardBorderHex"] as? String ?: DEFAULT_ADMIN_GOLD_HEX,
                cardBorderSecondaryHex = map["cardBorderSecondaryHex"] as? String ?: "#5BD5FF",
                bannerVeilHex = map["bannerVeilHex"] as? String ?: "",
                bannerVeilAlpha = (map["bannerVeilAlpha"] as? Number)?.toFloat() ?: 0f,
                commentHeaderAccentHex = map["commentHeaderAccentHex"] as? String ?: "",
                staffTitle = map["staffTitle"] as? String ?: "",
                staffTitleStyle = map["staffTitleStyle"] as? String ?: StaffTitleStyle.SOLID_PILL.id,
                staffTitleHex = map["staffTitleHex"] as? String ?: DEFAULT_ADMIN_GOLD_HEX,
                presenceStyle = map["presenceStyle"] as? String ?: PresenceStyle.OFF.id,
                presenceColorHex = map["presenceColorHex"] as? String ?: "#34D399",
                presenceLabel = map["presenceLabel"] as? String ?: "",
            ).sanitized()
        }
    }
}

data class AdminIdentityPreset(
    val id: String,
    val label: String,
    val style: AdminIdentityStyle,
)

object AdminIdentityCatalog {
    fun registeredUserDefault(): AdminIdentityStyle = AdminIdentityStyle(
        enabled = false,
        isAdminIdentity = false,
        iconId = VerifiedIconId.CHECK_SEAL.id,
        iconPrimaryHex = AdminIdentityStyle.DEFAULT_USER_CYAN_HEX,
        iconSecondaryHex = AdminIdentityStyle.DEFAULT_USER_CYAN_HEX,
        iconUseGradient = false,
        iconContainer = VerifiedContainerStyle.NONE.id,
        iconScale = 1.0f,
        iconAnimation = VerifiedAnimationStyle.STATIC.id,
    )

    fun goldDefault(): AdminIdentityStyle = AdminIdentityStyle(
        enabled = false,
        isAdminIdentity = true,
        iconId = VerifiedIconId.CHECK_SEAL.id,
        iconPrimaryHex = AdminIdentityStyle.DEFAULT_ADMIN_GOLD_HEX,
        iconSecondaryHex = "#FFE082",
        iconUseGradient = false,
        iconContainer = VerifiedContainerStyle.NONE.id,
        iconScale = 1.0f,
        iconAnimation = VerifiedAnimationStyle.STATIC.id,
        cardBorderHex = AdminIdentityStyle.DEFAULT_ADMIN_GOLD_HEX,
        staffTitleHex = AdminIdentityStyle.DEFAULT_ADMIN_GOLD_HEX,
    )

    fun resolveEffective(
        profile: PublicUserProfile?,
        isKnownAdmin: Boolean = false,
    ): AdminIdentityStyle {
        val stored = profile?.adminIdentity
        if (stored != null && stored.enabled) {
            return stored.sanitized(forceAdminFlag = stored.isAdminIdentity || isKnownAdmin)
        }
        return if (stored?.isAdminIdentity == true || isKnownAdmin) {
            goldDefault()
        } else {
            registeredUserDefault()
        }
    }

    val colorSwatches: List<String> = listOf(
        "#F5B942",
        "#FFE082",
        "#38BDF8",
        "#5BD5FF",
        "#A78BFA",
        "#F472B6",
        "#FB7185",
        "#34D399",
        "#2DD4BF",
        "#FB923C",
        "#E2E8F0",
        "#94A3B8",
    )

    val quickStaffTitles: List<String> = listOf(
        "Fundador",
        "Admin",
        "Curador",
        "Moderador",
        "Arquitecto",
        "Editor",
    )

    val presets: List<AdminIdentityPreset> = listOf(
        AdminIdentityPreset(
            id = "oro_real",
            label = "Oro Real",
            style = AdminIdentityStyle(
                enabled = true,
                isAdminIdentity = true,
                iconId = VerifiedIconId.CROWN_CLASSIC.id,
                iconPrimaryHex = "#F5B942",
                iconSecondaryHex = "#FFE082",
                iconUseGradient = true,
                iconContainer = VerifiedContainerStyle.GLOW_HALO.id,
                iconScale = 1.12f,
                iconAnimation = VerifiedAnimationStyle.SHIMMER_SWEEP.id,
                nameColorMode = NameColorMode.GRADIENT.id,
                namePrimaryHex = "#FFE082",
                nameSecondaryHex = "#F59E0B",
                nameGlowStrength = 0.25f,
                nameBoldBoost = true,
                handleAccentHex = "#F5B942",
                handleHighlight = true,
                cardBorderStyle = CardBorderStyle.GOLD_METALLIC.id,
                cardBorderHex = "#F5B942",
                cardBorderSecondaryHex = "#FFE082",
                bannerVeilHex = "#F5B942",
                bannerVeilAlpha = 0.08f,
                commentHeaderAccentHex = "#F5B942",
                staffTitle = "Fundador",
                staffTitleStyle = StaffTitleStyle.METALLIC_OUTLINE.id,
                staffTitleHex = "#F5B942",
                presenceStyle = PresenceStyle.PULSING_DOT.id,
                presenceColorHex = "#F5B942",
                presenceLabel = "Activo",
            ),
        ),
        AdminIdentityPreset(
            id = "obsidiana_glacial",
            label = "Obsidiana Glacial",
            style = AdminIdentityStyle(
                enabled = true,
                isAdminIdentity = true,
                iconId = VerifiedIconId.CHECK_HEX.id,
                iconPrimaryHex = "#5BD5FF",
                iconSecondaryHex = "#A78BFA",
                iconUseGradient = true,
                iconContainer = VerifiedContainerStyle.OUTLINE_RING.id,
                iconScale = 1.08f,
                iconAnimation = VerifiedAnimationStyle.BREATHING_GLOW.id,
                nameColorMode = NameColorMode.GRADIENT.id,
                namePrimaryHex = "#E2E8F0",
                nameSecondaryHex = "#5BD5FF",
                nameGlowStrength = 0.2f,
                nameBoldBoost = true,
                handleAccentHex = "#5BD5FF",
                handleHighlight = false,
                cardBorderStyle = CardBorderStyle.PRISMATIC_GLASS.id,
                cardBorderHex = "#5BD5FF",
                cardBorderSecondaryHex = "#A78BFA",
                bannerVeilHex = "#0EA5E9",
                bannerVeilAlpha = 0.10f,
                commentHeaderAccentHex = "#5BD5FF",
                staffTitle = "Arquitecto",
                staffTitleStyle = StaffTitleStyle.SOLID_PILL.id,
                staffTitleHex = "#5BD5FF",
                presenceStyle = PresenceStyle.PULSING_DOT.id,
                presenceColorHex = "#38BDF8",
            ),
        ),
        AdminIdentityPreset(
            id = "carmesi_imperial",
            label = "Carmesí Imperial",
            style = AdminIdentityStyle(
                enabled = true,
                isAdminIdentity = true,
                iconId = VerifiedIconId.TORII.id,
                iconPrimaryHex = "#FB7185",
                iconSecondaryHex = "#F5B942",
                iconUseGradient = true,
                iconContainer = VerifiedContainerStyle.SOLID_DISC.id,
                iconScale = 1.12f,
                iconAnimation = VerifiedAnimationStyle.DOUBLE_BEAT.id,
                nameColorMode = NameColorMode.GRADIENT.id,
                namePrimaryHex = "#FDA4AF",
                nameSecondaryHex = "#F59E0B",
                nameGlowStrength = 0.3f,
                nameBoldBoost = true,
                handleAccentHex = "#FB7185",
                handleHighlight = true,
                cardBorderStyle = CardBorderStyle.DUAL_GRADIENT.id,
                cardBorderHex = "#FB7185",
                cardBorderSecondaryHex = "#F5B942",
                bannerVeilHex = "#E11D48",
                bannerVeilAlpha = 0.10f,
                commentHeaderAccentHex = "#FB7185",
                staffTitle = "Admin",
                staffTitleStyle = StaffTitleStyle.METALLIC_OUTLINE.id,
                staffTitleHex = "#FB7185",
                presenceStyle = PresenceStyle.SOLID_DOT.id,
                presenceColorHex = "#FB7185",
            ),
        ),
        AdminIdentityPreset(
            id = "aurora_nocturna",
            label = "Aurora Nocturna",
            style = AdminIdentityStyle(
                enabled = true,
                isAdminIdentity = true,
                iconId = VerifiedIconId.NOVA.id,
                iconPrimaryHex = "#A78BFA",
                iconSecondaryHex = "#2DD4BF",
                iconUseGradient = true,
                iconContainer = VerifiedContainerStyle.GLOW_HALO.id,
                iconScale = 1.10f,
                iconAnimation = VerifiedAnimationStyle.SLOW_SPIN.id,
                nameColorMode = NameColorMode.GRADIENT.id,
                namePrimaryHex = "#C4B5FD",
                nameSecondaryHex = "#5EEAD4",
                nameGlowStrength = 0.2f,
                nameBoldBoost = false,
                handleAccentHex = "#2DD4BF",
                cardBorderStyle = CardBorderStyle.SUBTLE_NEON.id,
                cardBorderHex = "#A78BFA",
                cardBorderSecondaryHex = "#2DD4BF",
                bannerVeilHex = "#7C3AED",
                bannerVeilAlpha = 0.08f,
                commentHeaderAccentHex = "#A78BFA",
                staffTitle = "Curador",
                staffTitleStyle = StaffTitleStyle.SOLID_PILL.id,
                staffTitleHex = "#A78BFA",
                presenceStyle = PresenceStyle.PULSING_DOT.id,
                presenceColorHex = "#2DD4BF",
            ),
        ),
        AdminIdentityPreset(
            id = "jade_editorial",
            label = "Jade Editorial",
            style = AdminIdentityStyle(
                enabled = true,
                isAdminIdentity = true,
                iconId = VerifiedIconId.SHIELD_STAR.id,
                iconPrimaryHex = "#34D399",
                iconSecondaryHex = "#A7F3D0",
                iconUseGradient = false,
                iconContainer = VerifiedContainerStyle.PILL_SEAL.id,
                iconScale = 1.05f,
                iconAnimation = VerifiedAnimationStyle.SOFT_PULSE.id,
                nameColorMode = NameColorMode.SOLID.id,
                namePrimaryHex = "#D1FAE5",
                nameSecondaryHex = "#34D399",
                nameGlowStrength = 0.0f,
                nameBoldBoost = true,
                handleAccentHex = "#34D399",
                cardBorderStyle = CardBorderStyle.DOUBLE_LINE.id,
                cardBorderHex = "#34D399",
                cardBorderSecondaryHex = "#10B981",
                bannerVeilHex = "#059669",
                bannerVeilAlpha = 0.06f,
                commentHeaderAccentHex = "#34D399",
                staffTitle = "Moderador",
                staffTitleStyle = StaffTitleStyle.MINIMAL_TEXT.id,
                staffTitleHex = "#34D399",
                presenceStyle = PresenceStyle.SOLID_DOT.id,
                presenceColorHex = "#34D399",
            ),
        ),
        AdminIdentityPreset(
            id = "plata_platino",
            label = "Plata Platino",
            style = AdminIdentityStyle(
                enabled = true,
                isAdminIdentity = true,
                iconId = VerifiedIconId.CHECK_ROSETTE.id,
                iconPrimaryHex = "#E2E8F0",
                iconSecondaryHex = "#94A3B8",
                iconUseGradient = true,
                iconContainer = VerifiedContainerStyle.OUTLINE_RING.id,
                iconScale = 1.06f,
                iconAnimation = VerifiedAnimationStyle.SHIMMER_SWEEP.id,
                nameColorMode = NameColorMode.GRADIENT.id,
                namePrimaryHex = "#F8FAFC",
                nameSecondaryHex = "#94A3B8",
                nameGlowStrength = 0.1f,
                nameBoldBoost = true,
                handleAccentHex = "#CBD5E1",
                cardBorderStyle = CardBorderStyle.DOUBLE_LINE.id,
                cardBorderHex = "#E2E8F0",
                cardBorderSecondaryHex = "#64748B",
                staffTitle = "Editor",
                staffTitleStyle = StaffTitleStyle.METALLIC_OUTLINE.id,
                staffTitleHex = "#E2E8F0",
                presenceStyle = PresenceStyle.OFF.id,
            ),
        ),
    )
}
