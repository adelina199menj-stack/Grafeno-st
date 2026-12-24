package com.example.data.remote.firebase

import androidx.annotation.Keep
import com.example.domain.model.AdminRoleTemplate
import com.example.domain.model.AdminSecurityAlert
import com.example.domain.model.AlertSeverity
import com.example.domain.model.CodeRedemption
import com.example.domain.model.ModerationNoteKind
import com.example.domain.model.ModerationReport
import com.example.domain.model.RedeemCode
import com.example.domain.model.ReportPriority
import com.example.domain.model.ReportReason
import com.example.domain.model.ReportStatus
import com.example.domain.model.ReportType
import com.example.domain.model.SecurityAlertCategory
import com.example.domain.model.StaffRoleLevel
import com.example.domain.model.UserWarningRecord
import com.example.domain.model.WarningSeverity
import com.example.domain.model.normalizeHexColor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ModerationReportDoc(
    val reportId: String = "",
    val reportType: String = ReportType.SUPPORT.name,
    val targetId: String = "",
    val targetLabel: String = "",
    val targetUserId: String = "",
    val episodeKey: String = "",
    val serverName: String = "",
    val reporterId: String = "",
    val reporterHandle: String = "",
    val reason: String = ReportReason.OTHER.name,
    val details: String = "",
    val priority: String = ReportPriority.NORMAL.name,
    val status: String = ReportStatus.OPEN.name,
    val resolutionNote: String = "",
    val resolvedBy: String = "",
    val resolvedAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): ModerationReport = ModerationReport(
        reportId = reportId,
        reportType = ReportType.fromRaw(reportType),
        targetId = targetId,
        targetLabel = targetLabel,
        targetUserId = targetUserId,
        episodeKey = episodeKey,
        serverName = serverName,
        reporterId = reporterId,
        reporterHandle = reporterHandle,
        reason = ReportReason.fromRaw(reason),
        details = details,
        priority = ReportPriority.fromRaw(priority),
        status = ReportStatus.fromRaw(status),
        resolutionNote = resolutionNote,
        resolvedBy = resolvedBy,
        resolvedAtMs = resolvedAtMs,
        createdAtMs = createdAtMs,
    )

    fun toCreateMap(): Map<String, Any> {
        val nowMs = System.currentTimeMillis()
        val map = mutableMapOf<String, Any>(
            "reportId" to sanitizeFirestoreDocId(reportId),
            "reportType" to ReportType.fromRaw(reportType).name,
            "targetId" to targetId.trim().take(180).ifBlank { "general" },
            "reporterId" to reporterId.trim().take(128),
            "reason" to ReportReason.fromRaw(reason).name,
            "details" to details.trim().take(500),
            "priority" to ReportPriority.fromRaw(priority).name,
            "status" to ReportStatus.OPEN.name,
            "createdAtMs" to if (createdAtMs > 0L) minOf(createdAtMs, nowMs) else nowMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (targetLabel.isNotBlank()) map["targetLabel"] = targetLabel.trim().take(120)
        if (targetUserId.isNotBlank()) map["targetUserId"] = targetUserId.trim().take(128)
        if (episodeKey.isNotBlank()) map["episodeKey"] = episodeKey.trim().take(180)
        if (serverName.isNotBlank()) map["serverName"] = serverName.trim().take(80)
        if (reporterHandle.isNotBlank()) map["reporterHandle"] = reporterHandle.trim().take(40)
        return map
    }
}

@Keep
@IgnoreExtraProperties
data class AdminRoleTemplateDoc(
    val templateId: String = "",
    val name: String = "",
    val description: String = "",
    val accentColorHex: String = "#33C9FF",
    val roleLevel: Long = StaffRoleLevel.MODERATOR.level.toLong(),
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): AdminRoleTemplate = AdminRoleTemplate(
        templateId = templateId,
        name = name,
        description = description,
        accentColorHex = normalizeHexColor(accentColorHex, "#33C9FF"),
        roleLevel = StaffRoleLevel.normalizeDelegated(roleLevel.toInt()),
        canManageCatalog = canManageCatalog,
        canManageEvents = canManageEvents,
        canManageEconomy = canManageEconomy,
        canGrantRewards = canGrantRewards,
        canModerateUsers = canModerateUsers,
        canManageReports = canManageReports,
        canCustomizeIdentity = canCustomizeIdentity,
        canViewAuditLogs = canViewAuditLogs,
        updatedBy = updatedBy,
        updatedAtMs = updatedAtMs,
    )

    fun toWriteMap(actorEmail: String, isCreate: Boolean): Map<String, Any> {
        val cleanName = name.trim().ifBlank { "Plantilla" }.let { if (it.length < 2) it.padEnd(2, '_') else it.take(40) }
        val map = mutableMapOf<String, Any>(
            "templateId" to sanitizeFirestoreDocId(templateId),
            "name" to cleanName,
            "description" to description.trim().take(160),
            "accentColorHex" to normalizeHexColor(accentColorHex, "#33C9FF"),
            "roleLevel" to StaffRoleLevel.normalizeDelegated(roleLevel.toInt()).toLong(),
            "canManageCatalog" to canManageCatalog,
            "canManageEvents" to canManageEvents,
            "canManageEconomy" to canManageEconomy,
            "canGrantRewards" to canGrantRewards,
            "canModerateUsers" to canModerateUsers,
            "canManageReports" to canManageReports,
            "canCustomizeIdentity" to canCustomizeIdentity,
            "canViewAuditLogs" to canViewAuditLogs,
            "updatedBy" to actorEmail.take(128),
            "updatedAtMs" to System.currentTimeMillis(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (isCreate) map["createdAt"] = FieldValue.serverTimestamp()
        return map
    }

    companion object {
        fun fromDomain(template: AdminRoleTemplate, docId: String, actorEmail: String): AdminRoleTemplateDoc =
            AdminRoleTemplateDoc(
                templateId = docId,
                name = template.name,
                description = template.description,
                accentColorHex = template.accentColorHex,
                roleLevel = StaffRoleLevel.normalizeDelegated(template.roleLevel).toLong(),
                canManageCatalog = template.canManageCatalog,
                canManageEvents = template.canManageEvents,
                canManageEconomy = template.canManageEconomy,
                canGrantRewards = template.canGrantRewards,
                canModerateUsers = template.canModerateUsers,
                canManageReports = template.canManageReports,
                canCustomizeIdentity = template.canCustomizeIdentity,
                canViewAuditLogs = template.canViewAuditLogs,
                updatedBy = actorEmail.take(128),
                updatedAtMs = System.currentTimeMillis(),
            )
    }
}

@Keep
@IgnoreExtraProperties
data class UserWarningDoc(
    val warningId: String = "",
    val targetUserId: String = "",
    val kind: String = ModerationNoteKind.WARNING.name,
    val severity: String = WarningSeverity.NORMAL.name,
    val message: String = "",
    val createdBy: String = "",
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): UserWarningRecord = UserWarningRecord(
        warningId = warningId,
        targetUserId = targetUserId,
        kind = ModerationNoteKind.fromRaw(kind),
        severity = WarningSeverity.fromRaw(severity),
        message = message,
        createdBy = createdBy,
        active = active,
        createdAtMs = createdAtMs,
    )

    fun toCreateMap(actorEmail: String): Map<String, Any> {
        val nowMs = System.currentTimeMillis()
        val cleanMsg = message.trim().let { if (it.length < 2) "Nota de moderación" else it.take(400) }
        return mapOf(
            "warningId" to sanitizeFirestoreDocId(warningId),
            "targetUserId" to targetUserId.trim().take(128),
            "kind" to ModerationNoteKind.fromRaw(kind).name,
            "severity" to WarningSeverity.fromRaw(severity).name,
            "message" to cleanMsg,
            "createdBy" to actorEmail.take(128),
            "active" to true,
            "createdAtMs" to nowMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class RedeemCodeDoc(
    val code: String = "",
    val label: String = "",
    val bonusPoints: Long = 0L,
    val itemIds: List<String> = emptyList(),
    val maxUses: Long = 0L,
    val usedCount: Long = 0L,
    val expiresAtMs: Long = 0L,
    val active: Boolean = true,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): RedeemCode = RedeemCode(
        code = code,
        label = label,
        bonusPoints = bonusPoints.toInt().coerceIn(0, 100_000),
        itemIds = itemIds.filter { it.isNotBlank() }.take(20),
        maxUses = maxUses.toInt().coerceIn(0, 1_000_000),
        usedCount = usedCount.toInt().coerceIn(0, 1_000_000),
        expiresAtMs = expiresAtMs.coerceAtLeast(0L),
        active = active,
        createdBy = createdBy,
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(actorEmail: String): Map<String, Any> {
        val cleanCode = normalizeRedeemCode(code)
        val cleanLabel = label.trim().ifBlank { cleanCode }.let { if (it.length < 2) it.padEnd(2, '_') else it.take(80) }
        return mapOf(
            "code" to cleanCode,
            "label" to cleanLabel,
            "bonusPoints" to bonusPoints.coerceIn(0L, 100_000L),
            "itemIds" to itemIds.filter { it.isNotBlank() }.distinct().take(20),
            "maxUses" to maxUses.coerceIn(0L, 1_000_000L),
            "usedCount" to 0L,
            "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
            "active" to active,
            "createdBy" to actorEmail.take(128),
            "updatedAtMs" to System.currentTimeMillis(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    fun toUpdateMap(): Map<String, Any> {
        val cleanLabel = label.trim().ifBlank { code }.let { if (it.length < 2) it.padEnd(2, '_') else it.take(80) }
        return mapOf(
            "label" to cleanLabel,
            "bonusPoints" to bonusPoints.coerceIn(0L, 100_000L),
            "itemIds" to itemIds.filter { it.isNotBlank() }.distinct().take(20),
            "maxUses" to maxUses.coerceIn(0L, 1_000_000L),
            "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
            "active" to active,
            "updatedAtMs" to System.currentTimeMillis(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}

fun normalizeRedeemCode(raw: String): String =
    raw.trim()
        .uppercase()
        .replace(Regex("[^A-Z0-9_\\-]"), "")
        .take(32)

@Keep
@IgnoreExtraProperties
data class CodeRedemptionDoc(
    val redemptionId: String = "",
    val code: String = "",
    val userId: String = "",
    val userHandle: String = "",
    val bonusPoints: Long = 0L,
    val itemIds: List<String> = emptyList(),
    val redeemedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): CodeRedemption = CodeRedemption(
        redemptionId = redemptionId,
        code = code,
        userId = userId,
        userHandle = userHandle,
        bonusPoints = bonusPoints.toInt().coerceIn(0, 100_000),
        itemIds = itemIds.filter { it.isNotBlank() }.take(20),
        redeemedAtMs = redeemedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class AdminSecurityAlertDoc(
    val alertId: String = "",
    val category: String = SecurityAlertCategory.SENSITIVE_ACTION.name,
    val severity: String = AlertSeverity.INFO.name,
    val title: String = "",
    val summary: String = "",
    val actorUid: String = "",
    val targetId: String = "",
    val acknowledged: Boolean = false,
    val acknowledgedBy: String = "",
    val acknowledgedAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): AdminSecurityAlert = AdminSecurityAlert(
        alertId = alertId,
        category = SecurityAlertCategory.fromRaw(category),
        severity = AlertSeverity.fromRaw(severity),
        title = title,
        summary = summary,
        actorUid = actorUid,
        targetId = targetId,
        acknowledged = acknowledged,
        acknowledgedBy = acknowledgedBy,
        acknowledgedAtMs = acknowledgedAtMs,
        createdAtMs = createdAtMs,
    )

    fun toCreateMap(): Map<String, Any> {
        val nowMs = System.currentTimeMillis()
        val map = mutableMapOf<String, Any>(
            "alertId" to sanitizeFirestoreDocId(alertId),
            "category" to SecurityAlertCategory.fromRaw(category).name,
            "severity" to AlertSeverity.fromRaw(severity).name,
            "title" to title.trim().ifBlank { "Alerta de seguridad" }.take(80),
            "summary" to summary.trim().take(280),
            "actorUid" to actorUid.take(128),
            "acknowledged" to false,
            "createdAtMs" to nowMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (targetId.isNotBlank()) map["targetId"] = targetId.trim().take(128)
        return map
    }
}
