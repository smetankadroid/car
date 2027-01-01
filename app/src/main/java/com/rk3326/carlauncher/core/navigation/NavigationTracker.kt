package com.rk3326.carlauncher.core.navigation

import com.rk3326.carlauncher.core.speedcam.GeoMath
import kotlin.math.cos
import kotlin.math.roundToInt

data class NavigationEvaluation(
    val state: ActiveNavigationState,
    val isOffRoute: Boolean,
)

/**
 * Pure Kotlin route progress tracker evaluating car coordinates against a [NavigationRoute]
 * using polyline segment projection (accurate even between widely spaced highway vertices).
 */
object NavigationTracker {
    private const val ARRIVAL_RADIUS_METERS = 45.0
    private const val OFF_ROUTE_THRESHOLD_METERS = 75.0
    private const val METERS_PER_DEG_LAT = 111_320.0

    fun evaluate(
        route: NavigationRoute,
        carLat: Double,
        carLon: Double,
        isRerouting: Boolean = false,
    ): NavigationEvaluation {
        val distToDest = GeoMath.distanceMeters(carLat, carLon, route.destLat, route.destLon)
        if (distToDest <= ARRIVAL_RADIUS_METERS) {
            return NavigationEvaluation(
                state = ActiveNavigationState(
                    route = route,
                    remainingDistanceMeters = 0,
                    remainingDurationSeconds = 0,
                    nextStep = route.steps.lastOrNull(),
                    distanceToNextStepMeters = 0,
                    isRerouting = false,
                    hasArrived = true,
                ),
                isOffRoute = false,
            )
        }

        val geom = route.geometry
        if (geom.size < 2) {
            return NavigationEvaluation(
                state = ActiveNavigationState(
                    route = route,
                    remainingDistanceMeters = distToDest.roundToInt(),
                    remainingDurationSeconds = (distToDest / 10.0).roundToInt(),
                    nextStep = route.steps.firstOrNull(),
                    distanceToNextStepMeters = distToDest.roundToInt(),
                    isRerouting = isRerouting,
                ),
                isOffRoute = false,
            )
        }

        // Project car onto the closest segment [i, i+1]
        var bestSegIdx = 0
        var bestCrossTrackDist = Double.MAX_VALUE
        var bestProjLat = geom[0].lat
        var bestProjLon = geom[0].lon

        for (i in 0 until geom.lastIndex) {
            val a = geom[i]
            val b = geom[i + 1]
            val (projLat, projLon) = projectPointToSegment(carLat, carLon, a.lat, a.lon, b.lat, b.lon)
            val d = GeoMath.distanceMeters(carLat, carLon, projLat, projLon)
            if (d < bestCrossTrackDist) {
                bestCrossTrackDist = d
                bestSegIdx = i
                bestProjLat = projLat
                bestProjLon = projLon
            }
        }

        // Remaining distance along the route from projected point to destination
        var remaining = GeoMath.distanceMeters(
            bestProjLat,
            bestProjLon,
            geom[bestSegIdx + 1].lat,
            geom[bestSegIdx + 1].lon,
        )
        for (i in (bestSegIdx + 1) until geom.lastIndex) {
            remaining += GeoMath.distanceMeters(geom[i].lat, geom[i].lon, geom[i + 1].lat, geom[i + 1].lon)
        }

        val ratio = if (route.totalDistanceMeters > 1.0) {
            (remaining / route.totalDistanceMeters).coerceIn(0.0, 1.5)
        } else {
            1.0
        }
        val remainingDurationSec = (route.totalDurationSeconds * ratio).roundToInt().coerceAtLeast(0)

        // Pick next upcoming maneuver step ahead of current segment
        val candidateSteps = route.steps.filter { it.maneuver != ManeuverType.DEPART }
        val chosenStep: RouteStep?
        val distToStep: Double
        if (candidateSteps.isEmpty()) {
            chosenStep = route.steps.lastOrNull()
            distToStep = remaining
        } else {
            var bestStep = candidateSteps.last()
            var bestStepDist = GeoMath.distanceMeters(carLat, carLon, bestStep.targetLat, bestStep.targetLon)
            for (step in candidateSteps) {
                if (step.maneuver == ManeuverType.ARRIVE) continue
                val d = GeoMath.distanceMeters(carLat, carLon, step.targetLat, step.targetLon)
                if (d > 25.0) {
                    val stepVertexIdx = findNearestVertexIndex(geom, step.targetLat, step.targetLon)
                    if (stepVertexIdx >= bestSegIdx + 1) {
                        bestStep = step
                        bestStepDist = d
                        break
                    }
                }
            }
            chosenStep = bestStep
            distToStep = bestStepDist
        }

        return NavigationEvaluation(
            state = ActiveNavigationState(
                route = route,
                remainingDistanceMeters = remaining.roundToInt().coerceAtLeast(0),
                remainingDurationSeconds = remainingDurationSec,
                nextStep = chosenStep,
                distanceToNextStepMeters = distToStep.roundToInt().coerceAtLeast(0),
                isRerouting = isRerouting,
                hasArrived = false,
            ),
            isOffRoute = bestCrossTrackDist > OFF_ROUTE_THRESHOLD_METERS,
        )
    }

    private fun projectPointToSegment(
        pLat: Double,
        pLon: Double,
        aLat: Double,
        aLon: Double,
        bLat: Double,
        bLon: Double,
    ): Pair<Double, Double> {
        val cosLat = cos(Math.toRadians((aLat + bLat) * 0.5)).coerceAtLeast(0.05)
        val ax = (aLon - pLon) * METERS_PER_DEG_LAT * cosLat
        val ay = (aLat - pLat) * METERS_PER_DEG_LAT
        val bx = (bLon - pLon) * METERS_PER_DEG_LAT * cosLat
        val by = (bLat - pLat) * METERS_PER_DEG_LAT

        val abx = bx - ax
        val aby = by - ay
        val abLenSq = abx * abx + aby * aby
        if (abLenSq < 1e-6) return aLat to aLon

        // Closest t along A->B to origin (car P)
        val t = (-(ax * abx + ay * aby) / abLenSq).coerceIn(0.0, 1.0)
        return (aLat + (bLat - aLat) * t) to (aLon + (bLon - aLon) * t)
    }

    private fun findNearestVertexIndex(geom: List<RoutePoint>, lat: Double, lon: Double): Int {
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in geom.indices) {
            val d = GeoMath.distanceMeters(lat, lon, geom[i].lat, geom[i].lon)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }
}
