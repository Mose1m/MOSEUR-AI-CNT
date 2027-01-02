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
import com.example.service.JarvisAccessibilityService
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette

/**
 * Full-screen left-aligned monochrome settings separated by 1 px hairlines.
 */
@Composable
fun SettingsScreen(
    maskedApiKey: String,
    selectedVoice: String,
    selectedLanguage: String,
    assistantName: String,
    continuousHandsFree: Boolean,
    wakeWordEnabled: Boolean,
    wakePreset: String,
    wakeModelInstalled: Boolean,
    wakeModelDownloading: Boolean,
    wakeModelProgress: Float,
    isDarkTheme: Boolean,
    onBack: () -> Unit,
    onOpenApiKey: () -> Unit,
    onOpenVoicePicker: () -> Unit,
    onCycleLanguage: () -> Unit,
    onOpenIdentity: () -> Unit,
    onToggleContinuousHandsFree: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onCycleWakePreset: () -> Unit,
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

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = JarvisAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val wakeModelStatus = when {
        wakeModelDownloading -> "${(wakeModelProgress * 100).toInt()}%"
        wakeModelInstalled -> "installed · remove"
        else -> "download (~40mb)"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "settings", backLabel = "done", onBack = onBack)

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
            value = selectedVoice.lowercase(),
            testTag = "settings_voice_row",
            onClick = onOpenVoicePicker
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
            value = assistantName.lowercase(),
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
            label = "wake word",
            checked = wakeWordEnabled,
            testTag = "settings_wake_word_row",
            onCheckedChange = onToggleWakeWord
        )
        HairlineDivider()

        SettingsActionRow(
            label = "wake phrase",
            value = wakePreset.lowercase(),
            testTag = "settings_wake_preset_row",
            onClick = onCycleWakePreset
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
            value = if (isDarkTheme) "black" else "white",
            testTag = "settings_theme_row",
            onClick = { onToggleTheme(!isDarkTheme) }
        )
        HairlineDivider()

        SettingsActionRow(
            label = "phone control",
            value = if (accessibilityOn) "on" else "off",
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
            color = palette.secondary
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
