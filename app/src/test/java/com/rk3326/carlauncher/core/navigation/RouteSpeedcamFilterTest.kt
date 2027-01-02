package com.rk3326.carlauncher.core.navigation

import com.rk3326.carlauncher.core.speedcam.DirectionType
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.speedcam.SpeedcamAlertEngine
import com.rk3326.carlauncher.core.speedcam.SpeedcamSpatialIndex
import com.rk3326.carlauncher.core.speedcam.SpeedcamType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteSpeedcamFilterTest {

    // Straight northbound route (bearing 0°) along lon = 37.6000 from lat 55.7500 to 55.7600 (~1113 m),
    // then 90° eastbound turn (bearing 90°) along lat = 55.7600 to lon = 37.6100 (~626 m).
    private val lRoute = NavigationRoute(
        destinationName = "Test",
        destLat = 55.7600,
        destLon = 37.6100,
        geometry = listOf(
            RoutePoint(55.7500, 37.6000),
            RoutePoint(55.7600, 37.6000),
            RoutePoint(55.7600, 37.6100),
        ),
        steps = emptyList(),
        totalDistanceMeters = 1740.0,
        totalDurationSeconds = 120.0,
    )

    @Test
    fun matchesOnlyOnRouteAndRespectsDirection() {
        val camOnNorth = Speedcam(1L, 55.7540, 37.6000, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 0)
        val camOpposite = Speedcam(2L, 55.7550, 37.6000, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 180)
        val camBoth = Speedcam(3L, 55.7560, 37.6000, SpeedcamType.STATIC_CAMERA, 60, DirectionType.BOTH_DIRECTIONS, 180)
        val camAll = Speedcam(4L, 55.7600, 37.6040, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        // Parallel street ~62.6 m east (0.0010 deg lon at 55.755°N), same northbound heading -> MUST be rejected
        val camParallel = Speedcam(5L, 55.7550, 37.6010, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 0)
        // Non-camera zone -> MUST be rejected
        val zone = Speedcam(6L, 55.7530, 37.6000, SpeedcamType.SCHOOL_ZONE, 40, DirectionType.ALL, 0)

        val index = SpeedcamSpatialIndex(listOf(camOnNorth, camOpposite, camBoth, camAll, camParallel, zone))
        val matches = RouteSpeedcamFilter.findCamerasOnRoute(lRoute, index)

        assertEquals(listOf(1L, 3L, 4L), matches.map { it.camera.id })
        assertTrue(matches[0].crossTrackMeters < 1.0)
        assertTrue(matches[0].distAlongRouteMeters in 430.0..460.0)
        assertTrue(matches[1].distAlongRouteMeters in 650.0..680.0)
        assertTrue(matches[2].distAlongRouteMeters > 1200.0)
    }

    @Test
    fun alertEngineUsesStrictRouteMatchesAndIgnoresOffRouteStraightAhead() {
        // Off-route camera straight ahead of the car on the northbound leg (if car continued north past the bend)
        val offRouteAhead = Speedcam(10L, 55.7620, 37.6000, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 0)
        // On-route camera just around the eastbound 90° bend
        val onRouteAfterBend = Speedcam(20L, 55.7600, 37.6030, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 90)
        // Passed route camera behind the car
        val passedCam = Speedcam(30L, 55.7540, 37.6000, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ONE_DIRECTION, 0)

        val index = SpeedcamSpatialIndex(listOf(offRouteAhead, onRouteAfterBend, passedCam))
        val routeMatches = RouteSpeedcamFilter.findCamerasOnRoute(lRoute, index)
        assertEquals(listOf(30L, 20L), routeMatches.map { it.camera.id })

        val engine = SpeedcamAlertEngine(alertRadiusMeters = 700.0, minMovingSpeedKmh = 10)
        // Car at 55.7580, 37.6000 (~890 m along route), heading north (0°):
        // - offRouteAhead is ~445 m straight north -> must NOT trigger
        // - passedCam is behind -> must NOT trigger
        // - onRouteAfterBend is ~223 m north + ~188 m east = ~411 m along route -> MUST trigger!
        val eval = NavigationTracker.evaluate(lRoute, 55.7580, 37.6000)
        val alert = engine.evaluate(
            index = index,
            carLat = 55.7580,
            carLon = 37.6000,
            carBearingDeg = 0.0,
            speedKmh = 60,
            overspeedThresholdKmh = 20,
            nowMs = 10_000L,
            routeCameras = routeMatches,
            carDistAlongRouteMeters = eval.carDistAlongRouteMeters,
        )
        assertNotNull(alert)
        assertEquals(20L, alert!!.camera.id)
        assertTrue(alert.distanceMeters in 380..440)

        // Empty routeCameras list strictly suppresses all alerts even with cameras right in front
        val suppressed = engine.evaluate(
            index = index,
            carLat = 55.7580,
            carLon = 37.6000,
            carBearingDeg = 0.0,
            speedKmh = 60,
            overspeedThresholdKmh = 20,
            nowMs = 20_000L,
            routeCameras = emptyList(),
            carDistAlongRouteMeters = eval.carDistAlongRouteMeters,
        )
        assertNull(suppressed)
    }
}
