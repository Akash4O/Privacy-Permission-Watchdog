package com.privacywatchdog.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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
            description = "Keeps Privacy Watchdog active in the background."
            setShowBadge(false)
        }

        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.channel_alerts),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts for unauthorized background sensor access and wake-ups."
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
            .setContentTitle("Privacy Watchdog Active")
            .setContentText(statusText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun updateMonitoringNotification(statusText: String) {
        manager.notify(MONITORING_ID, buildMonitoringNotification(statusText))
    }

    fun showRestrictedAlert(incident: SecurityIncidentEntity) {
        val undoIntent = Intent(context, ActionReceiver::class.java).apply {
            action = ActionReceiver.ACTION_UNDO_AND_WHITELIST
            putExtra(ActionReceiver.EXTRA_INCIDENT_ID, incident.id)
        }
        val undoPending = PendingIntent.getBroadcast(
            context,
            incident.id.toInt(),
            undoIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sensor = SensorType.displayName(incident.sensorType)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Blocked: ${incident.appName}")
            .setContentText("Background $sensor restricted via Shizuku.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${incident.appName} accessed $sensor in the background and was placed in restricted standby.")
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Undo / Whitelist", undoPending)
            .build()
        manager.notify(ALERT_BASE_ID + incident.id.toInt(), notification)
    }

    fun showApprovalAlert(incident: SecurityIncidentEntity) {
        val approveIntent = Intent(context, ActionReceiver::class.java).apply {
            action = ActionReceiver.ACTION_APPROVE_RESTRICTION
            putExtra(ActionReceiver.EXTRA_INCIDENT_ID, incident.id)
        }
        val approvePending = PendingIntent.getBroadcast(
            context,
            (incident.id + 10_000).toInt(),
            approveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissIntent = Intent(context, ActionReceiver::class.java).apply {
            action = ActionReceiver.ACTION_DISMISS_ALERT
            putExtra(ActionReceiver.EXTRA_INCIDENT_ID, incident.id)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            (incident.id + 20_000).toInt(),
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sensor = SensorType.displayName(incident.sensorType)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Review Needed: ${incident.appName}")
            .setContentText("Background $sensor detected. Tap Approve to restrict.")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Approve", approvePending)
            .addAction(0, "Dismiss", dismissPending)
            .build()
        manager.notify(ALERT_BASE_ID + incident.id.toInt(), notification)
    }

    fun cancelAlert(incidentId: Long) {
        manager.cancel(ALERT_BASE_ID + incidentId.toInt())
    }

    fun showBootShizukuReminder() {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            BOOT_REMINDER_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Re-enable Shizuku after reboot")
            .setContentText("Start Shizuku via Wireless Debugging to resume Privacy Watchdog.")
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { manager.notify(BOOT_REMINDER_ID, notification) }
    }

    companion object {
        const val CHANNEL_MONITORING = "watchdog_monitoring"
        const val CHANNEL_ALERTS = "watchdog_alerts"
        const val MONITORING_ID = 1001
        private const val BOOT_REMINDER_ID = 1002
        private const val ALERT_BASE_ID = 2000
    }
}
