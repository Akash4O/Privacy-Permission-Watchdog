package com.privacywatchdog.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import com.privacywatchdog.app.WatchdogApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Persistent foreground service (`android:exported="false"`).
 * Implements adaptive polling: 60s when screen is on, 4 min when screen is off.
 */
class WatchdogService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as WatchdogApplication
        if (intent?.action == ACTION_STOP) {
            app.settingsRepository.setMonitoringEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = app.notificationHelper.buildMonitoringNotification("Starting sensor guard...")
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NotificationHelper.MONITORING_ID, notification, fgsType)

        app.settingsRepository.setMonitoringEnabled(true)
        startLoop(app)
        return START_STICKY
    }

    private fun startLoop(app: WatchdogApplication) {
        if (pollingJob?.isActive == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager

        pollingJob = scope.launch {
            // Log retention: automatically prune incidents older than 30 days on service startup
            val retentionCutoffMs = System.currentTimeMillis() - LOG_RETENTION_DAYS * 86_400_000L
            runCatching { app.database.watchdogDao().deleteOlderThan(retentionCutoffMs) }

            while (isActive) {
                val cfg = app.settingsRepository.settings.value
                val isScreenOn = powerManager.isInteractive
                val intervalMs = when {
                    !cfg.adaptivePollingEnabled -> SCREEN_ON_INTERVAL_MS
                    isScreenOn -> SCREEN_ON_INTERVAL_MS
                    else -> SCREEN_OFF_INTERVAL_MS
                }

                val status = app.shizukuExecutor.refreshStatus()
                if (!status.isReady) {
                    app.notificationHelper.updateMonitoringNotification(
                        if (!status.isBinderAlive) "Waiting for Shizuku..."
                        else "Authorize Shizuku to resume monitoring"
                    )
                } else {
                    val violations = runCatching {
                        app.sensorMonitor.scanOnce(
                            wakeUpThresholdMinutes = cfg.wakeUpThresholdMinutes,
                            recentWindowMs = intervalMs * 2L
                        )
                    }.getOrDefault(emptyList())

                    var handled = 0
                    for (v in violations) {
                        if (app.enforcementEngine.handleViolation(v) != null) {
                            handled++
                        }
                    }

                    val cadence = if (intervalMs == SCREEN_OFF_INTERVAL_MS) "4m eco" else "60s"
                    val msg = if (handled > 0) {
                        "Protected ($cadence) · $handled new alert(s)"
                    } else {
                        "Protected ($cadence) · Guarding mic, camera & location"
                    }
                    app.notificationHelper.updateMonitoringNotification(msg)
                }

                delay(intervalMs)
            }
        }
    }

    override fun onDestroy() {
        pollingJob?.cancel()
        scope.cancel()
        (application as? WatchdogApplication)?.settingsRepository?.setMonitoringEnabled(false)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.privacywatchdog.app.ACTION_START"
        const val ACTION_STOP = "com.privacywatchdog.app.ACTION_STOP"
        const val SCREEN_ON_INTERVAL_MS = 60_000L
        const val SCREEN_OFF_INTERVAL_MS = 4L * 60_000L
        const val LOG_RETENTION_DAYS = 30L

        fun start(context: Context) {
            val intent = Intent(context, WatchdogService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WatchdogService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
