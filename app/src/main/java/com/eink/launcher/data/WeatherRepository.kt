package com.eink.launcher.data

import android.content.Context
import com.eink.launcher.model.WeatherCondition
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class GeoCityResult(
    val name: String,
    val country: String,
    val latitude: Double,
    val longitude: Double
)

class WeatherRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun cacheFile(widgetId: String): File {
        val dir = File(context.filesDir, "weather_cache").apply { if (!exists()) mkdirs() }
        return File(dir, "${widgetId.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.json")
    }

    fun loadCached(widgetId: String): WeatherData? {
        val f = cacheFile(widgetId)
        if (!f.exists()) return null
        return runCatching { json.decodeFromString<WeatherData>(f.readText()) }.getOrNull()
    }

    private fun saveCached(widgetId: String, data: WeatherData) {
        runCatching { cacheFile(widgetId).writeText(json.encodeToString(data)) }
    }

    suspend fun searchCity(query: String): List<GeoCityResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        var conn: HttpURLConnection? = null
        try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = URL("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=en&format=json")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val body = readBoundedText(conn.inputStream)
            val root = json.parseToJsonElement(body).jsonObject
            val arr = root["results"]?.jsonArray ?: return@withContext emptyList()
            arr.mapNotNull { el ->
                val obj = el.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val country = obj["country"]?.jsonPrimitive?.content.orEmpty()
                val lat = obj["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val lon = obj["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                GeoCityResult(name = name, country = country, latitude = lat, longitude = lon)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun fetchWeather(widgetId: String, config: WeatherConfig): WeatherData = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val urlStr = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${config.latitude}&longitude=${config.longitude}" +
                "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) {
                val cached = loadCached(widgetId)?.takeIf {
                    it.locationName.equals(config.locationName, ignoreCase = true)
                }
                return@withContext cached?.copy(error = "Offline (cached)")
                    ?: WeatherData(locationName = config.locationName, error = "Weather unavailable")
            }
            val body = readBoundedText(conn.inputStream)
            val root = json.parseToJsonElement(body).jsonObject
            val current = root["current"]?.jsonObject
            val daily = root["daily"]?.jsonObject

            val temp = current?.get("temperature_2m")?.jsonPrimitive?.doubleOrNull ?: 20.0
            val humidity = current?.get("relative_humidity_2m")?.jsonPrimitive?.intOrNull ?: 50
            val wind = current?.get("wind_speed_10m")?.jsonPrimitive?.doubleOrNull ?: 0.0
            val code = current?.get("weather_code")?.jsonPrimitive?.intOrNull ?: 0
            val high = daily?.get("temperature_2m_max")?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull ?: temp
            val low = daily?.get("temperature_2m_min")?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull ?: temp

            val (cond, label) = mapWmoCode(code)
            val data = WeatherData(
                locationName = config.locationName,
                tempC = temp,
                highC = high,
                lowC = low,
                humidityPercent = humidity,
                windKmh = wind,
                condition = cond,
                conditionLabel = label,
                updatedAtLabel = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                error = null
            )
            saveCached(widgetId, data)
            data
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val cached = loadCached(widgetId)?.takeIf {
                it.locationName.equals(config.locationName, ignoreCase = true)
            }
            cached?.copy(error = "Offline")
                ?: WeatherData(locationName = config.locationName, error = "Connect Wi-Fi & refresh")
        } finally {
            conn?.disconnect()
        }
    }

    fun parseExternalWeatherJson(raw: String, fallbackLocation: String): WeatherData? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        return runCatching {
            val obj = json.parseToJsonElement(trimmed).jsonObject
            val temp = obj["tempC"]?.jsonPrimitive?.doubleOrNull
                ?: obj["temp"]?.jsonPrimitive?.doubleOrNull
                ?: return@runCatching null
            val high = obj["highC"]?.jsonPrimitive?.doubleOrNull
                ?: obj["high"]?.jsonPrimitive?.doubleOrNull
                ?: temp
            val low = obj["lowC"]?.jsonPrimitive?.doubleOrNull
                ?: obj["low"]?.jsonPrimitive?.doubleOrNull
                ?: temp
            val humidity = obj["humidityPercent"]?.jsonPrimitive?.intOrNull
                ?: obj["humidity"]?.jsonPrimitive?.intOrNull
                ?: 0
            val wind = obj["windKmh"]?.jsonPrimitive?.doubleOrNull
                ?: obj["wind"]?.jsonPrimitive?.doubleOrNull
                ?: 0.0
            val code = obj["weatherCode"]?.jsonPrimitive?.intOrNull
            val condEnum = obj["condition"]?.jsonPrimitive?.content?.let { rawCond ->
                WeatherCondition.entries.find { it.name.equals(rawCond, ignoreCase = true) }
            }
            val (mappedCond, mappedLabel) = if (code != null) mapWmoCode(code) else (WeatherCondition.PARTLY_CLOUDY to "Updated")
            val finalCond = condEnum ?: mappedCond
            val label = obj["conditionLabel"]?.jsonPrimitive?.content
                ?: obj["subtitle"]?.jsonPrimitive?.content
                ?: mappedLabel
            val loc = obj["locationName"]?.jsonPrimitive?.content
                ?: obj["title"]?.jsonPrimitive?.content
                ?: fallbackLocation
            WeatherData(
                locationName = loc,
                tempC = temp,
                highC = high,
                lowC = low,
                humidityPercent = humidity,
                windKmh = wind,
                condition = finalCond,
                conditionLabel = label,
                updatedAtLabel = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                error = null
            )
        }.getOrNull()
    }

    private fun readBoundedText(input: InputStream, maxBytes: Int = 1_048_576): String {
        return input.use { stream ->
            val buf = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (total < maxBytes) {
                val n = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
                if (n <= 0) break
                out.write(buf, 0, n)
                total += n
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    companion object {
        fun mapWmoCode(code: Int): Pair<WeatherCondition, String> = when (code) {
            0 -> WeatherCondition.CLEAR to "Clear Sky"
            1, 2 -> WeatherCondition.PARTLY_CLOUDY to "Partly Cloudy"
            3 -> WeatherCondition.CLOUDY to "Overcast"
            45, 48 -> WeatherCondition.FOG to "Fog"
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> WeatherCondition.RAIN to "Rain"
            71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW to "Snow"
            95, 96, 99 -> WeatherCondition.STORM to "Storm"
            else -> WeatherCondition.PARTLY_CLOUDY to "Cloudy"
        }
    }
}
