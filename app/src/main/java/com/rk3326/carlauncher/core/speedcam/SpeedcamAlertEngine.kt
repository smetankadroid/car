package com.rk3326.carlauncher.core.speedcam

import kotlin.math.roundToInt

/**
 * Evaluates GPS position, speed, and heading against a [SpeedcamSpatialIndex]
 * with per-camera anti-spam cooldowns for approach and overspeed sound alerts.
 */
class SpeedcamAlertEngine(
    private val alertRadiusMeters: Double = 700.0,
    private val directionToleranceDeg: Double = 40.0,
    private val forwardConeDeg: Double = 55.0,
    private val approachCooldownMs: Long = 30_000L,
    private val overspeedCooldownMs: Long = 4_000L,
    private val voiceCooldownMs: Long = 25_000L,
    private val minMovingSpeedKmh: Int = 10,
) {
    private val lastApproachAlertMs = HashMap<Long, Long>()
    private val lastOverspeedAlertMs = HashMap<Long, Long>()
    private val lastVoiceAlertMs = HashMap<Long, Long>()

    fun reset() {
        lastApproachAlertMs.clear()
        lastOverspeedAlertMs.clear()
        lastVoiceAlertMs.clear()
    }

    fun evaluate(
        index: SpeedcamSpatialIndex,
        carLat: Double,
        carLon: Double,
        carBearingDeg: Double,
        speedKmh: Int,
        overspeedThresholdKmh: Int,
        nowMs: Long,
        voiceMarginKmh: Int = 10,
        routeCameras: List<RouteCameraMatch>? = null,
        carDistAlongRouteMeters: Double = Double.NaN,
    ): ActiveSpeedcamAlert? {
        if (speedKmh < minMovingSpeedKmh) return null

        var bestCamera: Speedcam? = null
        var bestDistance = Double.MAX_VALUE

        if (routeCameras != null && carDistAlongRouteMeters.isFinite()) {
            for (match in routeCameras) {
                val delta = match.distAlongRouteMeters - carDistAlongRouteMeters
                if (delta < 0.0 || delta > alertRadiusMeters) continue
                if (delta < bestDistance) {
                    bestDistance = delta
                    bestCamera = match.camera
                }
            }
        } else {
            if (index.size == 0) return null
            if (!carBearingDeg.isFinite()) return null

            val nearby = index.queryNearby(carLat, carLon, alertRadiusMeters)
            if (nearby.isEmpty()) return null

            for (cam in nearby) {
                if (!cam.type.isCamera) continue
                if (!GeoMath.matchesCameraDirection(carBearingDeg, cam, directionToleranceDeg)) continue
                if (!GeoMath.isCameraAhead(carLat, carLon, carBearingDeg, cam, forwardConeDeg)) continue

                val dist = GeoMath.distanceMeters(carLat, carLon, cam.latitude, cam.longitude)
                if (dist < bestDistance) {
                    bestDistance = dist
                    bestCamera = cam
                }
            }
        }

        val camera = bestCamera ?: return null
        val distanceM = bestDistance.roundToInt()
        val hasLimit = camera.speedLimitKmh > 0
        val excess = if (hasLimit) speedKmh - (camera.speedLimitKmh + overspeedThresholdKmh) else 0
        val isOverspeed = hasLimit && speedKmh > (camera.speedLimitKmh + overspeedThresholdKmh)

        val soundEvent = when {
            isOverspeed -> {
                val last = lastOverspeedAlertMs[camera.id] ?: -overspeedCooldownMs
                if (nowMs - last >= overspeedCooldownMs) {
                    lastOverspeedAlertMs[camera.id] = nowMs
                    lastApproachAlertMs[camera.id] = nowMs
                    SpeedcamSoundEvent.OVERSPEED_BEEP
                } else {
                    SpeedcamSoundEvent.NONE
                }
            }
            else -> {
                val last = lastApproachAlertMs[camera.id] ?: -approachCooldownMs
                if (nowMs - last >= approachCooldownMs) {
                    lastApproachAlertMs[camera.id] = nowMs
                    SpeedcamSoundEvent.APPROACH_BEEP
                } else {
                    SpeedcamSoundEvent.NONE
                }
            }
        }

        val exceedsVoiceThreshold = hasLimit && speedKmh >= (camera.speedLimitKmh + voiceMarginKmh)
        val shouldSpeak = if (exceedsVoiceThreshold) {
            val lastVoice = lastVoiceAlertMs[camera.id] ?: -voiceCooldownMs
            if (nowMs - lastVoice >= voiceCooldownMs) {
                lastVoiceAlertMs[camera.id] = nowMs
                true
            } else {
                false
            }
        } else {
            false
        }

        return ActiveSpeedcamAlert(
            camera = camera,
            distanceMeters = distanceM,
            isOverspeed = isOverspeed,
            currentSpeedKmh = speedKmh,
            excessKmh = excess.coerceAtLeast(0),
            soundEvent = soundEvent,
            shouldSpeakWarning = shouldSpeak,
        )
    }
}
