package com.example.service.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.JarvisApplication
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object WakeWordDetector {
    private val phrases = listOf(
        "hey jarvis",
        "jarvis",
        "هی جارویس",
        "جارویس",
        "هی جرویس",
        "جرویس",
        "های جارویس"
    )

    fun containsWakePhrase(transcript: String): Boolean {
        val norm = transcript.lowercase().trim()
        return phrases.any { norm.contains(it) }
    }

    fun stripWakePhrase(transcript: String): String {
        var res = transcript.trim()
        phrases.forEach { p ->
            res = res.replace(p, "", ignoreCase = true)
        }
        return res.trim(' ', ',', '،', ':', '.')
    }
}

object WakeWordStateBus {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _statusMessage = MutableStateFlow("سرویس Wake-Word خاموش است")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _lastDetectedPhrase = MutableStateFlow<String?>(null)
    val lastDetectedPhrase: StateFlow<String?> = _lastDetectedPhrase.asStateFlow()

    fun update(running: Boolean, message: String, detected: String? = null) {
        _isRunning.value = running
        _statusMessage.value = message
        if (detected != null) _lastDetectedPhrase.value = detected
    }
}

/**
 * Foreground Service for background/outside-app "Hey Jarvis" / "هی جارویس" wake-word listening.
 * Uses Android's legitimate foregroundServiceType="microphone" with persistent status notification,
 * clear privacy stop control, and honest handling of Android OS background mic/activity restrictions.
 */
class JarvisWakeWordService : Service() {

    private var recognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isStopped = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            WakeWordStateBus.update(false, "مجوز میکروفون برای سرویس Wake-Word داده نشده است.")
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildNotification("گوش‌به‌زنگ برای «هی جارویس / Hey Jarvis» فعال است")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        isStopped = false
        WakeWordStateBus.update(true, "سرویس گوش‌به‌زنگ در پس‌زمینه فعال است (بدون آپلود صوت پیوسته)")
        startListenCycle()
        return START_STICKY
    }

    private fun startListenCycle() {
        if (isStopped) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            WakeWordStateBus.update(
                false,
                "تشخیص گفتار پیوسته روی این دستگاه موجود نیست؛ از کاشی سریع نوار اعلان یا ویجت صفحه اصلی استفاده کنید."
            )
            stopSelf()
            return
        }

        handler.post {
            runCatching { recognizer?.destroy() }
            recognizer = SpeechRecognizer.createSpeechRecognizer(applicationContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        if (!isStopped) {
                            val delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500L else 850L
                            handler.postDelayed({ startListenCycle() }, delayMs)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val matched = list.firstOrNull { WakeWordDetector.containsWakePhrase(it) }
                        if (matched != null) {
                            onWakeDetected(matched)
                        } else if (!isStopped) {
                            handler.postDelayed({ startListenCycle() }, 400L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val matched = list.firstOrNull { WakeWordDetector.containsWakePhrase(it) }
                        if (matched != null) {
                            onWakeDetected(matched)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            runCatching { recognizer?.startListening(intent) }.onFailure {
                WakeWordStateBus.update(false, "محدودیت سیستم در دسترسی میکروفون پس‌زمینه: ${it.localizedMessage}")
            }
        }
    }

    private fun onWakeDetected(matchedPhrase: String) {
        WakeWordStateBus.update(true, "عبارت بیدارباش تشخیص داده شد: $matchedPhrase", matchedPhrase)
        val remainder = WakeWordDetector.stripWakePhrase(matchedPhrase)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_START_VOICE, true)
            if (remainder.isNotBlank()) putExtra(MainActivity.EXTRA_VOICE_PROMPT, remainder)
        }
        val pi = PendingIntent.getActivity(
            this,
            901,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Post high-priority wake notification & attempt launch (respects Android 10+ BAL rules)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val wakeNotif = NotificationCompat.Builder(this, JarvisApplication.CHANNEL_WAKE_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("J.A.R.V.I.S. آماده دستور شماست")
            .setContentText("عبارت «$matchedPhrase» تشخیص داده شد. برای پاسخ ضربه بزنید.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID + 1, wakeNotif)
        runCatching { startActivity(launchIntent) }

        if (!isStopped) {
            handler.postDelayed({ startListenCycle() }, 2500L)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_START_VOICE, true)
        }
        val openPi = PendingIntent.getActivity(this, 1, openIntent, PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(this, JarvisWakeWordService::class.java).apply { action = ACTION_STOP }
        val stopPi = PendingIntent.getService(this, 2, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, JarvisApplication.CHANNEL_WAKE_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("J.A.R.V.I.S. — میکروفون پس‌زمینه")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(0, "توقف میکروفون", stopPi)
            .build()
    }

    private fun stopSelfSafely() {
        isStopped = true
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.destroy() }
        recognizer = null
        WakeWordStateBus.update(false, "سرویس Wake-Word متوقف شد")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isStopped = true
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.destroy() }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.action.STOP_WAKE_WORD"
        const val NOTIF_ID = 4101

        fun start(context: Context) {
            val intent = Intent(context, JarvisWakeWordService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, JarvisWakeWordService::class.java))
            WakeWordStateBus.update(false, "سرویس Wake-Word غیرفعال شد")
        }
    }
}
