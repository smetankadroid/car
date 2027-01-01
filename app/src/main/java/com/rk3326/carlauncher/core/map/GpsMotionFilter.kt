package com.rk3326.carlauncher.core.map

import com.rk3326.carlauncher.core.speedcam.GeoMath
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure, testable GPS drift & speed hysteresis filter.
 * Prevents stationary jitter (`1–4 km/h` and wandering car puck) when parked indoors or at traffic lights.
 */
class GpsMotionFilter(
    private val networkIgnoreWindowMs: Long = 15_000L,
    private val maxAccuracyMeters: Float = 45f,
    private val startMovingSpeedKmh: Float = 5.5f,
    private val startMovingDistanceMeters: Double = 10.0,
    private val stopMovingSmoothedSpeedKmh: Float = 3.5f,
    private val stopMovingRawSpeedKmh: Float = 3.0f,
    private val minBearingSpeedKmh: Int = 6,
) {
    private var hasAnchor = false
    private var anchorLat = 0.0
    private var anchorLon = 0.0
    private var lastBearingDeg = 0f
    private var hasBearing = false
    private var isMoving = false
    private var lastGpsTimestampMs = Long.MIN_VALUE
    private val speedSamples = ArrayDeque<Float>(3)

    fun reset() {
        hasAnchor = false
        anchorLat = 0.0
        anchorLon = 0.0
        lastBearingDeg = 0f
        hasBearing = false
        isMoving = false
        lastGpsTimestampMs = Long.MIN_VALUE
        speedSamples.clear()
    }

    /**
     * Returns filtered [CarLocation], or `null` if the fix should be ignored (noisy/stale network fix).
     */
    fun process(
        isGpsProvider: Boolean,
        latitude: Double,
        longitude: Double,
        rawSpeedMs: Float?,
        rawBearingDeg: Float?,
        accuracyMeters: Float,
        timestampMs: Long,
    ): CarLocation? {
        // 1. Ignore NETWORK fixes while recent GPS fixes are available
        if (!isGpsProvider && lastGpsTimestampMs != Long.MIN_VALUE &&
            (timestampMs - lastGpsTimestampMs) in 0..networkIgnoreWindowMs
        ) {
            return null
        }

        // 2. Reject poor-accuracy fixes once we already have an anchor
        if (hasAnchor && accuracyMeters > maxAccuracyMeters) {
            return null
        }

        if (isGpsProvider) {
            lastGpsTimestampMs = timestampMs
        }

        val rawSpeedKmh = ((rawSpeedMs ?: 0f) * 3.6f).coerceAtLeast(0f)

        if (!hasAnchor) {
            hasAnchor = true
            anchorLat = latitude
            anchorLon = longitude
            if (rawBearingDeg != null && rawSpeedKmh >= minBearingSpeedKmh) {
                lastBearingDeg = rawBearingDeg
                hasBearing = true
            }
            val initialSpeed = if (rawSpeedKmh >= startMovingSpeedKmh) {
                isMoving = true
                pushSpeedSample(rawSpeedKmh)
                rawSpeedKmh.roundToInt()
            } else {
                isMoving = false
                speedSamples.clear()
                0
            }
            return CarLocation(
                latitude = anchorLat,
                longitude = anchorLon,
                speedKmh = initialSpeed,
                bearingDeg = lastBearingDeg,
                accuracyMeters = accuracyMeters,
                isDemo = false,
                timestampMs = timestampMs,
            )
        }

        val distanceFromAnchor = GeoMath.distanceMeters(anchorLat, anchorLon, latitude, longitude)

        // 3. Speed hysteresis
        val filteredSpeedKmh: Int = if (!isMoving) {
            if (rawSpeedKmh >= startMovingSpeedKmh && distanceFromAnchor >= startMovingDistanceMeters) {
                isMoving = true
                speedSamples.clear()
                pushSpeedSample(rawSpeedKmh).roundToInt()
            } else {
                0
            }
        } else {
            val avg = pushSpeedSample(rawSpeedKmh)
            if (avg < stopMovingSmoothedSpeedKmh || rawSpeedKmh < stopMovingRawSpeedKmh) {
                isMoving = false
                speedSamples.clear()
                0
            } else {
                avg.roundToInt()
            }
        }

        // 4. Freeze coordinates & bearing while stationary within deadband
        if (filteredSpeedKmh == 0) {
            val deadband = max(12.0, accuracyMeters * 0.75)
            if (distanceFromAnchor >= deadband) {
                // Genuine relocation (e.g. emerged from tunnel / garage)
                anchorLat = latitude
                anchorLon = longitude
            }
            return CarLocation(
                latitude = anchorLat,
                longitude = anchorLon,
                speedKmh = 0,
                bearingDeg = lastBearingDeg,
                accuracyMeters = accuracyMeters,
                isDemo = false,
                timestampMs = timestampMs,
            )
        }

        // 5. Moving: update anchor & smooth bearing
        anchorLat = latitude
        anchorLon = longitude
        if (rawBearingDeg != null && filteredSpeedKmh >= minBearingSpeedKmh) {
            lastBearingDeg = if (!hasBearing) {
                hasBearing = true
                rawBearingDeg
            } else {
                smoothAngle(lastBearingDeg, rawBearingDeg, 0.35f)
            }
        }

        return CarLocation(
            latitude = anchorLat,
            longitude = anchorLon,
            speedKmh = filteredSpeedKmh,
            bearingDeg = lastBearingDeg,
            accuracyMeters = accuracyMeters,
            isDemo = false,
            timestampMs = timestampMs,
        )
    }

    private fun pushSpeedSample(sample: Float): Float {
        if (speedSamples.size == 3) speedSamples.removeFirst()
        speedSamples.addLast(sample)
        return speedSamples.average().toFloat()
    }

    private fun smoothAngle(current: Float, target: Float, factor: Float): Float {
        var delta = (target - current) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return ((current + delta * factor) % 360f + 360f) % 360f
    }
}
