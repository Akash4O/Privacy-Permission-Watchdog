package com.privacywatchdog.app.data

enum class EnforcementTier(val value: Int, val label: String, val subtitle: String) {
    LOG_ONLY(
        1,
        "Tier 1 · Log Only",
        "Record suspicious background events silently without changing app permissions."
    ),
    AUTO_RESTRICT(
        2,
        "Tier 2 · Auto-Restrict & Notify",
        "Revoke background sensor access, set restricted standby, and notify with Undo."
    ),
    REQUIRE_APPROVAL(
        3,
        "Tier 3 · Require Approval",
        "Recommended default. Queue alerts for one-tap review before enforcing restrictions."
    );

    companion object {
        fun fromInt(value: Int): EnforcementTier =
            entries.firstOrNull { it.value == value } ?: REQUIRE_APPROVAL
    }
}

object ActionStatus {
    const val LOGGED_ONLY = "LOGGED_ONLY"
    const val RESTRICTED = "RESTRICTED"
    const val PENDING_APPROVAL = "PENDING_APPROVAL"
    const val APPROVED_RESTRICTED = "APPROVED_RESTRICTED"
    const val UNDONE = "UNDONE"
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
    const val COARSE_LOCATION = "COARSE_LOCATION"
    const val BG_WAKEUP = "BG_WAKEUP"

    val monitoredOps = listOf(CAMERA, RECORD_AUDIO, FINE_LOCATION, COARSE_LOCATION)

    fun displayName(type: String): String = when (type) {
        CAMERA -> "Camera"
        RECORD_AUDIO -> "Microphone"
        FINE_LOCATION -> "Fine Location"
        COARSE_LOCATION -> "Coarse Location"
        BG_WAKEUP -> "Wake-Up"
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
