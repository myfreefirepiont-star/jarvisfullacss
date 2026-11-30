package com.example.service.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import java.util.Calendar

class MorningAlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleMorningAlarm(hour: Int, minute: Int, repeatDaysCsv: String): Result<Long> {
        val allowedDays = repeatDaysCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now.timeInMillis) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        if (allowedDays.isNotEmpty()) {
            var guard = 0
            while (!allowedDays.contains(target.get(Calendar.DAY_OF_WEEK)) && guard < 8) {
                target.add(Calendar.DAY_OF_YEAR, 1)
                guard++
            }
        }
        return scheduleExactAt(target.timeInMillis, isSnooze = false)
    }

    fun scheduleSnooze(snoozeMinutes: Int): Result<Long> {
        val triggerAt = System.currentTimeMillis() + (snoozeMinutes.coerceAtLeast(1) * 60_000L)
        return scheduleExactAt(triggerAt, isSnooze = true)
    }

    private fun scheduleExactAt(triggerAtMillis: Long, isSnooze: Boolean): Result<Long> {
        val intent = Intent(context, MorningAlarmReceiver::class.java).apply {
            putExtra(MorningAlarmReceiver.EXTRA_IS_SNOOZE, isSnooze)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            MORNING_ALARM_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            MORNING_ALARM_REQ_CODE + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return try {
            // AlarmClock works reliably when app is closed and wakes Doze on Android
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            alarmManager.setAlarmClock(info, pi)
            Result.success(triggerAtMillis)
        } catch (se: SecurityException) {
            // Fallback if exact alarm permission revoked on Android 14+
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
                Result.success(triggerAtMillis)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    fun cancelMorningAlarm() {
        val intent = Intent(context, MorningAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            MORNING_ALARM_REQ_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleReminder(reminderId: Long, title: String, message: String, triggerAtMillis: Long): Boolean {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderReceiver.EXTRA_TITLE, title)
            putExtra(ReminderReceiver.EXTRA_MESSAGE, message)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            (REMINDER_BASE_REQ + reminderId).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
            true
        } catch (_: Exception) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            true
        }
    }

    fun cancelReminder(reminderId: Long) {
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            (REMINDER_BASE_REQ + reminderId).toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    companion object {
        private const val MORNING_ALARM_REQ_CODE = 5001
        private const val REMINDER_BASE_REQ = 6000L
    }
}
