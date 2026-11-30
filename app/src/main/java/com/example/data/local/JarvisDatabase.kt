package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        MemoryEntity::class,
        NoteEntity::class,
        TaskEntity::class,
        ReminderEntity::class,
        VisionHistoryEntity::class,
        RoutineEntity::class,
        RoutineLogEntity::class,
        NewsBookmarkEntity::class,
        CallLogRecordEntity::class,
        EmergencyContactEntity::class,
        ApiUsageEntity::class,
        MediaRecordEntity::class,
        DubbingProjectEntity::class,
        SmartDeviceEntity::class,
        NotificationRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun memoryDao(): MemoryDao
    abstract fun noteDao(): NoteDao
    abstract fun taskDao(): TaskDao
    abstract fun reminderDao(): ReminderDao
    abstract fun visionDao(): VisionDao
    abstract fun routineDao(): RoutineDao
    abstract fun newsBookmarkDao(): NewsBookmarkDao
    abstract fun callLogDao(): CallLogDao
    abstract fun emergencyContactDao(): EmergencyContactDao
    abstract fun apiUsageDao(): ApiUsageDao
    abstract fun mediaRecordDao(): MediaRecordDao
    abstract fun dubbingDao(): DubbingDao
    abstract fun smartDeviceDao(): SmartDeviceDao
    abstract fun notificationRecordDao(): NotificationRecordDao

    companion object {
        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_core.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}
