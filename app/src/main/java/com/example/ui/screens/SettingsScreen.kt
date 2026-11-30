package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AiProviderType
import com.example.domain.AppLanguage
import com.example.domain.LanguageHelper
import com.example.ui.JarvisMainViewModel
import com.example.ui.theme.*

@Composable
fun SettingsScreen(
    viewModel: JarvisMainViewModel
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val ttsNote by viewModel.ttsStatusNote.collectAsStateWithLifecycle()
    val wakeStatus by viewModel.wakeWordStatus.collectAsStateWithLifecycle()
    val apiTestStatus by viewModel.apiTestStatus.collectAsStateWithLifecycle()
    val usageList by viewModel.apiUsage.collectAsStateWithLifecycle()

    var nameInput by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var cityInput by remember(settings.weatherCity) { mutableStateOf(settings.weatherCity) }

    // API Inputs (never pre-populate raw secret back into UI; show masked summary!)
    var activeProvider by remember(settings.activeProvider) { mutableStateOf(settings.activeProvider) }
    var geminiEnabled by remember(settings.geminiEnabled) { mutableStateOf(settings.geminiEnabled) }
    var geminiModel by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel) }
    var geminiKeyInput by remember { mutableStateOf("") }

    var openAiEnabled by remember(settings.openAiEnabled) { mutableStateOf(settings.openAiEnabled) }
    var openAiUrl by remember(settings.openAiBaseUrl) { mutableStateOf(settings.openAiBaseUrl) }
    var openAiModel by remember(settings.openAiModel) { mutableStateOf(settings.openAiModel) }
    var openAiKeyInput by remember { mutableStateOf("") }
    var autoFallback by remember(settings.autoFallbackEnabled) { mutableStateOf(settings.autoFallbackEnabled) }
    var costLimitInput by remember(settings.monthlyCostLimitUsd) { mutableStateOf(settings.monthlyCostLimitUsd.toString()) }

    // Morning Alarm Config
    var alarmEnabled by remember(settings.alarmEnabled) { mutableStateOf(settings.alarmEnabled) }
    var alarmHour by remember(settings.alarmHour) { mutableStateOf(settings.alarmHour.toString()) }
    var alarmMinute by remember(settings.alarmMinute) { mutableStateOf(settings.alarmMinute.toString()) }
    var snoozeMins by remember(settings.alarmSnoozeMinutes) { mutableStateOf(settings.alarmSnoozeMinutes.toString()) }
    var greetingInput by remember(settings.alarmGreeting) { mutableStateOf(settings.alarmGreeting) }
    var autoBriefing by remember(settings.alarmAutoBriefing) { mutableStateOf(settings.alarmAutoBriefing) }
    var fullScreenWake by remember(settings.alarmFullScreenWake) { mutableStateOf(settings.alarmFullScreenWake) }
    var includeMovement by remember(settings.alarmIncludeMovement) { mutableStateOf(settings.alarmIncludeMovement) }

    // Cloud Backup
    var cloudEndpoint by remember(settings.cloudSyncEndpoint) { mutableStateOf(settings.cloudSyncEndpoint) }
    var cloudTokenInput by remember { mutableStateOf("") }

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportBackupToUri(uri)
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importBackupFromUri(uri)
    }
    val micPermForWake = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.toggleWakeWord(true) else viewModel.showBanner("برای Wake-Word مجوز میکروفون لازم است.")
    }

    val totalCostUsd = usageList.sumOf { it.estimatedCostUsd }
    val totalTokens = usageList.sumOf { it.promptTokens + it.outputTokens }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("settings_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1) Identity, Language & Accessibility
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("هویت دستیار، زبان و ظاهر", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text("نام دستیار") }, modifier = Modifier.weight(1f))
                    Button(onClick = { viewModel.updateAssistantName(nameInput) }) { Text("ثبت") }
                }
                Spacer(Modifier.height(8.dp))
                Text("زبان رابط کاربری و تشخیص خودکار", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = settings.language == AppLanguage.FA, onClick = { viewModel.updateLanguage(AppLanguage.FA) }, label = { Text("فارسی (RTL)") })
                    FilterChip(selected = settings.language == AppLanguage.EN, onClick = { viewModel.updateLanguage(AppLanguage.EN) }, label = { Text("English (LTR)") })
                    FilterChip(selected = settings.language == AppLanguage.AUTO, onClick = { viewModel.updateLanguage(AppLanguage.AUTO) }, label = { Text("خودکار") })
                }
                Spacer(Modifier.height(6.dp))
                Text("اندازه متن: ${(settings.fontScale * 100).toInt()}٪", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Slider(
                    value = settings.fontScale,
                    onValueChange = { viewModel.updateFontScale(it) },
                    valueRange = 0.85f..1.30f
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("حالت آفلاین اجباری", color = TextPrimary)
                    Switch(checked = settings.offlineModeForced, onCheckedChange = { viewModel.updateOfflineForced(it) })
                }
            }
        }

        // 2) AI API Configuration & Multi-Provider
        item {
            JarvisGlassCard(borderColor = HolographicCyan.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Text("پیکربندی کلید API و ارائه‌دهنده هوش مصنوعی", style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                Text(
                    "کلیدهای API به‌صورت رمزنگاری‌شده در Android KeyStore ذخیره می‌شوند و هرگز در کد یا لاگ نمایش داده نمی‌شوند. همچنین می‌توانید کلید GEMINI_API_KEY را از پنل Secrets تزریق کنید.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiProviderType.entries.forEach { p ->
                        FilterChip(
                            selected = activeProvider == p,
                            onClick = { activeProvider = p },
                            label = { Text(if (p == AiProviderType.GEMINI) "Gemini" else if (p == AiProviderType.OPENAI_COMPATIBLE) "OpenAI-Compat" else "آفلاین") }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("فعال‌سازی Gemini API", color = TextPrimary)
                    Switch(checked = geminiEnabled, onCheckedChange = { geminiEnabled = it })
                }
                Text("کلید فعلی جمنای: ${viewModel.getMaskedGeminiKey()}", style = MaterialTheme.typography.labelSmall, color = CyberGold)
                OutlinedTextField(
                    value = geminiKeyInput,
                    onValueChange = { geminiKeyInput = it },
                    label = { Text("کلید جدید Gemini API (اختیاری)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("gemini_key_input")
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash").forEach { m ->
                        FilterChip(selected = geminiModel == m, onClick = { geminiModel = m }, label = { Text(m.removePrefix("gemini-")) })
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = NeonBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("ارائه‌دهنده پشتیبان / OpenAI-Compatible", color = TextPrimary)
                    Switch(checked = openAiEnabled, onCheckedChange = { openAiEnabled = it })
                }
                OutlinedTextField(value = openAiUrl, onValueChange = { openAiUrl = it }, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(value = openAiModel, onValueChange = { openAiModel = it }, label = { Text("نام مدل") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = openAiKeyInput,
                    onValueChange = { openAiKeyInput = it },
                    label = { Text("کلید API دوم (فعلی: ${viewModel.getMaskedOpenAiKey()})") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("انتقال خودکار در خطا (Auto Fallback)", color = TextPrimary)
                    Switch(checked = autoFallback, onCheckedChange = { autoFallback = it })
                }
                OutlinedTextField(value = costLimitInput, onValueChange = { costLimitInput = it }, label = { Text("سقف هشدار هزینه ماهانه (USD)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    JarvisPrimaryButton(
                        text = "ذخیره API",
                        modifier = Modifier.weight(1f).testTag("save_api_btn"),
                        onClick = {
                            viewModel.saveApiConfig(
                                activeProvider, geminiEnabled, geminiModel, geminiKeyInput.ifBlank { null },
                                openAiEnabled, openAiUrl, openAiModel, openAiKeyInput.ifBlank { null },
                                autoFallback, costLimitInput.toDoubleOrNull() ?: 5.0
                            )
                            geminiKeyInput = ""; openAiKeyInput = ""
                        }
                    )
                    OutlinedButton(onClick = { viewModel.testGeminiConnection() }) { Text("تست جمنای") }
                    OutlinedButton(onClick = { viewModel.testOpenAiConnection() }) { Text("تست دوم") }
                }
                if (!apiTestStatus.isNullOrBlank()) {
                    Text(apiTestStatus!!, style = MaterialTheme.typography.bodyMedium, color = HolographicCyan, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "مصرف کل ثبت‌شده: ${LanguageHelper.toPersianDigits(totalTokens.toString())} توکن • برآورد هزینه: $${String.format("%.4f", totalCostUsd)} / $${settings.monthlyCostLimitUsd}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (totalCostUsd >= settings.monthlyCostLimitUsd) CrimsonAlert else TextMuted
                )
            }
        }

        // 3) Male Jarvis-Style Voice & Wake Word
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("تنظیمات صدای مردانه جرویس و بیدارباش صوتی", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                Text(ttsNote, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("پخش صوتی پاسخ‌ها", color = TextPrimary)
                    Switch(
                        checked = settings.voiceEnabled,
                        onCheckedChange = { viewModel.updateVoiceSettings(it, settings.voiceSpeed, settings.voicePitch, settings.detailedResponses) }
                    )
                }
                Text("سرعت گفتار: ${String.format("%.2f", settings.voiceSpeed)}x")
                Slider(
                    value = settings.voiceSpeed,
                    onValueChange = { viewModel.updateVoiceSettings(settings.voiceEnabled, it, settings.voicePitch, settings.detailedResponses) },
                    valueRange = 0.65f..1.4f
                )
                Text("بم/زیر بودن صدا (Pitch — پیش‌فرض ۰.۸۵ برای صدای مردانه آرام): ${String.format("%.2f", settings.voicePitch)}")
                Slider(
                    value = settings.voicePitch,
                    onValueChange = { viewModel.updateVoiceSettings(settings.voiceEnabled, settings.voiceSpeed, it, settings.detailedResponses) },
                    valueRange = 0.65f..1.15f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.previewJarvisVoice(false) }) { Text("پخش نمونه فارسی") }
                    OutlinedButton(onClick = { viewModel.previewJarvisVoice(true) }) { Text("Preview British EN") }
                    OutlinedButton(onClick = { viewModel.openTtsInstallSettings() }) { Text("نصب صدای TTS") }
                }
                if (voices.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("صداهای واقعی موجود روی دستگاه (${voices.size}):", style = MaterialTheme.typography.labelLarge, color = HolographicCyan)
                    voices.take(5).forEach { v ->
                        TextButton(onClick = {
                            if (v.localeTag.startsWith("fa", true)) viewModel.selectVoice(v.name, settings.preferredEnglishVoiceName)
                            else viewModel.selectVoice(settings.preferredPersianVoiceName, v.name)
                            viewModel.showBanner("صدا انتخاب شد: ${v.name}")
                        }) {
                            Text("${v.localeTag} • ${v.name} ${if (v.isMaleHint) "(پیشنهادی مردانه)" else ""}", color = TextSecondary)
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = NeonBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("عبارت بیدارباش پس‌زمینه (Hey Jarvis / هی جارویس)", color = TextPrimary)
                        Text(wakeStatus, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Switch(
                        checked = settings.wakeWordEnabled,
                        onCheckedChange = { want ->
                            if (want) micPermForWake.launch(Manifest.permission.RECORD_AUDIO)
                            else viewModel.toggleWakeWord(false)
                        }
                    )
                }
                Text(
                    "توضیح فنی اندروید: در اندروید ۱۴+ دسترسی پیوسته میکروفون در پس‌زمینه نیازمند Foreground Service با اعلان دائمی و استثنای بهینه‌سازی باتری است. در صورت محدودیت گوشی، کاشی سریع نوار اعلان و ویجت صفحه اصلی دسترسی فوری خارج از برنامه را فراهم می‌کنند.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }) { Text("تنظیمات بهینه‌سازی باتری") }
            }
        }

        // 4) Morning 5:00 AM Wake-Up Alarm Config
        item {
            JarvisGlassCard(borderColor = CyberGold.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Text("تنظیمات زنگ بیدارباش صبحگاهی", style = MaterialTheme.typography.titleMedium, color = CyberGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("فعال بودن زنگ صبحگاهی", color = TextPrimary)
                    Switch(checked = alarmEnabled, onCheckedChange = { alarmEnabled = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = alarmHour, onValueChange = { alarmHour = it }, label = { Text("ساعت (0-23)") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = alarmMinute, onValueChange = { alarmMinute = it }, label = { Text("دقیقه (0-59)") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = snoozeMins, onValueChange = { snoozeMins = it }, label = { Text("چرت (دقیقه)") }, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = greetingInput, onValueChange = { greetingInput = it }, label = { Text("پیام بیدارباش صوتی جرویس") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("گزارش صبحگاهی خودکار", color = TextPrimary)
                    Switch(checked = autoBriefing, onCheckedChange = { autoBriefing = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("نمایش تمام‌صفحه روی صفحه قفل", color = TextPrimary)
                    Switch(checked = fullScreenWake, onCheckedChange = { fullScreenWake = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("پیشنهاد حرکت سبک صبحگاهی", color = TextPrimary)
                    Switch(checked = includeMovement, onCheckedChange = { includeMovement = it })
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = cityInput, onValueChange = { cityInput = it }, label = { Text("شهر آب‌وهوا") }, modifier = Modifier.weight(1f))
                    Button(onClick = { viewModel.updateWeatherCity(cityInput) }) { Text("ثبت شهر") }
                }
                Spacer(Modifier.height(8.dp))
                JarvisPrimaryButton(
                    text = "ذخیره و زمان‌بندی زنگ صبحگاهی",
                    icon = Icons.Default.AlarmAdd,
                    accentColor = CyberGold,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        viewModel.updateMorningAlarm(
                            alarmEnabled,
                            alarmHour.toIntOrNull() ?: 5,
                            alarmMinute.toIntOrNull() ?: 0,
                            settings.alarmRepeatDaysCsv,
                            snoozeMins.toIntOrNull() ?: 5,
                            greetingInput,
                            settings.alarmSoundUri,
                            autoBriefing,
                            fullScreenWake,
                            includeMovement
                        )
                    }
                )
            }
        }

        // 5) Cloud Backup, Restore & Full Reset
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("پشتیبان‌گیری، همگام‌سازی ابری و حریم خصوصی", style = MaterialTheme.typography.titleMedium, color = EmeraldPulse)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { exportBackupLauncher.launch("jarvis_backup.json") },
                        modifier = Modifier.weight(1f)
                    ) { Text("خروجی فایل پشتیبان") }
                    OutlinedButton(
                        onClick = { importBackupLauncher.launch(arrayOf("application/json")) },
                        modifier = Modifier.weight(1f)
                    ) { Text("بازیابی فایل") }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = cloudEndpoint, onValueChange = { cloudEndpoint = it }, label = { Text("آدرس سرور همگام‌سازی ابری (WebDAV/REST)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = cloudTokenInput,
                    onValueChange = { cloudTokenInput = it },
                    label = { Text("توکن سرور ابری") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { viewModel.syncCloudEndpointConfirmed(cloudEndpoint, cloudTokenInput) },
                        modifier = Modifier.weight(1f)
                    ) { Text("همگام‌سازی ابری") }
                    OutlinedButton(
                        onClick = { viewModel.resetAllDataConfirmed() },
                        modifier = Modifier.weight(1f)
                    ) { Text("بازنشانی کامل", color = CrimsonAlert) }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "نسخه J.A.R.V.I.S. 1.0 — معماری KMP-Ready با رمزنگاری KeyStore"
                    else "نسخه J.A.R.V.I.S. 1.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}
