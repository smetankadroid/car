package com.rk3326.carlauncher.core.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SolarCalculatorTest {
    private val yekaterinburgTz = TimeZone.getTimeZone("GMT+5")

    @Test
    fun orenburgWinterSunriseAndSunsetAreAccurate() {
        // 2027-01-02 12:00 GMT+5 (Orenburg: 51.7682, 55.0968)
        // Open-Meteo ground truth for 2027-01-02: sunrise ~09:26, sunset ~17:20
        val midday = Calendar.getInstance(yekaterinburgTz).apply {
            set(2027, Calendar.JANUARY, 2, 12, 0, 0)
        }.timeInMillis
        val solar = SolarCalculator.calculate(51.7682, 55.0968, midday, yekaterinburgTz)

        assertTrue(solar.isDaytime)
        // Sunrise within +-10 minutes of 09:26 (566 min)
        assertTrue("Expected sunrise near 09:26, got ${solar.sunriseFormatted}", solar.sunriseMinutes!! in 556..576)
        // Sunset within +-10 minutes of 17:20 (1040 min)
        assertTrue("Expected sunset near 17:20, got ${solar.sunsetFormatted}", solar.sunsetMinutes!! in 1030..1050)

        val night = Calendar.getInstance(yekaterinburgTz).apply {
            set(2027, Calendar.JANUARY, 2, 22, 0, 0)
        }.timeInMillis
        val nightSolar = SolarCalculator.calculate(51.7682, 55.0968, night, yekaterinburgTz)
        assertFalse(nightSolar.isDaytime)
    }

    @Test
    fun orenburgSummerHasLongDaylight() {
        val summer = Calendar.getInstance(yekaterinburgTz).apply {
            set(2027, Calendar.JUNE, 21, 6, 30, 0)
        }.timeInMillis
        val solar = SolarCalculator.calculate(51.7682, 55.0968, summer, yekaterinburgTz)
        assertTrue("Expected daytime at 06:30 in June, sunrise=${solar.sunriseFormatted}", solar.isDaytime)
        assertTrue("Expected summer sunrise before 06:00, got ${solar.sunriseFormatted}", solar.sunriseMinutes!! < 360)
        assertTrue("Expected summer sunset after 21:00, got ${solar.sunsetFormatted}", solar.sunsetMinutes!! > 1260)
    }

    @Test
    fun polarDayAndPolarNightHandledSafely() {
        val utc = TimeZone.getTimeZone("UTC")
        val june = Calendar.getInstance(utc).apply {
            set(2027, Calendar.JUNE, 21, 12, 0, 0)
        }.timeInMillis
        val polarDay = SolarCalculator.calculate(75.0, 20.0, june, utc)
        assertNull(polarDay.sunriseMinutes)
        assertNull(polarDay.sunsetMinutes)
        assertTrue(polarDay.isDaytime)
        assertEquals("--:--", polarDay.sunriseFormatted)

        val december = Calendar.getInstance(utc).apply {
            set(2027, Calendar.DECEMBER, 21, 12, 0, 0)
        }.timeInMillis
        val polarNight = SolarCalculator.calculate(75.0, 20.0, december, utc)
        assertNull(polarNight.sunriseMinutes)
        assertNull(polarNight.sunsetMinutes)
        assertFalse(polarNight.isDaytime)
    }
}
