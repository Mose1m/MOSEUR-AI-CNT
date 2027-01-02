package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.JarvisConstants
import com.example.data.JarvisPreferences
import com.example.live.VoicePreviewPlayer
import com.example.service.JarvisAccessibilityService
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette

/**
 * Full-screen MOSEUR settings without wake-phrase selector and with a single locked
 * deep dark male voice preview (Charon).
 */
@Composable
fun SettingsScreen(
    prefs: JarvisPreferences,
    maskedApiKey: String,
    selectedLanguage: String,
    userName: String,
    userTitle: String,
    continuousHandsFree: Boolean,
    wakeWordEnabled: Boolean,
    wakeModelInstalled: Boolean,
    wakeModelDownloading: Boolean,
    wakeModelProgress: Float,
    isDarkTheme: Boolean,
    onBack: () -> Unit,
    onOpenApiKey: () -> Unit,
    onCycleLanguage: () -> Unit,
    onOpenIdentity: () -> Unit,
    onToggleContinuousHandsFree: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onWakeModelAction: () -> Unit,
    onToggleTheme: (Boolean) -> Unit,
    onOpenPhoneControlExplainer: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var accessibilityOn by remember {
        mutableStateOf(JarvisAccessibilityService.isEnabled(context))
    }

    val previewPlayer = remember(context, prefs) {
        VoicePreviewPlayer(context = context, prefs = prefs)
    }
    var previewPlaying by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = JarvisAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            previewPlayer.stop()
        }
    }

    val wakeModelStatus = when {
        wakeModelDownloading -> "${(wakeModelProgress * 100).toInt()}%"
        wakeModelInstalled -> "installed · remove"
        else -> "download (~40mb)"
    }

    val identitySummary = buildString {
        append(userName.ifBlank { JarvisConstants.DEFAULT_USER_NAME }.lowercase())
        if (userTitle.isNotBlank()) {
            append(" · ")
            append(userTitle.lowercase())
        }
    }

    val voiceValue = when {
        previewPlaying -> "playing · tap to stop"
        !previewError.isNullOrBlank() -> previewError.orEmpty().lowercase()
        else -> JarvisConstants.VOICE_LABEL
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "settings", backLabel = "done", onBack = {
            previewPlayer.stop()
            onBack()
        })

        Spacer(modifier = Modifier.height(16.dp))
        HairlineDivider()

        SettingsActionRow(
            label = "api key",
            value = maskedApiKey,
            testTag = "settings_api_key_row",
            onClick = onOpenApiKey
        )
        HairlineDivider()

        SettingsActionRow(
            label = "voice",
            value = voiceValue,
            valueHighlight = previewPlaying,
            testTag = "settings_voice_row",
            onClick = {
                previewError = null
                if (previewPlaying) {
                    previewPlayer.stop()
                    previewPlaying = false
                } else {
                    previewPlayer.playPreview(
                        onState = { playing -> previewPlaying = playing },
                        onError = { err -> previewError = err }
                    )
                }
            }
        )
        HairlineDivider()

        SettingsActionRow(
            label = "language",
            value = selectedLanguage.lowercase(),
            testTag = "settings_language_row",
            onClick = onCycleLanguage
        )
        HairlineDivider()

        SettingsActionRow(
            label = "identity",
            value = identitySummary,
            testTag = "settings_identity_row",
            onClick = onOpenIdentity
        )
        HairlineDivider()

        SettingsSwitchRow(
            label = "hands-free live",
            checked = continuousHandsFree,
            testTag = "settings_continuous_row",
            onCheckedChange = onToggleContinuousHandsFree
        )
        HairlineDivider()

        SettingsSwitchRow(
            label = "wake word (moseur)",
            checked = wakeWordEnabled,
            testTag = "settings_wake_word_row",
            onCheckedChange = onToggleWakeWord
        )
        HairlineDivider()

        SettingsActionRow(
            label = "wake model",
            value = wakeModelStatus,
            testTag = "settings_wake_model_row",
            onClick = onWakeModelAction
        )
        HairlineDivider()

        SettingsActionRow(
            label = "theme",
            value = if (isDarkTheme) "neon dark" else "light",
            testTag = "settings_theme_row",
            onClick = { onToggleTheme(!isDarkTheme) }
        )
        HairlineDivider()

        SettingsActionRow(
            label = "phone control",
            value = if (accessibilityOn) "on" else "off",
            valueHighlight = accessibilityOn,
            testTag = "settings_phone_control_row",
            onClick = onOpenPhoneControlExplainer
        )
        HairlineDivider()

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "created by ${JarvisConstants.CREATOR_NAME.lowercase()}",
            style = JarvisTypography.captionMono,
            color = palette.secondary,
            modifier = Modifier.padding(bottom = 16.dp)
        )
    }
}

@Composable
private fun SettingsActionRow(
    label: String,
    value: String,
    testTag: String,
    valueHighlight: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .testTag(testTag)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = JarvisTypography.bodyLight,
            color = palette.primary
        )
        Text(
            text = value,
            style = JarvisTypography.statusMono,
            color = if (valueHighlight) palette.accentBright else palette.secondary
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .testTag(testTag)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = JarvisTypography.bodyLight,
            color = palette.primary
        )
        MonochromeSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
