package com.example.data.remote

import com.example.domain.CurrencyRatesSnapshot
import com.example.domain.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Live weather via Open-Meteo (free, no key) and currency exchange rates via open.er-api.com.
 */
class WeatherAndFinanceRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWeatherByCity(city: String): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(city.ifBlank { "Tehran" }, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
            val geoReq = Request.Builder().url(geoUrl).build()
            var lat = 35.6892
            var lon = 51.3890
            var resolvedCity = city.ifBlank { "Tehran" }

            client.newCall(geoReq).execute().use { res ->
                if (res.isSuccessful) {
                    val obj = JSONObject(res.body?.string().orEmpty())
                    val arr = obj.optJSONArray("results")
                    if (arr != null && arr.length() > 0) {
                        val first = arr.getJSONObject(0)
                        lat = first.optDouble("latitude", lat)
                        lon = first.optDouble("longitude", lon)
                        resolvedCity = first.optString("name", resolvedCity)
                    }
                }
            }
            fetchWeatherByCoords(lat, lon, resolvedCity)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchWeatherByCoords(lat: Double, lon: Double, label: String = "موقعیت فعلی"): Result<WeatherSnapshot> =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext Result.failure(Exception("HTTP ${res.code}"))
                    val json = JSONObject(res.body?.string().orEmpty())
                    val cur = json.getJSONObject("current_weather")
                    val temp = cur.optDouble("temperature", 0.0)
                    val wind = cur.optDouble("windspeed", 0.0)
                    val code = cur.optInt("weathercode", 0)
                    val (faDesc, enDesc) = weatherCodeText(code)
                    Result.success(
                        WeatherSnapshot(
                            city = label,
                            temperatureC = temp,
                            windSpeedKmh = wind,
                            weatherCode = code,
                            descriptionFa = faDesc,
                            descriptionEn = enDesc,
                            fetchedAtMillis = System.currentTimeMillis()
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchCurrencyRates(base: String = "USD"): Result<CurrencyRatesSnapshot> =
        withContext(Dispatchers.IO) {
            try {
                val cleanBase = base.uppercase().take(3).ifBlank { "USD" }
                val url = "https://open.er-api.com/v6/latest/$cleanBase"
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext Result.failure(Exception("HTTP ${res.code}"))
                    val json = JSONObject(res.body?.string().orEmpty())
                    val ratesObj = json.optJSONObject("rates") ?: return@withContext Result.failure(Exception("داده نرخ ارز یافت نشد"))
                    val map = mutableMapOf<String, Double>()
                    ratesObj.keys().forEach { k ->
                        map[k] = ratesObj.optDouble(k, 0.0)
                    }
                    Result.success(
                        CurrencyRatesSnapshot(
                            base = cleanBase,
                            rates = map,
                            updatedUtc = json.optString("time_last_update_utc", "")
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun weatherCodeText(code: Int): Pair<String, String> = when (code) {
        0 -> "آفتابی و صاف" to "Clear sky"
        1, 2 -> "کمی تا قسمتی ابری" to "Partly cloudy"
        3 -> "ابری" to "Overcast"
        45, 48 -> "مه‌آلود" to "Foggy"
        51, 53, 55, 61, 63, 65 -> "بارانی" to "Rainy"
        71, 73, 75 -> "برفی" to "Snowy"
        95, 96, 99 -> "رعدوبرق" to "Thunderstorm"
        else -> "معتدل" to "Moderate"
    }
}
