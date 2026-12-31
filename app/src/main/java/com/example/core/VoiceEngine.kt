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
import com.example.data.local.PronunciationEntity
import com.example.model.VoiceLocaleOption
import java.util.Locale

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
    private var currentLocale: VoiceLocaleOption = VoiceLocaleOption.HINGLISH
    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f
    private var pronunciations: List<PronunciationEntity> = emptyList()
    private var toneGenerator: ToneGenerator? = null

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
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        if (shouldAutoRestartWakeLoop() && !isListeningNow) {
                            startListeningInternal(currentLocale)
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {}
            })
        }
    }

    fun updateVoicePreferences(
        locale: VoiceLocaleOption,
        rate: Float,
        pitch: Float,
        dictionary: List<PronunciationEntity>
    ) {
        currentLocale = locale
        speechRate = rate.coerceIn(0.6f, 1.5f)
        speechPitch = pitch.coerceIn(0.6f, 1.4f)
        pronunciations = dictionary
        if (ttsReady) applyTtsConfig()
    }

    private fun applyTtsConfig() {
        val targetLocale = Locale.forLanguageTag(currentLocale.languageTag)
        tts?.language = targetLocale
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
        if (!ttsReady || isQuietSuppressed()) return
        stopListening()
        var spoken = text
            .replace(Regex("""\[.*?]"""), "")
            .replace("\n", ". ")
            .trim()
        pronunciations.forEach { entry ->
            if (entry.term.isNotBlank() && entry.spokenForm.isNotBlank()) {
                spoken = spoken.replace(entry.term, entry.spokenForm, ignoreCase = true)
            }
        }
        if (spoken.isNotBlank()) {
            tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "musi_reply_${System.currentTimeMillis()}")
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
    }

    fun startListening(locale: VoiceLocaleOption = currentLocale) {
        currentLocale = locale
        stopSpeaking()
        mainHandler.post { startListeningInternal(locale) }
    }

    private fun startListeningInternal(locale: VoiceLocaleOption) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onVoiceError("On-device SpeechRecognizer unavailable on this device. Use text input.")
            return
        }
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                setRecognitionListener(listener)
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.startListening(intent)
            isListeningNow = true
            onListeningStateChanged(true)
        }.onFailure { e ->
            isListeningNow = false
            onListeningStateChanged(false)
            onVoiceError(e.localizedMessage ?: "Failed to start microphone.")
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.cancel() }
            isListeningNow = false
            onListeningStateChanged(false)
            onRmsLevel(0f)
        }
    }

    fun emergencyStop() {
        stopSpeaking()
        stopListening()
        mainHandler.removeCallbacksAndMessages(null)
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
            if (shouldAutoRestartWakeLoop() && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                mainHandler.postDelayed({
                    if (shouldAutoRestartWakeLoop()) startListeningInternal(currentLocale)
                }, 900L)
            } else if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required for Hey Moseur voice."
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
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (text.isNotBlank()) {
                onFinalTranscript(text)
            } else if (shouldAutoRestartWakeLoop()) {
                mainHandler.postDelayed({
                    if (shouldAutoRestartWakeLoop()) startListeningInternal(currentLocale)
                }, 700L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (text.isNotBlank()) onPartialTranscript(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}
