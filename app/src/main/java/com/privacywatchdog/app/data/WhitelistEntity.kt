package com.privacywatchdog.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "whitelist_apps")
data class WhitelistEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val addedAtMs: Long = System.currentTimeMillis()
)
