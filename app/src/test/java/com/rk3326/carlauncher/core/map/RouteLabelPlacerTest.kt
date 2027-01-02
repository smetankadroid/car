package com.rk3326.carlauncher.core.map

import com.rk3326.carlauncher.core.navigation.NavigationRoute
import com.rk3326.carlauncher.core.navigation.RoutePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteLabelPlacerTest {

    private fun route(
        geometry: List<RoutePoint>,
        durationSec: Double,
        distanceMeters: Double = 6200.0,
    ) = NavigationRoute(
        destinationName = "Тест",
        destLat = geometry.last().lat,
        destLon = geometry.last().lon,
        geometry = geometry,
        steps = emptyList(),
        totalDistanceMeters = distanceMeters,
        totalDurationSeconds = durationSec,
    )

    @Test
    fun singleRouteProducesOneSelectedDurationBadge() {
        val geom = listOf(
            RoutePoint(51.760, 55.100),
            RoutePoint(51.770, 55.100),
            RoutePoint(51.780, 55.100),
        )
        val badges = RouteLabelPlacer.computePlacements(listOf(route(geom, 720.0)), selectedIndex = 0)
        assertEquals(1, badges.size)
        assertTrue(badges[0].isSelected)
        assertEquals("12 мин", badges[0].text)
    }

    @Test
    fun divergingRoutesPlaceAlternativeBadgeOnDistinctBranchAndFormatDeltas() {
        val sharedStart = RoutePoint(51.760, 55.100)
        val sharedEnd = RoutePoint(51.790, 55.100)
        val fastRoute = route(
            geometry = listOf(
                sharedStart,
                RoutePoint(51.770, 55.100),
                RoutePoint(51.775, 55.102),
                RoutePoint(51.780, 55.100),
                sharedEnd,
            ),
            durationSec = 600.0, // 10 min
            distanceMeters = 5500.0,
        )
        val slowRoute = route(
            geometry = listOf(
                sharedStart,
                RoutePoint(51.770, 55.100),
                RoutePoint(51.775, 55.125), // diverges far east
                RoutePoint(51.780, 55.100),
                sharedEnd,
            ),
            durationSec = 780.0, // 13 min (+3 мин)
            distanceMeters = 6800.0,
        )

        // When fast (idx 0) is selected -> slow badge shows "+3 мин" at lon 55.125
        val badgesFast = RouteLabelPlacer.computePlacements(listOf(fastRoute, slowRoute), selectedIndex = 0)
        assertEquals(2, badgesFast.size)
        assertTrue(badgesFast.last().isSelected) // selected drawn last on top
        val slowBadge = badgesFast.first { it.routeIndex == 1 }
        assertEquals("+3 мин", slowBadge.text)
        assertEquals(55.125, slowBadge.lon, 1e-4)

        // When slow (idx 1) is selected -> fast badge shows "-3 мин"
        val badgesSlow = RouteLabelPlacer.computePlacements(listOf(fastRoute, slowRoute), selectedIndex = 1)
        val fastBadge = badgesSlow.first { it.routeIndex == 0 }
        assertEquals("-3 мин", fastBadge.text)

        // Same minute duration -> shows distance suffix
        val equalRoute = slowRoute.copy(totalDurationSeconds = 600.0, totalDistanceMeters = 6200.0)
        val badgesEqual = RouteLabelPlacer.computePlacements(listOf(fastRoute, equalRoute), selectedIndex = 0)
        assertEquals("10 мин · 6,2 км", badgesEqual.first { it.routeIndex == 1 }.text)
    }
}
