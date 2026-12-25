package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "speakmate_prefs")

data class LocalAppPrefs(
    val themeMode: String = "SYSTEM", // SYSTEM, LIGHT, DARK
    val dynamicColors: Boolean = false,
    val preferredVoiceName: String = "",
    val speechSpeed: Float = 1.0f,
    val fastAiMode: Boolean = true,
    val aiVoiceReplyEnabled: Boolean = true,
    val aiVoiceMode: String = "GEMINI_AI", // GEMINI_AI, DEVICE_FAST
    val aiVoicePersona: String = "Kore", // Kore, Puck, Aoede, Charon, Fenrir
    val startupSoundEnabled: Boolean = true,
    val aiCoachStyle: String = "ADVANCED_COACH", // ADVANCED_COACH, FRIENDLY_MENTOR, INTERVIEW_PRO
    val notificationPromptCompleted: Boolean = false,
    val localReminderEnabled: Boolean = false,
    val localReminderHour: Int = 20,
    val localReminderMinute: Int = 0,
    val dailyAiUsedDate: String = "",
    val dailyAiUsedCount: Int = 0,
    val dailyLessonGenUsedCount: Int = 0,
    val rewardedBonusAiCredits: Int = 0,
    val appLanguage: String = "en",
    val learningLanguage: String = "en"
)

class LocalPrefsDataStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val VOICE_NAME = stringPreferencesKey("preferred_voice_name")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val FAST_AI_MODE = booleanPreferencesKey("fast_ai_mode")
        val AI_VOICE_ENABLED = booleanPreferencesKey("ai_voice_reply_enabled")
        val AI_VOICE_MODE = stringPreferencesKey("ai_voice_mode")
        val AI_VOICE_PERSONA = stringPreferencesKey("ai_voice_persona")
        val STARTUP_SOUND_ENABLED = booleanPreferencesKey("startup_sound_enabled")
        val AI_COACH_STYLE = stringPreferencesKey("ai_coach_style")
        val NOTIFICATION_PROMPT_DONE = booleanPreferencesKey("notification_prompt_done")
        val LOCAL_REMINDER_ENABLED = booleanPreferencesKey("local_reminder_enabled")
        val LOCAL_REMINDER_HOUR = androidx.datastore.preferences.core.intPreferencesKey("local_reminder_hour")
        val LOCAL_REMINDER_MINUTE = androidx.datastore.preferences.core.intPreferencesKey("local_reminder_minute")
        val DAILY_AI_DATE = stringPreferencesKey("daily_ai_date")
        val DAILY_AI_COUNT = androidx.datastore.preferences.core.intPreferencesKey("daily_ai_count")
        val DAILY_GEN_COUNT = androidx.datastore.preferences.core.intPreferencesKey("daily_gen_count")
        val BONUS_CREDITS = androidx.datastore.preferences.core.intPreferencesKey("bonus_credits")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val LEARNING_LANGUAGE = stringPreferencesKey("learning_language")
    }

    val prefsFlow: Flow<LocalAppPrefs> = appContext.dataStore.data.map { prefs ->
        LocalAppPrefs(
            themeMode = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            dynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: false,
            preferredVoiceName = prefs[Keys.VOICE_NAME] ?: "",
            speechSpeed = prefs[Keys.SPEECH_SPEED] ?: 1.0f,
            fastAiMode = prefs[Keys.FAST_AI_MODE] ?: true,
            aiVoiceReplyEnabled = prefs[Keys.AI_VOICE_ENABLED] ?: true,
            aiVoiceMode = prefs[Keys.AI_VOICE_MODE] ?: "GEMINI_AI",
            aiVoicePersona = prefs[Keys.AI_VOICE_PERSONA] ?: "Kore",
            startupSoundEnabled = prefs[Keys.STARTUP_SOUND_ENABLED] ?: true,
            aiCoachStyle = prefs[Keys.AI_COACH_STYLE] ?: "ADVANCED_COACH",
            notificationPromptCompleted = prefs[Keys.NOTIFICATION_PROMPT_DONE] ?: false,
            localReminderEnabled = prefs[Keys.LOCAL_REMINDER_ENABLED] ?: false,
            localReminderHour = prefs[Keys.LOCAL_REMINDER_HOUR] ?: 20,
            localReminderMinute = prefs[Keys.LOCAL_REMINDER_MINUTE] ?: 0,
            dailyAiUsedDate = prefs[Keys.DAILY_AI_DATE] ?: "",
            dailyAiUsedCount = prefs[Keys.DAILY_AI_COUNT] ?: 0,
            dailyLessonGenUsedCount = prefs[Keys.DAILY_GEN_COUNT] ?: 0,
            rewardedBonusAiCredits = prefs[Keys.BONUS_CREDITS] ?: 0,
            appLanguage = prefs[Keys.APP_LANGUAGE] ?: "",
            learningLanguage = prefs[Keys.LEARNING_LANGUAGE] ?: "en"
        )
    }

    suspend fun setThemeMode(mode: String) {
        appContext.dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setDynamicColors(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.DYNAMIC_COLORS] = enabled }
    }

    suspend fun setVoiceSettings(voiceName: String, speed: Float) {
        appContext.dataStore.edit {
            it[Keys.VOICE_NAME] = voiceName
            it[Keys.SPEECH_SPEED] = speed.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun setFastAiMode(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.FAST_AI_MODE] = enabled }
    }

    suspend fun setAiVoicePreferences(
        enabled: Boolean? = null,
        mode: String? = null,
        persona: String? = null
    ) {
        appContext.dataStore.edit { prefs ->
            enabled?.let { prefs[Keys.AI_VOICE_ENABLED] = it }
            mode?.let { prefs[Keys.AI_VOICE_MODE] = it }
            persona?.let { prefs[Keys.AI_VOICE_PERSONA] = it }
        }
    }

    suspend fun setStartupSoundEnabled(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.STARTUP_SOUND_ENABLED] = enabled }
    }

    suspend fun setAiCoachStyle(style: String) {
        appContext.dataStore.edit { it[Keys.AI_COACH_STYLE] = style }
    }

    suspend fun saveNotificationReminderChoice(
        completed: Boolean,
        enabled: Boolean,
        hour: Int,
        minute: Int
    ) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_PROMPT_DONE] = completed
            prefs[Keys.LOCAL_REMINDER_ENABLED] = enabled
            prefs[Keys.LOCAL_REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.LOCAL_REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun recordAiUsage(todayIso: String, isLessonGen: Boolean) {
        appContext.dataStore.edit { prefs ->
            val currentDate = prefs[Keys.DAILY_AI_DATE] ?: ""
            if (currentDate != todayIso) {
                prefs[Keys.DAILY_AI_DATE] = todayIso
                prefs[Keys.DAILY_AI_COUNT] = if (isLessonGen) 0 else 1
                prefs[Keys.DAILY_GEN_COUNT] = if (isLessonGen) 1 else 0
            } else if (isLessonGen) {
                prefs[Keys.DAILY_GEN_COUNT] = (prefs[Keys.DAILY_GEN_COUNT] ?: 0) + 1
            } else {
                val bonus = prefs[Keys.BONUS_CREDITS] ?: 0
                if (bonus > 0) {
                    prefs[Keys.BONUS_CREDITS] = bonus - 1
                } else {
                    prefs[Keys.DAILY_AI_COUNT] = (prefs[Keys.DAILY_AI_COUNT] ?: 0) + 1
                }
            }
        }
    }

    suspend fun grantRewardedBonusCredits(amount: Int) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.BONUS_CREDITS] = (prefs[Keys.BONUS_CREDITS] ?: 0) + amount
        }
    }

    suspend fun setAppLanguage(languageCode: String) {
        val normalized = com.example.core.AppLanguage.fromCode(languageCode)
        com.example.core.AppLocaleHelper.saveLanguage(appContext, normalized)
        appContext.dataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = normalized.code
        }
    }

    suspend fun setLearningLanguage(languageCode: String) {
        val normalized = com.example.core.LearningLanguage.fromCode(languageCode)
        appContext.dataStore.edit { prefs ->
            prefs[Keys.LEARNING_LANGUAGE] = normalized.code
        }
    }
}
