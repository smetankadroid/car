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
 * using polyline segment projection, road snapping, remaining geometry slicing, and exact
 * cumulative distances to both the next and following maneuvers.
 */
object NavigationTracker {
    private const val ARRIVAL_RADIUS_METERS = 45.0
    private const val OFF_ROUTE_THRESHOLD_METERS = 75.0
    private const val ROAD_SNAP_MAX_METERS = 35.0
    private const val MIN_STEP_AHEAD_METERS = 15.0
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
                    snappedLat = route.destLat,
                    snappedLon = route.destLon,
                    remainingGeometry = emptyList(),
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
                    snappedLat = carLat,
                    snappedLon = carLon,
                    remainingGeometry = geom,
                ),
                isOffRoute = false,
            )
        }

        // Precompute cumulative distance along polyline
        val cumDist = DoubleArray(geom.size)
        for (i in 1 until geom.size) {
            cumDist[i] = cumDist[i - 1] + GeoMath.distanceMeters(
                geom[i - 1].lat,
                geom[i - 1].lon,
                geom[i].lat,
                geom[i].lon,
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

        val segStartToProj = GeoMath.distanceMeters(
            geom[bestSegIdx].lat,
            geom[bestSegIdx].lon,
            bestProjLat,
            bestProjLon,
        )
        val carDistAlongRoute = cumDist[bestSegIdx] + segStartToProj
        val totalGeomLength = cumDist.last()
        val remaining = (totalGeomLength - carDistAlongRoute).coerceAtLeast(0.0)

        val ratio = if (route.totalDistanceMeters > 1.0) {
            (remaining / route.totalDistanceMeters).coerceIn(0.0, 1.5)
        } else {
            1.0
        }
        val remainingDurationSec = (route.totalDurationSeconds * ratio).roundToInt().coerceAtLeast(0)

        // Road snapping onto the projected route segment when within 35 m
        val isSnapped = bestCrossTrackDist <= ROAD_SNAP_MAX_METERS
        val snappedLat = if (isSnapped) bestProjLat else carLat
        val snappedLon = if (isSnapped) bestProjLon else carLon
        val snappedBearing = if (isSnapped) {
            GeoMath.bearingDegrees(
                geom[bestSegIdx].lat,
                geom[bestSegIdx].lon,
                geom[bestSegIdx + 1].lat,
                geom[bestSegIdx + 1].lon,
            ).toFloat()
        } else {
            null
        }

        // Remaining route polyline sliced at projected car point
        val remainingGeom = ArrayList<RoutePoint>(geom.size - bestSegIdx + 1)
        remainingGeom.add(RoutePoint(bestProjLat, bestProjLon))
        for (i in (bestSegIdx + 1) until geom.size) {
            remainingGeom.add(geom[i])
        }

        // Exact polyline distance to next & following maneuver
        val candidateSteps = route.steps.filter { it.maneuver != ManeuverType.DEPART }
        val stepEntries = candidateSteps.map { step ->
            val idx = if (step.shapeIndex in geom.indices) {
                step.shapeIndex
            } else {
                findNearestVertexIndex(geom, step.targetLat, step.targetLon)
            }
            step to idx
        }

        val chosenStep: RouteStep?
        val distToStep: Int
        val followingStep: RouteStep?
        val gapToFollowing: Int

        if (stepEntries.isEmpty()) {
            chosenStep = route.steps.lastOrNull()
            distToStep = remaining.roundToInt().coerceAtLeast(0)
            followingStep = null
            gapToFollowing = 0
        } else {
            val foundIdx = stepEntries.indexOfFirst { (_, vIdx) ->
                (cumDist[vIdx] - carDistAlongRoute) > MIN_STEP_AHEAD_METERS
            }
            val chosenListIdx = if (foundIdx >= 0) foundIdx else stepEntries.lastIndex
            val (nextStep, nextVertexIdx) = stepEntries[chosenListIdx]
            chosenStep = nextStep
            distToStep = (cumDist[nextVertexIdx] - carDistAlongRoute).roundToInt().coerceAtLeast(0)

            val followEntry = if (nextStep.maneuver != ManeuverType.ARRIVE) {
                stepEntries.getOrNull(chosenListIdx + 1)
            } else {
                null
            }
            if (followEntry != null) {
                followingStep = followEntry.first
                gapToFollowing = (cumDist[followEntry.second] - cumDist[nextVertexIdx])
                    .roundToInt()
                    .coerceAtLeast(0)
            } else {
                followingStep = null
                gapToFollowing = 0
            }
        }

        val sectionSpeedLimit = route.speedLimitSections
            .firstOrNull { bestSegIdx in it.startPointIndex..it.endPointIndex }
            ?.speedLimitKmh

        return NavigationEvaluation(
            state = ActiveNavigationState(
                route = route,
                remainingDistanceMeters = remaining.roundToInt().coerceAtLeast(0),
                remainingDurationSeconds = remainingDurationSec,
                nextStep = chosenStep,
                distanceToNextStepMeters = distToStep,
                isRerouting = isRerouting,
                hasArrived = false,
                followingStep = followingStep,
                distanceBetweenNextAndFollowingMeters = gapToFollowing,
                snappedLat = snappedLat,
                snappedLon = snappedLon,
                snappedBearingDeg = snappedBearing,
                remainingGeometry = remainingGeom,
                currentSpeedLimitKmh = sectionSpeedLimit,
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
