package com.example.service.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.JarvisApplication
import com.example.R
import com.example.data.local.JarvisPreferencesRepository
import com.example.ui.wake.WakeUpActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MorningAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val isSnooze = intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = JarvisPreferencesRepository(context)
                val settings = prefs.settingsFlow.first()

                // Re-schedule next occurrence if repeating and not a snooze
                if (!isSnooze && settings.alarmEnabled) {
                    MorningAlarmScheduler(context).scheduleMorningAlarm(
                        settings.alarmHour,
                        settings.alarmMinute,
                        settings.alarmRepeatDaysCsv
                    )
                }

                val wakeIntent = Intent(context, WakeUpActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
                val fullScreenPi = PendingIntent.getActivity(
                    context,
                    7001,
                    wakeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val notif = NotificationCompat.Builder(context, JarvisApplication.CHANNEL_ALARM)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("${settings.assistantName} — بیدارباش صبحگاهی")
                    .setContentText(settings.alarmGreeting)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setFullScreenIntent(fullScreenPi, true)
                    .setContentIntent(fullScreenPi)
                    .setAutoCancel(true)
                    .build()
                nm.notify(ALARM_NOTIF_ID, notif)

                if (settings.alarmFullScreenWake) {
                    runCatching { context.startActivity(wakeIntent) }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val ALARM_NOTIF_ID = 7701
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_REMINDER_ID, 0L)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "یادآور جرویس"
        val message = intent.getStringExtra(EXTRA_MESSAGE) ?: ""
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(context, JarvisApplication.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(8000 + id.toInt(), notif)
    }

    companion object {
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_TITLE = "reminder_title"
        const val EXTRA_MESSAGE = "reminder_message"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = JarvisPreferencesRepository(context)
                val s = prefs.settingsFlow.first()
                val scheduler = MorningAlarmScheduler(context)
                if (s.alarmEnabled) {
                    scheduler.scheduleMorningAlarm(s.alarmHour, s.alarmMinute, s.alarmRepeatDaysCsv)
                }
                val db = com.example.data.local.JarvisDatabase.getInstance(context)
                val now = System.currentTimeMillis()
                db.reminderDao().getEnabledOnce().forEach { r ->
                    if (r.triggerAtMillis > now) {
                        scheduler.scheduleReminder(r.id, r.title, r.message, r.triggerAtMillis)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
