package com.example.ui.wake

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.JarvisApplication
import com.example.R
import com.example.domain.AppLanguage
import com.example.domain.LanguageHelper
import com.example.domain.NewsTopic
import com.example.service.alarm.MorningAlarmReceiver
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Full-screen futuristic J.A.R.V.I.S. Morning Wake-Up Experience.
 * Launches over lock screen when alarm triggers, plays alarm sound + masculine Persian greeting,
 * animates circular holographic core & sunrise, and handles interactive voice commands
 * ("جارویس، بیدارم", "پنج دقیقه دیگه", "امروز برنامهم چیه؟", "خبرهای امروز رو بگو", "برنامه تمرین امروز رو بگو").
 */
class WakeUpActivity : ComponentActivity() {

    private var alarmPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenDisplay()

        val app = application as JarvisApplication

        setContent {
            val settings by app.preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = com.example.data.local.JarvisSettingsState())
            val isSpeaking by app.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
            val amplitude by app.voiceEngine.speechAmplitude.collectAsStateWithLifecycle()
            val isListening by app.speechInput.isListening.collectAsStateWithLifecycle()

            val scope = rememberCoroutineScope()
            var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
            var snoozedSecondsLeft by remember { mutableIntStateOf(0) }
            var briefingText by remember { mutableStateOf("") }
            var sunriseProgress by remember { mutableFloatStateOf(0.15f) }
            val animatedSunrise by animateFloatAsState(
                targetValue = sunriseProgress,
                animationSpec = tween(2600),
                label = "sunrise"
            )

            LaunchedEffect(Unit) {
                sunriseProgress = 0.85f
                startAlarmAudio(settings.alarmSoundUri)
                delay(1200)
                if (settings.voiceEnabled) {
                    app.voiceEngine.speak(settings.alarmGreeting, AppLanguage.FA)
                }
                if (settings.alarmAutoBriefing) {
                    briefingText = buildMorningBriefing(app, settings.weatherCity, settings.alarmIncludeMovement)
                }
            }

            LaunchedEffect(Unit) {
                while (true) {
                    nowMillis = System.currentTimeMillis()
                    if (snoozedSecondsLeft > 0) snoozedSecondsLeft--
                    delay(1000)
                }
            }

            JarvisTheme(isRtl = true, fontScale = settings.fontScale) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_morning_sunrise_1796055740685),
                        contentDescription = "پس‌زمینه طلوع آینده‌نگرانه صبح",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(0.45f + animatedSunrise * 0.3f)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        ObsidianBlack.copy(alpha = 0.82f),
                                        DeepRoyalPurple.copy(alpha = 0.45f),
                                        ObsidianBlack.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        JarvisStatusPill(
                            text = "${settings.assistantName} — بیدارباش هوشمند صبحگاهی",
                            color = CyberGold,
                            icon = Icons.Default.WbSunny
                        )

                        Text(
                            text = LanguageHelper.formatTime(nowMillis, isPersian = true),
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 58.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TextPrimary
                        )
                        Text(
                            text = LanguageHelper.formatJalaliDate(nowMillis),
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonPurple
                        )

                        JarvisHolographicCore(
                            isActive = isListening,
                            isSpeaking = isSpeaking,
                            amplitude = amplitude,
                            size = 180.dp,
                            primaryGlow = NeonPurple,
                            secondaryGlow = if (isSpeaking) HolographicCyan else CyberGold,
                            onClick = {
                                handleWakeVoiceCommand(app, settings.weatherCity, settings.alarmSnoozeMinutes,
                                    onSnooze = {
                                        stopAlarmAudio()
                                        app.alarmScheduler.scheduleSnooze(settings.alarmSnoozeMinutes)
                                        snoozedSecondsLeft = settings.alarmSnoozeMinutes * 60
                                    },
                                    onDismiss = { dismissWakeScreen(app) },
                                    onBriefingUpdate = { briefingText = it }
                                )
                            }
                        )

                        JarvisGlassCard(
                            borderColor = NeonPurple.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = settings.alarmGreeting,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (snoozedSecondsLeft > 0) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "چرت (Snooze) فعال: ${LanguageHelper.toPersianDigits("${snoozedSecondsLeft / 60}:${(snoozedSecondsLeft % 60).toString().padStart(2, '0')}")}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = CyberGold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (briefingText.isNotBlank()) {
                            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "گزارش صبحگاهی امروز",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = HolographicCyan
                                )
                                Spacer(Modifier.height(6.dp))
                                JarvisBidiText(text = briefingText, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        // Voice Interaction Button
                        JarvisPrimaryButton(
                            text = if (isListening) "در حال شنیدن دستور شما..." else "پاسخ صوتی («بیدارم»، «پنج دقیقه دیگه»، «برنامه امروز»)",
                            icon = Icons.Default.Mic,
                            accentColor = HolographicCyan.copy(alpha = 0.85f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wake_voice_button"),
                            onClick = {
                                handleWakeVoiceCommand(app, settings.weatherCity, settings.alarmSnoozeMinutes,
                                    onSnooze = {
                                        stopAlarmAudio()
                                        app.alarmScheduler.scheduleSnooze(settings.alarmSnoozeMinutes)
                                        snoozedSecondsLeft = settings.alarmSnoozeMinutes * 60
                                    },
                                    onDismiss = { dismissWakeScreen(app) },
                                    onBriefingUpdate = { briefingText = it }
                                )
                            }
                        )

                        // Large Snooze & Stop Alarm Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    stopAlarmAudio()
                                    app.voiceEngine.stop()
                                    app.alarmScheduler.scheduleSnooze(settings.alarmSnoozeMinutes)
                                    snoozedSecondsLeft = settings.alarmSnoozeMinutes * 60
                                    app.voiceEngine.speak("باشه، ${settings.alarmSnoozeMinutes} دقیقه دیگه دوباره بیدارت می‌کنم.", AppLanguage.FA)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .testTag("wake_snooze_button"),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.5.dp, CyberGold)
                            ) {
                                Icon(Icons.Default.Snooze, contentDescription = null, tint = CyberGold)
                                Spacer(Modifier.width(6.dp))
                                Text("چرت ${LanguageHelper.toPersianDigits(settings.alarmSnoozeMinutes.toString())} دقیقه", color = CyberGold)
                            }

                            Button(
                                onClick = {
                                    scope.launch {
                                        stopAlarmAudio()
                                        if (settings.alarmAutoBriefing && briefingText.isNotBlank()) {
                                            app.voiceEngine.speak(briefingText, AppLanguage.FA)
                                        }
                                        dismissWakeScreen(app)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .testTag("wake_dismiss_button"),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                            ) {
                                Icon(Icons.Default.AlarmOff, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("توقف زنگ و شروع روز")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleWakeVoiceCommand(
        app: JarvisApplication,
        city: String,
        snoozeMins: Int,
        onSnooze: () -> Unit,
        onDismiss: () -> Unit,
        onBriefingUpdate: (String) -> Unit
    ) {
        stopAlarmAudio()
        app.voiceEngine.stop()
        app.speechInput.startListening(AppLanguage.FA) { spoken ->
            val lower = spoken.lowercase()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                when {
                    lower.contains("بیدارم") || lower.contains("خاموش") || lower.contains("awake") || lower.contains("stop") -> {
                        app.voiceEngine.speak("عالی! روز بسیار خوبی داشته باشی.", AppLanguage.FA)
                        delay(1500)
                        onDismiss()
                    }
                    lower.contains("پنج دقیقه") || lower.contains("چرت") || lower.contains("snooze") -> {
                        onSnooze()
                        app.voiceEngine.speak("زنگ برای $snoozeMins دقیقه دیگر تنظیم شد.", AppLanguage.FA)
                    }
                    lower.contains("خبر") || lower.contains("news") -> {
                        val news = app.newsRepository.fetchTopic(NewsTopic.PERSIAN_WORLD).getOrNull().orEmpty()
                        val txt = if (news.isNotEmpty()) {
                            "تیتر خبرهای امروز:\n" + news.take(3).joinToString("\n") { "• ${it.title}" }
                        } else {
                            "اتصال اینترنت برای دریافت خبرهای زنده برقرار نیست."
                        }
                        onBriefingUpdate(txt)
                        app.voiceEngine.speak(txt, AppLanguage.FA)
                    }
                    lower.contains("تمرین") || lower.contains("ورزش") || lower.contains("workout") -> {
                        val move = "پیشنهاد حرکت سبک صبحگاهی: ۲ دقیقه کشش گردن و شانه، ۱۰ حرکت کشش گربه-گاو و تنفس عمیق ۴ ثانیه‌ای. هر زمان خسته بودید می‌توانید استراحت کنید."
                        onBriefingUpdate(move)
                        app.voiceEngine.speak(move, AppLanguage.FA)
                    }
                    else -> {
                        val brief = buildMorningBriefing(app, city, includeMovement = true)
                        onBriefingUpdate(brief)
                        app.voiceEngine.speak(brief, AppLanguage.FA)
                    }
                }
            }
        }
    }

    private suspend fun buildMorningBriefing(app: JarvisApplication, city: String, includeMovement: Boolean): String {
        val tasks = app.database.taskDao().getOpenTasksOnce().take(4)
        val events = app.safetyManager.readTodayCalendarEvents()
        val weather = app.weatherFinance.fetchWeatherByCity(city).getOrNull()
        return buildString {
            if (weather != null) {
                appendLine("🌤️ آب‌وهوای ${weather.city}: ${weather.temperatureC}°C (${weather.descriptionFa})")
            }
            if (events.isNotEmpty()) {
                appendLine("📅 رویدادهای تقویم امروز:")
                events.forEach { appendLine("• $it") }
            }
            if (tasks.isNotEmpty()) {
                appendLine("✅ وظایف باز امروز:")
                tasks.forEach { appendLine("• ${it.title}") }
            } else {
                appendLine("✅ وظیفه بازی برای امروز ثبت نشده است.")
            }
            appendLine("✨ پیام انگیزشی: گام‌های کوچک و پیوسته امروز، موفقیت بزرگ فردا را می‌سازند.")
            if (includeMovement) {
                appendLine("🧘 نرمش اختیاری: ۳ دقیقه کشش ملایم ستون فقرات و تنفس عمیق.")
            }
        }
    }

    private fun startAlarmAudio(customUriStr: String) {
        stopAlarmAudio()
        val uri = if (customUriStr.isNotBlank()) Uri.parse(customUriStr) else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
        runCatching {
            alarmPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@WakeUpActivity, uri)
                isLooping = true
                setVolume(0.55f, 0.55f)
                prepare()
                start()
            }
        }
    }

    private fun stopAlarmAudio() {
        runCatching {
            alarmPlayer?.stop()
            alarmPlayer?.release()
        }
        alarmPlayer = null
    }

    private fun dismissWakeScreen(app: JarvisApplication) {
        stopAlarmAudio()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(MorningAlarmReceiver.ALARM_NOTIF_ID)
        finish()
    }

    private fun configureLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }

    override fun onDestroy() {
        stopAlarmAudio()
        super.onDestroy()
    }
}
