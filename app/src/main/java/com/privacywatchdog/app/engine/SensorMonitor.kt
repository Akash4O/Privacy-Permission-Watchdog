package com.privacywatchdog.app.engine

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.privacywatchdog.app.data.DetectedViolation
import com.privacywatchdog.app.data.SensorType
import com.privacywatchdog.app.data.WatchdogDao
import java.util.concurrent.ConcurrentHashMap

/**
 * 100% standalone privacy monitor using ONLY standard Android APIs:
 *  1. `UsageStatsManager` for unexpected background & screen-off activity.
 *  2. `PackageManager` for auditing high-risk granted permissions
 *     (`CAMERA`, `RECORD_AUDIO`, `ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`).
 *
 * Minimal metadata only — never reads notification text, messages, or screen content.
 */
class SensorMonitor(
    private val context: Context,
    private val dao: WatchdogDao
) {

    private val alertCooldowns = ConcurrentHashMap<String, Long>()

    suspend fun scanOnce(
        isScreenOn: Boolean,
        wakeUpThresholdMinutes: Int,
        includePermissionAudit: Boolean = false
    ): List<DetectedViolation> {
        val now = System.currentTimeMillis()
        val whitelisted = dao.getWhitelistedPackages().toSet()
        val violations = mutableListOf<DetectedViolation>()

        // 1. Background & screen-off activity detection via UsageStatsManager
        violations += scanUsageActivity(
            now = now,
            isScreenOn = isScreenOn,
            wakeUpThresholdMinutes = wakeUpThresholdMinutes,
            whitelisted = whitelisted
        )

        // 2. High-risk permission audit via PackageManager (manual scan or periodic screen-on pass)
        if (includePermissionAudit) {
            violations += auditHighRiskPermissions(now = now, whitelisted = whitelisted)
        }

        return violations
    }

    private fun scanUsageActivity(
        now: Long,
        isScreenOn: Boolean,
        wakeUpThresholdMinutes: Int,
        whitelisted: Set<String>
    ): List<DetectedViolation> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()

        val lookbackMs = 6L * 60L * 60L * 1000L
        val events = runCatching { usm.queryEvents(now - lookbackMs, now) }.getOrNull()
            ?: return emptyList()

        val thresholdMs = wakeUpThresholdMinutes * 60_000L
        val event = UsageEvents.Event()
        var latestFgPkg: String? = null
        var latestFgTime = 0L

        val lastResumed = mutableMapOf<String, Long>()
        val lastStopped = mutableMapOf<String, Long>()
        val activeBgServiceStart = mutableMapOf<String, Long>()
        val screenOffActivity = mutableSetOf<String>()
        var screenInteractive = isScreenOn

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue

            when (event.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> screenInteractive = true
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> screenInteractive = false
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    lastResumed[pkg] = event.timeStamp
                    if (screenInteractive && event.timeStamp >= latestFgTime) {
                        latestFgTime = event.timeStamp
                        latestFgPkg = pkg
                    }
                    if (!screenInteractive && (now - event.timeStamp) <= SCREEN_OFF_RECENT_WINDOW_MS) {
                        screenOffActivity.add(pkg)
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    lastStopped[pkg] = event.timeStamp
                }
                UsageEvents.Event.FOREGROUND_SERVICE_START -> {
                    activeBgServiceStart[pkg] = event.timeStamp
                    if (!screenInteractive && (now - event.timeStamp) <= SCREEN_OFF_RECENT_WINDOW_MS) {
                        screenOffActivity.add(pkg)
                    }
                }
                UsageEvents.Event.FOREGROUND_SERVICE_STOP -> {
                    activeBgServiceStart.remove(pkg)
                }
            }
        }

        val candidates = mutableSetOf<String>()
        candidates.addAll(screenOffActivity)
        candidates.addAll(activeBgServiceStart.keys)

        // Also check UsageStats for apps with recent usage while screen is off
        val statsMap = runCatching {
            usm.queryAndAggregateUsageStats(now - lookbackMs, now)
        }.getOrDefault(emptyMap())

        val violations = mutableListOf<DetectedViolation>()
        for (pkg in candidates) {
            if (isScreenOn && pkg == latestFgPkg) continue
            if (pkg in whitelisted) continue
            if (SafetyBlocklist.isProtected(context, pkg)) continue
            if (!isUserApp(pkg)) continue

            val fgsStart = activeBgServiceStart[pkg]
            val stoppedAt = lastStopped[pkg] ?: 0L
            val resumedAt = lastResumed[pkg] ?: 0L
            val wasScreenOff = pkg in screenOffActivity

            val durationMs = when {
                fgsStart != null && fgsStart >= stoppedAt -> now - fgsStart
                stoppedAt > resumedAt -> now - stoppedAt
                else -> statsMap[pkg]?.totalTimeInForeground ?: 0L
            }.coerceAtLeast(0L)

            val exceededThreshold = fgsStart != null && durationMs >= thresholdMs
            if (!wasScreenOff && !exceededThreshold) continue

            // Attribute to the highest-risk granted dangerous permission if held, else BG_WAKEUP
            val grantedSensors = getGrantedHighRiskSensors(pkg)
            val sensorType = pickHighestRiskSensor(grantedSensors) ?: SensorType.BG_WAKEUP

            if (!shouldEmit(pkg, sensorType, now)) continue

            violations.add(
                DetectedViolation(
                    packageName = pkg,
                    appName = resolveAppLabel(pkg),
                    sensorType = sensorType,
                    timestampMs = now,
                    durationSeconds = (durationMs / 1000L).toInt().coerceAtLeast(1)
                )
            )
        }
        return violations
    }

    fun auditHighRiskPermissions(
        now: Long = System.currentTimeMillis(),
        whitelisted: Set<String>
    ): List<DetectedViolation> {
        val pm = context.packageManager
        val violations = mutableListOf<DetectedViolation>()

        val apps = runCatching {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
        }.getOrDefault(emptyList())

        for (info in apps) {
            val pkg = info.packageName
            if ((info.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
            if (pkg in whitelisted) continue
            if (SafetyBlocklist.isProtected(context, pkg)) continue

            val appName = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(pkg)
            val granted = getGrantedHighRiskSensors(pkg)
            if (granted.isEmpty()) continue

            val unusual = isSuspiciousCategory(pkg, appName)
            val hasBackgroundLoc = SensorType.BACKGROUND_LOCATION in granted

            val flaggedSensor = when {
                hasBackgroundLoc && unusual -> SensorType.BACKGROUND_LOCATION
                unusual && SensorType.RECORD_AUDIO in granted -> SensorType.RECORD_AUDIO
                unusual && SensorType.CAMERA in granted -> SensorType.CAMERA
                unusual && SensorType.FINE_LOCATION in granted -> SensorType.FINE_LOCATION
                hasBackgroundLoc -> SensorType.BACKGROUND_LOCATION
                else -> null
            } ?: continue

            if (!shouldEmit(pkg, flaggedSensor, now)) continue

            violations.add(
                DetectedViolation(
                    packageName = pkg,
                    appName = appName,
                    sensorType = flaggedSensor,
                    timestampMs = now,
                    durationSeconds = 0
                )
            )
        }
        return violations
    }

    private fun getGrantedHighRiskSensors(packageName: String): List<String> {
        val pm = context.packageManager
        return SensorType.dangerousPermissions.entries
            .filter { (permission, _) ->
                runCatching {
                    pm.checkPermission(permission, packageName) == PackageManager.PERMISSION_GRANTED
                }.getOrDefault(false)
            }
            .map { it.value }
    }

    private fun pickHighestRiskSensor(sensors: List<String>): String? = when {
        SensorType.RECORD_AUDIO in sensors -> SensorType.RECORD_AUDIO
        SensorType.CAMERA in sensors -> SensorType.CAMERA
        SensorType.BACKGROUND_LOCATION in sensors -> SensorType.BACKGROUND_LOCATION
        SensorType.FINE_LOCATION in sensors -> SensorType.FINE_LOCATION
        else -> null
    }

    private fun isSuspiciousCategory(packageName: String, appName: String): Boolean {
        val haystack = "$packageName $appName".lowercase()
        return UNUSUAL_PERMISSION_KEYWORDS.any { it in haystack }
    }

    private fun isUserApp(packageName: String): Boolean {
        return runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0
        }.getOrDefault(false)
    }

    private fun shouldEmit(pkg: String, sensorType: String, now: Long): Boolean {
        val key = "$pkg::$sensorType"
        val last = alertCooldowns[key] ?: 0L
        if (now - last < COOLDOWN_MS) return false
        alertCooldowns[key] = now
        return true
    }

    private fun resolveAppLabel(packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    companion object {
        private const val COOLDOWN_MS = 15L * 60L * 1000L
        private const val SCREEN_OFF_RECENT_WINDOW_MS = 10L * 60L * 1000L

        private val UNUSUAL_PERMISSION_KEYWORDS = listOf(
            "flashlight", "torch", "calculator", "calc", "wallpaper", "cleaner",
            "booster", "compass", "game", "puzzle", "ludo", "clock", "notes", "keyboard"
        )
    }
}
