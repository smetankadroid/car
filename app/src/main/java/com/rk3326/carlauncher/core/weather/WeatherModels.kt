package com.rk3326.carlauncher.core.weather

import kotlinx.serialization.Serializable

enum class WeatherIconKind {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    RAIN,
    SNOW,
    STORM,
}

@Serializable
data class WeatherSnapshot(
    val temperatureC: Double,
    val apparentTempC: Double,
    val humidityPercent: Int,
    val windSpeedMs: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val tempMinC: Double? = null,
    val tempMaxC: Double? = null,
    val precipProbPercent: Int? = null,
    val sunriseHHmm: String? = null,
    val sunsetHHmm: String? = null,
    val fetchedAtMs: Long = 0L,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
) {
    val descriptionRu: String
        get() = WeatherCodeMapper.map(weatherCode).first

    val iconKind: WeatherIconKind
        get() = WeatherCodeMapper.map(weatherCode).second
}

object WeatherCodeMapper {
    fun map(code: Int): Pair<String, WeatherIconKind> = when (code) {
        0 -> "Ясно" to WeatherIconKind.CLEAR
        1, 2 -> "Малооблачно" to WeatherIconKind.PARTLY_CLOUDY
        3 -> "Пасмурно" to WeatherIconKind.CLOUDY
        45, 48 -> "Туман" to WeatherIconKind.FOG
        in 51..57 -> "Морось" to WeatherIconKind.RAIN
        in 61..67, in 80..82 -> "Дождь" to WeatherIconKind.RAIN
        in 71..77, 85, 86 -> "Снег" to WeatherIconKind.SNOW
        in 95..99 -> "Гроза" to WeatherIconKind.STORM
        else -> "Облачно" to WeatherIconKind.CLOUDY
    }
}
