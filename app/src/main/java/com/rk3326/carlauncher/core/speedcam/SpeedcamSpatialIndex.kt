package com.rk3326.carlauncher.core.speedcam

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor

/**
 * Lightweight in-memory uniform grid spatial index for fast radius queries on RK3326.
 * Applies latitude correction to longitude cell span so queries remain accurate at 55–70°N.
 */
class SpeedcamSpatialIndex(
    cameras: List<Speedcam> = emptyList(),
    private val cellDeg: Double = DEFAULT_CELL_DEG,
) {
    private val buckets = HashMap<Long, MutableList<Speedcam>>((cameras.size / 3).coerceIn(64, 32_768))
    val size: Int = cameras.size

    init {
        for (cam in cameras) {
            val key = cellKey(latToCell(cam.latitude), lonToCell(cam.longitude))
            buckets.getOrPut(key) { ArrayList(4) }.add(cam)
        }
    }

    fun queryNearby(
        lat: Double,
        lon: Double,
        radiusMeters: Double,
    ): List<Speedcam> {
        if (buckets.isEmpty() || radiusMeters <= 0.0) return emptyList()

        val latDegSpan = radiusMeters / METERS_PER_DEG_LAT
        val cosLat = abs(cos(Math.toRadians(lat))).coerceAtLeast(0.05)
        val lonDegSpan = radiusMeters / (METERS_PER_DEG_LAT * cosLat)

        val latSteps = ceil(latDegSpan / cellDeg).toInt().coerceAtLeast(1)
        val lonSteps = ceil(lonDegSpan / cellDeg).toInt().coerceAtLeast(1)

        val centerLatCell = latToCell(lat)
        val centerLonCell = lonToCell(lon)

        val result = ArrayList<Speedcam>(16)
        for (dLat in -latSteps..latSteps) {
            val cLat = centerLatCell + dLat
            for (dLon in -lonSteps..lonSteps) {
                val cLon = centerLonCell + dLon
                val list = buckets[cellKey(cLat, cLon)] ?: continue
                for (cam in list) {
                    if (GeoMath.distanceMeters(lat, lon, cam.latitude, cam.longitude) <= radiusMeters) {
                        result.add(cam)
                    }
                }
            }
        }
        return result
    }

    private fun latToCell(lat: Double): Int = floor(lat / cellDeg).toInt()
    private fun lonToCell(lon: Double): Int = floor(lon / cellDeg).toInt()

    private fun cellKey(latCell: Int, lonCell: Int): Long {
        return (latCell.toLong() shl 32) or (lonCell.toLong() and 0xFFFFFFFFL)
    }

    companion object {
        const val DEFAULT_CELL_DEG = 0.02 // ~2.22 km latitude
        private const val METERS_PER_DEG_LAT = 111_320.0
    }
}
