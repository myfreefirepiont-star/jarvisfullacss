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

/**
 * OpenAI-compatible REST / SSE provider (supports OpenAI, OpenRouter, Groq, Together, local Ollama).
 */
class OpenAiCompatibleClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(baseUrl: String, apiKey: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() && !baseUrl.contains("localhost") && !baseUrl.contains("127.0.0.1")) {
            return@withContext Result.failure(IllegalArgumentException("کلید API ارائه‌دهنده دوم خالی است."))
        }
        val endpoint = "${baseUrl.trimEnd('/')}/models"
        val builder = Request.Builder().url(endpoint).get()
        if (apiKey.isNotBlank()) builder.addHeader("Authorization", "Bearer $apiKey")
        try {
            client.newCall(builder.build()).execute().use { res ->
                if (res.isSuccessful) {
                    Result.success("اتصال موفق به $baseUrl (مدل: $model)")
                } else {
                    Result.failure(Exception("خطای اتصال (${res.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("خطای شبکه: ${e.localizedMessage}"))
        }
    }

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        messages: List<Pair<String, String>>
    ): Flow<AiStreamEvent> = callbackFlow {
        val msgArr = JSONArray()
        if (systemPrompt.isNotBlank()) {
            msgArr.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        messages.forEach { (role, content) ->
            val r = if (role == "model" || role == "assistant") "assistant" else "user"
            msgArr.put(JSONObject().put("role", r).put("content", content))
        }

        val payload = JSONObject()
            .put("model", model)
            .put("stream", true)
            .put("messages", msgArr)

        val endpoint = "${baseUrl.trimEnd('/')}/chat/completions"
        val reqBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody(jsonMedia))
        if (apiKey.isNotBlank()) reqBuilder.addHeader("Authorization", "Bearer $apiKey")

        val call = client.newCall(reqBuilder.build())
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                trySend(AiStreamEvent.Error("خطای ارتباط با سرور: ${e.localizedMessage}", "Connection error: ${e.localizedMessage}"))
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        val err = res.body?.string().orEmpty().take(180)
                        trySend(AiStreamEvent.Error("خطای API (${res.code}): $err", "API error (${res.code})"))
                        close()
                        return
                    }
                    val stream = res.body?.byteStream()
                    if (stream == null) {
                        trySend(AiStreamEvent.Error("پاسخ خالی دریافت شد.", "Empty response."))
                        close()
                        return
                    }
                    val sb = StringBuilder()
                    try {
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                val trimmed = line?.trim().orEmpty()
                                if (!trimmed.startsWith("data:")) continue
                                val data = trimmed.removePrefix("data:").trim()
                                if (data == "[DONE]") break
                                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                                val choices = obj.optJSONArray("choices") ?: continue
                                if (choices.length() == 0) continue
                                val delta = choices.getJSONObject(0).optJSONObject("delta") ?: continue
                                val token = delta.optString("content", "")
                                if (token.isNotEmpty()) {
                                    sb.append(token)
                                    trySend(AiStreamEvent.Token(token))
                                }
                            }
                        }
                        trySend(
                            AiStreamEvent.Completed(
                                fullText = sb.toString(),
                                providerName = "OpenAI-Compatible",
                                modelName = model,
                                confidenceType = ConfidenceType.GENERATED_AI
                            )
                        )
                    } catch (e: Exception) {
                        trySend(AiStreamEvent.Error("خطا در جریان داده: ${e.localizedMessage}", "Stream error"))
                    } finally {
                        close()
                    }
                }
            }
        })
        awaitClose { call.cancel() }
    }
}
