package com.privacywatchdog.app.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

/**
 * After device reboot, checks whether Shizuku is running.
 * If not, posts a single quiet notification reminding the user to re-enable Shizuku.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val shizukuRunning = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (shizukuRunning) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val canNotify = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!canNotify) return
        }

        NotificationHelper(context).showBootShizukuReminder()
    }
}
