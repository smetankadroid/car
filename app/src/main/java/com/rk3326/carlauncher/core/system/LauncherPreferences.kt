package com.rk3326.carlauncher.core.system

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.carLauncherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "car_launcher_prefs",
)

enum class MapStylePref(val labelRu: String) {
    DARK_AUTO("Тёмная"),
    DARK_RASTER("Тёмная растр"),
    DAY_OSM("Дневная OSM"),
}

data class LauncherSettings(
    val yandexToken: String = "",
    val fullscreenImmersive: Boolean = true,
    val speedcamOverspeedThresholdKmh: Int = 20,
    val speedcamSoundEnabled: Boolean = true,
    val importedSpeedcamName: String? = null,
    val brightnessLevel: Float = 0.85f,
    val mcuSoftwareDimEnabled: Boolean = true,
    val mapStyle: MapStylePref = MapStylePref.DARK_AUTO,
    val demoGpsEnabled: Boolean = false,
    val karaokeEnabled: Boolean = true,
    val recentDestinationsSerialized: String = "",
    val lastKnownLat: Double? = null,
    val lastKnownLon: Double? = null,
    val tomtomApiKey: String = "",
    val trafficLayerEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
)

class LauncherPreferences(private val context: Context) {

    private object Keys {
        val YANDEX_TOKEN = stringPreferencesKey("yandex_token")
        val FULLSCREEN = booleanPreferencesKey("fullscreen_immersive")
        val OVERSPEED_THRESHOLD = intPreferencesKey("speedcam_overspeed_threshold")
        val SPEEDCAM_SOUND = booleanPreferencesKey("speedcam_sound_enabled")
        val SPEEDCAM_FILE_NAME = stringPreferencesKey("speedcam_file_name")
        val BRIGHTNESS = floatPreferencesKey("brightness_level")
        val MCU_DIM = booleanPreferencesKey("mcu_software_dim_enabled")
        val MAP_STYLE = stringPreferencesKey("map_style")
        val DEMO_GPS = booleanPreferencesKey("demo_gps_enabled")
        val KARAOKE_ENABLED = booleanPreferencesKey("karaoke_enabled")
        val RECENT_DESTINATIONS = stringPreferencesKey("recent_destinations")
        val LAST_KNOWN_LAT = doublePreferencesKey("last_known_lat")
        val LAST_KNOWN_LON = doublePreferencesKey("last_known_lon")
        val TOMTOM_API_KEY = stringPreferencesKey("tomtom_api_key")
        val TRAFFIC_ENABLED = booleanPreferencesKey("traffic_layer_enabled")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val settingsFlow: Flow<LauncherSettings> = context.carLauncherDataStore.data.map { prefs ->
        val styleRaw = prefs[Keys.MAP_STYLE]
        val style = runCatching {
            if (styleRaw != null) MapStylePref.valueOf(styleRaw) else MapStylePref.DARK_AUTO
        }.getOrDefault(MapStylePref.DARK_AUTO)

        LauncherSettings(
            yandexToken = prefs[Keys.YANDEX_TOKEN].orEmpty(),
            fullscreenImmersive = prefs[Keys.FULLSCREEN] ?: true,
            speedcamOverspeedThresholdKmh = prefs[Keys.OVERSPEED_THRESHOLD] ?: 20,
            speedcamSoundEnabled = prefs[Keys.SPEEDCAM_SOUND] ?: true,
            importedSpeedcamName = prefs[Keys.SPEEDCAM_FILE_NAME],
            brightnessLevel = (prefs[Keys.BRIGHTNESS] ?: 0.85f).coerceIn(0.05f, 1.0f),
            mcuSoftwareDimEnabled = prefs[Keys.MCU_DIM] ?: true,
            mapStyle = style,
            demoGpsEnabled = prefs[Keys.DEMO_GPS] ?: false,
            karaokeEnabled = prefs[Keys.KARAOKE_ENABLED] ?: true,
            recentDestinationsSerialized = prefs[Keys.RECENT_DESTINATIONS].orEmpty(),
            lastKnownLat = prefs[Keys.LAST_KNOWN_LAT],
            lastKnownLon = prefs[Keys.LAST_KNOWN_LON],
            tomtomApiKey = prefs[Keys.TOMTOM_API_KEY].orEmpty(),
            trafficLayerEnabled = prefs[Keys.TRAFFIC_ENABLED] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun setYandexToken(token: String) {
        context.carLauncherDataStore.edit { it[Keys.YANDEX_TOKEN] = token.trim() }
    }

    suspend fun setFullscreenImmersive(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.FULLSCREEN] = enabled }
    }

    suspend fun setOverspeedThreshold(thresholdKmh: Int) {
        context.carLauncherDataStore.edit { it[Keys.OVERSPEED_THRESHOLD] = thresholdKmh }
    }

    suspend fun setSpeedcamSoundEnabled(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.SPEEDCAM_SOUND] = enabled }
    }

    suspend fun setImportedSpeedcamName(name: String?) {
        context.carLauncherDataStore.edit {
            if (name.isNullOrBlank()) it.remove(Keys.SPEEDCAM_FILE_NAME)
            else it[Keys.SPEEDCAM_FILE_NAME] = name
        }
    }

    suspend fun setBrightnessLevel(level: Float) {
        context.carLauncherDataStore.edit { it[Keys.BRIGHTNESS] = level.coerceIn(0.05f, 1.0f) }
    }

    suspend fun setMcuSoftwareDimEnabled(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.MCU_DIM] = enabled }
    }

    suspend fun setMapStyle(style: MapStylePref) {
        context.carLauncherDataStore.edit { it[Keys.MAP_STYLE] = style.name }
    }

    suspend fun setDemoGpsEnabled(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.DEMO_GPS] = enabled }
    }

    suspend fun setKaraokeEnabled(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.KARAOKE_ENABLED] = enabled }
    }

    suspend fun setTomTomApiKey(key: String) {
        context.carLauncherDataStore.edit { it[Keys.TOMTOM_API_KEY] = key.trim() }
    }

    suspend fun setTrafficLayerEnabled(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.TRAFFIC_ENABLED] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setLastKnownLocation(lat: Double, lon: Double) {
        context.carLauncherDataStore.edit {
            it[Keys.LAST_KNOWN_LAT] = lat
            it[Keys.LAST_KNOWN_LON] = lon
        }
    }

    suspend fun saveRecentDestination(name: String, subtitle: String, lat: Double, lon: Double) {
        val cleanName = name.replace("|", " ").replace("\n", " ").trim()
        val cleanSub = subtitle.replace("|", " ").replace("\n", " ").trim()
        val entry = "$cleanName|$cleanSub|$lat|$lon"
        context.carLauncherDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_DESTINATIONS]
                .orEmpty()
                .lineSequence()
                .filter { it.isNotBlank() && !it.startsWith("$cleanName|") }
                .toList()
            prefs[Keys.RECENT_DESTINATIONS] = (listOf(entry) + current).take(6).joinToString("\n")
        }
    }
}
