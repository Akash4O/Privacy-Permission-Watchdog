package com.privacywatchdog.app.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight, hardened AccessibilityService scoped ONLY to `com.android.settings`
 * via `res/xml/accessibility_service_config.xml`.
 *
 * Only performs actions when an explicit Force Stop request is queued by EnforcementEngine
 * (expires automatically after 15 seconds). Never reads any other app's screen or messages.
 */
class WatchdogAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val target = pendingTarget ?: return
        if (System.currentTimeMillis() > pendingExpiresAtMs) {
            clearPending()
            return
        }

        // Extra runtime guard: strictly ignore anything outside Android Settings
        val pkgName = event?.packageName?.toString()
        if (pkgName != SETTINGS_PACKAGE) return

        val root = rootInActiveWindow ?: return

        if (!clickedForceStop) {
            val forceStopNode = findFirstClickable(
                root = root,
                viewIds = FORCE_STOP_IDS,
                texts = FORCE_STOP_TEXTS
            )
            if (forceStopNode != null && forceStopNode.isEnabled) {
                val ok = forceStopNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (ok) {
                    clickedForceStop = true
                }
            }
            return
        }

        // Step 2: Confirm dialog ("OK" / "Force stop")
        val confirmNode = findFirstClickable(
            root = root,
            viewIds = CONFIRM_IDS,
            texts = CONFIRM_TEXTS
        )
        if (confirmNode != null && confirmNode.isEnabled) {
            val confirmed = confirmNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (confirmed) {
                val callback = pendingCallback
                clearPending()
                performGlobalAction(GLOBAL_ACTION_BACK)
                callback?.invoke(target, true)
            }
        }
    }

    override fun onInterrupt() {
        clearPending()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _isConnected.value = false
        clearPending()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        _isConnected.value = false
        clearPending()
        super.onDestroy()
    }

    private fun findFirstClickable(
        root: AccessibilityNodeInfo,
        viewIds: List<String>,
        texts: List<String>
    ): AccessibilityNodeInfo? {
        for (id in viewIds) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            val match = nodes?.firstOrNull { it.isEnabled }
            if (match != null) {
                return if (match.isClickable) match else findClickableParent(match)
            }
        }
        for (label in texts) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByText(label) }.getOrNull()
            val match = nodes?.firstOrNull { node ->
                val nodeText = node.text?.toString()?.trim().orEmpty()
                node.isEnabled && nodeText.equals(label, ignoreCase = true)
            }
            if (match != null) {
                return if (match.isClickable) match else findClickableParent(match)
            }
        }
        return null
    }

    private fun findClickableParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node.parent
        var depth = 0
        while (current != null && depth < 4) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            depth++
        }
        return null
    }

    companion object {
        private const val SETTINGS_PACKAGE = "com.android.settings"
        private const val REQUEST_TIMEOUT_MS = 15_000L

        private val SAFE_PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")

        private val FORCE_STOP_IDS = listOf(
            "com.android.settings:id/force_stop_button",
            "com.android.settings:id/right_button",
            "com.android.settings:id/button2"
        )
        private val FORCE_STOP_TEXTS = listOf("Force stop")

        private val CONFIRM_IDS = listOf("android:id/button1")
        private val CONFIRM_TEXTS = listOf("OK", "Force stop")

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        private var pendingTarget: String? = null

        @Volatile
        private var pendingExpiresAtMs: Long = 0L

        @Volatile
        private var clickedForceStop: Boolean = false

        @Volatile
        private var pendingCallback: ((String, Boolean) -> Unit)? = null

        fun isEnabled(context: Context): Boolean {
            if (_isConnected.value) return true
            return runCatching {
                val expected = ComponentName(context, WatchdogAccessibilityService::class.java)
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                enabled.split(':').any { raw ->
                    ComponentName.unflattenFromString(raw) == expected
                }
            }.getOrDefault(false)
        }

        fun requestForceStop(
            context: Context,
            packageName: String,
            onResult: ((String, Boolean) -> Unit)? = null
        ): Boolean {
            if (!SAFE_PACKAGE_REGEX.matches(packageName)) return false
            if (!isEnabled(context)) return false

            pendingTarget = packageName
            pendingExpiresAtMs = System.currentTimeMillis() + REQUEST_TIMEOUT_MS
            clickedForceStop = false
            pendingCallback = onResult

            return runCatching {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                context.startActivity(intent)
                true
            }.getOrElse {
                clearPending()
                false
            }
        }

        private fun clearPending() {
            pendingTarget = null
            pendingExpiresAtMs = 0L
            clickedForceStop = false
            pendingCallback = null
        }
    }
}
