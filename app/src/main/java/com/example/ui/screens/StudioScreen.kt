package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.MemoryEntity
import com.example.data.local.ResearchIdeaEntity
import com.example.data.local.SponsorEntity
import com.example.data.local.TaskEntity
import com.example.data.local.VideoProjectEntity
import com.example.model.MemoryConfirmation
import com.example.model.PaymentStatus
import com.example.model.RiskAlert
import com.example.model.VideoStage
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SharinganCrimson
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@Composable
fun StudioScreen(
    tasks: List<TaskEntity>,
    videos: List<VideoProjectEntity>,
    sponsors: List<SponsorEntity>,
    memories: List<MemoryEntity>,
    ideas: List<ResearchIdeaEntity>,
    riskAlerts: List<RiskAlert>,
    onAddTask: (String, String, String, String) -> Unit,
    onToggleTask: (TaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit,
    onAddVideo: (String, String, String, Int, String, String) -> Unit,
    onAdvanceVideo: (VideoProjectEntity) -> Unit,
    onDeleteVideo: (VideoProjectEntity) -> Unit,
    onAddSponsor: (String, String, String, Int, String, String, String) -> Unit,
    onUpdateSponsorStatus: (SponsorEntity, String) -> Unit,
    onDraftSponsorEmail: (SponsorEntity) -> Unit,
    onDeleteSponsor: (SponsorEntity) -> Unit,
    onAddMemory: (String, String, String, String) -> Unit,
    onCorrectMemory: (MemoryEntity, String, String) -> Unit,
    onDeleteMemory: (MemoryEntity) -> Unit,
    onExportMemories: () -> Unit,
    onAddIdea: (String, String, String, String, String) -> Unit,
    onDeleteIdea: (ResearchIdeaEntity) -> Unit,
    onSearchYouTube: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf("Tasks", "Pipeline", "Sponsors", "Memory", "Predict")
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<MemoryEntity?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Creator Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Local Room persistence • offline-first workspace",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedTabIndex == 3) {
                    IconButton(onClick = onExportMemories, modifier = Modifier.testTag("export_memories_button")) {
                        Icon(Icons.Default.Share, contentDescription = "Export memories JSON", tint = OpticalCyan)
                    }
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = selectedTabIndex, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTabIndex == idx,
                    onClick = { selectedTabIndex = idx },
                    text = { Text(title) },
                    modifier = Modifier.testTag("studio_tab_${title.lowercase()}")
                )
            }
        }

        androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTabIndex) {
                    0 -> {
                        if (tasks.isEmpty()) {
                            item {
                                EmptyModuleState(
                                    icon = Icons.Default.CheckCircle,
                                    title = "No tasks yet",
                                    tip = "Tap + or say \"Hey Moseur add task edit thumbnail\"."
                                )
                            }
                        } else {
                            items(tasks, key = { it.id }) { task ->
                                GlassCard {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(onClick = { onToggleTask(task) }) {
                                            Icon(
                                                imageVector = if (task.isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                contentDescription = if (task.isDone) "Mark task undone" else "Mark task done",
                                                tint = if (task.isDone) StatusEmerald else OpticalCyan
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (task.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                StatusPill(
                                                    text = task.priority,
                                                    color = if (task.priority == "HIGH") SharinganCrimson else OpticalCyan
                                                )
                                                Text(
                                                    text = task.dueLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteTask(task) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (videos.isEmpty()) {
                            item {
                                EmptyModuleState(
                                    icon = Icons.Default.Movie,
                                    title = "Production pipeline empty",
                                    tip = "Track videos from IDEA -> SCRIPT -> EDITING -> THUMBNAIL -> PUBLISHED."
                                )
                            }
                        } else {
                            items(videos, key = { it.id }) { video ->
                                val stage = runCatching { VideoStage.valueOf(video.stageName) }.getOrDefault(VideoStage.IDEA)
                                GlassCard {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = video.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(onClick = { onDeleteVideo(video) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete video", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            StatusPill(text = stage.label, color = if (stage == VideoStage.PUBLISHED) StatusEmerald else OpticalCyan)
                                            if (video.targetDate.isNotBlank()) {
                                                Text("Target: ${video.targetDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text("${video.estimatedHours}h est.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (video.sponsorName.isNotBlank()) {
                                            Text("Sponsor: ${video.sponsorName}", style = MaterialTheme.typography.bodyMedium, color = StatusAmber)
                                        }
                                        if (stage != VideoStage.ANALYSIS) {
                                            OutlinedButton(onClick = { onAdvanceVideo(video) }) {
                                                Text("Advance to ${stage.next().label}")
                                                Spacer(Modifier.size(6.dp))
                                                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        if (sponsors.isEmpty()) {
                            item {
                                EmptyModuleState(
                                    icon = Icons.Default.WorkOutline,
                                    title = "No sponsor deals logged",
                                    tip = "Track deliverables, deadlines, INR fees, payment status, and email drafts."
                                )
                            }
                        } else {
                            items(sponsors, key = { it.id }) { sponsor ->
                                val status = runCatching { PaymentStatus.valueOf(sponsor.paymentStatus) }.getOrDefault(PaymentStatus.UNPAID)
                                GlassCard {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(sponsor.brandName, style = MaterialTheme.typography.titleMedium)
                                                Text(sponsor.deliverable, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            IconButton(onClick = { onDeleteSponsor(sponsor) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete sponsor", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            StatusPill(
                                                text = status.label,
                                                color = when (status) {
                                                    PaymentStatus.CONFIRMED -> StatusEmerald
                                                    PaymentStatus.INVOICED -> StatusAmber
                                                    PaymentStatus.UNPAID -> SharinganCrimson
                                                }
                                            )
                                            Text("INR ${sponsor.feeInr}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground)
                                            if (sponsor.deadlineLabel.isNotBlank()) {
                                                Text("Due: ${sponsor.deadlineLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            PaymentStatus.entries.forEach { st ->
                                                FilterChip(
                                                    selected = status == st,
                                                    onClick = { onUpdateSponsorStatus(sponsor, st.name) },
                                                    label = { Text(st.label) }
                                                )
                                            }
                                        }
                                        OutlinedButton(onClick = { onDraftSponsorEmail(sponsor) }) {
                                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text("Open Email Draft")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        if (memories.isEmpty()) {
                            item {
                                EmptyModuleState(
                                    icon = Icons.Default.Memory,
                                    title = "Memory vault is empty",
                                    tip = "Say \"Hey Moseur remember ...\" or tap + to save confirmed decisions with correction history."
                                )
                            }
                        } else {
                            items(memories, key = { it.id }) { mem ->
                                val statusColor = when (mem.confirmationStatus) {
                                    MemoryConfirmation.CONFIRMED.name -> StatusEmerald
                                    MemoryConfirmation.ESTIMATE.name -> StatusAmber
                                    else -> OpticalCyan
                                }
                                GlassCard {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(mem.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                            Row {
                                                IconButton(onClick = { editingMemory = mem }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Correct memory", tint = OpticalCyan)
                                                }
                                                IconButton(onClick = { onDeleteMemory(mem) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete memory", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StatusPill(text = mem.confirmationStatus, color = statusColor)
                                            StatusPill(text = mem.category, color = OpticalCyan)
                                        }
                                        Text(mem.content, style = MaterialTheme.typography.bodyMedium)
                                        if (mem.correctionHistory.isNotBlank()) {
                                            Text(
                                                text = "History:\n${mem.correctionHistory}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    4 -> {
                        item {
                            Text(
                                text = "Deterministic Risk Radar",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (riskAlerts.isEmpty()) {
                            item {
                                GlassCard(borderColor = StatusEmerald.copy(alpha = 0.45f)) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusEmerald)
                                        Text("No active bottlenecks detected across device telemetry or studio items.")
                                    }
                                }
                            }
                        } else {
                            items(riskAlerts, key = { it.id }) { alert ->
                                GlassCard(borderColor = (if (alert.severityHigh) SharinganCrimson else StatusAmber).copy(alpha = 0.5f)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Warning, contentDescription = null, tint = if (alert.severityHigh) SharinganCrimson else StatusAmber, modifier = Modifier.size(18.dp))
                                            Text(alert.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        }
                                        Text("Evidence: ${alert.evidence}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("Next action: ${alert.proposedAction}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                        item {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Research Concept Bank",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (ideas.isEmpty()) {
                            item {
                                EmptyModuleState(
                                    icon = Icons.Default.Lightbulb,
                                    title = "No video concepts logged",
                                    tip = "Tap + to save video ideas and launch YouTube research in one tap."
                                )
                            }
                        } else {
                            items(ideas, key = { it.id }) { idea ->
                                GlassCard {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(idea.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                            IconButton(onClick = { onDeleteIdea(idea) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete idea", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Text(idea.angle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StatusPill(text = "Fit: ${idea.audienceFit}", color = StatusEmerald)
                                            StatusPill(text = "Effort: ${idea.effortLabel}", color = OpticalCyan)
                                        }
                                        OutlinedButton(onClick = { onSearchYouTube(idea.title) }) {
                                            Text("Research on YouTube")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("studio_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add new item")
            }
        }
    }

    if (showAddDialog) {
        StudioAddDialog(
            tabIndex = selectedTabIndex,
            onDismiss = { showAddDialog = false },
            onAddTask = onAddTask,
            onAddVideo = onAddVideo,
            onAddSponsor = onAddSponsor,
            onAddMemory = onAddMemory,
            onAddIdea = onAddIdea
        )
    }

    editingMemory?.let { mem ->
        var newContent by remember(mem.id) { mutableStateOf(mem.content) }
        var status by remember(mem.id) { mutableStateOf(mem.confirmationStatus) }
        AlertDialog(
            onDismissRequest = { editingMemory = null },
            title = { Text("Correct Memory Record") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(mem.title, style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(value = newContent, onValueChange = { newContent = it }, label = { Text("Updated value") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemoryConfirmation.entries.forEach { c ->
                            FilterChip(selected = status == c.name, onClick = { status = c.name }, label = { Text(c.label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCorrectMemory(mem, newContent, status)
                    editingMemory = null
                }) { Text("Save Correction") }
            },
            dismissButton = { TextButton(onClick = { editingMemory = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StudioAddDialog(
    tabIndex: Int,
    onDismiss: () -> Unit,
    onAddTask: (String, String, String, String) -> Unit,
    onAddVideo: (String, String, String, Int, String, String) -> Unit,
    onAddSponsor: (String, String, String, Int, String, String, String) -> Unit,
    onAddMemory: (String, String, String, String) -> Unit,
    onAddIdea: (String, String, String, String, String) -> Unit
) {
    var f1 by remember { mutableStateOf("") }
    var f2 by remember { mutableStateOf("") }
    var f3 by remember { mutableStateOf("") }
    var f4 by remember { mutableStateOf("") }
    var highPriority by remember { mutableStateOf(false) }

    val title = when (tabIndex) {
        0 -> "Add Task"
        1 -> "Add Video Project"
        2 -> "Add Sponsor Deal"
        3 -> "Save Memory / Decision"
        else -> "Add Research Idea"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (tabIndex) {
                    0 -> {
                        OutlinedTextField(value = f1, onValueChange = { f1 = it }, label = { Text("Task title") })
                        OutlinedTextField(value = f2, onValueChange = { f2 = it }, label = { Text("Due label (e.g. Today 16:00)") })
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = highPriority, onCheckedChange = { highPriority = it })
                            Text("High priority")
                        }
                    }
                    1 -> {
                        OutlinedTextField(value = f1, onValueChange = { f1 = it }, label = { Text("Video title") })
                        OutlinedTextField(value = f2, onValueChange = { f2 = it }, label = { Text("Target date (e.g. Jan 3)") })
                        OutlinedTextField(value = f3, onValueChange = { f3 = it }, label = { Text("Est. hours (number)") })
                        OutlinedTextField(value = f4, onValueChange = { f4 = it }, label = { Text("Sponsor (optional)") })
                    }
                    2 -> {
                        OutlinedTextField(value = f1, onValueChange = { f1 = it }, label = { Text("Brand name") })
                        OutlinedTextField(value = f2, onValueChange = { f2 = it }, label = { Text("Deliverable (e.g. 60s integration)") })
                        OutlinedTextField(value = f3, onValueChange = { f3 = it }, label = { Text("Fee in INR") })
                        OutlinedTextField(value = f4, onValueChange = { f4 = it }, label = { Text("Contact email") })
                    }
                    3 -> {
                        OutlinedTextField(value = f1, onValueChange = { f1 = it }, label = { Text("Title / Topic") })
                        OutlinedTextField(value = f2, onValueChange = { f2 = it }, label = { Text("Confirmed decision / note") })
                        OutlinedTextField(value = f3, onValueChange = { f3 = it }, label = { Text("Category (DECISION / FACT)") })
                    }
                    else -> {
                        OutlinedTextField(value = f1, onValueChange = { f1 = it }, label = { Text("Concept title") })
                        OutlinedTextField(value = f2, onValueChange = { f2 = it }, label = { Text("Angle & viewer payoff") })
                        OutlinedTextField(value = f3, onValueChange = { f3 = it }, label = { Text("Effort (Low/Medium/High)") })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when (tabIndex) {
                    0 -> onAddTask(f1, "", if (highPriority) "HIGH" else "NORMAL", f2.ifBlank { "Today" })
                    1 -> onAddVideo(f1, VideoStage.IDEA.name, f2, f3.toIntOrNull() ?: 4, f4, "")
                    2 -> onAddSponsor(f1, f2.ifBlank { "Integration" }, "Pending", f3.toIntOrNull() ?: 0, PaymentStatus.UNPAID.name, f4, "")
                    3 -> onAddMemory(f1, f2, f3.ifBlank { "DECISION" }, MemoryConfirmation.CONFIRMED.name)
                    else -> onAddIdea(f1, f2, "High", f3.ifBlank { "Medium" }, "Validate demand")
                }
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
