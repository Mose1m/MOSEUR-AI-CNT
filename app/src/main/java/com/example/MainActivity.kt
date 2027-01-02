package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.model.AppTab
import com.example.model.OpticalStyle
import com.example.ui.screens.CoreScreen
import com.example.ui.screens.MasterSpecSheet
import com.example.ui.screens.RoutineScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.SystemScreen
import com.example.ui.theme.HeyMusiTheme
import com.example.viewmodel.MusiViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run before setContent, ViewModels, or any Firebase operation
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        val launchedViaAssist = intent?.action == Intent.ACTION_ASSIST
        setContent {
            HeyMusiTheme {
                val vm: MusiViewModel = viewModel()
                HeyMusiApp(viewModel = vm, launchedViaAssist = launchedViaAssist)
            }
        }
    }
}

@Composable
private fun HeyMusiApp(
    viewModel: MusiViewModel,
    launchedViaAssist: Boolean
) {
    val context = LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingApproval.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val showMasterSpec by viewModel.showMasterSpecSheet.collectAsStateWithLifecycle()
    val masterSpecText by viewModel.masterSpecText.collectAsStateWithLifecycle()
    val focusSecondsLeft by viewModel.focusSecondsLeft.collectAsStateWithLifecycle()
    val focusRunning by viewModel.focusRunning.collectAsStateWithLifecycle()
    val isBackgroundWakeRunning by viewModel.isBackgroundWakeRunning.collectAsStateWithLifecycle()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabled.collectAsStateWithLifecycle()
    val isSessionActive by viewModel.isSessionActive.collectAsStateWithLifecycle()

    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val sponsors by viewModel.sponsors.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val pronunciations by viewModel.pronunciations.collectAsStateWithLifecycle()
    val researchIdeas by viewModel.researchIdeas.collectAsStateWithLifecycle()
    val riskAlerts by viewModel.riskAlerts.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
        if (granted) viewModel.startSingleVoiceListen()
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPermission = granted
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, hasMicPermission) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onForegroundStateChanged(true, hasMicPermission)
                Lifecycle.Event.ON_PAUSE -> viewModel.onForegroundStateChanged(false, hasMicPermission)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(launchedViaAssist) {
        if (launchedViaAssist && hasMicPermission) {
            viewModel.startSingleVoiceListen()
        }
    }

    val connectors = remember(hasMicPermission, hasNotifPermission, isBackgroundWakeRunning, isAccessibilityEnabled, settings.voiceProvider, settings.customVoiceApiKey, settings.aiProvider, settings.customAiApiKey) {
        viewModel.buildConnectorHealthList(hasMicPermission, hasNotifPermission)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        AppTab.CORE -> CoreScreen(
                            settings = settings,
                            telemetry = telemetry,
                            coreState = coreState,
                            isListening = isListening,
                            partialTranscript = partialTranscript,
                            rmsLevel = rmsLevel,
                            messages = messages,
                            pendingApproval = pendingApproval,
                            hasMicPermission = hasMicPermission,
                            onRequestMicPermission = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onStartVoice = viewModel::startSingleVoiceListen,
                            onStopVoice = viewModel::stopVoiceListen,
                            onToggleWakeLoop = viewModel::toggleWakeWordLoop,
                            onToggleOpticalStyle = {
                                viewModel.updateSettings {
                                    it.copy(
                                        opticalStyle = if (it.opticalStyle == OpticalStyle.MUSI_CORE) {
                                            OpticalStyle.SHARINGAN
                                        } else {
                                            OpticalStyle.MUSI_CORE
                                        }
                                    )
                                }
                            },
                            onSubmitCommand = viewModel::submitCommand,
                            onPickImage = viewModel::inspectPickedImage,
                            onApprovePending = viewModel::approvePendingAction,
                            onCancelPending = viewModel::cancelPendingAction,
                            onEmergencyStop = viewModel::emergencyStop,
                            onSpeakMessage = viewModel::speakMessage,
                            onClearMessages = viewModel::clearChatHistory,
                            onOpenMasterSpec = viewModel::openMasterSpecSheet,
                            isLiveGeminiEnabled = viewModel.isLiveGeminiEnabled,
                            isSessionActive = isSessionActive,
                            isAccessibilityEnabled = isAccessibilityEnabled,
                            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                            onSelectVoiceLocale = { loc -> viewModel.updateSettings { it.copy(voiceLocale = loc) } }
                        )

                        AppTab.STUDIO -> StudioScreen(
                            tasks = tasks,
                            videos = videos,
                            sponsors = sponsors,
                            memories = memories,
                            ideas = researchIdeas,
                            riskAlerts = riskAlerts,
                            onAddTask = viewModel::addTask,
                            onToggleTask = viewModel::toggleTaskDone,
                            onDeleteTask = viewModel::deleteTask,
                            onAddVideo = viewModel::addVideo,
                            onAdvanceVideo = viewModel::advanceVideoStage,
                            onDeleteVideo = viewModel::deleteVideo,
                            onAddSponsor = viewModel::addSponsor,
                            onUpdateSponsorStatus = viewModel::updateSponsorStatus,
                            onDraftSponsorEmail = viewModel::draftSponsorEmail,
                            onDeleteSponsor = viewModel::deleteSponsor,
                            onAddMemory = viewModel::addMemory,
                            onCorrectMemory = viewModel::correctMemory,
                            onDeleteMemory = viewModel::deleteMemory,
                            onExportMemories = viewModel::exportMemoriesJson,
                            onAddIdea = viewModel::addResearchIdea,
                            onDeleteIdea = viewModel::deleteResearchIdea,
                            onSearchYouTube = { query -> viewModel.submitCommand("search youtube $query") }
                        )

                        AppTab.ROUTINE -> RoutineScreen(
                            settings = settings,
                            telemetry = telemetry,
                            focusSecondsLeft = focusSecondsLeft,
                            focusRunning = focusRunning,
                            pronunciations = pronunciations,
                            availableTtsVoices = viewModel.getAvailableTtsVoices(),
                            onUpdateSettings = viewModel::updateSettings,
                            onRefreshTelemetry = viewModel::refreshTelemetry,
                            onStartFocus = viewModel::startFocusTimer,
                            onPauseFocus = viewModel::pauseFocusTimer,
                            onResetFocus = viewModel::resetFocusTimer,
                            onAddPronunciation = viewModel::addPronunciation,
                            onDeletePronunciation = viewModel::deletePronunciation,
                            onTestCharacterVoice = viewModel::testCharacterVoice
                        )

                        AppTab.SYSTEM -> SystemScreen(
                            settings = settings,
                            hasMicPermission = hasMicPermission,
                            hasNotifPermission = hasNotifPermission,
                            isBackgroundWakeRunning = isBackgroundWakeRunning,
                            isAccessibilityEnabled = isAccessibilityEnabled,
                            connectors = connectors,
                            auditLogs = auditLogs,
                            onUpdateSettings = viewModel::updateSettings,
                            onRequestMicPermission = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onRequestNotifPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onStartBackgroundWake = viewModel::startBackgroundWakeService,
                            onStopBackgroundWake = viewModel::stopBackgroundWakeService,
                            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                            onOpenBatteryOptimization = viewModel::openBatteryOptimizationSettings,
                            onTestCommand = viewModel::submitCommand,
                            onEmergencyStop = viewModel::emergencyStop,
                            onClearAuditLogs = viewModel::clearAuditLogs,
                            onOpenMasterSpec = viewModel::openMasterSpecSheet
                        )
                    }
                }
            }
        }
    }

    if (showMasterSpec) {
        MasterSpecSheet(
            specText = masterSpecText,
            onCopy = viewModel::copyMasterSpecToClipboard,
            onShare = viewModel::shareMasterSpec,
            onDismiss = viewModel::dismissMasterSpecSheet
        )
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.CORE -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    AppTab.STUDIO -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    AppTab.ROUTINE -> if (selected) Icons.Filled.Schedule else Icons.Outlined.Schedule
    AppTab.SYSTEM -> if (selected) Icons.Filled.Security else Icons.Outlined.Security
}
