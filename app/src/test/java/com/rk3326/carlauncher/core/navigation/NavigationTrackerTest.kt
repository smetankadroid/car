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
            RouteStep("Начало маршрута", "Охотный ряд", ManeuverType.DEPART, 556.0, 55.7550, 37.6100),
            RouteStep("Направо", "Тверская улица", ManeuverType.TURN_RIGHT, 556.0, 55.7600, 37.6100),
            RouteStep("Прибытие", "Тверская, 12", ManeuverType.ARRIVE, 0.0, 55.7650, 37.6100),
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
    }

    @Test
    fun detectsOffRouteBeyondThreshold() {
        // ~310 m east of the northbound route
        val eval = NavigationTracker.evaluate(sampleRoute, carLat = 55.7580, carLon = 37.6150)
        assertTrue(eval.isOffRoute)
        assertFalse(eval.state.hasArrived)
    }

    @Test
    fun detectsArrivalAtDestination() {
        val eval = NavigationTracker.evaluate(sampleRoute, carLat = 55.7649, carLon = 37.6100)
        assertTrue(eval.state.hasArrived)
        assertEquals(0, eval.state.remainingDistanceMeters)
        assertEquals(0, eval.state.remainingDurationSeconds)
    }
}
