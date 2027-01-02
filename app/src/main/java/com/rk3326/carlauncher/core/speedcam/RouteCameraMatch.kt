package com.rk3326.carlauncher.core.speedcam

/**
 * A speedcam matched tightly against a route polyline, storing its arc-length position
 * along the route and perpendicular cross-track distance from the polyline.
 */
data class RouteCameraMatch(
    val camera: Speedcam,
    val distAlongRouteMeters: Double,
    val crossTrackMeters: Double,
)
