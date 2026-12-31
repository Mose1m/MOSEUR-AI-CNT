package com.example.core

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.local.PronunciationEntity
import com.example.model.VoiceLocaleOption
import java.util.Locale

private const val TAG = "VoiceEngine"

/**
 * Resilient, continuous SpeechRecognizer + TextToSpeech engine.
 * Recreates SpeechRecognizer on BUSY/CLIENT/SERVER errors (common on ColorOS/Realme/OnePlus)
 * and supports a follow-up conversation window so users don't have to tap the mic or repeat
 * the wake word on every turn.
 */
class VoiceEngine(
    private val context: Context,
    private val onListeningStateChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onRmsLevel: (Float) -> Unit,
    private val onVoiceError: (String) -> Unit,
    private val shouldAutoRestartWakeLoop: () -> Boolean,
    private val isQuietSuppressed: () -> Boolean
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var isListeningNow: Boolean = false
    private var isSpeakingNow: Boolean = false
    private var pausedForBackground: Boolean = false
    private var released: Boolean = false
    private var consecutiveErrors: Int = 0
    private var currentLocale: VoiceLocaleOption = VoiceLocaleOption.HINGLISH
    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f
    private var selectedVoiceName: String = ""
    private var pronunciations: List<PronunciationEntity> = emptyList()
    private var toneGenerator: ToneGenerator? = null

    private val restartRunnable = Runnable {
        if (!released && !pausedForBackground && !isSpeakingNow && shouldAutoRestartWakeLoop()) {
            startListeningInternal(currentLocale)
        }
    }

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }
        runCatching {
            toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 42)
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            applyTtsConfig()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeakingNow = true
                }

                override fun onDone(utteranceId: String?) {
                    isSpeakingNow = false
                    mainHandler.post { scheduleRestart(450L) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeakingNow = false
                    mainHandler.post { scheduleRestart(700L) }
                }
            })
        }
    }

    fun updateVoicePreferences(
        locale: VoiceLocaleOption,
        rate: Float,
        pitch: Float,
        dictionary: List<PronunciationEntity>,
        voiceName: String = ""
    ) {
        currentLocale = locale
        speechRate = rate.coerceIn(0.6f, 1.5f)
        speechPitch = pitch.coerceIn(0.6f, 1.4f)
        pronunciations = dictionary
        selectedVoiceName = voiceName
        if (ttsReady) applyTtsConfig()
    }

    fun getAvailableVoiceNames(): List<String> {
        if (!ttsReady) return emptyList()
        return runCatching {
            tts?.voices
                ?.filter { !it.isNetworkConnectionRequired }
                ?.map { it.name }
                ?.sorted()
                ?.take(30)
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun applyTtsConfig() {
        val targetLocale = Locale.forLanguageTag(currentLocale.languageTag)
        tts?.language = targetLocale
        if (selectedVoiceName.isNotBlank()) {
            val match = runCatching { tts?.voices?.firstOrNull { it.name == selectedVoiceName } }.getOrNull()
            if (match != null) runCatching { tts?.voice = match }
        }
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(speechPitch)
    }

    fun playTone(type: String, tactilityEnabled: Boolean) {
        if (!tactilityEnabled || isQuietSuppressed()) return
        val tone = when (type) {
            "wake" -> ToneGenerator.TONE_PROP_BEEP
            "ok" -> ToneGenerator.TONE_PROP_ACK
            "warn" -> ToneGenerator.TONE_PROP_BEEP2
            "stop" -> ToneGenerator.TONE_PROP_NACK
            else -> ToneGenerator.TONE_PROP_BEEP
        }
        runCatching { toneGenerator?.startTone(tone, 85) }
    }

    fun speak(text: String) {
        if (isQuietSuppressed() || !ttsReady) {
            scheduleRestart(500L)
            return
        }
        stopListeningInternal()
        var spoken = text
            .replace(Regex("""\[.*?]"""), "")
            .replace(Regex("""[*_`#]+"""), "")
            .replace("\n", ". ")
            .trim()
        pronunciations.forEach { entry ->
            if (entry.term.isNotBlank() && entry.spokenForm.isNotBlank()) {
                spoken = spoken.replace(entry.term, entry.spokenForm, ignoreCase = true)
            }
        }
        if (spoken.isNotBlank()) {
            isSpeakingNow = true
            val res = runCatching {
                tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "moseur_reply_${System.currentTimeMillis()}")
            }.getOrDefault(TextToSpeech.ERROR)
            if (res == TextToSpeech.ERROR) {
                isSpeakingNow = false
                scheduleRestart(600L)
            }
        } else {
            scheduleRestart(500L)
        }
    }

    fun restartWakeLoopIfNeeded(delayMs: Long = 550L) {
        mainHandler.post { scheduleRestart(delayMs) }
    }

    fun pauseForBackground() {
        pausedForBackground = true
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.post { destroyRecognizer() }
    }

    fun resumeFromBackground() {
        pausedForBackground = false
        if (shouldAutoRestartWakeLoop() && !isSpeakingNow) {
            mainHandler.post { scheduleRestart(500L) }
        }
    }

    fun stopSpeaking() {
        isSpeakingNow = false
        runCatching { tts?.stop() }
    }

    fun startListening(locale: VoiceLocaleOption = currentLocale) {
        currentLocale = locale
        stopSpeaking()
        pausedForBackground = false
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.post { startListeningInternal(locale) }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (released || pausedForBackground || isSpeakingNow) return
        mainHandler.removeCallbacks(restartRunnable)
        if (shouldAutoRestartWakeLoop()) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private fun destroyRecognizer() {
        runCatching { speechRecognizer?.cancel() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        isListeningNow = false
        onListeningStateChanged(false)
        onRmsLevel(0f)
    }

    private fun stopListeningInternal() {
        mainHandler.removeCallbacks(restartRunnable)
        runCatching { speechRecognizer?.stopListening() }
        runCatching { speechRecognizer?.cancel() }
        isListeningNow = false
        onListeningStateChanged(false)
        onRmsLevel(0f)
    }

    private fun startListeningInternal(locale: VoiceLocaleOption) {
        if (released || pausedForBackground) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onVoiceError("On-device SpeechRecognizer unavailable on this device. Use text input.")
            return
        }
        if (speechRecognizer == null) {
            speechRecognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                    setRecognitionListener(listener)
                }
            }.getOrNull()
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        runCatching {
            if (isListeningNow) {
                speechRecognizer?.cancel()
            }
            speechRecognizer?.startListening(intent)
            isListeningNow = true
            onListeningStateChanged(true)
        }.onFailure { e ->
            Log.w(TAG, "startListening failed, recreating recognizer", e)
            destroyRecognizer()
            if (shouldAutoRestartWakeLoop()) {
                scheduleRestart(1200L)
            } else {
                onVoiceError(e.localizedMessage ?: "Failed to start microphone.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post { stopListeningInternal() }
    }

    fun emergencyStop() {
        stopSpeaking()
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post { destroyRecognizer() }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            consecutiveErrors = 0
            isListeningNow = true
            onListeningStateChanged(true)
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            onRmsLevel(normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            onRmsLevel(0f)
        }

        override fun onError(error: Int) {
            isListeningNow = false
            onListeningStateChanged(false)
            onRmsLevel(0f)
            consecutiveErrors++

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                onVoiceError("Microphone permission required for Hey Moseur voice.")
                return
            }

            // Recreate SpeechRecognizer on stuck/busy errors so ColorOS/Android never deadlocks
            val needsRecreate = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_SERVER ||
                consecutiveErrors >= 4

            if (needsRecreate) {
                destroyRecognizer()
                consecutiveErrors = 0
            }

            if (shouldAutoRestartWakeLoop() && !pausedForBackground && !isSpeakingNow) {
                val delay = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 350L
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1100L
                    else -> 900L
                }
                scheduleRestart(delay)
            } else if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice recognition network timeout."
                    else -> "Voice listener paused (code $error)."
                }
                onVoiceError(msg)
            }
        }

        override fun onResults(results: Bundle?) {
            isListeningNow = false
            onListeningStateChanged(false)
            onRmsLevel(0f)
            consecutiveErrors = 0

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            // Pick the best match (prefer one containing a wake word if in a noisy room)
            val best = matches.firstOrNull { it.isNotBlank() }.orEmpty()
            if (best.isNotBlank()) {
                onFinalTranscript(best)
            } else if (shouldAutoRestartWakeLoop()) {
                scheduleRestart(350L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (text.isNotBlank()) onPartialTranscript(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun release() {
        released = true
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}
