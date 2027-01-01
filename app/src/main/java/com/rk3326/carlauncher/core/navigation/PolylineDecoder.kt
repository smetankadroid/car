package com.rk3326.carlauncher.core.navigation

/**
 * Decoder for encoded polylines (Valhalla uses precision = 1e6).
 * Safe against empty or truncated inputs.
 */
object PolylineDecoder {
    fun decode(encoded: String, precision: Double = 1e6): List<RoutePoint> {
        if (encoded.isEmpty() || precision <= 0.0) return emptyList()
        val points = ArrayList<RoutePoint>(encoded.length / 4)
        var index = 0
        var lat = 0L
        var lon = 0L
        val len = encoded.length

        while (index < len) {
            val dLat = decodeNextDelta(encoded, index) ?: break
            lat += dLat.first
            index = dLat.second

            val dLon = decodeNextDelta(encoded, index) ?: break
            lon += dLon.first
            index = dLon.second

            points.add(RoutePoint(lat = lat / precision, lon = lon / precision))
        }
        return points
    }

    private fun decodeNextDelta(encoded: String, startIndex: Int): Pair<Long, Int>? {
        var index = startIndex
        var shift = 0
        var result = 0L
        val len = encoded.length

        while (index < len) {
            val b = encoded[index++].code - 63
            if (b < 0) return null
            result = result or ((b and 0x1F).toLong() shl shift)
            shift += 5
            if (b < 0x20) {
                val delta = if ((result and 1L) != 0L) (result shr 1).inv() else (result shr 1)
                return delta to index
            }
            if (shift >= 60) return null
        }
        return null
    }
}
