package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MusiDao {
    // Tasks
    @Query("SELECT * FROM tasks ORDER BY isDone ASC, createdAt DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Delete
    suspend fun deleteTask(task: TaskEntity)

    // Videos
    @Query("SELECT * FROM video_projects ORDER BY updatedAt DESC")
    fun observeVideos(): Flow<List<VideoProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: VideoProjectEntity): Long

    @Update
    suspend fun updateVideo(video: VideoProjectEntity)

    @Delete
    suspend fun deleteVideo(video: VideoProjectEntity)

    // Sponsors
    @Query("SELECT * FROM sponsors ORDER BY updatedAt DESC")
    fun observeSponsors(): Flow<List<SponsorEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSponsor(sponsor: SponsorEntity): Long

    @Update
    suspend fun updateSponsor(sponsor: SponsorEntity)

    @Delete
    suspend fun deleteSponsor(sponsor: SponsorEntity)

    // Memories
    @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(memory: MemoryEntity): Long

    @Update
    suspend fun updateMemory(memory: MemoryEntity)

    @Delete
    suspend fun deleteMemory(memory: MemoryEntity)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 120")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()

    // Chat
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC LIMIT 200")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clearMessages()

    // Pronunciation dictionary
    @Query("SELECT * FROM pronunciations ORDER BY term ASC")
    fun observePronunciations(): Flow<List<PronunciationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPronunciation(entry: PronunciationEntity)

    @Delete
    suspend fun deletePronunciation(entry: PronunciationEntity)

    @Query("SELECT COUNT(*) FROM pronunciations")
    suspend fun countPronunciations(): Int

    // Research ideas
    @Query("SELECT * FROM research_ideas ORDER BY createdAt DESC")
    fun observeResearchIdeas(): Flow<List<ResearchIdeaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResearchIdea(idea: ResearchIdeaEntity)

    @Delete
    suspend fun deleteResearchIdea(idea: ResearchIdeaEntity)
}
