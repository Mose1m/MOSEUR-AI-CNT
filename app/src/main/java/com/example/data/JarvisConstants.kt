package com.example.data

/**
 * Core app-wide constants exclusively branded for MOSEUR.
 */
object JarvisConstants {
    const val ASSISTANT_NAME = "MOSEUR"
    const val CREATOR_NAME = "Moseur Rahaman Mandal"

    // Owner contact endpoints
    const val OWNER_WHATSAPP_NUMBER = "447367114400"
    const val OWNER_WHATSAPP_DISPLAY = "+44 7367114400"
    const val OWNER_INSTAGRAM_USERNAME = "its__moseur__heart.__.royal_07"
    const val OWNER_INSTAGRAM_URL = "https://www.instagram.com/its__moseur__heart.__.royal_07/"

    const val DEFAULT_USER_NAME = "Boss"
    const val DEFAULT_USER_TITLE = "boss"
    const val DEFAULT_USER_PROGRAM =
        "Greet the user warmly using their name and title, then ask how you can help."

    /**
     * Single deep dark male voice locked for MOSEUR.
     */
    const val DEFAULT_VOICE = "Charon"
    const val VOICE_LABEL = "charon · deep male"

    const val VOSK_MODEL_ZIP_URL =
        "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    const val GEMINI_MODEL = "models/gemini-3.1-flash-live-preview"
    const val GEMINI_WS_ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    val ALL_LANGUAGES: List<String> = listOf(
        "auto",
        "bengali",
        "banglish",
        "hindi",
        "hinglish",
        "english"
    )
}
