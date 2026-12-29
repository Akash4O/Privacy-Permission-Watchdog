package com.privacywatchdog.app.data

enum class EnforcementTier(val value: Int, val label: String, val subtitle: String) {
    LOG_ONLY(
        1,
        "Tier 1 · Log Only",
        "Record incidents to the local database and score risk with Gemini AI or offline rules."
    ),
    AUTO_STOP(
        2,
        "Tier 2 · Auto-Stop (Accessibility)",
        "Optional. Uses the hardened Settings-only Accessibility helper to Force Stop offending apps automatically. Falls back to Tier 3 if disabled."
    ),
    ALERT_AND_ACTION(
        3,
        "Tier 3 · Alert & 1-Tap Action",
        "Recommended default. Flags incidents with a 1-tap Open App Settings button so you can Force Stop or revoke permissions manually."
    );

    companion object {
        fun fromInt(value: Int): EnforcementTier =
            entries.firstOrNull { it.value == value } ?: ALERT_AND_ACTION
    }
}

object ActionStatus {
    const val LOGGED_ONLY = "LOGGED_ONLY"
    const val AUTO_STOPPED = "AUTO_STOPPED"
    const val PENDING_APPROVAL = "PENDING_APPROVAL"
    const val WHITELISTED = "WHITELISTED"
    const val DISMISSED = "DISMISSED"
}

object RiskLevel {
    const val LOW = "LOW"
    const val MEDIUM = "MEDIUM"
    const val HIGH = "HIGH"
    const val CRITICAL = "CRITICAL"
}

object SensorType {
    const val CAMERA = "CAMERA"
    const val RECORD_AUDIO = "RECORD_AUDIO"
    const val FINE_LOCATION = "FINE_LOCATION"
    const val BACKGROUND_LOCATION = "BACKGROUND_LOCATION"
    const val BG_WAKEUP = "BG_WAKEUP"

    val dangerousPermissions = mapOf(
        "android.permission.CAMERA" to CAMERA,
        "android.permission.RECORD_AUDIO" to RECORD_AUDIO,
        "android.permission.ACCESS_FINE_LOCATION" to FINE_LOCATION,
        "android.permission.ACCESS_BACKGROUND_LOCATION" to BACKGROUND_LOCATION
    )

    fun displayName(type: String): String = when (type) {
        CAMERA -> "Camera"
        RECORD_AUDIO -> "Microphone"
        FINE_LOCATION -> "Fine Location"
        BACKGROUND_LOCATION -> "Background Location"
        BG_WAKEUP -> "Background Wake-Up"
        else -> type
    }
}

data class DetectedViolation(
    val packageName: String,
    val appName: String,
    val sensorType: String,
    val timestampMs: Long,
    val durationSeconds: Int
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String
)

data class ChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val engineLabel: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)
