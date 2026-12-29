package com.privacywatchdog.app.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.privacywatchdog.app.ai.GeminiSecurityAgent
import com.privacywatchdog.app.data.ActionStatus
import com.privacywatchdog.app.data.DetectedViolation
import com.privacywatchdog.app.data.EnforcementTier
import com.privacywatchdog.app.data.SecurityIncidentEntity
import com.privacywatchdog.app.data.SettingsRepository
import com.privacywatchdog.app.data.WatchdogDao
import com.privacywatchdog.app.data.WhitelistEntity
import com.privacywatchdog.app.service.NotificationHelper

/**
 * Play-Store-safe, zero-friction 2-tier enforcement policy:
 *  - Tier 1 (Silent Log): record quietly with built-in risk scoring.
 *  - Tier 2 (Smart Alert & 1-Tap Action — Default): send a plain-English alert
 *    with a 1-tap "Manage App" button opening App Info.
 */
class EnforcementEngine(
    private val context: Context,
    private val dao: WatchdogDao,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
    private val geminiAgent: GeminiSecurityAgent
) {

    suspend fun handleViolation(violation: DetectedViolation): SecurityIncidentEntity? {
        val pkg = violation.packageName
        if (!SAFE_PACKAGE_REGEX.matches(pkg)) return null
        if (SafetyBlocklist.isProtected(context, pkg)) return null
        if (dao.isWhitelisted(pkg)) return null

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

        val initialRisk = geminiAgent.offlineAnalyze(draft)
        val seeded = draft.copy(
            riskLevel = initialRisk.riskLevel,
            aiExplanation = initialRisk.explanation,
            aiRecommendation = initialRisk.recommendation,
            analyzedBy = initialRisk.analyzedBy
        )

        val saved = when (tier) {
            EnforcementTier.SILENT_LOG -> {
                val id = dao.insertIncident(seeded.copy(actionTaken = ActionStatus.LOGGED_ONLY))
                seeded.copy(id = id, actionTaken = ActionStatus.LOGGED_ONLY)
            }

            EnforcementTier.SMART_ALERT -> {
                val entity = seeded.copy(actionTaken = ActionStatus.ALERTED)
                val id = dao.insertIncident(entity)
                val persisted = entity.copy(id = id)
                notificationHelper.showSmartAlert(persisted)
                persisted
            }
        }

        // Optional enrichment if the user configured a Gemini API key under Advanced Settings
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

    fun openAppSettings(packageName: String): Boolean {
        if (!SAFE_PACKAGE_REGEX.matches(packageName)) return false
        return runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    suspend fun dismissIncident(incidentId: Long) {
        val incident = dao.getIncidentById(incidentId) ?: return
        dao.updateIncidentAction(incident.id, ActionStatus.DISMISSED, false)
        notificationHelper.cancelAlert(incident.id)
    }

    suspend fun whitelistApp(packageName: String, appName: String, incidentId: Long? = null) {
        if (!SAFE_PACKAGE_REGEX.matches(packageName)) return
        dao.addToWhitelist(WhitelistEntity(packageName, appName))
        dao.clearRestrictedFlag(packageName)
        if (incidentId != null) {
            val incident = dao.getIncidentById(incidentId)
            if (incident != null) {
                dao.updateIncidentAction(incident.id, ActionStatus.WHITELISTED, false)
                notificationHelper.cancelAlert(incident.id)
            }
        }
    }

    companion object {
        const val ALERT_COOLDOWN_MS = 15L * 60L * 1000L
        private val SAFE_PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")
    }
}
