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
import com.privacywatchdog.app.service.WatchdogAccessibilityService

/**
 * Standalone 3-tier enforcement engine (no Shizuku / no root):
 *  - Tier 1 (Log Only): record incident + Gemini/offline risk assessment.
 *  - Tier 2 (Auto-Stop via Accessibility): open App Info and click Force Stop -> OK
 *    via the Settings-only AccessibilityService. Gracefully falls back to Tier 3 if disabled.
 *  - Tier 3 (Alert & 1-Tap Action — Default): mark PENDING_APPROVAL and post notification
 *    with a 1-tap "Open App Settings" button.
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

        // DB-backed 15-minute cooldown prevents duplicate alerts & Gemini API calls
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
            EnforcementTier.LOG_ONLY -> {
                val id = dao.insertIncident(seeded.copy(actionTaken = ActionStatus.LOGGED_ONLY))
                seeded.copy(id = id, actionTaken = ActionStatus.LOGGED_ONLY)
            }

            EnforcementTier.AUTO_STOP -> {
                if (WatchdogAccessibilityService.isEnabled(context)) {
                    val entity = seeded.copy(
                        actionTaken = ActionStatus.AUTO_STOPPED,
                        isRestricted = true
                    )
                    val id = dao.insertIncident(entity)
                    val persisted = entity.copy(id = id)
                    val triggered = WatchdogAccessibilityService.requestForceStop(
                        context = context,
                        packageName = pkg
                    )
                    if (triggered) {
                        notificationHelper.showAutoStoppedAlert(persisted)
                        persisted
                    } else {
                        dao.updateIncidentAction(id, ActionStatus.PENDING_APPROVAL, false)
                        val fallback = persisted.copy(actionTaken = ActionStatus.PENDING_APPROVAL, isRestricted = false)
                        notificationHelper.showOneTapActionAlert(fallback)
                        fallback
                    }
                } else {
                    // Graceful fallback to Tier 3 if Accessibility Auto-Stop is disabled
                    val entity = seeded.copy(
                        actionTaken = ActionStatus.PENDING_APPROVAL,
                        isRestricted = false
                    )
                    val id = dao.insertIncident(entity)
                    val persisted = entity.copy(id = id)
                    notificationHelper.showOneTapActionAlert(persisted)
                    persisted
                }
            }

            EnforcementTier.ALERT_AND_ACTION -> {
                val entity = seeded.copy(
                    actionTaken = ActionStatus.PENDING_APPROVAL,
                    isRestricted = false
                )
                val id = dao.insertIncident(entity)
                val persisted = entity.copy(id = id)
                notificationHelper.showOneTapActionAlert(persisted)
                persisted
            }
        }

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

    suspend fun autoStopIncident(incidentId: Long): Boolean {
        val incident = dao.getIncidentById(incidentId) ?: return false
        if (!SAFE_PACKAGE_REGEX.matches(incident.packageName)) return false
        if (SafetyBlocklist.isProtected(context, incident.packageName)) return false

        val started = WatchdogAccessibilityService.requestForceStop(
            context = context,
            packageName = incident.packageName
        )
        if (started) {
            dao.updateIncidentAction(incident.id, ActionStatus.AUTO_STOPPED, true)
            notificationHelper.cancelAlert(incident.id)
        }
        return started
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
        dao.updateIncidentAction(incident.id, ActionStatus.DISMISSED, incident.isRestricted)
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
