package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.data.local.JarvisDatabase
import com.example.data.local.MemoryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.TaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Handles local JSON backup export/restore via Android Storage Access Framework
 * and optional user-consented Cloud Endpoint (WebDAV / REST JSON Sync).
 */
class CloudBackupRepository(
    private val context: Context,
    private val db: JarvisDatabase
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("schemaVersion", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val notesArr = JSONArray()
        db.noteDao().getAllOnce().forEach { n ->
            notesArr.put(
                JSONObject()
                    .put("title", n.title)
                    .put("content", n.content)
                    .put("category", n.category)
                    .put("isPinned", n.isPinned)
                    .put("updatedAt", n.updatedAt)
            )
        }
        root.put("notes", notesArr)

        val tasksArr = JSONArray()
        db.taskDao().getOpenTasksOnce().forEach { t ->
            tasksArr.put(
                JSONObject()
                    .put("title", t.title)
                    .put("description", t.description)
                    .put("priority", t.priority)
                    .put("category", t.category)
                    .put("createdAt", t.createdAt)
            )
        }
        root.put("tasks", tasksArr)

        val memArr = JSONArray()
        db.memoryDao().getApprovedMemories().forEach { m ->
            memArr.put(
                JSONObject()
                    .put("category", m.category)
                    .put("content", m.content)
                    .put("updatedAt", m.updatedAt)
            )
        }
        root.put("memories", memArr)

        root.toString(2)
    }

    suspend fun exportToUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = buildBackupJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: return@withContext Result.failure(Exception("امکان نوشتن فایل پشتیبان وجود ندارد."))
            Result.success("فایل پشتیبان با موفقیت ذخیره شد.")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: return@withContext Result.failure(Exception("فایل قابل خواندن نیست."))
            restoreFromJson(raw)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreFromJson(raw: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(raw)
            var count = 0
            val notes = root.optJSONArray("notes")
            if (notes != null) {
                for (i in 0 until notes.length()) {
                    val o = notes.getJSONObject(i)
                    db.noteDao().upsert(
                        NoteEntity(
                            title = o.optString("title"),
                            content = o.optString("content"),
                            category = o.optString("category", "عمومی"),
                            isPinned = o.optBoolean("isPinned", false),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                    count++
                }
            }
            val tasks = root.optJSONArray("tasks")
            if (tasks != null) {
                for (i in 0 until tasks.length()) {
                    val o = tasks.getJSONObject(i)
                    db.taskDao().upsert(
                        TaskEntity(
                            title = o.optString("title"),
                            description = o.optString("description"),
                            priority = o.optString("priority", "MEDIUM"),
                            category = o.optString("category", "روزانه")
                        )
                    )
                    count++
                }
            }
            val mems = root.optJSONArray("memories")
            if (mems != null) {
                for (i in 0 until mems.length()) {
                    val o = mems.getJSONObject(i)
                    db.memoryDao().upsert(
                        MemoryEntity(
                            category = o.optString("category", "PREFERENCE"),
                            content = o.optString("content"),
                            isApproved = true
                        )
                    )
                    count++
                }
            }
            Result.success("$count مورد با موفقیت بازیابی شد.")
        } catch (e: Exception) {
            Result.failure(Exception("فرمت فایل پشتیبان نامعتبر است: ${e.localizedMessage}"))
        }
    }

    suspend fun uploadBackupToCloudEndpoint(endpointUrl: String, bearerToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            if (!endpointUrl.startsWith("https://") && !endpointUrl.startsWith("http://")) {
                return@withContext Result.failure(IllegalArgumentException("آدرس سرور همگام‌سازی معتبر نیست."))
            }
            try {
                val json = buildBackupJson()
                val reqBuilder = Request.Builder()
                    .url(endpointUrl)
                    .put(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
                if (bearerToken.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $bearerToken")
                }
                client.newCall(reqBuilder.build()).execute().use { res ->
                    if (res.isSuccessful) {
                        Result.success("همگام‌سازی ابری با موفقیت انجام شد (${res.code}).")
                    } else {
                        Result.failure(Exception("خطای سرور همگام‌سازی: کد ${res.code}"))
                    }
                }
            } catch (e: Exception) {
                Result.failure(Exception("خطا در همگام‌سازی ابری: ${e.localizedMessage}"))
            }
        }
}
