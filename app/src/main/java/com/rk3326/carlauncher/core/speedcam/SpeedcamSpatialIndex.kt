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

    /**
     * Queries all real cameras inside the visible map viewport bounds, clamping span
     * to keep cell iteration bounded on RK3326 and capping by nearest distance to center.
     */
    fun queryBounds(
        southLat: Double,
        westLon: Double,
        northLat: Double,
        eastLon: Double,
        centerLat: Double,
        centerLon: Double,
        maxCount: Int = 250,
    ): List<Speedcam> {
        if (buckets.isEmpty() || maxCount <= 0) return emptyList()
        if (northLat < southLat || eastLon < westLon) return emptyList()

        val minLat = maxOf(southLat, centerLat - MAX_BOUND_LAT_HALF_SPAN).coerceIn(-85.0, 85.0)
        val maxLat = minOf(northLat, centerLat + MAX_BOUND_LAT_HALF_SPAN).coerceIn(minLat, 85.0)
        val minLon = maxOf(westLon, centerLon - MAX_BOUND_LON_HALF_SPAN).coerceIn(-180.0, 180.0)
        val maxLon = minOf(eastLon, centerLon + MAX_BOUND_LON_HALF_SPAN).coerceIn(minLon, 180.0)

        val latCellMin = latToCell(minLat)
        val latCellMax = latToCell(maxLat)
        val lonCellMin = lonToCell(minLon)
        val lonCellMax = lonToCell(maxLon)

        val result = ArrayList<Speedcam>(64)
        for (cLat in latCellMin..latCellMax) {
            for (cLon in lonCellMin..lonCellMax) {
                val list = buckets[cellKey(cLat, cLon)] ?: continue
                for (cam in list) {
                    if (cam.type.isCamera && cam.latitude in minLat..maxLat && cam.longitude in minLon..maxLon) {
                        result.add(cam)
                    }
                }
            }
        }
        if (result.size <= maxCount) return result

        val cosLat = abs(cos(Math.toRadians(centerLat))).coerceAtLeast(0.05)
        result.sortBy { cam ->
            val dLat = cam.latitude - centerLat
            val dLon = (cam.longitude - centerLon) * cosLat
            dLat * dLat + dLon * dLon
        }
        return result.subList(0, maxCount).toList()
    }

    /**
     * Collects all real cameras from spatial grid buckets touched by the polyline corridor,
     * deduplicated by camera id.
     */
    fun queryPolylineCells(
        lats: DoubleArray,
        lons: DoubleArray,
        marginMeters: Double = 60.0,
    ): List<Speedcam> {
        if (buckets.isEmpty() || lats.isEmpty() || lats.size != lons.size) return emptyList()

        val visitedCells = HashSet<Long>()
        val latPad = marginMeters / METERS_PER_DEG_LAT

        if (lats.size == 1) {
            val lat = lats[0]
            val lon = lons[0]
            val cosLat = abs(cos(Math.toRadians(lat))).coerceAtLeast(0.05)
            val lonPad = marginMeters / (METERS_PER_DEG_LAT * cosLat)
            for (cLat in latToCell(lat - latPad)..latToCell(lat + latPad)) {
                for (cLon in lonToCell(lon - lonPad)..lonToCell(lon + lonPad)) {
                    visitedCells.add(cellKey(cLat, cLon))
                }
            }
        } else {
            for (i in 0 until lats.lastIndex) {
                val aLat = lats[i]
                val aLon = lons[i]
                val bLat = lats[i + 1]
                val bLon = lons[i + 1]
                val segLen = GeoMath.distanceMeters(aLat, aLon, bLat, bLon)
                val steps = ceil(segLen / 1_500.0).toInt().coerceAtLeast(1)
                for (s in 0 until steps) {
                    val t0 = s.toDouble() / steps
                    val t1 = (s + 1).toDouble() / steps
                    val lat0 = aLat + (bLat - aLat) * t0
                    val lon0 = aLon + (bLon - aLon) * t0
                    val lat1 = aLat + (bLat - aLat) * t1
                    val lon1 = aLon + (bLon - aLon) * t1
                    val minLat = minOf(lat0, lat1) - latPad
                    val maxLat = maxOf(lat0, lat1) + latPad
                    val cosLat = abs(cos(Math.toRadians((lat0 + lat1) * 0.5))).coerceAtLeast(0.05)
                    val lonPad = marginMeters / (METERS_PER_DEG_LAT * cosLat)
                    val minLon = minOf(lon0, lon1) - lonPad
                    val maxLon = maxOf(lon0, lon1) + lonPad
                    for (cLat in latToCell(minLat)..latToCell(maxLat)) {
                        for (cLon in lonToCell(minLon)..lonToCell(maxLon)) {
                            visitedCells.add(cellKey(cLat, cLon))
                        }
                    }
                }
            }
        }

        val seenIds = HashSet<Long>()
        val result = ArrayList<Speedcam>(32)
        for (key in visitedCells) {
            val list = buckets[key] ?: continue
            for (cam in list) {
                if (cam.type.isCamera && seenIds.add(cam.id)) {
                    result.add(cam)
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
        private const val MAX_BOUND_LAT_HALF_SPAN = 1.5
        private const val MAX_BOUND_LON_HALF_SPAN = 2.5
    }
}
