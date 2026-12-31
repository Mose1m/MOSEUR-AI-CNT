package com.example.core

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.core.content.ContextCompat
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
 * Crash-safe Android 14+ Foreground Microphone Service.
 * - Verifies RECORD_AUDIO permission before calling startForeground(MICROPHONE) so it never crashes.
 * - Uses calm backoff delays (2.5s–6s) and yields the mic automatically when MainActivity is open.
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
    private var consecutiveSilentCycles = 0
    private var consecutiveErrors = 0
    private var toneGenerator: ToneGenerator? = null

    private lateinit var prefsStore: PreferencesStore
    private lateinit var deviceController: DeviceController
    private val aiRepository by lazy { FirebaseAiRepository(applicationContext) }

    override fun onCreate() {
        super.onCreate()
        prefsStore = PreferencesStore(applicationContext)
        deviceController = DeviceController(applicationContext)
        runCatching { tts = TextToSpeech(applicationContext, this) }
        runCatching { toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 40) }
        createChannel()

        serviceScope.launch {
            isAppInForeground.collect { inForeground ->
                if (stopping) return@collect
                if (inForeground) {
                    destroyRecognizer()
                    updateNotification("Active in app • Ready for background handoff")
                } else {
                    consecutiveSilentCycles = 0
                    updateNotification("Background listening ready for \"${prefsStore.settings.value.assistantName}\"")
                    scheduleRestart(1800L)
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

        // CRITICAL: Never call startForeground(MICROPHONE) without RECORD_AUDIO permission
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "RECORD_AUDIO permission missing; stopping MoseurWakeService safely.")
            stopSelf()
            return START_NOT_STICKY
        }

        stopping = false
        val notification = buildNotification(
            if (isAppInForeground.value) "Active in app • Ready for background handoff"
            else "Background listening for \"${prefsStore.settings.value.assistantName}\""
        )
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { e ->
            Log.e(TAG, "startForeground failed safely", e)
        }.isSuccess

        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        if (!isAppInForeground.value) {
            mainHandler.post { scheduleRestart(1000L) }
        }
        return START_NOT_STICKY
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            runCatching {
                val cfg = prefsStore.settings.value
                tts?.language = Locale.forLanguageTag(cfg.voiceLocale.languageTag)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { isSpeaking = true }
                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                        mainHandler.post { scheduleRestart(2200L) }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                        mainHandler.post { scheduleRestart(3000L) }
                    }
                })
            }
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
            scheduleRestart(5000L)
            return
        }
        if (!runCatching { SpeechRecognizer.isRecognitionAvailable(this) }.getOrDefault(false)) return

        if (speechRecognizer == null) {
            speechRecognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(applicationContext).apply {
                    setRecognitionListener(listener)
                }
            }.getOrNull()
        }
        if (speechRecognizer == null) return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, cfg.voiceLocale.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        runCatching {
            speechRecognizer?.startListening(intent)
        }.onFailure { e ->
            Log.w(TAG, "Background recognizer start failed", e)
            destroyRecognizer()
            scheduleRestart(4000L)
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
            scheduleRestart(2500L)
            return
        }

        if (wakeMatch == null && !inFollowUp) {
            scheduleRestart(2500L)
            return
        }

        if (cfg.audioTactility && !cfg.isSpeechSuppressed) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 80) }
        }

        val cleaned = CortexCommandRouter.stripWakePhrase(text, wakes)
        if (cleaned.isBlank()) {
            followUpWindowUntilMs = System.currentTimeMillis() + 10_000L
            val reply = if (cfg.voiceLocale.languageTag.startsWith("bn")) "হ্যাঁ, বলুন!" else "Yes, I am listening."
            updateNotification("Listening for your command…")
            speakReply(reply)
            return
        }

        followUpWindowUntilMs = System.currentTimeMillis() + 10_000L
        val creator = cfg.creatorName.ifBlank { "Moseur Rahaman Mondal" }

        val parsed = CortexCommandRouter.parse(cleaned, wakes)
        when (parsed) {
            is ParsedCommand.StopSession -> {
                stopping = true
                stopSelf()
            }
            is ParsedCommand.DeepAiQuery -> {
                updateNotification("Thinking: \"${cleaned.take(36)}\"")
                serviceScope.launch {
                    val reply = aiRepository.respond(
                        prompt = parsed.prompt,
                        locale = cfg.voiceLocale,
                        assistantName = cfg.assistantName,
                        creatorName = creator,
                        customPersona = cfg.customPersona,
                        aiProvider = cfg.aiProvider,
                        customAiEndpoint = cfg.customAiEndpoint,
                        customAiModel = cfg.customAiModel,
                        customAiApiKey = cfg.customAiApiKey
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
                val reply = when (parsed.kind) {
                    "creator" -> "আমাকে $creator বানিয়েছেন।"
                    "capabilities" -> "আমি ${cfg.assistantName}, টর্চ, WhatsApp Business চ্যাট, YouTube মিউজিক, অ্যালার্ম ও AI প্রশ্নের উত্তর দিতে পারি।"
                    else -> "আমি ${cfg.assistantName}, আমাকে $creator বানিয়েছেন।"
                }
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
            scheduleRestart(2500L)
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
            scheduleRestart(2500L)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { consecutiveErrors = 0 }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                stopSelf()
                return
            }
            val isSilent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (isSilent) consecutiveSilentCycles++ else consecutiveErrors++
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_SERVER
            ) {
                destroyRecognizer()
            }
            if (consecutiveErrors >= 5) {
                updateNotification("Paused after mic errors. Tap app to resume.")
                stopSelf()
                return
            }
            val delay = when {
                isSilent -> (3000L + consecutiveSilentCycles * 1000L).coerceAtMost(8000L)
                else -> 4000L
            }
            scheduleRestart(delay)
        }
        override fun onResults(results: Bundle?) {
            consecutiveSilentCycles = 0
            consecutiveErrors = 0
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            if (matches.isNotEmpty()) handleSpokenPhrase(matches) else scheduleRestart(2500L)
        }
        override fun onPartialResults(partialResults: Bundle?) {}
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
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification(content))
        }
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

        fun start(context: Context): Boolean {
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) return false
            return runCatching {
                val intent = Intent(context, MoseurWakeService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { e ->
                Log.e(TAG, "Unable to start MoseurWakeService", e)
            }.isSuccess
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MoseurWakeService::class.java))
            }
        }
    }
}
