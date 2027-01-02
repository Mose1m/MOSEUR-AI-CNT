package com.example.core

import android.Manifest
import android.annotation.SuppressLint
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
import android.os.PowerManager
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
import com.example.model.TaskExecutionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "MoseurWakeService"

data class BackgroundTurnEvent(
    val userText: String,
    val assistantText: String,
    val actionName: String,
    val target: String,
    val stateName: String,
    val pathLabel: String,
    val evidence: String
)

/**
 * Persistent Android 14+ Compliant Hands-Free & Background Wake Service.
 * - When `isDirectSessionActive` is TRUE (activated by tapping START once), it stays permanently ON
 *   even when you open WhatsApp Business, YouTube, Instagram, or Home — NO wake word needed!
 * - When `isDirectSessionActive` is FALSE, it runs in calm Wake Word mode ("Hey Moseur" / "মোসৌর")
 *   with a generous 60s direct follow-up window once woken.
 * - Runs the FULL Jarvis command pipeline (DeviceController + Accessibility + JarvisAgentEngine + AI).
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
    private var consecutiveHardErrors = 0
    private var toneGenerator: ToneGenerator? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private lateinit var prefsStore: PreferencesStore
    private lateinit var deviceController: DeviceController
    private val aiRepository by lazy { FirebaseAiRepository(applicationContext) }

    override fun onCreate() {
        super.onCreate()
        prefsStore = PreferencesStore(applicationContext)
        deviceController = DeviceController(applicationContext)
        runCatching { tts = TextToSpeech(applicationContext, this) }
        runCatching { toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 36) }
        createChannel()
        acquireWakeLock()

        serviceScope.launch {
            isAppInForeground.collect { inForeground ->
                if (stopping) return@collect
                if (inForeground) {
                    mainHandler.removeCallbacks(restartRunnable)
                    destroyRecognizer()
                    updateNotification(
                        if (_isDirectSessionActive.value) "Hands-Free LIVE inside app • Ready for app switch"
                        else "Wake ready • Standing by for background handoff"
                    )
                } else {
                    consecutiveSilentCycles = 0
                    consecutiveHardErrors = 0
                    updateNotification(
                        if (_isDirectSessionActive.value) "Hands-Free LIVE across apps • Speak commands directly"
                        else "Background Wake ready for \"${prefsStore.settings.value.assistantName}\""
                    )
                    scheduleRestart(350L)
                }
            }
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HeyMoseur::HandsFreeMic").apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L) // Safe 6-hour max cap while active
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopping = true
                _isDirectSessionActive.value = false
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SET_DIRECT_MODE -> {
                _isDirectSessionActive.value = intent.getBooleanExtra(EXTRA_DIRECT_MODE, true)
                updateNotification(
                    if (_isDirectSessionActive.value) "Hands-Free LIVE across apps • Speak commands directly"
                    else "Background Wake ready for \"${prefsStore.settings.value.assistantName}\""
                )
            }
        }

        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "RECORD_AUDIO missing; stopping MoseurWakeService safely.")
            stopSelf()
            return START_NOT_STICKY
        }

        stopping = false
        val notification = buildNotification(
            when {
                isAppInForeground.value && _isDirectSessionActive.value -> "Hands-Free LIVE inside app • Ready for app switch"
                _isDirectSessionActive.value -> "Hands-Free LIVE across apps • Speak commands directly"
                else -> "Background Wake ready for \"${prefsStore.settings.value.assistantName}\""
            }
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
            mainHandler.post { scheduleRestart(450L) }
        }
        return START_STICKY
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
                        mainHandler.post { scheduleRestart(650L) }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                        mainHandler.post { scheduleRestart(900L) }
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

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (speechRecognizer == null) {
            speechRecognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(applicationContext).apply {
                    setRecognitionListener(listener)
                }
            }.getOrNull()
        }
        return speechRecognizer
    }

    private fun startRecognizerLoop() {
        if (stopping || isAppInForeground.value || isSpeaking) return
        val cfg = prefsStore.settings.value
        if (cfg.privacyPaused) {
            scheduleRestart(4000L)
            return
        }
        if (!runCatching { SpeechRecognizer.isRecognitionAvailable(this) }.getOrDefault(false)) return
        val recognizer = ensureRecognizer() ?: return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, cfg.voiceLocale.languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, cfg.voiceLocale.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2600L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 9000L)
        }
        runCatching {
            recognizer.startListening(intent)
        }.onFailure { e ->
            Log.w(TAG, "Background recognizer start failed", e)
            destroyRecognizer()
            scheduleRestart(1800L)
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

    private fun emitTurn(user: String, reply: String, action: String, target: String, state: String, path: String, evidence: String) {
        serviceScope.launch {
            _backgroundEvents.emit(BackgroundTurnEvent(user, reply, action, target, state, path, evidence))
        }
    }

    private fun handleSpokenPhrase(candidates: List<String>) {
        val cfg = prefsStore.settings.value
        val wakes = customWakeWords()
        val now = System.currentTimeMillis()
        val directMode = _isDirectSessionActive.value
        val inFollowUp = now < followUpWindowUntilMs

        val wakeMatch = candidates.firstOrNull { CortexCommandRouter.hasWakePhrase(it, wakes) }
        val text = wakeMatch ?: candidates.firstOrNull().orEmpty()
        if (text.isBlank()) {
            scheduleRestart(950L)
            return
        }

        // Only require wake phrase when NOT in active Hands-Free START session AND outside follow-up window
        if (!directMode && wakeMatch == null && !inFollowUp) {
            scheduleRestart(1200L)
            return
        }

        val cleaned = if (wakeMatch != null) CortexCommandRouter.stripWakePhrase(text, wakes) else text.trim()
        if (cleaned.isBlank()) {
            followUpWindowUntilMs = System.currentTimeMillis() + 60_000L
            val reply = if (cfg.voiceLocale.languageTag.startsWith("bn")) "হ্যাঁ, বলুন!" else "Yes, I am listening."
            updateNotification("Listening for your command…")
            speakReply(reply)
            return
        }

        followUpWindowUntilMs = System.currentTimeMillis() + 60_000L
        val creator = cfg.creatorName.ifBlank { "Moseur Rahaman Mondal" }

        val parsed = CortexCommandRouter.parse(cleaned, wakes)
        when (parsed) {
            is ParsedCommand.StopSession -> {
                _isDirectSessionActive.value = false
                stopping = true
                emitTurn(cleaned, "Hands-free session stopped.", "STOP_SESSION", "Mic", TaskExecutionState.SUCCEEDED.name, "FAST_PATH", "Voice stop command")
                stopSelf()
            }
            is ParsedCommand.DeepAiQuery -> {
                updateNotification("Thinking: \"${cleaned.take(36)}\"")
                serviceScope.launch {
                    val agentMode = JarvisAgentEngine.mightNeedDeviceAction(cleaned)
                    val promptForAi = if (agentMode) {
                        JarvisAgentEngine.buildAgentContextPrompt(cleaned, deviceController)
                    } else {
                        parsed.prompt
                    }
                    val reply = aiRepository.respond(
                        prompt = promptForAi,
                        locale = cfg.voiceLocale,
                        assistantName = cfg.assistantName,
                        creatorName = creator,
                        customPersona = cfg.customPersona,
                        aiProvider = cfg.aiProvider,
                        customAiEndpoint = cfg.customAiEndpoint,
                        customAiModel = cfg.customAiModel,
                        customAiApiKey = cfg.customAiApiKey
                    )
                    if (!reply.isError && agentMode) {
                        val plan = JarvisAgentEngine.parseAndExecute(reply.text, deviceController)
                        val finalState = if (plan.executedActions.any { it.state == TaskExecutionState.FAILED || it.state == TaskExecutionState.BLOCKED }) {
                            TaskExecutionState.BLOCKED.name
                        } else {
                            TaskExecutionState.SUCCEEDED.name
                        }
                        val path = if (plan.wasActionPlan) "JARVIS_AGENT" else reply.sourceLabel
                        updateNotification("Last: ${plan.spokenReply.take(64)}")
                        emitTurn(cleaned, plan.spokenReply, if (plan.wasActionPlan) "JARVIS_PLAN" else "AI_QUERY", "Background", finalState, path, "${plan.executedActions.size} action(s)")
                        speakReply(plan.spokenReply)
                    } else {
                        updateNotification("Last: ${reply.text.take(64)}")
                        emitTurn(cleaned, reply.text, "AI_QUERY", reply.sourceLabel, if (reply.isError) TaskExecutionState.FAILED.name else TaskExecutionState.SUCCEEDED.name, reply.sourceLabel, "Background AI")
                        if (!reply.isError) speakReply(reply.text) else scheduleRestart(1400L)
                    }
                }
            }
            is ParsedCommand.CheckBattery -> {
                val tel = DeviceTelemetryReader(applicationContext).read(deviceController.isTorchOn())
                val reply = "Battery is at ${tel.batteryPercent}%."
                updateNotification("Last: $reply")
                emitTurn(cleaned, reply, "BATTERY", "Telemetry", TaskExecutionState.SUCCEEDED.name, "FAST_PATH", "${tel.batteryPercent}%")
                speakReply(reply)
            }
            is ParsedCommand.CheckTime -> {
                val tel = DeviceTelemetryReader(applicationContext).read(deviceController.isTorchOn())
                val reply = "It is ${tel.currentTimeLabel}."
                updateNotification("Last: $reply")
                emitTurn(cleaned, reply, "CLOCK", "Time", TaskExecutionState.SUCCEEDED.name, "FAST_PATH", tel.currentTimeLabel)
                speakReply(reply)
            }
            is ParsedCommand.LocalIdentity -> {
                val reply = when (parsed.kind) {
                    "creator" -> "আমাকে $creator বানিয়েছেন।"
                    "capabilities" -> "আমি ${cfg.assistantName}, যেকোনো অ্যাপ খোলা, WhatsApp Business চ্যাট ও মেসেজ পাঠানো, স্ক্রিন পড়া, স্ক্রল, ট্যাপ, টর্চ ও AI কন্ট্রোল করতে পারি।"
                    else -> "আমি ${cfg.assistantName}, আমাকে $creator বানিয়েছেন।"
                }
                updateNotification("Last: $reply")
                emitTurn(cleaned, reply, "IDENTITY", creator, TaskExecutionState.SUCCEEDED.name, "FAST_PATH", "Local identity")
                speakReply(reply)
            }
            else -> {
                val result = deviceController.execute(parsed)
                updateNotification("Last: ${result.spokenReply.take(64)}")
                emitTurn(cleaned, result.spokenReply, result.actionName, result.target, result.state.name, "FAST_PATH", result.evidence)
                speakReply(result.spokenReply)
            }
        }
    }

    private fun speakReply(text: String) {
        val cfg = prefsStore.settings.value
        if (cfg.isSpeechSuppressed || !ttsReady) {
            scheduleRestart(750L)
            return
        }
        runCatching { speechRecognizer?.cancel() }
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
            scheduleRestart(950L)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { consecutiveHardErrors = 0 }
        override fun onBeginningOfSpeech() { consecutiveSilentCycles = 0 }
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                _isDirectSessionActive.value = false
                stopSelf()
                return
            }
            val isSilent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (isSilent) {
                consecutiveSilentCycles++
                // Never kill the session on silence — just calmly keep listening!
                val delay = (1100L + consecutiveSilentCycles * 250L).coerceAtMost(2800L)
                scheduleRestart(delay)
                return
            }

            consecutiveHardErrors++
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_SERVER
            ) {
                destroyRecognizer()
            }
            val delay = if (consecutiveHardErrors >= 4) 4500L else 2200L
            if (consecutiveHardErrors >= 8) {
                updateNotification("Mic busy — retrying calmly in background…")
                consecutiveHardErrors = 4
            }
            scheduleRestart(delay)
        }
        override fun onResults(results: Bundle?) {
            consecutiveSilentCycles = 0
            consecutiveHardErrors = 0
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            if (matches.isNotEmpty()) handleSpokenPhrase(matches) else scheduleRestart(900L)
        }
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Hey Moseur Hands-Free Control",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps hands-free voice control active across WhatsApp, YouTube, and other apps."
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
        val title = if (_isDirectSessionActive.value) {
            "${prefsStore.settings.value.assistantName} Hands-Free LIVE"
        } else {
            "${prefsStore.settings.value.assistantName} Background Wake"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .addAction(0, "Stop Mic", stopIntent)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopping = true
        _isRunning.value = false
        _isDirectSessionActive.value = false
        serviceScope.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "moseur_wake_channel"
        const val NOTIFICATION_ID = 4401
        const val ACTION_STOP = "com.example.action.STOP_WAKE_SERVICE"
        const val ACTION_SET_DIRECT_MODE = "com.example.action.SET_DIRECT_MODE"
        const val EXTRA_DIRECT_MODE = "extra_direct_mode"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isDirectSessionActive = MutableStateFlow(false)
        val isDirectSessionActive: StateFlow<Boolean> = _isDirectSessionActive.asStateFlow()

        private val _backgroundEvents = MutableSharedFlow<BackgroundTurnEvent>(extraBufferCapacity = 16)
        val backgroundEvents: SharedFlow<BackgroundTurnEvent> = _backgroundEvents.asSharedFlow()

        val isAppInForeground = MutableStateFlow(true)

        fun start(context: Context, directSession: Boolean = false): Boolean {
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) return false
            _isDirectSessionActive.value = directSession
            return runCatching {
                val intent = Intent(context, MoseurWakeService::class.java).apply {
                    action = ACTION_SET_DIRECT_MODE
                    putExtra(EXTRA_DIRECT_MODE, directSession)
                }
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
            _isDirectSessionActive.value = false
            runCatching {
                context.stopService(Intent(context, MoseurWakeService::class.java))
            }
        }
    }
}
