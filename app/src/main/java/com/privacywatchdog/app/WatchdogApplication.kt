package com.privacywatchdog.app

import android.app.Application
import com.privacywatchdog.app.ai.GeminiSecurityAgent
import com.privacywatchdog.app.data.SettingsRepository
import com.privacywatchdog.app.data.WatchdogDatabase
import com.privacywatchdog.app.engine.EnforcementEngine
import com.privacywatchdog.app.engine.SensorMonitor
import com.privacywatchdog.app.service.NotificationHelper

class WatchdogApplication : Application() {

    lateinit var database: WatchdogDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var notificationHelper: NotificationHelper
        private set
    lateinit var geminiAgent: GeminiSecurityAgent
        private set
    lateinit var sensorMonitor: SensorMonitor
        private set
    lateinit var enforcementEngine: EnforcementEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = WatchdogDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        notificationHelper = NotificationHelper(this)
        geminiAgent = GeminiSecurityAgent(settingsRepository)
        sensorMonitor = SensorMonitor(this, database.watchdogDao())
        enforcementEngine = EnforcementEngine(
            context = this,
            dao = database.watchdogDao(),
            settingsRepository = settingsRepository,
            notificationHelper = notificationHelper,
            geminiAgent = geminiAgent
        )
    }
}
