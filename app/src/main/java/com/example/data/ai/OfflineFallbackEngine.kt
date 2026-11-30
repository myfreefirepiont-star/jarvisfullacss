package com.example.data.ai

import com.example.data.local.JarvisDatabase
import com.example.data.local.NoteEntity
import com.example.data.local.TaskEntity
import com.example.domain.AppLanguage
import com.example.domain.LanguageHelper
import com.example.domain.MathEvaluator
import com.example.service.device.DeviceControlManager

/**
 * Genuine on-device deterministic assistant when Offline Mode is active or no cloud API key is configured.
 * Never claims to be full generative cloud AI when offline.
 */
class OfflineFallbackEngine(
    private val db: JarvisDatabase,
    private val deviceControl: DeviceControlManager
) {
    suspend fun handleLocalCommand(
        userText: String,
        assistantName: String,
        reasonNote: String
    ): String {
        val lower = userText.lowercase().trim()
        val lang = LanguageHelper.detectLanguage(userText)

        // 1) Quick Note (explicit prefix always takes precedence)
        if (lower.startsWith("یادداشت:") || lower.startsWith("یادداشت کن") || lower.startsWith("note:")) {
            val body = userText
                .replace("یادداشت:", "", ignoreCase = true)
                .replace("یادداشت کن", "", ignoreCase = true)
                .replace("note:", "", ignoreCase = true)
                .trim()
            if (body.isNotBlank()) {
                db.noteDao().upsert(NoteEntity(title = body.take(36), content = body, category = "آفلاین"))
                return "✅ [ذخیره محلی] یادداشت جدید با موفقیت در حافظه دستگاه ذخیره شد."
            }
        }

        // 2) Quick Task (explicit prefix always takes precedence)
        if (lower.startsWith("وظیفه:") || lower.startsWith("کار:") || lower.startsWith("task:")) {
            val body = userText
                .replace("وظیفه:", "", ignoreCase = true)
                .replace("کار:", "", ignoreCase = true)
                .replace("task:", "", ignoreCase = true)
                .trim()
            if (body.isNotBlank()) {
                db.taskDao().upsert(TaskEntity(title = body))
                return "✅ [ذخیره محلی] وظیفه جدید در لیست کارهای شما ثبت شد."
            }
        }

        // 3) Math expression check
        val mathCandidate = userText.replace("حساب کن", "").replace("calculate", "").trim()
        if (mathCandidate.any { it in '0'..'9' } && mathCandidate.any { it in listOf('+', '-', '*', '/', '^', '×', '÷') }) {
            val mathRes = MathEvaluator.evaluate(mathCandidate)
            if (mathRes.isSuccess) {
                val value = mathRes.getOrThrow()
                val formatted = if (value % 1.0 == 0.0) value.toLong().toString() else String.format("%.4f", value)
                return if (lang == AppLanguage.FA) {
                    "🧮 [موتور محلی آفلاین] نتیجه محاسبه: ${LanguageHelper.toPersianDigits(formatted)}"
                } else {
                    "🧮 [Local Offline Engine] Result: $formatted"
                }
            }
        }

        // 4) Flashlight
        if (lower.contains("چراغ قوه") || lower.contains("flashlight") || lower.contains("torch")) {
            val turnOn = lower.contains("روشن") || lower.contains("on") || (!lower.contains("خاموش") && !lower.contains("off"))
            val res = deviceControl.setFlashlight(turnOn)
            return "[ابزار محلی] ${res.getOrElse { it.localizedMessage ?: "خطا" }}"
        }

        // 5) Device status
        if (lower.contains("باتری") || lower.contains("حافظه") || lower.contains("وضعیت گوشی") || lower.contains("battery") || lower.contains("status")) {
            val t = deviceControl.getTelemetry()
            return if (lang == AppLanguage.FA) {
                "📡 [ابزار محلی] باتری: ${LanguageHelper.toPersianDigits("${t.batteryPercent}")}٪ | شبکه: ${t.networkTypeFa} | فضای آزاد: ${String.format("%.1f", t.freeStorageGb)} گیگابایت | رم آزاد: ${t.availableRamMb} مگابایت"
            } else {
                "📡 [Local] Battery: ${t.batteryPercent}% | Network: ${t.networkTypeEn} | Free Storage: ${String.format("%.1f", t.freeStorageGb)} GB"
            }
        }

        // 6) Date & Time
        if (lower.contains("ساعت") || lower.contains("تاریخ") || lower.contains("time") || lower.contains("date")) {
            val dateFa = LanguageHelper.formatJalaliDate()
            val timeFa = LanguageHelper.formatTime(isPersian = lang == AppLanguage.FA)
            return if (lang == AppLanguage.FA) {
                "🕒 [ابزار محلی] امروز $dateFa — ساعت $timeFa"
            } else {
                "🕒 [Local] Current time: $timeFa"
            }
        }

        // 7) Launch app
        if (lower.startsWith("باز کن ") || lower.startsWith("اجرا کن ") || lower.startsWith("open ")) {
            val target = userText
                .replace("باز کن", "", ignoreCase = true)
                .replace("اجرا کن", "", ignoreCase = true)
                .replace("open", "", ignoreCase = true)
                .trim()
            val res = deviceControl.launchAppByNameOrPackage(target)
            return "[ابزار محلی] ${res.getOrElse { it.localizedMessage ?: "برنامه یافت نشد" }}"
        }

        val openTasks = db.taskDao().getOpenTasksOnce().size
        return if (lang == AppLanguage.FA) {
            "⚠️ $assistantName در حالت آفلاین/محدود است ($reasonNote).\n" +
                "مدل هوش مصنوعی ابری برای پاسخ تولیدی در دسترس نیست، اما ابزارهای محلی فعال‌اند (مثلاً: «باتری چنده؟»، «ساعت چنده؟»، «چراغ قوه روشن»، «یادداشت: ...»، «وظیفه: ...»، «25*4+10»، یا «باز کن <نام برنامه>»). " +
                "تعداد کارهای باز فعلی شما: ${LanguageHelper.toPersianDigits(openTasks.toString())}."
        } else {
            "⚠️ $assistantName is in Offline/Fallback mode ($reasonNote). Local tools remain active (battery, time, flashlight, math, notes, tasks, open app)."
        }
    }
}
