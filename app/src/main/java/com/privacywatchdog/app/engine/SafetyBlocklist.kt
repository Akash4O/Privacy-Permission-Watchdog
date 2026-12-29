package com.privacywatchdog.app.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telecom.TelecomManager

/**
 * Hardcoded + dynamically resolved system blocklist.
 * Watchdog will NEVER restrict or modify these packages.
 */
object SafetyBlocklist {

    private val protectedExact = setOf(
        "android",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.google.android.ext.services",
        "com.google.android.providers.media.module",
        "com.google.android.deskclock",
        "com.google.android.dialer",
        "com.miui.securitycenter",
        "com.miui.home",
        "com.miui.powerkeeper",
        "moe.shizuku.privileged.api"
    )

    private val protectedPrefixes = listOf(
        "com.android.",
        "android.ext.",
        "com.qualcomm.",
        "com.mediatek."
    )

    @Volatile
    private var dynamicCache: Set<String> = emptySet()

    @Volatile
    private var lastCacheMs: Long = 0L

    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    fun isProtected(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return true
        if (packageName == context.packageName) return true
        if (packageName in protectedExact) return true
        if (protectedPrefixes.any { packageName.startsWith(it) }) return true
        return packageName in resolveDynamicPackages(context)
    }

    private fun resolveDynamicPackages(context: Context): Set<String> {
        val now = System.currentTimeMillis()
        if (now - lastCacheMs < CACHE_TTL_MS && dynamicCache.isNotEmpty()) {
            return dynamicCache
        }

        val resolved = mutableSetOf(context.packageName)
        val pm = context.packageManager

        // Default launcher(s)
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(homeIntent, 0)
            }
            infos.mapNotNullTo(resolved) { it.activityInfo?.packageName }
        }

        // Default dialer
        runCatching {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            telecom?.defaultDialerPackage?.let { resolved.add(it) }
        }
        runCatching {
            val dialIntent = Intent(Intent.ACTION_DIAL)
            val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(dialIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(dialIntent, 0)
            }
            infos.mapNotNullTo(resolved) { it.activityInfo?.packageName }
        }

        // Default SMS app
        runCatching {
            Telephony.Sms.getDefaultSmsPackage(context)?.let { resolved.add(it) }
        }

        dynamicCache = resolved
        lastCacheMs = now
        return resolved
    }
}
