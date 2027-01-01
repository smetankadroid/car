package com.rk3326.carlauncher.core.map

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.rk3326.carlauncher.core.speedcam.GeoMath
import com.rk3326.carlauncher.core.system.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Pure Android [LocationManager] tracker (no Google Play Services required — ideal for RK3326).
 * Includes speed drift clamping (`< 2.5 km/h` -> `0`), gentle bearing smoothing, and an optional
 * Demo GPS route simulator driving past the bundled Moscow speedcams for indoor testing.
 */
class GpsLocationTracker(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _location = MutableStateFlow(
        CarLocation(
            latitude = 55.7558,
            longitude = 37.6173,
            speedKmh = 0,
            bearingDeg = 322f,
            isDemo = false,
        ),
    )
    val location: StateFlow<CarLocation> = _location.asStateFlow()

    private val _hasGpsFix = MutableStateFlow(false)
    val hasGpsFix: StateFlow<Boolean> = _hasGpsFix.asStateFlow()

    private var smoothedBearing: Float = 0f
    private var hasBearing = false
    private var realListening = false
    private var demoJob: Job? = null

    private val listener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            if (demoJob?.isActive == true) return
            emitRealLocation(loc)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    @SuppressLint("MissingPermission")
    fun startRealUpdates() {
        if (realListening || !PermissionHelper.hasLocationPermission(appContext)) return

        runCatching {
            val lastGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val lastNet = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val best = lastGps ?: lastNet
            if (best != null && demoJob?.isActive != true) {
                emitRealLocation(best)
            }

            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    750L,
                    2f,
                    listener,
                    Looper.getMainLooper(),
                )
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    2500L,
                    10f,
                    listener,
                    Looper.getMainLooper(),
                )
            }
            realListening = true
        }
    }

    fun stopRealUpdates() {
        if (!realListening) return
        runCatching { locationManager.removeUpdates(listener) }
        realListening = false
    }

    fun setDemoRouteEnabled(enabled: Boolean) {
        if (enabled) {
            startDemoRoute()
        } else {
            stopDemoRoute()
        }
    }

    private fun startDemoRoute() {
        if (demoJob?.isActive == true) return
        demoJob = scope.launch(Dispatchers.Default) {
            var segIdx = 0
            var t = 0.0
            while (isActive) {
                val p1 = DEMO_WAYPOINTS[segIdx]
                val p2 = DEMO_WAYPOINTS[(segIdx + 1) % DEMO_WAYPOINTS.size]
                val lat = p1.lat + (p2.lat - p1.lat) * t
                val lon = p1.lon + (p2.lon - p1.lon) * t
                val bearing = GeoMath.bearingDegrees(p1.lat, p1.lon, p2.lat, p2.lon).toFloat()

                // Alternate realistic city speed + brief overspeed near cam 1002 & 1004 to demonstrate alert
                val speed = when (segIdx) {
                    1 -> 86
                    3 -> 104
                    else -> 64
                }

                _location.value = CarLocation(
                    latitude = lat,
                    longitude = lon,
                    speedKmh = speed,
                    bearingDeg = bearing,
                    accuracyMeters = 5f,
                    isDemo = true,
                    timestampMs = System.currentTimeMillis(),
                )
                _hasGpsFix.value = true

                delay(700L)
                t += 0.05
                if (t >= 1.0) {
                    t = 0.0
                    segIdx = (segIdx + 1) % (DEMO_WAYPOINTS.size - 1)
                }
            }
        }
    }

    private fun stopDemoRoute() {
        demoJob?.cancel()
        demoJob = null
    }

    private fun emitRealLocation(loc: Location) {
        val rawSpeedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f
        // Suppress stationary GPS drift noise below 2.5 km/h
        val speedKmh = if (rawSpeedKmh < 2.5f) 0 else rawSpeedKmh.roundToInt()

        val bearing = if (loc.hasBearing() && speedKmh >= 4) {
            val target = loc.bearing
            smoothedBearing = if (!hasBearing) {
                hasBearing = true
                target
            } else {
                smoothAngle(smoothedBearing, target, 0.35f)
            }
            smoothedBearing
        } else {
            smoothedBearing
        }

        _hasGpsFix.value = true
        _location.value = CarLocation(
            latitude = loc.latitude,
            longitude = loc.longitude,
            speedKmh = speedKmh,
            bearingDeg = bearing,
            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else 0f,
            isDemo = false,
            timestampMs = System.currentTimeMillis(),
        )
    }

    private fun smoothAngle(current: Float, target: Float, factor: Float): Float {
        var delta = (target - current) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return ((current + delta * factor) % 360f + 360f) % 360f
    }

    fun release() {
        stopDemoRoute()
        stopRealUpdates()
    }

    private data class Waypoint(val lat: Double, val lon: Double)

    companion object {
        // Moscow Tverskaya -> Pushkinskaya -> Leningradskiy prospekt (matches DEMO_SPEEDCAM_TXT)
        private val DEMO_WAYPOINTS = listOf(
            Waypoint(55.7565, 37.6145),
            Waypoint(55.7628, 37.6062),
            Waypoint(55.7705, 37.5948),
            Waypoint(55.7785, 37.5800),
            Waypoint(55.7875, 37.5620),
            Waypoint(55.7965, 37.5425),
            Waypoint(55.8045, 37.5240),
        )
    }
}
