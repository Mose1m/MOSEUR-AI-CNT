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
 * Simple Start / Stop continuous VoiceEngine:
 * - When session is STARTED, mic stays actively listening continuously for direct commands
 *   (no wake word needed!) and automatically resumes after every spoken reply.
 * - Stops immediately and cleanly the instant STOP is tapped or the app is closed/backgrounded.
 */
class VoiceEngine(
    private val context: Context,
    private val onListeningStateChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onRmsLevel: (Float) -> Unit,
    private val onVoiceError: (String) -> Unit,
    private val isSessionActive: () -> Boolean,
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
    private var currentLocale: VoiceLocaleOption = VoiceLocaleOption.HINGLISH
    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f
    private var selectedVoiceName: String = ""
    private var pronunciations: List<PronunciationEntity> = emptyList()
    private var toneGenerator: ToneGenerator? = null

    private val restartRunnable = Runnable {
        if (!released && !pausedForBackground && !isSpeakingNow && isSessionActive()) {
            startListeningInternal(currentLocale)
        }
    }

    init {
        runCatching { tts = TextToSpeech(context.applicationContext, this) }
        runCatching { toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 38) }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            applyTtsConfig()
            runCatching {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { isSpeakingNow = true }
                    override fun onDone(utteranceId: String?) {
                        isSpeakingNow = false
                        if (isSessionActive()) scheduleRestart(450L)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeakingNow = false
                        if (isSessionActive()) scheduleRestart(650L)
                    }
                })
            }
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
        runCatching {
            tts?.language = Locale.forLanguageTag(currentLocale.languageTag)
            if (selectedVoiceName.isNotBlank()) {
                val match = tts?.voices?.firstOrNull { it.name == selectedVoiceName }
                if (match != null) tts?.voice = match
            }
            tts?.setSpeechRate(speechRate)
            tts?.setPitch(speechPitch)
        }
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
        runCatching { toneGenerator?.startTone(tone, 75) }
    }

    fun speak(text: String) {
        if (isQuietSuppressed() || !ttsReady) {
            if (isSessionActive()) scheduleRestart(500L)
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
                if (isSessionActive()) scheduleRestart(600L)
            }
        } else if (isSessionActive()) {
            scheduleRestart(500L)
        }
    }

    fun resumeSessionListening(delayMs: Long = 500L) {
        mainHandler.post {
            if (isSessionActive() && !isSpeakingNow && !pausedForBackground) {
                scheduleRestart(delayMs)
            }
        }
    }

    fun pauseForBackground() {
        pausedForBackground = true
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.post { destroyRecognizer() }
    }

    fun resumeFromBackground() {
        pausedForBackground = false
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
        if (released || pausedForBackground || isSpeakingNow || !isSessionActive()) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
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
        if (!runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)) {
            onVoiceError("Speech recognition unavailable on this device. Use text input.")
            return
        }
        if (speechRecognizer == null) {
            speechRecognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                    setRecognitionListener(listener)
                }
            }.getOrNull()
        }
        if (speechRecognizer == null) {
            onVoiceError("Could not initialize microphone listener.")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        runCatching {
            speechRecognizer?.startListening(intent)
            isListeningNow = true
            onListeningStateChanged(true)
        }.onFailure { e ->
            Log.w(TAG, "startListening failed", e)
            destroyRecognizer()
            if (isSessionActive()) scheduleRestart(1200L)
            else onVoiceError(e.localizedMessage ?: "Microphone busy. Tap START to retry.")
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

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                onVoiceError("Microphone permission required.")
                return
            }

            val isSilent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_SERVER
            ) {
                destroyRecognizer()
            }

            if (isSessionActive() && !pausedForBackground && !isSpeakingNow) {
                scheduleRestart(if (isSilent) 850L else 1400L)
            } else if (!isSilent && error != SpeechRecognizer.ERROR_CLIENT) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice network timeout."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microphone busy. Tap START again."
                    else -> "Voice listener paused (code $error)."
                }
                onVoiceError(msg)
            }
        }

        override fun onResults(results: Bundle?) {
            isListeningNow = false
            onListeningStateChanged(false)
            onRmsLevel(0f)
            val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull { it.isNotBlank() }
                .orEmpty()
            if (best.isNotBlank()) {
                onFinalTranscript(best)
            } else if (isSessionActive()) {
                scheduleRestart(600L)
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
