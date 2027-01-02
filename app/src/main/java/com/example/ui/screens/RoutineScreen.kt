package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.PronunciationEntity
import com.example.model.DeviceTelemetry
import com.example.model.DisciplineMode
import com.example.model.MusiSettings
import com.example.model.VoiceLocaleOption
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@Composable
fun RoutineScreen(
    settings: MusiSettings,
    telemetry: DeviceTelemetry,
    focusSecondsLeft: Int,
    focusRunning: Boolean,
    pronunciations: List<PronunciationEntity>,
    availableTtsVoices: List<String>,
    onUpdateSettings: ((MusiSettings) -> MusiSettings) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onStartFocus: (Int) -> Unit,
    onPauseFocus: () -> Unit,
    onResetFocus: (Int) -> Unit,
    onAddPronunciation: (String, String) -> Unit,
    onDeletePronunciation: (PronunciationEntity) -> Unit,
    onTestCharacterVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    var termInput by remember { mutableStateOf("") }
    var spokenInput by remember { mutableStateOf("") }
    val mins = focusSecondsLeft / 60
    val secs = focusSecondsLeft % 60
    val timerText = String.format("%02d:%02d", mins, secs)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Routine & Voice Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Fully editable identity, character voice API, wake words & schedule",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Editable Assistant Identity & Custom Wake Words
        item {
            GlassCard(borderColor = OpticalCyan.copy(alpha = 0.4f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Custom Identity & Wake Words", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = settings.assistantName,
                        onValueChange = { v -> onUpdateSettings { it.copy(assistantName = v) } },
                        label = { Text("Assistant Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("assistant_name_input")
                    )
                    OutlinedTextField(
                        value = settings.creatorName,
                        onValueChange = { v -> onUpdateSettings { it.copy(creatorName = v) } },
                        label = { Text("Creator / Owner Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("creator_name_input")
                    )
                    OutlinedTextField(
                        value = settings.customWakeWords,
                        onValueChange = { v -> onUpdateSettings { it.copy(customWakeWords = v) } },
                        label = { Text("Wake Words (comma separated)") },
                        modifier = Modifier.fillMaxWidth().testTag("wake_words_input")
                    )
                    OutlinedTextField(
                        value = settings.customPersona,
                        onValueChange = { v -> onUpdateSettings { it.copy(customPersona = v) } },
                        label = { Text("Custom Personality / Style") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // AI Brain Provider (ITACHI-style flexible BYO key + Firebase Gemini)
        item {
            GlassCard(borderColor = StatusEmerald.copy(alpha = 0.45f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "AI Brain (Gemini / Custom Key)",
                        subtitle = "Use Firebase Gemini OR plug in your own OpenRouter / Groq / OpenAI-compatible key (like ITACHI)"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("FIREBASE_GEMINI" to "Firebase Gemini", "OPENAI_COMPAT" to "OpenRouter / Groq API").forEach { (id, label) ->
                            FilterChip(
                                selected = settings.aiProvider == id,
                                onClick = { onUpdateSettings { it.copy(aiProvider = id) } },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (settings.aiProvider == "OPENAI_COMPAT") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(
                                            customAiEndpoint = "https://api.groq.com/openai/v1",
                                            customAiModel = "llama-3.3-70b-versatile"
                                        )
                                    }
                                }
                            ) { Text("Preset: Groq (Free & Fast)") }
                            OutlinedButton(
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(
                                            customAiEndpoint = "https://openrouter.ai/api/v1",
                                            customAiModel = "meta-llama/llama-3.3-70b-instruct:free"
                                        )
                                    }
                                }
                            ) { Text("Preset: OpenRouter Free") }
                        }
                        OutlinedTextField(
                            value = settings.customAiEndpoint,
                            onValueChange = { v -> onUpdateSettings { it.copy(customAiEndpoint = v) } },
                            label = { Text("Base URL (Groq or OpenRouter)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.customAiModel,
                            onValueChange = { v -> onUpdateSettings { it.copy(customAiModel = v) } },
                            label = { Text("Model ID (e.g. llama-3.3-70b-versatile)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.customAiApiKey,
                            onValueChange = { v -> onUpdateSettings { it.copy(customAiApiKey = v) } },
                            label = { Text("Your API Key (stored locally on phone only)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Custom Character Voice API + Installed Phone Voices
        item {
            GlassCard(borderColor = StatusAmber.copy(alpha = 0.45f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Character Voice API / Engine",
                        subtitle = "Use phone TTS voices OR connect your own ElevenLabs / OpenAI-compatible Voice ID",
                        trailing = { Icon(Icons.Default.GraphicEq, contentDescription = null, tint = OpticalCyan) }
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("PHONE_TTS" to "Phone Voice", "ELEVENLABS" to "ElevenLabs API", "OPENAI_COMPAT" to "OpenAI-Compat API").forEach { (id, label) ->
                            FilterChip(
                                selected = settings.voiceProvider == id,
                                onClick = { onUpdateSettings { it.copy(voiceProvider = id) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    if (settings.voiceProvider == "PHONE_TTS") {
                        Text("Locale", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceLocaleOption.entries.forEach { loc ->
                                FilterChip(
                                    selected = settings.voiceLocale == loc,
                                    onClick = { onUpdateSettings { it.copy(voiceLocale = loc) } },
                                    label = { Text(loc.label) }
                                )
                            }
                        }
                        if (availableTtsVoices.isNotEmpty()) {
                            Text("Installed Character Voices", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = settings.selectedTtsVoiceName.isBlank(),
                                    onClick = { onUpdateSettings { it.copy(selectedTtsVoiceName = "") } },
                                    label = { Text("Auto") }
                                )
                                availableTtsVoices.forEach { voiceName ->
                                    FilterChip(
                                        selected = settings.selectedTtsVoiceName == voiceName,
                                        onClick = { onUpdateSettings { it.copy(selectedTtsVoiceName = voiceName) } },
                                        label = { Text(voiceName.take(18)) }
                                    )
                                }
                            }
                        }
                        Text("Speech Rate: ${String.format("%.2f", settings.ttsSpeechRate)}x", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = settings.ttsSpeechRate,
                            onValueChange = { v -> onUpdateSettings { it.copy(ttsSpeechRate = v) } },
                            valueRange = 0.7f..1.4f
                        )
                        Text("Pitch: ${String.format("%.2f", settings.ttsPitch)}x", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = settings.ttsPitch,
                            onValueChange = { v -> onUpdateSettings { it.copy(ttsPitch = v) } },
                            valueRange = 0.7f..1.3f
                        )
                    } else {
                        OutlinedTextField(
                            value = settings.customVoiceApiKey,
                            onValueChange = { v -> onUpdateSettings { it.copy(customVoiceApiKey = v) } },
                            label = { Text("Your Voice API Key (stored locally)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.customVoiceId,
                            onValueChange = { v -> onUpdateSettings { it.copy(customVoiceId = v) } },
                            label = { Text(if (settings.voiceProvider == "ELEVENLABS") "Character Voice ID" else "Voice Name (e.g. onyx, nova)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.customVoiceEndpoint,
                            onValueChange = { v -> onUpdateSettings { it.copy(customVoiceEndpoint = v) } },
                            label = { Text("Custom Endpoint URL (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onTestCharacterVoice, modifier = Modifier.testTag("test_voice_button")) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Test Voice")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Audio Tactility Cues", style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = settings.audioTactility, onCheckedChange = { v -> onUpdateSettings { it.copy(audioTactility = v) } })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reduced Motion", style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = settings.reducedMotion, onCheckedChange = { v -> onUpdateSettings { it.copy(reducedMotion = v) } })
                    }
                }
            }
        }

        // Editable Daily Schedule Card
        item {
            GlassCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeader(
                        title = "Editable Daily Routine",
                        subtitle = "Change any time window directly below",
                        trailing = { Icon(Icons.Default.Schedule, contentDescription = null, tint = OpticalCyan) }
                    )
                    OutlinedTextField(
                        value = settings.personalTimeRange,
                        onValueChange = { v -> onUpdateSettings { it.copy(personalTimeRange = v) } },
                        label = { Text("Personal Time Window") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = settings.workPrepTime,
                            onValueChange = { v -> onUpdateSettings { it.copy(workPrepTime = v) } },
                            label = { Text("Prep Time") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = settings.workStartTime,
                            onValueChange = { v -> onUpdateSettings { it.copy(workStartTime = v) } },
                            label = { Text("Work Start") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = settings.focusReviewTime,
                            onValueChange = { v -> onUpdateSettings { it.copy(focusReviewTime = v) } },
                            label = { Text("Review") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Focus Timer Card
        item {
            GlassCard(borderColor = OpticalCyan.copy(alpha = 0.4f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Focus Session Timer", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = if (focusRunning) StatusEmerald else OpticalCyan
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (focusRunning) onPauseFocus() else onStartFocus(25) },
                            modifier = Modifier.testTag("focus_start_pause_button")
                        ) {
                            Icon(if (focusRunning) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (focusRunning) "Pause" else "Start 25m")
                        }
                        OutlinedButton(onClick = { onResetFocus(25) }, modifier = Modifier.testTag("focus_reset_button")) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Reset")
                        }
                    }
                }
            }
        }

        // Discipline & Quiet Modes
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Discipline Mode", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DisciplineMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.disciplineMode == mode,
                                onClick = { onUpdateSettings { it.copy(disciplineMode = mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    Text(
                        text = settings.disciplineMode.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(selected = settings.quietMode, onClick = { onUpdateSettings { it.copy(quietMode = !it.quietMode) } }, label = { Text("Quiet") })
                        FilterChip(selected = settings.recordingMode, onClick = { onUpdateSettings { it.copy(recordingMode = !it.recordingMode) } }, label = { Text("Recording") })
                        FilterChip(selected = settings.dndMode, onClick = { onUpdateSettings { it.copy(dndMode = !it.dndMode) } }, label = { Text("DND") })
                    }
                }
            }
        }

        // Real Android Hardware Telemetry
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Android Hardware Telemetry",
                        subtitle = "${telemetry.deviceModel} • ${telemetry.androidVersion} (API ${telemetry.apiLevel})",
                        trailing = {
                            IconButton(onClick = onRefreshTelemetry, modifier = Modifier.testTag("refresh_telemetry_button")) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh telemetry", tint = OpticalCyan)
                            }
                        }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TelemetryTile("Battery", if (telemetry.batteryPercent >= 0) "${telemetry.batteryPercent}%" else "--", if (telemetry.isCharging) "Charging" else "Unplugged", Icons.Default.BatteryStd, Modifier.weight(1f))
                        TelemetryTile("Storage", "${String.format("%.1f", telemetry.freeStorageGb)} GB", "of ${String.format("%.0f", telemetry.totalStorageGb)} GB", Icons.Default.Storage, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TelemetryTile("RAM Free", "${telemetry.availableRamMb} MB", "of ${telemetry.totalRamMb} MB", Icons.Default.Memory, Modifier.weight(1f))
                        TelemetryTile("Network", telemetry.networkLabel, "${telemetry.refreshRateHz} Hz display", Icons.Default.Wifi, Modifier.weight(1f))
                    }
                }
            }
        }

        // Pronunciation Dictionary
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pronunciation Dictionary", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = termInput, onValueChange = { termInput = it }, label = { Text("Term") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = spokenInput, onValueChange = { spokenInput = it }, label = { Text("Say as") }, singleLine = true, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            if (termInput.isNotBlank() && spokenInput.isNotBlank()) {
                                onAddPronunciation(termInput, spokenInput)
                                termInput = ""
                                spokenInput = ""
                            }
                        }) {
                            Icon(Icons.Default.Add, contentDescription = "Add pronunciation rule", tint = OpticalCyan)
                        }
                    }
                }
            }
        }

        items(pronunciations, key = { it.id }) { entry ->
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(text = entry.term, color = OpticalCyan)
                        Text("-> ${entry.spokenForm}", style = MaterialTheme.typography.bodyMedium)
                    }
                    IconButton(onClick = { onDeletePronunciation(entry) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete pronunciation", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = OpticalCyan, modifier = Modifier.size(16.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
