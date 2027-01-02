package com.rk3326.carlauncher.core.map

import com.rk3326.carlauncher.core.navigation.NavigationRoute
import com.rk3326.carlauncher.core.navigation.PickedMapPoint
import com.rk3326.carlauncher.core.navigation.RoutePoint
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.system.MapStylePref

enum class CameraFollowMode(val labelRu: String) {
    COURSE_UP("Курс"),
    NORTH_UP("Север"),
}

data class CarLocation(
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Int,
    val bearingDeg: Float,
    val accuracyMeters: Float = 0f,
    val isDemo: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class MapViewportBounds(
    val southLat: Double,
    val westLon: Double,
    val northLat: Double,
    val eastLon: Double,
    val centerLat: Double,
    val centerLon: Double,
    val zoom: Double,
)

/**
 * Abstraction layer for the 2D navigation map.
 * Default implementation: [MapLibreMapController] (OpenGL ES, SurfaceView, zero API key).
 *
 * Extension point for Yandex MapKit:
 * Implement this interface using `com.yandex.mapkit.mapview.MapView` (ensure `tilt = 0f`,
 * disable 3D buildings/night tilt, pass the API key from `local.properties` via `BuildConfig`,
 * never commit keys to git), and swap the factory inside `MapCard.kt`.
 */
interface MapController {
    val followMode: CameraFollowMode
    val isCenteredOnCar: Boolean

    fun updateCarLocation(location: CarLocation, animate: Boolean = true)
    fun updateVisibleSpeedcams(cameras: List<Speedcam>)
    fun updateRoutes(
        primaryRoute: List<RoutePoint>?,
        alternativeRoutes: List<List<RoutePoint>> = emptyList(),
        destination: RoutePoint? = null,
        waypoints: List<RoutePoint> = emptyList(),
    )
    fun updatePreviewRouteBadges(routes: List<NavigationRoute>, selectedIndex: Int)
    fun updatePickedPoint(point: PickedMapPoint?)
    fun setNavigationActive(active: Boolean)
    fun fitRoutesOverview(routes: List<NavigationRoute>, carLocation: CarLocation?, isPreview: Boolean = false)
    fun enterNavigationCamera()
    fun recenter()
    fun toggleFollowMode(): CameraFollowMode
    fun zoomIn()
    fun zoomOut()
    fun setMapStyle(style: MapStylePref)
    fun setTrafficOverlay(apiKey: String, enabled: Boolean, incidentsEnabled: Boolean = true)
}
