package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AppLanguage
import com.example.domain.DubbingStage
import com.example.domain.LanguageHelper
import com.example.ui.JarvisMainViewModel
import com.example.ui.theme.*
import java.io.File

@Composable
fun MediaAndDubbingScreen(
    viewModel: JarvisMainViewModel
) {
    val context = LocalContext.current
    val stage by viewModel.dubbingStage.collectAsStateWithLifecycle()
    val progress by viewModel.dubbingProgress.collectAsStateWithLifecycle()
    val cues by viewModel.dubbingCues.collectAsStateWithLifecycle()
    val outputVideoPath by viewModel.dubbingOutputPath.collectAsStateWithLifecycle()
    val srtPath by viewModel.dubbingSrtPath.collectAsStateWithLifecycle()
    val dubbingError by viewModel.dubbingError.collectAsStateWithLifecycle()
    val projects by viewModel.dubbingProjects.collectAsStateWithLifecycle()

    val isRecording by viewModel.isRecordingAudio.collectAsStateWithLifecycle()
    val playingUri by viewModel.playingMediaUri.collectAsStateWithLifecycle()
    val mediaRecords by viewModel.mediaRecords.collectAsStateWithLifecycle()

    var tab by remember { mutableIntStateOf(0) } // 0: Video Dubbing, 1: Audio Recorder & Media
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var targetLang by remember { mutableStateOf(AppLanguage.FA) }
    var recTitle by remember { mutableStateOf("") }
    var mediaSearch by remember { mutableStateOf("") }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedVideoUri = uri
    }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.toggleAudioRecording(recTitle)
        else viewModel.showBanner("مجوز میکروفون برای ضبط صدا لازم است.")
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        TabRow(selectedTabIndex = tab, containerColor = DeepPurpleSurface, contentColor = NeonPurple) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("استودیو دوبله ویدیو") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("ضبط صدا و رسانه") })
        }
        Spacer(Modifier.height(10.dp))

        if (tab == 0) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("دوبله و ترجمه هوشمند ویدیو (۱۱ مرحله واقعی)", style = MaterialTheme.typography.titleMedium, color = CyberMagenta)
                        Text(
                            "استخراج صدا ← پیاده‌سازی و تشخیص زبان (Gemini) ← ترجمه و زیرنویس SRT ← سنتز صدای دوبله ← میکس و خروجی MP4",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = targetLang == AppLanguage.FA, onClick = { targetLang = AppLanguage.FA }, label = { Text("دوبله به فارسی") })
                            FilterChip(selected = targetLang == AppLanguage.EN, onClick = { targetLang = AppLanguage.EN }, label = { Text("Dub to English") })
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            JarvisPrimaryButton(
                                text = "انتخاب ویدیو",
                                icon = Icons.Default.VideoLibrary,
                                modifier = Modifier.weight(1f).testTag("pick_video_button"),
                                onClick = {
                                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                }
                            )
                            if (selectedVideoUri != null) {
                                JarvisPrimaryButton(
                                    text = "شروع دوبله",
                                    icon = Icons.Default.AutoFixHigh,
                                    accentColor = CyberMagenta,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.startVideoDubbingPipeline(selectedVideoUri!!, targetLang) }
                                )
                            }
                        }
                    }
                }

                if (stage != DubbingStage.IDLE) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stage.titleFa, style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                                Text("${LanguageHelper.toPersianDigits(progress.toString())}٪", color = CyberGold)
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = CyberMagenta,
                                trackColor = ElevatedPurple
                            )
                            if (stage != DubbingStage.COMPLETED && stage != DubbingStage.FAILED) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = { viewModel.cancelDubbing() }) {
                                    Text("لغو عملیات", color = CrimsonAlert)
                                }
                            }
                            if (!dubbingError.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text("⚠️ $dubbingError", color = CrimsonAlert, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                if (cues.isNotEmpty()) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("ویرایش زیرنویس زمان‌بندی‌شده (${cues.size})", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                            Button(onClick = { viewModel.reExportDubbedVideo(targetLang) }) {
                                Text("بازتولید MP4")
                            }
                        }
                    }
                    items(cues, key = { it.index }) { cue ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "${cue.index}. [${cue.startMs}ms → ${cue.endMs}ms] ${cue.originalText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = cue.translatedText,
                                onValueChange = { viewModel.updateDubbingCueText(cue.index, it) },
                                label = { Text("متن دوبله") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (!outputVideoPath.isNullOrBlank()) {
                    item {
                        JarvisGlassCard(borderColor = EmeraldPulse.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                            Text("پیش‌نمایش و خروجی نهایی MP4", style = MaterialTheme.typography.titleMedium, color = EmeraldPulse)
                            Spacer(Modifier.height(8.dp))
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        val mc = MediaController(ctx)
                                        setMediaController(mc)
                                        setVideoPath(outputVideoPath)
                                        requestFocus()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        val file = File(outputVideoPath!!)
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "video/mp4"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "خروجی ویدیو دوبله"))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("اشتراک / ذخیره MP4") }

                                if (!srtPath.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            val file = File(srtPath!!)
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(share, "خروجی زیرنویس SRT"))
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("خروجی SRT") }
                                }
                            }
                        }
                    }
                }

                if (projects.isNotEmpty()) {
                    item { Text("پروژه‌های دوبله اخیر", style = MaterialTheme.typography.titleMedium, color = TextPrimary) }
                    items(projects, key = { it.id }) { p ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("${p.title} • ${p.stage}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(p.outputVideoPath ?: p.sourceVideoUri, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("ضبط صدای نام‌گذاری‌شده و مدیریت رسانه", style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = recTitle,
                            onValueChange = { recTitle = it },
                            label = { Text("نام دلخواه ضبط (مثلاً جلسه کاری)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        JarvisPrimaryButton(
                            text = if (isRecording) "توقف و ذخیره ضبط صدا" else "شروع ضبط صدا (میکروفون)",
                            icon = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            accentColor = if (isRecording) CrimsonAlert else ElectricViolet,
                            modifier = Modifier.fillMaxWidth().testTag("record_audio_btn"),
                            onClick = {
                                if (isRecording) {
                                    viewModel.toggleAudioRecording(recTitle)
                                    recTitle = ""
                                } else {
                                    micPerm.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        )
                        if (isRecording) {
                            Spacer(Modifier.height(6.dp))
                            JarvisStatusPill(text = "🔴 ضبط در حال انجام است...", color = CrimsonAlert)
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = mediaSearch,
                        onValueChange = { mediaSearch = it },
                        label = { Text("جستجوی ضبط‌ها با نام") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val filtered = mediaRecords.filter { mediaSearch.isBlank() || it.title.contains(mediaSearch, true) }
                items(filtered, key = { it.id }) { rec ->
                    val isPlayingThis = playingUri == rec.fileUri
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "${rec.mediaType} • ${(rec.durationMs / 1000)} ثانیه",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            IconButton(onClick = { viewModel.playOrStopMedia(rec.fileUri) }) {
                                Icon(
                                    imageVector = if (isPlayingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = "پخش",
                                    tint = HolographicCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
