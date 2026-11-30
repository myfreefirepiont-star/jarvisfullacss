package com.example.data.remote

import android.util.Xml
import com.example.domain.NewsArticle
import com.example.domain.NewsTopic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.util.concurrent.TimeUnit

/**
 * Genuine RSS/Atom news reader using Android XmlPullParser.
 */
class NewsRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun fetchTopic(topic: NewsTopic, customRssUrl: String? = null): Result<List<NewsArticle>> =
        withContext(Dispatchers.IO) {
            val targetUrl = customRssUrl?.takeIf { it.startsWith("http") } ?: topic.rssUrl
            try {
                val req = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", "JARVIS-NewsReader/1.0")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        return@withContext Result.failure(Exception("خطا در دریافت اخبار (${res.code})"))
                    }
                    val xml = res.body?.string().orEmpty()
                    val parsed = parseRss(xml, topic)
                    Result.success(parsed)
                }
            } catch (e: Exception) {
                Result.failure(Exception("عدم دسترسی به فید خبری: ${e.localizedMessage}"))
            }
        }

    private fun parseRss(xml: String, topic: NewsTopic): List<NewsArticle> {
        val list = mutableListOf<NewsArticle>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var insideItem = false
        var title = ""
        var link = ""
        var desc = ""
        var pubDate = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name?.lowercase().orEmpty()
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    if (tag == "item" || tag == "entry") {
                        insideItem = true
                        title = ""; link = ""; desc = ""; pubDate = ""
                    } else if (insideItem) {
                        when (tag) {
                            "title" -> title = readText(parser)
                            "link" -> {
                                val href = parser.getAttributeValue(null, "href")
                                link = href ?: readText(parser)
                            }
                            "description", "summary" -> desc = readText(parser)
                                .replace(Regex("<[^>]*>"), " ")
                                .replace(Regex("\\s+"), " ")
                                .trim()
                            "pubdate", "published", "updated" -> pubDate = readText(parser)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if ((tag == "item" || tag == "entry") && insideItem) {
                        insideItem = false
                        if (title.isNotBlank()) {
                            val id = (link.ifBlank { title }).hashCode().toString()
                            list.add(
                                NewsArticle(
                                    id = id,
                                    title = title.trim(),
                                    summary = desc.ifBlank { title }.take(320),
                                    link = link.trim(),
                                    source = topic.titleFa,
                                    pubDate = pubDate.trim(),
                                    topicId = topic.id
                                )
                            )
                        }
                        if (list.size >= 25) break
                    }
                }
            }
            eventType = parser.next()
        }
        return list
    }

    private fun readText(parser: XmlPullParser): String {
        var result = ""
        if (parser.next() == XmlPullParser.TEXT) {
            result = parser.text ?: ""
            parser.nextTag()
        }
        return result
    }
}
