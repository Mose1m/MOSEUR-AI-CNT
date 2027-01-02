package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.configureAppCheck
import com.example.data.JarvisConstants
import com.example.service.JarvisController
import com.example.ui.home.HomeScreen
import com.example.ui.home.PowerOnScreen
import com.example.ui.settings.AccessibilityExplainerView
import com.example.ui.settings.ApiKeyEntryView
import com.example.ui.settings.IdentityEditorView
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette

class MainActivity : ComponentActivity() {

    private enum class Route {
        POWER_ON,
        HOME,
        SETTINGS,
        API_KEY,
        IDENTITY,
        ACCESSIBILITY_EXPLAINER
    }

    private lateinit var controller: JarvisController
    private var showBatteryPrompt by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        controller.syncWakeWordServiceState()
        maybeShowBatteryPrompt()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        controller = JarvisController.getInstance(applicationContext)
        requestStartupPermissions()

        setContent {
            val isDark by controller.prefs.isDarkThemeFlow.collectAsState()
            val orbState by controller.orbState.collectAsState()
            val audioLevel by controller.audioLevel.collectAsState()
            val hasApiKey by controller.prefs.hasApiKeyFlow.collectAsState()
            val maskedKey by controller.prefs.maskedApiKeyFlow.collectAsState()
            val selectedLanguage by controller.prefs.languageFlow.collectAsState()
            val userName by controller.prefs.userNameFlow.collectAsState()
            val userTitle by controller.prefs.userTitleFlow.collectAsState()
            val userProgram by controller.prefs.userProgramFlow.collectAsState()
            val continuousHandsFree by controller.prefs.continuousHandsFreeFlow.collectAsState()
            val wakeWordEnabled by controller.prefs.wakeWordEnabledFlow.collectAsState()
            val wakeModelInstalled by controller.wakeModelInstalled.collectAsState()
            val wakeModelDownloading by controller.wakeModelDownloading.collectAsState()
            val wakeModelProgress by controller.wakeModelProgress.collectAsState()
            val phoneTaskRunning by controller.phoneTaskRunning.collectAsState()
            val transientError by controller.transientError.collectAsState()

            var route by remember { mutableStateOf(Route.POWER_ON) }
            var subReturnRoute by remember { mutableStateOf(Route.SETTINGS) }

            BackHandler(enabled = route != Route.HOME && route != Route.POWER_ON) {
                route = when (route) {
                    Route.API_KEY -> Route.SETTINGS
                    Route.IDENTITY,
                    Route.ACCESSIBILITY_EXPLAINER -> subReturnRoute
                    Route.SETTINGS -> Route.HOME
                    Route.HOME, Route.POWER_ON -> route
                }
            }

            JarvisTheme(isDark = isDark) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = route,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(320)) togetherWith
                                fadeOut(animationSpec = tween(220))
                        },
                        label = "moseur_nav"
                    ) { currentRoute ->
                        when (currentRoute) {
                            Route.POWER_ON -> PowerOnScreen(
                                onActivated = {
                                    route = Route.HOME
                                }
                            )

                            Route.HOME -> HomeScreen(
                                orbState = orbState,
                                audioLevel = audioLevel,
                                hasApiKey = hasApiKey,
                                continuousHandsFree = continuousHandsFree,
                                phoneTaskRunning = phoneTaskRunning,
                                transientError = transientError,
                                onStartSession = { controller.startSession() },
                                onStopSession = { controller.stopSession() },
                                onOpenControl = {
                                    subReturnRoute = Route.HOME
                                    route = Route.ACCESSIBILITY_EXPLAINER
                                },
                                onOpenCharacter = {
                                    subReturnRoute = Route.HOME
                                    route = Route.IDENTITY
                                },
                                onOpenSettings = { route = Route.SETTINGS }
                            )

                            Route.SETTINGS -> SettingsScreen(
                                prefs = controller.prefs,
                                maskedApiKey = maskedKey,
                                selectedLanguage = selectedLanguage,
                                userName = userName,
                                userTitle = userTitle,
                                continuousHandsFree = continuousHandsFree,
                                wakeWordEnabled = wakeWordEnabled,
                                wakeModelInstalled = wakeModelInstalled,
                                wakeModelDownloading = wakeModelDownloading,
                                wakeModelProgress = wakeModelProgress,
                                isDarkTheme = isDark,
                                onBack = { route = Route.HOME },
                                onOpenApiKey = { route = Route.API_KEY },
                                onCycleLanguage = {
                                    val list = JarvisConstants.ALL_LANGUAGES
                                    val idx = list.indexOf(selectedLanguage.lowercase())
                                    val next = list[(idx + 1) % list.size]
                                    controller.prefs.setLanguage(next)
                                },
                                onOpenIdentity = {
                                    subReturnRoute = Route.SETTINGS
                                    route = Route.IDENTITY
                                },
                                onToggleContinuousHandsFree = { enabled ->
                                    controller.prefs.setContinuousHandsFree(enabled)
                                },
                                onToggleWakeWord = { enabled ->
                                    controller.prefs.setWakeWordEnabled(enabled)
                                    controller.onWakeWordSettingChanged(enabled)
                                },
                                onWakeModelAction = {
                                    if (!wakeModelDownloading) {
                                        if (wakeModelInstalled) {
                                            controller.deleteWakeModel()
                                        } else {
                                            controller.downloadWakeModel()
                                        }
                                    }
                                },
                                onToggleTheme = { dark ->
                                    controller.prefs.setDarkTheme(dark)
                                },
                                onOpenPhoneControlExplainer = {
                                    subReturnRoute = Route.SETTINGS
                                    route = Route.ACCESSIBILITY_EXPLAINER
                                }
                            )

                            Route.API_KEY -> ApiKeyEntryView(
                                initialKey = controller.prefs.getUserOverrideKey().orEmpty(),
                                isUsingDefaultKey = controller.prefs.isUsingDefaultKey(),
                                onSave = { key ->
                                    controller.prefs.setApiKey(key)
                                    route = Route.SETTINGS
                                },
                                onClear = {
                                    controller.prefs.clearApiKey()
                                },
                                onCancel = { route = Route.SETTINGS }
                            )

                            Route.IDENTITY -> IdentityEditorView(
                                initialUserName = userName,
                                initialUserTitle = userTitle,
                                initialUserProgram = userProgram,
                                onSave = { newName, newTitle, newProgram ->
                                    controller.prefs.setUserName(newName)
                                    controller.prefs.setUserTitle(newTitle)
                                    controller.prefs.setUserProgram(newProgram)
                                    route = subReturnRoute
                                },
                                onBack = { route = subReturnRoute }
                            )

                            Route.ACCESSIBILITY_EXPLAINER -> AccessibilityExplainerView(
                                onBack = { route = subReturnRoute }
                            )
                        }
                    }

                    if (showBatteryPrompt && route != Route.POWER_ON) {
                        BatteryExemptionOverlay(
                            onAllow = {
                                controller.prefs.markBatteryPromptShown()
                                showBatteryPrompt = false
                                openBatteryExemptionSettings()
                            },
                            onDismiss = {
                                controller.prefs.markBatteryPromptShown()
                                showBatteryPrompt = false
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        controller.syncWakeWordServiceState()
    }

    private fun requestStartupPermissions() {
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            controller.syncWakeWordServiceState()
            maybeShowBatteryPrompt()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun maybeShowBatteryPrompt() {
        if (!controller.prefs.isWakeWordEnabled() || controller.prefs.hasShownBatteryPrompt()) {
            return
        }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            showBatteryPrompt = true
        } else {
            controller.prefs.markBatteryPromptShown()
        }
    }

    @SuppressLint("BatteryLife")
    private fun openBatteryExemptionSettings() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        runCatching { startActivity(intent) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }
}

@Composable
private fun BatteryExemptionOverlay(
    onAllow: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val onePx = with(LocalDensity.current) { 1.toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.88f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .border(onePx, palette.divider)
                .padding(22.dp)
        ) {
            Text(
                text = "background wake word",
                style = JarvisTypography.statusMono,
                color = palette.primary
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Allow unrestricted battery use so MOSEUR AI CONTROL can keep listening when the screen is off.",
                style = JarvisTypography.bodyLight,
                color = palette.secondary
            )
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "later",
                        style = JarvisTypography.statusMono,
                        color = palette.secondary
                    )
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onAllow
                        )
                        .padding(start = 12.dp, end = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "allow",
                        style = JarvisTypography.statusMono,
                        color = palette.primary
                    )
                }
            }
        }
    }
}
