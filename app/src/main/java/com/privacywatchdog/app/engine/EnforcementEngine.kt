package com.privacywatchdog.app.engine

import android.content.Context
import com.privacywatchdog.app.ai.GeminiSecurityAgent
import com.privacywatchdog.app.data.ActionStatus
import com.privacywatchdog.app.data.DetectedViolation
import com.privacywatchdog.app.data.EnforcementTier
import com.privacywatchdog.app.data.SecurityIncidentEntity
import com.privacywatchdog.app.data.SensorType
import com.privacywatchdog.app.data.SettingsRepository
import com.privacywatchdog.app.data.WatchdogDao
import com.privacywatchdog.app.data.WhitelistEntity
import com.privacywatchdog.app.service.NotificationHelper
import com.privacywatchdog.app.shizuku.ShizukuExecutor

/**
 * Applies Tier 1 / 2 / 3 enforcement policy strictly respecting SafetyBlocklist and allowlisted Shizuku operations.
 */
class EnforcementEngine(
    private val context: Context,
    private val dao: WatchdogDao,
    private val settingsRepository: SettingsRepository,
    private val shizukuExecutor: ShizukuExecutor,
    private val notificationHelper: NotificationHelper,
    private val geminiAgent: GeminiSecurityAgent
) {

    suspend fun handleViolation(violation: DetectedViolation): SecurityIncidentEntity? {
        val pkg = violation.packageName
        if (!shizukuExecutor.isSafePackageName(pkg)) return null
        if (SafetyBlocklist.isProtected(context, pkg)) return null
        if (dao.isWhitelisted(pkg)) return null

        // DB-backed 15-minute cooldown prevents duplicate alerts & Gemini calls across restarts/manual scans
        val cooldownSinceMs = violation.timestampMs - ALERT_COOLDOWN_MS
        if (dao.countRecentDuplicate(pkg, violation.sensorType, cooldownSinceMs) > 0) {
            return null
        }

        val tier = EnforcementTier.fromInt(settingsRepository.settings.value.defaultEnforcementTier)
        val draft = SecurityIncidentEntity(
            packageName = pkg,
            appName = violation.appName,
            sensorType = violation.sensorType,
            timestampMs = violation.timestampMs,
            durationSeconds = violation.durationSeconds,
            enforcementTier = tier.value,
            actionTaken = ActionStatus.LOGGED_ONLY,
            isRestricted = false
        )

        // Instant deterministic offline assessment so enforcement never waits on network
        val initialRisk = geminiAgent.offlineAnalyze(draft)
        val seeded = draft.copy(
            riskLevel = initialRisk.riskLevel,
            aiExplanation = initialRisk.explanation,
            aiRecommendation = initialRisk.recommendation,
            analyzedBy = initialRisk.analyzedBy
        )

        val saved = when (tier) {
            EnforcementTier.LOG_ONLY -> {
                val id = dao.insertIncident(seeded.copy(actionTaken = ActionStatus.LOGGED_ONLY))
                seeded.copy(id = id, actionTaken = ActionStatus.LOGGED_ONLY)
            }

            EnforcementTier.AUTO_RESTRICT -> {
                val restricted = restrictPackage(pkg, violation.sensorType)
                val entity = seeded.copy(
                    actionTaken = if (restricted) ActionStatus.RESTRICTED else ActionStatus.LOGGED_ONLY,
                    isRestricted = restricted
                )
                val id = dao.insertIncident(entity)
                val persisted = entity.copy(id = id)
                if (restricted) {
                    notificationHelper.showRestrictedAlert(persisted)
                }
                persisted
            }

            EnforcementTier.REQUIRE_APPROVAL -> {
                val entity = seeded.copy(
                    actionTaken = ActionStatus.PENDING_APPROVAL,
                    isRestricted = false
                )
                val id = dao.insertIncident(entity)
                val persisted = entity.copy(id = id)
                notificationHelper.showApprovalAlert(persisted)
                persisted
            }
        }

        // Enrich with Gemini AI when an API key is configured
        if (settingsRepository.settings.value.hasGeminiApiKey) {
            val aiResult = geminiAgent.analyzeIncident(saved)
            dao.updateRiskAssessment(
                id = saved.id,
                riskLevel = aiResult.riskLevel,
                explanation = aiResult.explanation,
                recommendation = aiResult.recommendation,
                analyzedBy = aiResult.analyzedBy
            )
            return saved.copy(
                riskLevel = aiResult.riskLevel,
                aiExplanation = aiResult.explanation,
                aiRecommendation = aiResult.recommendation,
                analyzedBy = aiResult.analyzedBy
            )
        }

        return saved
    }

    suspend fun approveRestriction(incidentId: Long): Boolean {
        val incident = dao.getIncidentById(incidentId) ?: return false
        if (SafetyBlocklist.isProtected(context, incident.packageName)) return false

        val ok = restrictPackage(incident.packageName, incident.sensorType)
        if (ok) {
            dao.updateIncidentAction(incident.id, ActionStatus.APPROVED_RESTRICTED, true)
            notificationHelper.cancelAlert(incident.id)
        }
        return ok
    }

    suspend fun undoRestriction(incidentId: Long, alsoWhitelist: Boolean): Boolean {
        val incident = dao.getIncidentById(incidentId) ?: return false
        val ok = restorePackage(incident.packageName, incident.sensorType)
        if (alsoWhitelist) {
            dao.addToWhitelist(WhitelistEntity(incident.packageName, incident.appName))
        }
        dao.clearRestrictedFlag(incident.packageName)
        dao.updateIncidentAction(
            id = incident.id,
            actionTaken = if (alsoWhitelist) ActionStatus.WHITELISTED else ActionStatus.UNDONE,
            isRestricted = false
        )
        notificationHelper.cancelAlert(incident.id)
        return ok
    }

    suspend fun dismissIncident(incidentId: Long) {
        val incident = dao.getIncidentById(incidentId) ?: return
        dao.updateIncidentAction(incident.id, ActionStatus.DISMISSED, incident.isRestricted)
        notificationHelper.cancelAlert(incident.id)
    }

    suspend fun whitelistApp(packageName: String, appName: String, incidentId: Long? = null) {
        if (!shizukuExecutor.isSafePackageName(packageName)) return
        dao.addToWhitelist(WhitelistEntity(packageName, appName))
        dao.clearRestrictedFlag(packageName)
        if (incidentId != null) {
            val incident = dao.getIncidentById(incidentId)
            if (incident != null) {
                restorePackage(packageName, incident.sensorType)
                dao.updateIncidentAction(incident.id, ActionStatus.WHITELISTED, false)
                notificationHelper.cancelAlert(incident.id)
            }
        }
    }

    private suspend fun restrictPackage(packageName: String, sensorType: String): Boolean {
        if (!shizukuExecutor.isSafePackageName(packageName) || SafetyBlocklist.isProtected(context, packageName)) {
            return false
        }
        var anyOk = false
        if (sensorType in SensorType.monitoredOps) {
            anyOk = shizukuExecutor.setAppOpMode(packageName, sensorType, "ignore").isSuccess || anyOk
        }
        anyOk = shizukuExecutor.setStandbyBucket(packageName, "restricted").isSuccess || anyOk
        return anyOk
    }

    private suspend fun restorePackage(packageName: String, sensorType: String): Boolean {
        if (!shizukuExecutor.isSafePackageName(packageName)) return false
        var anyOk = false
        if (sensorType in SensorType.monitoredOps) {
            anyOk = shizukuExecutor.setAppOpMode(packageName, sensorType, "default").isSuccess || anyOk
        }
        anyOk = shizukuExecutor.setStandbyBucket(packageName, "active").isSuccess || anyOk
        return anyOk
    }

    companion object {
        const val ALERT_COOLDOWN_MS = 15L * 60L * 1000L
    }
}
