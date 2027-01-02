package com.rk3326.carlauncher.core.weather

import android.content.Context
import com.rk3326.carlauncher.core.speedcam.GeoMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale

@Serializable
data class OpenMeteoResponse(
    val current: OpenMeteoCurrentDto? = null,
    val daily: OpenMeteoDailyDto? = null,
)

@Serializable
data class OpenMeteoCurrentDto(
    @SerialName("temperature_2m") val temperature2m: Double? = null,
    @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
    @SerialName("relative_humidity_2m") val relativeHumidity2m: Int? = null,
    @SerialName("weather_code") val weatherCode: Int = 0,
    @SerialName("wind_speed_10m") val windSpeed10m: Double = 0.0,
    @SerialName("is_day") val isDay: Int = 1,
)

@Serializable
data class OpenMeteoDailyDto(
    val sunrise: List<String> = emptyList(),
    val sunset: List<String> = emptyList(),
    @SerialName("temperature_2m_max") val temperature2mMax: List<Double> = emptyList(),
    @SerialName("temperature_2m_min") val temperature2mMin: List<Double> = emptyList(),
    @SerialName("precipitation_probability_max") val precipitationProbabilityMax: List<Int> = emptyList(),
)

/**
 * Fetches live weather + sunrise/sunset from Open-Meteo (free, zero API key, works in Russia).
 * Includes disk caching (6h) and refresh throttling (30 min or >15 km move).
 */
class WeatherRepository(
    context: Context?,
    private val httpClient: OkHttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
) {
    private val cacheFile: File? = context?.let { File(it.filesDir, "weather_cache.json") }

    private val _weather = MutableStateFlow<WeatherSnapshot?>(null)
    val weather: StateFlow<WeatherSnapshot?> = _weather.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    @Volatile
    private var lastAttemptMs: Long = 0L

    init {
        loadCache()
    }

    private fun loadCache() {
        val file = cacheFile ?: return
        if (!file.exists()) return
        runCatching {
            val raw = file.readText()
            val cached = json.decodeFromString<WeatherSnapshot>(raw)
            val ageMs = System.currentTimeMillis() - cached.fetchedAtMs
            if (ageMs in 0..MAX_CACHE_AGE_MS) {
                _weather.value = cached
            }
        }
    }

    private fun saveCache(snapshot: WeatherSnapshot) {
        val file = cacheFile ?: return
        runCatching {
            file.writeText(json.encodeToString(snapshot))
        }
    }

    suspend fun refreshIfNeeded(
        lat: Double,
        lon: Double,
        force: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        if (lat == 0.0 && lon == 0.0) return@withContext
        val now = System.currentTimeMillis()
        val current = _weather.value

        if (!force) {
            if (current != null) {
                val ageMs = now - current.fetchedAtMs
                val movedMeters = GeoMath.distanceMeters(current.latitude, current.longitude, lat, lon)
                if (ageMs < REFRESH_INTERVAL_MS && movedMeters < REFRESH_DISTANCE_METERS) {
                    return@withContext
                }
            }
            if (lastAttemptMs != 0L && now - lastAttemptMs < FAILURE_RETRY_MS) {
                return@withContext
            }
        }

        lastAttemptMs = now
        _isLoading.value = true
        try {
            val url = "https://api.open-meteo.com/v1/forecast".toHttpUrl().newBuilder()
                .addQueryParameter("latitude", String.format(Locale.US, "%.4f", lat))
                .addQueryParameter("longitude", String.format(Locale.US, "%.4f", lon))
                .addQueryParameter(
                    "current",
                    "temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,is_day",
                )
                .addQueryParameter(
                    "daily",
                    "sunrise,sunset,temperature_2m_max,temperature_2m_min,precipitation_probability_max",
                )
                .addQueryParameter("wind_speed_unit", "ms")
                .addQueryParameter("timezone", "auto")
                .addQueryParameter("forecast_days", "1")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use
                val body = response.body?.string() ?: return@use
                val snapshot = parseOpenMeteoJson(body, lat, lon, now) ?: return@use
                _weather.value = snapshot
                saveCache(snapshot)
            }
        } catch (_: Throwable) {
            // Keep cached weather quietly when offline
        } finally {
            _isLoading.value = false
        }
    }

    internal fun parseOpenMeteoJson(
        body: String,
        lat: Double,
        lon: Double,
        nowMs: Long,
    ): WeatherSnapshot? {
        if (body.isBlank()) return null
        val dto = runCatching { json.decodeFromString<OpenMeteoResponse>(body) }.getOrNull() ?: return null
        val current = dto.current ?: return null
        val temp = current.temperature2m ?: return null
        val daily = dto.daily
        val sunrise = daily?.sunrise?.firstOrNull()?.extractHHmm()
        val sunset = daily?.sunset?.firstOrNull()?.extractHHmm()

        return WeatherSnapshot(
            temperatureC = temp,
            apparentTempC = current.apparentTemperature ?: temp,
            humidityPercent = current.relativeHumidity2m ?: 0,
            windSpeedMs = current.windSpeed10m,
            weatherCode = current.weatherCode,
            isDay = current.isDay != 0,
            tempMinC = daily?.temperature2mMin?.firstOrNull(),
            tempMaxC = daily?.temperature2mMax?.firstOrNull(),
            precipProbPercent = daily?.precipitationProbabilityMax?.firstOrNull(),
            sunriseHHmm = sunrise,
            sunsetHHmm = sunset,
            fetchedAtMs = nowMs,
            latitude = lat,
            longitude = lon,
        )
    }

    private fun String.extractHHmm(): String? {
        val afterT = substringAfter('T', "")
        return if (afterT.length >= 5) afterT.take(5) else null
    }

    companion object {
        private const val USER_AGENT = "CarLauncherRK3326/1.7 (Android; OpenMeteo)"
        private const val REFRESH_INTERVAL_MS = 30L * 60L * 1000L
        private const val FAILURE_RETRY_MS = 2L * 60L * 1000L
        private const val MAX_CACHE_AGE_MS = 6L * 60L * 60L * 1000L
        private const val REFRESH_DISTANCE_METERS = 15_000.0
    }
}
