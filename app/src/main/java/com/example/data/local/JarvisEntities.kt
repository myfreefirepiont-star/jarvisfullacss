package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val providerName: String = "",
    val modelName: String = "",
    val confidenceType: String = "GENERATED_AI",
    val attachmentUri: String? = null
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // PREFERENCE, FACT, ROUTINE, CONFIG
    val content: String,
    val isApproved: Boolean = true,
    val isSensitive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "عمومی",
    val isPinned: Boolean = false,
    val isVoiceCreated: Boolean = false,
    val aiSummary: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val priority: String = "MEDIUM", // HIGH, MEDIUM, LOW
    val category: String = "روزانه",
    val dueDateMillis: Long? = null,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val message: String,
    val triggerAtMillis: Long,
    val recurrence: String = "NONE", // NONE, DAILY, WEEKLY
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vision_history")
data class VisionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val imageUri: String,
    val analysisType: String, // OCR, SCENE, TRANSLATE, PRODUCT, COMPARE
    val extractedText: String,
    val translatedText: String = "",
    val summary: String,
    val confidenceNote: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val scheduleType: String, // MORNING, EVENING, CUSTOM, VOICE
    val triggerPhrase: String = "",
    val timeHour: Int = 7,
    val timeMinute: Int = 0,
    val repeatDaysCsv: String = "1,2,3,4,5,6,7",
    val stepsPipeSeparated: String, // Step 1|Step 2|...
    val isEnabled: Boolean = true,
    val lastRunAt: Long? = null
)

@Entity(tableName = "routine_logs")
data class RoutineLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long,
    val routineName: String,
    val summary: String,
    val status: String, // SUCCESS, PARTIAL, CANCELLED
    val executedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "news_bookmarks")
data class NewsBookmarkEntity(
    @PrimaryKey val id: String,
    val title: String,
    val summary: String,
    val link: String,
    val source: String,
    val pubDate: String,
    val topicId: String,
    val translatedTitleFa: String? = null,
    val aiSummaryFa: String? = null,
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "call_logs")
data class CallLogRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val callerNumber: String,
    val callerName: String,
    val callerPurpose: String,
    val aiDisclosureNote: String,
    val actionTaken: String, // SCREENED, ANNOUNCED, SMS_DRAFTED, DECLINED
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "emergency_contacts")
data class EmergencyContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val relation: String,
    val isPrimary: Boolean = false
)

@Entity(tableName = "api_usage")
data class ApiUsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val provider: String,
    val model: String,
    val promptTokens: Int,
    val outputTokens: Int,
    val estimatedCostUsd: Double,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "media_records")
data class MediaRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val mediaType: String, // AUDIO, VIDEO, PHOTO
    val fileUri: String,
    val durationMs: Long = 0L,
    val transcript: String = "",
    val aiSummary: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "dubbing_projects")
data class DubbingProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceVideoUri: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val extractedAudioPath: String? = null,
    val subtitlesJson: String = "",
    val outputVideoPath: String? = null,
    val stage: String = "IMPORTED",
    val progressPercent: Int = 0,
    val errorNote: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "smart_devices")
data class SmartDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val deviceType: String, // LIGHT, PLUG, THERMOSTAT, SENSOR
    val room: String,
    val protocol: String, // HOME_ASSISTANT, WEBHOOK
    val entityOrEndpoint: String,
    val isOn: Boolean = false,
    val extraValue: String = "",
    val isConnected: Boolean = false
)

@Entity(tableName = "notification_records")
data class NotificationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val isImportant: Boolean = false,
    val aiSummary: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)
