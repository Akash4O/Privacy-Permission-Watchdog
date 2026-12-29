package com.privacywatchdog.app.ui

import android.app.AppOpsManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.privacywatchdog.app.WatchdogApplication
import com.privacywatchdog.app.data.ChatMessage
import com.privacywatchdog.app.data.InstalledAppInfo
import com.privacywatchdog.app.data.SecurityIncidentEntity
import com.privacywatchdog.app.data.WatchdogSettings
import com.privacywatchdog.app.data.WhitelistEntity
import com.privacywatchdog.app.engine.SafetyBlocklist
import com.privacywatchdog.app.service.WatchdogAccessibilityService
import com.privacywatchdog.app.service.WatchdogService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

class WatchdogViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as WatchdogApplication
    private val dao = app.database.watchdogDao()

    val settings: StateFlow<WatchdogSettings> = app.settingsRepository.settings

    val incidents: StateFlow<List<SecurityIncidentEntity>> = dao.observeAllIncidents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val blockedToday: StateFlow<Int> = dao.observeBlockedSince(startOfTodayMs())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val restrictedApps: StateFlow<Int> = dao.observeRestrictedAppCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val pendingCount: StateFlow<Int> = dao.observePendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val whitelist: StateFlow<List<WhitelistEntity>> = dao.observeWhitelist()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _hasUsageAccess = MutableStateFlow(checkUsageAccess())
    val hasUsageAccess: StateFlow<Boolean> = _hasUsageAccess.asStateFlow()

    private val _hasNotificationAccess = MutableStateFlow(checkNotificationsEnabled())
    val hasNotificationAccess: StateFlow<Boolean> = _hasNotificationAccess.asStateFlow()

    private val _isIgnoringBatteryOpt = MutableStateFlow(checkBatteryOptimizationIgnored())
    val isIgnoringBatteryOpt: StateFlow<Boolean> = _isIgnoringBatteryOpt.asStateFlow()

    private val _isAccessibilityEnabled = MutableStateFlow(WatchdogAccessibilityService.isEnabled(app))
    val isAccessibilityEnabled: StateFlow<Boolean> = _isAccessibilityEnabled.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                id = 1L,
                isUser = false,
                text = "Ask me anything about your device's background activity, risky permissions, or privacy status.",
                engineLabel = null
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatLoading = MutableStateFlow(false)
    val isChatLoading: StateFlow<Boolean> = _isChatLoading.asStateFlow()

    private val _connectionStatus = MutableStateFlow<String?>(null)
    val connectionStatus: StateFlow<String?> = _connectionStatus.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var nextMsgId = 2L

    init {
        loadInstalledApps()
    }

    fun refreshEnvironment() {
        _hasUsageAccess.value = checkUsageAccess()
        _hasNotificationAccess.value = checkNotificationsEnabled()
        _isIgnoringBatteryOpt.value = checkBatteryOptimizationIgnored()
        _isAccessibilityEnabled.value = WatchdogAccessibilityService.isEnabled(app)
    }

    fun openUsageAccessSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
    }

    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
    }

    fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
    }

    fun toggleWatchdog(enabled: Boolean) {
        if (enabled) {
            WatchdogService.start(app)
            _snackbarMessage.value = "Watchdog protection active."
        } else {
            WatchdogService.stop(app)
            _snackbarMessage.value = "Watchdog protection paused."
        }
    }

    fun runManualScan() {
        viewModelScope.launch {
            _snackbarMessage.value = "Scanning background activity & high-risk permissions..."
            val power = app.getSystemService(Context.POWER_SERVICE) as PowerManager
            val cfg = settings.value
            val hits = app.sensorMonitor.scanOnce(
                isScreenOn = power.isInteractive,
                wakeUpThresholdMinutes = cfg.wakeUpThresholdMinutes,
                includePermissionAudit = true
            )
            var count = 0
            for (hit in hits) {
                if (app.enforcementEngine.handleViolation(hit) != null) count++
            }
            _snackbarMessage.value = if (count == 0) {
                "All quiet — no new privacy issues detected."
            } else {
                "Detected $count new incident(s)."
            }
        }
    }

    fun autoStopIncident(incidentId: Long) {
        viewModelScope.launch {
            val started = app.enforcementEngine.autoStopIncident(incidentId)
            _snackbarMessage.value = if (started) {
                "Opening App Info to Force Stop..."
            } else {
                "Enable Accessibility Auto-Stop in Settings or tap Open App Settings."
            }
        }
    }

    fun openAppSettings(packageName: String) {
        val ok = app.enforcementEngine.openAppSettings(packageName)
        if (!ok) {
            _snackbarMessage.value = "Could not open App Settings for $packageName."
        }
    }

    fun dismissIncident(incidentId: Long) {
        viewModelScope.launch {
            app.enforcementEngine.dismissIncident(incidentId)
            _snackbarMessage.value = "Marked as reviewed."
        }
    }

    fun whitelistFromIncident(incident: SecurityIncidentEntity) {
        viewModelScope.launch {
            app.enforcementEngine.whitelistApp(incident.packageName, incident.appName, incident.id)
            _snackbarMessage.value = "${incident.appName} added to whitelist."
        }
    }

    fun toggleWhitelistApp(appInfo: InstalledAppInfo, currentlyWhitelisted: Boolean) {
        viewModelScope.launch {
            if (currentlyWhitelisted) {
                dao.removeFromWhitelist(appInfo.packageName)
                _snackbarMessage.value = "${appInfo.appName} removed from whitelist."
            } else {
                app.enforcementEngine.whitelistApp(appInfo.packageName, appInfo.appName)
                _snackbarMessage.value = "${appInfo.appName} whitelisted."
            }
        }
    }

    fun clearAllLogs() {
        viewModelScope.launch {
            dao.deleteAllIncidents()
            _snackbarMessage.value = "All incident logs cleared."
        }
    }

    fun sendAdvisorQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isChatLoading.value) return

        val userMsg = ChatMessage(id = nextMsgId++, isUser = true, text = trimmed)
        _chatMessages.value = _chatMessages.value + userMsg
        _isChatLoading.value = true

        viewModelScope.launch {
            val recent = dao.getRecentIncidents(limit = 80)
            val reply = app.geminiAgent.answerQuestion(trimmed, recent)
            val aiMsg = ChatMessage(
                id = nextMsgId++,
                isUser = false,
                text = reply.text,
                engineLabel = reply.engineLabel
            )
            _chatMessages.value = _chatMessages.value + aiMsg
            _isChatLoading.value = false
        }
    }

    fun saveGeminiKey(rawKey: String) {
        val ok = app.settingsRepository.saveGeminiApiKey(rawKey)
        _connectionStatus.value = if (ok) {
            if (rawKey.isBlank()) "API key cleared. Offline fallback active."
            else "API key encrypted and stored on device."
        } else {
            "Secure storage unavailable on this device."
        }
    }

    fun updateGeminiModel(model: String) {
        app.settingsRepository.updateGeminiModel(model)
    }

    fun testGeminiConnection(keyDraft: String, model: String) {
        if (_isTestingConnection.value) return
        _isTestingConnection.value = true
        _connectionStatus.value = "Testing connection to $model..."
        viewModelScope.launch {
            val result = app.geminiAgent.testConnection(
                apiKeyOverride = keyDraft.trim().ifEmpty { null },
                modelOverride = model
            )
            _connectionStatus.value = result.message
            _isTestingConnection.value = false
        }
    }

    fun updateDefaultTier(tier: Int) {
        app.settingsRepository.updateDefaultTier(tier)
    }

    fun updateAdaptivePolling(enabled: Boolean) {
        app.settingsRepository.updateAdaptivePolling(enabled)
    }

    fun updateWakeUpThreshold(minutes: Int) {
        app.settingsRepository.updateWakeUpThreshold(minutes)
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    private fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = app.packageManager
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { info ->
                    val isUserApp = (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0
                    isUserApp && !SafetyBlocklist.isProtected(app, info.packageName)
                }
                .map { info ->
                    InstalledAppInfo(
                        packageName = info.packageName,
                        appName = pm.getApplicationLabel(info).toString()
                    )
                }
                .sortedBy { it.appName.lowercase() }
            _installedApps.value = apps
        }
    }

    private fun checkUsageAccess(): Boolean {
        val appOps = app.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            app.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun checkNotificationsEnabled(): Boolean {
        return runCatching {
            NotificationManagerCompat.from(app).areNotificationsEnabled()
        }.getOrDefault(true)
    }

    private fun checkBatteryOptimizationIgnored(): Boolean {
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(app.packageName)
    }

    private fun startOfTodayMs(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
