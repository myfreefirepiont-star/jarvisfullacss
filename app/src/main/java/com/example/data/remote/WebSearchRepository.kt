package com.example.data.remote

import com.example.domain.AppLanguage
import com.example.domain.LanguageHelper
import com.example.domain.WebSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Live Web Search & Page Reader using Wikipedia OpenSearch/Summary + DuckDuckGo Instant Answer + HTTP HTML extraction.
 * Never fabricates results or citations.
 */
class WebSearchRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun search(query: String): Result<List<WebSearchResult>> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext Result.success(emptyList())
        val results = mutableListOf<WebSearchResult>()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val langCode = if (LanguageHelper.detectLanguage(query) == AppLanguage.FA) "fa" else "en"

        // 1) Wikipedia API (bilingual)
        try {
            val wikiUrl = "https://$langCode.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&utf8=1&srlimit=6"
            val req = Request.Builder()
                .url(wikiUrl)
                .header("User-Agent", "JARVIS-Android-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    val arr = json.optJSONObject("query")?.optJSONArray("search")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.getJSONObject(i)
                            val title = item.optString("title")
                            val rawSnippet = item.optString("snippet")
                                .replace(Regex("<[^>]*>"), " ")
                                .replace("&quot;", "\"")
                                .replace("&amp;", "&")
                                .replace(Regex("\\s+"), " ")
                                .trim()
                            val pageUrl = "https://$langCode.wikipedia.org/wiki/${URLEncoder.encode(title.replace(" ", "_"), "UTF-8")}"
                            results.add(
                                WebSearchResult(
                                    title = title,
                                    snippet = rawSnippet,
                                    url = pageUrl,
                                    source = "Wikipedia ($langCode)"
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2) DuckDuckGo Instant Answer API
        try {
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(ddgUrl)
                .header("User-Agent", "JARVIS-Android-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val obj = JSONObject(res.body?.string().orEmpty())
                    val absText = obj.optString("AbstractText")
                    val absUrl = obj.optString("AbstractURL")
                    val heading = obj.optString("Heading")
                    if (absText.isNotBlank() && absUrl.isNotBlank()) {
                        results.add(
                            0,
                            WebSearchResult(
                                title = heading.ifBlank { query },
                                snippet = absText,
                                url = absUrl,
                                source = obj.optString("AbstractSource", "DuckDuckGo")
                            )
                        )
                    }
                    val related = obj.optJSONArray("RelatedTopics")
                    if (related != null) {
                        for (i in 0 until minOf(related.length(), 4)) {
                            val topic = related.optJSONObject(i) ?: continue
                            val text = topic.optString("Text")
                            val firstUrl = topic.optString("FirstURL")
                            if (text.isNotBlank() && firstUrl.isNotBlank()) {
                                results.add(
                                    WebSearchResult(
                                        title = text.take(70),
                                        snippet = text,
                                        url = firstUrl,
                                        source = "DuckDuckGo"
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (results.isEmpty()) {
            Result.failure(Exception("نتیجه زنده‌ای یافت نشد یا اینترنت برقرار نیست."))
        } else {
            Result.success(results.distinctBy { it.url })
        }
    }

    suspend fun fetchPagePlainText(url: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android) JARVIS-Assistant")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext Result.failure(Exception("خطای HTTP ${res.code}"))
                val html = res.body?.string().orEmpty()
                val text = html
                    .replace(Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace("&quot;", "\"")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                Result.success(text.take(6000))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
