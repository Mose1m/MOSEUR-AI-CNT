package com.example.data

import com.example.data.local.AuditLogEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryEntity
import com.example.data.local.MusiDao
import com.example.data.local.PronunciationEntity
import com.example.data.local.ResearchIdeaEntity
import com.example.data.local.SponsorEntity
import com.example.data.local.TaskEntity
import com.example.data.local.VideoProjectEntity
import kotlinx.coroutines.flow.Flow

class MusiRepository(private val dao: MusiDao) {
    val tasks: Flow<List<TaskEntity>> = dao.observeTasks()
    val videos: Flow<List<VideoProjectEntity>> = dao.observeVideos()
    val sponsors: Flow<List<SponsorEntity>> = dao.observeSponsors()
    val memories: Flow<List<MemoryEntity>> = dao.observeMemories()
    val auditLogs: Flow<List<AuditLogEntity>> = dao.observeAuditLogs()
    val messages: Flow<List<ChatMessageEntity>> = dao.observeMessages()
    val pronunciations: Flow<List<PronunciationEntity>> = dao.observePronunciations()
    val researchIdeas: Flow<List<ResearchIdeaEntity>> = dao.observeResearchIdeas()

    suspend fun ensureDefaultPronunciations() {
        if (dao.countPronunciations() == 0) {
            listOf(
                PronunciationEntity(term = "Moseur", spokenForm = "Mo-seur"),
                PronunciationEntity(term = "vidIQ", spokenForm = "vid I Q"),
                PronunciationEntity(term = "INR", spokenForm = "Rupees"),
                PronunciationEntity(term = "SEO", spokenForm = "S E O")
            ).forEach { dao.insertPronunciation(it) }
        }
    }

    suspend fun addTask(title: String, detail: String = "", priority: String = "NORMAL", dueLabel: String = "Today") {
        dao.insertTask(TaskEntity(title = title.trim(), detail = detail.trim(), priority = priority, dueLabel = dueLabel))
    }

    suspend fun updateTask(task: TaskEntity) = dao.updateTask(task)
    suspend fun deleteTask(task: TaskEntity) = dao.deleteTask(task)

    suspend fun addVideo(title: String, stageName: String, targetDate: String, estimatedHours: Int, sponsorName: String, notes: String) {
        dao.insertVideo(
            VideoProjectEntity(
                title = title.trim(),
                stageName = stageName,
                targetDate = targetDate.trim(),
                estimatedHours = estimatedHours.coerceAtLeast(1),
                sponsorName = sponsorName.trim(),
                notes = notes.trim()
            )
        )
    }

    suspend fun updateVideo(video: VideoProjectEntity) = dao.updateVideo(video.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteVideo(video: VideoProjectEntity) = dao.deleteVideo(video)

    suspend fun addSponsor(
        brandName: String,
        deliverable: String,
        deadlineLabel: String,
        feeInr: Int,
        paymentStatus: String,
        contactEmail: String,
        draftReply: String
    ) {
        dao.insertSponsor(
            SponsorEntity(
                brandName = brandName.trim(),
                deliverable = deliverable.trim(),
                deadlineLabel = deadlineLabel.trim(),
                feeInr = feeInr.coerceAtLeast(0),
                paymentStatus = paymentStatus,
                contactEmail = contactEmail.trim(),
                draftReply = draftReply.trim()
            )
        )
    }

    suspend fun updateSponsor(sponsor: SponsorEntity) = dao.updateSponsor(sponsor.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteSponsor(sponsor: SponsorEntity) = dao.deleteSponsor(sponsor)

    suspend fun addMemory(
        title: String,
        content: String,
        category: String,
        source: String,
        confirmationStatus: String
    ) {
        dao.insertMemory(
            MemoryEntity(
                title = title.trim(),
                content = content.trim(),
                category = category,
                source = source.trim(),
                confirmationStatus = confirmationStatus
            )
        )
    }

    suspend fun correctMemory(existing: MemoryEntity, newContent: String, newStatus: String) {
        val stamp = java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        val updatedHistory = buildString {
            if (existing.correctionHistory.isNotBlank()) append(existing.correctionHistory).append("\n")
            append("[$stamp] Was: ${existing.content}")
        }
        dao.updateMemory(
            existing.copy(
                content = newContent.trim(),
                confirmationStatus = newStatus,
                correctionHistory = updatedHistory,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteMemory(memory: MemoryEntity) = dao.deleteMemory(memory)

    suspend fun logAudit(
        triggerText: String,
        actionName: String,
        target: String,
        stateName: String,
        permissionNote: String,
        evidence: String
    ) {
        dao.insertAuditLog(
            AuditLogEntity(
                triggerText = triggerText,
                actionName = actionName,
                target = target,
                stateName = stateName,
                permissionNote = permissionNote,
                evidence = evidence
            )
        )
    }

    suspend fun clearAuditLogs() = dao.clearAuditLogs()

    suspend fun addMessage(
        sender: String,
        text: String,
        pathLabel: String = "FAST_PATH",
        taskState: String = "SUCCEEDED",
        isPlaceholderAi: Boolean = false,
        imageUri: String? = null
    ) {
        dao.insertMessage(
            ChatMessageEntity(
                sender = sender,
                text = text,
                pathLabel = pathLabel,
                taskState = taskState,
                isPlaceholderAi = isPlaceholderAi,
                imageUri = imageUri
            )
        )
    }

    suspend fun clearMessages() = dao.clearMessages()

    suspend fun addPronunciation(term: String, spokenForm: String) {
        if (term.isNotBlank() && spokenForm.isNotBlank()) {
            dao.insertPronunciation(PronunciationEntity(term = term.trim(), spokenForm = spokenForm.trim()))
        }
    }

    suspend fun deletePronunciation(entry: PronunciationEntity) = dao.deletePronunciation(entry)

    suspend fun addResearchIdea(title: String, angle: String, audienceFit: String, effortLabel: String, nextAction: String) {
        dao.insertResearchIdea(
            ResearchIdeaEntity(
                title = title.trim(),
                angle = angle.trim(),
                audienceFit = audienceFit,
                effortLabel = effortLabel,
                nextAction = nextAction.trim()
            )
        )
    }

    suspend fun deleteResearchIdea(idea: ResearchIdeaEntity) = dao.deleteResearchIdea(idea)
}
