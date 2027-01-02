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
 * Stable continuous foreground VoiceEngine:
 * - Reuses a single SpeechRecognizer instance across silent cycles to prevent ON/OFF flapping.
 * - Uses extended silence timeouts so natural Bengali/Banglish/English sentences never cut off early.
 * - Yields cleanly to MoseurWakeService when the user switches to another app (e.g. WhatsApp Business)
 *   WITHOUT ending the hands-free session!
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
    private var consecutiveSilentCycles: Int = 0

    private val restartRunnable = Runnable {
        if (!released && !pausedForBackground && !isSpeakingNow && isSessionActive()) {
            startListeningInternal(currentLocale)
        }
    }

    init {
        runCatching { tts = TextToSpeech(context.applicationContext, this) }
        runCatching { toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 36) }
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
                        if (isSessionActive() && !pausedForBackground) scheduleRestart(550L)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeakingNow = false
                        if (isSessionActive() && !pausedForBackground) scheduleRestart(750L)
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
        runCatching { toneGenerator?.startTone(tone, 65) }
    }

    fun speak(text: String) {
        if (isQuietSuppressed() || !ttsReady) {
            if (isSessionActive() && !pausedForBackground) scheduleRestart(650L)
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
                if (isSessionActive() && !pausedForBackground) scheduleRestart(750L)
            }
        } else if (isSessionActive() && !pausedForBackground) {
            scheduleRestart(650L)
        }
    }

    fun resumeSessionListening(delayMs: Long = 650L) {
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
        consecutiveSilentCycles = 0
        if (isSessionActive() && !isSpeakingNow) {
            // Brief gap so MoseurWakeService releases the hardware mic cleanly before we acquire it
            scheduleRestart(450L)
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
        consecutiveSilentCycles = 0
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
        runCatching { speechRecognizer?.cancel() }
        isListeningNow = false
        onListeningStateChanged(false)
        onRmsLevel(0f)
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (speechRecognizer == null) {
            speechRecognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                    setRecognitionListener(listener)
                }
            }.getOrNull()
        }
        return speechRecognizer
    }

    private fun startListeningInternal(locale: VoiceLocaleOption) {
        if (released || pausedForBackground || isSpeakingNow) return
        if (!runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)) {
            onVoiceError("Speech recognition unavailable on this device. Use text input.")
            return
        }
        val recognizer = ensureRecognizer()
        if (recognizer == null) {
            onVoiceError("Could not initialize microphone listener.")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 10000L)
        }
        runCatching {
            recognizer.startListening(intent)
            isListeningNow = true
            onListeningStateChanged(true)
        }.onFailure { e ->
            Log.w(TAG, "startListening failed", e)
            destroyRecognizer()
            if (isSessionActive() && !pausedForBackground) scheduleRestart(1600L)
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

        override fun onBeginningOfSpeech() {
            consecutiveSilentCycles = 0
        }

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
            onRmsLevel(0f)

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                onListeningStateChanged(false)
                onVoiceError("Microphone permission required.")
                return
            }

            val isSilent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (isSilent) {
                consecutiveSilentCycles++
            } else {
                onListeningStateChanged(false)
            }

            // Only recreate recognizer on hard errors to prevent rapid mic flapping/stutter
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_SERVER
            ) {
                destroyRecognizer()
            }

            if (isSessionActive() && !pausedForBackground && !isSpeakingNow) {
                val delay = when {
                    isSilent -> (1050L + consecutiveSilentCycles * 200L).coerceAtMost(2200L)
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 2200L
                    else -> 1600L
                }
                scheduleRestart(delay)
            } else if (!isSilent && error != SpeechRecognizer.ERROR_CLIENT) {
                onListeningStateChanged(false)
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice network timeout."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microphone busy. Tap START again."
                    else -> "Voice listener paused (code $error)."
                }
                onVoiceError(msg)
            } else {
                onListeningStateChanged(false)
            }
        }

        override fun onResults(results: Bundle?) {
            isListeningNow = false
            consecutiveSilentCycles = 0
            onRmsLevel(0f)
            val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull { it.isNotBlank() }
                .orEmpty()
            if (best.isNotBlank()) {
                onListeningStateChanged(false)
                onFinalTranscript(best)
            } else if (isSessionActive() && !pausedForBackground) {
                scheduleRestart(900L)
            } else {
                onListeningStateChanged(false)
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
