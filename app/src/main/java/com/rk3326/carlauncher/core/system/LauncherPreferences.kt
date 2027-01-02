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

enum class MapStylePref(val labelRu: String, val isDay: Boolean) {
    DARK_AUTO("Тёмная вектор", false),
    DAY_VECTOR("Дневная вектор", true),
    TOMTOM_DARK("TomTom тёмная", false),
    TOMTOM_DAY("TomTom дневная", true),
    DARK_RASTER("Тёмная растр", false),
    DAY_OSM("Дневная OSM", true),
}

enum class DayNightMode(val labelRu: String) {
    NIGHT("Ночь"),
    AUTO_SOLAR("По солнцу"),
    DAY("День"),
}

data class LauncherSettings(
    val yandexToken: String = "",
    val fullscreenImmersive: Boolean = true,
    val speedcamOverspeedThresholdKmh: Int = 20,
    val speedcamSoundEnabled: Boolean = true,
    val speedcamVoiceEnabled: Boolean = true,
    val speedcamVoiceMarginKmh: Int = 10,
    val importedSpeedcamName: String? = null,
    val brightnessLevel: Float = 0.85f,
    val mcuSoftwareDimEnabled: Boolean = true,
    val mapStyle: MapStylePref = MapStylePref.DARK_AUTO,
    val dayNightMode: DayNightMode = DayNightMode.NIGHT,
    val dayMapStyle: MapStylePref = MapStylePref.DAY_VECTOR,
    val nightMapStyle: MapStylePref = MapStylePref.DARK_AUTO,
    val autoBrightnessSolar: Boolean = false,
    val autoPlayMusicOnStart: Boolean = true,
    val autoCacheTracks: Boolean = true,
    val trackCacheLimitMb: Int = 2048,
    val stockRadioPackage: String = "",
    val customRadioMappingJson: String = "",
    val demoGpsEnabled: Boolean = false,
    val karaokeEnabled: Boolean = true,
    val recentDestinationsSerialized: String = "",
    val lastKnownLat: Double? = null,
    val lastKnownLon: Double? = null,
    val tomtomApiKey: String = "",
    val trafficLayerEnabled: Boolean = true,
    val incidentsLayerEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val homePlaceJson: String = "",
    val workPlaceJson: String = "",
    val favoritePlacesJson: String = "",
    val customVideoBookmarksJson: String = "",
)

class LauncherPreferences(private val context: Context) {

    private object Keys {
        val YANDEX_TOKEN = stringPreferencesKey("yandex_token")
        val FULLSCREEN = booleanPreferencesKey("fullscreen_immersive")
        val OVERSPEED_THRESHOLD = intPreferencesKey("speedcam_overspeed_threshold")
        val SPEEDCAM_SOUND = booleanPreferencesKey("speedcam_sound_enabled")
        val SPEEDCAM_VOICE_ENABLED = booleanPreferencesKey("speedcam_voice_enabled")
        val SPEEDCAM_VOICE_MARGIN = intPreferencesKey("speedcam_voice_margin")
        val SPEEDCAM_FILE_NAME = stringPreferencesKey("speedcam_file_name")
        val BRIGHTNESS = floatPreferencesKey("brightness_level")
        val MCU_DIM = booleanPreferencesKey("mcu_software_dim_enabled")
        val MAP_STYLE = stringPreferencesKey("map_style")
        val DAY_NIGHT_MODE = stringPreferencesKey("day_night_mode")
        val DAY_MAP_STYLE = stringPreferencesKey("day_map_style")
        val NIGHT_MAP_STYLE = stringPreferencesKey("night_map_style")
        val AUTO_BRIGHTNESS_SOLAR = booleanPreferencesKey("auto_brightness_solar")
        val AUTO_PLAY_MUSIC_ON_START = booleanPreferencesKey("auto_play_music_on_start")
        val AUTO_CACHE_TRACKS = booleanPreferencesKey("auto_cache_tracks")
        val TRACK_CACHE_LIMIT_MB = intPreferencesKey("track_cache_limit_mb")
        val STOCK_RADIO_PACKAGE = stringPreferencesKey("stock_radio_package")
        val CUSTOM_RADIO_MAPPING_JSON = stringPreferencesKey("custom_radio_mapping_json")
        val DEMO_GPS = booleanPreferencesKey("demo_gps_enabled")
        val KARAOKE_ENABLED = booleanPreferencesKey("karaoke_enabled")
        val RECENT_DESTINATIONS = stringPreferencesKey("recent_destinations")
        val LAST_KNOWN_LAT = doublePreferencesKey("last_known_lat")
        val LAST_KNOWN_LON = doublePreferencesKey("last_known_lon")
        val TOMTOM_API_KEY = stringPreferencesKey("tomtom_api_key")
        val TRAFFIC_ENABLED = booleanPreferencesKey("traffic_layer_enabled")
        val INCIDENTS_ENABLED = booleanPreferencesKey("incidents_layer_enabled")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val HOME_PLACE_JSON = stringPreferencesKey("home_place_json")
        val WORK_PLACE_JSON = stringPreferencesKey("work_place_json")
        val FAVORITE_PLACES_JSON = stringPreferencesKey("favorite_places_json")
        val CUSTOM_VIDEO_BOOKMARKS_JSON = stringPreferencesKey("custom_video_bookmarks_json")
    }

    val settingsFlow: Flow<LauncherSettings> = context.carLauncherDataStore.data.map { prefs ->
        val dayNightRaw = prefs[Keys.DAY_NIGHT_MODE]
        val dayNightMode = runCatching {
            if (dayNightRaw != null) DayNightMode.valueOf(dayNightRaw) else DayNightMode.NIGHT
        }.getOrDefault(DayNightMode.NIGHT)

        val dayStyle = MapStylePref.DAY_VECTOR
        val nightStyle = MapStylePref.DARK_AUTO
        val style = if (dayNightMode == DayNightMode.DAY) dayStyle else nightStyle

        LauncherSettings(
            yandexToken = prefs[Keys.YANDEX_TOKEN].orEmpty(),
            fullscreenImmersive = prefs[Keys.FULLSCREEN] ?: true,
            speedcamOverspeedThresholdKmh = prefs[Keys.OVERSPEED_THRESHOLD] ?: 20,
            speedcamSoundEnabled = prefs[Keys.SPEEDCAM_SOUND] ?: true,
            speedcamVoiceEnabled = prefs[Keys.SPEEDCAM_VOICE_ENABLED] ?: true,
            speedcamVoiceMarginKmh = prefs[Keys.SPEEDCAM_VOICE_MARGIN] ?: 10,
            importedSpeedcamName = prefs[Keys.SPEEDCAM_FILE_NAME],
            brightnessLevel = (prefs[Keys.BRIGHTNESS] ?: 0.85f).coerceIn(0.05f, 1.0f),
            mcuSoftwareDimEnabled = prefs[Keys.MCU_DIM] ?: true,
            mapStyle = style,
            dayNightMode = dayNightMode,
            dayMapStyle = dayStyle,
            nightMapStyle = nightStyle,
            autoBrightnessSolar = prefs[Keys.AUTO_BRIGHTNESS_SOLAR] ?: false,
            autoPlayMusicOnStart = prefs[Keys.AUTO_PLAY_MUSIC_ON_START] ?: true,
            autoCacheTracks = prefs[Keys.AUTO_CACHE_TRACKS] ?: true,
            trackCacheLimitMb = prefs[Keys.TRACK_CACHE_LIMIT_MB] ?: 2048,
            stockRadioPackage = prefs[Keys.STOCK_RADIO_PACKAGE].orEmpty(),
            customRadioMappingJson = prefs[Keys.CUSTOM_RADIO_MAPPING_JSON].orEmpty(),
            demoGpsEnabled = prefs[Keys.DEMO_GPS] ?: false,
            karaokeEnabled = prefs[Keys.KARAOKE_ENABLED] ?: true,
            recentDestinationsSerialized = prefs[Keys.RECENT_DESTINATIONS].orEmpty(),
            lastKnownLat = prefs[Keys.LAST_KNOWN_LAT],
            lastKnownLon = prefs[Keys.LAST_KNOWN_LON],
            tomtomApiKey = prefs[Keys.TOMTOM_API_KEY].orEmpty(),
            trafficLayerEnabled = prefs[Keys.TRAFFIC_ENABLED] ?: true,
            incidentsLayerEnabled = prefs[Keys.INCIDENTS_ENABLED] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            homePlaceJson = prefs[Keys.HOME_PLACE_JSON].orEmpty(),
            workPlaceJson = prefs[Keys.WORK_PLACE_JSON].orEmpty(),
            favoritePlacesJson = prefs[Keys.FAVORITE_PLACES_JSON].orEmpty(),
            customVideoBookmarksJson = prefs[Keys.CUSTOM_VIDEO_BOOKMARKS_JSON].orEmpty(),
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

    suspend fun setSpeedcamVoiceEnabled(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.SPEEDCAM_VOICE_ENABLED] = enabled }
    }

    suspend fun setSpeedcamVoiceMarginKmh(marginKmh: Int) {
        context.carLauncherDataStore.edit { it[Keys.SPEEDCAM_VOICE_MARGIN] = marginKmh }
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
        context.carLauncherDataStore.edit {
            it[Keys.MAP_STYLE] = style.name
            if (style.isDay) {
                it[Keys.DAY_MAP_STYLE] = style.name
            } else {
                it[Keys.NIGHT_MAP_STYLE] = style.name
            }
        }
    }

    suspend fun setDayNightMode(mode: DayNightMode) {
        context.carLauncherDataStore.edit { it[Keys.DAY_NIGHT_MODE] = mode.name }
    }

    suspend fun setDayMapStyle(style: MapStylePref) {
        context.carLauncherDataStore.edit {
            it[Keys.DAY_MAP_STYLE] = style.name
            it[Keys.MAP_STYLE] = style.name
        }
    }

    suspend fun setNightMapStyle(style: MapStylePref) {
        context.carLauncherDataStore.edit {
            it[Keys.NIGHT_MAP_STYLE] = style.name
            it[Keys.MAP_STYLE] = style.name
        }
    }

    suspend fun setAutoBrightnessSolar(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.AUTO_BRIGHTNESS_SOLAR] = enabled }
    }

    suspend fun setAutoCacheTracks(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.AUTO_CACHE_TRACKS] = enabled }
    }

    suspend fun setTrackCacheLimitMb(limitMb: Int) {
        context.carLauncherDataStore.edit { it[Keys.TRACK_CACHE_LIMIT_MB] = limitMb.coerceIn(256, 16384) }
    }

    suspend fun setAutoPlayMusicOnStart(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.AUTO_PLAY_MUSIC_ON_START] = enabled }
    }

    suspend fun setStockRadioPackage(packageName: String) {
        context.carLauncherDataStore.edit { it[Keys.STOCK_RADIO_PACKAGE] = packageName.trim() }
    }

    suspend fun setCustomRadioMappingJson(json: String) {
        context.carLauncherDataStore.edit { it[Keys.CUSTOM_RADIO_MAPPING_JSON] = json }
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

    suspend fun setIncidentsLayerEnabled(enabled: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.INCIDENTS_ENABLED] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.carLauncherDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setHomePlaceJson(json: String) {
        context.carLauncherDataStore.edit { it[Keys.HOME_PLACE_JSON] = json }
    }

    suspend fun setWorkPlaceJson(json: String) {
        context.carLauncherDataStore.edit { it[Keys.WORK_PLACE_JSON] = json }
    }

    suspend fun setFavoritePlacesJson(json: String) {
        context.carLauncherDataStore.edit { it[Keys.FAVORITE_PLACES_JSON] = json }
    }

    suspend fun setCustomVideoBookmarksJson(json: String) {
        context.carLauncherDataStore.edit { it[Keys.CUSTOM_VIDEO_BOOKMARKS_JSON] = json }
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
