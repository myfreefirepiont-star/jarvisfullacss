package com.example.data.remote

import com.example.domain.AiStreamEvent
import com.example.domain.ConfidenceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class GeminiInlinePart(
    val mimeType: String,
    val base64Data: String
)

data class GeminiRequestTurn(
    val role: String, // "user" or "model"
    val text: String,
    val inlineParts: List<GeminiInlinePart> = emptyList()
)

class GeminiApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(apiKey: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("کلید Gemini خالی است."))
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model?key=$apiKey"
        val req = Request.Builder().url(url).get().build()
        try {
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (res.isSuccessful) {
                    val obj = JSONObject(body)
                    val display = obj.optString("displayName", model)
                    Result.success("اتصال موفق به $display")
                } else {
                    Result.failure(Exception(parseErrorMessage(res.code, body)))
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("خطای شبکه در تست اتصال: ${e.localizedMessage}"))
        }
    }

    fun streamChat(
        apiKey: String,
        model: String,
        systemPrompt: String,
        turns: List<GeminiRequestTurn>,
        includeTools: Boolean = true
    ): Flow<AiStreamEvent> = callbackFlow {
        if (apiKey.isBlank()) {
            trySend(
                AiStreamEvent.Error(
                    "کلید API جمنای تنظیم نشده است. لطفاً در تنظیمات یا پنل Secrets کلید خود را ثبت کنید.",
                    "Gemini API key is not configured."
                )
            )
            close()
            return@callbackFlow
        }

        val payload = buildPayload(systemPrompt, turns, includeTools)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse&key=$apiKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        val call = client.newCall(req)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                trySend(
                    AiStreamEvent.Error(
                        "خطا در ارتباط با سرور جمنای: ${e.localizedMessage ?: "Timeout/Network"}",
                        "Network error connecting to Gemini: ${e.localizedMessage}"
                    )
                )
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        val errBody = res.body?.string().orEmpty()
                        val msg = parseErrorMessage(res.code, errBody)
                        trySend(AiStreamEvent.Error(msg, msg))
                        close()
                        return
                    }
                    val bodyStream = res.body?.byteStream()
                    if (bodyStream == null) {
                        trySend(AiStreamEvent.Error("پاسخ خالی از سرور دریافت شد.", "Empty response from server."))
                        close()
                        return
                    }

                    val accText = StringBuilder()
                    var promptTokens = 0
                    var outputTokens = 0
                    var toolEmitted = false

                    try {
                        BufferedReader(InputStreamReader(bodyStream, Charsets.UTF_8)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                val trimmed = line?.trim().orEmpty()
                                if (!trimmed.startsWith("data:")) continue
                                val jsonStr = trimmed.removePrefix("data:").trim()
                                if (jsonStr.isBlank() || jsonStr == "[DONE]") continue

                                val chunk = runCatching { JSONObject(jsonStr) }.getOrNull() ?: continue
                                chunk.optJSONObject("usageMetadata")?.let { usage ->
                                    promptTokens = maxOf(promptTokens, usage.optInt("promptTokenCount", 0))
                                    outputTokens = maxOf(outputTokens, usage.optInt("candidatesTokenCount", 0))
                                }
                                val candidates = chunk.optJSONArray("candidates") ?: continue
                                if (candidates.length() == 0) continue
                                val content = candidates.getJSONObject(0).optJSONObject("content") ?: continue
                                val parts = content.optJSONArray("parts") ?: continue
                                for (i in 0 until parts.length()) {
                                    val part = parts.getJSONObject(i)
                                    val fc = part.optJSONObject("functionCall")
                                    if (fc != null) {
                                        val toolName = fc.optString("name")
                                        val argsObj = fc.optJSONObject("args") ?: JSONObject()
                                        val argMap = mutableMapOf<String, String>()
                                        argsObj.keys().forEach { k ->
                                            argMap[k] = argsObj.opt(k)?.toString().orEmpty()
                                        }
                                        toolEmitted = true
                                        trySend(AiStreamEvent.ToolCallRequested(toolName, argMap))
                                    }
                                    val t = part.optString("text", "")
                                    if (t.isNotEmpty()) {
                                        accText.append(t)
                                        trySend(AiStreamEvent.Token(t))
                                    }
                                }
                            }
                        }
                        if (!toolEmitted || accText.isNotEmpty()) {
                            trySend(
                                AiStreamEvent.Completed(
                                    fullText = accText.toString(),
                                    promptTokens = promptTokens,
                                    outputTokens = outputTokens,
                                    providerName = "Gemini API",
                                    modelName = model,
                                    confidenceType = ConfidenceType.GENERATED_AI
                                )
                            )
                        }
                    } catch (e: Exception) {
                        trySend(
                            AiStreamEvent.Error(
                                "خطا در خواندن جریان پاسخ: ${e.localizedMessage}",
                                "Stream parsing error: ${e.localizedMessage}"
                            )
                        )
                    } finally {
                        close()
                    }
                }
            }
        })

        awaitClose { call.cancel() }
    }

    suspend fun generateOnce(
        apiKey: String,
        model: String,
        systemPrompt: String,
        turns: List<GeminiRequestTurn>
    ): Result<Pair<String, Pair<Int, Int>>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("کلید API جمنای تنظیم نشده است."))
        }
        val payload = buildPayload(systemPrompt, turns, includeTools = false)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        try {
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(Exception(parseErrorMessage(res.code, body)))
                }
                val obj = JSONObject(body)
                val usage = obj.optJSONObject("usageMetadata")
                val pTok = usage?.optInt("promptTokenCount", 0) ?: 0
                val oTok = usage?.optInt("candidatesTokenCount", 0) ?: 0
                val text = extractTextFromResponse(obj)
                Result.success(text to (pTok to oTok))
            }
        } catch (e: Exception) {
            Result.failure(Exception("خطای شبکه: ${e.localizedMessage}"))
        }
    }

    private fun extractTextFromResponse(obj: JSONObject): String {
        val candidates = obj.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            sb.append(parts.getJSONObject(i).optString("text", ""))
        }
        return sb.toString().trim()
    }

    private fun buildPayload(
        systemPrompt: String,
        turns: List<GeminiRequestTurn>,
        includeTools: Boolean
    ): JSONObject {
        val root = JSONObject()
        if (systemPrompt.isNotBlank()) {
            root.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
        }
        val contents = JSONArray()
        turns.forEach { turn ->
            val parts = JSONArray()
            if (turn.text.isNotBlank()) {
                parts.put(JSONObject().put("text", turn.text))
            }
            turn.inlineParts.forEach { media ->
                parts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", media.mimeType)
                            .put("data", media.base64Data)
                    )
                )
            }
            contents.put(
                JSONObject()
                    .put("role", if (turn.role == "assistant" || turn.role == "model") "model" else "user")
                    .put("parts", parts)
            )
        }
        root.put("contents", contents)

        if (includeTools) {
            root.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", buildToolDeclarations())))
        }
        return root
    }

    private fun buildToolDeclarations(): JSONArray {
        val decls = JSONArray()
        fun addTool(name: String, desc: String, params: List<Pair<String, String>>) {
            val props = JSONObject()
            val req = JSONArray()
            params.forEach { (pName, pDesc) ->
                props.put(pName, JSONObject().put("type", "STRING").put("description", pDesc))
                req.put(pName)
            }
            decls.put(
                JSONObject()
                    .put("name", name)
                    .put("description", desc)
                    .put(
                        "parameters",
                        JSONObject()
                            .put("type", "OBJECT")
                            .put("properties", props)
                            .put("required", req)
                    )
            )
        }

        addTool("create_note", "Save a new note for the user", listOf("title" to "Note title", "content" to "Note body"))
        addTool("create_task", "Create a new task/to-do item", listOf("title" to "Task title", "priority" to "HIGH, MEDIUM, or LOW"))
        addTool("set_reminder", "Schedule a reminder after N minutes", listOf("title" to "Reminder title", "minutesFromNow" to "Minutes from now as integer"))
        addTool("save_memory", "Save an approved user preference or long-term fact", listOf("category" to "PREFERENCE or FACT", "content" to "Memory text"))
        addTool("search_web", "Search live web information and return real URLs", listOf("query" to "Search query"))
        addTool("get_news", "Fetch latest news headlines by topic", listOf("topic" to "tech, science, world, business, sports, or persian"))
        addTool("launch_app", "Launch an installed Android application by name", listOf("appName" to "App name or package"))
        addTool("open_device_settings", "Open Android device settings screen", listOf("target" to "wifi, bluetooth, display, battery, sound"))
        addTool("toggle_flashlight", "Turn phone flashlight on or off", listOf("state" to "on or off"))
        addTool("get_device_status", "Get current battery, storage, RAM, and network status", emptyList())
        addTool("calculate_expression", "Evaluate a mathematical expression", listOf("expression" to "Math expression"))
        addTool("get_currency_rates", "Get live currency exchange rates", listOf("base" to "3-letter currency code like USD or EUR"))
        addTool("send_message_confirm", "Request user confirmation before sending SMS/message", listOf("recipient" to "Phone or contact", "message" to "Message text"))
        addTool("make_call_confirm", "Request user confirmation before dialing a phone number", listOf("recipient" to "Phone number or contact"))
        return decls
    }

    private fun parseErrorMessage(code: Int, body: String): String {
        val apiMsg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return when (code) {
            400 -> "درخواست نامعتبر به جمنای: $apiMsg"
            401, 403 -> "کلید API جمنای نامعتبر یا غیرمجاز است (کد $code)."
            429 -> "محدودیت تعداد درخواست (Rate Limit) جمنای پر شده است. کمی صبر کنید."
            in 500..599 -> "خطای موقت سرور گوگل جمنای ($code)."
            else -> "خطای API ($code): ${apiMsg.ifBlank { body.take(160) }}"
        }
    }
}
