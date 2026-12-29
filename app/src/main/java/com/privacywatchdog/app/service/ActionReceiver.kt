package com.privacywatchdog.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.privacywatchdog.app.WatchdogApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Internal notification action receiver (`android:exported="false"` in manifest).
 */
class ActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val incidentId = intent.getLongExtra(EXTRA_INCIDENT_ID, -1L)
        if (incidentId <= 0L) return

        val app = context.applicationContext as? WatchdogApplication ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_WHITELIST_APP -> {
                        val incident = app.database.watchdogDao().getIncidentById(incidentId)
                        if (incident != null) {
                            app.enforcementEngine.whitelistApp(
                                packageName = incident.packageName,
                                appName = incident.appName,
                                incidentId = incident.id
                            )
                        }
                    }
                    ACTION_DISMISS_ALERT ->
                        app.enforcementEngine.dismissIncident(incidentId)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_WHITELIST_APP = "com.privacywatchdog.app.ACTION_WHITELIST_APP"
        const val ACTION_DISMISS_ALERT = "com.privacywatchdog.app.ACTION_DISMISS_ALERT"
        const val EXTRA_INCIDENT_ID = "extra_incident_id"
    }
}
