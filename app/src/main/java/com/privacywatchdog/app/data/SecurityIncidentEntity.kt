package com.privacywatchdog.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Minimal metadata only: never stores notification text, messages, or screen content.
 */
@Entity(tableName = "security_incidents")
data class SecurityIncidentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val packageName: String,
    val appName: String,
    val sensorType: String,
    val timestampMs: Long,
    val durationSeconds: Int,
    val enforcementTier: Int,
    val actionTaken: String,
    val isRestricted: Boolean = false,
    val riskLevel: String = RiskLevel.MEDIUM,
    val aiExplanation: String = "",
    val aiRecommendation: String = "REVIEW",
    val analyzedBy: String = "offline-rules"
)
