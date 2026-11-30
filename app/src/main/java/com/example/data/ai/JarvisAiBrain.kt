package com.example.data.ai

import com.example.data.local.ApiUsageEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisSettingsState
import com.example.data.local.SecureKeyStoreManager
import com.example.data.remote.GeminiApiClient
import com.example.data.remote.GeminiInlinePart
import com.example.data.remote.GeminiRequestTurn
import com.example.data.remote.OpenAiCompatibleClient
import com.example.domain.AiProviderType
import com.example.domain.AiStreamEvent
import com.example.domain.AppLanguage
import com.example.domain.ConfidenceType
import com.example.domain.LanguageHelper
import com.example.domain.SensitiveActionRequest
import com.example.domain.SmartMode
import com.example.service.device.DeviceControlManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class JarvisAiBrain(
    private val db: JarvisDatabase,
    private val keyStore: SecureKeyStoreManager,
    private val geminiClient: GeminiApiClient,
    private val openAiClient: OpenAiCompatibleClient,
    private val toolExecutor: JarvisToolExecutor,
    private val offlineEngine: OfflineFallbackEngine,
    private val deviceControl: DeviceControlManager
) {

    fun sendStreamingMessage(
        sessionId: String,
        userText: String,
        settings: JarvisSettingsState,
        imageBase64: String? = null,
        onSensitiveAction: (SensitiveActionRequest) -> Unit
    ): Flow<AiStreamEvent> = flow {
        val detectedLang = if (settings.language == AppLanguage.AUTO) {
            LanguageHelper.detectLanguage(userText)
        } else {
            settings.language
        }

        val telemetry = deviceControl.getTelemetry()
        val isOfflineMode = settings.offlineModeForced ||
            settings.smartMode == SmartMode.OFFLINE ||
            settings.activeProvider == AiProviderType.LOCAL_OFFLINE ||
            !telemetry.isOnline

        if (isOfflineMode) {
            val reason = when {
                settings.offlineModeForced || settings.smartMode == SmartMode.OFFLINE -> "حالت آفلاین فعال است"
                !telemetry.isOnline -> "اینترنت متصل نیست"
                else -> "موتور آفلاین انتخاب شده"
            }
            val reply = offlineEngine.handleLocalCommand(userText, settings.assistantName, reason)
            emit(AiStreamEvent.Token(reply))
            emit(
                AiStreamEvent.Completed(
                    fullText = reply,
                    providerName = "Local Offline Engine",
                    modelName = "deterministic-local",
                    confidenceType = ConfidenceType.LOCAL_OFFLINE
                )
            )
            return@flow
        }

        val systemPrompt = buildSystemPrompt(settings, detectedLang)
        val recentHistory = db.chatDao().getRecentMessages(sessionId, 12).reversed()

        val geminiKey = keyStore.resolveGeminiApiKey()
        val openAiKey = keyStore.resolveOpenAiApiKey()

        val tryGeminiFirst = settings.activeProvider == AiProviderType.GEMINI && settings.geminiEnabled

        if (tryGeminiFirst && geminiKey.isNotBlank()) {
            val turns = recentHistory.map { msg ->
                GeminiRequestTurn(role = msg.role, text = msg.content)
            } + GeminiRequestTurn(
                role = "user",
                text = userText,
                inlineParts = if (!imageBase64.isNullOrBlank()) {
                    listOf(GeminiInlinePart("image/jpeg", imageBase64))
                } else emptyList()
            )

            var hadError = false
            var errorMsg = ""
            var accumulated = StringBuilder()

            geminiClient.streamChat(
                apiKey = geminiKey,
                model = settings.geminiModel,
                systemPrompt = systemPrompt,
                turns = turns,
                includeTools = true
            ).collect { event ->
                when (event) {
                    is AiStreamEvent.Token -> {
                        accumulated.append(event.text)
                        emit(event)
                    }
                    is AiStreamEvent.ToolCallRequested -> {
                        val outcome = toolExecutor.executeTool(
                            toolName = event.toolName,
                            args = event.args,
                            assistantName = settings.assistantName,
                            memoryEnabled = settings.memoryEnabled && settings.smartMode != SmartMode.SECURITY
                        )
                        when (outcome) {
                            is ToolDispatchOutcome.Executed -> {
                                val toolNotice = "\n\n⚙️ [ابزار: ${event.toolName}]\n${outcome.summaryText}"
                                accumulated.append(toolNotice)
                                emit(AiStreamEvent.Token(toolNotice))
                            }
                            is ToolDispatchOutcome.RequiresConfirmation -> {
                                onSensitiveAction(outcome.request)
                                val askNote = "\n\n🛡️ [نیاز به تایید شما] درخواست «${outcome.request.actionDescriptionFa}» برای تایید نمایش داده شد."
                                accumulated.append(askNote)
                                emit(AiStreamEvent.Token(askNote))
                            }
                        }
                    }
                    is AiStreamEvent.Completed -> {
                        val totalText = if (accumulated.isNotEmpty()) accumulated.toString() else event.fullText
                        recordUsage(
                            provider = "Gemini",
                            model = settings.geminiModel,
                            promptTokens = event.promptTokens,
                            outputTokens = event.outputTokens
                        )
                        emit(
                            event.copy(
                                fullText = totalText,
                                providerName = "Gemini API",
                                modelName = settings.geminiModel
                            )
                        )
                    }
                    is AiStreamEvent.Error -> {
                        hadError = true
                        errorMsg = event.messageFa
                    }
                }
            }

            if (!hadError) return@flow

            // Fallback to OpenAI-compatible if enabled and configured
            if (settings.autoFallbackEnabled && settings.openAiEnabled && openAiKey.isNotBlank()) {
                val fallbackNotice = "⚠️ جمنای در دسترس نبود ($errorMsg). انتقال خودکار به ارائه‌دهنده پشتیبان...\n\n"
                emit(AiStreamEvent.Token(fallbackNotice))
                streamViaOpenAi(settings, openAiKey, systemPrompt, recentHistory, userText, fallbackNotice)
                    .collect { emit(it) }
                return@flow
            } else {
                val localReply = offlineEngine.handleLocalCommand(userText, settings.assistantName, errorMsg)
                emit(AiStreamEvent.Error(errorMsg, errorMsg))
                emit(AiStreamEvent.Token(localReply))
                emit(
                    AiStreamEvent.Completed(
                        fullText = localReply,
                        providerName = "Offline Fallback",
                        modelName = "local",
                        confidenceType = ConfidenceType.ERROR_NOTICE
                    )
                )
                return@flow
            }
        }

        // Direct OpenAI-Compatible provider path
        if ((settings.activeProvider == AiProviderType.OPENAI_COMPATIBLE || geminiKey.isBlank()) &&
            settings.openAiEnabled && (openAiKey.isNotBlank() || settings.openAiBaseUrl.contains("localhost"))
        ) {
            streamViaOpenAi(settings, openAiKey, systemPrompt, recentHistory, userText, "")
                .collect { emit(it) }
            return@flow
        }

        // No API key configured at all -> honest message + local tools
        val noKeyMsg = if (detectedLang == AppLanguage.FA) {
            "کلید API تنظیم نشده است"
        } else {
            "API key not configured"
        }
        val fallback = offlineEngine.handleLocalCommand(userText, settings.assistantName, noKeyMsg)
        emit(AiStreamEvent.Token(fallback))
        emit(
            AiStreamEvent.Completed(
                fullText = fallback,
                providerName = "Local Offline Engine",
                modelName = "no-api-key",
                confidenceType = ConfidenceType.LOCAL_OFFLINE
            )
        )
    }

    private fun streamViaOpenAi(
        settings: JarvisSettingsState,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessageEntity>,
        userText: String,
        prefix: String
    ): Flow<AiStreamEvent> = flow {
        val msgs = history.map { it.role to it.content } + ("user" to userText)
        val acc = StringBuilder(prefix)
        openAiClient.streamChat(
            baseUrl = settings.openAiBaseUrl,
            apiKey = apiKey,
            model = settings.openAiModel,
            systemPrompt = systemPrompt,
            messages = msgs
        ).collect { ev ->
            when (ev) {
                is AiStreamEvent.Token -> {
                    acc.append(ev.text)
                    emit(ev)
                }
                is AiStreamEvent.Completed -> {
                    recordUsage("OpenAI-Compatible", settings.openAiModel, 150, acc.length / 4)
                    emit(ev.copy(fullText = acc.toString()))
                }
                is AiStreamEvent.Error -> emit(ev)
                else -> Unit
            }
        }
    }

    suspend fun analyzeImageOrDocument(
        prompt: String,
        imagesBase64: List<String>,
        settings: JarvisSettingsState
    ): Result<String> {
        val key = keyStore.resolveGeminiApiKey()
        if (key.isBlank()) {
            return Result.failure(IllegalStateException("برای تحلیل تصویر و OCR فارسی، کلید Gemini API در تنظیمات لازم است."))
        }
        if (imagesBase64.isEmpty()) {
            return Result.failure(IllegalArgumentException("تصویری انتخاب نشده است."))
        }
        val sys = """
            You are ${settings.assistantName}, a precise multimodal Vision and Persian/Arabic/English OCR engine.
            - Extract all visible Persian, Arabic, English, and mixed text verbatim without fabricating words.
            - If any part is blurry or low confidence, explicitly state which portion is uncertain.
            - Respond clearly in the user's language (Persian by default).
        """.trimIndent()
        val parts = imagesBase64.map { GeminiInlinePart("image/jpeg", it) }
        val res = geminiClient.generateOnce(
            apiKey = key,
            model = settings.geminiModel,
            systemPrompt = sys,
            turns = listOf(GeminiRequestTurn("user", prompt, parts))
        )
        return res.map { (text, tokens) ->
            recordUsage("Gemini Vision", settings.geminiModel, tokens.first, tokens.second)
            text
        }
    }

    suspend fun runQuickPrompt(prompt: String, settings: JarvisSettingsState): Result<String> {
        val key = keyStore.resolveGeminiApiKey()
        if (key.isBlank()) return Result.failure(IllegalStateException("کلید API جمنای تنظیم نشده است."))
        val res = geminiClient.generateOnce(
            apiKey = key,
            model = settings.geminiModel,
            systemPrompt = buildSystemPrompt(settings, settings.language),
            turns = listOf(GeminiRequestTurn("user", prompt))
        )
        return res.map { (text, tokens) ->
            recordUsage("Gemini", settings.geminiModel, tokens.first, tokens.second)
            text
        }
    }

    private suspend fun buildSystemPrompt(settings: JarvisSettingsState, lang: AppLanguage): String {
        val memories = if (settings.memoryEnabled && settings.smartMode != SmartMode.SECURITY) {
            db.memoryDao().getApprovedMemories().take(15).joinToString("\n") { "- [${it.category}] ${it.content}" }
        } else ""

        val lengthRule = if (settings.detailedResponses) {
            "Provide clear, helpful, well-structured answers."
        } else {
            "Keep answers concise and to the point (2-4 sentences)."
        }

        return buildString {
            appendLine("You are ${settings.assistantName}, a calm, intelligent, respectful, futuristic AI assistant.")
            appendLine("Active Smart Mode: ${settings.smartMode.titleEn} — ${settings.smartMode.systemBehaviorPrompt}")
            appendLine("Language rule: Automatically match the user's language (Persian or English). Default to fluent, natural Iranian Persian when ambiguous.")
            appendLine("Honesty rule: Clearly distinguish verified tool outputs/web URLs from generated AI reasoning. Never fabricate tool results, OCR text, news, or citations.")
            appendLine(lengthRule)
            if (memories.isNotBlank()) {
                appendLine("\nUser-approved persistent memories:")
                appendLine(memories)
            }
        }
    }

    private suspend fun recordUsage(provider: String, model: String, promptTokens: Int, outputTokens: Int) {
        val ratePer1MInput = if (model.contains("pro", ignoreCase = true)) 1.25 else 0.10
        val ratePer1MOutput = if (model.contains("pro", ignoreCase = true)) 5.0 else 0.40
        val estCost = (promptTokens / 1_000_000.0) * ratePer1MInput + (outputTokens / 1_000_000.0) * ratePer1MOutput
        db.apiUsageDao().insert(
            ApiUsageEntity(
                provider = provider,
                model = model,
                promptTokens = promptTokens,
                outputTokens = outputTokens,
                estimatedCostUsd = estCost
            )
        )
    }
}
