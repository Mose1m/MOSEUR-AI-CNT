package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages MOSEUR settings.
 * API key resolution order:
 *   1. User override saved locally in EncryptedSharedPreferences
 *   2. BuildConfig.GEMINI_API_KEY injected securely via the AI Studio Secrets panel (.env)
 */
class JarvisPreferences(context: Context) {

    private val appContext = context.applicationContext

    private val securePrefs: SharedPreferences by lazy {
        createEncryptedPrefs()
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        return runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            appContext.deleteSharedPreferences(SECURE_PREFS_NAME)
            runCatching {
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appContext,
                    SECURE_PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrElse {
                appContext.getSharedPreferences(SECURE_FALLBACK_NAME, Context.MODE_PRIVATE)
            }
        }
    }

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)

    private val _maskedApiKeyFlow = MutableStateFlow(computeMaskedKey())
    val maskedApiKeyFlow: StateFlow<String> = _maskedApiKeyFlow.asStateFlow()

    private val _hasApiKeyFlow = MutableStateFlow(!getApiKey().isNullOrBlank())
    val hasApiKeyFlow: StateFlow<Boolean> = _hasApiKeyFlow.asStateFlow()

    private val _wakeWordEnabledFlow = MutableStateFlow(isWakeWordEnabled())
    val wakeWordEnabledFlow: StateFlow<Boolean> = _wakeWordEnabledFlow.asStateFlow()

    private val _isDarkThemeFlow = MutableStateFlow(isDarkTheme())
    val isDarkThemeFlow: StateFlow<Boolean> = _isDarkThemeFlow.asStateFlow()

    private val _userNameFlow = MutableStateFlow(getUserName())
    val userNameFlow: StateFlow<String> = _userNameFlow.asStateFlow()

    private val _userTitleFlow = MutableStateFlow(getUserTitle())
    val userTitleFlow: StateFlow<String> = _userTitleFlow.asStateFlow()

    private val _userProgramFlow = MutableStateFlow(getUserProgram())
    val userProgramFlow: StateFlow<String> = _userProgramFlow.asStateFlow()

    private val _languageFlow = MutableStateFlow(getLanguage())
    val languageFlow: StateFlow<String> = _languageFlow.asStateFlow()

    private val _continuousHandsFreeFlow = MutableStateFlow(isContinuousHandsFree())
    val continuousHandsFreeFlow: StateFlow<Boolean> = _continuousHandsFreeFlow.asStateFlow()

    private fun getBuildDefaultKey(): String? {
        val raw = runCatching { BuildConfig.GEMINI_API_KEY }.getOrDefault("").trim()
        if (raw.isEmpty() || raw == PLACEHOLDER_KEY || raw == "null") return null
        return raw
    }

    fun getUserOverrideKey(): String? =
        securePrefs.getString(KEY_API_KEY, null)?.trim()?.ifBlank { null }

    fun getApiKey(): String? = getUserOverrideKey() ?: getBuildDefaultKey()

    fun isUsingDefaultKey(): Boolean =
        getUserOverrideKey() == null && getBuildDefaultKey() != null

    fun setApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) {
            clearApiKey()
            return
        }
        securePrefs.edit().putString(KEY_API_KEY, cleaned).apply()
        refreshKeyFlows()
    }

    fun clearApiKey() {
        securePrefs.edit().remove(KEY_API_KEY).apply()
        refreshKeyFlows()
    }

    /**
     * Always returns the single deep dark male voice locked for MOSEUR.
     */
    fun getVoice(): String = JarvisConstants.DEFAULT_VOICE

    /**
     * Assistant name is always locked to MOSEUR.
     */
    fun getAssistantName(): String = JarvisConstants.ASSISTANT_NAME

    fun isWakeWordEnabled(): Boolean = prefs.getBoolean(KEY_WAKE_WORD, true)

    fun setWakeWordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WAKE_WORD, enabled).apply()
        _wakeWordEnabledFlow.value = enabled
    }

    fun isDarkTheme(): Boolean = prefs.getBoolean(KEY_DARK_THEME, true)

    fun setDarkTheme(isDark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, isDark).apply()
        _isDarkThemeFlow.value = isDark
    }

    fun getUserName(): String =
        prefs.getString(KEY_USER_NAME, JarvisConstants.DEFAULT_USER_NAME)?.trim().orEmpty()

    fun setUserName(name: String) {
        val cleaned = name.trim()
        prefs.edit().putString(KEY_USER_NAME, cleaned).apply()
        _userNameFlow.value = cleaned
    }

    fun getUserTitle(): String =
        prefs.getString(KEY_USER_TITLE, JarvisConstants.DEFAULT_USER_TITLE)?.trim().orEmpty()

    fun setUserTitle(title: String) {
        val cleaned = title.trim()
        prefs.edit().putString(KEY_USER_TITLE, cleaned).apply()
        _userTitleFlow.value = cleaned
    }

    fun getUserProgram(): String =
        prefs.getString(KEY_USER_PROGRAM, JarvisConstants.DEFAULT_USER_PROGRAM)?.trim().orEmpty()

    fun setUserProgram(program: String) {
        val cleaned = program.trim()
        prefs.edit().putString(KEY_USER_PROGRAM, cleaned).apply()
        _userProgramFlow.value = cleaned
    }

    fun getLanguage(): String =
        prefs.getString(KEY_LANGUAGE, "auto")?.trim()?.lowercase().orEmpty().ifBlank { "auto" }

    fun setLanguage(lang: String) {
        val cleaned = lang.trim().lowercase().ifBlank { "auto" }
        prefs.edit().putString(KEY_LANGUAGE, cleaned).apply()
        _languageFlow.value = cleaned
    }

    fun isContinuousHandsFree(): Boolean = prefs.getBoolean(KEY_CONTINUOUS_HANDS_FREE, false)

    fun setContinuousHandsFree(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTINUOUS_HANDS_FREE, enabled).apply()
        _continuousHandsFreeFlow.value = enabled
    }

    fun hasShownBatteryPrompt(): Boolean = prefs.getBoolean(KEY_BATTERY_PROMPT_SHOWN, false)

    fun markBatteryPromptShown() {
        prefs.edit().putBoolean(KEY_BATTERY_PROMPT_SHOWN, true).apply()
    }

    private fun refreshKeyFlows() {
        _maskedApiKeyFlow.value = computeMaskedKey()
        _hasApiKeyFlow.value = !getApiKey().isNullOrBlank()
    }

    private fun computeMaskedKey(): String {
        val override = getUserOverrideKey()
        if (override != null) {
            return if (override.length <= 4) "custom" else "........" + override.takeLast(4)
        }
        val def = getBuildDefaultKey()
        if (def != null) {
            return "default · " + def.takeLast(4)
        }
        return "not set"
    }

    companion object {
        private const val PLACEHOLDER_KEY = "GEMINI_API_KEY_DEFAULT_VALUE"
        private const val SECURE_PREFS_NAME = "moseur_secure_prefs"
        private const val SECURE_FALLBACK_NAME = "moseur_secure_fallback"
        private const val SETTINGS_PREFS_NAME = "moseur_settings"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_TITLE = "user_title"
        private const val KEY_USER_PROGRAM = "user_program"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_CONTINUOUS_HANDS_FREE = "continuous_hands_free"
        private const val KEY_BATTERY_PROMPT_SHOWN = "battery_prompt_shown"
    }
}
