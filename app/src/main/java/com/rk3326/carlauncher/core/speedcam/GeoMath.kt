package com.rk3326.carlauncher.core.speedcam

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val a = sinLat * sinLat + cos(rLat1) * cos(rLat2) * sinLon * sinLon
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_M * c
    }

    /**
     * Forward initial bearing in degrees `[0, 360)`.
     */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)

        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg % 360.0) + 360.0) % 360.0
    }

    /**
     * Shortest angular difference between two headings in degrees `[0, 180]`.
     */
    fun angularDifference(aDeg: Double, bDeg: Double): Double {
        val diff = abs(aDeg - bDeg) % 360.0
        return if (diff > 180.0) 360.0 - diff else diff
    }

    /**
     * Checks whether a car heading matches the camera's monitored direction.
     * - `DIRTYPE = 0` (`ALL`): always matches regardless of heading.
     * - `DIRTYPE = 1` (`ONE_DIRECTION`): matches when car heading is within `±toleranceDeg` of `directionDeg`.
     * - `DIRTYPE = 2` (`BOTH_DIRECTIONS`): matches `directionDeg` or `(directionDeg + 180) % 360` within `±toleranceDeg`.
     *
     * If `carBearingDeg` is NaN (stationary/no course), we return `false` to prevent phantom alerts.
     */
    fun matchesCameraDirection(
        carBearingDeg: Double,
        camera: Speedcam,
        toleranceDeg: Double = 40.0,
    ): Boolean {
        if (!carBearingDeg.isFinite()) return false
        return when (camera.dirType) {
            DirectionType.ALL -> true
            DirectionType.ONE_DIRECTION ->
                angularDifference(carBearingDeg, camera.directionDeg.toDouble()) <= toleranceDeg
            DirectionType.BOTH_DIRECTIONS -> {
                val forwardDiff = angularDifference(carBearingDeg, camera.directionDeg.toDouble())
                val reverseDir = (camera.directionDeg + 180) % 360
                val reverseDiff = angularDifference(carBearingDeg, reverseDir.toDouble())
                forwardDiff <= toleranceDeg || reverseDiff <= toleranceDeg
            }
        }
    }

    /**
     * Returns true if the camera lies inside the forward cone relative to the car's heading.
     * If `carBearingDeg` is NaN (stationary/no course), returns `false`.
     */
    fun isCameraAhead(
        carLat: Double,
        carLon: Double,
        carBearingDeg: Double,
        camera: Speedcam,
        coneDeg: Double = 55.0,
    ): Boolean {
        if (!carBearingDeg.isFinite()) return false
        val bearingToCam = bearingDegrees(carLat, carLon, camera.latitude, camera.longitude)
        return angularDifference(carBearingDeg, bearingToCam) <= coneDeg
    }
}
