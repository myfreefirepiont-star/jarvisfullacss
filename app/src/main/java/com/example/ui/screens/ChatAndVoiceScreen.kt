package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.ChatMessageEntity
import com.example.domain.AppLanguage
import com.example.domain.ConfidenceType
import com.example.domain.LanguageHelper
import com.example.ui.JarvisMainViewModel
import com.example.ui.theme.*

@Composable
fun ChatAndVoiceScreen(
    viewModel: JarvisMainViewModel
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sessions by viewModel.chatSessions.collectAsStateWithLifecycle()
    val activeSid by viewModel.currentSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.currentMessages.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingMessage.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partialVoice by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val micError by viewModel.micError.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeWordRunning.collectAsStateWithLifecycle()
    val searchResults by viewModel.chatSearchResults.collectAsStateWithLifecycle()

    val isFa = settings.language != AppLanguage.EN
    val clipboard = LocalClipboardManager.current

    var inputText by remember { mutableStateOf("") }
    var attachedImageUri by remember { mutableStateOf<Uri?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> attachedImageUri = uri }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVoiceCommand(speakReply = settings.voiceEnabled)
        else viewModel.showBanner("مجوز میکروفون رد شد.")
    }

    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Session bar & Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = { viewModel.startNewChatSession("گفتگوی جدید ${LanguageHelper.formatTime(isPersian = true)}") },
                modifier = Modifier.testTag("new_chat_button")
            ) {
                Icon(Icons.Default.AddComment, contentDescription = "گفتگوی جدید", tint = NeonPurple)
            }
            IconButton(onClick = { showSearchBar = !showSearchBar }) {
                Icon(Icons.Default.Search, contentDescription = "جستجو در گفتگو", tint = HolographicCyan)
            }
            IconButton(onClick = { viewModel.retryLastMessage() }) {
                Icon(Icons.Default.Refresh, contentDescription = "تلاش مجدد", tint = CyberGold)
            }
            IconButton(onClick = { viewModel.clearCurrentChat() }) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "پاک کردن گفتگو", tint = CrimsonAlert)
            }
            if (isSpeaking) {
                IconButton(onClick = { viewModel.stopSpeaking() }) {
                    Icon(Icons.Default.StopCircle, contentDescription = "توقف صدا", tint = CyberMagenta)
                }
            }
            Spacer(Modifier.weight(1f))
            FilterChip(
                selected = wakeRunning,
                onClick = { viewModel.toggleWakeWord(!wakeRunning) },
                label = { Text(if (wakeRunning) "Wake فعال" else "Wake خاموش", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }

        // Session Selector Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sessions.forEach { s ->
                val selected = s.id == activeSid
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.selectChatSession(s.id) },
                    label = { Text(s.title.take(22), style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (showSearchBar) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    viewModel.searchChatHistory(it)
                },
                label = { Text("جستجو در تاریخچه پیام‌ها") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (searchResults.isNotEmpty()) {
                Text(
                    text = "${searchResults.size} نتیجه پیدا شد:",
                    style = MaterialTheme.typography.labelSmall,
                    color = HolographicCyan
                )
                searchResults.take(3).forEach { r ->
                    Text(
                        text = "• ${r.content.take(80)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        if (micError != null) {
            Text(text = "⚠️ $micError", style = MaterialTheme.typography.labelSmall, color = CrimsonAlert)
        }
        if (isListening && partialVoice.isNotBlank()) {
            JarvisStatusPill(text = "شنیده شده: $partialVoice", color = HolographicCyan)
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && streamingText == null) {
                item {
                    JarvisEmptyState(
                        icon = Icons.Default.AutoAwesome,
                        title = "${settings.assistantName} آماده گفتگو است",
                        subtitle = if (isFa) {
                            "به فارسی یا انگلیسی بنویسید یا صحبت کنید. من ابزارهای واقعی گوشی، جستجوی وب، یادداشت، وظایف و بینایی را اجرا می‌کنم."
                        } else {
                            "Type or speak in Persian or English. I can run device tools, search the web, manage tasks, and analyze images."
                        }
                    )
                }
            }

            items(messages, key = { it.id }) { msg ->
                ChatBubbleItem(
                    msg = msg,
                    onCopy = {
                        clipboard.setText(AnnotatedString(msg.content))
                        viewModel.showBanner("متن کپی شد.")
                    },
                    onSpeak = { viewModel.speakText(msg.content) },
                    onStopSpeak = { viewModel.stopSpeaking() },
                    isSpeaking = isSpeaking
                )
            }

            if (streamingText != null) {
                item {
                    ChatBubbleItem(
                        msg = ChatMessageEntity(
                            sessionId = activeSid,
                            role = "assistant",
                            content = streamingText.orEmpty().ifBlank { "در حال تفکر..." },
                            providerName = settings.activeProvider.displayNameFa,
                            confidenceType = ConfidenceType.GENERATED_AI.name
                        ),
                        onCopy = {},
                        onSpeak = {},
                        onStopSpeak = {},
                        isSpeaking = false
                    )
                }
            }
        }

        // Attachment Preview
        if (attachedImageUri != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                AsyncImage(
                    model = attachedImageUri,
                    contentDescription = "تصویر پیوست",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Text("تصویر پیوست شد", style = MaterialTheme.typography.labelSmall, color = HolographicCyan)
                IconButton(onClick = { attachedImageUri = null }) {
                    Icon(Icons.Default.Close, contentDescription = "حذف پیوست", tint = CrimsonAlert)
                }
            }
        }

        // Input Composer
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = DeepPurpleSurface,
            border = BorderStroke(1.dp, NeonBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Default.Image, contentDescription = "پیوست تصویر", tint = NeonPurple)
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(if (isFa) "پیام یا فرمان خود را بنویسید..." else "Message J.A.R.V.I.S...") },
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                IconButton(
                    onClick = {
                        if (isListening) viewModel.stopVoiceInput()
                        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isListening) CyberMagenta.copy(alpha = 0.25f) else ElevatedPurple)
                        .testTag("chat_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = "ورودی صوتی",
                        tint = if (isListening) CyberMagenta else HolographicCyan
                    )
                }

                Spacer(Modifier.width(4.dp))

                IconButton(
                    enabled = !isGenerating && (inputText.isNotBlank() || attachedImageUri != null),
                    onClick = {
                        val txt = inputText
                        val img = attachedImageUri
                        inputText = ""
                        attachedImageUri = null
                        viewModel.sendChatMessage(txt, img, speakReply = settings.voiceEnabled)
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ElectricViolet)
                        .testTag("chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ارسال", tint = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    msg: ChatMessageEntity,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onStopSpeak: () -> Unit,
    isSpeaking: Boolean
) {
    val isUser = msg.role == "user"
    val bgColor = if (isUser) DeepRoyalPurple.copy(alpha = 0.72f) else ElevatedPurple.copy(alpha = 0.88f)
    val border = if (isUser) NeonPurple.copy(alpha = 0.5f) else HolographicCyan.copy(alpha = 0.35f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.Start else Alignment.End
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = bgColor,
            border = BorderStroke(1.dp, border),
            modifier = Modifier.widthIn(max = 340.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!msg.attachmentUri.isNullOrBlank()) {
                    AsyncImage(
                        model = Uri.parse(msg.attachmentUri),
                        contentDescription = "تصویر پیام",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                JarvisBidiText(
                    text = msg.content,
                    style = MaterialTheme.typography.bodyLarge
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val badge = when (msg.confidenceType) {
                        ConfidenceType.LOCAL_OFFLINE.name -> "آفلاین محلی"
                        ConfidenceType.VERIFIED_TOOL.name -> "کاربر / تاییدشده"
                        ConfidenceType.ERROR_NOTICE.name -> "هشدار اتصال"
                        else -> msg.modelName.ifBlank { "تولید هوش مصنوعی" }
                    }
                    Text(
                        text = "$badge • ${LanguageHelper.formatTime(msg.timestamp, isPersian = true)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )

                    if (!isUser) {
                        Row {
                            IconButton(onClick = onCopy, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "کپی", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { if (isSpeaking) onStopSpeak() else onSpeak() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Default.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "خواندن با صدا",
                                    tint = HolographicCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
