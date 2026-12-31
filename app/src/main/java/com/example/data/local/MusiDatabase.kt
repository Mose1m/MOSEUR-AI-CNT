package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TaskEntity::class,
        VideoProjectEntity::class,
        SponsorEntity::class,
        MemoryEntity::class,
        AuditLogEntity::class,
        ChatMessageEntity::class,
        PronunciationEntity::class,
        ResearchIdeaEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MusiDatabase : RoomDatabase() {
    abstract fun musiDao(): MusiDao

    companion object {
        @Volatile
        private var INSTANCE: MusiDatabase? = null

        fun getInstance(context: Context): MusiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MusiDatabase::class.java,
                    "hey_musi_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
