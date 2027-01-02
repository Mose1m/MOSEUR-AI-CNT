package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.model.DeviceTelemetry
import com.example.model.MusiSettings
import com.example.model.OpticalCoreState
import com.example.model.OpticalStyle
import com.example.model.PendingApprovalAction
import com.example.ui.components.GlassCard
import com.example.ui.components.OpticalCoreCanvas
import com.example.ui.components.StatusPill
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SharinganCrimson
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.SurfaceLevel1
import com.example.ui.theme.SurfaceLevel3
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class QuickControlItem(
    val label: String,
    val command: String,
    val icon: ImageVector,
    val highlight: Boolean = false
)

@Composable
fun CoreScreen(
    settings: MusiSettings,
    telemetry: DeviceTelemetry,
    coreState: OpticalCoreState,
    isListening: Boolean,
    partialTranscript: String,
    rmsLevel: Float,
    messages: List<ChatMessageEntity>,
    pendingApproval: PendingApprovalAction?,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onToggleWakeLoop: (Boolean) -> Unit,
    onToggleOpticalStyle: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onPickImage: (Uri) -> Unit,
    onApprovePending: () -> Unit,
    onCancelPending: () -> Unit,
    onEmergencyStop: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onClearMessages: () -> Unit,
    onOpenMasterSpec: () -> Unit,
    isLiveGeminiEnabled: Boolean = true,
    isSessionActive: Boolean = false,
    isAccessibilityEnabled: Boolean = false,
    onOpenAccessibilitySettings: () -> Unit = {},
    onSelectVoiceLocale: (com.example.model.VoiceLocaleOption) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onPickImage(uri) }

    val quickControls = remember(telemetry.torchOn) {
        listOf(
            QuickControlItem(
                label = if (telemetry.torchOn) "Torch Off" else "Torch On",
                command = if (telemetry.torchOn) "torch off" else "torch on",
                icon = if (telemetry.torchOn) Icons.Default.FlashlightOff else Icons.Default.FlashlightOn,
                highlight = telemetry.torchOn
            ),
            QuickControlItem("WA Business", "open whatsapp business", Icons.Default.PlayArrow),
            QuickControlItem("Read Screen", "read screen", Icons.Default.ImageSearch),
            QuickControlItem("Send Msg", "send", Icons.AutoMirrored.Filled.Send),
            QuickControlItem("Alarm 7 AM", "set alarm 7 am", Icons.Default.Alarm),
            QuickControlItem("YouTube", "open youtube", Icons.Default.PlayArrow),
            QuickControlItem("Wi-Fi", "open wifi settings", Icons.Default.Wifi),
            QuickControlItem("Bluetooth", "open bluetooth settings", Icons.Default.Bluetooth),
            QuickControlItem("Camera", "open camera", Icons.Default.CameraAlt),
            QuickControlItem("Battery", "battery status", Icons.Default.BatteryChargingFull),
            QuickControlItem("Maps", "open maps", Icons.Default.Map),
            QuickControlItem("Home", "go home", Icons.Default.Settings),
            QuickControlItem("Back", "go back", Icons.Default.Settings),
            QuickControlItem("Shot", "take screenshot", Icons.Default.CameraAlt)
        )
    }

    val coreAccent = if (settings.opticalStyle == OpticalStyle.SHARINGAN) SharinganCrimson else OpticalCyan

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(coreAccent.copy(alpha = 0.12f), ObsidianBg, ObsidianBg)
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header with live status & Emergency Stop
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "HEY ${settings.assistantName.uppercase()}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${telemetry.currentTimeLabel} • ${telemetry.batteryPercent.takeIf { it >= 0 }?.let { "$it%" } ?: "--"} • ${telemetry.networkLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(
                                text = coreState.label,
                                color = when (coreState) {
                                    OpticalCoreState.VERIFIED -> StatusEmerald
                                    OpticalCoreState.PAUSED -> StatusAmber
                                    else -> coreAccent
                                }
                            )
                            IconButton(
                                onClick = onEmergencyStop,
                                modifier = Modifier.testTag("emergency_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.StopCircle,
                                    contentDescription = stringResource(R.string.cd_emergency_stop),
                                    tint = SharinganCrimson,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                // Optical Core Hero Stage
                item {
                    GlassCard(
                        borderColor = coreAccent.copy(alpha = 0.35f),
                        containerColor = SurfaceLevel1.copy(alpha = 0.88f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            OpticalCoreCanvas(
                                style = settings.opticalStyle,
                                state = coreState,
                                rmsLevel = rmsLevel,
                                reducedMotion = settings.reducedMotion,
                                contentDescriptionText = stringResource(R.string.cd_optical_core),
                                onClick = {
                                    if (!hasMicPermission) {
                                        onRequestMicPermission()
                                    } else if (isSessionActive) {
                                        onStopVoice()
                                    } else {
                                        onStartVoice()
                                    }
                                },
                                modifier = Modifier.testTag("optical_core_button"),
                                size = 184.dp
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = when {
                                    partialTranscript.isNotBlank() -> partialTranscript
                                    isSessionActive && isListening -> "LIVE • Always-ON across WhatsApp, YouTube & Home"
                                    isSessionActive -> "LIVE • Hands-Free active (say commands directly)"
                                    else -> "Tap START once — stays ON across apps until STOP"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSessionActive) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (!hasMicPermission) onRequestMicPermission()
                                        else onStartVoice()
                                    },
                                    enabled = !isSessionActive,
                                    colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianBg),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("session_start_button")
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("START", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = onStopVoice,
                                    enabled = isSessionActive,
                                    colors = ButtonDefaults.buttonColors(containerColor = SharinganCrimson, contentColor = Color.White),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("session_stop_button")
                                ) {
                                    Icon(Icons.Default.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("STOP", fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                FilterChip(
                                    selected = isAccessibilityEnabled,
                                    onClick = onOpenAccessibilitySettings,
                                    label = { Text(if (isAccessibilityEnabled) "Control ON" else "Enable Control") },
                                    modifier = Modifier.testTag("core_accessibility_chip")
                                )
                                FilterChip(
                                    selected = settings.opticalStyle == OpticalStyle.SHARINGAN,
                                    onClick = onToggleOpticalStyle,
                                    label = {
                                        Text(
                                            if (settings.opticalStyle == OpticalStyle.SHARINGAN) "Sharingan" else "Moseur Core"
                                        )
                                    },
                                    modifier = Modifier.testTag("optical_style_chip")
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = onOpenMasterSpec,
                                    label = { Text("Mobile Spec") },
                                    modifier = Modifier.testTag("open_spec_chip")
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                com.example.model.VoiceLocaleOption.entries.forEach { loc ->
                                    FilterChip(
                                        selected = settings.voiceLocale == loc,
                                        onClick = { onSelectVoiceLocale(loc) },
                                        label = { Text(loc.label) },
                                        modifier = Modifier.testTag("locale_chip_${loc.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Pending Guardian Approval Banner
                if (pendingApproval != null) {
                    item {
                        GlassCard(
                            borderColor = StatusAmber.copy(alpha = 0.65f),
                            containerColor = StatusAmber.copy(alpha = 0.1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatusPill(text = "WAITING_FOR_APPROVAL", color = StatusAmber)
                                Text(
                                    text = pendingApproval.summary,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Target: ${pendingApproval.targetDescription}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onApprovePending,
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
                                        modifier = Modifier.weight(1f).testTag("approve_action_button")
                                    ) {
                                        Text("Approve")
                                    }
                                    OutlinedButton(
                                        onClick = onCancelPending,
                                        modifier = Modifier.weight(1f).testTag("cancel_action_button")
                                    ) {
                                        Text("Cancel")
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Android Controls Strip
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Device Control Deck",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickControls.forEach { item ->
                                Surface(
                                    onClick = { onSubmitCommand(item.command) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (item.highlight) OpticalCyan.copy(alpha = 0.18f) else SurfaceLevel3,
                                    border = BorderStroke(
                                        1.dp,
                                        if (item.highlight) OpticalCyan else HairlineBorder
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_${item.label.lowercase().replace(" ", "_")}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = if (item.highlight) OpticalCyan else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Stream Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Command & Action Stream",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (messages.isNotEmpty()) {
                            IconButton(
                                onClick = onClearMessages,
                                modifier = Modifier.testTag("clear_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = "Clear conversation stream",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                if (messages.isEmpty()) {
                    item {
                        GlassCard {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Try saying or typing:",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = OpticalCyan
                                )
                                Text(
                                    text = "• \"Hey Moseur torch on karo\"\n• \"Set alarm 6:30 am\"\n• \"Open YouTube\" or \"Search YouTube AI news\"\n• \"ব্যাটারি কত আছে\" / \"মনে রেখো Friday upload\"\n• \"Morning briefing\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                StatusPill(
                                    text = if (isLiveGeminiEnabled) {
                                        "Gemini AI Live • Hands-free \"${settings.assistantName}\" ready"
                                    } else {
                                        "Gemini AI offline • Placeholder mode"
                                    },
                                    color = if (isLiveGeminiEnabled) StatusEmerald else StatusAmber
                                )
                            }
                        }
                    }
                } else {
                    items(messages.reversed(), key = { it.id }) { msg ->
                        MessageCard(msg = msg, onSpeak = { onSpeakMessage(msg.text) })
                    }
                }
            }

            // Bottom Command Input Bar (safe above navigation bar)
            Surface(
                color = SurfaceLevel1,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("pick_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ImageSearch,
                            contentDescription = stringResource(R.string.cd_pick_image),
                            tint = OpticalCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Ask Hey Moseur or run a command…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = coreAccent,
                            unfocusedBorderColor = HairlineBorder,
                            focusedContainerColor = ObsidianBg,
                            unfocusedContainerColor = ObsidianBg
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (inputText.isNotBlank()) {
                                onSubmitCommand(inputText)
                                inputText = ""
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("command_input")
                    )
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSubmitCommand(inputText)
                                inputText = ""
                            } else if (!hasMicPermission) {
                                onRequestMicPermission()
                            } else {
                                onStartVoice()
                            }
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(coreAccent)
                            .testTag("send_or_mic_button")
                    ) {
                        Icon(
                            imageVector = if (inputText.isNotBlank()) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                            contentDescription = stringResource(R.string.cd_send_command),
                            tint = ObsidianBg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageCard(
    msg: ChatMessageEntity,
    onSpeak: () -> Unit
) {
    val isUser = msg.sender == "USER"
    val timeStr = remember(msg.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
    }
    val isError = !isUser && msg.taskState == "FAILED"
    GlassCard(
        containerColor = if (isUser) SurfaceLevel3.copy(alpha = 0.7f) else SurfaceLevel1,
        borderColor = when {
            isError -> SharinganCrimson.copy(alpha = 0.6f)
            msg.isPlaceholderAi -> StatusAmber.copy(alpha = 0.5f)
            !isUser && msg.taskState == "SUCCEEDED" -> StatusEmerald.copy(alpha = 0.35f)
            else -> HairlineBorder
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "YOU" else "MOSEUR",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isUser) OpticalCyan else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isUser) {
                        StatusPill(
                            text = msg.pathLabel,
                            color = when {
                                isError -> SharinganCrimson
                                msg.isPlaceholderAi -> StatusAmber
                                else -> StatusEmerald
                            },
                            icon = when {
                                isError || msg.isPlaceholderAi -> Icons.Default.Settings
                                else -> Icons.Default.CheckCircle
                            }
                        )
                    }
                }
                if (!isUser) {
                    IconButton(onClick = onSpeak) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = stringResource(R.string.cd_speak_response),
                            tint = OpticalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (!msg.imageUri.isNullOrBlank()) {
                AsyncImage(
                    model = Uri.parse(msg.imageUri),
                    contentDescription = "Selected image preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
            Text(
                text = msg.text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            AnimatedVisibility(visible = msg.isPlaceholderAi) {
                Text(
                    text = stringResource(R.string.ai_firebase_notice),
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusAmber
                )
            }
        }
    }
}
