package com.rk3326.carlauncher.core.speedcam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BearingFilterTest {

    @Test
    fun angularDifferenceHandlesWrapAround() {
        assertEquals(20.0, GeoMath.angularDifference(350.0, 10.0), 1e-6)
        assertEquals(20.0, GeoMath.angularDifference(10.0, 350.0), 1e-6)
        assertEquals(180.0, GeoMath.angularDifference(0.0, 180.0), 1e-6)
        assertEquals(0.0, GeoMath.angularDifference(270.0, 270.0), 1e-6)
    }

    @Test
    fun matchesCameraDirectionRespectsDirType0_1_2() {
        val camAll = Speedcam(1, 55.75, 37.61, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 90)
        val camOne = Speedcam(2, 55.75, 37.61, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 350)
        val camBoth = Speedcam(3, 55.75, 37.61, SpeedcamType.STATIC_CAMERA, 60, DirectionType.BOTH_DIRECTIONS, 350)

        // DIRTYPE = 0 matches any bearing
        assertTrue(GeoMath.matchesCameraDirection(270.0, camAll))

        // DIRTYPE = 1 matches within ±40° across 0/360 seam
        assertTrue(GeoMath.matchesCameraDirection(20.0, camOne))
        assertTrue(GeoMath.matchesCameraDirection(320.0, camOne))
        assertFalse(GeoMath.matchesCameraDirection(170.0, camOne))
        assertFalse(GeoMath.matchesCameraDirection(90.0, camOne))

        // DIRTYPE = 2 matches both 350° and 170°
        assertTrue(GeoMath.matchesCameraDirection(15.0, camBoth))
        assertTrue(GeoMath.matchesCameraDirection(185.0, camBoth))
        assertFalse(GeoMath.matchesCameraDirection(90.0, camBoth))
    }

    @Test
    fun isCameraAheadRejectsCamerasBehindCar() {
        val carLat = 55.7500
        val carLon = 37.6100
        val camNorth = Speedcam(1, 55.7550, 37.6100, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        val camSouth = Speedcam(2, 55.7450, 37.6100, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)

        assertTrue(GeoMath.isCameraAhead(carLat, carLon, 0.0, camNorth))
        assertFalse(GeoMath.isCameraAhead(carLat, carLon, 0.0, camSouth))
        assertTrue(GeoMath.isCameraAhead(carLat, carLon, 180.0, camSouth))
    }

    @Test
    fun alertEngineDetectsOverspeedAndEnforcesAntiSpamCooldowns() {
        // Camera ~556m north of car, monitoring northbound traffic (0°), limit 60 km/h
        val cam = Speedcam(42, 55.7550, 37.6100, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 0)
        val index = SpeedcamSpatialIndex(listOf(cam))
        val engine = SpeedcamAlertEngine(
            alertRadiusMeters = 1000.0,
            approachCooldownMs = 30_000L,
            overspeedCooldownMs = 4_000L,
        )

        // First approach at 75 km/h (within 60+20 threshold) -> APPROACH_BEEP
        val a1 = engine.evaluate(index, 55.7500, 37.6100, 0.0, speedKmh = 75, overspeedThresholdKmh = 20, nowMs = 10_000L)
        assertNotNull(a1)
        assertFalse(a1!!.isOverspeed)
        assertEquals(SpeedcamSoundEvent.APPROACH_BEEP, a1.soundEvent)

        // 2s later still within threshold -> silenced
        val a2 = engine.evaluate(index, 55.7505, 37.6100, 0.0, speedKmh = 78, overspeedThresholdKmh = 20, nowMs = 12_000L)
        assertNotNull(a2)
        assertEquals(SpeedcamSoundEvent.NONE, a2!!.soundEvent)

        // Overspeed at 86 km/h (> 60+20) -> immediate OVERSPEED_BEEP
        val a3 = engine.evaluate(index, 55.7510, 37.6100, 0.0, speedKmh = 86, overspeedThresholdKmh = 20, nowMs = 13_000L)
        assertNotNull(a3)
        assertTrue(a3!!.isOverspeed)
        assertEquals(6, a3.excessKmh)
        assertEquals(SpeedcamSoundEvent.OVERSPEED_BEEP, a3.soundEvent)

        // 2s later still overspeed -> silenced by 4s cooldown
        val a4 = engine.evaluate(index, 55.7515, 37.6100, 0.0, speedKmh = 88, overspeedThresholdKmh = 20, nowMs = 15_000L)
        assertEquals(SpeedcamSoundEvent.NONE, a4!!.soundEvent)

        // 5s after overspeed beep -> repeats OVERSPEED_BEEP
        val a5 = engine.evaluate(index, 55.7520, 37.6100, 0.0, speedKmh = 90, overspeedThresholdKmh = 20, nowMs = 18_500L)
        assertEquals(SpeedcamSoundEvent.OVERSPEED_BEEP, a5!!.soundEvent)

        // Heading south (180°) -> ignored
        val a6 = engine.evaluate(index, 55.7500, 37.6100, 180.0, speedKmh = 90, overspeedThresholdKmh = 20, nowMs = 25_000L)
        assertNull(a6)
    }

    @Test
    fun voiceWarningTriggersOnlyAtMarginWithCooldownAndIgnoresNonCameras() {
        val realCam = Speedcam(10, 55.7550, 37.6100, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 0)
        val townEntry = Speedcam(11, 55.7520, 37.6100, SpeedcamType.TOWN_ENTRY, 60, DirectionType.ALL, 0)
        val engine = SpeedcamAlertEngine(alertRadiusMeters = 1000.0, voiceCooldownMs = 25_000L)

        // TOWN_ENTRY only -> ignored completely
        val nonCamAlert = engine.evaluate(
            index = SpeedcamSpatialIndex(listOf(townEntry)),
            carLat = 55.7500,
            carLon = 37.6100,
            carBearingDeg = 0.0,
            speedKmh = 90,
            overspeedThresholdKmh = 20,
            nowMs = 1_000L,
            voiceMarginKmh = 10,
        )
        assertNull(nonCamAlert)

        val camIndex = SpeedcamSpatialIndex(listOf(realCam, townEntry))

        // 69 km/h on 60 camera with +10 margin -> no voice alert
        val below = engine.evaluate(camIndex, 55.7500, 37.6100, 0.0, speedKmh = 69, overspeedThresholdKmh = 20, nowMs = 10_000L, voiceMarginKmh = 10)
        assertNotNull(below)
        assertEquals(10L, below!!.camera.id)
        assertFalse(below.shouldSpeakWarning)

        // 70 km/h -> speaks immediately
        val atThreshold = engine.evaluate(camIndex, 55.7505, 37.6100, 0.0, speedKmh = 70, overspeedThresholdKmh = 20, nowMs = 12_000L, voiceMarginKmh = 10)
        assertNotNull(atThreshold)
        assertTrue(atThreshold!!.shouldSpeakWarning)

        // 10s later -> suppressed by 25s voice cooldown
        val cooledDown = engine.evaluate(camIndex, 55.7510, 37.6100, 0.0, speedKmh = 76, overspeedThresholdKmh = 20, nowMs = 22_000L, voiceMarginKmh = 10)
        assertNotNull(cooledDown)
        assertFalse(cooledDown!!.shouldSpeakWarning)

        // 26s after first voice alert -> speaks again
        val afterCooldown = engine.evaluate(camIndex, 55.7515, 37.6100, 0.0, speedKmh = 76, overspeedThresholdKmh = 20, nowMs = 38_000L, voiceMarginKmh = 10)
        assertNotNull(afterCooldown)
        assertTrue(afterCooldown!!.shouldSpeakWarning)
    }

    @Test
    fun stationaryCarOrMissingHeadingNeverTriggersAlert() {
        val cam = Speedcam(1, 55.7520, 37.6100, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        val index = SpeedcamSpatialIndex(listOf(cam))
        val engine = SpeedcamAlertEngine(alertRadiusMeters = 1000.0, minMovingSpeedKmh = 5)

        // GeoMath must reject NaN heading
        assertFalse(GeoMath.matchesCameraDirection(Double.NaN, cam))
        assertFalse(GeoMath.isCameraAhead(55.7500, 37.6100, Double.NaN, cam))

        // Stationary (0 km/h) -> no alert
        assertNull(engine.evaluate(index, 55.7500, 37.6100, 0.0, speedKmh = 0, overspeedThresholdKmh = 20, nowMs = 1_000L))
        // Below moving threshold (4 km/h) -> no alert
        assertNull(engine.evaluate(index, 55.7500, 37.6100, 0.0, speedKmh = 4, overspeedThresholdKmh = 20, nowMs = 2_000L))
        // Moving fast without heading (NaN) -> no alert
        assertNull(engine.evaluate(index, 55.7500, 37.6100, Double.NaN, speedKmh = 60, overspeedThresholdKmh = 20, nowMs = 3_000L))
        // Moving >= 5 km/h with valid heading -> alerts properly
        assertNotNull(engine.evaluate(index, 55.7500, 37.6100, 0.0, speedKmh = 5, overspeedThresholdKmh = 20, nowMs = 4_000L))
    }

    @Test
    fun spatialIndexQueryBoundsReturnsNearestInViewport() {
        val near = Speedcam(1, 51.770, 55.100, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        val mid = Speedcam(2, 51.790, 55.110, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        val farInside = Speedcam(3, 51.830, 55.150, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        val nonCam = Speedcam(4, 51.771, 55.101, SpeedcamType.TOWN_ENTRY, 60, DirectionType.ALL, 0)
        val outside = Speedcam(5, 55.750, 37.610, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        val index = SpeedcamSpatialIndex(listOf(near, mid, farInside, nonCam, outside))

        val allInBox = index.queryBounds(
            southLat = 51.70,
            westLon = 55.02,
            northLat = 51.85,
            eastLon = 55.18,
            centerLat = 51.768,
            centerLon = 55.097,
            maxCount = 10,
        )
        assertEquals(listOf(1L, 2L, 3L), allInBox.map { it.id }.sorted())

        val capped = index.queryBounds(
            southLat = 51.70,
            westLon = 55.02,
            northLat = 51.85,
            eastLon = 55.18,
            centerLat = 51.768,
            centerLon = 55.097,
            maxCount = 2,
        )
        assertEquals(listOf(1L, 2L), capped.map { it.id })
    }
}
