package com.rk3326.carlauncher.core.weather

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherParserTest {
    private val repo = WeatherRepository(context = null, httpClient = OkHttpClient())

    @Test
    fun parseOpenMeteoJson_extractsCurrentAndDailyFields() {
        val json = """
            {
              "latitude": 51.76702,
              "longitude": 55.051735,
              "current": {
                "temperature_2m": -19.5,
                "apparent_temperature": -23.9,
                "relative_humidity_2m": 77,
                "weather_code": 73,
                "wind_speed_10m": 3.4,
                "is_day": 1
              },
              "daily": {
                "sunrise": ["2027-01-02T09:26"],
                "sunset": ["2027-01-02T17:20"],
                "temperature_2m_max": [-14.5],
                "temperature_2m_min": [-21.1],
                "precipitation_probability_max": [35]
              }
            }
        """.trimIndent()

        val snap = repo.parseOpenMeteoJson(json, 51.7682, 55.0968, nowMs = 123456L)
        assertNotNull(snap)
        snap!!
        assertEquals(-19.5, snap.temperatureC, 0.01)
        assertEquals(-23.9, snap.apparentTempC, 0.01)
        assertEquals(77, snap.humidityPercent)
        assertEquals(3.4, snap.windSpeedMs, 0.01)
        assertEquals(73, snap.weatherCode)
        assertTrue(snap.isDay)
        assertEquals("09:26", snap.sunriseHHmm)
        assertEquals("17:20", snap.sunsetHHmm)
        assertEquals(-14.5, snap.tempMaxC!!, 0.01)
        assertEquals(-21.1, snap.tempMinC!!, 0.01)
        assertEquals(35, snap.precipProbPercent)
        assertEquals("Снег", snap.descriptionRu)
        assertEquals(WeatherIconKind.SNOW, snap.iconKind)

        assertNull(repo.parseOpenMeteoJson("{}", 0.0, 0.0, 0L))
    }

    @Test
    fun weatherCodeMapper_mapsWmoCodesToRussianLabelsAndIcons() {
        assertEquals("Ясно" to WeatherIconKind.CLEAR, WeatherCodeMapper.map(0))
        assertEquals("Малооблачно" to WeatherIconKind.PARTLY_CLOUDY, WeatherCodeMapper.map(2))
        assertEquals("Пасмурно" to WeatherIconKind.CLOUDY, WeatherCodeMapper.map(3))
        assertEquals("Туман" to WeatherIconKind.FOG, WeatherCodeMapper.map(45))
        assertEquals("Дождь" to WeatherIconKind.RAIN, WeatherCodeMapper.map(61))
        assertEquals("Снег" to WeatherIconKind.SNOW, WeatherCodeMapper.map(75))
        assertEquals("Гроза" to WeatherIconKind.STORM, WeatherCodeMapper.map(95))
    }
}
