package com.privacywatchdog.app.data

enum class EnforcementTier(val value: Int, val label: String, val subtitle: String) {
    SILENT_LOG(
        1,
        "Silent Log",
        "Quietly record background activity and permission risks without sending alerts."
    ),
    SMART_ALERT(
        2,
        "Smart Alert & 1-Tap Action",
        "Recommended. Sends a plain-English alert with a Manage App button so you can stop or adjust permissions immediately."
    );

    companion object {
        fun fromInt(value: Int): EnforcementTier =
            entries.firstOrNull { it.value == value } ?: SMART_ALERT
    }
}

object ActionStatus {
    const val LOGGED_ONLY = "LOGGED_ONLY"
    const val ALERTED = "ALERTED"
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
        FINE_LOCATION -> "Location"
        BACKGROUND_LOCATION -> "Always-On Location"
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
