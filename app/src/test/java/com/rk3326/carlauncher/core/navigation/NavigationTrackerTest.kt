package com.rk3326.carlauncher.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTrackerTest {

    private val sampleRoute = NavigationRoute(
        destinationName = "Тверская, 12",
        destLat = 55.7650,
        destLon = 37.6100,
        geometry = listOf(
            RoutePoint(55.7550, 37.6100),
            RoutePoint(55.7600, 37.6100), // ~556 m north
            RoutePoint(55.7650, 37.6100), // ~1112 m north
        ),
        steps = listOf(
            RouteStep("Начало маршрута", "Охотный ряд", ManeuverType.DEPART, 556.0, 55.7550, 37.6100, shapeIndex = 0),
            RouteStep("Направо", "Тверская улица", ManeuverType.TURN_RIGHT, 556.0, 55.7600, 37.6100, shapeIndex = 1),
            RouteStep("Прибытие", "Тверская, 12", ManeuverType.ARRIVE, 0.0, 55.7650, 37.6100, shapeIndex = 2),
        ),
        totalDistanceMeters = 1112.0,
        totalDurationSeconds = 120.0,
    )

    @Test
    fun evaluatesRemainingDistanceNextStepAndEtaOnRoute() {
        val eval = NavigationTracker.evaluate(sampleRoute, carLat = 55.7560, carLon = 37.6100)
        assertFalse(eval.isOffRoute)
        assertFalse(eval.state.hasArrived)
        assertTrue(eval.state.remainingDistanceMeters in 950..1080)
        assertTrue(eval.state.remainingDurationSeconds in 95..120)
        assertNotNull(eval.state.nextStep)
        assertEquals(ManeuverType.TURN_RIGHT, eval.state.nextStep!!.maneuver)
        assertTrue(eval.state.distanceToNextStepMeters in 410..480)
        assertNotNull(eval.state.followingStep)
        assertEquals(ManeuverType.ARRIVE, eval.state.followingStep!!.maneuver)
        assertTrue(eval.state.distanceBetweenNextAndFollowingMeters in 520..590)
    }

    @Test
    fun snapsCarToRouteAndSlicesRemainingGeometry() {
        // ~12 m east of route (inside 35 m snap corridor)
        val eval = NavigationTracker.evaluate(sampleRoute, carLat = 55.7570, carLon = 37.6102)
        assertFalse(eval.isOffRoute)
        assertEquals(37.6100, eval.state.snappedLon, 1e-4)
        assertNotNull(eval.state.snappedBearingDeg)
        assertEquals(0f, eval.state.snappedBearingDeg!!, 2f)
        assertEquals(3, eval.state.remainingGeometry.size)
        assertEquals(55.7570, eval.state.remainingGeometry.first().lat, 1e-4)
        assertEquals(37.6100, eval.state.remainingGeometry.first().lon, 1e-4)
    }

    @Test
    fun exposesFollowingTurnBeforeArrival() {
        val multiTurnRoute = sampleRoute.copy(
            geometry = listOf(
                RoutePoint(55.7550, 37.6100),
                RoutePoint(55.7580, 37.6100), // turn 1 (~334 m)
                RoutePoint(55.7580, 37.6120), // turn 2 (~125 m east)
                RoutePoint(55.7620, 37.6120), // arrive (~445 m north)
            ),
            steps = listOf(
                RouteStep("Начало маршрута", "", ManeuverType.DEPART, 334.0, 55.7550, 37.6100, shapeIndex = 0),
                RouteStep("Направо", "ул. А", ManeuverType.TURN_RIGHT, 125.0, 55.7580, 37.6100, shapeIndex = 1),
                RouteStep("Налево", "ул. Б", ManeuverType.TURN_LEFT, 445.0, 55.7580, 37.6120, shapeIndex = 2),
                RouteStep("Прибытие", "Финиш", ManeuverType.ARRIVE, 0.0, 55.7620, 37.6120, shapeIndex = 3),
            ),
            totalDistanceMeters = 904.0,
            totalDurationSeconds = 90.0,
        )
        val eval = NavigationTracker.evaluate(multiTurnRoute, carLat = 55.7560, carLon = 37.6100)
        assertEquals(ManeuverType.TURN_RIGHT, eval.state.nextStep?.maneuver)
        assertEquals(ManeuverType.TURN_LEFT, eval.state.followingStep?.maneuver)
        assertTrue(eval.state.distanceBetweenNextAndFollowingMeters in 100..150)
    }

    @Test
    fun detectsOffRouteBeyondThreshold() {
        // ~310 m east of the northbound route
        val eval = NavigationTracker.evaluate(sampleRoute, carLat = 55.7580, carLon = 37.6150)
        assertTrue(eval.isOffRoute)
        assertFalse(eval.state.hasArrived)
        assertEquals(37.6150, eval.state.snappedLon, 1e-6)
        assertEquals(null, eval.state.snappedBearingDeg)
    }

    @Test
    fun detectsArrivalAtDestination() {
        val eval = NavigationTracker.evaluate(sampleRoute, carLat = 55.7649, carLon = 37.6100)
        assertTrue(eval.state.hasArrived)
        assertEquals(0, eval.state.remainingDistanceMeters)
        assertEquals(0, eval.state.remainingDurationSeconds)
    }

    @Test
    fun resolvesCurrentRoadSpeedLimitFromSections() {
        val routeWithLimits = sampleRoute.copy(
            speedLimitSections = listOf(
                SpeedLimitSection(startPointIndex = 0, endPointIndex = 0, speedLimitKmh = 40),
                SpeedLimitSection(startPointIndex = 1, endPointIndex = 2, speedLimitKmh = 60),
            ),
        )
        val firstSeg = NavigationTracker.evaluate(routeWithLimits, carLat = 55.7560, carLon = 37.6100)
        assertEquals(40, firstSeg.state.currentSpeedLimitKmh)

        val secondSeg = NavigationTracker.evaluate(routeWithLimits, carLat = 55.7610, carLon = 37.6100)
        assertEquals(60, secondSeg.state.currentSpeedLimitKmh)

        val noSections = NavigationTracker.evaluate(sampleRoute, carLat = 55.7560, carLon = 37.6100)
        assertEquals(null, noSections.state.currentSpeedLimitKmh)
    }

    @Test
    fun exposesActiveLanesAheadAndCurrentRoadName() {
        val routeWithLanes = sampleRoute.copy(
            laneSections = listOf(
                LaneSection(
                    startPointIndex = 1,
                    endPointIndex = 1,
                    lanes = listOf(
                        LaneGuidanceItem(listOf(LaneDirection.STRAIGHT), followDirection = null),
                        LaneGuidanceItem(listOf(LaneDirection.RIGHT), followDirection = LaneDirection.RIGHT),
                    ),
                ),
            ),
        )
        // ~220 m before vertex 1 (inside 350 m lookahead window)
        val approaching = NavigationTracker.evaluate(routeWithLanes, carLat = 55.7580, carLon = 37.6100)
        assertEquals(2, approaching.state.activeLanes.size)
        assertEquals(LaneDirection.RIGHT, approaching.state.activeLanes[1].followDirection)
        assertEquals("Охотный ряд", approaching.state.currentRoadName)

        // ~500 m before vertex 1 (outside 350 m lookahead window)
        val far = NavigationTracker.evaluate(routeWithLanes, carLat = 55.7555, carLon = 37.6100)
        assertTrue(far.state.activeLanes.isEmpty())
    }

    @Test
    fun unvisitedWaypointPreventsPrematureArrivalOnRoundTrip() {
        // Round-trip: start and end at same spot, waypoint 556 m north
        val roundTrip = NavigationRoute(
            destinationName = "Дом",
            destLat = 55.7550,
            destLon = 37.6100,
            geometry = listOf(
                RoutePoint(55.7550, 37.6100),
                RoutePoint(55.7600, 37.6100), // waypoint (~556 m)
                RoutePoint(55.7550, 37.6100), // back to start (~1112 m)
            ),
            steps = listOf(
                RouteStep("Начало", "ул. А", ManeuverType.DEPART, 556.0, 55.7550, 37.6100, shapeIndex = 0),
                RouteStep("Промежуточная точка", "АЗС", ManeuverType.WAYPOINT, 556.0, 55.7600, 37.6100, shapeIndex = 1),
                RouteStep("Прибытие", "Дом", ManeuverType.ARRIVE, 0.0, 55.7550, 37.6100, shapeIndex = 2),
            ),
            totalDistanceMeters = 1112.0,
            totalDurationSeconds = 120.0,
            waypoints = listOf(RouteWaypoint("wp1", "АЗС", "", 55.7600, 37.6100)),
            waypointVertexIndices = listOf(1),
        )
        val atStart = NavigationTracker.evaluate(roundTrip, carLat = 55.7551, carLon = 37.6100)
        assertFalse(atStart.state.hasArrived)
        assertEquals("АЗС", atStart.state.nextWaypoint?.name)
        assertEquals(0, atStart.state.nextWaypointIndex)
        assertTrue(atStart.state.distanceToNextWaypointMeters!! > 400)
    }
}
