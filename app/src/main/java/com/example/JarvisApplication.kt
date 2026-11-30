package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.ai.JarvisAiBrain
import com.example.data.ai.JarvisToolExecutor
import com.example.data.ai.OfflineFallbackEngine
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisPreferencesRepository
import com.example.data.local.RoutineEntity
import com.example.data.local.SecureKeyStoreManager
import com.example.data.remote.CloudBackupRepository
import com.example.data.remote.GeminiApiClient
import com.example.data.remote.NewsRepository
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.remote.SmartHomeRepository
import com.example.data.remote.WeatherAndFinanceRepository
import com.example.data.remote.WebSearchRepository
import com.example.service.alarm.MorningAlarmScheduler
import com.example.service.device.DeviceControlManager
import com.example.service.device.DocumentReader
import com.example.service.media.AudioRecorderManager
import com.example.service.media.VideoDubbingEngine
import com.example.service.safety.SafetyLocationManager
import com.example.service.voice.JarvisSpeechInputManager
import com.example.service.voice.JarvisVoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class JarvisApplication : Application() {

    lateinit var database: JarvisDatabase
        private set
    lateinit var preferences: JarvisPreferencesRepository
        private set
    lateinit var keyStore: SecureKeyStoreManager
        private set
    lateinit var voiceEngine: JarvisVoiceEngine
        private set
    lateinit var speechInput: JarvisSpeechInputManager
        private set
    lateinit var deviceControl: DeviceControlManager
        private set
    lateinit var documentReader: DocumentReader
        private set
    lateinit var alarmScheduler: MorningAlarmScheduler
        private set
    lateinit var webSearch: WebSearchRepository
        private set
    lateinit var newsRepository: NewsRepository
        private set
    lateinit var weatherFinance: WeatherAndFinanceRepository
        private set
    lateinit var smartHome: SmartHomeRepository
        private set
    lateinit var cloudBackup: CloudBackupRepository
        private set
    lateinit var audioRecorder: AudioRecorderManager
        private set
    lateinit var videoDubbing: VideoDubbingEngine
        private set
    lateinit var safetyManager: SafetyLocationManager
        private set
    lateinit var geminiClient: GeminiApiClient
        private set
    lateinit var openAiClient: OpenAiCompatibleClient
        private set
    lateinit var aiBrain: JarvisAiBrain
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()

        database = JarvisDatabase.getInstance(this)
        preferences = JarvisPreferencesRepository(this)
        keyStore = SecureKeyStoreManager(this)
        voiceEngine = JarvisVoiceEngine(this)
        speechInput = JarvisSpeechInputManager(this)
        deviceControl = DeviceControlManager(this)
        documentReader = DocumentReader(this)
        alarmScheduler = MorningAlarmScheduler(this)
        webSearch = WebSearchRepository()
        newsRepository = NewsRepository()
        weatherFinance = WeatherAndFinanceRepository()
        smartHome = SmartHomeRepository()
        cloudBackup = CloudBackupRepository(this, database)
        audioRecorder = AudioRecorderManager(this)
        geminiClient = GeminiApiClient()
        openAiClient = OpenAiCompatibleClient()
        videoDubbing = VideoDubbingEngine(this, geminiClient, voiceEngine)
        safetyManager = SafetyLocationManager(this)

        val toolExecutor = JarvisToolExecutor(
            context = this,
            db = database,
            deviceControl = deviceControl,
            webSearch = webSearch,
            newsRepo = newsRepository,
            weatherFinanceRepo = weatherFinance,
            alarmScheduler = alarmScheduler
        )
        val offlineEngine = OfflineFallbackEngine(database, deviceControl)
        aiBrain = JarvisAiBrain(
            db = database,
            keyStore = keyStore,
            geminiClient = geminiClient,
            openAiClient = openAiClient,
            toolExecutor = toolExecutor,
            offlineEngine = offlineEngine,
            deviceControl = deviceControl
        )

        // Seed default morning & evening routines if empty + apply persisted voice config
        CoroutineScope(Dispatchers.IO).launch {
            val existingRoutines = database.routineDao().observeRoutines().first()
            if (existingRoutines.isEmpty()) {
                database.routineDao().upsertRoutine(
                    RoutineEntity(
                        name = "روتین بیدارباش صبحگاهی ۵:۰۰",
                        scheduleType = "MORNING",
                        triggerPhrase = "شروع روز",
                        timeHour = 5,
                        timeMinute = 0,
                        stepsPipeSeparated = "احوالپرسی جرویس|وضعیت آب‌وهوا|وظایف و یادآورهای امروز|خلاصه اخبار|پیشنهاد نرمش سبک",
                        isEnabled = true
                    )
                )
                database.routineDao().upsertRoutine(
                    RoutineEntity(
                        name = "جمع‌بندی شبانه",
                        scheduleType = "EVENING",
                        triggerPhrase = "گزارش شب",
                        timeHour = 22,
                        timeMinute = 0,
                        stepsPipeSeparated = "مرور کارهای انجام‌شده|تنظیم آلارم فردا|حالت خواب آرام",
                        isEnabled = false
                    )
                )
            }
            val s = preferences.settingsFlow.first()
            voiceEngine.speechRate = s.voiceSpeed
            voiceEngine.speechPitch = s.voicePitch
            voiceEngine.preferredPersianVoice = s.preferredPersianVoiceName
            voiceEngine.preferredEnglishVoice = s.preferredEnglishVoiceName
            if (s.alarmEnabled) {
                alarmScheduler.scheduleMorningAlarm(s.alarmHour, s.alarmMinute, s.alarmRepeatDaysCsv)
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_WAKE_SERVICE,
                getString(R.string.wake_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ),
            NotificationChannel(
                CHANNEL_ALARM,
                getString(R.string.alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_REMINDERS,
                getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ),
            NotificationChannel(
                CHANNEL_SAFETY,
                getString(R.string.safety_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }

    companion object {
        const val CHANNEL_WAKE_SERVICE = "jarvis_wake_service"
        const val CHANNEL_ALARM = "jarvis_morning_alarm"
        const val CHANNEL_REMINDERS = "jarvis_reminders"
        const val CHANNEL_SAFETY = "jarvis_safety"
    }
}
