package com.rk3326.carlauncher.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToLong

class PolylineDecoderTest {

    @Test
    fun decodesValhallaPrecision6Roundtrip() {
        val expected = listOf(
            RoutePoint(51.768200, 55.096900),
            RoutePoint(51.766688, 55.097088),
            RoutePoint(51.769029, 55.106779),
            RoutePoint(51.785000, 55.140000),
        )
        val encoded = encodePolyline(expected, precision = 1e6)
        val decoded = PolylineDecoder.decode(encoded, precision = 1e6)

        assertEquals(expected.size, decoded.size)
        for (i in expected.indices) {
            assertEquals(expected[i].lat, decoded[i].lat, 1e-5)
            assertEquals(expected[i].lon, decoded[i].lon, 1e-5)
        }
    }

    @Test
    fun handlesEmptyAndTruncatedStringsSafely() {
        assertTrue(PolylineDecoder.decode("").isEmpty())
        val truncated = PolylineDecoder.decode("_p~iF~ps|U_ulL", precision = 1e6)
        assertTrue(truncated.size <= 2)
    }

    private fun encodePolyline(points: List<RoutePoint>, precision: Double): String {
        val out = StringBuilder()
        var lastLat = 0L
        var lastLon = 0L
        for (pt in points) {
            val lat = (pt.lat * precision).roundToLong()
            val lon = (pt.lon * precision).roundToLong()
            encodeValue(lat - lastLat, out)
            encodeValue(lon - lastLon, out)
            lastLat = lat
            lastLon = lon
        }
        return out.toString()
    }

    private fun encodeValue(delta: Long, out: StringBuilder) {
        var v = if (delta < 0) (delta shl 1).inv() else (delta shl 1)
        while (v >= 0x20L) {
            out.append(((0x20L or (v and 0x1FL)) + 63L).toInt().toChar())
            v = v ushr 5
        }
        out.append((v + 63L).toInt().toChar())
    }
}
