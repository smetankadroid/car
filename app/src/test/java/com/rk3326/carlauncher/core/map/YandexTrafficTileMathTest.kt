package com.rk3326.carlauncher.core.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.tan

class YandexTrafficTileMathTest {

    @Test
    fun isYandexTrafficRegion_coversRussiaAndExcludesEuropeAndUs() {
        assertTrue(YandexTrafficTileMath.isYandexTrafficRegion(51.7682, 55.0968)) // Orenburg
        assertTrue(YandexTrafficTileMath.isYandexTrafficRegion(55.7558, 37.6173)) // Moscow
        assertTrue(YandexTrafficTileMath.isYandexTrafficRegion(54.7104, 20.5100)) // Kaliningrad

        assertFalse(YandexTrafficTileMath.isYandexTrafficRegion(52.5200, 13.4050)) // Berlin
        assertFalse(YandexTrafficTileMath.isYandexTrafficRegion(51.5074, -0.1278)) // London
        assertFalse(YandexTrafficTileMath.isYandexTrafficRegion(40.7128, -74.0060)) // New York
    }

    @Test
    fun computeSlice_hasAtMostTwoTilesAndSubPixelLinearAccuracy() {
        val lat = 51.7682
        val lon = 55.0968
        val zooms = listOf(6, 10, 12, 14, 16, 18)

        for (z in zooms) {
            val n = 2.0.pow(z)
            val x = floor((lon + 180.0) / 360.0 * n).toInt()
            val latRad = Math.toRadians(lat)
            val globalY3857 = (1.0 - asinh(tan(latRad)) / PI) / 2.0 * n * YandexTrafficTileMath.TILE_SIZE
            val y = floor(globalY3857 / YandexTrafficTileMath.TILE_SIZE).toInt()
            val pyInTile = globalY3857 - y * YandexTrafficTileMath.TILE_SIZE

            val slice = YandexTrafficTileMath.computeSlice(z, x, y)
            assertTrue("z=$z expected tyBot-tyTop <= 1, got ${slice.tyBot - slice.tyTop}", slice.tyBot - slice.tyTop <= 1)
            assertTrue("z=$z expected pyBot > pyTop", slice.pyBot > slice.pyTop)

            val pyLandmarkYandex = YandexTrafficTileMath.latToYandexGlobalY(lat, z)
            val mappedRow = (pyLandmarkYandex - slice.pyTop) / (slice.pyBot - slice.pyTop) * YandexTrafficTileMath.TILE_SIZE
            assertEquals("z=$z linear mapping error", pyInTile, mappedRow, 0.05)
        }
    }
}
