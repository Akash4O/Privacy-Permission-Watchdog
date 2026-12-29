package com.privacywatchdog.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.privacywatchdog.app.MainActivity
import com.privacywatchdog.app.R
import com.privacywatchdog.app.data.SecurityIncidentEntity
import com.privacywatchdog.app.data.SensorType

class NotificationHelper(private val context: Context) {

    private val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        val monitoring = NotificationChannel(
            CHANNEL_MONITORING,
            context.getString(R.string.channel_monitoring),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows that Privacy Watchdog is keeping an eye on your phone."
            setShowBadge(false)
        }

        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.channel_alerts),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Plain-English alerts when an app behaves unexpectedly in the background."
            enableVibration(true)
        }

        manager.createNotificationChannel(monitoring)
        manager.createNotificationChannel(alerts)
    }

    fun buildMonitoringNotification(statusText: String): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Privacy Watchdog is on")
            .setContentText(statusText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun updateMonitoringNotification(statusText: String) {
        runCatching {
            manager.notify(MONITORING_ID, buildMonitoringNotification(statusText))
        }
    }

    fun showSmartAlert(incident: SecurityIncidentEntity) {
        val manageIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", incident.packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val managePending = PendingIntent.getActivity(
            context,
            (incident.id + 10_000).toInt(),
            manageIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val whitelistIntent = Intent(context, ActionReceiver::class.java).apply {
            action = ActionReceiver.ACTION_WHITELIST_APP
            putExtra(ActionReceiver.EXTRA_INCIDENT_ID, incident.id)
        }
        val whitelistPending = PendingIntent.getBroadcast(
            context,
            (incident.id + 20_000).toInt(),
            whitelistIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val reason = SensorType.displayName(incident.sensorType)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Heads up: ${incident.appName}")
            .setContentText("Noticed $reason activity. Tap Manage App to review.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(
                        incident.aiExplanation.ifBlank {
                            "${incident.appName} showed $reason activity while you weren't using it. Tap Manage App to force stop or change its permissions."
                        }
                    )
            )
            .setContentIntent(managePending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Manage App", managePending)
            .addAction(0, "Trust App", whitelistPending)
            .build()

        runCatching { manager.notify(ALERT_BASE_ID + incident.id.toInt(), notification) }
    }

    fun cancelAlert(incidentId: Long) {
        manager.cancel(ALERT_BASE_ID + incidentId.toInt())
    }

    companion object {
        const val CHANNEL_MONITORING = "watchdog_monitoring"
        const val CHANNEL_ALERTS = "watchdog_alerts"
        const val MONITORING_ID = 1001
        private const val ALERT_BASE_ID = 2000
    }
}
