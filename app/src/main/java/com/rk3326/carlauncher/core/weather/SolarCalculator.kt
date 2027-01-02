package com.rk3326.carlauncher.core.weather

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class SolarTimes(
    val sunriseMinutes: Int?,
    val sunsetMinutes: Int?,
    val isDaytime: Boolean,
) {
    val sunriseFormatted: String
        get() = formatMinutes(sunriseMinutes)

    val sunsetFormatted: String
        get() = formatMinutes(sunsetMinutes)

    private fun formatMinutes(minutes: Int?): String {
        if (minutes == null) return "--:--"
        val wrapped = ((minutes % 1440) + 1440) % 1440
        val h = wrapped / 60
        val m = wrapped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }
}

/**
 * Pure Kotlin offline NOAA sunrise/sunset calculator.
 * Computes local sunrise/sunset times and whether it is currently daytime using only coordinates and clock.
 */
object SolarCalculator {
    private const val ZENITH_DEG = 90.833

    fun calculate(
        latitude: Double,
        longitude: Double,
        epochMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): SolarTimes {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val localMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val isLeapYear = isLeap(cal.get(Calendar.YEAR))
        val daysInYear = if (isLeapYear) 366.0 else 365.0

        // NOAA fractional year in radians at solar noon estimate
        val gamma = (2.0 * PI / daysInYear) * (dayOfYear - 1)

        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )

        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val latRad = Math.toRadians(latitude.coerceIn(-89.9, 89.9))
        val zenithRad = Math.toRadians(ZENITH_DEG)

        val cosLatCosDecl = cos(latRad) * cos(decl)
        val cosHA = if (kotlin.math.abs(cosLatCosDecl) < 1e-9) {
            if (latitude * decl >= 0) -2.0 else 2.0
        } else {
            (cos(zenithRad) / cosLatCosDecl) - (tan(latRad) * tan(decl))
        }

        if (cosHA < -1.0) {
            // Polar day: sun never sets
            return SolarTimes(sunriseMinutes = null, sunsetMinutes = null, isDaytime = true)
        }
        if (cosHA > 1.0) {
            // Polar night: sun never rises
            return SolarTimes(sunriseMinutes = null, sunsetMinutes = null, isDaytime = false)
        }

        val haDeg = Math.toDegrees(acos(cosHA.coerceIn(-1.0, 1.0)))
        val utcOffsetMin = timeZone.getOffset(epochMs) / 60_000.0

        val sunriseUtcMin = 720.0 - 4.0 * (longitude + haDeg) - eqTime
        val sunsetUtcMin = 720.0 - 4.0 * (longitude - haDeg) - eqTime

        val sunriseLocal = wrapMinutes(Math.round(sunriseUtcMin + utcOffsetMin).toInt())
        val sunsetLocal = wrapMinutes(Math.round(sunsetUtcMin + utcOffsetMin).toInt())

        val isDay = if (sunriseLocal <= sunsetLocal) {
            localMinutes in sunriseLocal until sunsetLocal
        } else {
            // Handles UTC/TZ offset wraparound where sunset crosses midnight
            localMinutes >= sunriseLocal || localMinutes < sunsetLocal
        }

        return SolarTimes(
            sunriseMinutes = sunriseLocal,
            sunsetMinutes = sunsetLocal,
            isDaytime = isDay,
        )
    }

    private fun wrapMinutes(min: Int): Int = ((min % 1440) + 1440) % 1440

    private fun isLeap(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
}
