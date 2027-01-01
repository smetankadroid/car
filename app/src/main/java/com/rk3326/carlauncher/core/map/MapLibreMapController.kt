package com.rk3326.carlauncher.core.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.LruCache
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.system.MapStylePref
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.util.concurrent.TimeUnit

/**
 * Low-overhead 2D MapLibre Native implementation optimized for RK3326 / Mali-G31:
 * - Strictly `SurfaceView` (`textureMode(false)`).
 * - Strictly 2D (`tilt = 0`, tilt gestures disabled, pitch clamped to `0.0`).
 * - Default: OpenFreeMap Dark 2D vector style (zero API key, zero 3D extrusions, upright Cyrillic labels).
 * - Automatic fallback to ArcGIS Dark Gray Canvas raster if the remote style fails to load.
 * - Optional OSM Day raster style.
 * - Pooled GeoJsonSource markers for the car puck and nearby speedcams (max 25 within 2 km).
 */
class MapLibreMapController(
    private val context: Context,
    initialStyle: MapStylePref = MapStylePref.DARK_AUTO,
    private val onFollowStateChanged: (CameraFollowMode, Boolean) -> Unit = { _, _ -> },
) : MapController {

    private var map: MapLibreMap? = null
    private var currentStylePref: MapStylePref = initialStyle
    private var styleLoaded: Boolean = false
    private var didFallbackToRaster: Boolean = false

    private var lastCarLocation: CarLocation? = null
    private var lastSpeedcams: List<Speedcam> = emptyList()

    private val speedSignCache = LruCache<Int, Bitmap>(16)

    override var followMode: CameraFollowMode = CameraFollowMode.COURSE_UP
        private set

    override var isCenteredOnCar: Boolean = true
        private set

    val mapView: MapView = run {
        MapLibre.getInstance(context.applicationContext)
        ensureHttpClientConfigured()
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
        MapView(context, options)
    }

    init {
        mapView.addOnDidFailLoadingMapListener {
            if (currentStylePref == MapStylePref.DARK_AUTO && !styleLoaded && !didFallbackToRaster) {
                didFallbackToRaster = true
                applyStyle(MapStylePref.DARK_RASTER)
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
                    if (isCenteredOnCar) {
                        isCenteredOnCar = false
                        onFollowStateChanged(followMode, false)
                    }
                }
            }

            applyStyle(currentStylePref)
        }
    }

    override fun updateCarLocation(location: CarLocation, animate: Boolean) {
        lastCarLocation = location
        if (!styleLoaded) return
        val libreMap = map ?: return

        val style = libreMap.style ?: return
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
            val currentZoom = libreMap.cameraPosition.zoom.coerceIn(11.0, 17.5)
            val position = CameraPosition.Builder()
                .target(LatLng(location.latitude, location.longitude))
                .zoom(currentZoom)
                .bearing(bearing)
                .tilt(0.0)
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
    }

    override fun recenter() {
        isCenteredOnCar = true
        onFollowStateChanged(followMode, true)
        lastCarLocation?.let { loc ->
            val libreMap = map ?: return
            val bearing = if (followMode == CameraFollowMode.COURSE_UP) loc.bearingDeg.toDouble() else 0.0
            val position = CameraPosition.Builder()
                .target(LatLng(loc.latitude, loc.longitude))
                .zoom(DEFAULT_ZOOM)
                .bearing(bearing)
                .tilt(0.0)
                .build()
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
        onFollowStateChanged(followMode, true)
        lastCarLocation?.let { updateCarLocation(it, animate = true) }
        return followMode
    }

    override fun zoomIn() {
        map?.animateCamera(CameraUpdateFactory.zoomIn(), 250)
    }

    override fun zoomOut() {
        map?.animateCamera(CameraUpdateFactory.zoomOut(), 250)
    }

    override fun setMapStyle(style: MapStylePref) {
        if (currentStylePref == style && styleLoaded) return
        currentStylePref = style
        didFallbackToRaster = false
        applyStyle(style)
    }

    private fun applyStyle(stylePref: MapStylePref) {
        val libreMap = map ?: return
        styleLoaded = false
        val styleBuilder = when (stylePref) {
            MapStylePref.DARK_AUTO -> Style.Builder().fromUri(OPENFREEMAP_DARK_STYLE_URL)
            MapStylePref.DARK_RASTER -> Style.Builder().fromJson(DARK_RASTER_STYLE_JSON)
            MapStylePref.DAY_OSM -> Style.Builder().fromJson(DAY_OSM_STYLE_JSON)
        }
        libreMap.setStyle(styleBuilder) { style ->
            style.addImage(CAR_ICON_ID, createCarPuckBitmap())
            ensureSpeedSignImage(style, 0)
            ensureSpeedSignImage(style, 40)
            ensureSpeedSignImage(style, 60)
            ensureSpeedSignImage(style, 80)

            style.addSource(GeoJsonSource(SPEEDCAM_SOURCE_ID))
            style.addLayer(
                SymbolLayer(SPEEDCAM_LAYER_ID, SPEEDCAM_SOURCE_ID).withProperties(
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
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

            styleLoaded = true
            lastCarLocation?.let { updateCarLocation(it, animate = false) }
            updateVisibleSpeedcams(lastSpeedcams)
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

    private fun createSpeedSignBitmap(speedLimit: Int): Bitmap {
        val size = 48
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(24f, 24f, 20f, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 48, 48)
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawCircle(24f, 24f, 17f, borderPaint)

        val text = if (speedLimit > 0) speedLimit.toString() else "!"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 20, 24)
            textSize = if (text.length >= 3) 14f else 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = 24f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, 24f, baseline, textPaint)
        return bmp
    }

    companion object {
        private const val DEFAULT_ZOOM = 15.2
        private const val MAX_RENDERED_CAMERAS = 25
        private const val CAR_SOURCE_ID = "car-source"
        private const val CAR_LAYER_ID = "car-layer"
        private const val CAR_ICON_ID = "car-icon"
        private const val SPEEDCAM_SOURCE_ID = "speedcam-source"
        private const val SPEEDCAM_LAYER_ID = "speedcam-layer"
        private const val MAP_USER_AGENT = "CarLauncherRK3326/1.1 (Android; MapLibre)"
        private const val OPENFREEMAP_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"

        @Volatile
        private var httpClientConfigured = false

        private fun ensureHttpClientConfigured() {
            if (httpClientConfigured) return
            synchronized(this) {
                if (httpClientConfigured) return
                val client = OkHttpClient.Builder()
                    .connectTimeout(12, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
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

        // ArcGIS Dark Gray Canvas uses {z}/{y}/{x} tile ordering (no API key required)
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
