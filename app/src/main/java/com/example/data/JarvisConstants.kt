package com.example.data

/**
 * Core app-wide constants for Hey Moseur wake phrases, Gemini Live endpoint, voices, and languages.
 */
object JarvisConstants {
    const val DEFAULT_ASSISTANT_NAME = "Moseur"
    const val CREATOR_NAME = "Moseur Rahaman Mondal"
    const val DEFAULT_USER_NAME = "Moseur"

    /**
     * Phrases guaranteed to exist in the Vosk small-en-us dictionary.
     */
    val WAKE_PHRASES: List<String> = listOf(
        "hey jarvis",
        "ok jarvis",
        "jarvis",
        "hey buddy",
        "ok buddy",
        "hey boss",
        "ok boss",
        "hello boss"
    )

    val WAKE_PRESETS: List<Pair<String, List<String>>> = listOf(
        "all" to WAKE_PHRASES,
        "hey jarvis" to listOf("hey jarvis", "ok jarvis", "jarvis"),
        "hey buddy" to listOf("hey buddy", "ok buddy"),
        "hey boss" to listOf("hey boss", "ok boss", "hello boss")
    )

    const val VOSK_MODEL_ZIP_URL =
        "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    const val GEMINI_MODEL = "models/gemini-3.1-flash-live-preview"
    const val GEMINI_WS_ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    const val DEFAULT_VOICE = "Kore"
    val FEMALE_VOICES: Set<String> = setOf("Kore", "Aoede", "Leda", "Zephyr")
    val ALL_VOICES: List<String> = listOf(
        "Aoede",
        "Charon",
        "Kore",
        "Fenrir",
        "Puck",
        "Leda",
        "Orus",
        "Zephyr"
    )

    val ALL_LANGUAGES: List<String> = listOf(
        "auto",
        "bengali",
        "banglish",
        "hindi",
        "hinglish",
        "english"
    )
}
