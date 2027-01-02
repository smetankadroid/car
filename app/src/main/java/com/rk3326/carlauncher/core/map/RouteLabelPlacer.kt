package com.rk3326.carlauncher.core.map

import com.rk3326.carlauncher.core.navigation.NavigationRoute
import com.rk3326.carlauncher.core.navigation.RoutePoint
import java.util.Locale
import kotlin.math.cos

data class RouteBadgePlacement(
    val routeIndex: Int,
    val lat: Double,
    val lon: Double,
    val text: String,
    val isSelected: Boolean,
)

/**
 * Pure Kotlin placement helper for ETA/delta callout badges during multi-route preview.
 * Places each route's badge on the vertex farthest from all other routes so badges sit
 * directly on diverging branches instead of overlapping on shared trunk roads.
 */
object RouteLabelPlacer {

    fun computePlacements(
        routes: List<NavigationRoute>,
        selectedIndex: Int,
    ): List<RouteBadgePlacement> {
        if (routes.isEmpty()) return emptyList()

        val safeSelected = selectedIndex.coerceIn(0, routes.lastIndex)
        val selectedMin = durationMinutes(routes[safeSelected])
        val sampledByRoute = routes.map { sampleMiddlePoints(it.geometry) }

        val placements = ArrayList<RouteBadgePlacement>(routes.size)
        for (idx in routes.indices) {
            val route = routes[idx]
            val geom = route.geometry
            if (geom.isEmpty()) continue

            val anchor = if (routes.size == 1) {
                geom[geom.size / 2]
            } else {
                pickMostDistinctPoint(
                    candidates = sampledByRoute[idx],
                    others = sampledByRoute.filterIndexed { otherIdx, _ -> otherIdx != idx }.flatten(),
                    fallback = geom[geom.size / 2],
                )
            }

            val min = durationMinutes(route)
            val isSelected = idx == safeSelected
            val text = if (isSelected) {
                "$min мин"
            } else {
                val diff = min - selectedMin
                when {
                    diff > 0 -> "+$diff мин"
                    diff < 0 -> "$diff мин"
                    else -> {
                        val km = String.format(Locale.US, "%.1f", route.totalDistanceMeters / 1000.0)
                            .replace('.', ',')
                        "$min мин · $km км"
                    }
                }
            }

            placements.add(
                RouteBadgePlacement(
                    routeIndex = idx,
                    lat = anchor.lat,
                    lon = anchor.lon,
                    text = text,
                    isSelected = isSelected,
                ),
            )
        }

        // Unselected badges first, selected badge last so selected renders cleanly on top
        return placements.sortedBy { if (it.isSelected) 1 else 0 }
    }

    private fun durationMinutes(route: NavigationRoute): Int =
        (route.totalDurationSeconds / 60.0).toInt().coerceAtLeast(1)

    private fun sampleMiddlePoints(geom: List<RoutePoint>): List<RoutePoint> {
        if (geom.isEmpty()) return emptyList()
        if (geom.size <= 3) return listOf(geom[geom.size / 2])

        val start = (geom.size * 0.20).toInt().coerceIn(0, geom.lastIndex)
        val end = (geom.size * 0.80).toInt().coerceIn(start, geom.lastIndex)
        val span = (end - start).coerceAtLeast(1)
        val step = (span / 24).coerceAtLeast(1)

        val result = ArrayList<RoutePoint>(26)
        var i = start
        while (i <= end) {
            result.add(geom[i])
            i += step
        }
        return result
    }

    private fun pickMostDistinctPoint(
        candidates: List<RoutePoint>,
        others: List<RoutePoint>,
        fallback: RoutePoint,
    ): RoutePoint {
        if (candidates.isEmpty()) return fallback
        if (others.isEmpty()) return candidates[candidates.size / 2]

        var best = candidates[candidates.size / 2]
        var bestMinDistSq = -1.0

        for (pt in candidates) {
            val cosLat = cos(Math.toRadians(pt.lat)).coerceAtLeast(0.05)
            var minDistSq = Double.MAX_VALUE
            for (other in others) {
                val dLat = pt.lat - other.lat
                val dLon = (pt.lon - other.lon) * cosLat
                val dSq = dLat * dLat + dLon * dLon
                if (dSq < minDistSq) {
                    minDistSq = dSq
                }
            }
            if (minDistSq > bestMinDistSq) {
                bestMinDistSq = minDistSq
                best = pt
            }
        }
        return best
    }
}
