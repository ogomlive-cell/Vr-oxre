package com.example.data

import com.example.model.HourlyForecast
import com.example.model.WeatherData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class WeatherRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWeather(lat: Double?, lon: Double?): WeatherData = withContext(Dispatchers.IO) {
        val useLat = lat ?: 11.0168
        val useLon = lon ?: 76.9558
        var locName = if (lat == null || lon == null) "Coimbatore" else ""

        try {
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$useLat&longitude=$useLon" +
                "&current=temperature_2m,weather_code,relative_humidity_2m,wind_speed_10m" +
                "&hourly=temperature_2m,weather_code" +
                "&daily=temperature_2m_max,temperature_2m_min" +
                "&forecast_days=2&timezone=auto"

            val body = client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext WeatherData(
                    condition = "Weather unavailable right now",
                    unavailable = true
                )
                resp.body?.string().orEmpty()
            }

            val root = JSONObject(body)
            val current = root.getJSONObject("current")
            val daily = root.getJSONObject("daily")
            val hourly = root.getJSONObject("hourly")

            val temp = current.getDouble("temperature_2m").roundToInt()
            val wmoCode = current.getInt("weather_code")
            val (icon, cond) = wmoInfo(wmoCode)
            val humidity = current.optInt("relative_humidity_2m", 0)
            val wind = current.optDouble("wind_speed_10m", 0.0).roundToInt()
            val high = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt()
            val low = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt()

            val currentHourPrefix = current.getString("time").take(13)
            val times = hourly.getJSONArray("time")
            val temps = hourly.getJSONArray("temperature_2m")
            val codes = hourly.getJSONArray("weather_code")

            var i0 = 0
            for (i in 0 until times.length()) {
                if (times.getString(i) >= currentHourPrefix) {
                    i0 = i
                    break
                }
            }
            val nextHours = mutableListOf<HourlyForecast>()
            for (k in 1..5) {
                val idx = i0 + k
                if (idx >= times.length()) break
                val tStr = times.getString(idx)
                val hr = if (tStr.length >= 13) "${tStr.substring(11, 13)}h" else "${idx}h"
                val (hIcon, _) = wmoInfo(codes.getInt(idx))
                nextHours.add(HourlyForecast(hr, hIcon, temps.getDouble(idx).roundToInt()))
            }

            if (locName.isEmpty()) {
                locName = runCatching {
                    val geoUrl = "https://api.bigdatacloud.net/data/reverse-geocode-client" +
                        "?latitude=$useLat&longitude=$useLon&localityLanguage=en"
                    val geoBody = client.newCall(Request.Builder().url(geoUrl).build()).execute().use { r ->
                        r.body?.string().orEmpty()
                    }
                    val g = JSONObject(geoBody)
                    g.optString("city").ifBlank {
                        g.optString("locality").ifBlank {
                            g.optString("principalSubdivision").ifBlank { "Your location" }
                        }
                    }
                }.getOrDefault("Your location")
            }

            WeatherData(
                tempC = temp,
                condition = cond,
                icon = icon,
                highC = high,
                lowC = low,
                locationName = locName,
                humidity = humidity,
                windKmh = wind,
                hourly = nextHours,
                unavailable = false
            )
        } catch (_: Exception) {
            WeatherData(condition = "Weather unavailable right now", unavailable = true)
        }
    }

    private fun wmoInfo(code: Int): Pair<String, String> = when {
        code == 0 -> "☀️" to "Clear"
        code <= 2 -> "⛅" to "Partly cloudy"
        code == 3 -> "☁️" to "Cloudy"
        code <= 48 -> "🌫️" to "Fog"
        code <= 57 -> "🌦️" to "Drizzle"
        code <= 67 -> "🌧️" to "Rain"
        code <= 77 -> "❄️" to "Snow"
        code <= 82 -> "🌦️" to "Showers"
        else -> "⛈️" to "Thunderstorm"
    }
}
