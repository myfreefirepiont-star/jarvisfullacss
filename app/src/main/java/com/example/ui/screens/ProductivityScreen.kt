package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.LanguageHelper
import com.example.ui.JarvisMainViewModel
import com.example.ui.theme.*

@Composable
fun ProductivityScreen(
    viewModel: JarvisMainViewModel
) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val routineLogs by viewModel.routineLogs.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var tab by remember { mutableIntStateOf(0) } // 0: Notes, 1: Tasks, 2: Reminders, 3: Routines, 4: Memory

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        ScrollableTabRow(
            selectedTabIndex = tab,
            containerColor = DeepPurpleSurface,
            contentColor = NeonPurple,
            edgePadding = 4.dp
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("یادداشت‌ها") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("کارها") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("یادآورها") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("روتین‌ها") })
            Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("حافظه") })
        }

        Spacer(Modifier.height(10.dp))

        when (tab) {
            0 -> {
                var title by remember { mutableStateOf("") }
                var body by remember { mutableStateOf("") }
                var search by remember { mutableStateOf("") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("عنوان یادداشت") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("متن یادداشت") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            JarvisPrimaryButton(
                                text = "ذخیره یادداشت",
                                icon = Icons.Default.NoteAdd,
                                modifier = Modifier.fillMaxWidth().testTag("save_note_btn"),
                                onClick = {
                                    viewModel.saveNote(title, body)
                                    title = ""; body = ""
                                }
                            )
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            label = { Text("جستجو در یادداشت‌ها") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val filtered = notes.filter { search.isBlank() || it.title.contains(search, true) || it.content.contains(search, true) }
                    items(filtered, key = { it.id }) { n ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(n.title, style = MaterialTheme.typography.titleMedium, color = if (n.isPinned) CyberGold else TextPrimary)
                                Row {
                                    IconButton(onClick = { viewModel.toggleNotePin(n) }) {
                                        Icon(Icons.Default.PushPin, contentDescription = "پین", tint = if (n.isPinned) CyberGold else TextMuted)
                                    }
                                    IconButton(onClick = { viewModel.summarizeNoteWithAi(n) }) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = "خلاصه AI", tint = HolographicCyan)
                                    }
                                    IconButton(onClick = { viewModel.deleteNote(n.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonAlert)
                                    }
                                }
                            }
                            JarvisBidiText(text = n.content, style = MaterialTheme.typography.bodyMedium)
                            if (!n.aiSummary.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text("خلاصه هوش مصنوعی: ${n.aiSummary}", style = MaterialTheme.typography.labelLarge, color = HolographicCyan)
                            }
                        }
                    }
                }
            }

            1 -> {
                var taskTitle by remember { mutableStateOf("") }
                var priority by remember { mutableStateOf("MEDIUM") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(value = taskTitle, onValueChange = { taskTitle = it }, label = { Text("عنوان کار جدید") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("HIGH" to "فوری", "MEDIUM" to "عادی", "LOW" to "کم").forEach { (p, lbl) ->
                                    FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(lbl) })
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            JarvisPrimaryButton(
                                text = "افزودن کار",
                                icon = Icons.Default.AddTask,
                                modifier = Modifier.fillMaxWidth().testTag("add_task_btn"),
                                onClick = {
                                    viewModel.addTask(taskTitle, priority)
                                    taskTitle = ""
                                }
                            )
                        }
                    }
                    items(tasks, key = { it.id }) { t ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(checked = t.isCompleted, onCheckedChange = { viewModel.toggleTaskDone(t) })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleMedium, color = if (t.isCompleted) TextMuted else TextPrimary)
                                    Text("اولویت: ${t.priority} • ${t.category}", style = MaterialTheme.typography.labelSmall, color = NeonPurple)
                                }
                                IconButton(onClick = { viewModel.deleteTask(t.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonAlert)
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                var remTitle by remember { mutableStateOf("") }
                var minsText by remember { mutableStateOf("15") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(value = remTitle, onValueChange = { remTitle = it }, label = { Text("متن یادآور") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = minsText, onValueChange = { minsText = it }, label = { Text("چند دقیقه دیگر؟") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            JarvisPrimaryButton(
                                text = "تنظیم یادآور واقعی",
                                icon = Icons.Default.NotificationsActive,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    viewModel.addReminder(remTitle, minsText.toIntOrNull() ?: 15)
                                    remTitle = ""
                                }
                            )
                        }
                    }
                    items(reminders, key = { it.id }) { r ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(r.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("زمان: ${LanguageHelper.formatTime(r.triggerAtMillis, true)}", style = MaterialTheme.typography.labelSmall, color = CyberGold)
                                }
                                IconButton(onClick = { viewModel.deleteReminder(r.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "لغو یادآور", tint = CrimsonAlert)
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                var rName by remember { mutableStateOf("") }
                var rSteps by remember { mutableStateOf("") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("ساخت روتین خودکار", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = rName, onValueChange = { rName = it }, label = { Text("نام روتین") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = rSteps, onValueChange = { rSteps = it }, label = { Text("مراحل (با | جدا کنید)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            JarvisPrimaryButton(
                                text = "ذخیره روتین",
                                icon = Icons.Default.PlaylistAdd,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    viewModel.saveRoutine(rName, "CUSTOM", 8, 0, rSteps)
                                    rName = ""; rSteps = ""
                                }
                            )
                        }
                    }
                    items(routines, key = { it.id }) { r ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(r.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(r.stepsPipeSeparated.replace("|", " ← "), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                                Switch(checked = r.isEnabled, onCheckedChange = { viewModel.toggleRoutineEnabled(r) })
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.executeRoutine(r) }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("اجرای فوری")
                                }
                                OutlinedButton(onClick = { viewModel.deleteRoutine(r.id) }) {
                                    Text("حذف", color = CrimsonAlert)
                                }
                            }
                        }
                    }
                    if (routineLogs.isNotEmpty()) {
                        item { Text("تاریخچه اجرا", style = MaterialTheme.typography.titleMedium, color = HolographicCyan) }
                        items(routineLogs.take(5), key = { it.id }) { log ->
                            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text("${log.routineName} • ${LanguageHelper.formatTime(log.executedAt, true)}", style = MaterialTheme.typography.labelLarge, color = EmeraldPulse)
                                Text(log.summary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            else -> {
                var memContent by remember { mutableStateOf("") }
                var memCat by remember { mutableStateOf("PREFERENCE") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("حافظه کنترل‌شده کاربر", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                                Switch(checked = settings.memoryEnabled, onCheckedChange = { viewModel.updateMemoryEnabled(it) })
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = memContent, onValueChange = { memContent = it }, label = { Text("ثبت نکته یا ترجیح جدید") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("PREFERENCE" to "ترجیح", "FACT" to "نکته", "ROUTINE" to "عادت").forEach { (c, lbl) ->
                                    FilterChip(selected = memCat == c, onClick = { memCat = c }, label = { Text(lbl) })
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                JarvisPrimaryButton(
                                    text = "افزودن",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        viewModel.saveMemory(memCat, memContent)
                                        memContent = ""
                                    }
                                )
                                OutlinedButton(
                                    onClick = { viewModel.clearAllMemories() },
                                    modifier = Modifier.weight(1f)
                                ) { Text("پاک کردن همه", color = CrimsonAlert) }
                            }
                        }
                    }
                    items(memories, key = { it.id }) { m ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.category, style = MaterialTheme.typography.labelSmall, color = HolographicCyan)
                                    JarvisBidiText(text = m.content)
                                }
                                IconButton(onClick = { viewModel.deleteMemory(m.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف حافظه", tint = CrimsonAlert)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
