package com.rk3326.carlauncher.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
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
import com.rk3326.carlauncher.core.navigation.ActiveNavigationState
import com.rk3326.carlauncher.core.navigation.NavigationRoute
import com.rk3326.carlauncher.core.navigation.NavigationTracker
import com.rk3326.carlauncher.core.navigation.PickedMapPoint
import com.rk3326.carlauncher.core.navigation.PlaceSearchResult
import com.rk3326.carlauncher.core.navigation.RoutePreviewState
import com.rk3326.carlauncher.core.navigation.TomTomKeyState
import com.rk3326.carlauncher.core.speedcam.ActiveSpeedcamAlert
import com.rk3326.carlauncher.core.speedcam.DirectionType
import com.rk3326.carlauncher.core.speedcam.GeoMath
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.speedcam.SpeedcamDatasetInfo
import com.rk3326.carlauncher.core.speedcam.SpeedcamSoundEvent
import com.rk3326.carlauncher.core.speedcam.SpeedcamType
import com.rk3326.carlauncher.core.system.AppRepository
import com.rk3326.carlauncher.core.system.ClockState
import com.rk3326.carlauncher.core.system.InstalledApp
import com.rk3326.carlauncher.core.system.LauncherSettings
import com.rk3326.carlauncher.core.system.MapStylePref
import com.rk3326.carlauncher.core.system.VolumeState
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CarLauncherApp
    private val container = app.container

    val appRepository = AppRepository(app, viewModelScope)
    val gpsTracker = GpsLocationTracker(app, viewModelScope)
    private val imageLoader = ImageLoader(app)

    val audioController = AudioPlayerController(
        context = app,
        scope = viewModelScope,
        onNextRequested = { nextTrack(fromUser = true) },
        onPreviousRequested = { previousTrack() },
        onTrackEnded = { nextTrack(fromUser = false) },
    )

    val clockState: StateFlow<ClockState> = container.clockTicker.state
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

    private val _settings = MutableStateFlow(LauncherSettings())
    val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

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

    private var activeRoute: NavigationRoute? = null
    private var lastRerouteAttemptMs: Long = 0L
    private var lastSavedLocationLat: Double? = null
    private var lastSavedLocationLon: Double? = null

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
    private var lastAppliedToken: String? = null
    private var lastAppliedTomTomKey: String? = null

    init {
        container.clockTicker.register()
        container.volumeController.register()
        appRepository.register()
        gpsTracker.startRealUpdates()

        observeSettings()
        observeLocationAndSpeedcams()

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
            _isSettingsLoaded.value = true

            lastAppliedToken = initial.yandexToken
            if (initial.yandexToken.isNotBlank()) {
                val result = container.musicRepository.applyToken(initial.yandexToken)
                if (result is AuthState.Authenticated) {
                    loadMyWaveAndPlay(autoPlay = false)
                }
            }

            container.preferences.settingsFlow.collectLatest { updated ->
                _settings.value = updated
                _recentDestinations.value = parseRecentDestinations(updated.recentDestinationsSerialized)
                gpsTracker.setDemoRouteEnabled(updated.demoGpsEnabled)
                if (updated.tomtomApiKey != lastAppliedTomTomKey) {
                    lastAppliedTomTomKey = updated.tomtomApiKey
                    container.routingClient.setTomTomApiKey(updated.tomtomApiKey)
                    _tomtomKeyState.value = if (updated.tomtomApiKey.isBlank()) {
                        TomTomKeyState.NotConfigured
                    } else {
                        TomTomKeyState.Valid
                    }
                }
                if (updated.yandexToken != lastAppliedToken) {
                    lastAppliedToken = updated.yandexToken
                    if (updated.yandexToken.isBlank()) {
                        container.musicRepository.logout()
                        _queue.value = DemoMusicCatalog.tracks
                        loadTrackAtIndex(0, autoPlay = false)
                    } else {
                        val auth = container.musicRepository.applyToken(updated.yandexToken)
                        if (auth is AuthState.Authenticated) {
                            showToast("Вход выполнен: ${auth.displayName}")
                            loadMyWaveAndPlay(autoPlay = true)
                        } else if (auth is AuthState.Error) {
                            showToast("Ошибка входа: ${auth.message}")
                        }
                    }
                }
            }
        }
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

                    // Update active navigation guidance + Russian TTS voice prompts
                    val route = activeRoute
                    if (route != null) {
                        val eval = NavigationTracker.evaluate(
                            route = route,
                            carLat = loc.latitude,
                            carLon = loc.longitude,
                            isRerouting = _isRouting.value,
                        )
                        if (eval.state.hasArrived) {
                            activeRoute = null
                            _activeNavigation.value = null
                            gpsTracker.setDemoNavigationGeometry(null)
                            container.voiceNavigator.announceArrival()
                            showToast("Вы прибыли в пункт назначения")
                        } else {
                            _activeNavigation.value = eval.state
                            container.voiceNavigator.announceStepIfNeeded(
                                step = eval.state.nextStep,
                                distanceMeters = eval.state.distanceToNextStepMeters,
                                followingStep = eval.state.followingStep,
                                followingGapMeters = eval.state.distanceBetweenNextAndFollowingMeters,
                            )
                            val now = System.currentTimeMillis()
                            if (eval.isOffRoute && !_isRouting.value && now - lastRerouteAttemptMs > 10_000L) {
                                lastRerouteAttemptMs = now
                                buildRouteTo(
                                    lat = route.destLat,
                                    lon = route.destLon,
                                    label = route.destinationName,
                                    isReroute = true,
                                    headingDeg = if (loc.speedKmh >= 5) loc.bearingDeg else null,
                                )
                            }
                        }
                    }

                    if (testAlertJob?.isActive == true) return@collectLatest

                    val nearby = index.queryNearby(loc.latitude, loc.longitude, 2000.0)
                    _nearbyCameras.value = nearby.take(25)

                    val alert = container.speedcamAlertEngine.evaluate(
                        index = index,
                        carLat = loc.latitude,
                        carLon = loc.longitude,
                        carBearingDeg = if (loc.speedKmh >= 4) loc.bearingDeg.toDouble() else Double.NaN,
                        speedKmh = loc.speedKmh,
                        overspeedThresholdKmh = currentSettings.speedcamOverspeedThresholdKmh,
                        nowMs = System.currentTimeMillis(),
                    )
                    _activeAlert.value = alert
                    if (alert != null && alert.soundEvent != SpeedcamSoundEvent.NONE) {
                        container.speedcamSoundPlayer.play(alert.soundEvent, currentSettings.speedcamSoundEnabled)
                    }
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
            val resolved = container.routingClient.reverseGeocode(lat, lon)
            val finalLabel = resolved ?: fallback
            val current = _pickedPoint.value
            if (current != null && current.lat == lat && current.lon == lon) {
                _pickedPoint.value = current.copy(label = finalLabel)
            }
            val preview = _routePreview.value
            if (preview != null && preview.destLat == lat && preview.destLon == lon) {
                _routePreview.value = preview.copy(
                    destinationName = finalLabel,
                    destinationSubtitle = if (resolved != null) fallback else "",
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
        _activeNavigation.value = null
        _routePreview.value = null
        _pickedPoint.value = null
        _isRouting.value = false
        _isPreviewLoading.value = false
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

    private fun previewRoutesTo(lat: Double, lon: Double, label: String, subtitle: String) {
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
            ).fold(
                onSuccess = { routes ->
                    val current = _routePreview.value
                    if (current != null && current.destLat == lat && current.destLon == lon) {
                        _routePreview.value = current.copy(
                            routes = routes.map { it.copy(destinationName = current.destinationName) },
                            selectedIndex = 0,
                        )
                    }
                },
                onFailure = { err ->
                    val current = _routePreview.value
                    if (current != null && current.destLat == lat && current.destLon == lon) {
                        _routePreview.value = null
                        _pickedPoint.value = null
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
            ).fold(
                onSuccess = { routes ->
                    val route = routes.first()
                    activeRoute = route
                    val eval = NavigationTracker.evaluate(route, loc.latitude, loc.longitude, isRerouting = false)
                    _activeNavigation.value = eval.state
                    if (_settings.value.demoGpsEnabled) {
                        gpsTracker.setDemoNavigationGeometry(route.geometry)
                    }
                    if (isReroute) {
                        container.voiceNavigator.announceRerouted()
                    } else {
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

    fun togglePlayPause() = audioController.togglePlayPause()

    fun seekTo(positionMs: Long) = audioController.seekTo(positionMs)

    fun nextTrack(fromUser: Boolean) {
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
            } else {
                container.musicRepository.resolveStreamUrl(track).fold(
                    onSuccess = { url ->
                        if (_currentTrack.value?.id == track.id) {
                            audioController.playStream(
                                url = url,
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
                        }
                    },
                    onFailure = { err ->
                        showToast("Поток недоступен: ${err.message}")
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

    fun toggleTrafficLayer() {
        setTrafficLayerEnabled(!_settings.value.trafficLayerEnabled)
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
            showToast("Восстановлена встроенная демо-база камер")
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
            )
            container.speedcamSoundPlayer.play(
                SpeedcamSoundEvent.OVERSPEED_BEEP,
                enabled = _settings.value.speedcamSoundEnabled,
            )
            delay(5_000L)
            _activeAlert.value = null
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
        container.clockTicker.unregister()
        container.volumeController.unregister()
        appRepository.unregister()
        gpsTracker.release()
        audioController.release()
        super.onCleared()
    }

    companion object {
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
