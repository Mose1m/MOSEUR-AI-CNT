package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiRepository
import com.example.ai.FirebaseAiRepository
import com.example.core.CharacterVoicePlayer
import com.example.core.CortexCommandRouter
import com.example.core.DeviceController
import com.example.core.DeviceTelemetryReader
import com.example.core.JarvisAgentEngine
import com.example.core.MoseurAccessibilityService
import com.example.core.MoseurWakeService
import com.example.core.PredictEngine
import com.example.core.VoiceEngine
import com.example.data.MusiRepository
import com.example.data.PreferencesStore
import com.example.data.local.AuditLogEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryEntity
import com.example.data.local.MusiDatabase
import com.example.data.local.PronunciationEntity
import com.example.data.local.ResearchIdeaEntity
import com.example.data.local.SponsorEntity
import com.example.data.local.TaskEntity
import com.example.data.local.VideoProjectEntity
import com.example.model.AppTab
import com.example.model.AutonomyMode
import com.example.model.ConnectorHealth
import com.example.model.ConnectorState
import com.example.model.DeviceTelemetry
import com.example.model.MusiSettings
import com.example.model.OpticalCoreState
import com.example.model.OpticalStyle
import com.example.model.ParsedCommand
import com.example.model.PendingApprovalAction
import com.example.model.RiskAlert
import com.example.model.TaskExecutionState
import com.example.model.VideoStage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class MusiViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val database = MusiDatabase.getInstance(appContext)
    private val repository = MusiRepository(database.musiDao())
    private val prefsStore = PreferencesStore(appContext)
    private val aiRepository: AiRepository = FirebaseAiRepository(appContext)
    val isLiveGeminiEnabled: Boolean get() = aiRepository.isLiveGeminiEnabled
    private val deviceController = DeviceController(appContext)
    private val telemetryReader = DeviceTelemetryReader(appContext)
    private val characterVoicePlayer = CharacterVoicePlayer(appContext)

    val settings: StateFlow<MusiSettings> = prefsStore.settings
    val isBackgroundWakeRunning: StateFlow<Boolean> = MoseurWakeService.isRunning
    val isAccessibilityEnabled: StateFlow<Boolean> = MoseurAccessibilityService.isConnected

    val tasks: StateFlow<List<TaskEntity>> = repository.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val videos: StateFlow<List<VideoProjectEntity>> = repository.videos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sponsors: StateFlow<List<SponsorEntity>> = repository.sponsors
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val memories: StateFlow<List<MemoryEntity>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val auditLogs: StateFlow<List<AuditLogEntity>> = repository.auditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val messages: StateFlow<List<ChatMessageEntity>> = repository.messages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val pronunciations: StateFlow<List<PronunciationEntity>> = repository.pronunciations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val researchIdeas: StateFlow<List<ResearchIdeaEntity>> = repository.researchIdeas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedTab = MutableStateFlow(AppTab.CORE)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _telemetry = MutableStateFlow(telemetryReader.read(false))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _coreState = MutableStateFlow(OpticalCoreState.AMBIENT)
    val coreState: StateFlow<OpticalCoreState> = _coreState.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _pendingApproval = MutableStateFlow<PendingApprovalAction?>(null)
    val pendingApproval: StateFlow<PendingApprovalAction?> = _pendingApproval.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _showMasterSpecSheet = MutableStateFlow(false)
    val showMasterSpecSheet: StateFlow<Boolean> = _showMasterSpecSheet.asStateFlow()

    private val _masterSpecText = MutableStateFlow("")
    val masterSpecText: StateFlow<String> = _masterSpecText.asStateFlow()

    private val _focusSecondsLeft = MutableStateFlow(25 * 60)
    val focusSecondsLeft: StateFlow<Int> = _focusSecondsLeft.asStateFlow()

    private val _focusRunning = MutableStateFlow(false)
    val focusRunning: StateFlow<Boolean> = _focusRunning.asStateFlow()

    private var focusJob: Job? = null
    private var lastCommandJob: Job? = null
    private var followUpWindowUntilMs: Long = 0L

    val riskAlerts: StateFlow<List<RiskAlert>> = combine(tasks, videos, sponsors, _telemetry) { t, v, s, tel ->
        PredictEngine.analyze(t, v, s, tel)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isSessionActive = MutableStateFlow(false)
    val isSessionActive: StateFlow<Boolean> = _isSessionActive.asStateFlow()

    private val voiceEngine = VoiceEngine(
        context = appContext,
        onListeningStateChanged = { listening ->
            _isListening.value = listening
            if (listening) {
                _coreState.value = OpticalCoreState.LISTENING
            } else if (_coreState.value == OpticalCoreState.LISTENING) {
                _coreState.value = restingCoreState()
            }
        },
        onPartialTranscript = { _partialTranscript.value = it },
        onFinalTranscript = { transcript ->
            _partialTranscript.value = ""
            handleVoiceTranscript(transcript)
        },
        onRmsLevel = { _rmsLevel.value = it },
        onVoiceError = { msg ->
            _toastMessage.value = msg
            _coreState.value = restingCoreState()
        },
        isSessionActive = { _isSessionActive.value && !settings.value.privacyPaused },
        isQuietSuppressed = { settings.value.isSpeechSuppressed }
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultPronunciations()
            loadMasterSpecFromAssets()
        }
        viewModelScope.launch {
            combine(settings, pronunciations) { cfg, dict -> cfg to dict }.collect { (cfg, dict) ->
                voiceEngine.updateVoicePreferences(
                    locale = cfg.voiceLocale,
                    rate = cfg.ttsSpeechRate,
                    pitch = cfg.ttsPitch,
                    dictionary = dict,
                    voiceName = cfg.selectedTtsVoiceName
                )
            }
        }
        viewModelScope.launch {
            MoseurWakeService.backgroundEvents.collect { evt ->
                repository.addMessage(sender = "USER", text = evt.userText, pathLabel = "BG_VOICE", taskState = "QUEUED")
                repository.addMessage(
                    sender = "MUSI",
                    text = evt.assistantText,
                    pathLabel = evt.pathLabel,
                    taskState = evt.stateName
                )
                repository.logAudit(
                    triggerText = evt.userText,
                    actionName = evt.actionName,
                    target = evt.target,
                    stateName = evt.stateName,
                    permissionNote = "Hands-Free Background",
                    evidence = evt.evidence
                )
                if (evt.actionName == "STOP_SESSION") {
                    _isSessionActive.value = false
                    updateSettings { it.copy(wakePhraseEnabled = false) }
                    _coreState.value = restingCoreState()
                }
            }
        }
        refreshTelemetry()
    }

    private fun restingCoreState(): OpticalCoreState {
        val cfg = settings.value
        return when {
            cfg.privacyPaused -> OpticalCoreState.PAUSED
            cfg.isSpeechSuppressed -> OpticalCoreState.QUIET
            cfg.advancedVisualRequested -> OpticalCoreState.ADVANCED
            else -> OpticalCoreState.AMBIENT
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        if (tab == AppTab.ROUTINE || tab == AppTab.SYSTEM) refreshTelemetry()
    }

    fun refreshTelemetry() {
        _telemetry.value = telemetryReader.read(deviceController.isTorchOn())
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun updateSettings(transform: (MusiSettings) -> MusiSettings) {
        prefsStore.update(transform)
        _coreState.value = restingCoreState()
    }

    fun startAssistantSession() {
        if (settings.value.privacyPaused) {
            _toastMessage.value = "Privacy Pause is active. Resume observation first."
            return
        }
        _isSessionActive.value = true
        updateSettings { it.copy(wakePhraseEnabled = true) }
        // Start persistent cross-app hands-free service so mic stays ON even inside WhatsApp Business!
        MoseurWakeService.start(appContext, directSession = true)
        voiceEngine.playTone("wake", settings.value.audioTactility)
        voiceEngine.startListening(settings.value.voiceLocale)
        _toastMessage.value = "LIVE Hands-Free ON • Works across apps until you tap STOP."
    }

    fun stopAssistantSession() {
        _isSessionActive.value = false
        updateSettings { it.copy(wakePhraseEnabled = false) }
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        characterVoicePlayer.stop()
        MoseurWakeService.stop(appContext)
        _coreState.value = restingCoreState()
    }

    fun startSingleVoiceListen() {
        startAssistantSession()
    }

    fun stopVoiceListen() {
        stopAssistantSession()
    }

    fun toggleWakeWordLoop(enabled: Boolean) {
        if (enabled) startAssistantSession() else stopAssistantSession()
    }

    fun onForegroundStateChanged(inForeground: Boolean, hasMicPermission: Boolean) {
        MoseurWakeService.isAppInForeground.value = inForeground
        if (inForeground) {
            // Sync if user stopped session via persistent notification while in another app
            if (_isSessionActive.value && !MoseurWakeService.isDirectSessionActive.value && MoseurWakeService.isRunning.value.not()) {
                // Keep active if user explicitly left it running and OS didn't revoke it
                if (!settings.value.wakePhraseEnabled) {
                    _isSessionActive.value = false
                }
            }
            voiceEngine.resumeFromBackground()
            if (_isSessionActive.value && !settings.value.privacyPaused && hasMicPermission) {
                MoseurWakeService.start(appContext, directSession = true)
            }
        } else {
            // DO NOT kill _isSessionActive! Hand off mic seamlessly to MoseurWakeService
            // so commands keep working inside WhatsApp Business, YouTube, Home, etc.
            voiceEngine.pauseForBackground()
            if (_isSessionActive.value && !settings.value.privacyPaused && hasMicPermission) {
                MoseurWakeService.start(appContext, directSession = true)
            }
        }
    }

    private fun customWakeList(): List<String> =
        (settings.value.customWakeWords.split(",").map { it.trim() } + settings.value.assistantName.trim())
            .filter { it.isNotBlank() }

    private fun handleVoiceTranscript(transcript: String) {
        val cleaned = transcript.trim()
        if (cleaned.isBlank()) {
            voiceEngine.resumeSessionListening(600L)
            return
        }
        // In active START session mode, execute EVERY spoken command directly (no wake word required!)
        submitCommand(cleaned, fromVoice = true)
    }

    fun startBackgroundWakeService() {
        val started = MoseurWakeService.start(appContext, directSession = _isSessionActive.value)
        _toastMessage.value = if (started) {
            "Background voice service active. Persistent notification visible."
        } else {
            "Grant Microphone permission first before starting Background Wake."
        }
    }

    fun stopBackgroundWakeService() {
        _isSessionActive.value = false
        updateSettings { it.copy(wakePhraseEnabled = false) }
        MoseurWakeService.stop(appContext)
        _toastMessage.value = "Background wake service stopped."
    }

    fun openAccessibilitySettings() {
        val res = deviceController.openAccessibilitySettings()
        _toastMessage.value = res.spokenReply
    }

    fun openBatteryOptimizationSettings() {
        val res = deviceController.openBatteryOptimizationSettings()
        _toastMessage.value = res.spokenReply
    }

    fun getAvailableTtsVoices(): List<String> = voiceEngine.getAvailableVoiceNames()

    fun testCharacterVoice() {
        val sample = "Hello! I am ${settings.value.assistantName}, ready to control your Android phone."
        speakWithPreferredVoice(sample, showErrors = true)
    }

    private fun speakWithPreferredVoice(text: String, showErrors: Boolean = false) {
        val cfg = settings.value
        if (cfg.isSpeechSuppressed) {
            voiceEngine.resumeSessionListening(500L)
            return
        }
        if (cfg.voiceProvider != "PHONE_TTS" && cfg.customVoiceApiKey.isNotBlank() && cfg.customVoiceId.isNotBlank()) {
            voiceEngine.stopListening()
            viewModelScope.launch {
                val res = characterVoicePlayer.speakWithCustomApi(
                    text = text,
                    provider = cfg.voiceProvider,
                    endpointBase = cfg.customVoiceEndpoint,
                    apiKey = cfg.customVoiceApiKey,
                    voiceId = cfg.customVoiceId
                )
                res.onSuccess {
                    voiceEngine.resumeSessionListening(700L)
                }.onFailure { err ->
                    if (showErrors) _toastMessage.value = "Custom voice error: ${err.localizedMessage}. Falling back to phone voice."
                    voiceEngine.speak(text)
                }
            }
        } else {
            voiceEngine.speak(text)
        }
    }

    fun emergencyStop() {
        lastCommandJob?.cancel()
        _isSessionActive.value = false
        voiceEngine.emergencyStop()
        characterVoicePlayer.stop()
        MoseurWakeService.stop(appContext)
        updateSettings { it.copy(wakePhraseEnabled = false) }
        _pendingApproval.value = null
        _coreState.value = OpticalCoreState.PAUSED
        voiceEngine.playTone("stop", settings.value.audioTactility)
        viewModelScope.launch {
            repository.logAudit(
                triggerText = "Emergency Stop button",
                actionName = "EMERGENCY_STOP",
                target = "Voice / Queue",
                stateName = TaskExecutionState.CANCELLED.name,
                permissionNote = "Owner Override",
                evidence = "Session stopped, TTS silenced, pending actions cleared."
            )
            _toastMessage.value = "STOP: Mic session and pending actions halted."
        }
    }

    fun submitCommand(rawInput: String, fromVoice: Boolean = false) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return
        if (settings.value.privacyPaused) {
            _toastMessage.value = "Privacy Pause is enabled. Disable it in System to execute commands."
            return
        }
        val parsed = CortexCommandRouter.parse(trimmed, customWakeList())
        lastCommandJob?.cancel()
        lastCommandJob = viewModelScope.launch {
            repository.addMessage(sender = "USER", text = trimmed, pathLabel = "INPUT", taskState = "QUEUED")
            val needsApproval = requiresApproval(parsed, settings.value.autonomyMode)
            if (needsApproval) {
                val summary = approvalSummary(parsed)
                _pendingApproval.value = PendingApprovalAction(
                    triggerText = trimmed,
                    summary = summary,
                    targetDescription = targetDescription(parsed),
                    command = parsed
                )
                _coreState.value = OpticalCoreState.THINKING
                voiceEngine.playTone("warn", settings.value.audioTactility)
                repository.addMessage(
                    sender = "MUSI",
                    text = "Approval required before executing: $summary",
                    pathLabel = "GUARDIAN",
                    taskState = TaskExecutionState.WAITING_FOR_APPROVAL.name
                )
                repository.logAudit(
                    triggerText = trimmed,
                    actionName = parsed::class.simpleName.orEmpty(),
                    target = targetDescription(parsed),
                    stateName = TaskExecutionState.WAITING_FOR_APPROVAL.name,
                    permissionNote = "Autonomy=${settings.value.autonomyMode.label}",
                    evidence = "Held for explicit owner confirmation"
                )
            } else {
                executeParsedCommand(trimmed, parsed)
            }
        }
    }

    fun approvePendingAction() {
        val action = _pendingApproval.value ?: return
        _pendingApproval.value = null
        viewModelScope.launch { executeParsedCommand(action.triggerText, action.command) }
    }

    fun cancelPendingAction() {
        val action = _pendingApproval.value ?: return
        _pendingApproval.value = null
        _coreState.value = restingCoreState()
        viewModelScope.launch {
            repository.logAudit(
                triggerText = action.triggerText,
                actionName = action.command::class.simpleName.orEmpty(),
                target = action.targetDescription,
                stateName = TaskExecutionState.CANCELLED.name,
                permissionNote = "Declined by owner",
                evidence = "Cancelled before execution"
            )
            repository.addMessage(
                sender = "MUSI",
                text = "Cancelled: ${action.summary}",
                pathLabel = "GUARDIAN",
                taskState = TaskExecutionState.CANCELLED.name
            )
        }
    }

    private fun requiresApproval(command: ParsedCommand, mode: AutonomyMode): Boolean {
        val alwaysConfirm = command is ParsedCommand.DialNumber ||
            command is ParsedCommand.SendSmsDraft ||
            command is ParsedCommand.SendEmailDraft ||
            command is ParsedCommand.AddCalendarEvent
        return when (mode) {
            AutonomyMode.OBSERVER -> command !is ParsedCommand.CheckBattery &&
                command !is ParsedCommand.CheckStorage &&
                command !is ParsedCommand.CheckTime &&
                command !is ParsedCommand.MorningBriefing &&
                command !is ParsedCommand.DeepAiQuery &&
                command !is ParsedCommand.OpenMasterSpec
            AutonomyMode.BALANCED -> alwaysConfirm
            AutonomyMode.AUTONOMOUS -> command is ParsedCommand.SendSmsDraft || command is ParsedCommand.SendEmailDraft
        }
    }

    private fun approvalSummary(command: ParsedCommand): String = when (command) {
        is ParsedCommand.DialNumber -> "Open phone dialer for ${command.target.ifBlank { "a number" }}"
        is ParsedCommand.SendSmsDraft -> "Open SMS draft (${command.message.take(40)})"
        is ParsedCommand.SendEmailDraft -> "Prepare email draft: ${command.subject}"
        is ParsedCommand.AddCalendarEvent -> "Open Calendar to add '${command.title}'"
        is ParsedCommand.SetTorch -> if (command.enable) "Turn on flashlight" else "Turn off flashlight"
        is ParsedCommand.OpenApp -> "Launch ${command.appName}"
        else -> command::class.simpleName ?: "Device action"
    }

    private fun targetDescription(command: ParsedCommand): String = when (command) {
        is ParsedCommand.OpenApp -> command.appName
        is ParsedCommand.DialNumber -> command.target.ifBlank { "Dialer" }
        is ParsedCommand.SearchYouTube -> command.query
        is ParsedCommand.SearchWeb -> command.query
        is ParsedCommand.SetAlarm -> "${command.hour}:${String.format("%02d", command.minute)}"
        is ParsedCommand.AddTask -> command.title
        is ParsedCommand.SaveMemory -> command.note.take(40)
        else -> command::class.simpleName ?: "Local"
    }

    private suspend fun executeParsedCommand(triggerText: String, command: ParsedCommand) {
        _coreState.value = OpticalCoreState.EXECUTING
        when (command) {
            is ParsedCommand.CheckBattery -> {
                val tel = telemetryReader.read(deviceController.isTorchOn())
                _telemetry.value = tel
                val chargeNote = if (tel.isCharging) "and charging" else "on battery"
                val reply = if (tel.batteryPercent >= 0) "Battery is at ${tel.batteryPercent}% ($chargeNote)." else "Battery telemetry unavailable."
                recordVerified("BATTERY", "Telemetry", reply, "BatteryManager=${tel.batteryPercent}%", triggerText)
            }
            is ParsedCommand.CheckStorage -> {
                val tel = telemetryReader.read(deviceController.isTorchOn())
                _telemetry.value = tel
                val reply = "Storage: ${String.format("%.1f", tel.freeStorageGb)} GB free out of ${String.format("%.0f", tel.totalStorageGb)} GB. RAM available: ${tel.availableRamMb} MB."
                recordVerified("STORAGE", "StatFs", reply, "free=${String.format("%.1f", tel.freeStorageGb)}GB", triggerText)
            }
            is ParsedCommand.CheckTime -> {
                val tel = telemetryReader.read(deviceController.isTorchOn())
                _telemetry.value = tel
                recordVerified("CLOCK", "System Time", "It is ${tel.currentTimeLabel} (${tel.currentTimezone}).", "Local clock", triggerText)
            }
            is ParsedCommand.MorningBriefing -> {
                val tel = telemetryReader.read(deviceController.isTorchOn())
                _telemetry.value = tel
                val openTasks = tasks.value.count { !it.isDone }
                val activeVideos = videos.value.count { it.stageName != VideoStage.PUBLISHED.name }
                val reply = "Hey Moseur briefing at ${tel.currentTimeLabel}. Battery ${tel.batteryPercent}%, ${tel.networkLabel}. You have $openTasks open task(s) and $activeVideos active video project(s). Personal window: ${settings.value.personalTimeRange}, Work start: ${settings.value.workStartTime}."
                recordVerified("BRIEFING", "Daily Status", reply, "tasks=$openTasks, videos=$activeVideos", triggerText)
            }
            is ParsedCommand.AddTask -> {
                repository.addTask(title = command.title, priority = "NORMAL", dueLabel = "Today")
                recordVerified("ADD_TASK", command.title, "Added task: \"${command.title}\".", "Inserted into Room tasks", triggerText)
            }
            is ParsedCommand.SaveMemory -> {
                repository.addMemory(
                    title = command.note.take(36),
                    content = command.note,
                    category = "DECISION",
                    source = "Voice / Owner",
                    confirmationStatus = "CONFIRMED"
                )
                recordVerified("SAVE_MEMORY", "Room Memory", "Saved to confirmed memory: \"${command.note.take(80)}\".", "Inserted into Room memories", triggerText)
            }
            is ParsedCommand.ToggleSharingan -> {
                val nextStyle = if (settings.value.opticalStyle == OpticalStyle.MUSI_CORE) OpticalStyle.SHARINGAN else OpticalStyle.MUSI_CORE
                updateSettings { it.copy(opticalStyle = nextStyle) }
                recordVerified("OPTICAL_CORE", nextStyle.label, "Optical Core switched to ${nextStyle.label}.", "UI mode updated", triggerText)
            }
            is ParsedCommand.OpenMasterSpec -> {
                openMasterSpecSheet()
                recordVerified("MASTER_SPEC", "Blueprint", "Opened the converted Hey Moseur Mobile Master Specification.", "Loaded asset markdown", triggerText)
            }
            is ParsedCommand.StopSession -> {
                stopAssistantSession()
                repository.addMessage(
                    sender = "MUSI",
                    text = "Listening stopped. Tap START anytime to continue.",
                    pathLabel = "FAST_PATH",
                    taskState = TaskExecutionState.SUCCEEDED.name
                )
            }
            is ParsedCommand.LocalIdentity -> {
                val name = settings.value.assistantName.ifBlank { "Moseur" }
                val creator = settings.value.creatorName.ifBlank { "Moseur Rahaman Mondal" }
                val lower = triggerText.lowercase()
                val isBanglish = lower.containsAny("tomke", "tomake", "banaya", "baniye", "tomar", "tumi", "malik", "korte")
                val isBengaliScript = triggerText.any { it in '\u0980'..'\u09FF' }
                val reply = when {
                    command.kind == "capabilities" && isBengaliScript ->
                        "আমি $name! আমি টর্চ অন/অফ, WhatsApp ও WhatsApp Business খোলা ও চ্যাট/মেসেজ ড্রাফট, YouTube গান চালানো, অ্যালার্ম/টাইমার, ব্যাটারি চেক, Accessibility চালু থাকলে Home/Back/Screenshot/Scroll/Tap, এবং AI প্রশ্নের উত্তর দিতে পারি।"
                    command.kind == "capabilities" ->
                        "I am $name! I can control Flashlight, open WhatsApp & WhatsApp Business (auto-search chats & draft messages with Accessibility), play YouTube Music, set Alarms/Timers, check Battery/Storage, run Home/Back/Screenshot/Scroll/Tap, and answer AI questions."
                    command.kind == "creator" && isBengaliScript ->
                        "আমাকে $creator বানিয়েছেন।"
                    command.kind == "creator" && isBanglish ->
                        "Amake $creator baniyechen."
                    command.kind == "creator" ->
                        "I was created by $creator."
                    isBengaliScript ->
                        "আমি $name—আপনার পার্সোনাল Android ভয়েস অ্যাসিস্ট্যান্ট। আমাকে $creator বানিয়েছেন।"
                    isBanglish ->
                        "Ami $name—apnar personal Android voice assistant. Amake $creator baniyechen."
                    else ->
                        "I am $name, your personal Android voice assistant, created by $creator."
                }
                recordVerified("IDENTITY", creator, reply, "Local identity/capabilities reply", triggerText)
            }
            is ParsedCommand.DeepAiQuery -> {
                _coreState.value = if (settings.value.opticalStyle == OpticalStyle.SHARINGAN) OpticalCoreState.ADVANCED else OpticalCoreState.THINKING
                val cfg = settings.value
                val agentMode = JarvisAgentEngine.mightNeedDeviceAction(command.prompt)
                val promptForAi = if (agentMode) {
                    JarvisAgentEngine.buildAgentContextPrompt(command.prompt, deviceController)
                } else {
                    command.prompt
                }
                val historyPairs = if (agentMode) {
                    emptyList()
                } else {
                    messages.value
                        .filter { !it.isPlaceholderAi && it.taskState != TaskExecutionState.FAILED.name && it.text.isNotBlank() }
                        .takeLast(8)
                        .map { it.sender to it.text }
                }
                val reply = aiRepository.respond(
                    prompt = promptForAi,
                    locale = cfg.voiceLocale,
                    assistantName = cfg.assistantName,
                    creatorName = cfg.creatorName,
                    customPersona = cfg.customPersona,
                    history = historyPairs,
                    aiProvider = cfg.aiProvider,
                    customAiEndpoint = cfg.customAiEndpoint,
                    customAiModel = cfg.customAiModel,
                    customAiApiKey = cfg.customAiApiKey,
                    onStreamDelta = { partial -> if (!agentMode) _partialTranscript.value = partial.takeLast(120) }
                )
                _partialTranscript.value = ""
                if (!reply.isError && agentMode) {
                    val plan = JarvisAgentEngine.parseAndExecute(reply.text, deviceController)
                    val anyFailed = plan.executedActions.any { it.state == TaskExecutionState.FAILED || it.state == TaskExecutionState.BLOCKED }
                    val finalState = if (anyFailed) TaskExecutionState.BLOCKED.name else TaskExecutionState.SUCCEEDED.name
                    val path = if (plan.wasActionPlan) "JARVIS_AGENT" else reply.sourceLabel
                    repository.addMessage(
                        sender = "MUSI",
                        text = plan.spokenReply,
                        pathLabel = path,
                        taskState = finalState,
                        isPlaceholderAi = reply.isPlaceholder
                    )
                    repository.logAudit(
                        triggerText = triggerText,
                        actionName = if (plan.wasActionPlan) "JARVIS_PLAN" else "AI_QUERY",
                        target = if (plan.wasActionPlan) "${plan.executedActions.size} action(s)" else reply.sourceLabel,
                        stateName = finalState,
                        permissionNote = if (cfg.aiProvider == "OPENAI_COMPAT") "Owner Custom AI API" else "Firebase App Check",
                        evidence = plan.executedActions.joinToString("; ") { "${it.actionName}=${it.state.name}" }.ifBlank { "Live AI reply" }
                    )
                    speakWithPreferredVoice(plan.spokenReply)
                } else {
                    repository.addMessage(
                        sender = "MUSI",
                        text = reply.text,
                        pathLabel = reply.sourceLabel,
                        taskState = if (reply.isError) TaskExecutionState.FAILED.name else TaskExecutionState.SUCCEEDED.name,
                        isPlaceholderAi = reply.isPlaceholder
                    )
                    repository.logAudit(
                        triggerText = triggerText,
                        actionName = "AI_QUERY",
                        target = reply.sourceLabel,
                        stateName = if (reply.isError) TaskExecutionState.FAILED.name else TaskExecutionState.SUCCEEDED.name,
                        permissionNote = if (cfg.aiProvider == "OPENAI_COMPAT") "Owner Custom AI API" else "Firebase App Check",
                        evidence = if (reply.isError) reply.text.take(90) else "Live AI reply"
                    )
                    if (!reply.isError) speakWithPreferredVoice(reply.text) else voiceEngine.resumeSessionListening(900L)
                }
                delay(600L)
                _coreState.value = restingCoreState()
            }
            else -> {
                val res = deviceController.execute(command)
                if (res.newTorchState != null) {
                    _telemetry.value = _telemetry.value.copy(torchOn = res.newTorchState)
                }
                repository.addMessage(
                    sender = "MUSI",
                    text = "${res.spokenReply} (${res.state.label})",
                    pathLabel = "FAST_PATH",
                    taskState = res.state.name
                )
                repository.logAudit(
                    triggerText = triggerText,
                    actionName = res.actionName,
                    target = res.target,
                    stateName = res.state.name,
                    permissionNote = "Autonomy=${settings.value.autonomyMode.label}",
                    evidence = res.evidence
                )
                voiceEngine.playTone(if (res.state == TaskExecutionState.SUCCEEDED) "ok" else "warn", settings.value.audioTactility)
                speakWithPreferredVoice(res.spokenReply)
                _coreState.value = if (res.state == TaskExecutionState.SUCCEEDED) OpticalCoreState.VERIFIED else restingCoreState()
                delay(900L)
                _coreState.value = restingCoreState()
            }
        }
    }

    private suspend fun recordVerified(action: String, target: String, reply: String, evidence: String, trigger: String) {
        repository.addMessage(
            sender = "MUSI",
            text = reply,
            pathLabel = "FAST_PATH",
            taskState = TaskExecutionState.SUCCEEDED.name
        )
        repository.logAudit(
            triggerText = trigger,
            actionName = action,
            target = target,
            stateName = TaskExecutionState.SUCCEEDED.name,
            permissionNote = "Local Fast Path",
            evidence = evidence
        )
        voiceEngine.playTone("ok", settings.value.audioTactility)
        speakWithPreferredVoice(reply)
        _coreState.value = OpticalCoreState.VERIFIED
        delay(800L)
        _coreState.value = restingCoreState()
    }

    fun inspectPickedImage(uri: Uri) {
        val label = resolveFileName(uri) ?: "Picked image"
        viewModelScope.launch {
            _coreState.value = OpticalCoreState.THINKING
            repository.addMessage(
                sender = "USER",
                text = "Inspect image: $label",
                pathLabel = "VISION_INPUT",
                taskState = "QUEUED",
                imageUri = uri.toString()
            )
            val reply = aiRepository.analyzeImage(
                imageUri = uri,
                imageLabel = label,
                userPrompt = "Inspect this creator/mobile screenshot and give concise useful feedback.",
                locale = settings.value.voiceLocale,
                assistantName = settings.value.assistantName,
                creatorName = settings.value.creatorName,
                customPersona = settings.value.customPersona
            )
            repository.addMessage(
                sender = "MUSI",
                text = reply.text,
                pathLabel = reply.sourceLabel,
                taskState = if (reply.isError) TaskExecutionState.FAILED.name else TaskExecutionState.SUCCEEDED.name,
                isPlaceholderAi = reply.isPlaceholder
            )
            repository.logAudit(
                triggerText = "Photo Picker ($label)",
                actionName = "VISION_INSPECT",
                target = label,
                stateName = if (reply.isError) TaskExecutionState.FAILED.name else TaskExecutionState.SUCCEEDED.name,
                permissionNote = "Zero-Permission Photo Picker",
                evidence = if (reply.isError) reply.text.take(80) else "Live Gemini Vision analysis"
            )
            if (!reply.isError) speakWithPreferredVoice(reply.text)
            delay(500L)
            _coreState.value = restingCoreState()
        }
    }

    private fun String.containsAny(vararg tokens: String): Boolean = tokens.any { this.contains(it) }

    private fun resolveFileName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    fun speakMessage(text: String) {
        speakWithPreferredVoice(text)
    }

    // Studio CRUD
    fun addTask(title: String, detail: String, priority: String, due: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.addTask(title, detail, priority, due) }
    }

    fun toggleTaskDone(task: TaskEntity) {
        viewModelScope.launch { repository.updateTask(task.copy(isDone = !task.isDone)) }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch { repository.deleteTask(task) }
    }

    fun addVideo(title: String, stage: String, targetDate: String, hours: Int, sponsor: String, notes: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.addVideo(title, stage, targetDate, hours, sponsor, notes) }
    }

    fun advanceVideoStage(video: VideoProjectEntity) {
        val current = runCatching { VideoStage.valueOf(video.stageName) }.getOrDefault(VideoStage.IDEA)
        viewModelScope.launch { repository.updateVideo(video.copy(stageName = current.next().name)) }
    }

    fun deleteVideo(video: VideoProjectEntity) {
        viewModelScope.launch { repository.deleteVideo(video) }
    }

    fun addSponsor(brand: String, deliverable: String, deadline: String, feeInr: Int, status: String, email: String, draft: String) {
        if (brand.isBlank()) return
        viewModelScope.launch { repository.addSponsor(brand, deliverable, deadline, feeInr, status, email, draft) }
    }

    fun updateSponsorStatus(sponsor: SponsorEntity, status: String) {
        viewModelScope.launch { repository.updateSponsor(sponsor.copy(paymentStatus = status)) }
    }

    fun draftSponsorEmail(sponsor: SponsorEntity) {
        val subject = "Follow-up: ${sponsor.brandName} - ${sponsor.deliverable}"
        val body = sponsor.draftReply.ifBlank {
            "Hi ${sponsor.brandName} team,\n\nQuick update regarding '${sponsor.deliverable}' (target: ${sponsor.deadlineLabel}). Please share confirmation on the next step.\n\nBest regards,"
        }
        val res = deviceController.openEmailDraft(sponsor.contactEmail, subject, body)
        _toastMessage.value = res.spokenReply
        viewModelScope.launch {
            repository.logAudit(
                triggerText = "Sponsor Email Draft",
                actionName = res.actionName,
                target = sponsor.brandName,
                stateName = res.state.name,
                permissionNote = "Draft only — never auto-sent",
                evidence = res.evidence
            )
        }
    }

    fun deleteSponsor(sponsor: SponsorEntity) {
        viewModelScope.launch { repository.deleteSponsor(sponsor) }
    }

    fun addMemory(title: String, content: String, category: String, status: String) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch { repository.addMemory(title, content, category, "Owner Entry", status) }
    }

    fun correctMemory(existing: MemoryEntity, newContent: String, newStatus: String) {
        if (newContent.isBlank()) return
        viewModelScope.launch { repository.correctMemory(existing, newContent, newStatus) }
    }

    fun deleteMemory(memory: MemoryEntity) {
        viewModelScope.launch { repository.deleteMemory(memory) }
    }

    fun addResearchIdea(title: String, angle: String, fit: String, effort: String, nextAction: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.addResearchIdea(title, angle, fit, effort, nextAction) }
    }

    fun deleteResearchIdea(idea: ResearchIdeaEntity) {
        viewModelScope.launch { repository.deleteResearchIdea(idea) }
    }

    fun addPronunciation(term: String, spoken: String) {
        viewModelScope.launch { repository.addPronunciation(term, spoken) }
    }

    fun deletePronunciation(entry: PronunciationEntity) {
        viewModelScope.launch { repository.deletePronunciation(entry) }
    }

    fun clearAuditLogs() {
        viewModelScope.launch { repository.clearAuditLogs() }
    }

    fun clearChatHistory() {
        viewModelScope.launch { repository.clearMessages() }
    }

    // Focus timer
    fun startFocusTimer(minutes: Int = 25) {
        focusJob?.cancel()
        _focusSecondsLeft.value = minutes * 60
        _focusRunning.value = true
        voiceEngine.playTone("wake", settings.value.audioTactility)
        focusJob = viewModelScope.launch {
            while (_focusSecondsLeft.value > 0 && _focusRunning.value) {
                delay(1000L)
                _focusSecondsLeft.value -= 1
            }
            if (_focusSecondsLeft.value == 0) {
                _focusRunning.value = false
                voiceEngine.playTone("ok", settings.value.audioTactility)
                voiceEngine.speak("Focus block completed. Great session.")
                _toastMessage.value = "Focus block finished!"
            }
        }
    }

    fun pauseFocusTimer() {
        _focusRunning.value = false
        focusJob?.cancel()
    }

    fun resetFocusTimer(minutes: Int = 25) {
        focusJob?.cancel()
        _focusRunning.value = false
        _focusSecondsLeft.value = minutes * 60
    }

    // Exports & Master Prompt Spec
    fun exportMemoriesJson() {
        val root = JSONObject()
        val memArr = JSONArray()
        memories.value.forEach { m ->
            memArr.put(
                JSONObject()
                    .put("title", m.title)
                    .put("content", m.content)
                    .put("category", m.category)
                    .put("status", m.confirmationStatus)
                    .put("source", m.source)
                    .put("correctionHistory", m.correctionHistory)
            )
        }
        root.put("app", "Hey Moseur")
        root.put("memories", memArr)
        val res = deviceController.shareText("Hey Moseur Memory Export", root.toString(2))
        _toastMessage.value = res.spokenReply
    }

    private fun loadMasterSpecFromAssets() {
        val text = runCatching {
            appContext.assets.open("MUSI_MOBILE_MASTER_PROMPT.md").bufferedReader().use { it.readText() }
        }.getOrElse { "Mobile Master Prompt asset unavailable." }
        _masterSpecText.value = text
    }

    fun openMasterSpecSheet() {
        _showMasterSpecSheet.value = true
    }

    fun dismissMasterSpecSheet() {
        _showMasterSpecSheet.value = false
    }

    fun copyMasterSpecToClipboard() {
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Hey Moseur Mobile Master Prompt", _masterSpecText.value))
        _toastMessage.value = "Mobile Master Prompt copied to clipboard."
    }

    fun shareMasterSpec() {
        deviceController.shareText("Hey Moseur Mobile Master Prompt v2.0", _masterSpecText.value)
    }

    fun buildConnectorHealthList(hasMicPerm: Boolean, hasNotifPerm: Boolean): List<ConnectorHealth> {
        return listOf(
            ConnectorHealth("Android Intents", "Device Control", ConnectorState.READY_VIA_INTENT, "Torch, alarms, apps, dialer, drafts, YouTube, maps, settings"),
            ConnectorHealth("SpeechRecognizer", "Voice Input", if (hasMicPerm) ConnectorState.ACTIVE else ConnectorState.NEEDS_PERMISSION, "On-device EN/HI/BN/Hinglish voice capture"),
            ConnectorHealth("TextToSpeech", "Voice Output", ConnectorState.ACTIVE, "Local speech synthesis with pronunciation dictionary"),
            ConnectorHealth("Room Local Memory", "Persistence", ConnectorState.ACTIVE, "Tasks, videos, sponsors, confirmed memories & audit logs"),
            ConnectorHealth("Device Telemetry", "Hardware", ConnectorState.ACTIVE, "Battery, storage, RAM, refresh rate & network"),
            ConnectorHealth("Photo Picker Vision", "Media", ConnectorState.READY_VIA_INTENT, "Zero-permission image picking (AI analysis needs Firebase)"),
            ConnectorHealth("Notifications", "Alerts", if (hasNotifPerm) ConnectorState.ACTIVE else ConnectorState.NEEDS_PERMISSION, "Routine & background service notifications"),
            ConnectorHealth("Background Wake Service", "Always-On Voice", if (isBackgroundWakeRunning.value) ConnectorState.ACTIVE else ConnectorState.READY_VIA_INTENT, "Android 14+ foreground microphone service with Stop notification"),
            ConnectorHealth("Accessibility Control", "Full Phone Control", if (isAccessibilityEnabled.value) ConnectorState.ACTIVE else ConnectorState.NEEDS_PERMISSION, "Home, Back, Recents, Screenshot, Lock, Scroll & Tap-by-Text"),
            ConnectorHealth("Custom Character Voice API", "Voice Clone / TTS", if (settings.value.voiceProvider != "PHONE_TTS" && settings.value.customVoiceApiKey.isNotBlank()) ConnectorState.ACTIVE else ConnectorState.NOT_CONFIGURED, "Owner-supplied ElevenLabs or OpenAI-compatible Voice ID"),
            ConnectorHealth(
                "AI Brain",
                "Cloud AI",
                when {
                    settings.value.aiProvider == "OPENAI_COMPAT" && settings.value.customAiApiKey.isNotBlank() -> ConnectorState.ACTIVE
                    aiRepository.isFirebaseInitialized() -> ConnectorState.ACTIVE
                    else -> ConnectorState.NEEDS_PERMISSION
                },
                when {
                    settings.value.aiProvider == "OPENAI_COMPAT" && settings.value.customAiApiKey.isNotBlank() ->
                        "Custom API active (${settings.value.customAiModel})"
                    aiRepository.isFirebaseInitialized() -> "Live Gemini via Firebase AI Logic"
                    else -> "Push app/google-services.json OR add OpenRouter/Groq key in Routine"
                }
            ),
            ConnectorHealth("Firestore Cloud Sync", "Cloud Sync", ConnectorState.NOT_CONFIGURED, "Local Room database active (no sign-in required)"),
            ConnectorHealth("Gmail / Calendar API", "Google Workspace", ConnectorState.NOT_CONFIGURED, "Email/Calendar drafts work via local Android Intents"),
            ConnectorHealth("YouTube / vidIQ / GitHub", "Creator APIs", ConnectorState.NOT_CONFIGURED, "OAuth connectors not yet connected")
        )
    }

    override fun onCleared() {
        super.onCleared()
        focusJob?.cancel()
        characterVoicePlayer.stop()
        voiceEngine.release()
    }
}
