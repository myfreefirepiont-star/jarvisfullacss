package com.example.domain

import java.util.Calendar
import java.util.Locale

enum class AppLanguage(val code: String) {
    FA("fa"),
    EN("en"),
    AUTO("auto")
}

enum class SmartMode(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val descriptionFa: String,
    val descriptionEn: String,
    val systemBehaviorPrompt: String
) {
    NORMAL(
        "normal", "حالت عادی", "Normal Mode",
        "تعادل کامل بین گفتگو، ابزارها و پاسخ‌های سریع",
        "Balanced assistant mode with full tool access",
        "Operate as a calm, sharp, proactive personal assistant."
    ),
    VISION(
        "vision", "حالت بینایی", "Vision Mode",
        "اولویت تحلیل تصویر، دوربین و OCR دقیق فارسی/انگلیسی",
        "Prioritize visual inspection, scene analysis, and Persian/English OCR",
        "Focus heavily on visual clarity, OCR precision, spatial details, and honest uncertainty reporting."
    ),
    STUDY(
        "study", "حالت مطالعه", "Study Mode",
        "توضیحات آموزشی گام‌به‌گام، خلاصه‌سازی و فلش‌کارت",
        "Step-by-step tutoring, structured summaries, and study retention",
        "Explain concepts clearly step-by-step, quiz lightly when helpful, and structure summaries."
    ),
    DEVELOPER(
        "developer", "حالت برنامه‌نویسی", "Developer Mode",
        "دقت فنی بالا، دیباگ کد، معماری نرم‌افزار و جزئیات دقیق",
        "High technical precision, architecture, code review, and terminal/API reasoning",
        "Provide concise, technically rigorous software engineering answers, clean code, and exact diagnostics."
    ),
    SECURITY(
        "security", "حالت امنیتی", "Security Mode",
        "حداکثر حریم خصوصی، تایید سخت‌گیرانه و عدم ذخیره حافظه خودکار",
        "Strict privacy mode: minimize stored context and require explicit confirmation",
        "Prioritize security hygiene, privacy preservation, threat checks, and never suggest storing secrets."
    ),
    OFFLINE(
        "offline", "حالت آفلاین", "Offline Mode",
        "استفاده صرف از ابزارهای محلی دستگاه بدون ارسال داده به اینترنت",
        "Local-only device tools without external network calls",
        "Only use local device capabilities. Never claim live web or cloud results."
    ),
    FOCUS(
        "focus", "حالت تمرکز", "Focus Mode",
        "پاسخ‌های کوتاه، مدیریت وظایف و کاهش حواس‌پرتی",
        "Ultra-concise responses and distraction-free task execution",
        "Be ultra-brief, direct, and prioritize active tasks and focus blocks."
    ),
    GAMING(
        "gaming", "حالت بازی", "Gaming Mode",
        "پاسخ‌های سریع، کنترل صدا/اجرای بازی‌ها و خواندن کوتاه اعلان‌ها",
        "Fast voice-friendly tips, game launching, and brief notification alerts",
        "Keep answers short and hands-free friendly so the user isn't interrupted during gameplay."
    ),
    DRIVING(
        "driving", "حالت رانندگی", "Driving Mode",
        "خروجی صوتی اولویت‌دار، جملات کوتاه، ایمنی و سفر امن",
        "Voice-first brief responses, hands-free safety, and journey checks",
        "Keep responses short, safe for listening while driving, and prioritize voice readability without visual clutter."
    ),
    SLEEP(
        "sleep", "حالت خواب", "Sleep Mode",
        "لحن آرام‌تر، آماده زنگ بیدارباش صبح و کمترین اعلان",
        "Calm low-stimulus tone, morning alarm readiness, and quiet hours",
        "Keep tone calm and gentle, summarize only urgent matters, and prepare morning schedule."
    );

    companion object {
        fun fromId(id: String?): SmartMode = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

enum class AiProviderType(val id: String, val displayNameFa: String, val displayNameEn: String) {
    GEMINI("gemini", "گوگل جمنای (Gemini API)", "Google Gemini API"),
    OPENAI_COMPATIBLE("openai", "ارائه‌دهنده سازگار با OpenAI", "OpenAI-Compatible API"),
    LOCAL_OFFLINE("offline", "موتور آفلاین محلی دستگاه", "On-Device Local Engine");

    companion object {
        fun fromId(id: String?): AiProviderType = entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

enum class ConfidenceType {
    VERIFIED_TOOL,
    GENERATED_AI,
    LOCAL_OFFLINE,
    ERROR_NOTICE
}

enum class SensitiveActionType(val titleFa: String, val titleEn: String) {
    SEND_MESSAGE("ارسال پیام یا پاسخ", "Send Message / Reply"),
    MAKE_CALL("برقراری تماس", "Initiate Phone Call"),
    SHARE_LOCATION("اشتراک‌گذاری موقعیت مکانی", "Share GPS Location"),
    EMERGENCY_ALERT("ارسال هشدار اضطراری", "Trigger Emergency Alert"),
    DELETE_ALL_DATA("حذف داده‌ها یا حافظه", "Delete Data / Memory"),
    CLOUD_UPLOAD("همگام‌سازی و ارسال به فضای ابری", "Upload Data to Cloud"),
    SMART_HOME_CONTROL("کنترل دستگاه خانه هوشمند", "Control Smart Home Device"),
    API_OR_PAID_CALL("فراخوانی سرویس یا تغییر کلید امنیتی", "External API / Security Change")
}

data class SensitiveActionRequest(
    val id: String,
    val type: SensitiveActionType,
    val actionDescriptionFa: String,
    val actionDescriptionEn: String,
    val sharedDataSummary: String,
    val recipient: String,
    val impactNoteFa: String,
    val impactNoteEn: String,
    val onConfirm: suspend () -> String
)

data class AiChatMessage(
    val id: Long = 0,
    val sessionId: String,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val providerName: String = "",
    val modelName: String = "",
    val confidenceType: ConfidenceType = ConfidenceType.GENERATED_AI,
    val attachmentUri: String? = null,
    val isStreaming: Boolean = false
)

sealed class AiStreamEvent {
    data class Token(val text: String) : AiStreamEvent()
    data class ToolCallRequested(val toolName: String, val args: Map<String, String>) : AiStreamEvent()
    data class Completed(
        val fullText: String,
        val promptTokens: Int = 0,
        val outputTokens: Int = 0,
        val providerName: String = "",
        val modelName: String = "",
        val confidenceType: ConfidenceType = ConfidenceType.GENERATED_AI
    ) : AiStreamEvent()
    data class Error(val messageFa: String, val messageEn: String) : AiStreamEvent()
}

data class SubtitleCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val translatedText: String
)

enum class DubbingStage(val titleFa: String, val titleEn: String) {
    IDLE("آماده شروع", "Ready"),
    IMPORTED("ویدیو انتخاب شد", "Video Imported"),
    EXTRACTING_AUDIO("در حال استخراج صدا...", "Extracting Audio..."),
    TRANSCRIBING("در حال پیاده‌سازی گفتار و تشخیص زبان...", "Transcribing & Detecting Language..."),
    TRANSLATING("در حال ترجمه و زمان‌بندی زیرنویس...", "Translating & Syncing Subtitles..."),
    SYNTHESIZING_VOICE("در حال تولید صدای دوبله...", "Synthesizing Dubbed Speech..."),
    MIXING_AND_EXPORTING("در حال میکس صدا و خروجی نهایی...", "Mixing Audio & Exporting MP4..."),
    COMPLETED("خروجی با موفقیت آماده شد", "Export Completed"),
    FAILED("خطا در پردازش", "Processing Failed")
}

enum class NewsTopic(val id: String, val titleFa: String, val titleEn: String, val rssUrl: String) {
    TECH("tech", "فناوری", "Technology", "https://feeds.bbci.co.uk/news/technology/rss.xml"),
    SCIENCE("science", "علم و فضا", "Science", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml"),
    WORLD("world", "اخبار جهان", "World", "https://feeds.bbci.co.uk/news/world/rss.xml"),
    BUSINESS("business", "اقتصاد و تجارت", "Business", "https://feeds.bbci.co.uk/news/business/rss.xml"),
    SPORTS("sports", "ورزش", "Sports", "https://feeds.bbci.co.uk/sport/rss.xml"),
    PERSIAN_WORLD("persian", "اخبار فارسی", "Persian World", "https://feeds.bbci.co.uk/persian/rss.xml")
}

data class NewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val link: String,
    val source: String,
    val pubDate: String,
    val topicId: String,
    val translatedTitleFa: String? = null,
    val aiSummaryFa: String? = null
)

data class WebSearchResult(
    val title: String,
    val snippet: String,
    val url: String,
    val source: String
)

data class WeatherSnapshot(
    val city: String,
    val temperatureC: Double,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val descriptionFa: String,
    val descriptionEn: String,
    val fetchedAtMillis: Long
)

data class CurrencyRatesSnapshot(
    val base: String,
    val rates: Map<String, Double>,
    val updatedUtc: String
)

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isOnline: Boolean,
    val networkTypeFa: String,
    val networkTypeEn: String,
    val freeStorageGb: Double,
    val totalStorageGb: Double,
    val availableRamMb: Long,
    val isTorchOn: Boolean
)

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

object LanguageHelper {
    private val persianCharRegex = Regex("[\u0600-\u06FF]")

    fun detectLanguage(text: String): AppLanguage {
        if (text.isBlank()) return AppLanguage.FA
        val persianCount = persianCharRegex.findAll(text).count()
        return if (persianCount >= 1) AppLanguage.FA else AppLanguage.EN
    }

    fun toPersianDigits(input: String): String {
        val map = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') sb.append(map[ch - '0']) else sb.append(ch)
        }
        return sb.toString()
    }

    fun formatJalaliDate(millis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)
        val (jy, jm, jd) = gregorianToJalali(gy, gm, gd)
        val weekDays = listOf("یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنج‌شنبه", "جمعه", "شنبه")
        val months = listOf(
            "", "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
        )
        val dayName = weekDays[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
        val monthName = months.getOrElse(jm) { "" }
        return toPersianDigits("$dayName $jd $monthName $jy")
    }

    fun formatTime(millis: Long = System.currentTimeMillis(), isPersian: Boolean): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        val formatted = String.format(Locale.US, "%02d:%02d", h, m)
        return if (isPersian) toPersianDigits(formatted) else formatted
    }

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gdm[gm - 1]
        var jy = -1595 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + days / 31
            jd = 1 + days % 31
        } else {
            jm = 7 + (days - 186) / 30
            jd = 1 + (days - 186) % 30
        }
        return Triple(jy, jm, jd)
    }
}
