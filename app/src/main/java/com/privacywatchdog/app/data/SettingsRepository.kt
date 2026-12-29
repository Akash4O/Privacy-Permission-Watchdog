package com.privacywatchdog.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WatchdogSettings(
    val defaultEnforcementTier: Int = EnforcementTier.SMART_ALERT.value,
    val adaptivePollingEnabled: Boolean = true,
    val wakeUpThresholdMinutes: Int = 10,
    val isMonitoringEnabled: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val hasGeminiApiKey: Boolean = false
) {
    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        val AVAILABLE_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
            "gemini-2.5-pro"
        )
    }
}

/**
 * Stores app preferences locally and keeps an optional Gemini API key
 * encrypted with EncryptedSharedPreferences (AES-256). Never logs the key.
 */
class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val securePrefs: SharedPreferences? = createSecurePrefs(appContext)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<WatchdogSettings> = _settings.asStateFlow()

    private fun createSecurePrefs(context: Context): SharedPreferences? {
        return runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrNull()
    }

    private fun loadSettings(): WatchdogSettings {
        val keyPresent = !getGeminiApiKey().isNullOrBlank()
        return WatchdogSettings(
            defaultEnforcementTier = prefs.getInt(
                KEY_DEFAULT_TIER,
                EnforcementTier.SMART_ALERT.value
            ).coerceIn(1, 2),
            adaptivePollingEnabled = prefs.getBoolean(KEY_ADAPTIVE_POLLING, true),
            wakeUpThresholdMinutes = prefs.getInt(KEY_WAKEUP_THRESHOLD, 10).coerceIn(2, 120),
            isMonitoringEnabled = prefs.getBoolean(KEY_MONITORING_ENABLED, false),
            hasCompletedOnboarding = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
            geminiModel = prefs.getString(KEY_GEMINI_MODEL, WatchdogSettings.DEFAULT_GEMINI_MODEL)
                ?.takeIf { it in WatchdogSettings.AVAILABLE_MODELS }
                ?: WatchdogSettings.DEFAULT_GEMINI_MODEL,
            hasGeminiApiKey = keyPresent
        )
    }

    fun getGeminiApiKey(): String? {
        return securePrefs?.getString(KEY_GEMINI_API_KEY, null)?.trim()?.ifEmpty { null }
    }

    fun saveGeminiApiKey(apiKey: String): Boolean {
        val store = securePrefs ?: return false
        val cleaned = apiKey.trim()
        if (cleaned.isEmpty()) {
            store.edit().remove(KEY_GEMINI_API_KEY).apply()
        } else {
            store.edit().putString(KEY_GEMINI_API_KEY, cleaned).apply()
        }
        _settings.value = _settings.value.copy(hasGeminiApiKey = cleaned.isNotEmpty())
        return true
    }

    fun updateGeminiModel(model: String) {
        val safeModel = if (model in WatchdogSettings.AVAILABLE_MODELS) model
        else WatchdogSettings.DEFAULT_GEMINI_MODEL
        prefs.edit().putString(KEY_GEMINI_MODEL, safeModel).apply()
        _settings.value = _settings.value.copy(geminiModel = safeModel)
    }

    fun updateDefaultTier(tier: Int) {
        val clamped = tier.coerceIn(1, 2)
        prefs.edit().putInt(KEY_DEFAULT_TIER, clamped).apply()
        _settings.value = _settings.value.copy(defaultEnforcementTier = clamped)
    }

    fun updateAdaptivePolling(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADAPTIVE_POLLING, enabled).apply()
        _settings.value = _settings.value.copy(adaptivePollingEnabled = enabled)
    }

    fun updateWakeUpThreshold(minutes: Int) {
        val clamped = minutes.coerceIn(2, 120)
        prefs.edit().putInt(KEY_WAKEUP_THRESHOLD, clamped).apply()
        _settings.value = _settings.value.copy(wakeUpThresholdMinutes = clamped)
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MONITORING_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(isMonitoringEnabled = enabled)
    }

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, completed).apply()
        _settings.value = _settings.value.copy(hasCompletedOnboarding = completed)
    }

    companion object {
        private const val PREFS_NAME = "watchdog_prefs"
        private const val SECURE_PREFS_NAME = "watchdog_secure_prefs"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_DEFAULT_TIER = "default_enforcement_tier"
        private const val KEY_ADAPTIVE_POLLING = "adaptive_polling_enabled"
        private const val KEY_WAKEUP_THRESHOLD = "wakeup_threshold_minutes"
        private const val KEY_MONITORING_ENABLED = "monitoring_enabled"
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
    }
}
