package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AiProviderType
import com.example.domain.AppLanguage
import com.example.domain.SmartMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_prefs")

data class JarvisSettingsState(
    val assistantName: String = "J.A.R.V.I.S.",
    val language: AppLanguage = AppLanguage.FA,
    val smartMode: SmartMode = SmartMode.NORMAL,
    val activeProvider: AiProviderType = AiProviderType.GEMINI,
    val geminiEnabled: Boolean = true,
    val geminiModel: String = "gemini-2.5-flash",
    val openAiEnabled: Boolean = false,
    val openAiBaseUrl: String = "https://api.openai.com/v1",
    val openAiModel: String = "gpt-4o-mini",
    val autoFallbackEnabled: Boolean = true,
    val streamingEnabled: Boolean = true,
    val monthlyCostLimitUsd: Double = 5.0,
    val voiceEnabled: Boolean = true,
    val voiceSpeed: Float = 0.95f,
    val voicePitch: Float = 0.85f,
    val preferredPersianVoiceName: String = "",
    val preferredEnglishVoiceName: String = "",
    val detailedResponses: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val memoryEnabled: Boolean = true,
    val offlineModeForced: Boolean = false,
    val fontScale: Float = 1.0f,
    // Morning Alarm
    val alarmEnabled: Boolean = true,
    val alarmHour: Int = 5,
    val alarmMinute: Int = 0,
    val alarmRepeatDaysCsv: String = "1,2,3,4,5,6,7",
    val alarmSnoozeMinutes: Int = 5,
    val alarmGreeting: String = "صبح بخیر. ساعت پنج صبحه. وقتشه بیدار بشی و روزت رو شروع کنی.",
    val alarmSoundUri: String = "",
    val alarmAutoBriefing: Boolean = true,
    val alarmFullScreenWake: Boolean = true,
    val alarmIncludeMovement: Boolean = true,
    // News & Weather
    val weatherCity: String = "Tehran",
    val newsAutoReadAloud: Boolean = false,
    // Safety & Emergency ID
    val emergencyMedicalId: String = "",
    val safeJourneyActive: Boolean = false,
    val safeJourneyTargetMinutes: Int = 30,
    val safeJourneyStartedAt: Long = 0L,
    // Smart Home & Cloud Sync
    val homeAssistantUrl: String = "",
    val cloudSyncEnabled: Boolean = false,
    val cloudSyncEndpoint: String = "",
    val lastSyncMillis: Long = 0L
)

class JarvisPreferencesRepository(private val context: Context) {

    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val LANGUAGE = stringPreferencesKey("language")
        val SMART_MODE = stringPreferencesKey("smart_mode")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val GEMINI_ENABLED = booleanPreferencesKey("gemini_enabled")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val OPENAI_ENABLED = booleanPreferencesKey("openai_enabled")
        val OPENAI_BASE_URL = stringPreferencesKey("openai_base_url")
        val OPENAI_MODEL = stringPreferencesKey("openai_model")
        val AUTO_FALLBACK = booleanPreferencesKey("auto_fallback")
        val STREAMING = booleanPreferencesKey("streaming")
        val COST_LIMIT = doublePreferencesKey("cost_limit")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_FA = stringPreferencesKey("voice_fa")
        val VOICE_EN = stringPreferencesKey("voice_en")
        val DETAILED_RESPONSES = booleanPreferencesKey("detailed_responses")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val OFFLINE_FORCED = booleanPreferencesKey("offline_forced")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val ALARM_ENABLED = booleanPreferencesKey("alarm_enabled")
        val ALARM_HOUR = intPreferencesKey("alarm_hour")
        val ALARM_MINUTE = intPreferencesKey("alarm_minute")
        val ALARM_DAYS = stringPreferencesKey("alarm_days")
        val ALARM_SNOOZE = intPreferencesKey("alarm_snooze")
        val ALARM_GREETING = stringPreferencesKey("alarm_greeting")
        val ALARM_SOUND_URI = stringPreferencesKey("alarm_sound_uri")
        val ALARM_AUTO_BRIEFING = booleanPreferencesKey("alarm_auto_briefing")
        val ALARM_FULLSCREEN = booleanPreferencesKey("alarm_fullscreen")
        val ALARM_MOVEMENT = booleanPreferencesKey("alarm_movement")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val NEWS_AUTO_READ = booleanPreferencesKey("news_auto_read")
        val EMERGENCY_ID = stringPreferencesKey("emergency_id")
        val SAFE_JOURNEY_ACTIVE = booleanPreferencesKey("safe_journey_active")
        val SAFE_JOURNEY_MINS = intPreferencesKey("safe_journey_mins")
        val SAFE_JOURNEY_START = longPreferencesKey("safe_journey_start")
        val HA_URL = stringPreferencesKey("ha_url")
        val CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val CLOUD_SYNC_ENDPOINT = stringPreferencesKey("cloud_sync_endpoint")
        val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
    }

    val settingsFlow: Flow<JarvisSettingsState> = context.jarvisDataStore.data.map { p ->
        JarvisSettingsState(
            assistantName = p[Keys.ASSISTANT_NAME] ?: "J.A.R.V.I.S.",
            language = when (p[Keys.LANGUAGE]) {
                "en" -> AppLanguage.EN
                "auto" -> AppLanguage.AUTO
                else -> AppLanguage.FA
            },
            smartMode = SmartMode.fromId(p[Keys.SMART_MODE]),
            activeProvider = AiProviderType.fromId(p[Keys.ACTIVE_PROVIDER]),
            geminiEnabled = p[Keys.GEMINI_ENABLED] ?: true,
            geminiModel = p[Keys.GEMINI_MODEL] ?: "gemini-2.5-flash",
            openAiEnabled = p[Keys.OPENAI_ENABLED] ?: false,
            openAiBaseUrl = p[Keys.OPENAI_BASE_URL] ?: "https://api.openai.com/v1",
            openAiModel = p[Keys.OPENAI_MODEL] ?: "gpt-4o-mini",
            autoFallbackEnabled = p[Keys.AUTO_FALLBACK] ?: true,
            streamingEnabled = p[Keys.STREAMING] ?: true,
            monthlyCostLimitUsd = p[Keys.COST_LIMIT] ?: 5.0,
            voiceEnabled = p[Keys.VOICE_ENABLED] ?: true,
            voiceSpeed = p[Keys.VOICE_SPEED] ?: 0.95f,
            voicePitch = p[Keys.VOICE_PITCH] ?: 0.85f,
            preferredPersianVoiceName = p[Keys.VOICE_FA] ?: "",
            preferredEnglishVoiceName = p[Keys.VOICE_EN] ?: "",
            detailedResponses = p[Keys.DETAILED_RESPONSES] ?: true,
            wakeWordEnabled = p[Keys.WAKE_WORD_ENABLED] ?: false,
            memoryEnabled = p[Keys.MEMORY_ENABLED] ?: true,
            offlineModeForced = p[Keys.OFFLINE_FORCED] ?: false,
            fontScale = p[Keys.FONT_SCALE] ?: 1.0f,
            alarmEnabled = p[Keys.ALARM_ENABLED] ?: true,
            alarmHour = p[Keys.ALARM_HOUR] ?: 5,
            alarmMinute = p[Keys.ALARM_MINUTE] ?: 0,
            alarmRepeatDaysCsv = p[Keys.ALARM_DAYS] ?: "1,2,3,4,5,6,7",
            alarmSnoozeMinutes = p[Keys.ALARM_SNOOZE] ?: 5,
            alarmGreeting = p[Keys.ALARM_GREETING]
                ?: "صبح بخیر. ساعت پنج صبحه. وقتشه بیدار بشی و روزت رو شروع کنی.",
            alarmSoundUri = p[Keys.ALARM_SOUND_URI] ?: "",
            alarmAutoBriefing = p[Keys.ALARM_AUTO_BRIEFING] ?: true,
            alarmFullScreenWake = p[Keys.ALARM_FULLSCREEN] ?: true,
            alarmIncludeMovement = p[Keys.ALARM_MOVEMENT] ?: true,
            weatherCity = p[Keys.WEATHER_CITY] ?: "Tehran",
            newsAutoReadAloud = p[Keys.NEWS_AUTO_READ] ?: false,
            emergencyMedicalId = p[Keys.EMERGENCY_ID] ?: "",
            safeJourneyActive = p[Keys.SAFE_JOURNEY_ACTIVE] ?: false,
            safeJourneyTargetMinutes = p[Keys.SAFE_JOURNEY_MINS] ?: 30,
            safeJourneyStartedAt = p[Keys.SAFE_JOURNEY_START] ?: 0L,
            homeAssistantUrl = p[Keys.HA_URL] ?: "",
            cloudSyncEnabled = p[Keys.CLOUD_SYNC_ENABLED] ?: false,
            cloudSyncEndpoint = p[Keys.CLOUD_SYNC_ENDPOINT] ?: "",
            lastSyncMillis = p[Keys.LAST_SYNC_MILLIS] ?: 0L
        )
    }

    suspend fun update(block: suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.jarvisDataStore.edit { block(it) }
    }

    suspend fun setAssistantName(name: String) = update { it[Keys.ASSISTANT_NAME] = name.ifBlank { "J.A.R.V.I.S." } }
    suspend fun setLanguage(lang: AppLanguage) = update { it[Keys.LANGUAGE] = lang.code }
    suspend fun setSmartMode(mode: SmartMode) = update { it[Keys.SMART_MODE] = mode.id }
    suspend fun setActiveProvider(provider: AiProviderType) = update { it[Keys.ACTIVE_PROVIDER] = provider.id }
    suspend fun setGeminiConfig(enabled: Boolean, model: String) = update {
        it[Keys.GEMINI_ENABLED] = enabled
        it[Keys.GEMINI_MODEL] = model
    }
    suspend fun setOpenAiConfig(enabled: Boolean, baseUrl: String, model: String) = update {
        it[Keys.OPENAI_ENABLED] = enabled
        it[Keys.OPENAI_BASE_URL] = baseUrl.trimEnd('/')
        it[Keys.OPENAI_MODEL] = model
    }
    suspend fun setAutoFallback(enabled: Boolean) = update { it[Keys.AUTO_FALLBACK] = enabled }
    suspend fun setStreaming(enabled: Boolean) = update { it[Keys.STREAMING] = enabled }
    suspend fun setMonthlyCostLimit(limit: Double) = update { it[Keys.COST_LIMIT] = limit }
    suspend fun setVoiceConfig(enabled: Boolean, speed: Float, pitch: Float, detailed: Boolean) = update {
        it[Keys.VOICE_ENABLED] = enabled
        it[Keys.VOICE_SPEED] = speed
        it[Keys.VOICE_PITCH] = pitch
        it[Keys.DETAILED_RESPONSES] = detailed
    }
    suspend fun setPreferredVoices(faName: String, enName: String) = update {
        it[Keys.VOICE_FA] = faName
        it[Keys.VOICE_EN] = enName
    }
    suspend fun setWakeWordEnabled(enabled: Boolean) = update { it[Keys.WAKE_WORD_ENABLED] = enabled }
    suspend fun setMemoryEnabled(enabled: Boolean) = update { it[Keys.MEMORY_ENABLED] = enabled }
    suspend fun setOfflineForced(forced: Boolean) = update { it[Keys.OFFLINE_FORCED] = forced }
    suspend fun setFontScale(scale: Float) = update { it[Keys.FONT_SCALE] = scale }

    suspend fun setMorningAlarm(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        daysCsv: String,
        snoozeMinutes: Int,
        greeting: String,
        soundUri: String,
        autoBriefing: Boolean,
        fullScreenWake: Boolean,
        includeMovement: Boolean
    ) = update {
        it[Keys.ALARM_ENABLED] = enabled
        it[Keys.ALARM_HOUR] = hour
        it[Keys.ALARM_MINUTE] = minute
        it[Keys.ALARM_DAYS] = daysCsv
        it[Keys.ALARM_SNOOZE] = snoozeMinutes
        it[Keys.ALARM_GREETING] = greeting
        it[Keys.ALARM_SOUND_URI] = soundUri
        it[Keys.ALARM_AUTO_BRIEFING] = autoBriefing
        it[Keys.ALARM_FULLSCREEN] = fullScreenWake
        it[Keys.ALARM_MOVEMENT] = includeMovement
    }

    suspend fun setWeatherCity(city: String) = update { it[Keys.WEATHER_CITY] = city }
    suspend fun setEmergencyMedicalId(idText: String) = update { it[Keys.EMERGENCY_ID] = idText }
    suspend fun setSafeJourney(active: Boolean, targetMins: Int, startedAt: Long) = update {
        it[Keys.SAFE_JOURNEY_ACTIVE] = active
        it[Keys.SAFE_JOURNEY_MINS] = targetMins
        it[Keys.SAFE_JOURNEY_START] = startedAt
    }
    suspend fun setHomeAssistantUrl(url: String) = update { it[Keys.HA_URL] = url.trimEnd('/') }
    suspend fun setCloudSync(enabled: Boolean, endpoint: String, lastSync: Long? = null) = update {
        it[Keys.CLOUD_SYNC_ENABLED] = enabled
        it[Keys.CLOUD_SYNC_ENDPOINT] = endpoint.trim()
        if (lastSync != null) it[Keys.LAST_SYNC_MILLIS] = lastSync
    }

    suspend fun resetAll() {
        context.jarvisDataStore.edit { it.clear() }
    }
}
