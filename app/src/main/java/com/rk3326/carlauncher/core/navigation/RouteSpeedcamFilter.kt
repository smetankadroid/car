package com.rk3326.carlauncher.core.navigation

import com.rk3326.carlauncher.core.speedcam.GeoMath
import com.rk3326.carlauncher.core.speedcam.RouteCameraMatch
import com.rk3326.carlauncher.core.speedcam.SpeedcamSpatialIndex
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Filters speedcams strictly to those lying directly on the route polyline (within cross-track
 * tolerance) and matching the travel direction of the matched segment (with turn-boundary grace).
 */
object RouteSpeedcamFilter {
    private const val METERS_PER_DEG_LAT = 111_320.0

    fun findCamerasOnRoute(
        route: NavigationRoute,
        index: SpeedcamSpatialIndex,
        maxCrossTrackMeters: Double = 35.0,
        directionToleranceDeg: Double = 45.0,
    ): List<RouteCameraMatch> {
        val geom = route.geometry
        if (geom.size < 2 || index.size == 0) return emptyList()

        val lats = DoubleArray(geom.size)
        val lons = DoubleArray(geom.size)
        val cumDist = DoubleArray(geom.size)
        lats[0] = geom[0].lat
        lons[0] = geom[0].lon
        for (i in 1 until geom.size) {
            lats[i] = geom[i].lat
            lons[i] = geom[i].lon
            cumDist[i] = cumDist[i - 1] + GeoMath.distanceMeters(
                geom[i - 1].lat,
                geom[i - 1].lon,
                geom[i].lat,
                geom[i].lon,
            )
        }

        val candidates = index.queryPolylineCells(
            lats = lats,
            lons = lons,
            marginMeters = maxCrossTrackMeters + 40.0,
        )
        if (candidates.isEmpty()) return emptyList()

        val latEps = (maxCrossTrackMeters + 15.0) / METERS_PER_DEG_LAT
        val matches = ArrayList<RouteCameraMatch>()

        for (cam in candidates) {
            if (!cam.type.isCamera) continue
            val cosLat = abs(cos(Math.toRadians(cam.latitude))).coerceAtLeast(0.05)
            val lonEps = latEps / cosLat

            var matched = false
            var bestCrossTrack = Double.MAX_VALUE
            var bestDistAlong = 0.0

            for (i in 0 until geom.lastIndex) {
                val a = geom[i]
                val b = geom[i + 1]
                val minLat = min(a.lat, b.lat) - latEps
                val maxLat = max(a.lat, b.lat) + latEps
                if (cam.latitude < minLat || cam.latitude > maxLat) continue
                val minLon = min(a.lon, b.lon) - lonEps
                val maxLon = max(a.lon, b.lon) + lonEps
                if (cam.longitude < minLon || cam.longitude > maxLon) continue

                val (projLat, projLon, t) = projectPointToSegment(
                    pLat = cam.latitude,
                    pLon = cam.longitude,
                    aLat = a.lat,
                    aLon = a.lon,
                    bLat = b.lat,
                    bLon = b.lon,
                )
                val crossTrack = GeoMath.distanceMeters(cam.latitude, cam.longitude, projLat, projLon)
                if (crossTrack > maxCrossTrackMeters) continue

                val segBearing = GeoMath.bearingDegrees(a.lat, a.lon, b.lat, b.lon)
                var directionOk = GeoMath.matchesCameraDirection(segBearing, cam, directionToleranceDeg)
                if (!directionOk && t < 0.25 && i > 0) {
                    val prev = geom[i - 1]
                    val prevBearing = GeoMath.bearingDegrees(prev.lat, prev.lon, a.lat, a.lon)
                    directionOk = GeoMath.matchesCameraDirection(prevBearing, cam, directionToleranceDeg)
                }
                if (!directionOk && t > 0.75 && i + 1 < geom.lastIndex) {
                    val next = geom[i + 2]
                    val nextBearing = GeoMath.bearingDegrees(b.lat, b.lon, next.lat, next.lon)
                    directionOk = GeoMath.matchesCameraDirection(nextBearing, cam, directionToleranceDeg)
                }
                if (!directionOk) continue

                if (crossTrack < bestCrossTrack) {
                    matched = true
                    bestCrossTrack = crossTrack
                    bestDistAlong = cumDist[i] + GeoMath.distanceMeters(a.lat, a.lon, projLat, projLon)
                }
            }

            if (matched) {
                matches.add(
                    RouteCameraMatch(
                        camera = cam,
                        distAlongRouteMeters = bestDistAlong,
                        crossTrackMeters = bestCrossTrack,
                    ),
                )
            }
        }

        matches.sortBy { it.distAlongRouteMeters }
        return matches
    }

    private data class Projection(
        val lat: Double,
        val lon: Double,
        val t: Double,
    )

    private fun projectPointToSegment(
        pLat: Double,
        pLon: Double,
        aLat: Double,
        aLon: Double,
        bLat: Double,
        bLon: Double,
    ): Projection {
        val cosLat = cos(Math.toRadians((aLat + bLat) * 0.5)).coerceAtLeast(0.05)
        val ax = (aLon - pLon) * METERS_PER_DEG_LAT * cosLat
        val ay = (aLat - pLat) * METERS_PER_DEG_LAT
        val bx = (bLon - pLon) * METERS_PER_DEG_LAT * cosLat
        val by = (bLat - pLat) * METERS_PER_DEG_LAT

        val abx = bx - ax
        val aby = by - ay
        val abLenSq = abx * abx + aby * aby
        if (abLenSq < 1e-6) return Projection(aLat, aLon, 0.0)

        val t = (-(ax * abx + ay * aby) / abLenSq).coerceIn(0.0, 1.0)
        return Projection(
            lat = aLat + (bLat - aLat) * t,
            lon = aLon + (bLon - aLon) * t,
            t = t,
        )
    }
}
