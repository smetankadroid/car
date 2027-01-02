package com.rk3326.carlauncher.core.map

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.rk3326.carlauncher.core.navigation.RoutePoint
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

/**
 * Pure Android [LocationManager] tracker (no Google Play Services required — ideal for RK3326).
 * Uses [GpsMotionFilter] to eliminate stationary 1–4 km/h jitter and coordinate wandering,
 * and supports Demo GPS simulation along either the bundled Moscow loop or an active navigation route.
 */
class GpsLocationTracker(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val motionFilter = GpsMotionFilter()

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

    private var realListening = false
    private var demoJob: Job? = null
    @Volatile
    private var demoRouteOverride: List<RoutePoint>? = null
    @Volatile
    private var demoRouteResetRequested = false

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
                val ageMs = System.currentTimeMillis() - best.time
                val fresh = ageMs in 0..30_000L
                val sanitized = Location(best).apply {
                    if (!fresh) {
                        removeSpeed()
                        removeBearing()
                    }
                }
                emitRealLocation(sanitized)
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

    fun seedInitialLocation(lat: Double, lon: Double) {
        if (!_hasGpsFix.value && demoJob?.isActive != true) {
            _location.value = _location.value.copy(
                latitude = lat,
                longitude = lon,
                speedKmh = 0,
                isDemo = false,
                timestampMs = System.currentTimeMillis(),
            )
        }
    }

    /**
     * When Demo GPS is active, supplying a route polyline drives the puck along the route.
     */
    fun setDemoNavigationGeometry(points: List<RoutePoint>?) {
        demoRouteOverride = points?.takeIf { it.size >= 2 }
        demoRouteResetRequested = true
    }

    private fun startDemoRoute() {
        if (demoJob?.isActive == true) return
        demoJob = scope.launch(Dispatchers.Default) {
            var segIdx = 0
            var t = 0.0
            var activeList: List<RoutePoint> = demoRouteOverride ?: DEMO_WAYPOINTS
            while (isActive) {
                if (demoRouteResetRequested) {
                    demoRouteResetRequested = false
                    activeList = demoRouteOverride ?: DEMO_WAYPOINTS
                    segIdx = 0
                    t = 0.0
                }

                if (segIdx >= activeList.lastIndex) {
                    if (demoRouteOverride != null) {
                        // Hold at destination on active route
                        val end = activeList.last()
                        _location.value = _location.value.copy(
                            latitude = end.lat,
                            longitude = end.lon,
                            speedKmh = 0,
                            isDemo = true,
                            timestampMs = System.currentTimeMillis(),
                        )
                        delay(700L)
                        continue
                    }
                    segIdx = 0
                }

                val p1 = activeList[segIdx]
                val p2 = activeList[segIdx + 1]
                val lat = p1.lat + (p2.lat - p1.lat) * t
                val lon = p1.lon + (p2.lon - p1.lon) * t
                val bearing = GeoMath.bearingDegrees(p1.lat, p1.lon, p2.lat, p2.lon).toFloat()

                val speed = if (demoRouteOverride != null) {
                    54
                } else {
                    when (segIdx) {
                        1 -> 86
                        3 -> 104
                        else -> 64
                    }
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
                t += if (demoRouteOverride != null) 0.35 else 0.05
                if (t >= 1.0) {
                    t = 0.0
                    segIdx++
                }
            }
        }
    }

    private fun stopDemoRoute() {
        demoJob?.cancel()
        demoJob = null
    }

    private fun emitRealLocation(loc: Location) {
        val isGps = loc.provider == LocationManager.GPS_PROVIDER
        val filtered = motionFilter.process(
            isGpsProvider = isGps,
            latitude = loc.latitude,
            longitude = loc.longitude,
            rawSpeedMs = if (loc.hasSpeed()) loc.speed else null,
            rawBearingDeg = if (loc.hasBearing()) loc.bearing else null,
            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else 20f,
            timestampMs = System.currentTimeMillis(),
        ) ?: return

        _hasGpsFix.value = true
        _location.value = filtered
    }

    fun release() {
        stopDemoRoute()
        stopRealUpdates()
    }

    companion object {
        // Moscow Tverskaya -> Pushkinskaya -> Leningradskiy prospekt (matches DEMO_SPEEDCAM_TXT)
        private val DEMO_WAYPOINTS = listOf(
            RoutePoint(55.7565, 37.6145),
            RoutePoint(55.7628, 37.6062),
            RoutePoint(55.7705, 37.5948),
            RoutePoint(55.7785, 37.5800),
            RoutePoint(55.7875, 37.5620),
            RoutePoint(55.7965, 37.5425),
            RoutePoint(55.8045, 37.5240),
        )
    }
}
