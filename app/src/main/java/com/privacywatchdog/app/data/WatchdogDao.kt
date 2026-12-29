package com.privacywatchdog.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchdogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncident(incident: SecurityIncidentEntity): Long

    @Query("SELECT * FROM security_incidents ORDER BY timestampMs DESC LIMIT 300")
    fun observeAllIncidents(): Flow<List<SecurityIncidentEntity>>

    @Query("SELECT * FROM security_incidents ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentIncidents(limit: Int = 80): List<SecurityIncidentEntity>

    @Query("SELECT * FROM security_incidents WHERE id = :id LIMIT 1")
    suspend fun getIncidentById(id: Long): SecurityIncidentEntity?

    @Query(
        "SELECT COUNT(*) FROM security_incidents " +
            "WHERE timestampMs >= :sinceMs AND (actionTaken = 'ALERTED' OR actionTaken = 'LOGGED_ONLY')"
    )
    fun observeBlockedSince(sinceMs: Long): Flow<Int>

    @Query("SELECT COUNT(DISTINCT packageName) FROM security_incidents WHERE actionTaken != 'WHITELISTED' AND actionTaken != 'DISMISSED'")
    fun observeRestrictedAppCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM security_incidents WHERE actionTaken = 'ALERTED'")
    fun observePendingCount(): Flow<Int>

    @Query(
        "UPDATE security_incidents " +
            "SET actionTaken = :actionTaken, isRestricted = :isRestricted " +
            "WHERE id = :id"
    )
    suspend fun updateIncidentAction(id: Long, actionTaken: String, isRestricted: Boolean)

    @Query(
        "UPDATE security_incidents " +
            "SET riskLevel = :riskLevel, aiExplanation = :explanation, " +
            "aiRecommendation = :recommendation, analyzedBy = :analyzedBy " +
            "WHERE id = :id"
    )
    suspend fun updateRiskAssessment(
        id: Long,
        riskLevel: String,
        explanation: String,
        recommendation: String,
        analyzedBy: String
    )

    @Query("UPDATE security_incidents SET isRestricted = 0 WHERE packageName = :packageName")
    suspend fun clearRestrictedFlag(packageName: String)

    @Query("SELECT * FROM whitelist_apps ORDER BY appName ASC")
    fun observeWhitelist(): Flow<List<WhitelistEntity>>

    @Query("SELECT packageName FROM whitelist_apps")
    suspend fun getWhitelistedPackages(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM whitelist_apps WHERE packageName = :packageName)")
    suspend fun isWhitelisted(packageName: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToWhitelist(entry: WhitelistEntity)

    @Query("DELETE FROM whitelist_apps WHERE packageName = :packageName")
    suspend fun removeFromWhitelist(packageName: String)

    @Query(
        "SELECT COUNT(*) FROM security_incidents " +
            "WHERE packageName = :packageName AND sensorType = :sensorType AND timestampMs >= :sinceMs"
    )
    suspend fun countRecentDuplicate(packageName: String, sensorType: String, sinceMs: Long): Int

    @Query("DELETE FROM security_incidents WHERE timestampMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM security_incidents")
    suspend fun deleteAllIncidents()
}
