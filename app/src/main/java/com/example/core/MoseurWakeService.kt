package com.example.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.FirebaseAiRepository
import com.example.data.PreferencesStore
import com.example.model.ParsedCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "MoseurWakeService"

/**
 * Android 14+ compliant Foreground Microphone Service that keeps Hey Moseur listening
 * hands-free whenever the app is in the background or closed.
 * Yields the mic automatically when MainActivity is in the foreground so there is never an
 * ERROR_RECOGNIZER_BUSY conflict between foreground and background listeners.
 */
class MoseurWakeService : Service(), TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isSpeaking = false
    private var stopping = false
    private var followUpWindowUntilMs = 0L
    private var consecutiveErrors = 0
    private var toneGenerator: ToneGenerator? = null

    private lateinit var prefsStore: PreferencesStore
    private lateinit var deviceController: DeviceController
    private lateinit var aiRepository: FirebaseAiRepository

    override fun onCreate() {
        super.onCreate()
        prefsStore = PreferencesStore(applicationContext)
        deviceController = DeviceController(applicationContext)
        aiRepository = FirebaseAiRepository(applicationContext)
        tts = TextToSpeech(applicationContext, this)
        runCatching { toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 42) }
        createChannel()

        // Watch foreground/background transitions so mic never collides
        serviceScope.launch {
            isAppInForeground.collect { inForeground ->
                if (stopping) return@collect
                if (inForeground) {
                    destroyRecognizer()
                    updateNotification("Active in app • Ready for background handoff")
                } else {
                    updateNotification("Listening in background for \"${prefsStore.settings.value.assistantName}\"…")
                    scheduleRestart(700L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopping = true
            stopSelf()
            return START_NOT_STICKY
        }
        stopping = false
        val notification = buildNotification(
            if (isAppInForeground.value) "Active in app • Ready for background handoff"
            else "Listening in background for \"${prefsStore.settings.value.assistantName}\"…"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        _isRunning.value = true
        if (!isAppInForeground.value) {
            mainHandler.post { startRecognizerLoop() }
        }
        return START_STICKY
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val cfg = prefsStore.settings.value
            tts?.language = Locale.forLanguageTag(cfg.voiceLocale.languageTag)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                }

                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    mainHandler.post { scheduleRestart(500L) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    mainHandler.post { scheduleRestart(700L) }
                }
            })
        }
    }

    private fun destroyRecognizer() {
        runCatching { speechRecognizer?.cancel() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun startRecognizerLoop() {
        if (stopping || isAppInForeground.value || isSpeaking) return
        val cfg = prefsStore.settings.value
        if (cfg.privacyPaused) {
            scheduleRestart(2500L)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return

        if (speechRecognizer == null) {
            speechRecognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(applicationContext).apply {
                    setRecognitionListener(listener)
                }
            }.getOrNull()
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, cfg.voiceLocale.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.startListening(intent)
        }.onFailure { e ->
            Log.w(TAG, "Background recognizer start failed", e)
            destroyRecognizer()
            scheduleRestart(1300L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (stopping || isAppInForeground.value || isSpeaking) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private val restartRunnable = Runnable { startRecognizerLoop() }

    private fun customWakeWords(): List<String> {
        val cfg = prefsStore.settings.value
        return (cfg.customWakeWords.split(",").map { it.trim() } + cfg.assistantName.trim())
            .filter { it.isNotBlank() }
    }

    private fun handleSpokenPhrase(candidates: List<String>) {
        val cfg = prefsStore.settings.value
        val wakes = customWakeWords()
        val now = System.currentTimeMillis()
        val inFollowUp = now < followUpWindowUntilMs

        val wakeMatch = candidates.firstOrNull { CortexCommandRouter.hasWakePhrase(it, wakes) }
        val text = wakeMatch ?: candidates.firstOrNull().orEmpty()
        if (text.isBlank()) {
            scheduleRestart(400L)
            return
        }

        if (wakeMatch == null && !inFollowUp) {
            scheduleRestart(350L)
            return
        }

        // Play soft chime when wake word detected
        if (cfg.audioTactility && !cfg.isSpeechSuppressed) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 80) }
        }

        val cleaned = CortexCommandRouter.stripWakePhrase(text, wakes)
        if (cleaned.isBlank()) {
            // Wake word spoken alone -> open 10s follow-up window like Google Assistant
            followUpWindowUntilMs = System.currentTimeMillis() + 10_000L
            val reply = if (cfg.voiceLocale.languageTag.startsWith("bn")) "হ্যাঁ, বলুন!" else "Yes, I am listening."
            updateNotification("Listening for your command…")
            speakReply(reply)
            return
        }

        // Close wake requirement for next 9 seconds so follow-up commands work smoothly
        followUpWindowUntilMs = System.currentTimeMillis() + 9_000L

        val parsed = CortexCommandRouter.parse(cleaned, wakes)
        when (parsed) {
            is ParsedCommand.DeepAiQuery -> {
                updateNotification("Thinking: \"${cleaned.take(36)}\"")
                serviceScope.launch {
                    val reply = aiRepository.respond(
                        prompt = parsed.prompt,
                        locale = cfg.voiceLocale,
                        assistantName = cfg.assistantName,
                        customPersona = cfg.customPersona
                    )
                    updateNotification("Last: ${reply.text.take(64)}")
                    speakReply(reply.text)
                }
            }
            is ParsedCommand.CheckBattery -> {
                val tel = DeviceTelemetryReader(applicationContext).read(deviceController.isTorchOn())
                val reply = "Battery is at ${tel.batteryPercent}%."
                updateNotification("Last: $reply")
                speakReply(reply)
            }
            is ParsedCommand.CheckTime -> {
                val tel = DeviceTelemetryReader(applicationContext).read(deviceController.isTorchOn())
                val reply = "It is ${tel.currentTimeLabel}."
                updateNotification("Last: $reply")
                speakReply(reply)
            }
            is ParsedCommand.LocalIdentity -> {
                val reply = "আমি ${cfg.assistantName}, আপনার পার্সোনাল Android ভয়েস অ্যাসিস্ট্যান্ট।"
                updateNotification("Last: $reply")
                speakReply(reply)
            }
            else -> {
                val result = deviceController.execute(parsed).spokenReply
                updateNotification("Last: $result")
                speakReply(result)
            }
        }
    }

    private fun speakReply(text: String) {
        val cfg = prefsStore.settings.value
        if (cfg.isSpeechSuppressed || !ttsReady) {
            scheduleRestart(600L)
            return
        }
        destroyRecognizer()
        val clean = text.replace(Regex("""[*_`#]+"""), "").replace("\n", ". ").trim()
        tts?.language = Locale.forLanguageTag(cfg.voiceLocale.languageTag)
        tts?.setSpeechRate(cfg.ttsSpeechRate)
        tts?.setPitch(cfg.ttsPitch)
        isSpeaking = true
        val res = runCatching {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "wake_reply_${System.currentTimeMillis()}")
        }.getOrDefault(TextToSpeech.ERROR)
        if (res == TextToSpeech.ERROR) {
            isSpeaking = false
            scheduleRestart(600L)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            consecutiveErrors = 0
        }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                stopSelf()
                return
            }
            consecutiveErrors++
            val needsRecreate = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_SERVER ||
                consecutiveErrors >= 4
            if (needsRecreate) {
                destroyRecognizer()
                consecutiveErrors = 0
            }
            val delay = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 400L
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1300L
                else -> 1000L
            }
            scheduleRestart(delay)
        }
        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            if (matches.isNotEmpty()) handleSpokenPhrase(matches) else scheduleRestart(400L)
        }
        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (partial.isNotBlank() && CortexCommandRouter.hasWakePhrase(partial, customWakeWords())) {
                updateNotification("Wake heard: \"${partial.take(36)}\"…")
            }
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Hey Moseur Background Wake",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps background voice wake listening active while you use other apps."
            }
            nm?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(content: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(content))
    }

    private fun buildNotification(content: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MoseurWakeService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("${prefsStore.settings.value.assistantName} Background Active")
            .setContentText(content)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopping = true
        _isRunning.value = false
        serviceScope.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "moseur_wake_channel"
        const val NOTIFICATION_ID = 4401
        const val ACTION_STOP = "com.example.action.STOP_WAKE_SERVICE"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        val isAppInForeground = MutableStateFlow(true)

        fun start(context: Context) {
            val intent = Intent(context, MoseurWakeService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MoseurWakeService::class.java))
        }
    }
}
