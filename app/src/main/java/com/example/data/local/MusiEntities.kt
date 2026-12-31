package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val detail: String = "",
    val priority: String = "NORMAL",
    val dueLabel: String = "Today",
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "video_projects")
data class VideoProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val stageName: String = "IDEA",
    val targetDate: String = "",
    val estimatedHours: Int = 4,
    val sponsorName: String = "",
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sponsors")
data class SponsorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val brandName: String,
    val deliverable: String,
    val deadlineLabel: String,
    val feeInr: Int = 0,
    val paymentStatus: String = "UNPAID",
    val contactEmail: String = "",
    val draftReply: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "DECISION",
    val source: String = "Voice / Owner",
    val confirmationStatus: String = "CONFIRMED",
    val correctionHistory: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerText: String,
    val actionName: String,
    val target: String,
    val stateName: String,
    val permissionNote: String,
    val evidence: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String, // USER | MUSI | SYSTEM
    val text: String,
    val pathLabel: String = "FAST_PATH", // FAST_PATH | AI_PLACEHOLDER | VISION_PLACEHOLDER | SYSTEM
    val taskState: String = "SUCCEEDED",
    val isPlaceholderAi: Boolean = false,
    val imageUri: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "pronunciations")
data class PronunciationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    val spokenForm: String
)

@Entity(tableName = "research_ideas")
data class ResearchIdeaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val angle: String,
    val audienceFit: String = "High",
    val effortLabel: String = "Medium",
    val nextAction: String = "Outline hook",
    val createdAt: Long = System.currentTimeMillis()
)
