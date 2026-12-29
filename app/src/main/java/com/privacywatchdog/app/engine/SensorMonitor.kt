package com.privacywatchdog.app.engine

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import com.privacywatchdog.app.data.DetectedViolation
import com.privacywatchdog.app.data.SensorType
import com.privacywatchdog.app.data.WatchdogDao
import com.privacywatchdog.app.shizuku.ShizukuExecutor
import java.util.concurrent.ConcurrentHashMap

/**
 * Monitors minimal metadata only (`package_name`, `app_name`, `sensor_type`, `timestamp`, `duration`)
 * using ONLY allowlisted Shizuku queries and Android `UsageStatsManager`.
 */
class SensorMonitor(
    private val context: Context,
    private val dao: WatchdogDao,
    private val shizukuExecutor: ShizukuExecutor
) {

    private val alertCooldowns = ConcurrentHashMap<String, Long>()

    suspend fun scanOnce(
        wakeUpThresholdMinutes: Int,
        recentWindowMs: Long
    ): List<DetectedViolation> {
        val now = System.currentTimeMillis()
        val whitelisted = dao.getWhitelistedPackages().toSet()
        val foregroundPkg = resolveForegroundPackage(now)
        val violations = mutableListOf<DetectedViolation>()

        // 1. Background sensor access via allowlisted `dumpsys appops --op <OP>`
        for (op in SensorType.monitoredOps) {
            val res = shizukuExecutor.dumpsysAppOps(op)
            if (!res.isSuccess || res.stdout.isBlank()) continue

            val hits = parseAppOpsDump(res.stdout, op, recentWindowMs)
            for (hit in hits) {
                val pkg = hit.packageName
                if (pkg == foregroundPkg) continue
                if (pkg in whitelisted) continue
                if (SafetyBlocklist.isProtected(context, pkg)) continue
                if (!shouldEmitAlert(pkg, op, now, SENSOR_COOLDOWN_MS)) continue

                violations.add(
                    DetectedViolation(
                        packageName = pkg,
                        appName = resolveAppLabel(pkg),
                        sensorType = op,
                        timestampMs = now,
                        durationSeconds = hit.durationSeconds
                    )
                )
            }
        }

        // 2. Excessive background wake-ups via `UsageStatsManager` + `dumpsys activity processes`
        val thresholdMs = wakeUpThresholdMinutes * 60_000L
        val lastLeftFg = queryLastForegroundTimestamps(now, lookbackMs = 6L * 60 * 60 * 1000L)
        if (lastLeftFg.isNotEmpty()) {
            val procRes = shizukuExecutor.dumpsysActivityProcesses()
            if (procRes.isSuccess && procRes.stdout.isNotBlank()) {
                val activeBgPkgs = parseActiveBackgroundProcesses(procRes.stdout)
                for (pkg in activeBgPkgs) {
                    if (pkg == foregroundPkg) continue
                    if (pkg in whitelisted) continue
                    if (SafetyBlocklist.isProtected(context, pkg)) continue

                    val leftAt = lastLeftFg[pkg] ?: continue
                    val bgMs = now - leftAt
                    if (bgMs < thresholdMs) continue
                    if (!shouldEmitAlert(pkg, SensorType.BG_WAKEUP, now, WAKEUP_COOLDOWN_MS)) continue

                    violations.add(
                        DetectedViolation(
                            packageName = pkg,
                            appName = resolveAppLabel(pkg),
                            sensorType = SensorType.BG_WAKEUP,
                            timestampMs = now,
                            durationSeconds = (bgMs / 1000L).toInt()
                        )
                    )
                }
            }
        }

        return violations
    }

    private fun resolveForegroundPackage(now: Long): String? {
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return null
            val events = usm.queryEvents(now - 2L * 60 * 60 * 1000L, now)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTime = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && event.timeStamp >= latestTime) {
                    latestTime = event.timeStamp
                    latestPkg = event.packageName
                }
            }
            latestPkg
        }.getOrNull()
    }

    private fun queryLastForegroundTimestamps(now: Long, lookbackMs: Long): Map<String, Long> {
        val lastPaused = mutableMapOf<String, Long>()
        runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return emptyMap()
            val events = usm.queryEvents(now - lookbackMs, now)
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        val prev = lastPaused[event.packageName] ?: 0L
                        if (event.timeStamp > prev) {
                            lastPaused[event.packageName] = event.timeStamp
                        }
                    }
                    UsageEvents.Event.ACTIVITY_RESUMED -> lastPaused.remove(event.packageName)
                }
            }
        }
        return lastPaused
    }

    private fun parseAppOpsDump(
        output: String,
        targetOp: String,
        recentWindowMs: Long
    ): List<AppOpHit> {
        val hits = mutableListOf<AppOpHit>()
        var currentPkg: String? = null
        var inTargetOp = false
        var currentMode = "unknown"

        for (rawLine in output.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            PACKAGE_HEADER_REGEX.find(line)?.let { match ->
                currentPkg = match.groupValues[1]
                inTargetOp = false
                currentMode = "unknown"
                return@let
            }

            if (line.startsWith("$targetOp (")) {
                inTargetOp = true
                currentMode = OP_MODE_REGEX.find(line)?.groupValues?.getOrNull(1) ?: "allow"
                continue
            } else if (OTHER_OP_HEADER_REGEX.matches(line) && !line.startsWith(targetOp)) {
                inTargetOp = false
                continue
            }

            val pkg = currentPkg ?: continue
            if (!inTargetOp || currentMode == "ignore" || currentMode == "deny") continue

            if (line.contains("running", ignoreCase = true) || line.contains("Running start", ignoreCase = true)) {
                hits.add(AppOpHit(packageName = pkg, durationSeconds = 30))
                continue
            }

            if (line.startsWith("Access:") || line.startsWith("time=")) {
                val stateTag = STATE_TAG_REGEX.find(line)?.groupValues?.getOrNull(1)
                val isBgState = stateTag != null && BACKGROUND_TAGS.any { stateTag.startsWith(it) }
                val ageMs = RELATIVE_AGE_REGEX.find(line)?.groupValues?.getOrNull(1)
                    ?.let(::parseDurationToMs)
                val durationMs = DURATION_REGEX.find(line)?.groupValues?.getOrNull(1)
                    ?.let(::parseDurationToMs) ?: 5_000L

                if (ageMs != null && ageMs <= recentWindowMs && (isBgState || stateTag == null)) {
                    hits.add(
                        AppOpHit(
                            packageName = pkg,
                            durationSeconds = (durationMs / 1000L).toInt().coerceAtLeast(1)
                        )
                    )
                }
            }
        }
        return hits.distinctBy { it.packageName }
    }

    private fun parseActiveBackgroundProcesses(output: String): Set<String> {
        val packages = mutableSetOf<String>()
        var currentPkg: String? = null
        var isForegroundOrVisible = false

        for (rawLine in output.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("*APP*") || line.startsWith("*PERS*")) {
                currentPkg = PROCESS_RECORD_REGEX.find(line)?.groupValues?.getOrNull(1)?.substringBefore(':')
                isForegroundOrVisible = false
            } else if (currentPkg != null) {
                if (line.contains("curProcState=") || line.contains("setProcState=")) {
                    if (line.contains("TOP ") || line.contains("FGS ")) {
                        isForegroundOrVisible = true
                    }
                }
                if (line.contains("hasStartedServices=true") ||
                    line.contains("executingServices=") ||
                    line.contains("curSchedGroup=2")
                ) {
                    if (!isForegroundOrVisible) {
                        packages.add(currentPkg)
                    }
                }
            }
        }
        return packages
    }

    private fun parseDurationToMs(token: String): Long? {
        var total = 0L
        var matched = false
        DURATION_PART_REGEX.findAll(token).forEach { part ->
            matched = true
            val amount = part.groupValues[1].toLongOrNull() ?: 0L
            total += when (part.groupValues[2]) {
                "d" -> amount * 86_400_000L
                "h" -> amount * 3_600_000L
                "m" -> amount * 60_000L
                "s" -> amount * 1_000L
                "ms" -> amount
                else -> 0L
            }
        }
        return if (matched) total else null
    }

    private fun shouldEmitAlert(pkg: String, sensor: String, now: Long, cooldownMs: Long): Boolean {
        val key = "$pkg::$sensor"
        val last = alertCooldowns[key] ?: 0L
        if (now - last < cooldownMs) return false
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

    private data class AppOpHit(val packageName: String, val durationSeconds: Int)

    companion object {
        private const val SENSOR_COOLDOWN_MS = 15 * 60 * 1000L
        private const val WAKEUP_COOLDOWN_MS = 15 * 60 * 1000L

        private val BACKGROUND_TAGS = listOf("bg", "cch", "svc", "bfgs")
        private val PACKAGE_HEADER_REGEX = Regex("^Package\\s+([a-zA-Z0-9._]+):")
        private val OP_MODE_REGEX = Regex("\\(([a-zA-Z_]+)\\):")
        private val OTHER_OP_HEADER_REGEX = Regex("^[A-Z0-9_]+\\s+\\([a-zA-Z_]+\\):.*")
        private val STATE_TAG_REGEX = Regex("\\[([a-zA-Z0-9_-]+)]")
        private val RELATIVE_AGE_REGEX = Regex("(?:\\(-|time=-\\+|time=-|\\+)([0-9dhms]+)")
        private val DURATION_REGEX = Regex("duration=\\+?([0-9dhms]+)")
        private val DURATION_PART_REGEX = Regex("(\\d+)(ms|d|h|m|s)")
        private val PROCESS_RECORD_REGEX = Regex("\\d+:([a-zA-Z0-9._:]+)/")
    }
}
