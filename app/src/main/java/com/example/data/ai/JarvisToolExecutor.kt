package com.example.data.ai

import android.content.Context
import com.example.data.local.JarvisDatabase
import com.example.data.local.MemoryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.TaskEntity
import com.example.data.remote.NewsRepository
import com.example.data.remote.WeatherAndFinanceRepository
import com.example.data.remote.WebSearchRepository
import com.example.domain.NewsTopic
import com.example.domain.MathEvaluator
import com.example.domain.SensitiveActionRequest
import com.example.domain.SensitiveActionType
import com.example.service.alarm.MorningAlarmScheduler
import com.example.service.calls.CallAndMessageHelper
import com.example.service.device.DeviceControlManager
import java.util.UUID

sealed class ToolDispatchOutcome {
    data class Executed(val summaryText: String) : ToolDispatchOutcome()
    data class RequiresConfirmation(val request: SensitiveActionRequest) : ToolDispatchOutcome()
}

class JarvisToolExecutor(
    private val context: Context,
    private val db: JarvisDatabase,
    private val deviceControl: DeviceControlManager,
    private val webSearch: WebSearchRepository,
    private val newsRepo: NewsRepository,
    private val weatherFinanceRepo: WeatherAndFinanceRepository,
    private val alarmScheduler: MorningAlarmScheduler
) {

    suspend fun executeTool(
        toolName: String,
        args: Map<String, String>,
        assistantName: String,
        memoryEnabled: Boolean
    ): ToolDispatchOutcome {
        return when (toolName) {
            "create_note" -> {
                val title = args["title"].orEmpty().ifBlank { "یادداشت جرویس" }
                val content = args["content"].orEmpty()
                db.noteDao().upsert(NoteEntity(title = title, content = content, category = "هوشمند"))
                ToolDispatchOutcome.Executed("یادداشت «$title» در پایگاه داده ذخیره شد.")
            }
            "create_task" -> {
                val title = args["title"].orEmpty().ifBlank { "وظیفه جدید" }
                val priority = args["priority"]?.uppercase()?.takeIf { it in listOf("HIGH", "MEDIUM", "LOW") } ?: "MEDIUM"
                db.taskDao().upsert(TaskEntity(title = title, priority = priority))
                ToolDispatchOutcome.Executed("وظیفه «$title» با اولویت $priority ثبت شد.")
            }
            "set_reminder" -> {
                val title = args["title"].orEmpty().ifBlank { "یادآور جرویس" }
                val mins = args["minutesFromNow"]?.toIntOrNull()?.coerceAtLeast(1) ?: 10
                val triggerAt = System.currentTimeMillis() + mins * 60_000L
                val id = db.reminderDao().upsert(
                    ReminderEntity(title = title, message = title, triggerAtMillis = triggerAt)
                )
                alarmScheduler.scheduleReminder(id, title, title, triggerAt)
                ToolDispatchOutcome.Executed("یادآور «$title» برای $mins دقیقه دیگر تنظیم شد.")
            }
            "save_memory" -> {
                if (!memoryEnabled) {
                    ToolDispatchOutcome.Executed("حافظه بلندمدت توسط کاربر خاموش است؛ موردی ذخیره نشد.")
                } else {
                    val cat = args["category"].orEmpty().ifBlank { "FACT" }
                    val content = args["content"].orEmpty()
                    if (content.isNotBlank()) {
                        db.memoryDao().upsert(MemoryEntity(category = cat, content = content, isApproved = true))
                    }
                    ToolDispatchOutcome.Executed("در حافظه کنترل‌شده ذخیره شد: $content")
                }
            }
            "search_web" -> {
                val q = args["query"].orEmpty()
                val res = webSearch.search(q)
                res.fold(
                    onSuccess = { list ->
                        val text = list.take(4).joinToString("\n\n") {
                            "• ${it.title} (${it.source})\n${it.snippet}\n${it.url}"
                        }
                        ToolDispatchOutcome.Executed("نتایج جستجوی وب زنده:\n$text")
                    },
                    onFailure = {
                        ToolDispatchOutcome.Executed("خطا در جستجوی وب: ${it.localizedMessage}")
                    }
                )
            }
            "get_news" -> {
                val topicId = args["topic"].orEmpty().lowercase()
                val topic = NewsTopic.entries.firstOrNull { it.id == topicId } ?: NewsTopic.TECH
                val res = newsRepo.fetchTopic(topic)
                res.fold(
                    onSuccess = { list ->
                        val text = list.take(5).joinToString("\n") { "• ${it.title} (${it.pubDate})" }
                        ToolDispatchOutcome.Executed("تیترهای زنده ${topic.titleFa}:\n$text")
                    },
                    onFailure = {
                        ToolDispatchOutcome.Executed("امکان دریافت اخبار وجود ندارد: ${it.localizedMessage}")
                    }
                )
            }
            "launch_app" -> {
                val appName = args["appName"].orEmpty()
                val res = deviceControl.launchAppByNameOrPackage(appName)
                ToolDispatchOutcome.Executed(res.getOrElse { it.localizedMessage ?: "خطا در اجرای برنامه" })
            }
            "open_device_settings" -> {
                val target = args["target"].orEmpty()
                val res = deviceControl.openDeviceSettings(target)
                ToolDispatchOutcome.Executed(res.getOrElse { it.localizedMessage ?: "خطا" })
            }
            "toggle_flashlight" -> {
                val state = args["state"]?.lowercase() == "on"
                val res = deviceControl.setFlashlight(state)
                ToolDispatchOutcome.Executed(res.getOrElse { it.localizedMessage ?: "خطا" })
            }
            "get_device_status" -> {
                val t = deviceControl.getTelemetry()
                ToolDispatchOutcome.Executed(
                    "باتری: ${t.batteryPercent}٪ (شارژ: ${t.isCharging}) | شبکه: ${t.networkTypeFa} | فضای آزاد: ${String.format("%.1f", t.freeStorageGb)} GB | رم آزاد: ${t.availableRamMb} MB"
                )
            }
            "calculate_expression" -> {
                val expr = args["expression"].orEmpty()
                val r = MathEvaluator.evaluate(expr)
                ToolDispatchOutcome.Executed(r.fold(onSuccess = { "نتیجه: $it" }, onFailure = { "عبارت نامعتبر" }))
            }
            "get_currency_rates" -> {
                val base = args["base"].orEmpty().ifBlank { "USD" }
                val res = weatherFinanceRepo.fetchCurrencyRates(base)
                res.fold(
                    onSuccess = { snap ->
                        val picks = listOf("EUR", "GBP", "AED", "TRY", "IRR").mapNotNull { k ->
                            snap.rates[k]?.let { v -> "$k: ${String.format("%.2f", v)}" }
                        }.joinToString(" | ")
                        ToolDispatchOutcome.Executed("نرخ ارز پایه ${snap.base}: $picks (${snap.updatedUtc})")
                    },
                    onFailure = {
                        ToolDispatchOutcome.Executed("عدم دسترسی به نرخ ارز زنده: ${it.localizedMessage}")
                    }
                )
            }
            "send_message_confirm" -> {
                val recipient = args["recipient"].orEmpty()
                val message = args["message"].orEmpty()
                ToolDispatchOutcome.RequiresConfirmation(
                    SensitiveActionRequest(
                        id = UUID.randomUUID().toString(),
                        type = SensitiveActionType.SEND_MESSAGE,
                        actionDescriptionFa = "باز کردن ارسال پیامک برای $recipient",
                        actionDescriptionEn = "Open SMS composer to $recipient",
                        sharedDataSummary = message,
                        recipient = recipient,
                        impactNoteFa = "با تایید شما برنامه پیامک با متن آماده باز می‌شود تا شخصاً ارسال کنید.",
                        impactNoteEn = "Opens your SMS app with the drafted message for your final send.",
                        onConfirm = {
                            val ok = CallAndMessageHelper.openSmsComposer(context, recipient, message)
                            if (ok) "صفحه ارسال پیام برای $recipient باز شد." else "اپلیکیشن پیام‌رسان یافت نشد."
                        }
                    )
                )
            }
            "make_call_confirm" -> {
                val recipient = args["recipient"].orEmpty()
                ToolDispatchOutcome.RequiresConfirmation(
                    SensitiveActionRequest(
                        id = UUID.randomUUID().toString(),
                        type = SensitiveActionType.MAKE_CALL,
                        actionDescriptionFa = "باز کردن شماره‌گیر برای تماس با $recipient",
                        actionDescriptionEn = "Open dialer to call $recipient",
                        sharedDataSummary = "شماره/مخاطب: $recipient",
                        recipient = recipient,
                        impactNoteFa = "تماس به‌صورت خودکار برقرار نمی‌شود؛ شماره‌گیر با تایید شما باز خواهد شد.",
                        impactNoteEn = "Opens the system phone dialer with your confirmation.",
                        onConfirm = {
                            val ok = CallAndMessageHelper.openDialer(context, recipient)
                            if (ok) "شماره‌گیر برای $recipient باز شد." else "امکان باز کردن شماره‌گیر وجود ندارد."
                        }
                    )
                )
            }
            else -> ToolDispatchOutcome.Executed("ابزار $toolName پشتیبانی نمی‌شود.")
        }
    }
}
