package com.rk3326.carlauncher.core.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsMotionFilterTest {

    @Test
    fun locksSpeedAtZeroAndFreezesPositionDuringStationaryJitter() {
        val filter = GpsMotionFilter()
        val startLat = 55.75580
        val startLon = 37.61730

        val first = filter.process(
            isGpsProvider = true,
            latitude = startLat,
            longitude = startLon,
            rawSpeedMs = 0.4f, // 1.44 km/h
            rawBearingDeg = 90f,
            accuracyMeters = 10f,
            timestampMs = 1_000L,
        )
        assertNotNull(first)
        assertEquals(0, first!!.speedKmh)

        // Feed jittery 1–4 km/h samples within ~5 m
        val jitterSamples = listOf(
            Triple(55.75583, 37.61733, 0.35f),
            Triple(55.75577, 37.61726, 1.1f), // 3.96 km/h
            Triple(55.75584, 37.61735, 1.4f), // 5.04 km/h
        )
        for ((idx, s) in jitterSamples.withIndex()) {
            val out = filter.process(
                isGpsProvider = true,
                latitude = s.first,
                longitude = s.second,
                rawSpeedMs = s.third,
                rawBearingDeg = (idx * 120).toFloat(),
                accuracyMeters = 12f,
                timestampMs = 2_000L + idx * 1_000L,
            )
            assertNotNull(out)
            assertEquals(0, out!!.speedKmh)
            assertEquals(startLat, out.latitude, 1e-7)
            assertEquals(startLon, out.longitude, 1e-7)
            assertEquals(0f, out.bearingDeg, 1e-4f)
        }
    }

    @Test
    fun rejectsNetworkFixWhenRecentGpsExistsAndRejectsPoorAccuracy() {
        val filter = GpsMotionFilter()
        assertNotNull(
            filter.process(
                isGpsProvider = true,
                latitude = 55.7558,
                longitude = 37.6173,
                rawSpeedMs = 0f,
                rawBearingDeg = 0f,
                accuracyMeters = 8f,
                timestampMs = 10_000L,
            ),
        )
        // Network fix 5s later -> dropped
        assertNull(
            filter.process(
                isGpsProvider = false,
                latitude = 55.7570,
                longitude = 37.6190,
                rawSpeedMs = 5f,
                rawBearingDeg = 45f,
                accuracyMeters = 20f,
                timestampMs = 15_000L,
            ),
        )
        // Poor-accuracy GPS fix -> dropped
        assertNull(
            filter.process(
                isGpsProvider = true,
                latitude = 55.7570,
                longitude = 37.6190,
                rawSpeedMs = 10f,
                rawBearingDeg = 45f,
                accuracyMeters = 80f,
                timestampMs = 16_000L,
            ),
        )
    }

    @Test
    fun tracksRealDrivingAndDropsBackToZeroWhenStopped() {
        val filter = GpsMotionFilter()
        filter.process(true, 55.75580, 37.61730, 0f, 0f, 6f, 1_000L)

        // Move > 15m north at ~36 km/h (10 m/s)
        val driving = filter.process(true, 55.75605, 37.61730, 10f, 355f, 6f, 2_500L)
        assertNotNull(driving)
        assertTrue(driving!!.speedKmh >= 30)
        assertEquals(55.75605, driving.latitude, 1e-6)
        assertEquals(355f, driving.bearingDeg, 1f)

        // Brake to stop (< 3 km/h)
        val stopped = filter.process(true, 55.75608, 37.61730, 0.5f, 180f, 6f, 4_000L)
        assertNotNull(stopped)
        assertEquals(0, stopped!!.speedKmh)
        assertEquals(355f, stopped.bearingDeg, 1f)
    }
}
