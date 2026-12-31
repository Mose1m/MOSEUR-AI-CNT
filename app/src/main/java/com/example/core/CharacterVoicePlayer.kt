package com.example.core

import android.content.Context
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Optional user-configured Character Voice API client (ElevenLabs or OpenAI-compatible TTS).
 * Zero API keys are hardcoded — the owner enters their own key & Voice ID inside app Settings.
 */
class CharacterVoicePlayer(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private var mediaPlayer: MediaPlayer? = null

    suspend fun speakWithCustomApi(
        text: String,
        provider: String, // "ELEVENLABS" | "OPENAI_COMPAT"
        endpointBase: String,
        apiKey: String,
        voiceId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || voiceId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter both API Key and Voice ID in Settings."))
        }
        val safeBase = endpointBase.trim().trimEnd('/')
        val request = if (provider == "OPENAI_COMPAT") {
            val url = if (safeBase.isNotBlank()) "$safeBase/v1/audio/speech" else "https://api.openai.com/v1/audio/speech"
            val payload = JSONObject()
                .put("model", "tts-1")
                .put("input", text.take(500))
                .put("voice", voiceId.trim())
                .toString()
            Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
        } else {
            val url = if (safeBase.isNotBlank()) {
                "$safeBase/v1/text-to-speech/${voiceId.trim()}"
            } else {
                "https://api.elevenlabs.io/v1/text-to-speech/${voiceId.trim()}"
            }
            val payload = JSONObject()
                .put("text", text.take(500))
                .put("model_id", "eleven_multilingual_v2")
                .toString()
            Request.Builder()
                .url(url)
                .addHeader("xi-api-key", apiKey.trim())
                .addHeader("Accept", "audio/mpeg")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
        }

        runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Voice API HTTP ${resp.code}: ${resp.message}")
                }
                val bytes = resp.body?.bytes() ?: error("Empty audio response")
                val cacheFile = File(context.cacheDir, "moseur_custom_voice.mp3")
                cacheFile.writeBytes(bytes)
                withContext(Dispatchers.Main) {
                    stop()
                    mediaPlayer = MediaPlayer().apply {
                        setDataSource(cacheFile.absolutePath)
                        setOnCompletionListener { mp ->
                            runCatching { mp.release() }
                            if (mediaPlayer === mp) mediaPlayer = null
                        }
                        prepare()
                        start()
                    }
                }
            }
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }
}
