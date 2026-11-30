package com.example.ui

import android.app.Application
import android.net.Uri
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.JarvisApplication
import com.example.data.local.*
import com.example.domain.*
import com.example.service.calls.CallAndMessageHelper
import com.example.service.device.ImportedDocumentInfo
import com.example.service.notifications.JarvisNotificationListenerService
import com.example.service.safety.GpsLocationResult
import com.example.service.voice.JarvisWakeWordService
import com.example.service.voice.WakeWordStateBus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class JarvisMainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as JarvisApplication
    private val db = app.database
    private val prefs = app.preferences

    val settings: StateFlow<JarvisSettingsState> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        JarvisSettingsState()
    )

    // Chat state
    private val _currentSessionId = MutableStateFlow("default_session")
    val currentSessionId: StateFlow<String> = _currentSessionId.asStateFlow()

    val chatSessions: StateFlow<List<ChatSessionEntity>> = db.chatDao().observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentMessages: StateFlow<List<ChatMessageEntity>> = _currentSessionId
        .flatMapLatest { sid -> db.chatDao().observeMessages(sid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _streamingMessage = MutableStateFlow<String?>(null)
    val streamingMessage: StateFlow<String?> = _streamingMessage.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _chatSearchResults = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    val chatSearchResults: StateFlow<List<ChatMessageEntity>> = _chatSearchResults.asStateFlow()

    // Voice & Wake Word
    val isSpeaking = app.voiceEngine.isSpeaking
    val speechAmplitude = app.voiceEngine.speechAmplitude
    val availableVoices = app.voiceEngine.availableVoices
    val ttsStatusNote = app.voiceEngine.ttsStatusNote
    val isListening = app.speechInput.isListening
    val partialTranscript = app.speechInput.partialText
    val micRms = app.speechInput.rmsLevel
    val micError = app.speechInput.lastError
    val wakeWordRunning = WakeWordStateBus.isRunning
    val wakeWordStatus = WakeWordStateBus.statusMessage

    // Telemetry & Status Banner
    private val _telemetry = MutableStateFlow(app.deviceControl.getTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _pendingSensitiveAction = MutableStateFlow<SensitiveActionRequest?>(null)
    val pendingSensitiveAction: StateFlow<SensitiveActionRequest?> = _pendingSensitiveAction.asStateFlow()

    // Database Entities
    val memories = db.memoryDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notes = db.noteDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val tasks = db.taskDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val reminders = db.reminderDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val visionHistory = db.visionDao().observeHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val routines = db.routineDao().observeRoutines().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val routineLogs = db.routineDao().observeLogs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val newsBookmarks = db.newsBookmarkDao().observeBookmarks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val callLogs = db.callLogDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val emergencyContacts = db.emergencyContactDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val apiUsage = db.apiUsageDao().observeUsage().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val mediaRecords = db.mediaRecordDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val dubbingProjects = db.dubbingDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val smartDevices = db.smartDeviceDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notifications = db.notificationRecordDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Vision & Files
    private val _visionResult = MutableStateFlow<String?>(null)
    val visionResult: StateFlow<String?> = _visionResult.asStateFlow()
    private val _visionBusy = MutableStateFlow(false)
    val visionBusy: StateFlow<Boolean> = _visionBusy.asStateFlow()
    private val _importedDocs = MutableStateFlow<List<ImportedDocumentInfo>>(emptyList())
    val importedDocs: StateFlow<List<ImportedDocumentInfo>> = _importedDocs.asStateFlow()

    // World: Web Search, News, Weather, Finance, Installed Apps
    private val _webResults = MutableStateFlow<List<WebSearchResult>>(emptyList())
    val webResults: StateFlow<List<WebSearchResult>> = _webResults.asStateFlow()
    private val _webSummary = MutableStateFlow<String?>(null)
    val webSummary: StateFlow<String?> = _webSummary.asStateFlow()
    private val _webBusy = MutableStateFlow(false)
    val webBusy: StateFlow<Boolean> = _webBusy.asStateFlow()

    private val _newsArticles = MutableStateFlow<List<NewsArticle>>(emptyList())
    val newsArticles: StateFlow<List<NewsArticle>> = _newsArticles.asStateFlow()
    private val _newsBusy = MutableStateFlow(false)
    val newsBusy: StateFlow<Boolean> = _newsBusy.asStateFlow()
    private val _activeNewsIndex = MutableStateFlow(0)
    val activeNewsIndex: StateFlow<Int> = _activeNewsIndex.asStateFlow()

    private val _weather = MutableStateFlow<WeatherSnapshot?>(null)
    val weather: StateFlow<WeatherSnapshot?> = _weather.asStateFlow()
    private val _currencyRates = MutableStateFlow<CurrencyRatesSnapshot?>(null)
    val currencyRates: StateFlow<CurrencyRatesSnapshot?> = _currencyRates.asStateFlow()
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    // Dubbing Studio
    private val _dubbingStage = MutableStateFlow(DubbingStage.IDLE)
    val dubbingStage: StateFlow<DubbingStage> = _dubbingStage.asStateFlow()
    private val _dubbingProgress = MutableStateFlow(0)
    val dubbingProgress: StateFlow<Int> = _dubbingProgress.asStateFlow()
    private val _dubbingCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val dubbingCues: StateFlow<List<SubtitleCue>> = _dubbingCues.asStateFlow()
    private val _dubbingOutputPath = MutableStateFlow<String?>(null)
    val dubbingOutputPath: StateFlow<String?> = _dubbingOutputPath.asStateFlow()
    private val _dubbingSrtPath = MutableStateFlow<String?>(null)
    val dubbingSrtPath: StateFlow<String?> = _dubbingSrtPath.asStateFlow()
    private val _dubbingError = MutableStateFlow<String?>(null)
    val dubbingError: StateFlow<String?> = _dubbingError.asStateFlow()
    private var dubbingJob: Job? = null
    private var activeVideoUri: Uri? = null
    private var activeVideoDurationMs: Long = 0L

    // Audio Recorder
    val isRecordingAudio = app.audioRecorder.isRecording
    val playingMediaUri = app.audioRecorder.playingUri

    // Safety & GPS
    private val _lastGps = MutableStateFlow<GpsLocationResult?>(null)
    val lastGps: StateFlow<GpsLocationResult?> = _lastGps.asStateFlow()
    private val _sirenActive = MutableStateFlow(false)
    val sirenActive: StateFlow<Boolean> = _sirenActive.asStateFlow()
    private val _safeJourneyRemainingSec = MutableStateFlow(0)
    val safeJourneyRemainingSec: StateFlow<Int> = _safeJourneyRemainingSec.asStateFlow()
    private var journeyJob: Job? = null

    // API Test Status
    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus.asStateFlow()

    private var chatJob: Job? = null

    init {
        viewModelScope.launch {
            db.chatDao().upsertSession(ChatSessionEntity(id = "default_session", title = "گفتگوی اصلی جرویس"))
            _installedApps.value = app.deviceControl.getInstalledApps()
            refreshTelemetry()
            refreshWeather()
        }
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
        viewModelScope.launch {
            delay(4500)
            if (_statusBanner.value == msg) _statusBanner.value = null
        }
    }

    fun dismissBanner() { _statusBanner.value = null }

    fun refreshTelemetry() {
        _telemetry.value = app.deviceControl.getTelemetry()
    }

    fun requestSensitiveAction(req: SensitiveActionRequest) {
        _pendingSensitiveAction.value = req
    }

    fun confirmSensitiveAction() {
        val req = _pendingSensitiveAction.value ?: return
        _pendingSensitiveAction.value = null
        viewModelScope.launch {
            val res = req.onConfirm()
            showBanner(res)
        }
    }

    fun cancelSensitiveAction() {
        _pendingSensitiveAction.value = null
        showBanner("عملیات حساس توسط کاربر لغو شد.")
    }

    // ==================== CHAT & VOICE ====================

    fun startNewChatSession(title: String = "گفتگوی جدید") {
        val id = "session_${UUID.randomUUID().toString().take(8)}"
        viewModelScope.launch {
            db.chatDao().upsertSession(ChatSessionEntity(id = id, title = title))
            _currentSessionId.value = id
        }
    }

    fun selectChatSession(sessionId: String) {
        _currentSessionId.value = sessionId
    }

    fun searchChatHistory(query: String) {
        viewModelScope.launch {
            _chatSearchResults.value = if (query.isBlank()) emptyList() else db.chatDao().searchMessages(query)
        }
    }

    fun clearCurrentChat() {
        val sid = _currentSessionId.value
        requestSensitiveAction(
            SensitiveActionRequest(
                id = UUID.randomUUID().toString(),
                type = SensitiveActionType.DELETE_ALL_DATA,
                actionDescriptionFa = "پاک کردن تمام پیام‌های گفتگوی فعلی",
                actionDescriptionEn = "Clear all messages in current conversation",
                sharedDataSummary = "تاریخچه چت فعلی",
                recipient = "حافظه محلی",
                impactNoteFa = "پیام‌های این گفتگو برای همیشه حذف می‌شوند.",
                impactNoteEn = "Messages in this session will be permanently deleted.",
                onConfirm = {
                    db.chatDao().clearSessionMessages(sid)
                    "تاریخچه گفتگو پاک شد."
                }
            )
        )
    }

    fun sendChatMessage(text: String, attachmentImageUri: Uri? = null, speakReply: Boolean = false) {
        if (text.isBlank() && attachmentImageUri == null) return
        val sid = _currentSessionId.value
        val curSettings = settings.value

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            _isGenerating.value = true
            _streamingMessage.value = ""

            val imageB64 = attachmentImageUri?.let { app.documentReader.bitmapUriToBase64(it).getOrNull() }
            val userContent = text.ifBlank { "لطفاً این تصویر را تحلیل کن." }

            db.chatDao().insertMessage(
                ChatMessageEntity(
                    sessionId = sid,
                    role = "user",
                    content = userContent,
                    attachmentUri = attachmentImageUri?.toString(),
                    confidenceType = ConfidenceType.VERIFIED_TOOL.name
                )
            )
            db.chatDao().upsertSession(
                ChatSessionEntity(
                    id = sid,
                    title = userContent.take(32),
                    updatedAt = System.currentTimeMillis()
                )
            )

            app.aiBrain.sendStreamingMessage(
                sessionId = sid,
                userText = userContent,
                settings = curSettings,
                imageBase64 = imageB64,
                onSensitiveAction = { req -> requestSensitiveAction(req) }
            ).collect { event ->
                when (event) {
                    is AiStreamEvent.Token -> {
                        _streamingMessage.value = (_streamingMessage.value.orEmpty()) + event.text
                    }
                    is AiStreamEvent.Error -> {
                        showBanner(event.messageFa)
                    }
                    is AiStreamEvent.Completed -> {
                        val finalContent = event.fullText.ifBlank { _streamingMessage.value.orEmpty() }
                        _streamingMessage.value = null
                        _isGenerating.value = false
                        if (finalContent.isNotBlank()) {
                            db.chatDao().insertMessage(
                                ChatMessageEntity(
                                    sessionId = sid,
                                    role = "assistant",
                                    content = finalContent,
                                    providerName = event.providerName,
                                    modelName = event.modelName,
                                    confidenceType = event.confidenceType.name
                                )
                            )
                            if (speakReply || curSettings.voiceEnabled && curSettings.smartMode == SmartMode.DRIVING) {
                                app.voiceEngine.speak(finalContent)
                            }
                        }
                    }
                    else -> Unit
                }
            }
            _isGenerating.value = false
            _streamingMessage.value = null
        }
    }

    fun retryLastMessage() {
        val lastUser = currentMessages.value.lastOrNull { it.role == "user" } ?: return
        sendChatMessage(lastUser.content)
    }

    fun startVoiceCommand(speakReply: Boolean = true) {
        app.voiceEngine.stop()
        app.speechInput.startListening(settings.value.language) { recognized ->
            if (recognized.isNotBlank()) {
                sendChatMessage(recognized, speakReply = speakReply)
            }
        }
    }

    fun stopVoiceInput() = app.speechInput.stopListening()
    fun speakText(text: String) = app.voiceEngine.speak(text)
    fun stopSpeaking() = app.voiceEngine.stop()

    fun toggleWakeWord(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setWakeWordEnabled(enabled)
            if (enabled) JarvisWakeWordService.start(app) else JarvisWakeWordService.stop(app)
        }
    }

    // ==================== MEMORY ====================

    fun saveMemory(category: String, content: String, isSensitive: Boolean = false) {
        if (content.isBlank()) return
        viewModelScope.launch {
            db.memoryDao().upsert(MemoryEntity(category = category, content = content, isApproved = true, isSensitive = isSensitive))
            showBanner("حافظه جدید ذخیره شد.")
        }
    }

    fun updateMemory(item: MemoryEntity) {
        viewModelScope.launch {
            db.memoryDao().upsert(item.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { db.memoryDao().deleteById(id) }
    }

    fun clearAllMemories() {
        requestSensitiveAction(
            SensitiveActionRequest(
                id = UUID.randomUUID().toString(),
                type = SensitiveActionType.DELETE_ALL_DATA,
                actionDescriptionFa = "حذف کامل تمامی حافظه‌های ذخیره‌شده جرویس",
                actionDescriptionEn = "Delete all saved JARVIS memories",
                sharedDataSummary = "${memories.value.size} مورد حافظه",
                recipient = "حافظه بلندمدت",
                impactNoteFa = "تمام ترجیحات و نکات ثبت‌شده پاک خواهند شد.",
                impactNoteEn = "All stored preferences and memories will be lost.",
                onConfirm = {
                    db.memoryDao().deleteAll()
                    "تمامی حافظه‌ها پاک شدند."
                }
            )
        )
    }

    // ==================== NOTES, TASKS, REMINDERS, ROUTINES ====================

    fun saveNote(title: String, content: String, category: String = "عمومی", isPinned: Boolean = false, voiceCreated: Boolean = false) {
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch {
            db.noteDao().upsert(
                NoteEntity(
                    title = title.ifBlank { content.take(28) },
                    content = content,
                    category = category,
                    isPinned = isPinned,
                    isVoiceCreated = voiceCreated
                )
            )
            showBanner("یادداشت ذخیره شد.")
        }
    }

    fun toggleNotePin(note: NoteEntity) {
        viewModelScope.launch { db.noteDao().upsert(note.copy(isPinned = !note.isPinned)) }
    }

    fun summarizeNoteWithAi(note: NoteEntity) {
        viewModelScope.launch {
            val res = app.aiBrain.runQuickPrompt(
                "این یادداشت را در ۲ جمله دقیق خلاصه کن:\n${note.title}\n${note.content}",
                settings.value
            )
            res.fold(
                onSuccess = { sum ->
                    db.noteDao().upsert(note.copy(aiSummary = sum, updatedAt = System.currentTimeMillis()))
                    showBanner("خلاصه هوش مصنوعی برای یادداشت ثبت شد.")
                },
                onFailure = { showBanner(it.localizedMessage ?: "خطا در خلاصه‌سازی") }
            )
        }
    }

    fun deleteNote(id: Long) { viewModelScope.launch { db.noteDao().deleteById(id) } }

    fun addTask(title: String, priority: String = "MEDIUM", category: String = "روزانه", dueMillis: Long? = null) {
        if (title.isBlank()) return
        viewModelScope.launch {
            db.taskDao().upsert(TaskEntity(title = title, priority = priority, category = category, dueDateMillis = dueMillis))
            showBanner("وظیفه اضافه شد.")
        }
    }

    fun toggleTaskDone(task: TaskEntity) {
        viewModelScope.launch { db.taskDao().upsert(task.copy(isCompleted = !task.isCompleted)) }
    }

    fun deleteTask(id: Long) { viewModelScope.launch { db.taskDao().deleteById(id) } }

    fun addReminder(title: String, minutesFromNow: Int, recurrence: String = "NONE") {
        if (title.isBlank()) return
        val triggerAt = System.currentTimeMillis() + minutesFromNow.coerceAtLeast(1) * 60_000L
        viewModelScope.launch {
            val id = db.reminderDao().upsert(
                ReminderEntity(title = title, message = title, triggerAtMillis = triggerAt, recurrence = recurrence)
            )
            app.alarmScheduler.scheduleReminder(id, title, title, triggerAt)
            showBanner("یادآور برای $minutesFromNow دقیقه دیگر تنظیم شد.")
        }
    }

    fun deleteReminder(id: Long) {
        viewModelScope.launch {
            app.alarmScheduler.cancelReminder(id)
            db.reminderDao().deleteById(id)
        }
    }

    fun saveRoutine(name: String, type: String, hour: Int, minute: Int, steps: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            db.routineDao().upsertRoutine(
                RoutineEntity(
                    name = name,
                    scheduleType = type,
                    timeHour = hour,
                    timeMinute = minute,
                    stepsPipeSeparated = steps.ifBlank { "بررسی وظایف|گزارش وضعیت" }
                )
            )
            showBanner("روتین جدید ثبت شد.")
        }
    }

    fun toggleRoutineEnabled(r: RoutineEntity) {
        viewModelScope.launch { db.routineDao().upsertRoutine(r.copy(isEnabled = !r.isEnabled)) }
    }

    fun executeRoutine(r: RoutineEntity) {
        viewModelScope.launch {
            val steps = r.stepsPipeSeparated.split("|").filter { it.isNotBlank() }
            val openTasks = db.taskDao().getOpenTasksOnce()
            val w = weather.value
            val report = buildString {
                appendLine("اجرای روتین «${r.name}»:")
                steps.forEachIndexed { idx, s -> appendLine("${idx + 1}. $s ✓") }
                appendLine("کارهای باز امروز: ${openTasks.size}")
                if (w != null) appendLine("آب‌وهوا (${w.city}): ${w.temperatureC}°C — ${w.descriptionFa}")
            }
            db.routineDao().upsertRoutine(r.copy(lastRunAt = System.currentTimeMillis()))
            db.routineDao().insertLog(
                RoutineLogEntity(routineId = r.id, routineName = r.name, summary = report, status = "SUCCESS")
            )
            showBanner("روتین ${r.name} اجرا شد.")
            if (settings.value.voiceEnabled) app.voiceEngine.speak(report)
        }
    }

    fun deleteRoutine(id: Long) { viewModelScope.launch { db.routineDao().deleteRoutine(id) } }

    // ==================== VISION, PERSIAN OCR & FILES ====================

    fun analyzeImage(uri: Uri, mode: String, customQuestion: String = "") {
        viewModelScope.launch {
            _visionBusy.value = true
            _visionResult.value = null
            val b64Res = app.documentReader.bitmapUriToBase64(uri)
            if (b64Res.isFailure) {
                _visionBusy.value = false
                _visionResult.value = "خطا در خواندن تصویر: ${b64Res.exceptionOrNull()?.localizedMessage}"
                return@launch
            }
            val prompt = when (mode) {
                "OCR" -> "Extract all Persian, Arabic, English, and mixed text visible in this image verbatim. Preserve line structure. If any word is unclear, note low confidence."
                "TRANSLATE" -> "Extract all visible text from this image and translate it cleanly into natural Persian (and English if already Persian)."
                "PRODUCT" -> "Identify the product/object shown in this image, list key specifications, and suggest helpful search keywords for finding prices and reviews."
                "QUESTION" -> customQuestion.ifBlank { "Describe this image in detail in Persian." }
                else -> "Describe this scene clearly in Persian, mention key objects, any visible Persian/English text, and actionable insights."
            }
            val res = app.aiBrain.analyzeImageOrDocument(prompt, listOf(b64Res.getOrThrow()), settings.value)
            _visionBusy.value = false
            res.fold(
                onSuccess = { out ->
                    _visionResult.value = out
                    db.visionDao().insert(
                        VisionHistoryEntity(
                            imageUri = uri.toString(),
                            analysisType = mode,
                            extractedText = if (mode == "OCR" || mode == "TRANSLATE") out else "",
                            summary = out.take(240),
                            confidenceNote = "تحلیل‌شده با بینایی جمنای"
                        )
                    )
                },
                onFailure = { err ->
                    _visionResult.value = "⚠️ ${err.localizedMessage}"
                }
            )
        }
    }

    fun compareTwoImages(uri1: Uri, uri2: Uri) {
        viewModelScope.launch {
            _visionBusy.value = true
            val b1 = app.documentReader.bitmapUriToBase64(uri1).getOrNull()
            val b2 = app.documentReader.bitmapUriToBase64(uri2).getOrNull()
            if (b1 == null || b2 == null) {
                _visionBusy.value = false
                showBanner("امکان خواندن هر دو تصویر وجود ندارد.")
                return@launch
            }
            val res = app.aiBrain.analyzeImageOrDocument(
                "Compare these two images carefully in Persian. Highlight similarities, differences, and any text differences.",
                listOf(b1, b2),
                settings.value
            )
            _visionBusy.value = false
            _visionResult.value = res.getOrElse { "⚠️ ${it.localizedMessage}" }
        }
    }

    fun importDocument(uri: Uri) {
        viewModelScope.launch {
            _visionBusy.value = true
            val docRes = app.documentReader.readDocument(uri)
            docRes.fold(
                onSuccess = { doc ->
                    _importedDocs.value = listOf(doc) + _importedDocs.value.take(19)
                    if (doc.pagePreviewBase64List.isNotEmpty()) {
                        val ai = app.aiBrain.analyzeImageOrDocument(
                            "این صفحات PDF را بخوان، متن فارسی/انگلیسی مهم را استخراج کن و یک خلاصه دقیق و ترجمه فارسی ارائه بده.",
                            doc.pagePreviewBase64List,
                            settings.value
                        )
                        _visionResult.value = ai.getOrElse { "فایل PDF باز شد (${doc.pagePreviewBase64List.size} صفحه رندر شد)، اما برای خلاصه‌سازی کلید جمنای نیاز است: ${it.localizedMessage}" }
                    } else if (doc.extractedText.isNotBlank()) {
                        val ai = app.aiBrain.runQuickPrompt(
                            "این سند (${doc.displayName}) را خلاصه و نکات کلیدی آن را به فارسی بنویس:\n${doc.extractedText.take(8000)}",
                            settings.value
                        )
                        _visionResult.value = ai.getOrElse { doc.extractedText.take(1500) }
                    }
                    showBanner("فایل ${doc.displayName} بارگذاری شد.")
                },
                onFailure = { showBanner(it.localizedMessage ?: "خطا در خواندن فایل") }
            )
            _visionBusy.value = false
        }
    }

    // ==================== WEB SEARCH, NEWS, WEATHER, FINANCE ====================

    fun searchWeb(query: String, summarizeWithAi: Boolean = true) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _webBusy.value = true
            _webSummary.value = null
            val res = app.webSearch.search(query)
            res.fold(
                onSuccess = { list ->
                    _webResults.value = list
                    if (summarizeWithAi && list.isNotEmpty()) {
                        val contextBlock = list.take(4).joinToString("\n") { "${it.title}: ${it.snippet} (${it.url})" }
                        val sum = app.aiBrain.runQuickPrompt(
                            "با تکیه بر منابع واقعی زیر به پرسش «$query» به فارسی پاسخ بده و لینک منبع را ذکر کن:\n$contextBlock",
                            settings.value
                        )
                        _webSummary.value = sum.getOrNull()
                    }
                },
                onFailure = {
                    _webResults.value = emptyList()
                    showBanner(it.localizedMessage ?: "خطا در جستجوی وب")
                }
            )
            _webBusy.value = false
        }
    }

    fun openAndSummarizeUrl(url: String) {
        viewModelScope.launch {
            _webBusy.value = true
            val pageRes = app.webSearch.fetchPagePlainText(url)
            pageRes.fold(
                onSuccess = { txt ->
                    val sum = app.aiBrain.runQuickPrompt(
                        "متن زیر از آدرس $url استخراج شده است. لطفاً خلاصه دقیق فارسی آن را بنویس:\n${txt.take(5000)}",
                        settings.value
                    )
                    _webSummary.value = sum.getOrElse { txt.take(800) }
                },
                onFailure = { showBanner("خطا در باز کردن صفحه: ${it.localizedMessage}") }
            )
            _webBusy.value = false
        }
    }

    fun loadNews(topic: NewsTopic, customRss: String? = null) {
        viewModelScope.launch {
            _newsBusy.value = true
            val res = app.newsRepository.fetchTopic(topic, customRss)
            res.fold(
                onSuccess = { list ->
                    _newsArticles.value = list
                    _activeNewsIndex.value = 0
                },
                onFailure = { showBanner(it.localizedMessage ?: "خطا در دریافت اخبار") }
            )
            _newsBusy.value = false
        }
    }

    fun translateAndSummarizeArticle(article: NewsArticle) {
        viewModelScope.launch {
            val res = app.aiBrain.runQuickPrompt(
                "این خبر را به فارسی روان ترجمه و در ۳ خط خلاصه کن:\nTitle: ${article.title}\nSummary: ${article.summary}",
                settings.value
            )
            res.fold(
                onSuccess = { out ->
                    _newsArticles.value = _newsArticles.value.map {
                        if (it.id == article.id) it.copy(aiSummaryFa = out) else it
                    }
                    if (settings.value.voiceEnabled) app.voiceEngine.speak(out)
                },
                onFailure = { showBanner(it.localizedMessage ?: "خطا در ترجمه خبر") }
            )
        }
    }

    fun bookmarkArticle(article: NewsArticle) {
        viewModelScope.launch {
            db.newsBookmarkDao().save(
                NewsBookmarkEntity(
                    id = article.id,
                    title = article.title,
                    summary = article.summary,
                    link = article.link,
                    source = article.source,
                    pubDate = article.pubDate,
                    topicId = article.topicId,
                    aiSummaryFa = article.aiSummaryFa
                )
            )
            showBanner("خبر برای مطالعه آفلاین ذخیره شد.")
        }
    }

    fun readNextNews(delta: Int) {
        val list = _newsArticles.value
        if (list.isEmpty()) return
        val next = (_activeNewsIndex.value + delta).coerceIn(0, list.lastIndex)
        _activeNewsIndex.value = next
        val item = list[next]
        app.voiceEngine.speak(item.aiSummaryFa ?: "${item.title}. ${item.summary}")
    }

    fun refreshWeather() {
        viewModelScope.launch {
            app.weatherFinance.fetchWeatherByCity(settings.value.weatherCity).onSuccess {
                _weather.value = it
            }
        }
    }

    fun refreshCurrencyRates(base: String = "USD") {
        viewModelScope.launch {
            app.weatherFinance.fetchCurrencyRates(base).fold(
                onSuccess = { _currencyRates.value = it },
                onFailure = { showBanner("عدم دریافت نرخ ارز: ${it.localizedMessage}") }
            )
        }
    }

    // ==================== DEVICE, NOTIFICATIONS, CALLS, SMART HOME ====================

    fun launchInstalledApp(query: String) {
        val res = app.deviceControl.launchAppByNameOrPackage(query)
        showBanner(res.getOrElse { it.localizedMessage ?: "خطا" })
    }

    fun toggleFlashlight(on: Boolean) {
        val res = app.deviceControl.setFlashlight(on)
        refreshTelemetry()
        showBanner(res.getOrElse { it.localizedMessage ?: "خطا" })
    }

    fun adjustVolume(delta: Int) {
        val res = app.deviceControl.adjustVolume(delta)
        showBanner(res.getOrElse { it.localizedMessage ?: "خطا" })
    }

    fun sendMediaControl(keyCode: Int) {
        val res = app.deviceControl.sendMediaKey(keyCode)
        showBanner(res.getOrElse { it.localizedMessage ?: "خطا" })
    }

    fun openDeviceSetting(target: String) {
        val res = app.deviceControl.openDeviceSettings(target)
        res.onFailure { showBanner(it.localizedMessage ?: "خطا") }
    }

    fun summarizeNotificationsWithAi() {
        viewModelScope.launch {
            val recent = notifications.value.take(15)
            if (recent.isEmpty()) {
                showBanner("اعلانی ثبت نشده است. مطمئن شوید دسترسی اعلان‌ها فعال است.")
                return@launch
            }
            val text = recent.joinToString("\n") { "[${it.appName}] ${it.title}: ${it.text}" }
            val res = app.aiBrain.runQuickPrompt("این اعلان‌های گوشی را اولویت‌بندی و به فارسی خلاصه کن:\n$text", settings.value)
            res.fold(
                onSuccess = {
                    showBanner("خلاصه اعلان‌ها آماده شد.")
                    sendChatMessage("خلاصه اعلان‌های اخیر من چیست؟\n$it", speakReply = true)
                },
                onFailure = { showBanner(it.localizedMessage ?: "خطا") }
            )
        }
    }

    fun addCallReceptionistNote(caller: String, phone: String, purpose: String) {
        viewModelScope.launch {
            db.callLogDao().insert(
                CallLogRecordEntity(
                    callerNumber = phone,
                    callerName = caller.ifBlank { "تماس‌گیرنده" },
                    callerPurpose = purpose,
                    aiDisclosureNote = "منشی هوشمند جرویس با شفافیت کامل هویت هوش مصنوعی خود را اعلام کرد.",
                    actionTaken = "MESSAGE_TAKEN"
                )
            )
            showBanner("یادداشت منشی تماس ثبت شد.")
        }
    }

    fun sendConfirmedAiDisclosureSms(phone: String, customNote: String) {
        val body = CallAndMessageHelper.buildAiDisclosureSms(settings.value.assistantName, customNote)
        requestSensitiveAction(
            SensitiveActionRequest(
                id = UUID.randomUUID().toString(),
                type = SensitiveActionType.SEND_MESSAGE,
                actionDescriptionFa = "ارسال پیامک شفاف‌سازی منشی هوش مصنوعی",
                actionDescriptionEn = "Send AI Receptionist Disclosure SMS",
                sharedDataSummary = body,
                recipient = phone,
                impactNoteFa = "برنامه پیامک باز می‌شود و پیام با افشای صریح هویت هوش مصنوعی ارسال خواهد شد.",
                impactNoteEn = "Opens SMS composer with transparent AI disclosure text.",
                onConfirm = {
                    val ok = CallAndMessageHelper.openSmsComposer(app, phone, body)
                    if (ok) "صفحه ارسال پیامک باز شد." else "اپ پیامک در دسترس نیست."
                }
            )
        )
    }

    fun addSmartDevice(name: String, type: String, room: String, protocol: String, entityOrUrl: String) {
        if (name.isBlank() || entityOrUrl.isBlank()) return
        viewModelScope.launch {
            db.smartDeviceDao().upsert(
                SmartDeviceEntity(
                    name = name,
                    deviceType = type,
                    room = room.ifBlank { "عمومی" },
                    protocol = protocol,
                    entityOrEndpoint = entityOrUrl
                )
            )
            showBanner("دستگاه هوشمند اضافه شد.")
        }
    }

    fun toggleSmartDeviceConfirmed(device: SmartDeviceEntity) {
        val nextOn = !device.isOn
        requestSensitiveAction(
            SensitiveActionRequest(
                id = UUID.randomUUID().toString(),
                type = SensitiveActionType.SMART_HOME_CONTROL,
                actionDescriptionFa = "${if (nextOn) "روشن" else "خاموش"} کردن ${device.name}",
                actionDescriptionEn = "Turn ${if (nextOn) "ON" else "OFF"} ${device.name}",
                sharedDataSummary = "دستگاه: ${device.entityOrEndpoint}",
                recipient = device.protocol,
                impactNoteFa = "فرمان شبکه به سرور خانه هوشمند ارسال می‌شود.",
                impactNoteEn = "Sends live control request to your configured smart-home endpoint.",
                onConfirm = {
                    val res = app.smartHome.toggleDevice(
                        device = device,
                        turnOn = nextOn,
                        haBaseUrl = settings.value.homeAssistantUrl,
                        haToken = app.keyStore.resolveHomeAssistantToken()
                    )
                    res.fold(
                        onSuccess = { msg ->
                            db.smartDeviceDao().update(device.copy(isOn = nextOn, isConnected = true))
                            msg
                        },
                        onFailure = { err -> "⚠️ ${err.localizedMessage}" }
                    )
                }
            )
        )
    }

    // ==================== MEDIA RECORDER & VIDEO DUBBING ====================

    fun toggleAudioRecording(customTitle: String) {
        if (isRecordingAudio.value) {
            val (file, dur) = app.audioRecorder.stopRecording()
            if (file != null) {
                viewModelScope.launch {
                    db.mediaRecordDao().upsert(
                        MediaRecordEntity(
                            title = customTitle.ifBlank { "ضبط صوت ${LanguageHelper.formatTime(isPersian = true)}" },
                            mediaType = "AUDIO",
                            fileUri = file.absolutePath,
                            durationMs = dur
                        )
                    )
                    showBanner("فایل صوتی ذخیره شد.")
                }
            }
        } else {
            val res = app.audioRecorder.startRecording()
            res.onFailure { showBanner(it.localizedMessage ?: "خطا در ضبط") }
        }
    }

    fun playOrStopMedia(path: String) {
        if (playingMediaUri.value == path) {
            app.audioRecorder.stopPlaying()
        } else {
            app.audioRecorder.playFile(path) { showBanner(it) }
        }
    }

    fun startVideoDubbingPipeline(videoUri: Uri, targetLang: AppLanguage) {
        dubbingJob?.cancel()
        activeVideoUri = videoUri
        _dubbingError.value = null
        _dubbingOutputPath.value = null
        _dubbingSrtPath.value = null

        dubbingJob = viewModelScope.launch {
            _dubbingStage.value = DubbingStage.IMPORTED
            _dubbingProgress.value = 5

            val extRes = app.videoDubbing.extractAudioFromVideo(videoUri) { st, pr ->
                _dubbingStage.value = st
                _dubbingProgress.value = pr
            }
            if (extRes.isFailure) {
                _dubbingStage.value = DubbingStage.FAILED
                _dubbingError.value = extRes.exceptionOrNull()?.localizedMessage
                return@launch
            }
            val (audioFile, durMs) = extRes.getOrThrow()
            activeVideoDurationMs = durMs

            val transRes = app.videoDubbing.transcribeAndTranslateAudio(
                audioFile = audioFile,
                apiKey = app.keyStore.resolveGeminiApiKey(),
                model = settings.value.geminiModel,
                targetLang = targetLang
            ) { st, pr ->
                _dubbingStage.value = st
                _dubbingProgress.value = pr
            }
            if (transRes.isFailure) {
                _dubbingStage.value = DubbingStage.FAILED
                _dubbingError.value = transRes.exceptionOrNull()?.localizedMessage
                return@launch
            }
            val (detected, cues) = transRes.getOrThrow()
            _dubbingCues.value = cues

            val exportRes = app.videoDubbing.synthesizeMixAndExportVideo(
                sourceVideoUri = videoUri,
                cues = cues,
                targetLang = targetLang,
                totalDurationMs = durMs
            ) { st, pr ->
                _dubbingStage.value = st
                _dubbingProgress.value = pr
            }
            exportRes.fold(
                onSuccess = { (srtFile, _, mp4File) ->
                    _dubbingSrtPath.value = srtFile.absolutePath
                    _dubbingOutputPath.value = mp4File.absolutePath
                    db.dubbingDao().upsert(
                        DubbingProjectEntity(
                            title = "دوبله ${detected} → ${targetLang.code}",
                            sourceVideoUri = videoUri.toString(),
                            sourceLanguage = detected,
                            targetLanguage = targetLang.code,
                            extractedAudioPath = audioFile.absolutePath,
                            outputVideoPath = mp4File.absolutePath,
                            stage = DubbingStage.COMPLETED.name,
                            progressPercent = 100
                        )
                    )
                    showBanner("دوبله و خروجی MP4 آماده شد.")
                },
                onFailure = { err ->
                    _dubbingStage.value = DubbingStage.FAILED
                    _dubbingError.value = err.localizedMessage
                }
            )
        }
    }

    fun updateDubbingCueText(index: Int, newTranslatedText: String) {
        _dubbingCues.value = _dubbingCues.value.map {
            if (it.index == index) it.copy(translatedText = newTranslatedText) else it
        }
    }

    fun reExportDubbedVideo(targetLang: AppLanguage) {
        val uri = activeVideoUri ?: return
        val cues = _dubbingCues.value
        if (cues.isEmpty()) return
        dubbingJob?.cancel()
        dubbingJob = viewModelScope.launch {
            _dubbingError.value = null
            val res = app.videoDubbing.synthesizeMixAndExportVideo(
                sourceVideoUri = uri,
                cues = cues,
                targetLang = targetLang,
                totalDurationMs = activeVideoDurationMs
            ) { st, pr ->
                _dubbingStage.value = st
                _dubbingProgress.value = pr
            }
            res.fold(
                onSuccess = { (srtFile, _, mp4File) ->
                    _dubbingSrtPath.value = srtFile.absolutePath
                    _dubbingOutputPath.value = mp4File.absolutePath
                    showBanner("ویدیو با زیرنویس ویرایش‌شده بازتولید شد.")
                },
                onFailure = {
                    _dubbingStage.value = DubbingStage.FAILED
                    _dubbingError.value = it.localizedMessage
                }
            )
        }
    }

    fun cancelDubbing() {
        dubbingJob?.cancel()
        _dubbingStage.value = DubbingStage.IDLE
        _dubbingProgress.value = 0
        showBanner("فرآیند دوبله لغو شد.")
    }

    // ==================== SAFETY & EMERGENCY ====================

    fun addEmergencyContact(name: String, phone: String, relation: String) {
        if (name.isBlank() || phone.isBlank()) return
        viewModelScope.launch {
            db.emergencyContactDao().upsert(EmergencyContactEntity(name = name, phone = phone, relation = relation))
            showBanner("مخاطب اضطراری ذخیره شد.")
        }
    }

    fun deleteEmergencyContact(id: Long) {
        viewModelScope.launch { db.emergencyContactDao().deleteById(id) }
    }

    fun fetchSafetyLocation() {
        viewModelScope.launch {
            val res = app.safetyManager.fetchCurrentLocation()
            res.fold(
                onSuccess = {
                    _lastGps.value = it
                    showBanner("موقعیت GPS با دقت ${it.accuracyMeters.toInt()} متر دریافت شد.")
                },
                onFailure = { showBanner(it.localizedMessage ?: "خطای GPS") }
            )
        }
    }

    fun toggleSiren() {
        val next = !_sirenActive.value
        _sirenActive.value = next
        app.safetyManager.toggleEmergencySiren(next)
    }

    fun startSafeJourney(minutes: Int) {
        journeyJob?.cancel()
        viewModelScope.launch {
            prefs.setSafeJourney(true, minutes, System.currentTimeMillis())
        }
        _safeJourneyRemainingSec.value = minutes * 60
        journeyJob = viewModelScope.launch {
            while (_safeJourneyRemainingSec.value > 0) {
                delay(1000)
                _safeJourneyRemainingSec.value -= 1
            }
            showBanner("⚠️ زمان سفر امن به پایان رسید! لطفاً رسیدن خود را تایید کنید.")
            app.voiceEngine.speak("زمان سفر امن به پایان رسید. لطفاً وضعیت ایمنی خود را تایید کنید.")
        }
    }

    fun confirmSafeArrival() {
        journeyJob?.cancel()
        _safeJourneyRemainingSec.value = 0
        viewModelScope.launch {
            prefs.setSafeJourney(false, 30, 0L)
            showBanner("✅ رسیدن ایمن شما ثبت و تایمر متوقف شد.")
        }
    }

    fun triggerConfirmedEmergencyAlert() {
        val contacts = emergencyContacts.value
        val primary = contacts.firstOrNull()
        val gps = _lastGps.value
        val locText = gps?.let { "موقعیت من: ${it.googleMapsLink()}" } ?: "موقعیت GPS در دسترس نبود."
        val msg = "هشدار ایمنی از طریق دستیار ${settings.value.assistantName}: لطفاً با من تماس بگیرید. $locText"

        requestSensitiveAction(
            SensitiveActionRequest(
                id = UUID.randomUUID().toString(),
                type = SensitiveActionType.EMERGENCY_ALERT,
                actionDescriptionFa = "ارسال پیام وضعیت اضطراری با موقعیت مکانی",
                actionDescriptionEn = "Send Emergency Alert with GPS Location",
                sharedDataSummary = msg,
                recipient = primary?.let { "${it.name} (${it.phone})" } ?: "مخاطب اضطراری",
                impactNoteFa = "برنامه پیامک برای ارسال دستی و فوری باز می‌شود. بدون این تایید هیچ پیامی ارسال نخواهد شد.",
                impactNoteEn = "Opens SMS composer with your coordinates; nothing is sent silently.",
                onConfirm = {
                    val phone = primary?.phone.orEmpty()
                    val ok = CallAndMessageHelper.openSmsComposer(app, phone, msg)
                    if (ok) "صفحه ارسال هشدار باز شد." else "اپ پیامک روی دستگاه یافت نشد."
                }
            )
        )
    }

    // ==================== SETTINGS, API KEYS & BACKUP ====================

    fun updateAssistantName(name: String) = viewModelScope.launch { prefs.setAssistantName(name) }
    fun updateLanguage(lang: AppLanguage) = viewModelScope.launch { prefs.setLanguage(lang) }
    fun updateSmartMode(mode: SmartMode) = viewModelScope.launch { prefs.setSmartMode(mode) }
    fun updateFontScale(scale: Float) = viewModelScope.launch { prefs.setFontScale(scale) }
    fun updateOfflineForced(forced: Boolean) = viewModelScope.launch { prefs.setOfflineForced(forced) }
    fun updateMemoryEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setMemoryEnabled(enabled) }

    fun updateVoiceSettings(enabled: Boolean, speed: Float, pitch: Float, detailed: Boolean) {
        app.voiceEngine.speechRate = speed
        app.voiceEngine.speechPitch = pitch
        viewModelScope.launch { prefs.setVoiceConfig(enabled, speed, pitch, detailed) }
    }

    fun selectVoice(faVoice: String, enVoice: String) {
        app.voiceEngine.preferredPersianVoice = faVoice
        app.voiceEngine.preferredEnglishVoice = enVoice
        viewModelScope.launch { prefs.setPreferredVoices(faVoice, enVoice) }
    }

    fun previewJarvisVoice(isEnglish: Boolean = false) {
        val sample = if (isEnglish) {
            "Good morning. All systems are operational and ready for your command."
        } else {
            "سلام. من جرویس هستم؛ دستیار هوشمند شما با صدای آرام و حرفه‌ای آماده انجام فرمان‌های شماست."
        }
        app.voiceEngine.speak(sample, if (isEnglish) AppLanguage.EN else AppLanguage.FA)
    }

    fun saveApiConfig(
        activeProvider: AiProviderType,
        geminiEnabled: Boolean,
        geminiModel: String,
        geminiKeyInput: String?,
        openAiEnabled: Boolean,
        openAiBaseUrl: String,
        openAiModel: String,
        openAiKeyInput: String?,
        autoFallback: Boolean,
        monthlyLimitUsd: Double
    ) {
        viewModelScope.launch {
            if (!geminiKeyInput.isNullOrBlank()) {
                app.keyStore.saveSecret(SecureKeyStoreManager.KEY_GEMINI, geminiKeyInput)
            }
            if (!openAiKeyInput.isNullOrBlank()) {
                app.keyStore.saveSecret(SecureKeyStoreManager.KEY_OPENAI, openAiKeyInput)
            }
            prefs.setActiveProvider(activeProvider)
            prefs.setGeminiConfig(geminiEnabled, geminiModel)
            prefs.setOpenAiConfig(openAiEnabled, openAiBaseUrl, openAiModel)
            prefs.setAutoFallback(autoFallback)
            prefs.setMonthlyCostLimit(monthlyLimitUsd)
            showBanner("پیکربندی API با رمزنگاری KeyStore ذخیره شد.")
        }
    }

    fun getMaskedGeminiKey(): String = app.keyStore.maskKey(app.keyStore.resolveGeminiApiKey())
    fun getMaskedOpenAiKey(): String = app.keyStore.maskKey(app.keyStore.resolveOpenAiApiKey())

    fun testGeminiConnection() {
        viewModelScope.launch {
            _apiTestStatus.value = "در حال تست اتصال جمنای..."
            val res = app.geminiClient.testConnection(app.keyStore.resolveGeminiApiKey(), settings.value.geminiModel)
            _apiTestStatus.value = res.fold(onSuccess = { "✅ $it" }, onFailure = { "❌ ${it.localizedMessage}" })
        }
    }

    fun testOpenAiConnection() {
        viewModelScope.launch {
            _apiTestStatus.value = "در حال تست اتصال ارائه‌دهنده دوم..."
            val s = settings.value
            val res = app.openAiClient.testConnection(s.openAiBaseUrl, app.keyStore.resolveOpenAiApiKey(), s.openAiModel)
            _apiTestStatus.value = res.fold(onSuccess = { "✅ $it" }, onFailure = { "❌ ${it.localizedMessage}" })
        }
    }

    fun updateMorningAlarm(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        daysCsv: String,
        snoozeMinutes: Int,
        greeting: String,
        soundUri: String,
        autoBriefing: Boolean,
        fullScreenWake: Boolean,
        includeMovement: Boolean
    ) {
        viewModelScope.launch {
            prefs.setMorningAlarm(
                enabled, hour, minute, daysCsv, snoozeMinutes,
                greeting, soundUri, autoBriefing, fullScreenWake, includeMovement
            )
            if (enabled) {
                val res = app.alarmScheduler.scheduleMorningAlarm(hour, minute, daysCsv)
                res.fold(
                    onSuccess = { showBanner("زنگ بیدارباش روی ساعت %02d:%02d تنظیم شد.".format(hour, minute)) },
                    onFailure = { showBanner("خطا در زمان‌بندی آلارم: ${it.localizedMessage}") }
                )
            } else {
                app.alarmScheduler.cancelMorningAlarm()
                showBanner("زنگ بیدارباش صبحگاهی غیرفعال شد.")
            }
        }
    }

    fun saveHomeAssistantConfig(url: String, tokenInput: String) {
        viewModelScope.launch {
            prefs.setHomeAssistantUrl(url)
            if (tokenInput.isNotBlank()) app.keyStore.saveSecret(SecureKeyStoreManager.KEY_HA_TOKEN, tokenInput)
            val res = app.smartHome.testHomeAssistant(url, app.keyStore.resolveHomeAssistantToken())
            showBanner(res.getOrElse { "❌ ${it.localizedMessage}" })
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val res = app.cloudBackup.exportToUri(uri)
            showBanner(res.getOrElse { "❌ ${it.localizedMessage}" })
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val res = app.cloudBackup.importFromUri(uri)
            showBanner(res.getOrElse { "❌ ${it.localizedMessage}" })
        }
    }

    fun syncCloudEndpointConfirmed(endpoint: String, tokenInput: String) {
        requestSensitiveAction(
            SensitiveActionRequest(
                id = UUID.randomUUID().toString(),
                type = SensitiveActionType.CLOUD_UPLOAD,
                actionDescriptionFa = "ارسال نسخه پشتیبان یادداشت‌ها، کارها و حافظه به سرور ابری",
                actionDescriptionEn = "Upload backup to configured cloud endpoint",
                sharedDataSummary = "یادداشت‌ها، کارها و حافظه‌های تاییدشده",
                recipient = endpoint,
                impactNoteFa = "اطلاعات با تایید صریح شما به آدرس ابری تنظیم‌شده ارسال می‌شود.",
                impactNoteEn = "Uploads local records to your configured cloud endpoint.",
                onConfirm = {
                    if (tokenInput.isNotBlank()) app.keyStore.saveSecret(SecureKeyStoreManager.KEY_CLOUD_TOKEN, tokenInput)
                    val res = app.cloudBackup.uploadBackupToCloudEndpoint(endpoint, app.keyStore.resolveCloudSyncToken())
                    res.fold(
                        onSuccess = { msg ->
                            prefs.setCloudSync(true, endpoint, System.currentTimeMillis())
                            msg
                        },
                        onFailure = { err -> "❌ ${err.localizedMessage}" }
                    )
                }
            )
        )
    }

    fun resetAllDataConfirmed() {
        requestSensitiveAction(
            SensitiveActionRequest(
                id = UUID.randomUUID().toString(),
                type = SensitiveActionType.DELETE_ALL_DATA,
                actionDescriptionFa = "بازنشانی کامل برنامه و پاک کردن کلیدهای API و پایگاه داده",
                actionDescriptionEn = "Full reset: wipe database, keys, and settings",
                sharedDataSummary = "تمام داده‌های محلی و تنظیمات",
                recipient = "حافظه دستگاه",
                impactNoteFa = "این عملیات غیرقابل بازگشت است.",
                impactNoteEn = "This action cannot be undone.",
                onConfirm = {
                    app.keyStore.clearAllSecrets()
                    prefs.resetAll()
                    db.chatDao().clearAllMessages()
                    db.memoryDao().deleteAll()
                    "تمامی داده‌ها و تنظیمات بازنشانی شدند."
                }
            )
        )
    }

    fun isNotificationListenerEnabled(): Boolean = JarvisNotificationListenerService.isPermissionGranted(app)
    fun openTtsInstallSettings() = app.voiceEngine.openInstallTtsDataIntent()
    fun updateWeatherCity(city: String) {
        viewModelScope.launch {
            prefs.setWeatherCity(city)
            refreshWeather()
        }
    }
    fun updateEmergencyMedicalId(text: String) {
        viewModelScope.launch {
            prefs.setEmergencyMedicalId(text)
            showBanner("کارت شناسایی پزشکی اضطراری ذخیره شد.")
        }
    }
}
