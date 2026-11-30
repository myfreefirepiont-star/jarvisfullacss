package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.LanguageHelper
import com.example.domain.MathEvaluator
import com.example.domain.NewsTopic
import com.example.ui.JarvisMainViewModel
import com.example.ui.theme.*

@Composable
fun WorldAndToolsScreen(
    viewModel: JarvisMainViewModel
) {
    val context = LocalContext.current
    val webResults by viewModel.webResults.collectAsStateWithLifecycle()
    val webSummary by viewModel.webSummary.collectAsStateWithLifecycle()
    val webBusy by viewModel.webBusy.collectAsStateWithLifecycle()

    val news by viewModel.newsArticles.collectAsStateWithLifecycle()
    val newsBusy by viewModel.newsBusy.collectAsStateWithLifecycle()
    val bookmarks by viewModel.newsBookmarks.collectAsStateWithLifecycle()

    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val smartDevices by viewModel.smartDevices.collectAsStateWithLifecycle()
    val currencyRates by viewModel.currencyRates.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var tab by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        ScrollableTabRow(
            selectedTabIndex = tab,
            containerColor = DeepPurpleSurface,
            contentColor = NeonPurple,
            edgePadding = 4.dp
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("جستجوی وب") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("اخبار زنده") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("کنترل گوشی و اعلان") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("منشی تماس") })
            Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("خانه هوشمند و مالی") })
        }

        Spacer(Modifier.height(10.dp))

        when (tab) {
            0 -> {
                var query by remember { mutableStateOf("") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                label = { Text("جستجو در وب با منابع واقعی") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            JarvisPrimaryButton(
                                text = if (webBusy) "در حال جستجو..." else "جستجو و خلاصه‌سازی",
                                icon = Icons.Default.Search,
                                enabled = !webBusy && query.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().testTag("web_search_btn"),
                                onClick = { viewModel.searchWeb(query) }
                            )
                        }
                    }
                    if (!webSummary.isNullOrBlank()) {
                        item {
                            JarvisGlassCard(borderColor = HolographicCyan.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                                Text("خلاصه مبتنی بر منابع زنده وب", style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                                Spacer(Modifier.height(4.dp))
                                JarvisBidiText(text = webSummary.orEmpty())
                            }
                        }
                    }
                    items(webResults) { item ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                            Text(item.source, style = MaterialTheme.typography.labelSmall, color = CyberGold)
                            Spacer(Modifier.height(4.dp))
                            JarvisBidiText(text = item.snippet, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { viewModel.openAndSummarizeUrl(item.url) }) {
                                    Text("خلاصه صفحه")
                                }
                                OutlinedButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                    }
                                }) {
                                    Text("باز کردن لینک")
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                var selectedTopic by remember { mutableStateOf(NewsTopic.TECH) }
                var customRss by remember { mutableStateOf("") }
                LaunchedEffect(Unit) { if (news.isEmpty()) viewModel.loadNews(selectedTopic) }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            NewsTopic.entries.forEach { t ->
                                FilterChip(
                                    selected = selectedTopic == t,
                                    onClick = {
                                        selectedTopic = t
                                        viewModel.loadNews(t)
                                    },
                                    label = { Text(t.titleFa) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { viewModel.readNextNews(0) }) { Text("خواندن") }
                            OutlinedButton(onClick = { viewModel.readNextNews(1) }) { Text("بعدی") }
                            OutlinedButton(onClick = { viewModel.readNextNews(-1) }) { Text("قبلی") }
                            OutlinedButton(onClick = { viewModel.stopSpeaking() }) { Text("توقف", color = CrimsonAlert) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = customRss,
                                onValueChange = { customRss = it },
                                label = { Text("آدرس RSS سفارشی (اختیاری)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = { viewModel.loadNews(selectedTopic, customRss) }) { Text("بارگذاری") }
                        }
                    }
                    if (newsBusy) {
                        item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = NeonPurple) }
                    }
                    items(news, key = { it.id }) { art ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            JarvisBidiText(text = art.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("${art.source} • ${art.pubDate}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Spacer(Modifier.height(4.dp))
                            JarvisBidiText(text = art.aiSummaryFa ?: art.summary, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { viewModel.translateAndSummarizeArticle(art) }) {
                                    Text("ترجمه/خلاصه فارسی")
                                }
                                OutlinedButton(onClick = { viewModel.speakText(art.aiSummaryFa ?: art.title) }) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                OutlinedButton(onClick = { viewModel.bookmarkArticle(art) }) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    if (bookmarks.isNotEmpty()) {
                        item { Text("اخبار ذخیره‌شده برای مطالعه آفلاین", style = MaterialTheme.typography.titleMedium, color = CyberGold) }
                        items(bookmarks, key = { it.id }) { b ->
                            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(b.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(b.aiSummaryFa ?: b.summary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            2 -> {
                var appQuery by remember { mutableStateOf("") }
                val notifGranted = viewModel.isNotificationListenerEnabled()
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("کنترل واقعی دستگاه اندروید", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { viewModel.toggleFlashlight(!telemetry.isTorchOn) },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (telemetry.isTorchOn) "خاموش کردن چراغ‌قوه" else "روشن کردن چراغ‌قوه") }
                                OutlinedButton(onClick = { viewModel.adjustVolume(15) }) { Text("صدا +") }
                                OutlinedButton(onClick = { viewModel.adjustVolume(-15) }) { Text("صدا -") }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = { viewModel.sendMediaControl(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, modifier = Modifier.weight(1f)) { Text("قبلی") }
                                OutlinedButton(onClick = { viewModel.sendMediaControl(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }, modifier = Modifier.weight(1f)) { Text("پخش/توقف") }
                                OutlinedButton(onClick = { viewModel.sendMediaControl(KeyEvent.KEYCODE_MEDIA_NEXT) }, modifier = Modifier.weight(1f)) { Text("بعدی") }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                AssistChip(onClick = { viewModel.openDeviceSetting("wifi") }, label = { Text("پنل اینترنت/Wi-Fi") })
                                AssistChip(onClick = { viewModel.openDeviceSetting("bluetooth") }, label = { Text("بلوتوث") })
                                AssistChip(onClick = { viewModel.openDeviceSetting("display") }, label = { Text("نور و نمایشگر") })
                                AssistChip(onClick = { viewModel.openDeviceSetting("battery") }, label = { Text("باتری") })
                            }
                        }
                    }

                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("اجرای برنامه‌ها و بازی‌های نصب‌شده (${installedApps.size})", style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = appQuery,
                                onValueChange = { appQuery = it },
                                label = { Text("جستجوی نام برنامه یا بازی") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            installedApps.filter { appQuery.isBlank() || it.label.contains(appQuery, true) }
                                .take(8)
                                .forEach { app ->
                                    TextButton(
                                        onClick = { viewModel.launchInstalledApp(app.packageName) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("▶ ${app.label}", modifier = Modifier.weight(1f), color = TextPrimary)
                                    }
                                }
                        }
                    }

                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("خواندن و خلاصه اعلان‌ها", style = MaterialTheme.typography.titleMedium, color = CyberGold)
                            Text(
                                if (notifGranted) "دسترسی اعلان‌ها فعال است." else "برای خواندن و خلاصه اعلان‌ها باید مجوز Notification Access را فعال کنید.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (notifGranted) EmeraldPulse else TextSecondary
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                                    Text("تنظیمات دسترسی اعلان")
                                }
                                Button(onClick = { viewModel.summarizeNotificationsWithAi() }) {
                                    Text("خلاصه اعلان‌ها با AI")
                                }
                            }
                        }
                    }

                    items(notifications.take(10), key = { it.id }) { n ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("${n.appName} ${if (n.isImportant) "★ مهم" else ""}", style = MaterialTheme.typography.labelLarge, color = if (n.isImportant) CyberGold else NeonPurple)
                            Text("${n.title}: ${n.text}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        }
                    }
                }
            }

            3 -> {
                var callerName by remember { mutableStateOf("") }
                var callerPhone by remember { mutableStateOf("") }
                var callerPurpose by remember { mutableStateOf("") }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("منشی هوشمند تماس (AI Call Receptionist)", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                            Text(
                                "هویت هوش مصنوعی با شفافیت کامل اعلام می‌شود و هرگز خود را جای شما جا نمی‌زند. به دلیل محدودیت امنیتی اندروید، تزریق مستقیم صدای AI در خط تماس سلولار بدون اپلیکیشن تلفن پیش‌فرض سیستم مجاز نیست؛ بنابراین غربالگری تماس، اعلام هویت پیامکی و ثبت پیام تماس‌گیرنده با تایید شما انجام می‌شود.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = callerName, onValueChange = { callerName = it }, label = { Text("نام تماس‌گیرنده") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = callerPhone, onValueChange = { callerPhone = it }, label = { Text("شماره تماس") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = callerPurpose, onValueChange = { callerPurpose = it }, label = { Text("هدف تماس / پیام یادداشت") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        viewModel.addCallReceptionistNote(callerName, callerPhone, callerPurpose)
                                        callerPurpose = ""
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("ثبت یادداشت") }
                                OutlinedButton(
                                    onClick = { viewModel.sendConfirmedAiDisclosureSms(callerPhone, callerPurpose) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("پیامک منشی (با تایید)") }
                            }
                        }
                    }
                    items(callLogs, key = { it.id }) { log ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("${log.callerName} (${log.callerNumber})", style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                            Text(log.callerPurpose, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("${log.actionTaken} • ${LanguageHelper.formatTime(log.timestamp, true)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }

            else -> {
                var devName by remember { mutableStateOf("") }
                var devEntity by remember { mutableStateOf("") }
                var haUrl by remember(settings.homeAssistantUrl) { mutableStateOf(settings.homeAssistantUrl) }
                var haToken by remember { mutableStateOf("") }

                var mathExpr by remember { mutableStateOf("") }
                var mathResult by remember { mutableStateOf("") }
                var amountText by remember { mutableStateOf("100") }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("ابزارهای مالی، تبدیل ارز و محاسبات", style = MaterialTheme.typography.titleMedium, color = CyberGold)
                            Text("اطلاعات آموزشی و نرخ زنده؛ هیچ خرید یا تراکنش مالی بدون تایید صریح انجام نمی‌شود.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("مبلغ (USD)") }, modifier = Modifier.weight(1f))
                                Button(onClick = { viewModel.refreshCurrencyRates("USD") }) { Text("نرخ زنده ارز") }
                            }
                            if (currencyRates != null) {
                                val amt = amountText.toDoubleOrNull() ?: 1.0
                                val rates = currencyRates!!.rates
                                val summary = listOf("EUR", "GBP", "AED", "TRY", "CAD").mapNotNull { k ->
                                    rates[k]?.let { "$k: ${String.format("%.2f", amt * it)}" }
                                }.joinToString(" | ")
                                Spacer(Modifier.height(6.dp))
                                Text(summary, style = MaterialTheme.typography.bodyMedium, color = EmeraldPulse)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = mathExpr, onValueChange = { mathExpr = it }, label = { Text("عبارت ریاضی (مثلاً 250*1.09)") }, modifier = Modifier.weight(1f))
                                Button(onClick = {
                                    mathResult = MathEvaluator.evaluate(mathExpr).fold(
                                        onSuccess = { "نتیجه: $it" },
                                        onFailure = { "عبارت نامعتبر" }
                                    )
                                }) { Text("محاسبه") }
                            }
                            if (mathResult.isNotBlank()) Text(mathResult, color = HolographicCyan, modifier = Modifier.padding(top = 4.dp))
                        }
                    }

                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("اتصال خانه هوشمند (Home Assistant / Webhook)", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = haUrl, onValueChange = { haUrl = it }, label = { Text("آدرس سرور Home Assistant") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = haToken, onValueChange = { haToken = it }, label = { Text("توکن دسترسی (Long-Lived Token)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = { viewModel.saveHomeAssistantConfig(haUrl, haToken) }) { Text("ذخیره و تست اتصال") }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = NeonBorder)
                            OutlinedTextField(value = devName, onValueChange = { devName = it }, label = { Text("نام دستگاه (مثلاً چراغ سالن)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = devEntity, onValueChange = { devEntity = it }, label = { Text("Entity ID یا آدرس Webhook") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = {
                                val proto = if (devEntity.startsWith("http")) "WEBHOOK" else "HOME_ASSISTANT"
                                viewModel.addSmartDevice(devName, "LIGHT", "اتاق", proto, devEntity)
                                devName = ""; devEntity = ""
                            }) { Text("افزودن دستگاه") }
                        }
                    }

                    items(smartDevices, key = { it.id }) { dev ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("${dev.protocol} • ${dev.entityOrEndpoint}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                                Button(onClick = { viewModel.toggleSmartDeviceConfirmed(dev) }) {
                                    Text(if (dev.isOn) "خاموش کن" else "روشن کن")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
