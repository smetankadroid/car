package com.rk3326.carlauncher.core.map

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

data class YandexTileSlice(
    val z: Int,
    val x: Int,
    val tyTop: Int,
    val tyBot: Int,
    val pyTop: Double,
    val pyBot: Double,
)

/**
 * Pure Kotlin math helpers for reprojecting Yandex elliptical Mercator (EPSG:3395)
 * traffic tiles onto standard Web Mercator (EPSG:3857) XYZ tiles used by MapLibre.
 * Because longitude matches identically and latitude differs only slightly,
 * each 256×256 Web Mercator tile overlaps at most 2 vertically adjacent Yandex tiles.
 */
object YandexTrafficTileMath {
    const val ELLIPSOID_E: Double = 0.08181919084262149
    const val TILE_SIZE: Double = 256.0
    private const val MAX_LAT: Double = 85.05112878

    fun tile3857TopLat(y: Int, z: Int): Double {
        val n = 2.0.pow(z)
        return Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y / n))))
    }

    fun latToYandexGlobalY(latDeg: Double, z: Int): Double {
        val r = Math.toRadians(latDeg.coerceIn(-MAX_LAT, MAX_LAT))
        val s = ELLIPSOID_E * sin(r)
        val term = tan(PI / 4.0 + r / 2.0) * ((1.0 - s) / (1.0 + s)).pow(ELLIPSOID_E / 2.0)
        val yNorm = (1.0 - ln(term) / PI) / 2.0
        return yNorm * TILE_SIZE * 2.0.pow(z)
    }

    fun computeSlice(z: Int, x: Int, y: Int): YandexTileSlice {
        val topLat = tile3857TopLat(y, z)
        val botLat = tile3857TopLat(y + 1, z)
        val pyTop = latToYandexGlobalY(topLat, z)
        val pyBot = latToYandexGlobalY(botLat, z)
        val maxTile = (2.0.pow(z).toInt() - 1).coerceAtLeast(0)
        val tyTop = floor(pyTop / TILE_SIZE).toInt().coerceIn(0, maxTile)
        val tyBot = floor((pyBot - 1e-6) / TILE_SIZE).toInt().coerceIn(tyTop, maxTile)
        return YandexTileSlice(
            z = z,
            x = x,
            tyTop = tyTop,
            tyBot = tyBot,
            pyTop = pyTop,
            pyBot = pyBot,
        )
    }

    /**
     * Returns true inside Russia / CIS (including Kaliningrad) where TomTom Traffic API
     * has no coverage and Yandex live traffic tiles provide full road flow & events.
     */
    fun isYandexTrafficRegion(lat: Double, lon: Double): Boolean {
        val mainRegion = lat in 36.0..76.0 && lon in 26.5..180.0
        val kaliningrad = lat in 54.2..55.4 && lon in 19.5..23.0
        return mainRegion || kaliningrad
    }
}
