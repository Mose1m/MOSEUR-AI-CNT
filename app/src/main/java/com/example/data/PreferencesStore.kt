package com.example.data

import android.content.Context
import com.example.model.AutonomyMode
import com.example.model.DisciplineMode
import com.example.model.MusiSettings
import com.example.model.OpticalStyle
import com.example.model.VoiceLocaleOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.TimeZone

class PreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("hey_musi_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<MusiSettings> = _settings.asStateFlow()

    private fun loadSettings(): MusiSettings {
        val defaultTz = TimeZone.getDefault().id.ifBlank { "Asia/Kolkata" }
        return MusiSettings(
            timezone = prefs.getString("timezone", defaultTz) ?: defaultTz,
            personalTimeRange = prefs.getString("personal_time", "13:00-15:00") ?: "13:00-15:00",
            workPrepTime = prefs.getString("work_prep", "14:50") ?: "14:50",
            workStartTime = prefs.getString("work_start", "15:00") ?: "15:00",
            focusReviewTime = prefs.getString("focus_review", "15:10") ?: "15:10",
            uploadCadenceDays = prefs.getInt("upload_cadence", 3),
            spendingLimitInr = 0,
            autonomyMode = enumOrDefault(prefs.getString("autonomy", null), AutonomyMode.BALANCED),
            disciplineMode = enumOrDefault(prefs.getString("discipline", null), DisciplineMode.CONTEXTUAL),
            opticalStyle = enumOrDefault(prefs.getString("optical_style", null), OpticalStyle.MUSI_CORE),
            voiceLocale = enumOrDefault(prefs.getString("voice_locale", null), VoiceLocaleOption.HINGLISH),
            ttsSpeechRate = prefs.getFloat("tts_rate", 1.0f),
            ttsPitch = prefs.getFloat("tts_pitch", 1.0f),
            quietMode = prefs.getBoolean("quiet_mode", false),
            recordingMode = prefs.getBoolean("recording_mode", false),
            dndMode = prefs.getBoolean("dnd_mode", false),
            privacyPaused = prefs.getBoolean("privacy_paused", false),
            reducedMotion = prefs.getBoolean("reduced_motion", false),
            audioTactility = prefs.getBoolean("audio_tactility", true),
            wakePhraseEnabled = run {
                val migrated = prefs.getBoolean("wake_v3_stable_migrated", false)
                if (!migrated) {
                    prefs.edit().putBoolean("wake_v3_stable_migrated", true).putBoolean("wake_phrase", false).apply()
                    false
                } else {
                    prefs.getBoolean("wake_phrase", false)
                }
            },
            advancedVisualRequested = prefs.getBoolean("advanced_visual", false),
            assistantName = prefs.getString("assistant_name", "Moseur") ?: "Moseur",
            creatorName = prefs.getString("creator_name", "Moseur Rahaman Mondal") ?: "Moseur Rahaman Mondal",
            customWakeWords = prefs.getString("custom_wake_words", "hey moseur, he moseur, moseur, hey muchi, হে মোসৌর, মোসৌর, হে মোসিউর, হে মুচি, हे मोसौर, हे मोसियर")
                ?: "hey moseur, he moseur, moseur, hey muchi, হে মোসৌর, মোসৌর, হে মোসিউর, হে মুচি, हे मोसौर, हे मोसियर",
            customPersona = prefs.getString("custom_persona", "Calm, sharp, loyal mobile assistant speaking naturally in English, Bengali, Hindi, and Hinglish.")
                ?: "Calm, sharp, loyal mobile assistant speaking naturally in English, Bengali, Hindi, and Hinglish.",
            voiceProvider = prefs.getString("voice_provider", "PHONE_TTS") ?: "PHONE_TTS",
            selectedTtsVoiceName = prefs.getString("tts_voice_name", "") ?: "",
            customVoiceApiKey = prefs.getString("custom_voice_api_key", "") ?: "",
            customVoiceId = prefs.getString("custom_voice_id", "") ?: "",
            customVoiceEndpoint = prefs.getString("custom_voice_endpoint", "") ?: "",
            aiProvider = prefs.getString("ai_provider", "FIREBASE_GEMINI") ?: "FIREBASE_GEMINI",
            customAiEndpoint = prefs.getString("custom_ai_endpoint", "https://openrouter.ai/api/v1") ?: "https://openrouter.ai/api/v1",
            customAiModel = prefs.getString("custom_ai_model", "openai/gpt-4o-mini") ?: "openai/gpt-4o-mini",
            customAiApiKey = prefs.getString("custom_ai_api_key", "") ?: ""
        )
    }

    fun update(transform: (MusiSettings) -> MusiSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString("timezone", next.timezone)
            .putString("personal_time", next.personalTimeRange)
            .putString("work_prep", next.workPrepTime)
            .putString("work_start", next.workStartTime)
            .putString("focus_review", next.focusReviewTime)
            .putInt("upload_cadence", next.uploadCadenceDays)
            .putString("autonomy", next.autonomyMode.name)
            .putString("discipline", next.disciplineMode.name)
            .putString("optical_style", next.opticalStyle.name)
            .putString("voice_locale", next.voiceLocale.name)
            .putFloat("tts_rate", next.ttsSpeechRate)
            .putFloat("tts_pitch", next.ttsPitch)
            .putBoolean("quiet_mode", next.quietMode)
            .putBoolean("recording_mode", next.recordingMode)
            .putBoolean("dnd_mode", next.dndMode)
            .putBoolean("privacy_paused", next.privacyPaused)
            .putBoolean("reduced_motion", next.reducedMotion)
            .putBoolean("audio_tactility", next.audioTactility)
            .putBoolean("wake_phrase", next.wakePhraseEnabled)
            .putBoolean("advanced_visual", next.advancedVisualRequested)
            .putString("assistant_name", next.assistantName)
            .putString("creator_name", next.creatorName)
            .putString("custom_wake_words", next.customWakeWords)
            .putString("custom_persona", next.customPersona)
            .putString("voice_provider", next.voiceProvider)
            .putString("tts_voice_name", next.selectedTtsVoiceName)
            .putString("custom_voice_api_key", next.customVoiceApiKey)
            .putString("custom_voice_id", next.customVoiceId)
            .putString("custom_voice_endpoint", next.customVoiceEndpoint)
            .putString("ai_provider", next.aiProvider)
            .putString("custom_ai_endpoint", next.customAiEndpoint)
            .putString("custom_ai_model", next.customAiModel)
            .putString("custom_ai_api_key", next.customAiApiKey)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, fallback: T): T {
        if (name == null) return fallback
        return enumValues<T>().firstOrNull { it.name == name } ?: fallback
    }
}
