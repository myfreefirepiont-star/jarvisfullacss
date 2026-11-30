package com.example.data.remote

import com.example.data.local.SmartDeviceEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real extensible Smart Home adapter supporting Home Assistant REST API & local HTTP Webhooks.
 * Never claims control unless HTTP 2xx response is verified.
 */
class SmartHomeRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testHomeAssistant(baseUrl: String, token: String): Result<String> = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank() || token.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("آدرس سرور Home Assistant یا توکن وارد نشده است."))
        }
        try {
            val req = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    Result.success("اتصال به Home Assistant برقرار است.")
                } else {
                    Result.failure(Exception("خطای احراز هویت یا سرور (${res.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("عدم دسترسی به سرور خانه هوشمند: ${e.localizedMessage}"))
        }
    }

    suspend fun toggleDevice(
        device: SmartDeviceEntity,
        turnOn: Boolean,
        haBaseUrl: String,
        haToken: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (device.protocol == "WEBHOOK") {
            if (!device.entityOrEndpoint.startsWith("http")) {
                return@withContext Result.failure(IllegalArgumentException("آدرس Webhook معتبر نیست."))
            }
            return@withContext try {
                val body = JSONObject().put("state", if (turnOn) "on" else "off").toString()
                val req = Request.Builder()
                    .url(device.entityOrEndpoint)
                    .post(body.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) Result.success("فرمان Webhook اجرا شد.")
                    else Result.failure(Exception("خطای Webhook (${res.code})"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        // Home Assistant REST API
        if (haBaseUrl.isBlank() || haToken.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("سرور Home Assistant پیکربندی نشده است. از تنظیمات خانه هوشمند آدرس و توکن را ثبت کنید.")
            )
        }
        val domain = when (device.deviceType) {
            "LIGHT" -> "light"
            "THERMOSTAT" -> "climate"
            else -> "switch"
        }
        val service = if (turnOn) "turn_on" else "turn_off"
        val url = "${haBaseUrl.trimEnd('/')}/api/services/$domain/$service"
        val payload = JSONObject().put("entity_id", device.entityOrEndpoint).toString()

        try {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $haToken")
                .post(payload.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    Result.success("${device.name} ${if (turnOn) "روشن" else "خاموش"} شد.")
                } else {
                    Result.failure(Exception("پاسخ ناموفق Home Assistant (${res.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("خطا در ارسال فرمان به دستگاه: ${e.localizedMessage}"))
        }
    }
}
