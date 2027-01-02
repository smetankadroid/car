package com.rk3326.carlauncher.core.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache
import com.rk3326.carlauncher.core.navigation.NavigationRoute
import com.rk3326.carlauncher.core.navigation.PickedMapPoint
import com.rk3326.carlauncher.core.navigation.RoutePoint
import com.rk3326.carlauncher.core.speedcam.GeoMath
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.system.MapStylePref
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Low-overhead 2D MapLibre Native implementation optimized for RK3326 / Mali-G31:
 * - Strictly `SurfaceView` (`textureMode(false)`).
 * - Strictly 2D (`tilt = 0`, tilt gestures disabled, pitch clamped to `0.0`).
 * - Supports OpenFreeMap Dark/Bright vector styles, TomTom Night/Day raster tiles (with key),
 *   ArcGIS Dark Gray raster, and OSM Day raster.
 * - Live traffic overlay: reprojected Yandex flow+events inside Russia/CIS (no key required),
 *   TomTom Flow+Incidents outside Russia/CIS when a TomTom key is set.
 * - Multi-route rendering with on-map ETA/delta badges, tap-to-select alternative routes,
 *   lower-third navigator camera padding, speed-adaptive zoom, stationary jitter guard,
 *   overview fitting, destination pin, and tap picking.
 */
class MapLibreMapController(
    private val context: Context,
    initialStyle: MapStylePref = MapStylePref.DARK_AUTO,
    private val onFollowStateChanged: (CameraFollowMode, Boolean) -> Unit = { _, _ -> },
    private val onMapTap: (Double, Double) -> Unit = { _, _ -> },
    private val onMapLongPress: (Double, Double) -> Unit = { _, _ -> },
    private val onPreviewRouteTapped: (Int) -> Unit = {},
    private val onViewportChanged: (MapViewportBounds) -> Unit = {},
) : MapController {

    private var map: MapLibreMap? = null
    private var currentStylePref: MapStylePref = initialStyle
    private var styleLoaded: Boolean = false
    private var didFallbackToRaster: Boolean = false

    private var trafficApiKey: String = ""
    private var trafficEnabled: Boolean = false
    private var incidentsEnabled: Boolean = true
    private var appliedTrafficSignature: String = ""
    private var lastUseYandexTraffic: Boolean = true

    private var lastCarLocation: CarLocation? = null
    private var lastSpeedcams: List<Speedcam> = emptyList()
    private var lastRenderedSpeedcamIds: List<Long> = emptyList()
    private var lastPrimaryRoute: List<RoutePoint>? = null
    private var lastAltRoutes: List<List<RoutePoint>> = emptyList()
    private var lastRouteDestination: RoutePoint? = null
    private var lastRouteWaypoints: List<RoutePoint> = emptyList()
    private var lastPickedPoint: PickedMapPoint? = null
    private var lastPreviewRoutes: List<NavigationRoute> = emptyList()
    private var lastPreviewSelectedIndex: Int = 0
    private var lastBadgePlacements: List<RouteBadgePlacement> = emptyList()

    private var isNavigationActive: Boolean = false
    private var lastManualZoomOrPanMs: Long = 0L

    private var lastCameraLat: Double = Double.NaN
    private var lastCameraLon: Double = Double.NaN
    private var lastCameraBearing: Double = Double.NaN
    private var lastCameraZoom: Double = Double.NaN
    private var lastCameraTopPad: Double = Double.NaN

    private val speedSignCache = LruCache<Int, Bitmap>(16)

    override var followMode: CameraFollowMode = CameraFollowMode.COURSE_UP
        private set

    override var isCenteredOnCar: Boolean = true
        private set

    val mapView: MapView = run {
        MapLibre.getInstance(context.applicationContext)
        ensureHttpClientConfigured()
        ensureOfflineCacheConfigured(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(false) // CRITICAL: SurfaceView, NOT TextureView
            .compassEnabled(false)
            .logoEnabled(false)
            .attributionEnabled(false)
            .tiltGesturesEnabled(false)
            .camera(
                CameraPosition.Builder()
                    .target(LatLng(55.7558, 37.6173))
                    .zoom(DEFAULT_ZOOM)
                    .tilt(0.0)
                    .bearing(0.0)
                    .build(),
            )
        MapView(context, options).apply {
            onCreate(null)
        }
    }

    init {
        mapView.addOnDidFailLoadingMapListener {
            if (!styleLoaded && !didFallbackToRaster) {
                didFallbackToRaster = true
                val fallback = when (currentStylePref) {
                    MapStylePref.DARK_AUTO -> MapStylePref.DARK_RASTER
                    MapStylePref.DAY_VECTOR -> MapStylePref.DAY_OSM
                    MapStylePref.TOMTOM_DARK -> MapStylePref.DARK_RASTER
                    MapStylePref.TOMTOM_DAY -> MapStylePref.DAY_OSM
                    else -> return@addOnDidFailLoadingMapListener
                }
                applyStyle(fallback)
            }
        }

        mapView.getMapAsync { libreMap ->
            map = libreMap
            libreMap.setMinPitchPreference(0.0)
            libreMap.setMaxPitchPreference(0.0)
            libreMap.setMinZoomPreference(4.0)
            libreMap.setMaxZoomPreference(18.5)
            libreMap.uiSettings.apply {
                isTiltGesturesEnabled = false
                isRotateGesturesEnabled = true
                isCompassEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
            }

            libreMap.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    lastManualZoomOrPanMs = System.currentTimeMillis()
                    resetCameraCache()
                    if (isCenteredOnCar) {
                        isCenteredOnCar = false
                        onFollowStateChanged(followMode, false)
                    }
                }
            }

            libreMap.addOnMapClickListener { latLng ->
                if (handlePreviewRouteTap(libreMap, latLng)) {
                    return@addOnMapClickListener true
                }
                onMapTap(latLng.latitude, latLng.longitude)
                true
            }

            libreMap.addOnMapLongClickListener { latLng ->
                onMapLongPress(latLng.latitude, latLng.longitude)
                true
            }

            libreMap.addOnCameraIdleListener {
                emitCurrentViewport()
            }

            applyStyle(currentStylePref)
        }
    }

    private fun emitCurrentViewport() {
        val libreMap = map ?: return
        runCatching {
            val bounds = libreMap.projection.visibleRegion.latLngBounds
            val center = libreMap.cameraPosition.target ?: bounds.center
            onViewportChanged(
                MapViewportBounds(
                    southLat = bounds.latitudeSouth,
                    westLon = bounds.longitudeWest,
                    northLat = bounds.latitudeNorth,
                    eastLon = bounds.longitudeEast,
                    centerLat = center.latitude,
                    centerLon = center.longitude,
                    zoom = libreMap.cameraPosition.zoom,
                ),
            )
        }
    }

    override fun updateCarLocation(location: CarLocation, animate: Boolean) {
        lastCarLocation = location
        if (!styleLoaded) return
        val libreMap = map ?: return

        val style = libreMap.style ?: return
        val useYandex = YandexTrafficTileMath.isYandexTrafficRegion(location.latitude, location.longitude)
        if (useYandex != lastUseYandexTraffic) {
            lastUseYandexTraffic = useYandex
            syncTrafficLayer(style)
        }

        val carSource = style.getSourceAs<GeoJsonSource>(CAR_SOURCE_ID)
        if (carSource != null) {
            val feature = Feature.fromGeometry(Point.fromLngLat(location.longitude, location.latitude))
            feature.addNumberProperty("bearing", location.bearingDeg)
            carSource.setGeoJson(feature)
        }

        if (isCenteredOnCar) {
            val bearing = if (followMode == CameraFollowMode.COURSE_UP) {
                location.bearingDeg.toDouble()
            } else {
                0.0
            }
            val now = System.currentTimeMillis()
            val allowAutoZoom = isNavigationActive && (now - lastManualZoomOrPanMs > MANUAL_ZOOM_HOLD_MS)
            val targetZoom = if (allowAutoZoom) {
                adaptiveZoomForSpeed(location.speedKmh)
            } else {
                libreMap.cameraPosition.zoom.coerceIn(11.0, 17.5)
            }
            val topPadding = navigatorTopPaddingPx()

            // Skip redundant stationary camera animations to save Mali-G31 GPU cycles
            if (animate && !lastCameraLat.isNaN()) {
                val movedMeters = GeoMath.distanceMeters(
                    lastCameraLat,
                    lastCameraLon,
                    location.latitude,
                    location.longitude,
                )
                if (
                    movedMeters < 0.5 &&
                    bearingDiff(bearing, lastCameraBearing) < 1.5 &&
                    abs(targetZoom - lastCameraZoom) < 0.05 &&
                    abs(topPadding - lastCameraTopPad) < 2.0
                ) {
                    return
                }
            }

            lastCameraLat = location.latitude
            lastCameraLon = location.longitude
            lastCameraBearing = bearing
            lastCameraZoom = targetZoom
            lastCameraTopPad = topPadding

            val position = CameraPosition.Builder()
                .target(LatLng(location.latitude, location.longitude))
                .zoom(targetZoom)
                .bearing(bearing)
                .tilt(0.0)
                .padding(0.0, topPadding, 0.0, 0.0)
                .build()
            val update = CameraUpdateFactory.newCameraPosition(position)
            if (animate) {
                libreMap.animateCamera(update, 450)
            } else {
                libreMap.moveCamera(update)
            }
        }
    }

    override fun updateVisibleSpeedcams(cameras: List<Speedcam>) {
        val capped = cameras.take(MAX_RENDERED_CAMERAS)
        lastSpeedcams = capped
        if (!styleLoaded) return
        val ids = capped.map { it.id }
        if (ids == lastRenderedSpeedcamIds) return
        val libreMap = map ?: return
        val style = libreMap.style ?: return
        val source = style.getSourceAs<GeoJsonSource>(SPEEDCAM_SOURCE_ID) ?: return

        val features = ArrayList<Feature>(capped.size)
        for (cam in capped) {
            val iconId = ensureSpeedSignImage(style, cam.speedLimitKmh)
            val feature = Feature.fromGeometry(Point.fromLngLat(cam.longitude, cam.latitude))
            feature.addStringProperty("icon", iconId)
            features.add(feature)
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
        lastRenderedSpeedcamIds = ids
    }

    override fun updateRoutes(
        primaryRoute: List<RoutePoint>?,
        alternativeRoutes: List<List<RoutePoint>>,
        destination: RoutePoint?,
        waypoints: List<RoutePoint>,
    ) {
        lastPrimaryRoute = primaryRoute
        lastAltRoutes = alternativeRoutes
        lastRouteDestination = destination
        lastRouteWaypoints = waypoints
        if (!styleLoaded) return
        val style = map?.style ?: return

        val altSource = style.getSourceAs<GeoJsonSource>(ALT_ROUTE_SOURCE_ID)
        if (altSource != null) {
            val altFeatures = alternativeRoutes
                .filter { it.size >= 2 }
                .map { pts ->
                    Feature.fromGeometry(LineString.fromLngLats(pts.map { Point.fromLngLat(it.lon, it.lat) }))
                }
            altSource.setGeoJson(FeatureCollection.fromFeatures(altFeatures))
        }

        val routeSource = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)
        if (routeSource != null) {
            if (primaryRoute != null && primaryRoute.size >= 2) {
                val points = primaryRoute.map { Point.fromLngLat(it.lon, it.lat) }
                routeSource.setGeoJson(LineString.fromLngLats(points))
            } else {
                routeSource.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            }
        }
        renderWaypoints(style)
        renderDestinationPin(style)
    }

    private fun renderWaypoints(style: Style) {
        val source = style.getSourceAs<GeoJsonSource>(WAYPOINTS_SOURCE_ID) ?: return
        val wps = lastRouteWaypoints
        if (wps.isEmpty()) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            return
        }
        val features = ArrayList<Feature>(wps.size)
        wps.forEachIndexed { idx, wp ->
            val iconId = "wp_pin_${idx + 1}"
            if (style.getImage(iconId) == null) {
                style.addImage(iconId, createWaypointPinBitmap(idx + 1))
            }
            val feature = Feature.fromGeometry(Point.fromLngLat(wp.lon, wp.lat))
            feature.addStringProperty("icon", iconId)
            features.add(feature)
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    override fun updatePreviewRouteBadges(routes: List<NavigationRoute>, selectedIndex: Int) {
        lastPreviewRoutes = routes
        lastPreviewSelectedIndex = selectedIndex
        lastBadgePlacements = RouteLabelPlacer.computePlacements(routes, selectedIndex)
        if (!styleLoaded) return
        val style = map?.style ?: return
        renderRouteBadges(style)
    }

    private fun renderRouteBadges(style: Style) {
        val source = style.getSourceAs<GeoJsonSource>(ROUTE_LABELS_SOURCE_ID) ?: return
        val placements = lastBadgePlacements
        if (placements.isEmpty()) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            return
        }
        val features = ArrayList<Feature>(placements.size)
        for (p in placements) {
            val badgeId = "route_badge_${p.routeIndex}_${if (p.isSelected) 1 else 0}"
            style.addImage(badgeId, createRouteBadgeBitmap(p.text, p.isSelected))
            val feature = Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat))
            feature.addStringProperty("badge", badgeId)
            features.add(feature)
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    private fun handlePreviewRouteTap(libreMap: MapLibreMap, latLng: LatLng): Boolean {
        if (isNavigationActive || lastPreviewRoutes.size <= 1) return false
        val d = context.resources.displayMetrics.density
        val tapPx = libreMap.projection.toScreenLocation(latLng)

        // 1. Check badge pills first (generous 36dp tap target)
        val badgeThreshold = 36f * d
        var bestBadgeIdx = -1
        var bestBadgeDist = badgeThreshold
        for (p in lastBadgePlacements) {
            val pPx = libreMap.projection.toScreenLocation(LatLng(p.lat, p.lon))
            val dx = tapPx.x - pPx.x
            val dy = tapPx.y - pPx.y
            val dist = kotlin.math.sqrt(dx * dx + dy * dy)
            if (dist <= bestBadgeDist) {
                bestBadgeDist = dist
                bestBadgeIdx = p.routeIndex
            }
        }
        if (bestBadgeIdx >= 0 && bestBadgeIdx != lastPreviewSelectedIndex) {
            onPreviewRouteTapped(bestBadgeIdx)
            return true
        }

        // 2. Check sampled polyline vertices of alternative routes (26dp threshold)
        val lineThreshold = 26f * d
        var bestAltIdx = -1
        var bestAltDist = lineThreshold
        var bestSelectedDist = Float.MAX_VALUE

        for (idx in lastPreviewRoutes.indices) {
            val geom = lastPreviewRoutes[idx].geometry
            if (geom.isEmpty()) continue
            val step = (geom.size / 40).coerceAtLeast(1)
            var minDist = Float.MAX_VALUE
            var i = 0
            while (i < geom.size) {
                val pt = geom[i]
                val pPx = libreMap.projection.toScreenLocation(LatLng(pt.lat, pt.lon))
                val dx = tapPx.x - pPx.x
                val dy = tapPx.y - pPx.y
                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                if (dist < minDist) minDist = dist
                i += step
            }
            if (idx == lastPreviewSelectedIndex) {
                bestSelectedDist = minDist
            } else if (minDist <= bestAltDist) {
                bestAltDist = minDist
                bestAltIdx = idx
            }
        }

        if (bestAltIdx >= 0 && bestAltDist <= bestSelectedDist + 6f * d) {
            onPreviewRouteTapped(bestAltIdx)
            return true
        }
        return false
    }

    override fun updatePickedPoint(point: PickedMapPoint?) {
        lastPickedPoint = point
        if (!styleLoaded) return
        val style = map?.style ?: return
        renderDestinationPin(style)
    }

    override fun setNavigationActive(active: Boolean) {
        if (isNavigationActive == active) return
        isNavigationActive = active
        resetCameraCache()
        if (isCenteredOnCar) {
            lastCarLocation?.let { updateCarLocation(it, animate = true) }
        }
    }

    override fun fitRoutesOverview(
        routes: List<NavigationRoute>,
        carLocation: CarLocation?,
        isPreview: Boolean,
    ) {
        val libreMap = map ?: return
        val builder = LatLngBounds.Builder()
        var count = 0
        var firstLat: Double? = null
        var firstLon: Double? = null
        var hasSpread = false

        fun addPoint(lat: Double, lon: Double) {
            builder.include(LatLng(lat, lon))
            if (firstLat == null || firstLon == null) {
                firstLat = lat
                firstLon = lon
            } else if (abs(lat - firstLat!!) > 1e-5 || abs(lon - firstLon!!) > 1e-5) {
                hasSpread = true
            }
            count++
        }

        for (route in routes) {
            for (pt in route.geometry) {
                addPoint(pt.lat, pt.lon)
            }
            for (wp in route.waypoints) {
                addPoint(wp.lat, wp.lon)
            }
            addPoint(route.destLat, route.destLon)
        }
        if (carLocation != null) {
            addPoint(carLocation.latitude, carLocation.longitude)
        }

        if (count < 2 || !hasSpread) return

        isCenteredOnCar = false
        resetCameraCache()
        onFollowStateChanged(followMode, false)
        runCatching {
            val bounds = builder.build()
            val d = context.resources.displayMetrics.density
            val vw = mapView.width
            val vh = mapView.height
            var left: Int
            var top: Int
            var right: Int
            var bottom: Int
            if (isPreview) {
                left = (30f * d).toInt()
                right = (30f * d).toInt()
                top = (58f * d).toInt()
                bottom = maxOf((116f * d).toInt(), (vh * 0.30f).toInt())
            } else {
                left = (36f * d).toInt()
                right = (56f * d).toInt()
                top = (76f * d).toInt()
                bottom = (86f * d).toInt()
            }
            if (vw > 0 && vh > 0) {
                left = left.coerceAtMost(vw / 4)
                right = right.coerceAtMost(vw / 4)
                top = top.coerceAtMost(vh / 3)
                bottom = bottom.coerceAtMost((vh * 0.45f).toInt())
            }
            libreMap.animateCamera(
                CameraUpdateFactory.newLatLngBounds(bounds, left, top, right, bottom),
                500,
            )
        }
    }

    private fun renderDestinationPin(style: Style) {
        val destSource = style.getSourceAs<GeoJsonSource>(DEST_SOURCE_ID) ?: return
        val routeDest = lastRouteDestination
        val picked = lastPickedPoint
        when {
            routeDest != null -> {
                destSource.setGeoJson(Point.fromLngLat(routeDest.lon, routeDest.lat))
            }
            picked != null -> {
                destSource.setGeoJson(Point.fromLngLat(picked.lon, picked.lat))
            }
            else -> {
                destSource.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            }
        }
    }

    override fun enterNavigationCamera() {
        isNavigationActive = true
        followMode = CameraFollowMode.COURSE_UP
        isCenteredOnCar = true
        lastManualZoomOrPanMs = 0L
        resetCameraCache()
        onFollowStateChanged(followMode, true)
        lastCarLocation?.let { loc ->
            val libreMap = map ?: return
            val topPad = navigatorTopPaddingPx()
            val position = CameraPosition.Builder()
                .target(LatLng(loc.latitude, loc.longitude))
                .zoom(NAV_ZOOM)
                .bearing(loc.bearingDeg.toDouble())
                .tilt(0.0)
                .padding(0.0, topPad, 0.0, 0.0)
                .build()
            lastCameraLat = loc.latitude
            lastCameraLon = loc.longitude
            lastCameraBearing = loc.bearingDeg.toDouble()
            lastCameraZoom = NAV_ZOOM
            lastCameraTopPad = topPad
            libreMap.animateCamera(CameraUpdateFactory.newCameraPosition(position), 500)
        }
    }

    override fun recenter() {
        isCenteredOnCar = true
        lastManualZoomOrPanMs = 0L
        resetCameraCache()
        onFollowStateChanged(followMode, true)
        lastCarLocation?.let { loc ->
            val libreMap = map ?: return
            val bearing = if (followMode == CameraFollowMode.COURSE_UP) loc.bearingDeg.toDouble() else 0.0
            val zoom = if (isNavigationActive) adaptiveZoomForSpeed(loc.speedKmh) else DEFAULT_ZOOM
            val topPad = navigatorTopPaddingPx()
            val position = CameraPosition.Builder()
                .target(LatLng(loc.latitude, loc.longitude))
                .zoom(zoom)
                .bearing(bearing)
                .tilt(0.0)
                .padding(0.0, topPad, 0.0, 0.0)
                .build()
            lastCameraLat = loc.latitude
            lastCameraLon = loc.longitude
            lastCameraBearing = bearing
            lastCameraZoom = zoom
            lastCameraTopPad = topPad
            libreMap.animateCamera(CameraUpdateFactory.newCameraPosition(position), 400)
        }
    }

    override fun toggleFollowMode(): CameraFollowMode {
        followMode = if (followMode == CameraFollowMode.COURSE_UP) {
            CameraFollowMode.NORTH_UP
        } else {
            CameraFollowMode.COURSE_UP
        }
        isCenteredOnCar = true
        resetCameraCache()
        onFollowStateChanged(followMode, true)
        lastCarLocation?.let { updateCarLocation(it, animate = true) }
        return followMode
    }

    override fun zoomIn() {
        lastManualZoomOrPanMs = System.currentTimeMillis()
        resetCameraCache()
        map?.animateCamera(CameraUpdateFactory.zoomIn(), 250)
    }

    override fun zoomOut() {
        lastManualZoomOrPanMs = System.currentTimeMillis()
        resetCameraCache()
        map?.animateCamera(CameraUpdateFactory.zoomOut(), 250)
    }

    override fun setMapStyle(style: MapStylePref) {
        if (currentStylePref == style && styleLoaded) return
        currentStylePref = style
        didFallbackToRaster = false
        appliedTrafficSignature = ""
        applyStyle(style)
    }

    override fun setTrafficOverlay(apiKey: String, enabled: Boolean, incidentsEnabled: Boolean) {
        val newKey = apiKey.trim()
        val keyChanged = newKey != trafficApiKey
        trafficApiKey = newKey
        trafficEnabled = enabled
        this.incidentsEnabled = incidentsEnabled
        if (keyChanged && (currentStylePref == MapStylePref.TOMTOM_DARK || currentStylePref == MapStylePref.TOMTOM_DAY)) {
            appliedTrafficSignature = ""
            applyStyle(currentStylePref)
            return
        }
        if (!styleLoaded) return
        val style = map?.style ?: return
        syncTrafficLayer(style)
    }

    private fun syncTrafficLayer(style: Style) {
        val isDay = currentStylePref.isDay
        val useYandex = lastCarLocation?.let {
            YandexTrafficTileMath.isYandexTrafficRegion(it.latitude, it.longitude)
        } ?: true
        lastUseYandexTraffic = useYandex

        if (useYandex) {
            val showAny = trafficEnabled || incidentsEnabled
            val layers = when {
                trafficEnabled && incidentsEnabled -> "trf,trfe"
                trafficEnabled -> "trf"
                incidentsEnabled -> "trfe"
                else -> ""
            }
            val theme = if (isDay) "light" else "dark"
            val signature = if (showAny) "yandex|$theme|$layers" else ""
            val layerPresent = !showAny || style.getLayer(TRAFFIC_LAYER_ID) != null
            if (signature == appliedTrafficSignature && layerPresent) {
                return
            }
            appliedTrafficSignature = signature

            runCatching { style.removeLayer(INCIDENTS_LAYER_ID) }
            runCatching { style.removeSource(INCIDENTS_SOURCE_ID) }
            runCatching { style.removeLayer(TRAFFIC_LAYER_ID) }
            runCatching { style.removeSource(TRAFFIC_SOURCE_ID) }

            if (showAny) {
                runCatching {
                    val proxyUrl = "https://${YandexTrafficTileInterceptor.PROXY_HOST}/yandex/$theme/$layers/{z}/{x}/{y}.png"
                    val tileSet = TileSet("2.1.0", proxyUrl).apply {
                        minZoom = 6f
                        maxZoom = 17f
                    }
                    style.addSource(RasterSource(TRAFFIC_SOURCE_ID, tileSet, 256))
                    val trafficLayer = RasterLayer(TRAFFIC_LAYER_ID, TRAFFIC_SOURCE_ID).withProperties(
                        PropertyFactory.rasterOpacity(0.92f),
                        PropertyFactory.rasterFadeDuration(120f),
                    )
                    if (style.getLayer(ALT_ROUTE_CASING_LAYER_ID) != null) {
                        style.addLayerBelow(trafficLayer, ALT_ROUTE_CASING_LAYER_ID)
                    } else {
                        style.addLayer(trafficLayer)
                    }
                }
            }
            return
        }

        val flowStyle = if (isDay) "relative0" else "relative0-dark"
        val incidentStyle = if (isDay) "s0" else "s0-dark"
        val showFlow = trafficEnabled && trafficApiKey.isNotBlank()
        val showIncidents = incidentsEnabled && trafficApiKey.isNotBlank()
        val signature = if (showFlow || showIncidents) {
            "tomtom|$flowStyle|$showFlow|$incidentStyle|$showIncidents|$trafficApiKey"
        } else {
            ""
        }
        val flowPresent = !showFlow || style.getLayer(TRAFFIC_LAYER_ID) != null
        val incidentsPresent = !showIncidents || style.getLayer(INCIDENTS_LAYER_ID) != null
        if (signature == appliedTrafficSignature && flowPresent && incidentsPresent) {
            return
        }
        appliedTrafficSignature = signature

        runCatching { style.removeLayer(INCIDENTS_LAYER_ID) }
        runCatching { style.removeSource(INCIDENTS_SOURCE_ID) }
        runCatching { style.removeLayer(TRAFFIC_LAYER_ID) }
        runCatching { style.removeSource(TRAFFIC_SOURCE_ID) }

        if (showFlow) {
            runCatching {
                val flowUrl =
                    "https://api.tomtom.com/traffic/map/4/tile/flow/$flowStyle/{z}/{x}/{y}.png?key=$trafficApiKey&tileSize=512"
                val tileSet = TileSet("2.1.0", flowUrl).apply {
                    minZoom = 6f
                    maxZoom = 20f
                }
                style.addSource(RasterSource(TRAFFIC_SOURCE_ID, tileSet, 256))
                val trafficLayer = RasterLayer(TRAFFIC_LAYER_ID, TRAFFIC_SOURCE_ID).withProperties(
                    PropertyFactory.rasterOpacity(0.88f),
                    PropertyFactory.rasterFadeDuration(150f),
                )
                if (style.getLayer(ALT_ROUTE_CASING_LAYER_ID) != null) {
                    style.addLayerBelow(trafficLayer, ALT_ROUTE_CASING_LAYER_ID)
                } else {
                    style.addLayer(trafficLayer)
                }
            }
        }

        if (showIncidents) {
            runCatching {
                val incidentsUrl =
                    "https://api.tomtom.com/traffic/map/4/tile/incidents/$incidentStyle/{z}/{x}/{y}.png?key=$trafficApiKey&t=-1&tileSize=512"
                val tileSet = TileSet("2.1.0", incidentsUrl).apply {
                    minZoom = 6f
                    maxZoom = 20f
                }
                style.addSource(RasterSource(INCIDENTS_SOURCE_ID, tileSet, 256))
                val incidentsLayer = RasterLayer(INCIDENTS_LAYER_ID, INCIDENTS_SOURCE_ID).withProperties(
                    PropertyFactory.rasterOpacity(0.95f),
                    PropertyFactory.rasterFadeDuration(150f),
                )
                if (style.getLayer(ALT_ROUTE_CASING_LAYER_ID) != null) {
                    style.addLayerBelow(incidentsLayer, ALT_ROUTE_CASING_LAYER_ID)
                } else {
                    style.addLayer(incidentsLayer)
                }
            }
        }
    }

    private fun resetCameraCache() {
        lastCameraLat = Double.NaN
        lastCameraLon = Double.NaN
        lastCameraBearing = Double.NaN
        lastCameraZoom = Double.NaN
        lastCameraTopPad = Double.NaN
    }

    private fun bearingDiff(a: Double, b: Double): Double {
        val d = abs(a - b) % 360.0
        return if (d > 180.0) 360.0 - d else d
    }

    private fun navigatorTopPaddingPx(): Double {
        return if (isNavigationActive && followMode == CameraFollowMode.COURSE_UP) {
            (mapView.height * 0.40).coerceIn(0.0, 320.0)
        } else {
            0.0
        }
    }

    private fun adaptiveZoomForSpeed(speedKmh: Int): Double = when {
        speedKmh < 35 -> 17.0
        speedKmh < 65 -> 16.3
        speedKmh < 95 -> 15.5
        else -> 14.7
    }

    private fun applyStyle(stylePref: MapStylePref) {
        val libreMap = map ?: return
        styleLoaded = false
        appliedTrafficSignature = ""
        val styleBuilder = when (stylePref) {
            MapStylePref.DARK_AUTO -> Style.Builder().fromUri(OPENFREEMAP_DARK_STYLE_URL)
            MapStylePref.DAY_VECTOR -> Style.Builder().fromUri(OPENFREEMAP_DAY_STYLE_URL)
            MapStylePref.TOMTOM_DARK -> if (trafficApiKey.isNotBlank()) {
                Style.Builder().fromJson(tomTomRasterStyleJson(night = true, apiKey = trafficApiKey))
            } else {
                Style.Builder().fromUri(OPENFREEMAP_DARK_STYLE_URL)
            }
            MapStylePref.TOMTOM_DAY -> if (trafficApiKey.isNotBlank()) {
                Style.Builder().fromJson(tomTomRasterStyleJson(night = false, apiKey = trafficApiKey))
            } else {
                Style.Builder().fromUri(OPENFREEMAP_DAY_STYLE_URL)
            }
            MapStylePref.DARK_RASTER -> Style.Builder().fromJson(DARK_RASTER_STYLE_JSON)
            MapStylePref.DAY_OSM -> Style.Builder().fromJson(DAY_OSM_STYLE_JSON)
        }
        libreMap.setStyle(styleBuilder) { style ->
            style.addImage(CAR_ICON_ID, createCarPuckBitmap())
            style.addImage(DEST_PIN_ICON_ID, createDestinationPinBitmap())
            ensureSpeedSignImage(style, 0)
            ensureSpeedSignImage(style, 40)
            ensureSpeedSignImage(style, 60)
            ensureSpeedSignImage(style, 80)

            // Alternative routes beneath active route (high-contrast silver-blue)
            style.addSource(GeoJsonSource(ALT_ROUTE_SOURCE_ID))
            style.addLayer(
                LineLayer(ALT_ROUTE_CASING_LAYER_ID, ALT_ROUTE_SOURCE_ID).withProperties(
                    PropertyFactory.lineColor("#0C1524"),
                    PropertyFactory.lineWidth(9.5f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    PropertyFactory.lineOpacity(0.85f),
                ),
            )
            style.addLayer(
                LineLayer(ALT_ROUTE_LINE_LAYER_ID, ALT_ROUTE_SOURCE_ID).withProperties(
                    PropertyFactory.lineColor("#9DB2CE"),
                    PropertyFactory.lineWidth(6.0f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    PropertyFactory.lineOpacity(0.92f),
                ),
            )

            // Active route line below badges, destination pin, speedcams & car puck
            style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
            style.addLayer(
                LineLayer(ROUTE_CASING_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                    PropertyFactory.lineColor("#082442"),
                    PropertyFactory.lineWidth(11.5f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    PropertyFactory.lineOpacity(0.92f),
                ),
            )
            style.addLayer(
                LineLayer(ROUTE_LINE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                    PropertyFactory.lineColor("#2EB8FF"),
                    PropertyFactory.lineWidth(7.5f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    PropertyFactory.lineOpacity(0.98f),
                ),
            )

            // On-map route ETA / delta badges during multi-route preview
            style.addSource(GeoJsonSource(ROUTE_LABELS_SOURCE_ID))
            style.addLayer(
                SymbolLayer(ROUTE_LABELS_LAYER_ID, ROUTE_LABELS_SOURCE_ID).withProperties(
                    PropertyFactory.iconImage(Expression.get("badge")),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(1.0f),
                ),
            )

            // Numbered intermediate waypoint pins beneath destination pin
            style.addSource(GeoJsonSource(WAYPOINTS_SOURCE_ID))
            style.addLayer(
                SymbolLayer(WAYPOINTS_LAYER_ID, WAYPOINTS_SOURCE_ID).withProperties(
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(1.0f),
                ),
            )

            // Destination / picked pin
            style.addSource(GeoJsonSource(DEST_SOURCE_ID))
            style.addLayer(
                SymbolLayer(DEST_LAYER_ID, DEST_SOURCE_ID).withProperties(
                    PropertyFactory.iconImage(DEST_PIN_ICON_ID),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    PropertyFactory.iconSize(1.0f),
                ),
            )

            style.addSource(GeoJsonSource(SPEEDCAM_SOURCE_ID))
            style.addLayer(
                SymbolLayer(SPEEDCAM_LAYER_ID, SPEEDCAM_SOURCE_ID).withProperties(
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconAllowOverlap(false),
                    PropertyFactory.iconIgnorePlacement(false),
                    PropertyFactory.iconSize(1.0f),
                ),
            )

            style.addSource(GeoJsonSource(CAR_SOURCE_ID))
            style.addLayer(
                SymbolLayer(CAR_LAYER_ID, CAR_SOURCE_ID).withProperties(
                    PropertyFactory.iconImage(CAR_ICON_ID),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconRotate(Expression.toNumber(Expression.get("bearing"))),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                    PropertyFactory.iconSize(1.0f),
                ),
            )

            // Strip English/Latin duplicate labels on OpenFreeMap vector styles (show Russian only)
            if (stylePref == MapStylePref.DARK_AUTO || stylePref == MapStylePref.DAY_VECTOR) {
                localizeVectorLabelsToRussian(style)
            }

            // Live traffic overlay right below alt route casing
            syncTrafficLayer(style)

            styleLoaded = true
            lastRenderedSpeedcamIds = emptyList()
            resetCameraCache()
            lastCarLocation?.let { updateCarLocation(it, animate = false) }
            updateVisibleSpeedcams(lastSpeedcams)
            updateRoutes(lastPrimaryRoute, lastAltRoutes, lastRouteDestination, lastRouteWaypoints)
            updatePreviewRouteBadges(lastPreviewRoutes, lastPreviewSelectedIndex)
            updatePickedPoint(lastPickedPoint)
            emitCurrentViewport()
        }
    }

    private fun localizeVectorLabelsToRussian(style: Style) {
        val ruExpr = Expression.coalesce(
            Expression.get("name:ru"),
            Expression.get("name_ru"),
            Expression.get("name:nonlatin"),
            Expression.get("name"),
        )
        runCatching {
            for (layer in style.layers) {
                if (layer !is SymbolLayer) continue
                val id = layer.id
                if (id == ROUTE_LABELS_LAYER_ID ||
                    id == WAYPOINTS_LAYER_ID ||
                    id == DEST_LAYER_ID ||
                    id == SPEEDCAM_LAYER_ID ||
                    id == CAR_LAYER_ID ||
                    id == "highway_name_motorway"
                ) {
                    continue
                }
                val isLabelLayer = id.startsWith("place_") ||
                    id.startsWith("water_name") ||
                    id.startsWith("highway_name") ||
                    layer.textField.expression?.toString()?.contains("name", ignoreCase = true) == true
                if (isLabelLayer) {
                    layer.setProperties(PropertyFactory.textField(ruExpr))
                }
            }
        }
    }

    private fun ensureSpeedSignImage(style: Style, speedLimit: Int): String {
        val bucket = speedLimit.coerceIn(0, 200)
        val id = "cam_sign_$bucket"
        if (style.getImage(id) == null) {
            val bmp = speedSignCache.get(bucket) ?: createSpeedSignBitmap(bucket).also {
                speedSignCache.put(bucket, it)
            }
            style.addImage(id, bmp)
        }
        return id
    }

    private fun createCarPuckBitmap(): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 86, 204, 242)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(32f, 32f, 28f, haloPaint)

        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(32f, 32f, 18f, rimPaint)

        val arrowPath = Path().apply {
            moveTo(32f, 17f)
            lineTo(43f, 41f)
            lineTo(32f, 35f)
            lineTo(21f, 41f)
            close()
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 128, 255)
            style = Paint.Style.FILL
        }
        canvas.drawPath(arrowPath, arrowPaint)
        return bmp
    }

    private fun createDestinationPinBitmap(): Bitmap {
        val w = 52
        val h = 64
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val pinPath = Path().apply {
            moveTo(26f, 60f)
            cubicTo(12f, 42f, 6f, 32f, 6f, 22f)
            cubicTo(6f, 10f, 15f, 2f, 26f, 2f)
            cubicTo(37f, 2f, 46f, 10f, 46f, 22f)
            cubicTo(46f, 32f, 40f, 42f, 26f, 60f)
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 77, 79)
            style = Paint.Style.FILL
        }
        canvas.drawPath(pinPath, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawPath(pinPath, borderPaint)

        val innerDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(26f, 22f, 8f, innerDot)
        return bmp
    }

    private fun createSpeedSignBitmap(speedLimit: Int): Bitmap {
        val d = context.resources.displayMetrics.density
        val size = (20f * d).toInt().coerceIn(28, 56)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val strokeW = size * 0.125f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, size * 0.44f, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 48, 48)
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        canvas.drawCircle(cx, cy, size * 0.44f - strokeW / 2f, borderPaint)

        val text = if (speedLimit > 0) speedLimit.toString() else "!"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 20, 24)
            textSize = if (text.length >= 3) size * 0.30f else size * 0.38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, cx, baseline, textPaint)
        return bmp
    }

    private fun createRouteBadgeBitmap(text: String, isSelected: Boolean): Bitmap {
        val d = context.resources.displayMetrics.density
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isSelected) Color.WHITE else Color.rgb(232, 240, 250)
            textSize = 12f * d
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val hPad = 10f * d
        val vPad = 6f * d
        val textW = textPaint.measureText(text)
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val strokeW = 1.6f * d
        val w = (textW + hPad * 2f + strokeW * 2f).toInt().coerceAtLeast(32)
        val h = (textH + vPad * 2f + strokeW * 2f).toInt().coerceAtLeast(24)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(strokeW, strokeW, w - strokeW, h - strokeW)
        val radius = h / 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isSelected) Color.rgb(25, 140, 255) else Color.argb(242, 22, 32, 48)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isSelected) Color.WHITE else Color.rgb(157, 178, 206)
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        val baseline = h / 2f - (fm.descent + fm.ascent) / 2f
        canvas.drawText(text, w / 2f, baseline, textPaint)
        return bmp
    }

    private fun createWaypointPinBitmap(number: Int): Bitmap {
        val d = context.resources.displayMetrics.density
        val size = (28f * d).toInt().coerceAtLeast(36)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val radius = size / 2f - 2f * d

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 166, 35)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * d
        }
        canvas.drawCircle(cx, cy, radius, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 20, 26)
            textSize = 13f * d
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(number.toString(), cx, baseline, textPaint)
        return bmp
    }

    companion object {
        private const val DEFAULT_ZOOM = 15.2
        private const val NAV_ZOOM = 16.8
        private const val MANUAL_ZOOM_HOLD_MS = 12_000L
        private const val MAX_RENDERED_CAMERAS = 45
        private const val TRAFFIC_SOURCE_ID = "tomtom-traffic-source"
        private const val TRAFFIC_LAYER_ID = "tomtom-traffic-layer"
        private const val INCIDENTS_SOURCE_ID = "tomtom-incidents-source"
        private const val INCIDENTS_LAYER_ID = "tomtom-incidents-layer"
        private const val ALT_ROUTE_SOURCE_ID = "alt-route-source"
        private const val ALT_ROUTE_CASING_LAYER_ID = "alt-route-casing-layer"
        private const val ALT_ROUTE_LINE_LAYER_ID = "alt-route-line-layer"
        private const val ROUTE_SOURCE_ID = "route-source"
        private const val ROUTE_CASING_LAYER_ID = "route-casing-layer"
        private const val ROUTE_LINE_LAYER_ID = "route-line-layer"
        private const val ROUTE_LABELS_SOURCE_ID = "route-labels-source"
        private const val ROUTE_LABELS_LAYER_ID = "route-labels-layer"
        private const val WAYPOINTS_SOURCE_ID = "waypoints-source"
        private const val WAYPOINTS_LAYER_ID = "waypoints-layer"
        private const val DEST_SOURCE_ID = "dest-source"
        private const val DEST_LAYER_ID = "dest-layer"
        private const val DEST_PIN_ICON_ID = "dest-pin-icon"
        private const val CAR_SOURCE_ID = "car-source"
        private const val CAR_LAYER_ID = "car-layer"
        private const val CAR_ICON_ID = "car-icon"
        private const val SPEEDCAM_SOURCE_ID = "speedcam-source"
        private const val SPEEDCAM_LAYER_ID = "speedcam-layer"
        private const val MAP_USER_AGENT = "CarLauncherRK3326/1.8.1 (Android; MapLibre)"
        const val OPENFREEMAP_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
        const val OPENFREEMAP_DAY_STYLE_URL = "https://tiles.openfreemap.org/styles/bright"

        @Volatile
        private var httpClientConfigured = false

        @Volatile
        private var offlineCacheConfigured = false

        private fun ensureHttpClientConfigured() {
            if (httpClientConfigured) return
            synchronized(this) {
                if (httpClientConfigured) return
                val client = OkHttpClient.Builder()
                    .connectTimeout(12, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .addInterceptor(YandexTrafficTileInterceptor())
                    .addInterceptor { chain ->
                        val req = chain.request().newBuilder()
                            .header("User-Agent", MAP_USER_AGENT)
                            .build()
                        chain.proceed(req)
                    }
                    .build()
                HttpRequestUtil.setOkHttpClient(client)
                httpClientConfigured = true
            }
        }

        private fun ensureOfflineCacheConfigured(appContext: Context) {
            if (offlineCacheConfigured) return
            synchronized(this) {
                if (offlineCacheConfigured) return
                runCatching {
                    OfflineManager.getInstance(appContext).apply {
                        setOfflineMapboxTileCountLimit(50_000L)
                        setMaximumAmbientCacheSize(256L * 1024L * 1024L, null)
                        runPackDatabaseAutomatically(true)
                    }
                }
                offlineCacheConfigured = true
            }
        }

        private fun tomTomRasterStyleJson(night: Boolean, apiKey: String): String {
            val styleName = if (night) "night" else "main"
            val bg = if (night) "#0C1018" else "#E6ECEF"
            return """
                {
                  "version": 8,
                  "name": "TomTom $styleName",
                  "sources": {
                    "tomtom-base": {
                      "type": "raster",
                      "tiles": [
                        "https://api.tomtom.com/map/1/tile/basic/$styleName/{z}/{x}/{y}.png?key=$apiKey&tileSize=512&language=ru-RU"
                      ],
                      "tileSize": 256,
                      "maxzoom": 20
                    }
                  },
                  "layers": [
                    {
                      "id": "bg",
                      "type": "background",
                      "paint": { "background-color": "$bg" }
                    },
                    {
                      "id": "tomtom-base-layer",
                      "type": "raster",
                      "source": "tomtom-base",
                      "paint": { "raster-fade-duration": 150 }
                    }
                  ]
                }
            """.trimIndent()
        }

        private const val DARK_RASTER_STYLE_JSON = """
            {
              "version": 8,
              "name": "Dark Gray Canvas Raster",
              "sources": {
                "arcgis-dark-base": {
                  "type": "raster",
                  "tiles": [
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}"
                  ],
                  "tileSize": 256,
                  "maxzoom": 16
                },
                "arcgis-dark-ref": {
                  "type": "raster",
                  "tiles": [
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/{z}/{y}/{x}"
                  ],
                  "tileSize": 256,
                  "maxzoom": 16
                }
              },
              "layers": [
                {
                  "id": "bg",
                  "type": "background",
                  "paint": { "background-color": "#0C1018" }
                },
                {
                  "id": "arcgis-dark-base-layer",
                  "type": "raster",
                  "source": "arcgis-dark-base",
                  "paint": { "raster-fade-duration": 150 }
                },
                {
                  "id": "arcgis-dark-ref-layer",
                  "type": "raster",
                  "source": "arcgis-dark-ref",
                  "paint": { "raster-fade-duration": 150 }
                }
              ]
            }
        """

        private const val DAY_OSM_STYLE_JSON = """
            {
              "version": 8,
              "name": "Day OSM Raster",
              "sources": {
                "osm-day": {
                  "type": "raster",
                  "tiles": [
                    "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
                  ],
                  "tileSize": 256,
                  "maxzoom": 19
                }
              },
              "layers": [
                {
                  "id": "bg",
                  "type": "background",
                  "paint": { "background-color": "#E6ECEF" }
                },
                {
                  "id": "osm-day-layer",
                  "type": "raster",
                  "source": "osm-day",
                  "paint": { "raster-fade-duration": 150 }
                }
              ]
            }
        """
    }
}
