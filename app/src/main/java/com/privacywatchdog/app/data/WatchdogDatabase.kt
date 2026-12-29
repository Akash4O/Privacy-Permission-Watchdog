package com.privacywatchdog.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SecurityIncidentEntity::class, WhitelistEntity::class],
    version = 1,
    exportSchema = true
)
abstract class WatchdogDatabase : RoomDatabase() {
    abstract fun watchdogDao(): WatchdogDao

    companion object {
        @Volatile
        private var INSTANCE: WatchdogDatabase? = null

        fun getInstance(context: Context): WatchdogDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WatchdogDatabase::class.java,
                    "privacy_watchdog.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
