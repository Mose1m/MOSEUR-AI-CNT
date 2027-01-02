package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.data.JarvisPreferences
import com.example.live.LiveVoiceSession
import com.example.tools.ToolDispatcher
import com.example.ui.orb.OrbState
import com.example.wake.VoskModelLoader
import com.example.wake.WakeWordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Serializes all microphone transitions so only WakeWordEngine OR LiveVoiceSession owns the mic.
 */
class JarvisController private constructor(context: Context) {

    private val appContext = context.applicationContext
    val prefs = JarvisPreferences(appContext)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val micExecutor = Executors.newSingleThreadExecutor()

    private val wakeWordEngine = WakeWordEngine(appContext)
    private val toolDispatcher = ToolDispatcher(
        context = appContext,
        prefs = prefs
    )

    private val _orbState = MutableStateFlow(OrbState.STANDBY)
    val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _transientError = MutableStateFlow<String?>(null)
    val transientError: StateFlow<String?> = _transientError.asStateFlow()

    private val _phoneTaskRunning = MutableStateFlow(false)
    val phoneTaskRunning: StateFlow<Boolean> = _phoneTaskRunning.asStateFlow()

    private val _wakeModelInstalled = MutableStateFlow(VoskModelLoader.isModelAvailable(appContext))
    val wakeModelInstalled: StateFlow<Boolean> = _wakeModelInstalled.asStateFlow()

    private val _wakeModelDownloading = MutableStateFlow(false)
    val wakeModelDownloading: StateFlow<Boolean> = _wakeModelDownloading.asStateFlow()

    private val _wakeModelProgress = MutableStateFlow(0f)
    val wakeModelProgress: StateFlow<Float> = _wakeModelProgress.asStateFlow()

    @Volatile
    private var activeSession: LiveVoiceSession? = null

    @Volatile
    private var pausedByUser = false

    private var errorClearJob: Job? = null

    fun refreshWakeModelState() {
        _wakeModelInstalled.value = VoskModelLoader.isModelAvailable(appContext)
    }

    fun downloadWakeModel() {
        if (_wakeModelDownloading.value) return
        _wakeModelDownloading.value = true
        _wakeModelProgress.value = 0f
        ioScope.launch {
            runCatching {
                VoskModelLoader.downloadModel(appContext) { p ->
                    _wakeModelProgress.value = p
                }
            }.onSuccess {
                _wakeModelInstalled.value = true
                _wakeModelDownloading.value = false
                _wakeModelProgress.value = 1f
                pausedByUser = false
                syncWakeWordServiceState()
            }.onFailure { err ->
                _wakeModelDownloading.value = false
                _wakeModelProgress.value = 0f
                showTransientError(err.message ?: "model download failed")
            }
        }
    }

    fun deleteWakeModel() {
        micExecutor.execute {
            wakeWordEngine.stopSync()
            VoskModelLoader.deleteModel(appContext)
            _wakeModelInstalled.value = false
            appContext.stopService(Intent(appContext, JarvisForegroundService::class.java))
        }
    }

    fun syncWakeWordServiceState() {
        refreshWakeModelState()
        val canWakeListen = prefs.isWakeWordEnabled() &&
            !pausedByUser &&
            hasRecordAudioPermission() &&
            _wakeModelInstalled.value
        val shouldKeepService = canWakeListen || (activeSession != null && hasRecordAudioPermission())

        if (shouldKeepService) {
            runCatching {
                val intent = Intent(appContext, JarvisForegroundService::class.java)
                ContextCompat.startForegroundService(appContext, intent)
            }
            if (canWakeListen) {
                ensureWakeListeningIfStandby()
            }
        } else {
            stopWakeWordOnly()
            if (activeSession == null) {
                runCatching {
                    appContext.stopService(Intent(appContext, JarvisForegroundService::class.java))
                }
            }
        }
    }

    fun ensureWakeListeningIfStandby() {
        micExecutor.execute {
            if (activeSession != null || pausedByUser) return@execute
            if (!prefs.isWakeWordEnabled() ||
                !hasRecordAudioPermission() ||
                !VoskModelLoader.isModelAvailable(appContext)
            ) {
                wakeWordEngine.stopSync()
                return@execute
            }
            if (!wakeWordEngine.isRunning()) {
                wakeWordEngine.start(
                    onWakeDetected = { onWakePhraseDetected() },
                    onError = { err -> showTransientError(err) }
                )
            }
        }
    }

    fun stopWakeWordOnly() {
        micExecutor.execute {
            wakeWordEngine.stopSync()
        }
    }

    fun onWakeWordSettingChanged(enabled: Boolean) {
        if (enabled) pausedByUser = false
        syncWakeWordServiceState()
    }

    fun startSession() {
        micExecutor.execute {
            pausedByUser = false
            if (activeSession != null) return@execute
            if (!hasRecordAudioPermission()) {
                showTransientError("mic permission needed")
                return@execute
            }
            if (prefs.getApiKey().isNullOrBlank()) {
                showTransientError("add your api key in settings")
                return@execute
            }
            wakeWordEngine.stopSync()
            startLiveSessionInternal()
        }
    }

    fun stopSession() {
        micExecutor.execute {
            pausedByUser = true
            toolDispatcher.cancel()
            _phoneTaskRunning.value = false
            activeSession?.stop()
            activeSession = null
            wakeWordEngine.stopSync()
            _orbState.value = OrbState.STANDBY
            _audioLevel.value = 0f
            JarvisForegroundService.updateNotificationState(appContext, taskRunning = false)
            runCatching {
                appContext.stopService(Intent(appContext, JarvisForegroundService::class.java))
            }
        }
    }

    fun toggleManualSession() {
        micExecutor.execute {
            val running = activeSession
            if (running != null) {
                running.stop()
                return@execute
            }
            pausedByUser = false
            if (!hasRecordAudioPermission()) {
                showTransientError("mic permission needed")
                return@execute
            }
            if (prefs.getApiKey().isNullOrBlank()) {
                showTransientError("add your api key in settings")
                return@execute
            }
            wakeWordEngine.stopSync()
            startLiveSessionInternal()
        }
    }

    fun cancelActiveTask() {
        toolDispatcher.cancel()
        _phoneTaskRunning.value = false
        JarvisForegroundService.updateNotificationState(appContext, taskRunning = false)
    }

    fun stopAll() {
        stopSession()
    }

    private fun onWakePhraseDetected() {
        micExecutor.execute {
            wakeWordEngine.stopSync()
            if (pausedByUser) return@execute
            if (prefs.getApiKey().isNullOrBlank()) {
                showTransientError("add your api key in settings")
                if (prefs.isWakeWordEnabled() &&
                    hasRecordAudioPermission() &&
                    VoskModelLoader.isModelAvailable(appContext)
                ) {
                    wakeWordEngine.start(
                        onWakeDetected = { onWakePhraseDetected() },
                        onError = { err -> showTransientError(err) }
                    )
                }
                return@execute
            }
            startLiveSessionInternal()
        }
    }

    private fun startLiveSessionInternal() {
        if (activeSession != null) return
        val session = LiveVoiceSession(
            context = appContext,
            prefs = prefs,
            toolDispatcher = toolDispatcher,
            onStateChanged = { state -> _orbState.value = state },
            onAudioLevel = { level -> _audioLevel.value = level },
            onPhoneTaskRunning = { running ->
                _phoneTaskRunning.value = running
                if (prefs.isWakeWordEnabled() && _wakeModelInstalled.value && !pausedByUser) {
                    JarvisForegroundService.updateNotificationState(appContext, taskRunning = running)
                }
            },
            onError = { err -> showTransientError(err) },
            onSessionFinished = { handleSessionFinished() }
        )
        activeSession = session
        session.start()
    }

    private fun handleSessionFinished() {
        micExecutor.execute {
            activeSession = null
            _orbState.value = OrbState.STANDBY
            _audioLevel.value = 0f
            _phoneTaskRunning.value = false
            if (!pausedByUser &&
                prefs.isWakeWordEnabled() &&
                hasRecordAudioPermission() &&
                VoskModelLoader.isModelAvailable(appContext)
            ) {
                JarvisForegroundService.updateNotificationState(appContext, taskRunning = false)
                wakeWordEngine.start(
                    onWakeDetected = { onWakePhraseDetected() },
                    onError = { err -> showTransientError(err) }
                )
            } else {
                runCatching {
                    appContext.stopService(Intent(appContext, JarvisForegroundService::class.java))
                }
            }
        }
    }

    private fun showTransientError(message: String) {
        scope.launch {
            errorClearJob?.cancel()
            _transientError.value = message.lowercase()
            errorClearJob = launch {
                delay(4_500L)
                _transientError.value = null
            }
        }
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        @Volatile
        private var instance: JarvisController? = null

        fun getInstance(context: Context): JarvisController {
            return instance ?: synchronized(this) {
                instance ?: JarvisController(context.applicationContext).also { instance = it }
            }
        }
    }
}
