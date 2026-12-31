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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AuditLogEntity
import com.example.model.AutonomyMode
import com.example.model.ConnectorHealth
import com.example.model.ConnectorState
import com.example.model.MusiSettings
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SharinganCrimson
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SystemScreen(
    settings: MusiSettings,
    hasMicPermission: Boolean,
    hasNotifPermission: Boolean,
    connectors: List<ConnectorHealth>,
    auditLogs: List<AuditLogEntity>,
    onUpdateSettings: ((MusiSettings) -> MusiSettings) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onEmergencyStop: () -> Unit,
    onClearAuditLogs: () -> Unit,
    onOpenMasterSpec: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Guardian & System",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "INR ${settings.spendingLimitInr} spending cap • least-privilege Android control",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Converted Mobile Master Prompt Card
        item {
            GlassCard(borderColor = OpticalCyan.copy(alpha = 0.5f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Hey Moseur Mobile Master Prompt v2.0",
                        subtitle = "Complete converted 29-section Android spec (replaces PC ITACHI prompt)",
                        trailing = { Icon(Icons.Default.Description, contentDescription = null, tint = OpticalCyan) }
                    )
                    Button(
                        onClick = onOpenMasterSpec,
                        modifier = Modifier.fillMaxWidth().testTag("system_open_spec_button")
                    ) {
                        Text("View, Copy or Share Mobile Spec")
                    }
                }
            }
        }

        // Guardian Autonomy & Emergency Stop
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Guardian Autonomy Mode",
                        subtitle = settings.autonomyMode.description,
                        trailing = { Icon(Icons.Default.Security, contentDescription = null, tint = StatusEmerald) }
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AutonomyMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.autonomyMode == mode,
                                onClick = { onUpdateSettings { it.copy(autonomyMode = mode) } },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("autonomy_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Privacy Pause", style = MaterialTheme.typography.titleSmall)
                            Text("Blocks voice capture & command execution", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.privacyPaused,
                            onCheckedChange = { paused -> onUpdateSettings { it.copy(privacyPaused = paused) } }
                        )
                    }
                    Button(
                        onClick = onEmergencyStop,
                        colors = ButtonDefaults.buttonColors(containerColor = SharinganCrimson),
                        modifier = Modifier.fillMaxWidth().testTag("system_emergency_stop_button")
                    ) {
                        Icon(Icons.Default.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Emergency Stop (Cancel All)")
                    }
                }
            }
        }

        // Runtime Permissions
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Runtime Permissions", style = MaterialTheme.typography.titleMedium)
                    PermissionRow(
                        name = "Microphone (RECORD_AUDIO)",
                        granted = hasMicPermission,
                        note = "Required for Hey Moseur voice recognition",
                        onGrant = onRequestMicPermission
                    )
                    PermissionRow(
                        name = "Notifications (POST_NOTIFICATIONS)",
                        granted = hasNotifPermission,
                        note = "Optional for routine reminders",
                        onGrant = onRequestNotifPermission
                    )
                    Text(
                        text = "Play Policy Safe: Zero storage permissions (uses Photo Picker), ACTION_DIAL instead of CALL_PHONE, ACTION_SENDTO instead of SEND_SMS.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Nexus Connector Health Matrix
        item {
            SectionHeader(
                title = "Nexus Connector Health",
                subtitle = "Honest live runtime status — no simulated connections"
            )
        }
        items(connectors, key = { it.name }) { conn ->
            val color = when (conn.status) {
                ConnectorState.ACTIVE -> StatusEmerald
                ConnectorState.READY_VIA_INTENT -> OpticalCyan
                ConnectorState.NEEDS_PERMISSION -> StatusAmber
                ConnectorState.REQUIRES_FIREBASE -> SharinganCrimson
                ConnectorState.NOT_CONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            GlassCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(conn.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        StatusPill(text = conn.status.label, color = color)
                    }
                    Text("${conn.category} • ${conn.detail}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Action Audit Log
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(
                title = "Action Audit Log",
                subtitle = "Every trigger, permission check, state & evidence record",
                trailing = {
                    if (auditLogs.isNotEmpty()) {
                        IconButton(onClick = onClearAuditLogs, modifier = Modifier.testTag("clear_audit_button")) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear audit logs", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            )
        }
        if (auditLogs.isEmpty()) {
            item {
                EmptyModuleState(
                    icon = Icons.Default.Security,
                    title = "No actions logged yet",
                    tip = "Run a Hey Moseur command to verify state transitions and evidence here."
                )
            }
        } else {
            items(auditLogs, key = { it.id }) { log ->
                val ts = remember(log.timestamp) {
                    SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                }
                GlassCard {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${log.actionName} → ${log.target}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            StatusPill(
                                text = log.stateName,
                                color = when (log.stateName) {
                                    "SUCCEEDED" -> StatusEmerald
                                    "WAITING_FOR_APPROVAL" -> StatusAmber
                                    else -> SharinganCrimson
                                }
                            )
                        }
                        Text("Trigger: \"${log.triggerText}\"", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("$ts • ${log.permissionNote} • ${log.evidence}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PermissionRow(
    name: String,
    granted: Boolean,
    note: String,
    onGrant: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (granted) {
            StatusPill(text = "Granted", color = StatusEmerald)
        } else {
            OutlinedButton(onClick = onGrant) { Text("Grant") }
        }
    }
}
