package com.example.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.orb.JarvisOrb
import com.example.ui.orb.OrbState
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette

/**
 * Minimalist monochrome Home screen: centered 3D Fibonacci dot-sphere orb, single status line,
 * assistant label, top-right "settings", and hidden debug row toggled by long-pressing status.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    assistantName: String,
    orbState: OrbState,
    audioLevel: Float,
    hasApiKey: Boolean,
    continuousHandsFree: Boolean,
    phoneTaskRunning: Boolean,
    transientError: String?,
    onOrbTap: () -> Unit,
    onStopTask: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val settingsCd = stringResource(R.string.cd_settings)

    var debugVisible by remember { mutableStateOf(false) }
    var debugState by remember { mutableStateOf<OrbState?>(null) }
    var debugAudio by remember { mutableFloatStateOf(0.4f) }
    var pulseEnabled by remember { mutableStateOf(true) }

    val effectiveState = debugState ?: orbState
    val effectiveAudio = if (debugState != null) debugAudio else audioLevel

    val statusText = when {
        !transientError.isNullOrBlank() -> transientError
        debugState != null -> effectiveState.statusLabel()
        !hasApiKey -> "add your api key in settings"
        phoneTaskRunning -> "controlling phone · tap to stop"
        effectiveState == OrbState.LISTENING && continuousHandsFree -> "listening · live"
        else -> effectiveState.statusLabel()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        Text(
            text = assistantName.lowercase(),
            style = JarvisTypography.statusMono,
            color = palette.secondary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .heightIn(min = 48.dp)
                .padding(top = 14.dp)
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .heightIn(min = 48.dp)
                .semantics { contentDescription = settingsCd }
                .testTag("open_settings_button")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenSettings
                )
                .padding(horizontal = 8.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "settings",
                style = JarvisTypography.statusMono,
                color = palette.secondary
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.align(Alignment.Center)
        ) {
            JarvisOrb(
                state = effectiveState,
                audioLevel = effectiveAudio,
                pulseEnabled = pulseEnabled,
                onClick = if (!hasApiKey) onOpenSettings else onOrbTap
            )

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = statusText,
                style = JarvisTypography.statusMono,
                color = if (!transientError.isNullOrBlank() || !hasApiKey || phoneTaskRunning) {
                    palette.primary
                } else {
                    palette.secondary
                },
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("status_label")
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            when {
                                phoneTaskRunning -> onStopTask()
                                !hasApiKey -> onOpenSettings()
                            }
                        },
                        onLongClick = {
                            debugVisible = !debugVisible
                            if (!debugVisible) {
                                debugState = null
                            }
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            )
        }

        if (debugVisible) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OrbState.entries.forEach { stateOption ->
                        val selected = effectiveState == stateOption
                        Text(
                            text = stateOption.statusLabel(),
                            style = JarvisTypography.statusMono,
                            color = if (selected) palette.primary else palette.secondary,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    debugState = if (debugState == stateOption) null else stateOption
                                }
                                .padding(vertical = 14.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Slider(
                        value = debugAudio,
                        onValueChange = { debugAudio = it },
                        colors = SliderDefaults.colors(
                            thumbColor = palette.primary,
                            activeTrackColor = palette.primary,
                            inactiveTrackColor = palette.divider
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (pulseEnabled) "pulse:on" else "pulse:off",
                        style = JarvisTypography.statusMono,
                        color = palette.primary,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                pulseEnabled = !pulseEnabled
                            }
                            .padding(start = 12.dp, top = 14.dp, bottom = 14.dp)
                    )
                }
            }
        }
    }
}
