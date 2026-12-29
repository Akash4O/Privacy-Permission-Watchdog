package com.privacywatchdog.app.ai

import com.privacywatchdog.app.data.RiskLevel
import com.privacywatchdog.app.data.SecurityIncidentEntity
import com.privacywatchdog.app.data.SensorType
import com.privacywatchdog.app.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@Serializable
data class GeminiRequest(
    val systemInstruction: GeminiContent? = null,
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig? = null
)

@Serializable
data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>
)

@Serializable
data class GeminiPart(
    val text: String
)

@Serializable
data class GeminiGenerationConfig(
    val temperature: Double = 0.2,
    val responseMimeType: String? = null
)

@Serializable
data class GeminiResponse(
    val candidates: List<GeminiCandidate> = emptyList()
)

@Serializable
data class GeminiCandidate(
    val content: GeminiContent? = null
)

@Serializable
data class RiskAssessmentPayload(
    @SerialName("risk_level") val riskLevel: String = RiskLevel.MEDIUM,
    val explanation: String = "",
    val recommendation: String = "REVIEW"
)

data class RiskAssessmentResult(
    val riskLevel: String,
    val explanation: String,
    val recommendation: String,
    val analyzedBy: String
)

data class ConnectionTestResult(
    val success: Boolean,
    val message: String
)

data class ChatReply(
    val text: String,
    val engineLabel: String
)

/**
 * Direct HTTPS Gemini REST client with zero third-party backend dependency.
 * Uses the API key strictly via the `x-goog-api-key` header and never logs it.
 * Falls back cleanly to a deterministic offline rule engine when unconfigured or offline.
 */
class GeminiSecurityAgent(
    private val settingsRepository: SettingsRepository
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun testConnection(apiKeyOverride: String? = null, modelOverride: String? = null): ConnectionTestResult {
        val key = apiKeyOverride?.trim()?.ifEmpty { null } ?: settingsRepository.getGeminiApiKey()
            ?: return ConnectionTestResult(false, "Please enter a Gemini API key first.")
        val model = modelOverride ?: settingsRepository.settings.value.geminiModel

        return withContext(Dispatchers.IO) {
            val requestBody = GeminiRequest(
                contents = listOf(
                    GeminiContent(
                        role = "user",
                        parts = listOf(GeminiPart("Reply with the single word: OK"))
                    )
                ),
                generationConfig = GeminiGenerationConfig(temperature = 0.0)
            )
            when (val result = callGemini(key, model, requestBody)) {
                is ApiOutcome.Success -> ConnectionTestResult(
                    true,
                    "Connected to $model successfully."
                )
                is ApiOutcome.Failure -> ConnectionTestResult(false, result.reason)
            }
        }
    }

    suspend fun analyzeIncident(incident: SecurityIncidentEntity): RiskAssessmentResult {
        val key = settingsRepository.getGeminiApiKey()
        val model = settingsRepository.settings.value.geminiModel

        if (key != null) {
            val timeStr = formatTimestamp(incident.timestampMs)
            val prompt = buildString {
                appendLine("Analyze this Android background privacy incident using only the metadata below.")
                appendLine("Return ONLY valid JSON with keys: risk_level (LOW|MEDIUM|HIGH|CRITICAL), explanation (1 concise sentence), recommendation (KEEP_RESTRICTED|WHITELIST|REVIEW).")
                appendLine()
                appendLine("app_name: ${incident.appName}")
                appendLine("package_name: ${incident.packageName}")
                appendLine("sensor_type: ${incident.sensorType}")
                appendLine("duration_seconds: ${incident.durationSeconds}")
                appendLine("timestamp: $timeStr")
                appendLine("action_taken: ${incident.actionTaken}")
            }

            val req = GeminiRequest(
                systemInstruction = GeminiContent(
                    parts = listOf(
                        GeminiPart("You are a concise mobile privacy analyst. Never speculate beyond provided metadata.")
                    )
                ),
                contents = listOf(
                    GeminiContent(role = "user", parts = listOf(GeminiPart(prompt)))
                ),
                generationConfig = GeminiGenerationConfig(
                    temperature = 0.1,
                    responseMimeType = "application/json"
                )
            )

            val outcome = withContext(Dispatchers.IO) { callGemini(key, model, req) }
            if (outcome is ApiOutcome.Success) {
                val parsed = parseRiskJson(outcome.text)
                if (parsed != null) {
                    return RiskAssessmentResult(
                        riskLevel = normalizeRiskLevel(parsed.riskLevel),
                        explanation = parsed.explanation.trim().ifBlank {
                            offlineAnalyze(incident).explanation
                        },
                        recommendation = normalizeRecommendation(parsed.recommendation),
                        analyzedBy = model
                    )
                }
            }
        }

        return offlineAnalyze(incident)
    }

    suspend fun answerQuestion(
        question: String,
        recentIncidents: List<SecurityIncidentEntity>
    ): ChatReply {
        val key = settingsRepository.getGeminiApiKey()
        val model = settingsRepository.settings.value.geminiModel

        if (key != null) {
            val summaryContext = buildIncidentContext(recentIncidents)
            val req = GeminiRequest(
                systemInstruction = GeminiContent(
                    parts = listOf(
                        GeminiPart(
                            "You are the Privacy Watchdog in-app AI Security Advisor. " +
                                "Answer concisely using ONLY the device incident metadata below. " +
                                "Highlight exact app names, sensor types, risk levels, and actionable advice."
                        )
                    )
                ),
                contents = listOf(
                    GeminiContent(
                        role = "user",
                        parts = listOf(
                            GeminiPart("Incident logs (minimal metadata):\n$summaryContext\n\nUser question: $question")
                        )
                    )
                ),
                generationConfig = GeminiGenerationConfig(temperature = 0.2)
            )

            val outcome = withContext(Dispatchers.IO) { callGemini(key, model, req) }
            if (outcome is ApiOutcome.Success && outcome.text.isNotBlank()) {
                return ChatReply(text = outcome.text.trim(), engineLabel = model)
            }
        }

        return ChatReply(
            text = offlineAnswerQuestion(question, recentIncidents),
            engineLabel = "offline-rules"
        )
    }

    fun offlineAnalyze(incident: SecurityIncidentEntity): RiskAssessmentResult {
        val hour = Calendar.getInstance().apply { timeInMillis = incident.timestampMs }
            .get(Calendar.HOUR_OF_DAY)
        val isNight = hour >= 23 || hour < 6

        val baseRisk = when (incident.sensorType) {
            SensorType.RECORD_AUDIO, SensorType.CAMERA, SensorType.BACKGROUND_LOCATION -> RiskLevel.HIGH
            SensorType.FINE_LOCATION -> RiskLevel.MEDIUM
            SensorType.BG_WAKEUP -> RiskLevel.LOW
            else -> RiskLevel.MEDIUM
        }

        val finalRisk = when {
            isNight && baseRisk == RiskLevel.HIGH -> RiskLevel.CRITICAL
            incident.durationSeconds >= 1800 && baseRisk == RiskLevel.LOW -> RiskLevel.MEDIUM
            else -> baseRisk
        }

        val sensorLabel = SensorType.displayName(incident.sensorType)
        val explanation = when {
            finalRisk == RiskLevel.CRITICAL ->
                "${incident.appName} accessed $sensorLabel in the background late at night (${hour}:00)."
            incident.sensorType == SensorType.BG_WAKEUP ->
                "${incident.appName} stayed active in the background for ${incident.durationSeconds / 60} min."
            else ->
                "${incident.appName} accessed $sensorLabel in the background without being on screen."
        }

        val recommendation = when (finalRisk) {
            RiskLevel.CRITICAL, RiskLevel.HIGH -> "KEEP_RESTRICTED"
            RiskLevel.LOW -> "REVIEW"
            else -> "REVIEW"
        }

        return RiskAssessmentResult(
            riskLevel = finalRisk,
            explanation = explanation,
            recommendation = recommendation,
            analyzedBy = "offline-rules"
        )
    }

    private fun offlineAnswerQuestion(
        question: String,
        incidents: List<SecurityIncidentEntity>
    ): String {
        if (incidents.isEmpty()) {
            return "All quiet — no unauthorized background activity has been recorded yet."
        }

        val q = question.lowercase(Locale.getDefault())
        val now = System.currentTimeMillis()
        val windowStart = when {
            "today" in q -> startOfTodayMs()
            "week" in q -> now - 7L * 86_400_000L
            else -> now - 30L * 86_400_000L
        }

        var filtered = incidents.filter { it.timestampMs >= windowStart }

        filtered = when {
            "mic" in q || "audio" in q || "record" in q ->
                filtered.filter { it.sensorType == SensorType.RECORD_AUDIO }
            "cam" in q || "camera" in q ->
                filtered.filter { it.sensorType == SensorType.CAMERA }
            "location" in q || "gps" in q ->
                filtered.filter {
                    it.sensorType == SensorType.FINE_LOCATION || it.sensorType == SensorType.BACKGROUND_LOCATION
                }
            "wake" in q || "battery" in q ->
                filtered.filter { it.sensorType == SensorType.BG_WAKEUP }
            "high" in q || "critical" in q || "risk" in q ->
                filtered.filter { it.riskLevel == RiskLevel.HIGH || it.riskLevel == RiskLevel.CRITICAL }
            else -> filtered
        }

        if (filtered.isEmpty()) {
            return "No matching background incidents were found for that query in your local logs."
        }

        val grouped = filtered.groupBy { it.appName }
            .entries
            .sortedByDescending { it.value.size }

        val restrictedCount = incidents.count { it.isRestricted }
        val pendingCount = incidents.count { it.actionTaken == "PENDING_APPROVAL" }

        return buildString {
            appendLine("Found ${filtered.size} matching incident(s) across ${grouped.size} app(s):")
            appendLine()
            grouped.take(6).forEach { (appName, items) ->
                val sensors = items.map { SensorType.displayName(it.sensorType) }.distinct().joinToString(", ")
                val topRisk = items.maxByOrNull { riskRank(it.riskLevel) }?.riskLevel ?: RiskLevel.LOW
                appendLine("• $appName: ${items.size} event(s) [$sensors] — $topRisk risk")
            }
            if ("summar" in q || "status" in q) {
                appendLine()
                append("Overall: $restrictedCount restricted event(s), $pendingCount pending approval.")
            }
        }.trim()
    }

    private fun callGemini(apiKey: String, model: String, payload: GeminiRequest): ApiOutcome {
        return try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            val bodyJson = json.encodeToString(GeminiRequest.serializer(), payload)
            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        400 -> "Invalid request or API key format (HTTP 400)."
                        401, 403 -> "API key rejected or lacks Gemini API access (HTTP ${response.code})."
                        404 -> "Model '$model' not found (HTTP 404)."
                        429 -> "Rate limit reached on Gemini API (HTTP 429)."
                        else -> "Gemini API error (HTTP ${response.code})."
                    }
                    return ApiOutcome.Failure(hint)
                }

                val parsed = json.decodeFromString(GeminiResponse.serializer(), raw)
                val text = parsed.candidates.firstOrNull()
                    ?.content?.parts?.firstOrNull()?.text.orEmpty()
                if (text.isBlank()) {
                    ApiOutcome.Failure("Gemini returned an empty response.")
                } else {
                    ApiOutcome.Success(text)
                }
            }
        } catch (_: Exception) {
            ApiOutcome.Failure("Network unavailable or request timed out.")
        }
    }

    private fun parseRiskJson(raw: String): RiskAssessmentPayload? {
        val trimmed = raw.trim()
        val jsonSlice = Regex("\\{[\\s\\S]*\\}").find(trimmed)?.value ?: return null
        return runCatching {
            json.decodeFromString(RiskAssessmentPayload.serializer(), jsonSlice)
        }.getOrNull()
    }

    private fun buildIncidentContext(incidents: List<SecurityIncidentEntity>): String {
        if (incidents.isEmpty()) return "No incidents recorded."
        return incidents.take(40).joinToString("\n") { inc ->
            "- ${formatTimestamp(inc.timestampMs)} | ${inc.appName} (${inc.packageName}) | " +
                "${inc.sensorType} | ${inc.durationSeconds}s | risk=${inc.riskLevel} | action=${inc.actionTaken}"
        }
    }

    private fun normalizeRiskLevel(level: String): String = when (level.uppercase(Locale.US)) {
        RiskLevel.LOW -> RiskLevel.LOW
        RiskLevel.MEDIUM -> RiskLevel.MEDIUM
        RiskLevel.HIGH -> RiskLevel.HIGH
        RiskLevel.CRITICAL -> RiskLevel.CRITICAL
        else -> RiskLevel.MEDIUM
    }

    private fun normalizeRecommendation(rec: String): String = when (rec.uppercase(Locale.US)) {
        "KEEP_RESTRICTED" -> "KEEP_RESTRICTED"
        "WHITELIST" -> "WHITELIST"
        else -> "REVIEW"
    }

    private fun riskRank(level: String): Int = when (level) {
        RiskLevel.CRITICAL -> 4
        RiskLevel.HIGH -> 3
        RiskLevel.MEDIUM -> 2
        else -> 1
    }

    private fun formatTimestamp(ms: Long): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
    }

    private fun startOfTodayMs(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private sealed class ApiOutcome {
        data class Success(val text: String) : ApiOutcome()
        data class Failure(val reason: String) : ApiOutcome()
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
