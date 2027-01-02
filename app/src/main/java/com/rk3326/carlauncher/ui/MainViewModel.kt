package com.rk3326.carlauncher.ui

import com.rk3326.carlauncher.core.cache.TrackCache
import com.rk3326.carlauncher.core.cache.TrackCacheStats
import com.rk3326.carlauncher.core.navigation.RouteSpeedcamFilter
import com.rk3326.carlauncher.core.remote.PhoneSetupLogic
import com.rk3326.carlauncher.core.remote.PhoneSetupPatch
import com.rk3326.carlauncher.core.remote.PhoneSetupServer
import com.rk3326.carlauncher.core.remote.PhoneSetupStateDto
import com.rk3326.carlauncher.core.remote.PlaceResultDto
import com.rk3326.carlauncher.core.speedcam.RouteCameraMatch
import com.rk3326.carlauncher.core.speedcam.SpeedcamSpatialIndex
import com.rk3326.carlauncher.core.update.UpdateUiState
import com.rk3326.carlauncher.core.video.VideoBookmark
import com.rk3326.carlauncher.core.video.VideoBookmarks
import com.rk3326.carlauncher.BuildConfig
import org.maplibre.android.MapLibre
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.rk3326.carlauncher.CarLauncherApp
import com.rk3326.carlauncher.core.audio.AudioPlayerController
import com.rk3326.carlauncher.core.audio.PlaybackState
import com.rk3326.carlauncher.core.lyrics.LrcDocument
import com.rk3326.carlauncher.core.map.CarLocation
import com.rk3326.carlauncher.core.map.GpsLocationTracker
import com.rk3326.carlauncher.core.map.MapViewportBounds
import com.rk3326.carlauncher.core.map.OfflineRegionInfo
import com.rk3326.carlauncher.core.map.OfflineRegionPreset
import com.rk3326.carlauncher.core.navigation.ActiveNavigationState
import com.rk3326.carlauncher.core.navigation.NavigationRoute
import com.rk3326.carlauncher.core.navigation.NavigationTracker
import com.rk3326.carlauncher.core.navigation.PickedMapPoint
import com.rk3326.carlauncher.core.navigation.PlaceSearchResult
import com.rk3326.carlauncher.core.navigation.RoutePreviewState
import com.rk3326.carlauncher.core.navigation.RouteSummaryEta
import com.rk3326.carlauncher.core.navigation.RouteWaypoint
import com.rk3326.carlauncher.core.navigation.SavedPlace
import com.rk3326.carlauncher.core.navigation.TomTomKeyState
import com.rk3326.carlauncher.core.radio.CapturedBroadcastEvent
import com.rk3326.carlauncher.core.radio.CustomRadioMapping
import com.rk3326.carlauncher.core.radio.FmRadioBroadcastParser
import com.rk3326.carlauncher.core.radio.FmRadioState
import com.rk3326.carlauncher.core.radio.MediaSourceMode
import com.rk3326.carlauncher.core.speedcam.ActiveSpeedcamAlert
import com.rk3326.carlauncher.core.speedcam.DirectionType
import com.rk3326.carlauncher.core.speedcam.GeoMath
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.speedcam.SpeedcamDatasetInfo
import com.rk3326.carlauncher.core.speedcam.SpeedcamSoundEvent
import com.rk3326.carlauncher.core.speedcam.SpeedcamType
import com.rk3326.carlauncher.core.system.AppRepository
import com.rk3326.carlauncher.core.system.ClockState
import com.rk3326.carlauncher.core.system.DayNightMode
import com.rk3326.carlauncher.core.system.InstalledApp
import com.rk3326.carlauncher.core.system.LauncherSettings
import com.rk3326.carlauncher.core.system.MapStylePref
import com.rk3326.carlauncher.core.system.VolumeState
import com.rk3326.carlauncher.core.weather.SolarCalculator
import com.rk3326.carlauncher.core.weather.SolarTimes
import com.rk3326.carlauncher.core.weather.WeatherSnapshot
import com.rk3326.carlauncher.core.yandex.AuthState
import com.rk3326.carlauncher.core.yandex.DemoMusicCatalog
import com.rk3326.carlauncher.core.yandex.PlaylistSummary
import com.rk3326.carlauncher.core.yandex.Track
import com.rk3326.carlauncher.core.yandex.WaveStation
import com.rk3326.carlauncher.ui.theme.PaletteColorExtractor
import com.rk3326.carlauncher.ui.theme.TrackDynamicColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

sealed interface PhoneSetupUiState {
    data object Stopped : PhoneSetupUiState
    data class Running(
        val url: String,
        val ipLabel: String,
        val lastActivity: String? = null,
    ) : PhoneSetupUiState
    data class NoNetwork(val message: String) : PhoneSetupUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CarLauncherApp
    private val container = app.container
    private val json = Json { ignoreUnknownKeys = true }

    val appRepository = AppRepository(app, viewModelScope)
    val gpsTracker = GpsLocationTracker(app, viewModelScope)
    private val imageLoader = ImageLoader(app)

    val audioController = AudioPlayerController(
        context = app,
        scope = viewModelScope,
        onNextRequested = { nextTrack(fromUser = true) },
        onPreviousRequested = { previousTrack() },
        onTrackEnded = { nextTrack(fromUser = false) },
        dataSourceFactory = container.trackCache.dataSourceFactory(),
    )

    val clockState: StateFlow<ClockState> = container.clockTicker.state
    val isOnline: StateFlow<Boolean> = container.networkMonitor.isOnline
    val trackCacheStats: StateFlow<TrackCacheStats> = container.trackCache.stats
    val offlineTracks: StateFlow<List<Track>> = container.trackCache.offlineTracks
    val volumeState: StateFlow<VolumeState> = container.volumeController.state
    val brightnessLevel: StateFlow<Float> = container.brightnessController.level
    val dimOverlayAlpha: StateFlow<Float> = container.brightnessController.dimOverlayAlpha
    val mcuDimEnabled: StateFlow<Boolean> = container.brightnessController.mcuDimEnabled
    val isVoiceMuted: StateFlow<Boolean> = container.voiceNavigator.isMuted

    val apps: StateFlow<List<InstalledApp>> = appRepository.apps
    val authState: StateFlow<AuthState> = container.musicRepository.authState
    val likedTrackIds: StateFlow<Set<String>> = container.musicRepository.likedTrackIds
    val playbackState: StateFlow<PlaybackState> = audioController.playbackState
    val carLocation: StateFlow<CarLocation> = gpsTracker.location
    val hasGpsFix: StateFlow<Boolean> = gpsTracker.hasGpsFix
    val speedcamInfo: StateFlow<SpeedcamDatasetInfo> = container.speedcamRepository.datasetInfo
    val offlineRegions: StateFlow<List<OfflineRegionInfo>> = container.offlineMapManager.regions
    val weather: StateFlow<WeatherSnapshot?> = container.weatherRepository.weather
    val isWeatherLoading: StateFlow<Boolean> = container.weatherRepository.isLoading
    val fmRadioState: StateFlow<FmRadioState> = container.fmRadioController.state
    val capturedRadioBroadcasts: StateFlow<List<CapturedBroadcastEvent>> = container.fmRadioController.capturedEvents

    private val _settings = MutableStateFlow(LauncherSettings())
    val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

    private val _solarTimes = MutableStateFlow(SolarTimes(sunriseMinutes = 480, sunsetMinutes = 1080, isDaytime = true))
    val solarTimes: StateFlow<SolarTimes> = _solarTimes.asStateFlow()

    private val _effectiveMapStyle = MutableStateFlow(MapStylePref.DARK_AUTO)
    val effectiveMapStyle: StateFlow<MapStylePref> = _effectiveMapStyle.asStateFlow()

    private val _activeMediaSource = MutableStateFlow(MediaSourceMode.YANDEX)
    val activeMediaSource: StateFlow<MediaSourceMode> = _activeMediaSource.asStateFlow()

    val isActiveSourcePlaying: StateFlow<Boolean> = combine(
        _activeMediaSource,
        audioController.playbackState,
        container.fmRadioController.state,
    ) { source, pb, fm ->
        if (source == MediaSourceMode.FM_RADIO) !fm.isMuted && fm.isActive else pb.isPlaying
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _mapViewport = MutableStateFlow<MapViewportBounds?>(null)

    private val _customRadioMapping = MutableStateFlow(CustomRadioMapping())
    val customRadioMapping: StateFlow<CustomRadioMapping> = _customRadioMapping.asStateFlow()

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _activeWaveStation = MutableStateFlow(WaveStation.MY_WAVE)
    val activeWaveStation: StateFlow<WaveStation> = _activeWaveStation.asStateFlow()

    private var currentQueueIndex = 0
    private var currentBatchId: String? = null

    private val _lyricsDoc = MutableStateFlow(LrcDocument.EMPTY)
    val lyricsDoc: StateFlow<LrcDocument> = _lyricsDoc.asStateFlow()

    private val _isLyricsLoading = MutableStateFlow(false)
    val isLyricsLoading: StateFlow<Boolean> = _isLyricsLoading.asStateFlow()

    private val _trackColors = MutableStateFlow(TrackDynamicColors())
    val trackColors: StateFlow<TrackDynamicColors> = _trackColors.asStateFlow()

    private val _activeAlert = MutableStateFlow<ActiveSpeedcamAlert?>(null)
    val activeAlert: StateFlow<ActiveSpeedcamAlert?> = _activeAlert.asStateFlow()

    private val _nearbyCameras = MutableStateFlow<List<Speedcam>>(emptyList())
    val nearbyCameras: StateFlow<List<Speedcam>> = _nearbyCameras.asStateFlow()

    private val _currentRoadSpeedLimitKmh = MutableStateFlow<Int?>(null)
    val currentRoadSpeedLimitKmh: StateFlow<Int?> = _currentRoadSpeedLimitKmh.asStateFlow()

    // Navigation state
    private val _pickedPoint = MutableStateFlow<PickedMapPoint?>(null)
    val pickedPoint: StateFlow<PickedMapPoint?> = _pickedPoint.asStateFlow()

    private val _routePreview = MutableStateFlow<RoutePreviewState?>(null)
    val routePreview: StateFlow<RoutePreviewState?> = _routePreview.asStateFlow()

    private val _isPreviewLoading = MutableStateFlow(false)
    val isPreviewLoading: StateFlow<Boolean> = _isPreviewLoading.asStateFlow()

    private val _activeNavigation = MutableStateFlow<ActiveNavigationState?>(null)
    val activeNavigation: StateFlow<ActiveNavigationState?> = _activeNavigation.asStateFlow()

    private val _isRouting = MutableStateFlow(false)
    val isRouting: StateFlow<Boolean> = _isRouting.asStateFlow()

    private val _placeResults = MutableStateFlow<List<PlaceSearchResult>>(emptyList())
    val placeResults: StateFlow<List<PlaceSearchResult>> = _placeResults.asStateFlow()

    private val _isSearchingPlaces = MutableStateFlow(false)
    val isSearchingPlaces: StateFlow<Boolean> = _isSearchingPlaces.asStateFlow()

    private val _recentDestinations = MutableStateFlow<List<PlaceSearchResult>>(emptyList())
    val recentDestinations: StateFlow<List<PlaceSearchResult>> = _recentDestinations.asStateFlow()

    private val _homePlace = MutableStateFlow<SavedPlace?>(null)
    val homePlace: StateFlow<SavedPlace?> = _homePlace.asStateFlow()

    private val _workPlace = MutableStateFlow<SavedPlace?>(null)
    val workPlace: StateFlow<SavedPlace?> = _workPlace.asStateFlow()

    private val _homeEta = MutableStateFlow<RouteSummaryEta?>(null)
    val homeEta: StateFlow<RouteSummaryEta?> = _homeEta.asStateFlow()

    private val _workEta = MutableStateFlow<RouteSummaryEta?>(null)
    val workEta: StateFlow<RouteSummaryEta?> = _workEta.asStateFlow()

    private val _currentStreetName = MutableStateFlow<String?>(null)
    val currentStreetName: StateFlow<String?> = _currentStreetName.asStateFlow()

    private val _favoritePlaces = MutableStateFlow<List<SavedPlace>>(emptyList())
    val favoritePlaces: StateFlow<List<SavedPlace>> = _favoritePlaces.asStateFlow()

    private val _videoBookmarks = MutableStateFlow(VideoBookmarks.defaults)
    val videoBookmarks: StateFlow<List<VideoBookmark>> = _videoBookmarks.asStateFlow()
    private var resumeMusicAfterVideo: Boolean = false

    private val _navCameraPulse = MutableStateFlow(0)
    val navCameraPulse: StateFlow<Int> = _navCameraPulse.asStateFlow()

    private val _overviewPulse = MutableStateFlow(0)
    val overviewPulse: StateFlow<Int> = _overviewPulse.asStateFlow()

    private val _recenterPulse = MutableStateFlow(0)
    val recenterPulse: StateFlow<Int> = _recenterPulse.asStateFlow()

    private val _isSettingsLoaded = MutableStateFlow(false)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    private val _tomtomKeyState = MutableStateFlow<TomTomKeyState>(TomTomKeyState.NotConfigured)
    val tomtomKeyState: StateFlow<TomTomKeyState> = _tomtomKeyState.asStateFlow()

    private val _activeRoute = MutableStateFlow<NavigationRoute?>(null)
    private var activeRoute: NavigationRoute?
        get() = _activeRoute.value
        set(value) {
            if (_activeRoute.value !== value) {
                _carDistAlongRouteMeters.value = null
            }
            _activeRoute.value = value
        }
    private val _carDistAlongRouteMeters = MutableStateFlow<Double?>(null)
    private val routeCamCacheLock = Any()
    private var cachedRouteRef: NavigationRoute? = null
    private var cachedIndexRef: SpeedcamSpatialIndex? = null
    private var cachedRouteCameras: List<RouteCameraMatch> = emptyList()

    private val _phoneSetupState = MutableStateFlow<PhoneSetupUiState>(PhoneSetupUiState.Stopped)
    val phoneSetupState: StateFlow<PhoneSetupUiState> = _phoneSetupState.asStateFlow()
    private var phoneSetupServer: PhoneSetupServer? = null
    private var lastObservedWaypointIndex: Int? = null
    private var lastRerouteAttemptMs: Long = 0L
    private var lastSavedLocationLat: Double? = null
    private var lastSavedLocationLon: Double? = null
    private var lastSnapLat: Double? = null
    private var lastSnapLon: Double? = null
    private var lastSnapBearing: Float = 0f
    private var lastSnapTimeMs: Long = 0L
    private var prevGpsLat: Double? = null
    private var prevGpsLon: Double? = null
    private var prevGpsBearing: Float = 0f
    private var lastSolarIsDaytime: Boolean? = null
    private var lastEtaFetchMs: Long = 0L
    private var lastEtaLat: Double? = null
    private var lastEtaLon: Double? = null
    private var lastStreetFetchMs: Long = 0L
    private var lastStreetLat: Double? = null
    private var lastStreetLon: Double? = null

    private val _playlists = MutableStateFlow<List<PlaylistSummary>>(emptyList())
    val playlists: StateFlow<List<PlaylistSummary>> = _playlists.asStateFlow()

    private val _likedTracksList = MutableStateFlow<List<Track>>(emptyList())
    val likedTracksList: StateFlow<List<Track>> = _likedTracksList.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Track>>(emptyList())
    val searchResults: StateFlow<List<Track>> = _searchResults.asStateFlow()

    private val _isLibraryLoading = MutableStateFlow(false)
    val isLibraryLoading: StateFlow<Boolean> = _isLibraryLoading.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _permissionRefreshTick = MutableStateFlow(0)
    val permissionRefreshTick: StateFlow<Int> = _permissionRefreshTick.asStateFlow()

    private var trackLoadJob: Job? = null
    private var paletteJob: Job? = null
    private var testAlertJob: Job? = null
    private var routeJob: Job? = null
    private var reverseGeocodeJob: Job? = null
    private var placeSearchJob: Job? = null
    private var trackSearchJob: Job? = null
    private var toastJob: Job? = null
    private var snapJob: Job? = null
    private var etaJob: Job? = null
    private var streetJob: Job? = null
    private var weatherJob: Job? = null
    private var lastAppliedToken: String? = null
    private var lastAppliedTomTomKey: String? = null
    private var userManuallyPausedOrSwitched: Boolean = false
    private var yandexConnectJob: Job? = null
    private var pendingAutoConnectToken: String? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var precacheJob: Job? = null
    private var likedDownloadJob: Job? = null
    private var leftForegroundAtMs: Long = 0L
    private var wasPlayingWhenLeft: Boolean = false

    private val _likedDownloadProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val likedDownloadProgress: StateFlow<Pair<Int, Int>?> = _likedDownloadProgress.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    init {
        container.clockTicker.register()
        container.volumeController.register()
        container.fmRadioController.register()
        appRepository.register()
        gpsTracker.startRealUpdates()

        observeSettings()
        observeSolarDayNight()
        observeLocationAndSpeedcams()
        observeViewportSpeedcams()
        observeAutoDetectStockRadio()
        observeConnectivity()
        container.trackCache.refresh()

        // Start immediately with Demo Mode so karaoke & dynamic theme are ready before any network call
        val initialDemo = DemoMusicCatalog.tracks
        _queue.value = initialDemo
        loadTrackAtIndex(0, autoPlay = false)
    }

    private fun observeSettings() {
        viewModelScope.launch {
            val initial = container.preferences.settingsFlow.first()
            _settings.value = initial
            _recentDestinations.value = parseRecentDestinations(initial.recentDestinationsSerialized)
            _homePlace.value = parseSavedPlace(initial.homePlaceJson)
            _workPlace.value = parseSavedPlace(initial.workPlaceJson)
            _favoritePlaces.value = parseFavoritePlaces(initial.favoritePlacesJson)
            _videoBookmarks.value = VideoBookmarks.defaults + VideoBookmarks.parseCustom(initial.customVideoBookmarksJson)
            val initialCustomRadio = parseCustomRadioMapping(initial.customRadioMappingJson)
            _customRadioMapping.value = initialCustomRadio
            container.fmRadioController.setStockRadioPackage(initial.stockRadioPackage)
            container.fmRadioController.setCustomMapping(initialCustomRadio)

            if (initial.lastKnownLat != null && initial.lastKnownLon != null) {
                lastSavedLocationLat = initial.lastKnownLat
                lastSavedLocationLon = initial.lastKnownLon
                gpsTracker.seedInitialLocation(initial.lastKnownLat, initial.lastKnownLon)
            }
            container.brightnessController.setState(
                level = initial.brightnessLevel,
                mcuDimEnabled = initial.mcuSoftwareDimEnabled,
                window = null,
            )
            container.speedcamRepository.initialize(initial.importedSpeedcamName)
            gpsTracker.setDemoRouteEnabled(initial.demoGpsEnabled)

            lastAppliedTomTomKey = initial.tomtomApiKey
            container.routingClient.setTomTomApiKey(initial.tomtomApiKey)
            _tomtomKeyState.value = if (initial.tomtomApiKey.isNotBlank()) {
                TomTomKeyState.Valid
            } else {
                TomTomKeyState.NotConfigured
            }
            _effectiveMapStyle.value = computeEffectiveMapStyle(initial, _solarTimes.value)
            _isSettingsLoaded.value = true
            container.offlineMapManager.refreshRegions()
            maybeRefreshWeather(carLocation.value, force = false)
            maybeRefreshSavedPlaceEtas(carLocation.value, force = true)

            lastAppliedToken = initial.yandexToken
            if (initial.yandexToken.isNotBlank()) {
                connectYandexAndAutoStart(
                    token = initial.yandexToken,
                    autoPlay = initial.autoPlayMusicOnStart,
                )
            }

            container.preferences.settingsFlow.collectLatest { updated ->
                val prevHome = _homePlace.value
                val prevWork = _workPlace.value
                _settings.value = updated
                _recentDestinations.value = parseRecentDestinations(updated.recentDestinationsSerialized)
                val newHome = parseSavedPlace(updated.homePlaceJson)
                val newWork = parseSavedPlace(updated.workPlaceJson)
                _homePlace.value = newHome
                _workPlace.value = newWork
                _favoritePlaces.value = parseFavoritePlaces(updated.favoritePlacesJson)
                _videoBookmarks.value = VideoBookmarks.defaults + VideoBookmarks.parseCustom(updated.customVideoBookmarksJson)
                _effectiveMapStyle.value = computeEffectiveMapStyle(updated, _solarTimes.value)

                val mappedRadio = parseCustomRadioMapping(updated.customRadioMappingJson)
                _customRadioMapping.value = mappedRadio
                container.fmRadioController.setStockRadioPackage(updated.stockRadioPackage)
                container.fmRadioController.setCustomMapping(mappedRadio)

                if (newHome != prevHome || newWork != prevWork) {
                    if (newHome == null) _homeEta.value = null
                    if (newWork == null) _workEta.value = null
                    maybeRefreshSavedPlaceEtas(carLocation.value, force = true)
                }

                gpsTracker.setDemoRouteEnabled(updated.demoGpsEnabled)
                if (updated.tomtomApiKey != lastAppliedTomTomKey) {
                    lastAppliedTomTomKey = updated.tomtomApiKey
                    container.routingClient.setTomTomApiKey(updated.tomtomApiKey)
                    _tomtomKeyState.value = if (updated.tomtomApiKey.isBlank()) {
                        TomTomKeyState.NotConfigured
                    } else {
                        TomTomKeyState.Valid
                    }
                    maybeRefreshSavedPlaceEtas(carLocation.value, force = true)
                }
                if (updated.yandexToken != lastAppliedToken) {
                    lastAppliedToken = updated.yandexToken
                    if (updated.yandexToken.isBlank()) {
                        cancelPendingYandexReconnect()
        precacheJob?.cancel()
        likedDownloadJob?.cancel()
                        container.musicRepository.logout()
                        _queue.value = DemoMusicCatalog.tracks
                        loadTrackAtIndex(0, autoPlay = false)
                    } else {
                        userManuallyPausedOrSwitched = false
                        connectYandexAndAutoStart(
                            token = updated.yandexToken,
                            autoPlay = true,
                        )
                    }
                }
            }
        }
    }

    private fun connectYandexAndAutoStart(token: String, autoPlay: Boolean) {
        if (token.isBlank()) return
        yandexConnectJob?.cancel()
        yandexConnectJob = viewModelScope.launch {
            val retryDelays = listOf(0L, 3_000L, 6_000L, 12_000L)
            for (delayMs in retryDelays) {
                if (delayMs > 0L) delay(delayMs)
                if (!isActive || lastAppliedToken != token) return@launch
                if (authState.value is AuthState.Authenticated) {
                    cancelPendingYandexReconnect()
                    return@launch
                }

                val auth = container.musicRepository.applyToken(token)
                if (auth is AuthState.Authenticated) {
                    pendingAutoConnectToken = null
                    unregisterNetworkCallback()
                    launch { refreshLikedTracks() }
                    launch { refreshPlaylists() }
                    val shouldPlay = autoPlay &&
                        !userManuallyPausedOrSwitched &&
                        _activeMediaSource.value == MediaSourceMode.YANDEX
                    loadMyWaveAndPlay(autoPlay = shouldPlay)
                    return@launch
                } else if (auth is AuthState.Error) {
                    val lower = auth.message.lowercase(Locale.ROOT)
                    val isAuthError = lower.contains("401") ||
                        lower.contains("токен") ||
                        lower.contains("авториз") ||
                        lower.contains("unauthorized")
                    if (isAuthError) {
                        cancelPendingYandexReconnect()
                        showToast("Ошибка входа: ${auth.message}")
                        return@launch
                    }
                    // Head unit may still be bringing up Wi-Fi/LTE on cold boot — keep pending & watch network
                    pendingAutoConnectToken = token
                    ensureNetworkCallbackRegistered()
                }
            }
        }
    }

    private fun ensureNetworkCallbackRegistered() {
        if (networkCallback != null) return
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val token = pendingAutoConnectToken ?: return
                if (token.isNotBlank() && authState.value !is AuthState.Authenticated) {
                    connectYandexAndAutoStart(
                        token = token,
                        autoPlay = _settings.value.autoPlayMusicOnStart,
                    )
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun cancelPendingYandexReconnect() {
        pendingAutoConnectToken = null
        yandexConnectJob?.cancel()
        yandexConnectJob = null
        unregisterNetworkCallback()
    }

    fun onMapViewportChanged(bounds: MapViewportBounds) {
        val prev = _mapViewport.value
        if (prev != null) {
            val moved = GeoMath.distanceMeters(prev.centerLat, prev.centerLon, bounds.centerLat, bounds.centerLon)
            if (moved < 80.0 && abs(bounds.zoom - prev.zoom) < 0.15) {
                return
            }
        }
        _mapViewport.value = bounds
    }

    private fun getOrComputeRouteCameras(
        route: NavigationRoute,
        index: SpeedcamSpatialIndex,
    ): List<RouteCameraMatch> {
        synchronized(routeCamCacheLock) {
            if (cachedRouteRef === route && cachedIndexRef === index) {
                return cachedRouteCameras
            }
        }
        val computed = RouteSpeedcamFilter.findCamerasOnRoute(route, index)
        synchronized(routeCamCacheLock) {
            cachedRouteRef = route
            cachedIndexRef = index
            cachedRouteCameras = computed
        }
        return computed
    }

    private data class ViewportCamKey(
        val viewport: MapViewportBounds?,
        val loc: CarLocation,
        val index: SpeedcamSpatialIndex,
        val active: NavigationRoute?,
        val preview: RoutePreviewState?,
        val carDistAlongRoute: Double?,
    )

    private fun observeViewportSpeedcams() {
        viewModelScope.launch(Dispatchers.Default) {
            val baseFlow = combine(
                _mapViewport,
                gpsTracker.location,
                container.speedcamRepository.index,
            ) { vp, loc, index -> Triple(vp, loc, index) }
            val routeFlow = combine(
                _activeRoute,
                _routePreview,
                _carDistAlongRouteMeters,
            ) { active, preview, carDist -> Triple(active, preview, carDist) }

            combine(baseFlow, routeFlow) { (vp, loc, index), (active, preview, carDist) ->
                ViewportCamKey(vp, loc, index, active, preview, carDist)
            }.collectLatest { (viewport, loc, index, active, preview, carDist) ->
                val targetRoute = active ?: preview?.selectedRoute
                val next = if (targetRoute != null) {
                    val matches = getOrComputeRouteCameras(targetRoute, index)
                    val ahead = if (active != null && carDist != null) {
                        matches.filter { it.distAlongRouteMeters >= carDist - 30.0 }
                    } else {
                        matches
                    }
                    if (viewport != null) {
                        if (viewport.zoom < 10.5) {
                            emptyList()
                        } else {
                            val latPad = ((viewport.northLat - viewport.southLat).coerceAtLeast(0.005)) * 0.1
                            val lonPad = ((viewport.eastLon - viewport.westLon).coerceAtLeast(0.005)) * 0.1
                            val sLat = viewport.southLat - latPad
                            val nLat = viewport.northLat + latPad
                            val wLon = viewport.westLon - lonPad
                            val eLon = viewport.eastLon + lonPad
                            ahead.asSequence()
                                .filter { m ->
                                    m.camera.latitude in sLat..nLat && m.camera.longitude in wLon..eLon
                                }
                                .take(45)
                                .map { it.camera }
                                .toList()
                        }
                    } else {
                        ahead.take(45).map { it.camera }
                    }
                } else if (viewport != null) {
                    if (viewport.zoom < 13.0) {
                        emptyList()
                    } else {
                        val latPad = ((viewport.northLat - viewport.southLat).coerceAtLeast(0.005)) * 0.1
                        val lonPad = ((viewport.eastLon - viewport.westLon).coerceAtLeast(0.005)) * 0.1
                        index.queryBounds(
                            southLat = viewport.southLat - latPad,
                            westLon = viewport.westLon - lonPad,
                            northLat = viewport.northLat + latPad,
                            eastLon = viewport.eastLon + lonPad,
                            centerLat = viewport.centerLat,
                            centerLon = viewport.centerLon,
                            maxCount = 45,
                        )
                    }
                } else {
                    val cosLat = abs(cos(Math.toRadians(loc.latitude))).coerceAtLeast(0.05)
                    index.queryNearby(loc.latitude, loc.longitude, 2000.0)
                        .sortedBy { cam ->
                            val dLat = cam.latitude - loc.latitude
                            val dLon = (cam.longitude - loc.longitude) * cosLat
                            dLat * dLat + dLon * dLon
                        }
                        .take(30)
                }

                val currentIds = _nearbyCameras.value.map { it.id }
                val nextIds = next.map { it.id }
                if (currentIds != nextIds) {
                    _nearbyCameras.value = next
                }
            }
        }
    }

    private fun observeSolarDayNight() {
        viewModelScope.launch(Dispatchers.Default) {
            combine(_settings, clockState, carLocation) { st, clock, loc ->
                SolarObserverKey(
                    mode = st.dayNightMode,
                    dayStyle = st.dayMapStyle,
                    nightStyle = st.nightMapStyle,
                    autoBrightness = st.autoBrightnessSolar,
                    timeText = clock.timeText,
                    latBucket = (loc.latitude * 10.0).toInt(),
                    lonBucket = (loc.longitude * 10.0).toInt(),
                )
            }
                .distinctUntilChanged()
                .collectLatest { key ->
                    val st = _settings.value
                    val loc = carLocation.value
                    val solar = SolarCalculator.calculate(loc.latitude, loc.longitude, System.currentTimeMillis())
                    _solarTimes.value = solar
                    _effectiveMapStyle.value = computeEffectiveMapStyle(st, solar)

                    val prevDay = lastSolarIsDaytime
                    lastSolarIsDaytime = solar.isDaytime
                    if (prevDay != null && prevDay != solar.isDaytime &&
                        key.autoBrightness && key.mode == DayNightMode.AUTO_SOLAR
                    ) {
                        val targetBrightness = if (solar.isDaytime) 0.90f else 0.30f
                        container.brightnessController.setState(
                            level = targetBrightness,
                            mcuDimEnabled = st.mcuSoftwareDimEnabled,
                            window = null,
                        )
                        launch(Dispatchers.IO) {
                            container.preferences.setBrightnessLevel(targetBrightness)
                        }
                    }
                }
        }
    }

    private data class SolarObserverKey(
        val mode: DayNightMode,
        val dayStyle: MapStylePref,
        val nightStyle: MapStylePref,
        val autoBrightness: Boolean,
        val timeText: String,
        val latBucket: Int,
        val lonBucket: Int,
    )

    private fun observeAutoDetectStockRadio() {
        viewModelScope.launch(Dispatchers.Default) {
            combine(apps, _settings) { installed, st -> installed to st.stockRadioPackage }
                .collectLatest { (installed, configuredPkg) ->
                    if (configuredPkg.isBlank() && installed.isNotEmpty()) {
                        val detected = FmRadioBroadcastParser.detectStockRadioPackage(
                            installed.map { it.packageName to it.label },
                        )
                        if (!detected.isNullOrBlank()) {
                            container.fmRadioController.setStockRadioPackage(detected)
                            container.preferences.setStockRadioPackage(detected)
                        }
                    }
                }
        }
    }

    private fun computeEffectiveMapStyle(st: LauncherSettings, solar: SolarTimes): MapStylePref = when (st.dayNightMode) {
        DayNightMode.DAY -> st.dayMapStyle
        DayNightMode.NIGHT -> st.nightMapStyle
        DayNightMode.AUTO_SOLAR -> if (solar.isDaytime) st.dayMapStyle else st.nightMapStyle
    }

    private fun observeLocationAndSpeedcams() {
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                gpsTracker.location,
                container.speedcamRepository.index,
            ) { loc, index -> loc to index }
                .collectLatest { (loc, index) ->
                    val currentSettings = _settings.value

                    // Persist real GPS coordinates when moved > 500 m
                    if (!loc.isDemo && hasGpsFix.value) {
                        val prevLat = lastSavedLocationLat
                        val prevLon = lastSavedLocationLon
                        val movedFar = prevLat == null || prevLon == null ||
                            GeoMath.distanceMeters(prevLat, prevLon, loc.latitude, loc.longitude) > 500.0
                        if (movedFar) {
                            lastSavedLocationLat = loc.latitude
                            lastSavedLocationLon = loc.longitude
                            launch(Dispatchers.IO) {
                                container.preferences.setLastKnownLocation(loc.latitude, loc.longitude)
                            }
                        }
                    }

                    // Throttled weather + Home/Work ETA refreshes
                    maybeRefreshWeather(loc, force = false)

                    // Update active navigation guidance + Russian TTS voice prompts
                    val route = activeRoute
                    var routeProvidedLimit = false
                    var routeProvidedStreet = false
                    var onRouteDist: Double? = null
                    var isOnRoute = false
                    if (route != null) {
                        val eval = NavigationTracker.evaluate(
                            route = route,
                            carLat = loc.latitude,
                            carLon = loc.longitude,
                            isRerouting = _isRouting.value,
                        )
                        if (eval.state.hasArrived) {
                            activeRoute = null
                            _carDistAlongRouteMeters.value = null
                            lastObservedWaypointIndex = null
                            _activeNavigation.value = null
                            _currentRoadSpeedLimitKmh.value = null
                            gpsTracker.setDemoNavigationGeometry(null)
                            container.voiceNavigator.announceArrival()
                            showToast("Вы прибыли в пункт назначения")
                        } else {
                            if (!eval.isOffRoute) {
                                isOnRoute = true
                                onRouteDist = eval.carDistAlongRouteMeters
                                _carDistAlongRouteMeters.value = eval.carDistAlongRouteMeters
                            } else {
                                _carDistAlongRouteMeters.value = null
                            }
                            // Detect passing an intermediate waypoint
                            val prevWpIdx = lastObservedWaypointIndex
                            val currWpIdx = eval.state.nextWaypointIndex
                            if (prevWpIdx != null && (currWpIdx == null || currWpIdx > prevWpIdx)) {
                                container.voiceNavigator.announceWaypointPassed()
                                showToast("Промежуточная точка пройдена")
                            }
                            lastObservedWaypointIndex = currWpIdx

                            _activeNavigation.value = eval.state
                            if (!eval.state.currentRoadName.isNullOrBlank()) {
                                _currentStreetName.value = eval.state.currentRoadName
                                routeProvidedStreet = true
                            }
                            if (eval.state.currentSpeedLimitKmh != null) {
                                _currentRoadSpeedLimitKmh.value = eval.state.currentSpeedLimitKmh
                                routeProvidedLimit = true
                            }
                            container.voiceNavigator.announceStepIfNeeded(
                                step = eval.state.nextStep,
                                distanceMeters = eval.state.distanceToNextStepMeters,
                                followingStep = eval.state.followingStep,
                                followingGapMeters = eval.state.distanceBetweenNextAndFollowingMeters,
                            )
                            val now = System.currentTimeMillis()
                            if (eval.isOffRoute && !_isRouting.value && now - lastRerouteAttemptMs > 10_000L) {
                                lastRerouteAttemptMs = now
                                val remainingWps = if (currWpIdx != null) {
                                    route.waypoints.drop(currWpIdx)
                                } else {
                                    emptyList()
                                }
                                buildRouteTo(
                                    lat = route.destLat,
                                    lon = route.destLon,
                                    label = route.destinationName,
                                    isReroute = true,
                                    headingDeg = if (loc.speedKmh >= 5) loc.bearingDeg else null,
                                    waypoints = remainingWps,
                                )
                            }
                        }
                    } else {
                        _carDistAlongRouteMeters.value = null
                        maybeRefreshSavedPlaceEtas(loc, force = false)
                    }

                    if (!routeProvidedStreet) {
                        maybeUpdateCurrentStreet(loc)
                    }

                    if (!routeProvidedLimit) {
                        maybeFetchRoadSpeedLimit(loc, currentSettings.tomtomApiKey)
                    }

                    if (testAlertJob?.isActive == true) return@collectLatest

                    val nowMs = System.currentTimeMillis()
                    val routeCams = if (route != null && isOnRoute) {
                        getOrComputeRouteCameras(route, index)
                    } else {
                        null
                    }
                    val alert = container.speedcamAlertEngine.evaluate(
                        index = index,
                        carLat = loc.latitude,
                        carLon = loc.longitude,
                        carBearingDeg = if (loc.speedKmh >= 4) loc.bearingDeg.toDouble() else Double.NaN,
                        speedKmh = loc.speedKmh,
                        overspeedThresholdKmh = currentSettings.speedcamOverspeedThresholdKmh,
                        nowMs = nowMs,
                        voiceMarginKmh = currentSettings.speedcamVoiceMarginKmh,
                        routeCameras = routeCams,
                        carDistAlongRouteMeters = onRouteDist ?: Double.NaN,
                    )
                    _activeAlert.value = alert
                    if (alert != null && alert.soundEvent != SpeedcamSoundEvent.NONE) {
                        container.speedcamSoundPlayer.play(alert.soundEvent, currentSettings.speedcamSoundEnabled)
                    }
                    if (alert != null && alert.shouldSpeakWarning && currentSettings.speedcamVoiceEnabled) {
                        container.voiceNavigator.announceSpeedcam(alert.camera.speedLimitKmh, alert.distanceMeters)
                    }
                }
        }
    }

    private fun maybeRefreshWeather(loc: CarLocation, force: Boolean) {
        if (!isOnline.value) return
        if (weatherJob?.isActive == true && !force) return
        weatherJob = viewModelScope.launch {
            container.weatherRepository.refreshIfNeeded(loc.latitude, loc.longitude, force = force)
        }
    }

    fun refreshWeatherNow() {
        maybeRefreshWeather(carLocation.value, force = true)
    }

    private fun maybeRefreshSavedPlaceEtas(loc: CarLocation, force: Boolean) {
        if (!isOnline.value) return
        val home = _homePlace.value
        val work = _workPlace.value
        if (home == null && work == null) return
        if (activeRoute != null && !force) return
        if (etaJob?.isActive == true && !force) return

        val now = System.currentTimeMillis()
        val moved = if (lastEtaLat != null && lastEtaLon != null) {
            GeoMath.distanceMeters(lastEtaLat!!, lastEtaLon!!, loc.latitude, loc.longitude)
        } else {
            Double.MAX_VALUE
        }
        if (!force && lastEtaFetchMs != 0L && (now - lastEtaFetchMs) < 10L * 60L * 1000L && moved < 1500.0) {
            return
        }

        lastEtaFetchMs = now
        lastEtaLat = loc.latitude
        lastEtaLon = loc.longitude
        etaJob = viewModelScope.launch {
            if (home != null) {
                val dist = GeoMath.distanceMeters(loc.latitude, loc.longitude, home.lat, home.lon)
                _homeEta.value = if (dist < 150.0) {
                    null
                } else {
                    container.routingClient.fetchRouteSummary(loc.latitude, loc.longitude, home.lat, home.lon)
                }
            } else {
                _homeEta.value = null
            }
            if (work != null) {
                val dist = GeoMath.distanceMeters(loc.latitude, loc.longitude, work.lat, work.lon)
                _workEta.value = if (dist < 150.0) {
                    null
                } else {
                    container.routingClient.fetchRouteSummary(loc.latitude, loc.longitude, work.lat, work.lon)
                }
            } else {
                _workEta.value = null
            }
        }
    }

    private fun maybeUpdateCurrentStreet(loc: CarLocation) {
        if (loc.isDemo || streetJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (lastStreetFetchMs != 0L && now - lastStreetFetchMs < 15_000L) return
        val moved = if (lastStreetLat != null && lastStreetLon != null) {
            GeoMath.distanceMeters(lastStreetLat!!, lastStreetLon!!, loc.latitude, loc.longitude)
        } else {
            Double.MAX_VALUE
        }
        if (lastStreetFetchMs != 0L && moved < 120.0) return

        lastStreetFetchMs = now
        lastStreetLat = loc.latitude
        lastStreetLon = loc.longitude
        streetJob = viewModelScope.launch {
            val res = container.routingClient.reverseGeocodeDetailed(loc.latitude, loc.longitude)
            val label = res?.streetName?.takeIf { it.isNotBlank() } ?: res?.fullAddress?.takeIf { it.isNotBlank() }
            if (label != null) {
                _currentStreetName.value = label
            }
        }
    }

    private fun maybeFetchRoadSpeedLimit(loc: CarLocation, apiKey: String) {
        if (loc.isDemo) return

        val currLat = loc.latitude
        val currLon = loc.longitude
        val currBearing = loc.bearingDeg

        val pLat = prevGpsLat
        val pLon = prevGpsLon
        val pBearing = prevGpsBearing
        val distFromPrev = if (pLat != null && pLon != null) {
            GeoMath.distanceMeters(pLat, pLon, currLat, currLon)
        } else {
            Double.NaN
        }

        val (snapPrevLat, snapPrevLon, snapPrevBearing) = if (distFromPrev in 10.0..250.0 && pLat != null && pLon != null) {
            Triple(pLat, pLon, pBearing)
        } else {
            val backRad = Math.toRadians((currBearing + 180.0) % 360.0)
            val dLat = (20.0 * cos(backRad)) / 111_320.0
            val cosLat = cos(Math.toRadians(currLat)).coerceAtLeast(0.01)
            val dLon = (20.0 * sin(backRad)) / (111_320.0 * cosLat)
            Triple(currLat + dLat, currLon + dLon, currBearing)
        }

        if (pLat == null || pLon == null || distFromPrev >= 10.0) {
            prevGpsLat = currLat
            prevGpsLon = currLon
            prevGpsBearing = currBearing
        }

        if (apiKey.isBlank() || loc.speedKmh < 10 || snapJob?.isActive == true) return

        val now = System.currentTimeMillis()
        if (lastSnapTimeMs != 0L && now - lastSnapTimeMs < 15_000L) return

        val moved = if (lastSnapLat != null && lastSnapLon != null) {
            GeoMath.distanceMeters(lastSnapLat!!, lastSnapLon!!, currLat, currLon)
        } else {
            Double.MAX_VALUE
        }
        val rawHeadingDiff = abs(currBearing - lastSnapBearing) % 360f
        val bearingDiff = if (rawHeadingDiff > 180f) 360f - rawHeadingDiff else rawHeadingDiff
        val shouldFetch = lastSnapTimeMs == 0L ||
            _currentRoadSpeedLimitKmh.value == null ||
            moved >= 250.0 ||
            bearingDiff >= 35f

        if (!shouldFetch) return

        lastSnapLat = currLat
        lastSnapLon = currLon
        lastSnapBearing = currBearing
        lastSnapTimeMs = now

        snapJob = viewModelScope.launch {
            val limit = container.routingClient.fetchRoadSpeedLimit(
                prevLat = snapPrevLat,
                prevLon = snapPrevLon,
                prevHeadingDeg = snapPrevBearing,
                currLat = currLat,
                currLon = currLon,
                currHeadingDeg = currBearing,
            )
            if (limit != null) {
                _currentRoadSpeedLimitKmh.value = limit
            }
        }
    }

    // Navigation actions
    fun onMapTapped(lat: Double, lon: Double) {
        if (activeRoute != null) return
        val fallback = String.format(Locale.US, "%.4f, %.4f", lat, lon)
        _pickedPoint.value = PickedMapPoint(lat = lat, lon = lon, label = "Определение адреса…")
        previewRoutesTo(lat = lat, lon = lon, label = "Определение адреса…", subtitle = fallback)

        reverseGeocodeJob?.cancel()
        reverseGeocodeJob = viewModelScope.launch {
            val resolved = container.routingClient.reverseGeocodeDetailed(lat, lon)
            val finalLabel = resolved?.fullAddress ?: fallback
            val finalSubtitle = resolved?.city?.takeIf { !finalLabel.contains(it, ignoreCase = true) }
                ?: if (resolved != null) "" else fallback
            val current = _pickedPoint.value
            if (current != null && current.lat == lat && current.lon == lon) {
                _pickedPoint.value = current.copy(label = finalLabel)
            }
            val preview = _routePreview.value
            if (preview != null && preview.destLat == lat && preview.destLon == lon) {
                _routePreview.value = preview.copy(
                    destinationName = finalLabel,
                    destinationSubtitle = finalSubtitle,
                    routes = preview.routes.map { it.copy(destinationName = finalLabel) },
                )
            }
        }
    }

    fun selectSearchResult(place: PlaceSearchResult) {
        reverseGeocodeJob?.cancel()
        _pickedPoint.value = PickedMapPoint(lat = place.lat, lon = place.lon, label = place.name)
        previewRoutesTo(lat = place.lat, lon = place.lon, label = place.name, subtitle = place.subtitle)
    }

    fun addWaypointToPreview(place: PlaceSearchResult) {
        val preview = _routePreview.value ?: return
        if (preview.waypoints.size >= 3) {
            showToast("Максимум 3 промежуточные точки")
            return
        }
        val wp = RouteWaypoint(
            id = "wp_${System.currentTimeMillis()}",
            name = place.name,
            subtitle = place.subtitle,
            lat = place.lat,
            lon = place.lon,
        )
        val updatedWps = preview.waypoints + wp
        previewRoutesTo(
            lat = preview.destLat,
            lon = preview.destLon,
            label = preview.destinationName,
            subtitle = preview.destinationSubtitle,
            waypoints = updatedWps,
        )
        showToast("Добавлен заезд: ${wp.name}")
    }

    fun removeWaypointFromPreview(waypointId: String) {
        val preview = _routePreview.value ?: return
        val updatedWps = preview.waypoints.filterNot { it.id == waypointId }
        previewRoutesTo(
            lat = preview.destLat,
            lon = preview.destLon,
            label = preview.destinationName,
            subtitle = preview.destinationSubtitle,
            waypoints = updatedWps,
        )
    }

    fun addWaypointToActiveNavigation(place: PlaceSearchResult) {
        val route = activeRoute ?: return
        val currWpIdx = _activeNavigation.value?.nextWaypointIndex
        val remainingWps = if (currWpIdx != null) route.waypoints.drop(currWpIdx) else emptyList()
        if (remainingWps.size >= 3) {
            showToast("Максимум 3 промежуточные точки")
            return
        }
        val wp = RouteWaypoint(
            id = "wp_${System.currentTimeMillis()}",
            name = place.name,
            subtitle = place.subtitle,
            lat = place.lat,
            lon = place.lon,
        )
        val loc = carLocation.value
        val updatedWps = remainingWps + wp
        buildRouteTo(
            lat = route.destLat,
            lon = route.destLon,
            label = route.destinationName,
            isReroute = false,
            headingDeg = if (loc.speedKmh >= 5) loc.bearingDeg else null,
            waypoints = updatedWps,
            silentStartAnnouncement = true,
        )
        container.voiceNavigator.announceWaypointAdded(wp.name)
        showToast("Добавлен заезд: ${wp.name}")
    }

    fun removeNextWaypointFromActiveNavigation() {
        val route = activeRoute ?: return
        val currWpIdx = _activeNavigation.value?.nextWaypointIndex ?: return
        val remainingWps = route.waypoints.drop(currWpIdx + 1)
        val loc = carLocation.value
        buildRouteTo(
            lat = route.destLat,
            lon = route.destLon,
            label = route.destinationName,
            isReroute = false,
            headingDeg = if (loc.speedKmh >= 5) loc.bearingDeg else null,
            waypoints = remainingWps,
            silentStartAnnouncement = true,
        )
        showToast("Остановка удалена из маршрута")
    }

    fun selectPreviewRoute(index: Int) {
        val current = _routePreview.value ?: return
        if (index in current.routes.indices) {
            _routePreview.value = current.copy(selectedIndex = index)
        }
    }

    fun confirmStartNavigation() {
        val preview = _routePreview.value ?: return
        val route = preview.selectedRoute ?: return
        val loc = carLocation.value

        reverseGeocodeJob?.cancel()
        activeRoute = route
        lastObservedWaypointIndex = if (route.waypoints.isNotEmpty()) 0 else null
        _routePreview.value = null
        _pickedPoint.value = null
        _isPreviewLoading.value = false
        lastRerouteAttemptMs = System.currentTimeMillis()

        val saveLabel = preview.destinationName
        if (saveLabel.isNotBlank() && !saveLabel.startsWith("Определение")) {
            viewModelScope.launch {
                container.preferences.saveRecentDestination(
                    name = saveLabel,
                    subtitle = preview.destinationSubtitle,
                    lat = preview.destLat,
                    lon = preview.destLon,
                )
            }
        }

        val eval = NavigationTracker.evaluate(route, loc.latitude, loc.longitude, isRerouting = false)
        _activeNavigation.value = eval.state
        lastObservedWaypointIndex = eval.state.nextWaypointIndex
        if (!eval.state.currentRoadName.isNullOrBlank()) {
            _currentStreetName.value = eval.state.currentRoadName
        }
        if (eval.state.currentSpeedLimitKmh != null) {
            _currentRoadSpeedLimitKmh.value = eval.state.currentSpeedLimitKmh
        }
        if (_settings.value.demoGpsEnabled) {
            gpsTracker.setDemoNavigationGeometry(route.geometry)
        }
        _navCameraPulse.value += 1
        container.voiceNavigator.announceRouteStart(
            route.totalDistanceMeters,
            route.totalDurationSeconds,
        )
    }

    fun dismissRoutePreview() {
        routeJob?.cancel()
        reverseGeocodeJob?.cancel()
        _routePreview.value = null
        _pickedPoint.value = null
        _isPreviewLoading.value = false
        _recenterPulse.value += 1
    }

    fun requestRouteOverview() {
        _overviewPulse.value += 1
    }

    fun cancelNavigation() {
        routeJob?.cancel()
        reverseGeocodeJob?.cancel()
        activeRoute = null
        _carDistAlongRouteMeters.value = null
        lastObservedWaypointIndex = null
        _activeNavigation.value = null
        _routePreview.value = null
        _pickedPoint.value = null
        _isRouting.value = false
        _isPreviewLoading.value = false
        if (carLocation.value.speedKmh < 10) {
            _currentRoadSpeedLimitKmh.value = null
        }
        container.voiceNavigator.resetRouteAnnouncements()
        gpsTracker.setDemoNavigationGeometry(null)
        _recenterPulse.value += 1
    }

    fun toggleVoiceMute() = container.voiceNavigator.toggleMute()

    fun searchPlaces(query: String, boundedOnly: Boolean = false) {
        val loc = carLocation.value
        placeSearchJob?.cancel()
        placeSearchJob = viewModelScope.launch {
            _isSearchingPlaces.value = true
            try {
                container.routingClient.searchPlaces(
                    query = query,
                    biasLat = loc.latitude,
                    biasLon = loc.longitude,
                    boundedOnly = boundedOnly,
                ).fold(
                    onSuccess = { if (isActive) _placeResults.value = it },
                    onFailure = { err ->
                        if (isActive) {
                            _placeResults.value = emptyList()
                            showToast("Ошибка поиска: ${err.message}")
                        }
                    },
                )
            } finally {
                if (isActive) _isSearchingPlaces.value = false
            }
        }
    }

    private fun previewRoutesTo(
        lat: Double,
        lon: Double,
        label: String,
        subtitle: String,
        waypoints: List<RouteWaypoint> = emptyList(),
    ) {
        val loc = carLocation.value
        routeJob?.cancel()
        _isPreviewLoading.value = true
        _routePreview.value = RoutePreviewState(
            destinationName = label,
            destinationSubtitle = subtitle,
            destLat = lat,
            destLon = lon,
            routes = emptyList(),
            selectedIndex = 0,
            waypoints = waypoints,
        )
        routeJob = viewModelScope.launch {
            val heading = if (loc.speedKmh >= 5) loc.bearingDeg else null
            container.routingClient.fetchDrivingRoutes(
                fromLat = loc.latitude,
                fromLon = loc.longitude,
                toLat = lat,
                toLon = lon,
                destinationName = label,
                headingDeg = heading,
                waypoints = waypoints,
            ).fold(
                onSuccess = { routes ->
                    val current = _routePreview.value
                    if (current != null && current.destLat == lat && current.destLon == lon &&
                        current.waypoints == waypoints
                    ) {
                        _routePreview.value = current.copy(
                            routes = routes.map { it.copy(destinationName = current.destinationName) },
                            selectedIndex = 0,
                        )
                    }
                },
                onFailure = { err ->
                    val current = _routePreview.value
                    if (current != null && current.destLat == lat && current.destLon == lon &&
                        current.waypoints == waypoints
                    ) {
                        if (waypoints.isEmpty()) {
                            _routePreview.value = null
                            _pickedPoint.value = null
                        }
                    }
                    showToast("Не удалось построить маршрут: ${err.message}")
                },
            )
            _isPreviewLoading.value = false
        }
    }

    private fun buildRouteTo(
        lat: Double,
        lon: Double,
        label: String,
        isReroute: Boolean,
        headingDeg: Float? = null,
        waypoints: List<RouteWaypoint> = emptyList(),
        silentStartAnnouncement: Boolean = false,
    ) {
        val loc = carLocation.value
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            _isRouting.value = true
            container.routingClient.fetchDrivingRoutes(
                fromLat = loc.latitude,
                fromLon = loc.longitude,
                toLat = lat,
                toLon = lon,
                destinationName = label,
                headingDeg = headingDeg,
                waypoints = waypoints,
            ).fold(
                onSuccess = { routes ->
                    val route = routes.first()
                    activeRoute = route
                    val eval = NavigationTracker.evaluate(route, loc.latitude, loc.longitude, isRerouting = false)
                    lastObservedWaypointIndex = eval.state.nextWaypointIndex
                    _activeNavigation.value = eval.state
                    if (_settings.value.demoGpsEnabled) {
                        gpsTracker.setDemoNavigationGeometry(route.geometry)
                    }
                    if (isReroute) {
                        container.voiceNavigator.announceRerouted()
                    } else if (!silentStartAnnouncement) {
                        _navCameraPulse.value += 1
                        container.voiceNavigator.announceRouteStart(
                            route.totalDistanceMeters,
                            route.totalDurationSeconds,
                        )
                    }
                },
                onFailure = { err ->
                    if (!isReroute) {
                        showToast("Не удалось построить маршрут: ${err.message}")
                    }
                },
            )
            _isRouting.value = false
        }
    }

    private fun parseRecentDestinations(serialized: String): List<PlaceSearchResult> {
        if (serialized.isBlank()) return emptyList()
        return serialized.lineSequence().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 4) return@mapNotNull null
            val lat = parts[2].toDoubleOrNull() ?: return@mapNotNull null
            val lon = parts[3].toDoubleOrNull() ?: return@mapNotNull null
            PlaceSearchResult(
                name = parts[0],
                subtitle = parts[1],
                lat = lat,
                lon = lon,
            )
        }.toList()
    }

    fun refreshPermissions() {
        _permissionRefreshTick.value += 1
    }

    fun onLocationPermissionGranted() {
        refreshPermissions()
        gpsTracker.startRealUpdates()
    }

    fun loadMyWaveAndPlay(
        autoPlay: Boolean = true,
        station: WaveStation = _activeWaveStation.value,
    ) {
        _activeWaveStation.value = station
        viewModelScope.launch {
            _isLibraryLoading.value = true
            val seed = _currentTrack.value?.takeUnless { it.isDemo }?.id
            container.musicRepository.fetchMyWave(seed, station.stationId).fold(
                onSuccess = { batch ->
                    currentBatchId = batch.batchId
                    if (batch.tracks.isNotEmpty()) {
                        _queue.value = batch.tracks
                        loadTrackAtIndex(0, autoPlay = autoPlay)
                    }
                },
                onFailure = { err ->
                    showToast("Не удалось загрузить волну: ${err.message}")
                },
            )
            _isLibraryLoading.value = false
        }
    }

    fun playFromQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        _queue.value = tracks
        currentBatchId = null
        loadTrackAtIndex(startIndex.coerceIn(0, tracks.lastIndex), autoPlay = true)
    }

    fun selectMediaSource(mode: MediaSourceMode) {
        if (_activeMediaSource.value == mode) return
        _activeMediaSource.value = mode
        if (mode == MediaSourceMode.FM_RADIO) {
            userManuallyPausedOrSwitched = true
            audioController.pause()
        } else {
            userManuallyPausedOrSwitched = false
            container.fmRadioController.muteOrPause()
            audioController.play()
        }
    }

    fun togglePlayPause() {
        if (_activeMediaSource.value == MediaSourceMode.FM_RADIO) {
            container.fmRadioController.togglePlayPause()
        } else {
            val wasPlaying = audioController.playbackState.value.isPlaying
            userManuallyPausedOrSwitched = wasPlaying
            audioController.togglePlayPause()
        }
    }

    fun playActiveSource() {
        if (_activeMediaSource.value == MediaSourceMode.FM_RADIO) {
            if (container.fmRadioController.state.value.isMuted) {
                container.fmRadioController.togglePlayPause()
            }
        } else {
            userManuallyPausedOrSwitched = false
            audioController.play()
        }
    }

    fun pauseActiveSource() {
        if (_activeMediaSource.value == MediaSourceMode.FM_RADIO) {
            container.fmRadioController.muteOrPause()
        } else {
            userManuallyPausedOrSwitched = true
            audioController.pause()
        }
    }

    fun fmNextStation() = container.fmRadioController.nextStation()
    fun fmPreviousStation() = container.fmRadioController.previousStation()

    fun openStockRadioApp() {
        val ok = container.fmRadioController.openStockRadioApp()
        if (!ok) {
            showToast("Выберите приложение FM-радио в настройках")
        }
    }

    fun clearCapturedRadioBroadcasts() = container.fmRadioController.clearCapturedEvents()
    fun simulateTestRadioBroadcast() = container.fmRadioController.simulateTestBroadcast()

    fun seekTo(positionMs: Long) = audioController.seekTo(positionMs)

    fun nextTrack(fromUser: Boolean) {
        if (_activeMediaSource.value == MediaSourceMode.FM_RADIO && fromUser) {
            container.fmRadioController.nextStation()
            return
        }
        val current = _currentTrack.value
        val playedSec = playbackState.value.positionMs / 1000.0
        if (current != null && !current.isDemo && currentBatchId != null) {
            viewModelScope.launch {
                val event = if (fromUser) "skip" else "trackFinished"
                container.musicRepository.sendWaveFeedback(
                    type = event,
                    trackId = current.id,
                    batchId = currentBatchId,
                    totalPlayedSeconds = playedSec,
                    stationId = _activeWaveStation.value.stationId,
                )
            }
        }

        val list = _queue.value
        if (list.isEmpty()) return
        if (!isOnline.value && !list.first().isDemo) {
            val cached = offlineTracks.value
            val nextCachedIdx = (1..list.size).map { (currentQueueIndex + it) % list.size }
                .firstOrNull { container.trackCache.isFullyCached(list[it].id) }
            if (nextCachedIdx != null) {
                loadTrackAtIndex(nextCachedIdx, autoPlay = true)
            } else if (cached.isNotEmpty()) {
                playFromQueue(cached, 0)
            } else {
                showToast("Нет интернета и нет офлайн-песен")
            }
            return
        }
        val nextIndex = currentQueueIndex + 1
        if (nextIndex < list.size) {
            loadTrackAtIndex(nextIndex, autoPlay = true)
        } else if (!container.musicRepository.isDemoMode) {
            loadMyWaveAndPlay(autoPlay = true, station = _activeWaveStation.value)
        } else {
            loadTrackAtIndex(0, autoPlay = true)
        }
    }

    fun previousTrack() {
        if (_activeMediaSource.value == MediaSourceMode.FM_RADIO) {
            container.fmRadioController.previousStation()
            return
        }
        if (playbackState.value.positionMs > 4_000L) {
            audioController.seekTo(0L)
            return
        }
        val list = _queue.value
        if (list.isEmpty()) return
        val prevIndex = if (currentQueueIndex > 0) currentQueueIndex - 1 else list.lastIndex
        loadTrackAtIndex(prevIndex, autoPlay = true)
    }

    fun toggleLikeCurrent() {
        val track = _currentTrack.value ?: return
        toggleLikeTrack(track)
    }

    fun toggleLikeTrack(track: Track) {
        viewModelScope.launch {
            container.musicRepository.toggleLike(track).fold(
                onSuccess = { liked ->
                    showToast(if (liked) "Добавлено в «Мне нравится»" else "Удалено из «Мне нравится»")
                },
                onFailure = { err ->
                    showToast("Ошибка лайка: ${err.message}")
                },
            )
        }
    }

    private fun loadTrackAtIndex(index: Int, autoPlay: Boolean) {
        val list = _queue.value
        if (index !in list.indices) return
        currentQueueIndex = index
        val track = list[index]
        _currentTrack.value = track
        _lyricsDoc.value = LrcDocument.EMPTY
        _isLyricsLoading.value = true

        extractPaletteForTrack(track)

        trackLoadJob?.cancel()
        trackLoadJob = viewModelScope.launch {
            launch {
                val doc = container.lyricsRepository.loadLyrics(
                    trackId = track.id,
                    artist = track.artist,
                    title = track.title,
                    durationMs = track.durationMs,
                    demoLrc = track.demoLrc,
                    yandexLyricsProvider = if (!track.isDemo) {
                        { container.musicRepository.fetchYandexLyrics(track) }
                    } else {
                        null
                    },
                )
                if (_currentTrack.value?.id == track.id) {
                    _lyricsDoc.value = doc
                    _isLyricsLoading.value = false
                }
            }

            if (track.isDemo) {
                audioController.startDemoTrack(durationMs = track.durationMs, autoPlay = autoPlay)
            } else if (container.trackCache.isFullyCached(track.id)) {
                // Already on disk: no network, no signed-URL resolving
                container.trackCache.remember(track)
                audioController.playStream(
                    url = TrackCache.offlineUri(track.id).toString(),
                    cacheKey = track.id,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs,
                    autoPlay = autoPlay,
                )
                schedulePrecache(index)
            } else {
                container.musicRepository.resolveStreamUrl(track).fold(
                    onSuccess = { url ->
                        if (_currentTrack.value?.id == track.id) {
                            container.trackCache.remember(track)
                            audioController.playStream(
                                url = url,
                                cacheKey = track.id,
                                title = track.title,
                                artist = track.artist,
                                durationMs = track.durationMs,
                                autoPlay = autoPlay,
                            )
                            currentBatchId?.let { bid ->
                                container.musicRepository.sendWaveFeedback(
                                    type = "trackStarted",
                                    trackId = track.id,
                                    batchId = bid,
                                    stationId = _activeWaveStation.value.stationId,
                                )
                            }
                            schedulePrecache(index)
                        }
                    },
                    onFailure = { err ->
                        showToast(
                            if (!isOnline.value) "Нет интернета — доступны только офлайн-песни"
                            else "Поток недоступен: ${err.message}",
                        )
                    },
                )
            }
        }
    }

    private fun extractPaletteForTrack(track: Track) {
        paletteJob?.cancel()
        paletteJob = viewModelScope.launch {
            if (track.isDemo || track.coverUrl.isNullOrBlank()) {
                _trackColors.value = PaletteColorExtractor.fromHex(
                    accentHex = track.demoAccentHex,
                    secondaryHex = track.demoSecondaryHex,
                )
                return@launch
            }
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(app)
                        .data(track.coverUrl)
                        .size(128)
                        .allowHardware(false)
                        .build()
                    val result = imageLoader.execute(req)
                    if (result is SuccessResult) {
                        (result.drawable as? BitmapDrawable)?.bitmap
                    } else {
                        null
                    }
                }.getOrNull()
            }
            if (bitmap != null && _currentTrack.value?.id == track.id) {
                _trackColors.value = PaletteColorExtractor.extractFromBitmap(bitmap)
            }
        }
    }

    // Library actions
    fun refreshPlaylists() {
        viewModelScope.launch {
            _isLibraryLoading.value = true
            container.musicRepository.fetchPlaylists().onSuccess { _playlists.value = it }
            _isLibraryLoading.value = false
        }
    }

    fun openPlaylist(playlist: PlaylistSummary) {
        viewModelScope.launch {
            _isLibraryLoading.value = true
            container.musicRepository.fetchPlaylistTracks(playlist).fold(
                onSuccess = { tracks ->
                    if (tracks.isNotEmpty()) {
                        playFromQueue(tracks, 0)
                        showToast("Плейлист: ${playlist.title}")
                    }
                },
                onFailure = { err -> showToast("Ошибка плейлиста: ${err.message}") },
            )
            _isLibraryLoading.value = false
        }
    }

    fun refreshLikedTracks() {
        viewModelScope.launch {
            _isLibraryLoading.value = true
            container.musicRepository.fetchLikedTracks().onSuccess { _likedTracksList.value = it }
            _isLibraryLoading.value = false
        }
    }

    fun searchTracks(query: String) {
        trackSearchJob?.cancel()
        trackSearchJob = viewModelScope.launch {
            _isLibraryLoading.value = true
            try {
                container.musicRepository.searchTracks(query).onSuccess {
                    if (isActive) _searchResults.value = it
                }
            } finally {
                if (isActive) _isLibraryLoading.value = false
            }
        }
    }

    // System controls
    fun refreshClock() = container.clockTicker.refreshNow()
    fun volumeUp() = container.volumeController.increment()
    fun volumeDown() = container.volumeController.decrement()

    fun saveAndVerifyTomTomKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearTomTomKey()
            return
        }
        viewModelScope.launch {
            _tomtomKeyState.value = TomTomKeyState.Checking
            container.routingClient.validateTomTomKey(trimmed).fold(
                onSuccess = {
                    lastAppliedTomTomKey = trimmed
                    container.routingClient.setTomTomApiKey(trimmed)
                    container.preferences.setTomTomApiKey(trimmed)
                    _tomtomKeyState.value = TomTomKeyState.Valid
                    showToast("Ключ TomTom сохранён — пробки включены")
                },
                onFailure = { err ->
                    val message = err.message ?: "Неверный ключ"
                    _tomtomKeyState.value = TomTomKeyState.Invalid(message)
                    showToast("TomTom: $message")
                },
            )
        }
    }

    fun clearTomTomKey() {
        lastAppliedTomTomKey = ""
        container.routingClient.setTomTomApiKey("")
        _tomtomKeyState.value = TomTomKeyState.NotConfigured
        viewModelScope.launch { container.preferences.setTomTomApiKey("") }
        showToast("Ключ TomTom удалён — используется Valhalla")
    }

    fun setTrafficLayerEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setTrafficLayerEnabled(enabled) }
    }

    fun setIncidentsLayerEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setIncidentsLayerEnabled(enabled) }
    }

    fun toggleTrafficLayer() {
        setTrafficLayerEnabled(!_settings.value.trafficLayerEnabled)
    }

    fun setSpeedcamVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setSpeedcamVoiceEnabled(enabled) }
    }

    fun setSpeedcamVoiceMargin(marginKmh: Int) {
        viewModelScope.launch { container.preferences.setSpeedcamVoiceMarginKmh(marginKmh) }
    }

    fun saveAsHome(name: String, subtitle: String, lat: Double, lon: Double) {
        val cleanName = name.ifBlank { "Дом" }
        val place = SavedPlace(id = "home", name = cleanName, subtitle = subtitle, lat = lat, lon = lon)
        _homePlace.value = place
        viewModelScope.launch {
            container.preferences.setHomePlaceJson(json.encodeToString(place))
            showToast("Сохранено как «Дом»")
        }
    }

    fun saveAsWork(name: String, subtitle: String, lat: Double, lon: Double) {
        val cleanName = name.ifBlank { "Работа" }
        val place = SavedPlace(id = "work", name = cleanName, subtitle = subtitle, lat = lat, lon = lon)
        _workPlace.value = place
        viewModelScope.launch {
            container.preferences.setWorkPlaceJson(json.encodeToString(place))
            showToast("Сохранено как «Работа»")
        }
    }

    fun saveCurrentLocationAs(isHome: Boolean) {
        val loc = carLocation.value
        val fallback = String.format(Locale.US, "%.4f, %.4f", loc.latitude, loc.longitude)
        viewModelScope.launch {
            val resolved = container.routingClient.reverseGeocode(loc.latitude, loc.longitude)
            val label = resolved ?: fallback
            val subtitle = if (resolved != null) fallback else ""
            if (isHome) {
                saveAsHome(label, subtitle, loc.latitude, loc.longitude)
            } else {
                saveAsWork(label, subtitle, loc.latitude, loc.longitude)
            }
        }
    }

    fun toggleFavorite(name: String, subtitle: String, lat: Double, lon: Double) {
        val current = _favoritePlaces.value
        val existing = current.firstOrNull {
            abs(it.lat - lat) < 0.0005 && abs(it.lon - lon) < 0.0005
        }
        val updated = if (existing != null) {
            current.filterNot { it.id == existing.id }
        } else {
            val newItem = SavedPlace(
                id = "fav_${System.currentTimeMillis()}",
                name = name.ifBlank { String.format(Locale.US, "%.4f, %.4f", lat, lon) },
                subtitle = subtitle,
                lat = lat,
                lon = lon,
            )
            (listOf(newItem) + current).take(20)
        }
        _favoritePlaces.value = updated
        viewModelScope.launch {
            container.preferences.setFavoritePlacesJson(json.encodeToString(updated))
            showToast(if (existing != null) "Удалено из избранного" else "Добавлено в избранное")
        }
    }

    fun removeFavorite(id: String) {
        val updated = _favoritePlaces.value.filterNot { it.id == id }
        _favoritePlaces.value = updated
        viewModelScope.launch {
            container.preferences.setFavoritePlacesJson(json.encodeToString(updated))
            showToast("Удалено из избранного")
        }
    }

    fun navigateToSavedPlace(place: SavedPlace) {
        selectSearchResult(
            PlaceSearchResult(
                name = place.name,
                subtitle = place.subtitle,
                lat = place.lat,
                lon = place.lon,
            ),
        )
    }

    fun refreshOfflineRegions() {
        container.offlineMapManager.refreshRegions()
    }

    fun downloadOfflineAroundMe(isDay: Boolean) {
        val loc = carLocation.value
        val dLat = 0.36
        val dLon = 0.56
        val suffix = if (isDay) "день" else "тёмная"
        val regionName = "Вокруг меня (±40 км, $suffix)"
        showToast("Старт загрузки: $regionName")
        container.offlineMapManager.downloadRegion(
            name = regionName,
            southLat = loc.latitude - dLat,
            westLon = loc.longitude - dLon,
            northLat = loc.latitude + dLat,
            eastLon = loc.longitude + dLon,
            minZoom = 8.0,
            maxZoom = 14.0,
            isDay = isDay,
        ) { _, msg -> showToast(msg) }
    }

    fun downloadOfflinePreset(preset: OfflineRegionPreset, isDay: Boolean) {
        val suffix = if (isDay) "день" else "тёмная"
        val regionName = "${preset.title} ($suffix)"
        showToast("Старт загрузки: $regionName")
        container.offlineMapManager.downloadRegion(
            name = regionName,
            southLat = preset.southLat,
            westLon = preset.westLon,
            northLat = preset.northLat,
            eastLon = preset.eastLon,
            minZoom = preset.minZoom,
            maxZoom = preset.maxZoom,
            isDay = isDay,
        ) { _, msg -> showToast(msg) }
    }

    fun deleteOfflineRegion(id: Long) {
        container.offlineMapManager.deleteRegion(id) { _, msg -> showToast(msg) }
    }

    fun clearOfflineAmbientCache() {
        container.offlineMapManager.clearAmbientCache { ok ->
            showToast(if (ok) "Кэш карты очищен" else "Не удалось очистить кэш")
        }
    }

    private fun parseSavedPlace(raw: String): SavedPlace? {
        if (raw.isBlank()) return null
        return runCatching { json.decodeFromString<SavedPlace>(raw) }.getOrNull()
    }

    private fun parseFavoritePlaces(raw: String): List<SavedPlace> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<SavedPlace>>(raw) }.getOrDefault(emptyList())
    }

    fun completeOnboarding() {
        viewModelScope.launch { container.preferences.setOnboardingCompleted(true) }
    }

    fun reopenOnboarding() {
        viewModelScope.launch { container.preferences.setOnboardingCompleted(false) }
    }

    fun setBrightness(level: Float, window: android.view.Window?) {
        container.brightnessController.setState(level, _settings.value.mcuSoftwareDimEnabled, window)
        viewModelScope.launch { container.preferences.setBrightnessLevel(level) }
    }

    fun setMcuDimEnabled(enabled: Boolean, window: android.view.Window?) {
        container.brightnessController.setState(_settings.value.brightnessLevel, enabled, window)
        viewModelScope.launch { container.preferences.setMcuSoftwareDimEnabled(enabled) }
    }

    fun applyWindowBrightness(window: android.view.Window) {
        container.brightnessController.applyWindowOnly(window)
    }

    fun setYandexToken(token: String) {
        viewModelScope.launch { container.preferences.setYandexToken(token) }
    }

    fun saveAndVerifyYandexToken(token: String) {
        val trimmed = token.trim()
        viewModelScope.launch {
            container.preferences.setYandexToken(trimmed)
            if (trimmed.isNotEmpty() && trimmed == lastAppliedToken) {
                val auth = container.musicRepository.applyToken(trimmed)
                if (auth is AuthState.Authenticated) {
                    showToast("Вход выполнен: ${auth.displayName}")
                    loadMyWaveAndPlay(autoPlay = true)
                } else if (auth is AuthState.Error) {
                    showToast("Ошибка входа: ${auth.message}")
                }
            }
        }
    }

    fun setFullscreen(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setFullscreenImmersive(enabled) }
    }

    fun setOverspeedThreshold(thresholdKmh: Int) {
        viewModelScope.launch { container.preferences.setOverspeedThreshold(thresholdKmh) }
    }

    fun setSpeedcamSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setSpeedcamSoundEnabled(enabled) }
    }

    fun setMapStyle(style: MapStylePref) {
        viewModelScope.launch { container.preferences.setMapStyle(style) }
    }

    fun setDayNightMode(mode: DayNightMode) {
        viewModelScope.launch { container.preferences.setDayNightMode(mode) }
    }

    fun setDayMapStyle(style: MapStylePref) {
        viewModelScope.launch { container.preferences.setDayMapStyle(style) }
    }

    fun setNightMapStyle(style: MapStylePref) {
        viewModelScope.launch { container.preferences.setNightMapStyle(style) }
    }

    fun setAutoBrightnessSolar(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setAutoBrightnessSolar(enabled) }
    }

    fun setAutoPlayMusicOnStart(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setAutoPlayMusicOnStart(enabled) }
    }

    fun setStockRadioPackage(packageName: String) {
        container.fmRadioController.setStockRadioPackage(packageName)
        viewModelScope.launch {
            container.preferences.setStockRadioPackage(packageName)
            showToast(if (packageName.isBlank()) "Пакет радио сброшен" else "Радио выбрано: $packageName")
        }
    }

    fun saveCustomRadioMapping(mapping: CustomRadioMapping) {
        _customRadioMapping.value = mapping
        container.fmRadioController.setCustomMapping(mapping)
        viewModelScope.launch {
            container.preferences.setCustomRadioMappingJson(json.encodeToString(mapping))
            showToast("Настройки broadcast'ов радио сохранены")
        }
    }

    private fun parseCustomRadioMapping(raw: String): CustomRadioMapping {
        if (raw.isBlank()) return CustomRadioMapping()
        return runCatching { json.decodeFromString<CustomRadioMapping>(raw) }.getOrDefault(CustomRadioMapping())
    }

    fun setDemoGpsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setDemoGpsEnabled(enabled)
            if (!enabled) gpsTracker.setDemoNavigationGeometry(null)
        }
    }

    fun toggleKaraokeEnabled() {
        viewModelScope.launch { container.preferences.setKaraokeEnabled(!_settings.value.karaokeEnabled) }
    }

    fun importSpeedcamFile(uri: Uri) {
        viewModelScope.launch {
            container.speedcamRepository.importFromUri(uri).fold(
                onSuccess = { info ->
                    container.speedcamAlertEngine.reset()
                    container.preferences.setImportedSpeedcamName(info.sourceName)
                    showToast("Загружено камер: ${info.count} (${info.sourceName})")
                },
                onFailure = { err ->
                    showToast("Ошибка импорта: ${err.message}")
                },
            )
        }
    }

    fun resetSpeedcamToDemo() {
        viewModelScope.launch {
            container.speedcamRepository.clearImportedDataset()
            container.speedcamAlertEngine.reset()
            container.preferences.setImportedSpeedcamName(null)
            showToast("Восстановлена встроенная база РФ")
        }
    }

    fun triggerTestSpeedcamAlert() {
        testAlertJob?.cancel()
        testAlertJob = viewModelScope.launch {
            val cam = Speedcam(
                id = -1,
                latitude = 55.7558,
                longitude = 37.6173,
                type = SpeedcamType.STATIC_CAMERA,
                speedLimitKmh = 60,
                dirType = DirectionType.ONE_DIRECTION,
                directionDeg = 0,
            )
            _activeAlert.value = ActiveSpeedcamAlert(
                camera = cam,
                distanceMeters = 320,
                isOverspeed = true,
                currentSpeedKmh = 88,
                excessKmh = (88 - (60 + _settings.value.speedcamOverspeedThresholdKmh)).coerceAtLeast(1),
                soundEvent = SpeedcamSoundEvent.OVERSPEED_BEEP,
                shouldSpeakWarning = true,
            )
            container.speedcamSoundPlayer.play(
                SpeedcamSoundEvent.OVERSPEED_BEEP,
                enabled = _settings.value.speedcamSoundEnabled,
            )
            if (_settings.value.speedcamVoiceEnabled) {
                container.voiceNavigator.announceSpeedcam(60, 320)
            }
            delay(5_000L)
            _activeAlert.value = null
        }
    }

    // ---------- Offline / cache / resume / updates ----------

    private fun observeConnectivity() {
        container.networkMonitor.register()
        viewModelScope.launch {
            var previous: Boolean? = null
            isOnline.collect { online ->
                runCatching { MapLibre.setConnected(if (online) null else false) }
                if (previous == false && online) {
                    // Network is back: refresh everything that needs internet
                    maybeRefreshWeather(carLocation.value, force = true)
                    maybeRefreshSavedPlaceEtas(carLocation.value, force = true)
                    val token = lastAppliedToken.orEmpty()
                    if (token.isNotBlank() && authState.value !is AuthState.Authenticated) {
                        connectYandexAndAutoStart(token, autoPlay = _settings.value.autoPlayMusicOnStart)
                    }
                }
                previous = online
            }
        }
        viewModelScope.launch {
            settings.map { it.trackCacheLimitMb }.distinctUntilChanged().collect {
                container.trackCache.setLimitMb(it)
            }
        }
    }

    /** Pre-caches the next two queue entries while the current one plays (if auto-cache is on). */
    private fun schedulePrecache(currentIndex: Int) {
        precacheJob?.cancel()
        if (!_settings.value.autoCacheTracks) return
        precacheJob = viewModelScope.launch {
            delay(4_000L)
            val list = _queue.value
            for (offset in 1..2) {
                if (!isOnline.value) return@launch
                val t = list.getOrNull(currentIndex + offset) ?: break
                if (t.isDemo || container.trackCache.isFullyCached(t.id)) continue
                container.musicRepository.resolveStreamUrl(t).onSuccess { url ->
                    container.trackCache.download(t, url)
                }
            }
        }
    }

    fun setAutoCacheTracks(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setAutoCacheTracks(enabled) }
        if (!enabled) precacheJob?.cancel()
    }

    fun setTrackCacheLimitMb(limitMb: Int) {
        viewModelScope.launch { container.preferences.setTrackCacheLimitMb(limitMb) }
    }

    fun clearTrackCache() {
        viewModelScope.launch(Dispatchers.IO) {
            container.trackCache.clear()
            showToast("Кэш песен очищен")
        }
    }

    fun downloadLikedTracks() {
        if (likedDownloadJob?.isActive == true) {
            likedDownloadJob?.cancel()
            _likedDownloadProgress.value = null
            return
        }
        likedDownloadJob = viewModelScope.launch {
            if (!isOnline.value) {
                showToast("Нужен интернет, чтобы скачать песни")
                return@launch
            }
            val likedSource = if (_likedTracksList.value.isNotEmpty()) {
                _likedTracksList.value
            } else {
                container.musicRepository.fetchLikedTracks().getOrElse { emptyList() }.also {
                    if (it.isNotEmpty()) _likedTracksList.value = it
                }
            }
            val todo = likedSource.filter { !it.isDemo }.take(MAX_LIKED_DOWNLOAD)
            var done = 0
            _likedDownloadProgress.value = 0 to todo.size
            for (t in todo) {
                if (!isActive || !isOnline.value) break
                if (!container.trackCache.isFullyCached(t.id)) {
                    container.musicRepository.resolveStreamUrl(t).onSuccess { url ->
                        container.trackCache.download(t, url)
                    }
                } else {
                    container.trackCache.remember(t)
                }
                done++
                _likedDownloadProgress.value = done to todo.size
            }
            container.trackCache.refresh()
            _likedDownloadProgress.value = null
            showToast("Офлайн: скачано $done из ${todo.size}")
        }
    }

    fun playOfflineTrack(index: Int) {
        val list = offlineTracks.value
        if (index in list.indices) playFromQueue(list, index)
    }

    fun checkForUpdates() {
        if (_updateState.value is UpdateUiState.Checking) return
        _updateState.value = UpdateUiState.Checking
        viewModelScope.launch {
            container.updateChecker.fetchLatest().fold(
                onSuccess = { rel ->
                    _updateState.value = if (container.updateChecker.isNewer(rel)) {
                        UpdateUiState.Available(rel)
                    } else {
                        UpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                    }
                },
                onFailure = {
                    _updateState.value = UpdateUiState.Error(
                        if (!isOnline.value) "Нет интернета" else (it.message ?: "Ошибка проверки"),
                    )
                },
            )
        }
    }

    fun downloadUpdate() {
        val rel = (_updateState.value as? UpdateUiState.Available)?.release ?: return
        if (container.updateChecker.startDownload(rel)) {
            _updateState.value = UpdateUiState.Downloading(rel)
            showToast("Загрузка началась — по готовности нажмите на уведомление")
        } else {
            _updateState.value = UpdateUiState.Error("Для этого устройства нет APK в релизе")
        }
    }

    /** Called by the Activity when it goes to background (screen off / ACC off / other app). */
    fun onAppPaused() {
        leftForegroundAtMs = System.currentTimeMillis()
        wasPlayingWhenLeft = isActiveSourcePlaying.value
    }

    /** Called on Activity resume: after a real sleep (>20 s) re-initialise GPS/network/music. */
    fun onAppResumed() {
        container.networkMonitor.refresh()
        val awayMs = if (leftForegroundAtMs == 0L) 0L else System.currentTimeMillis() - leftForegroundAtMs
        if (awayMs < RESUME_AFTER_SLEEP_MS) return
        gpsTracker.startRealUpdates()
        container.trackCache.refresh()
        if (isOnline.value) {
            maybeRefreshWeather(carLocation.value, force = true)
            maybeRefreshSavedPlaceEtas(carLocation.value, force = true)
            val token = lastAppliedToken.orEmpty()
            if (token.isNotBlank() && authState.value !is AuthState.Authenticated) {
                connectYandexAndAutoStart(token, autoPlay = _settings.value.autoPlayMusicOnStart)
            }
        }
        if (wasPlayingWhenLeft && !userManuallyPausedOrSwitched &&
            _activeMediaSource.value == MediaSourceMode.YANDEX &&
            !playbackState.value.isPlaying
        ) {
            audioController.play()
        }
    }

    // ---------- QR Phone Setup Server ----------

    fun startPhoneSetupServer() {
        stopPhoneSetupServer()
        val server = PhoneSetupServer(
            scope = viewModelScope,
            getState = { buildPhoneSetupState() },
            applyPatch = { patch -> applyPhoneSetupPatch(patch) },
            searchPlaces = { q -> searchPlacesForPhone(q) },
            uploadSpeedcam = { bytes, name -> importSpeedcamBytes(bytes, name) },
            onClientActivity = { msg ->
                val curr = _phoneSetupState.value
                if (curr is PhoneSetupUiState.Running) {
                    _phoneSetupState.value = curr.copy(lastActivity = msg)
                }
            },
        )
        when (val res = server.start()) {
            is PhoneSetupServer.StartResult.Started -> {
                phoneSetupServer = server
                _phoneSetupState.value = PhoneSetupUiState.Running(
                    url = res.url,
                    ipLabel = res.ipLabel,
                )
            }
            is PhoneSetupServer.StartResult.Failed -> {
                _phoneSetupState.value = PhoneSetupUiState.NoNetwork(res.message)
            }
        }
    }

    fun stopPhoneSetupServer() {
        phoneSetupServer?.stop()
        phoneSetupServer = null
        _phoneSetupState.value = PhoneSetupUiState.Stopped
    }

    private fun buildPhoneSetupState(): PhoneSetupStateDto {
        val st = _settings.value
        val auth = authState.value
        val sc = speedcamInfo.value
        return PhoneSetupStateDto(
            version = BuildConfig.VERSION_NAME,
            hasYandexToken = st.yandexToken.isNotBlank(),
            yandexAccountName = (auth as? AuthState.Authenticated)?.displayName.orEmpty(),
            hasTomTomKey = st.tomtomApiKey.isNotBlank(),
            homeName = _homePlace.value?.name.orEmpty(),
            workName = _workPlace.value?.name.orEmpty(),
            speedcamSource = sc.sourceName,
            speedcamCount = sc.count,
            autoPlayMusicOnStart = st.autoPlayMusicOnStart,
            autoCacheTracks = st.autoCacheTracks,
            trackCacheLimitMb = st.trackCacheLimitMb,
            dayNightMode = st.dayNightMode.name,
            trafficLayerEnabled = st.trafficLayerEnabled,
            incidentsLayerEnabled = st.incidentsLayerEnabled,
            speedcamOverspeedThresholdKmh = st.speedcamOverspeedThresholdKmh,
            speedcamSoundEnabled = st.speedcamSoundEnabled,
            speedcamVoiceEnabled = st.speedcamVoiceEnabled,
            speedcamVoiceMarginKmh = st.speedcamVoiceMarginKmh,
            videoBookmarks = _videoBookmarks.value,
        )
    }

    private suspend fun searchPlacesForPhone(query: String): List<PlaceResultDto> {
        val loc = carLocation.value
        return container.routingClient.searchPlaces(
            query = query,
            biasLat = loc.latitude,
            biasLon = loc.longitude,
            boundedOnly = false,
        ).getOrElse { emptyList() }.map { p ->
            PlaceResultDto(name = p.name, subtitle = p.subtitle, lat = p.lat, lon = p.lon)
        }
    }

    private suspend fun applyPhoneSetupPatch(patch: PhoneSetupPatch): String {
        val applied = ArrayList<String>()
        if (patch.clearYandexToken) {
            setYandexToken("")
            applied.add("выход из Яндекса")
        } else if (!patch.yandexToken.isNullOrBlank()) {
            val clean = PhoneSetupLogic.extractYandexToken(patch.yandexToken)
            if (clean.isNotBlank()) {
                saveAndVerifyYandexToken(clean)
                applied.add("токен Яндекса")
            }
        }
        if (patch.clearTomTomKey) {
            clearTomTomKey()
            applied.add("удалён TomTom ключ")
        } else if (!patch.tomtomApiKey.isNullOrBlank()) {
            saveAndVerifyTomTomKey(patch.tomtomApiKey.trim())
            applied.add("TomTom ключ")
        }
        if (patch.clearHome) {
            _homePlace.value = null
            _homeEta.value = null
            container.preferences.setHomePlaceJson("")
            applied.add("сброшен Дом")
        } else if (patch.homePlace != null) {
            saveAsHome(patch.homePlace.name, patch.homePlace.subtitle, patch.homePlace.lat, patch.homePlace.lon)
            applied.add("Дом")
        }
        if (patch.clearWork) {
            _workPlace.value = null
            _workEta.value = null
            container.preferences.setWorkPlaceJson("")
            applied.add("сброшена Работа")
        } else if (patch.workPlace != null) {
            saveAsWork(patch.workPlace.name, patch.workPlace.subtitle, patch.workPlace.lat, patch.workPlace.lon)
            applied.add("Работа")
        }
        patch.autoPlayMusicOnStart?.let { setAutoPlayMusicOnStart(it) }
        patch.autoCacheTracks?.let { setAutoCacheTracks(it) }
        patch.trackCacheLimitMb?.let { setTrackCacheLimitMb(it) }
        patch.dayNightMode?.let { raw ->
            DayNightMode.entries.firstOrNull { it.name == raw }?.let { setDayNightMode(it) }
        }
        patch.trafficLayerEnabled?.let { setTrafficLayerEnabled(it) }
        patch.incidentsLayerEnabled?.let { setIncidentsLayerEnabled(it) }
        patch.speedcamOverspeedThresholdKmh?.let { setOverspeedThreshold(it.coerceIn(0, 40)) }
        patch.speedcamSoundEnabled?.let { setSpeedcamSoundEnabled(it) }
        patch.speedcamVoiceEnabled?.let { setSpeedcamVoiceEnabled(it) }
        patch.speedcamVoiceMarginKmh?.let { setSpeedcamVoiceMargin(it.coerceIn(0, 40)) }
        if (!patch.addVideoUrl.isNullOrBlank()) {
            if (addVideoBookmark(patch.addVideoTitle.orEmpty(), patch.addVideoUrl)) {
                applied.add("ссылка в «Видео»")
            }
        }
        if (!patch.removeVideoBookmarkId.isNullOrBlank()) {
            removeVideoBookmark(patch.removeVideoBookmarkId)
            applied.add("удалена ссылка из «Видео»")
        }

        val msg = if (applied.isNotEmpty()) {
            "Получено с телефона: ${applied.joinToString(", ")}"
        } else {
            "Настройки получены с телефона"
        }
        showToast(msg)
        return msg
    }

    private suspend fun importSpeedcamBytes(bytes: ByteArray, name: String): Result<String> {
        return container.speedcamRepository.importFromBytes(bytes, name).map { info ->
            container.speedcamAlertEngine.reset()
            container.preferences.setImportedSpeedcamName(info.sourceName)
            val msg = "Загружено камер: ${info.count} (${info.sourceName})"
            showToast(msg)
            msg
        }
    }

    // ---------- Fullscreen Video Theater ----------

    fun onVideoTheaterOpened() {
        resumeMusicAfterVideo = isActiveSourcePlaying.value && !userManuallyPausedOrSwitched
        if (isActiveSourcePlaying.value) {
            if (_activeMediaSource.value == MediaSourceMode.FM_RADIO) {
                container.fmRadioController.muteOrPause()
            } else {
                audioController.pause()
            }
        }
    }

    fun onVideoTheaterClosed() {
        if (resumeMusicAfterVideo && !userManuallyPausedOrSwitched) {
            if (_activeMediaSource.value == MediaSourceMode.FM_RADIO) {
                if (container.fmRadioController.state.value.isMuted) {
                    container.fmRadioController.togglePlayPause()
                }
            } else {
                audioController.play()
            }
        }
        resumeMusicAfterVideo = false
    }

    fun addVideoBookmark(rawTitle: String, rawUrl: String): Boolean {
        val normalized = VideoBookmarks.normalizeUrl(rawUrl)
        if (normalized == null) {
            showToast("Некорректная ссылка")
            return false
        }
        val title = rawTitle.trim().ifBlank { VideoBookmarks.titleFromUrl(normalized) }
        val custom = _videoBookmarks.value.filter { !it.isBuiltIn }
        if (custom.any { it.url.equals(normalized, ignoreCase = true) }) {
            showToast("Эта ссылка уже сохранена")
            return true
        }
        val updated = custom + VideoBookmark(
            id = "custom_${System.currentTimeMillis()}",
            title = title,
            url = normalized,
            isBuiltIn = false,
        )
        _videoBookmarks.value = VideoBookmarks.defaults + updated
        viewModelScope.launch {
            container.preferences.setCustomVideoBookmarksJson(VideoBookmarks.serializeCustom(updated))
            showToast("Добавлено в «Видео»: $title")
        }
        return true
    }

    fun removeVideoBookmark(id: String) {
        val updated = _videoBookmarks.value.filter { !it.isBuiltIn && it.id != id }
        _videoBookmarks.value = VideoBookmarks.defaults + updated
        viewModelScope.launch {
            container.preferences.setCustomVideoBookmarksJson(VideoBookmarks.serializeCustom(updated))
            showToast("Ссылка удалена")
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _statusToast.value = message
        toastJob = viewModelScope.launch {
            delay(3_200L)
            if (isActive && _statusToast.value == message) _statusToast.value = null
        }
    }

    override fun onCleared() {
        stopPhoneSetupServer()
        cancelPendingYandexReconnect()
        container.clockTicker.unregister()
        container.volumeController.unregister()
        container.fmRadioController.unregister()
        appRepository.unregister()
        gpsTracker.release()
        audioController.release()
        super.onCleared()
    }

    companion object {
        private const val MAX_LIKED_DOWNLOAD = 300
        private const val RESUME_AFTER_SLEEP_MS = 20_000L

        fun generateDemoCoverBitmap(accentArgb: Int, secondaryArgb: Int): Bitmap {
            val size = 128
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, size.toFloat(), size.toFloat(),
                    accentArgb, secondaryArgb, Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
            return bmp
        }
    }
}
