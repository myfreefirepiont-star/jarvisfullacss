package com.example.ui.screens

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.AppLanguage
import com.example.domain.LanguageHelper
import com.example.domain.SmartMode
import com.example.ui.JarvisMainViewModel
import com.example.ui.theme.*
import com.example.ui.wake.WakeUpActivity
import java.util.Calendar

data class QuickActionTile(
    val route: String,
    val titleFa: String,
    val titleEn: String,
    val subtitleFa: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun DashboardScreen(
    viewModel: JarvisMainViewModel,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val speechAmp by viewModel.speechAmplitude.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val micRms by viewModel.micRms.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeWordRunning.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()

    val isFa = settings.language != AppLanguage.EN

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCommand(speakReply = true)
            onNavigate("chat")
        } else {
            viewModel.showBanner("مجوز میکروفون برای فرمان صوتی لازم است.")
        }
    }

    LaunchedEffect(Unit) { viewModel.refreshTelemetry() }

    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = if (isFa) {
        when (hour) {
            in 4..11 -> "صبح بخیر"
            in 12..16 -> "ظهر بخیر"
            in 17..20 -> "عصر بخیر"
            else -> "شب بخیر"
        }
    } else {
        when (hour) {
            in 4..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            in 17..20 -> "Good Evening"
            else -> "Good Night"
        }
    }

    val quickActions = remember {
        listOf(
            QuickActionTile("chat", "گفتگوی هوشمند", "AI Chat", "صوتی و متنی", Icons.AutoMirrored.Filled.Chat, NeonPurple),
            QuickActionTile("vision", "بینایی و OCR", "Vision & OCR", "متن فارسی و فایل", Icons.Default.Visibility, HolographicCyan),
            QuickActionTile("productivity", "کارها و یادداشت", "Notes & Tasks", "روتین و حافظه", Icons.Default.TaskAlt, CyberGold),
            QuickActionTile("dubbing", "دوبله و رسانه", "Dubbing Studio", "ترجمه و خروجی MP4", Icons.Default.Movie, CyberMagenta),
            QuickActionTile("world", "وب، اخبار و گوشی", "Web & Control", "اخبار، خانه، مالی", Icons.Default.Public, ElectricViolet),
            QuickActionTile("safety", "ایمنی و اضطراری", "Safety Hub", "سفر امن و GPS", Icons.Default.Shield, EmeraldPulse),
            QuickActionTile("settings", "تنظیمات و API", "Settings & API", "کلید، صدا، پشتیبان", Icons.Default.Tune, TextSecondary)
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Command Header Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(DeepPurpleSurface)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_jarvis_core_banner_1796055723906),
                    contentDescription = "بنر فرماندهی جرویس",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.32f)
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianBlack.copy(alpha = 0.55f),
                                    DeepPurpleSurface.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = settings.assistantName,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = NeonPurple
                            )
                            Text(
                                text = "$greeting — ${LanguageHelper.formatJalaliDate()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        JarvisStatusPill(
                            text = if (telemetry.isOnline && !settings.offlineModeForced) {
                                if (isFa) "آنلاین • ${telemetry.networkTypeFa}" else "Online"
                            } else {
                                if (isFa) "آفلاین" else "Offline"
                            },
                            color = if (telemetry.isOnline && !settings.offlineModeForced) EmeraldPulse else CyberGold
                        )
                    }

                    JarvisHolographicCore(
                        isActive = isListening || wakeRunning,
                        isSpeaking = isSpeaking,
                        amplitude = if (isListening) micRms else speechAmp,
                        size = 148.dp,
                        onClick = {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )

                    Text(
                        text = when {
                            isListening -> if (isFa) "در حال شنیدن فرمان شما..." else "Listening..."
                            isSpeaking -> if (isFa) "در حال پاسخ صوتی..." else "Speaking..."
                            else -> if (isFa) "برای فرمان صوتی هسته را لمس کنید" else "Tap the core for voice command"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = HolographicCyan
                    )

                    // Telemetry & Weather Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JarvisStatusPill(
                            text = if (isFa) "باتری ${LanguageHelper.toPersianDigits(telemetry.batteryPercent.toString())}٪" else "Bat ${telemetry.batteryPercent}%",
                            color = if (telemetry.batteryPercent <= 20) CrimsonAlert else ElectricViolet,
                            icon = Icons.Default.BatteryChargingFull
                        )
                        JarvisStatusPill(
                            text = if (wakeRunning) "Wake-Word فعال" else "Wake-Word خاموش",
                            color = if (wakeRunning) EmeraldPulse else TextMuted,
                            icon = Icons.Default.Mic
                        )
                        if (weather != null) {
                            JarvisStatusPill(
                                text = "${weather!!.city}: ${weather!!.temperatureC}°C",
                                color = CyberGold,
                                icon = Icons.Default.WbSunny
                            )
                        }
                        JarvisStatusPill(
                            text = if (isFa) "کارهای باز: ${LanguageHelper.toPersianDigits(tasks.count { !it.isCompleted }.toString())}" else "Open: ${tasks.count { !it.isCompleted }}",
                            color = NeonPurple,
                            icon = Icons.Default.Checklist
                        )
                    }
                }
            }
        }

        // Smart Modes Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isFa) "حالت‌های هوشمند (Smart Modes)" else "Smart Modes",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmartMode.entries.forEach { mode ->
                        val selected = settings.smartMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.updateSmartMode(mode) },
                            label = { Text(if (isFa) mode.titleFa else mode.titleEn) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricViolet,
                                selectedLabelColor = TextPrimary,
                                containerColor = DeepPurpleSurface,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = NeonBorder
                            )
                        )
                    }
                }
                Text(
                    text = if (isFa) settings.smartMode.descriptionFa else settings.smartMode.descriptionEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        // Quick Actions Grid (2 columns)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isFa) "مرکز کنترل ماژول‌ها" else "Command Center Modules",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                quickActions.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { tile ->
                            JarvisGlassCard(
                                onClick = { onNavigate(tile.route) },
                                borderColor = tile.accent.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tile_${tile.route}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = tile.accent.copy(alpha = 0.16f),
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = tile.icon,
                                                contentDescription = tile.titleFa,
                                                tint = tile.accent,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = if (isFa) tile.titleFa else tile.titleEn,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = tile.subtitleFa,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Morning Wake-Up Quick Launcher & Alarm Status
        item {
            JarvisGlassCard(
                borderColor = CyberGold.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isFa) "تجربه بیدارباش صبحگاهی" else "Morning Wake-Up Experience",
                            style = MaterialTheme.typography.titleMedium,
                            color = CyberGold
                        )
                        val timeText = "%02d:%02d".format(settings.alarmHour, settings.alarmMinute)
                        Text(
                            text = if (settings.alarmEnabled) {
                                "آلارم فعال برای ساعت ${LanguageHelper.toPersianDigits(timeText)}"
                            } else "آلارم غیرفعال است",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    Button(
                        onClick = {
                            context.startActivity(Intent(context, WakeUpActivity::class.java))
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("launch_wakeup_preview_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepRoyalPurple),
                        border = BorderStroke(1.dp, CyberGold)
                    ) {
                        Icon(Icons.Default.Alarm, contentDescription = null, tint = CyberGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اجرای بیدارباش", color = TextPrimary)
                    }
                }
            }
        }
    }
}
