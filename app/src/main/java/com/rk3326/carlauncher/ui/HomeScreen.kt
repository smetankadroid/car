package com.rk3326.carlauncher.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk3326.carlauncher.core.radio.MediaSourceMode
import com.rk3326.carlauncher.core.system.PermissionHelper
import com.rk3326.carlauncher.core.yandex.AuthState
import com.rk3326.carlauncher.core.yandex.MusicFeedSection
import com.rk3326.carlauncher.ui.components.KaraokeMusicCard
import com.rk3326.carlauncher.ui.components.LeftRail
import com.rk3326.carlauncher.ui.components.MapCard
import com.rk3326.carlauncher.ui.overlays.AppsSheet
import com.rk3326.carlauncher.ui.overlays.BrightnessPopup
import com.rk3326.carlauncher.ui.overlays.LibrarySheet
import com.rk3326.carlauncher.ui.overlays.OfflineMapsSheet
import com.rk3326.carlauncher.ui.overlays.PhoneSetupDialog
import com.rk3326.carlauncher.ui.overlays.VideoTheaterOverlay
import com.rk3326.carlauncher.ui.overlays.OnboardingWizard
import com.rk3326.carlauncher.ui.overlays.PlaceSearchSheet
import com.rk3326.carlauncher.ui.overlays.RadioDiagnosticsDialog
import com.rk3326.carlauncher.ui.overlays.SettingsDialog
import com.rk3326.carlauncher.ui.overlays.TOMTOM_DEV_PORTAL_URL
import com.rk3326.carlauncher.ui.overlays.WeatherPopup
import com.rk3326.carlauncher.ui.theme.CarColors

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onPickSpeedcamFile: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val effectiveMapStyle by viewModel.effectiveMapStyle.collectAsStateWithLifecycle()
    val solarTimes by viewModel.solarTimes.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val isWeatherLoading by viewModel.isWeatherLoading.collectAsStateWithLifecycle()
    val isSettingsLoaded by viewModel.isSettingsLoaded.collectAsStateWithLifecycle()
    val tomtomKeyState by viewModel.tomtomKeyState.collectAsStateWithLifecycle()
    val brightnessLevel by viewModel.brightnessLevel.collectAsStateWithLifecycle()
    val dimOverlayAlpha by viewModel.dimOverlayAlpha.collectAsStateWithLifecycle()
    val mcuDimEnabled by viewModel.mcuDimEnabled.collectAsStateWithLifecycle()

    val activeMediaSource by viewModel.activeMediaSource.collectAsStateWithLifecycle()
    val activeIsPlaying by viewModel.isActiveSourcePlaying.collectAsStateWithLifecycle()
    val fmRadioState by viewModel.fmRadioState.collectAsStateWithLifecycle()
    val capturedRadioBroadcasts by viewModel.capturedRadioBroadcasts.collectAsStateWithLifecycle()
    val customRadioMapping by viewModel.customRadioMapping.collectAsStateWithLifecycle()

    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedTrackIds.collectAsStateWithLifecycle()
    val lyricsDoc by viewModel.lyricsDoc.collectAsStateWithLifecycle()
    val isLyricsLoading by viewModel.isLyricsLoading.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()

    val carLocation by viewModel.carLocation.collectAsStateWithLifecycle()
    val nearbyCameras by viewModel.nearbyCameras.collectAsStateWithLifecycle()
    val activeAlert by viewModel.activeAlert.collectAsStateWithLifecycle()
    val speedcamInfo by viewModel.speedcamInfo.collectAsStateWithLifecycle()
    val currentRoadSpeedLimitKmh by viewModel.currentRoadSpeedLimitKmh.collectAsStateWithLifecycle()
    val currentStreetName by viewModel.currentStreetName.collectAsStateWithLifecycle()
    val offlineRegions by viewModel.offlineRegions.collectAsStateWithLifecycle()

    val pickedPoint by viewModel.pickedPoint.collectAsStateWithLifecycle()
    val routePreview by viewModel.routePreview.collectAsStateWithLifecycle()
    val isPreviewLoading by viewModel.isPreviewLoading.collectAsStateWithLifecycle()
    val activeNavigation by viewModel.activeNavigation.collectAsStateWithLifecycle()
    val isVoiceMuted by viewModel.isVoiceMuted.collectAsStateWithLifecycle()
    val navCameraPulse by viewModel.navCameraPulse.collectAsStateWithLifecycle()
    val overviewPulse by viewModel.overviewPulse.collectAsStateWithLifecycle()
    val recenterPulse by viewModel.recenterPulse.collectAsStateWithLifecycle()
    val placeResults by viewModel.placeResults.collectAsStateWithLifecycle()
    val recentDestinations by viewModel.recentDestinations.collectAsStateWithLifecycle()
    val homePlace by viewModel.homePlace.collectAsStateWithLifecycle()
    val workPlace by viewModel.workPlace.collectAsStateWithLifecycle()
    val homeEta by viewModel.homeEta.collectAsStateWithLifecycle()
    val workEta by viewModel.workEta.collectAsStateWithLifecycle()
    val favoritePlaces by viewModel.favoritePlaces.collectAsStateWithLifecycle()
    val isSearchingPlaces by viewModel.isSearchingPlaces.collectAsStateWithLifecycle()

    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val permTick by viewModel.permissionRefreshTick.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val trackCacheStats by viewModel.trackCacheStats.collectAsStateWithLifecycle()
    val likedDownloadProgress by viewModel.likedDownloadProgress.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val phoneSetupState by viewModel.phoneSetupState.collectAsStateWithLifecycle()
    val videoBookmarks by viewModel.videoBookmarks.collectAsStateWithLifecycle()

    val isLiked = remember(currentTrack?.id, likedIds) {
        currentTrack?.id?.let { it in likedIds } ?: false
    }
    val hasLocationPermission = remember(permTick) {
        PermissionHelper.hasLocationPermission(context)
    }
    val hasNotificationPermission = remember(permTick) {
        PermissionHelper.hasNotificationPermission(context)
    }
    val hasWriteSettings = remember(permTick) {
        PermissionHelper.hasWriteSettingsPermission(context)
    }
    val isDefaultHome = remember(permTick) {
        PermissionHelper.isDefaultHomeLauncher(context)
    }

    var showBrightness by remember { mutableStateOf(false) }
    var showWeather by remember { mutableStateOf(false) }
    var showApps by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf(false) }
    var libraryInitialSection by remember { mutableStateOf(MusicFeedSection.MY_WAVE) }
    var showSettings by remember { mutableStateOf(false) }
    var showPhoneSetup by remember { mutableStateOf(false) }
    var showVideo by remember { mutableStateOf(false) }
    var showRadioDiagnostics by remember { mutableStateOf(false) }
    var showPlaceSearch by remember { mutableStateOf(false) }
    var searchForWaypoint by remember { mutableStateOf(false) }
    var showOfflineMaps by remember { mutableStateOf(false) }
    var forceShowOnboarding by remember { mutableStateOf(false) }

    val showOnboarding = isSettingsLoaded && (!settings.onboardingCompleted || forceShowOnboarding)
    val isFmMode = activeMediaSource == MediaSourceMode.FM_RADIO

    BackHandler(
        enabled = !showOnboarding && (
            showBrightness || showWeather || showApps || showLibrary ||
                showSettings || showPhoneSetup || showVideo || showRadioDiagnostics || showPlaceSearch || showOfflineMaps
            ),
    ) {
        when {
            showRadioDiagnostics -> showRadioDiagnostics = false
            showPhoneSetup -> showPhoneSetup = false
            showVideo -> {
                showVideo = false
                viewModel.onVideoTheaterClosed()
            }
            showOfflineMaps -> showOfflineMaps = false
            showSettings -> showSettings = false
            showPlaceSearch -> {
                showPlaceSearch = false
                searchForWaypoint = false
            }
            showLibrary -> showLibrary = false
            showApps -> showApps = false
            showWeather -> showWeather = false
            showBrightness -> showBrightness = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CarColors.RootBackground),
    ) {
        val isPhoneCompact = maxWidth < 1000.dp
        val outerPad = if (maxHeight < 500.dp) 8.dp else 10.dp
        val gap = if (isPhoneCompact) 8.dp else 10.dp

        val railWeight = if (isPhoneCompact) 0.082f else 0.068f
        val mapWeight = if (isPhoneCompact) 0.538f else 0.542f
        val musicWeight = if (isPhoneCompact) 0.380f else 0.390f

        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(outerPad),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            LeftRail(
                clockFlow = viewModel.clockState,
                weather = weather,
                brightnessLevel = brightnessLevel,
                isPlaying = activeIsPlaying,
                isLiked = isLiked,
                isFmMode = isFmMode,
                onOpenWeather = { showWeather = true },
                onPrevious = { viewModel.previousTrack() },
                onPlayPause = { viewModel.togglePlayPause() },
                onNext = { viewModel.nextTrack(fromUser = true) },
                onToggleLike = { viewModel.toggleLikeCurrent() },
                onOpenStockRadio = { viewModel.openStockRadioApp() },
                onOpenVideo = {
                    showVideo = true
                    viewModel.onVideoTheaterOpened()
                },
                onOpenBrightness = { showBrightness = true },
                onOpenApps = { showApps = true },
                modifier = Modifier.weight(railWeight),
            )

            MapCard(
                carLocation = carLocation,
                hasLocationPermission = hasLocationPermission,
                nearbyCameras = nearbyCameras,
                activeAlert = activeAlert,
                roadSpeedLimitKmh = currentRoadSpeedLimitKmh,
                overspeedThresholdKmh = settings.speedcamOverspeedThresholdKmh,
                pickedPoint = pickedPoint,
                routePreview = routePreview,
                isPreviewLoading = isPreviewLoading,
                activeNavigation = activeNavigation,
                isVoiceMuted = isVoiceMuted,
                navCameraPulse = navCameraPulse,
                overviewPulse = overviewPulse,
                recenterPulse = recenterPulse,
                tomtomApiKey = settings.tomtomApiKey,
                trafficEnabled = settings.trafficLayerEnabled,
                incidentsEnabled = settings.incidentsLayerEnabled,
                mapStyle = effectiveMapStyle,
                homePlace = homePlace,
                workPlace = workPlace,
                homeEta = homeEta,
                workEta = workEta,
                currentStreetName = currentStreetName,
                favoritePlaces = favoritePlaces,
                onRequestLocationPermission = onRequestLocationPermission,
                onMapTap = { lat, lon -> viewModel.onMapTapped(lat, lon) },
                onViewportChanged = { bounds -> viewModel.onMapViewportChanged(bounds) },
                onSelectPreviewRoute = { idx -> viewModel.selectPreviewRoute(idx) },
                onConfirmStartNavigation = { viewModel.confirmStartNavigation() },
                onDismissRoutePreview = { viewModel.dismissRoutePreview() },
                onCancelNavigation = { viewModel.cancelNavigation() },
                onToggleVoiceMute = { viewModel.toggleVoiceMute() },
                onRequestOverview = { viewModel.requestRouteOverview() },
                onToggleTraffic = { viewModel.toggleTrafficLayer() },
                onOpenSearch = {
                    searchForWaypoint = false
                    showPlaceSearch = true
                },
                onAddWaypointClick = {
                    searchForWaypoint = true
                    showPlaceSearch = true
                },
                onRemovePreviewWaypoint = { id -> viewModel.removeWaypointFromPreview(id) },
                onRemoveNextActiveWaypoint = { viewModel.removeNextWaypointFromActiveNavigation() },
                onNavigateSavedPlace = { place -> viewModel.navigateToSavedPlace(place) },
                onSavePreviewAsHome = {
                    routePreview?.let {
                        viewModel.saveAsHome(it.destinationName, it.destinationSubtitle, it.destLat, it.destLon)
                    }
                },
                onSavePreviewAsWork = {
                    routePreview?.let {
                        viewModel.saveAsWork(it.destinationName, it.destinationSubtitle, it.destLat, it.destLon)
                    }
                },
                onTogglePreviewFavorite = {
                    routePreview?.let {
                        viewModel.toggleFavorite(it.destinationName, it.destinationSubtitle, it.destLat, it.destLon)
                    }
                },
                modifier = Modifier
                    .weight(mapWeight)
                    .fillMaxHeight(),
            )

            KaraokeMusicCard(
                track = currentTrack,
                playbackStateFlow = viewModel.playbackState,
                lyricsDoc = lyricsDoc,
                isLyricsLoading = isLyricsLoading,
                karaokeEnabled = settings.karaokeEnabled,
                isDemoMode = authState is AuthState.DemoMode,
                activeSource = activeMediaSource,
                fmState = fmRadioState,
                onSelectSource = { mode -> viewModel.selectMediaSource(mode) },
                onFmPrev = { viewModel.fmPreviousStation() },
                onFmNext = { viewModel.fmNextStation() },
                onOpenStockRadio = { viewModel.openStockRadioApp() },
                onOpenRadioDiagnostics = {
                    showRadioDiagnostics = true
                },
                onOpenLibrary = {
                    libraryInitialSection = if (isOnline) MusicFeedSection.MY_WAVE else MusicFeedSection.OFFLINE
                    if (isOnline) {
                        viewModel.refreshLikedTracks()
                        viewModel.refreshPlaylists()
                    }
                    showLibrary = true
                },
                onToggleKaraoke = { viewModel.toggleKaraokeEnabled() },
                onSeek = { pos -> viewModel.seekTo(pos) },
                modifier = Modifier
                    .weight(musicWeight)
                    .fillMaxHeight(),
            )
        }

        if (showBrightness) {
            BrightnessPopup(
                brightnessLevel = brightnessLevel,
                mcuDimEnabled = mcuDimEnabled,
                hasWriteSettings = hasWriteSettings,
                onChangeBrightness = { level ->
                    viewModel.setBrightness(level, activity?.window)
                },
                onToggleMcuDim = { enabled ->
                    viewModel.setMcuDimEnabled(enabled, activity?.window)
                },
                onOpenWriteSettings = { PermissionHelper.openWriteSettings(context) },
                onDismiss = { showBrightness = false },
            )
        }

        if (showWeather) {
            WeatherPopup(
                weather = weather,
                solarTimes = solarTimes,
                dayNightMode = settings.dayNightMode,
                isLoading = isWeatherLoading,
                onRefresh = { viewModel.refreshWeatherNow() },
                onDismiss = { showWeather = false },
            )
        }

        if (showPlaceSearch) {
            PlaceSearchSheet(
                results = placeResults,
                recentDestinations = recentDestinations,
                homePlace = homePlace,
                workPlace = workPlace,
                homeEta = homeEta,
                workEta = workEta,
                favorites = favoritePlaces,
                carLat = carLocation.latitude,
                carLon = carLocation.longitude,
                isSearching = isSearchingPlaces,
                showBackButton = settings.fullscreenImmersive,
                initialAddWaypointMode = searchForWaypoint,
                onSearch = { query, bounded -> viewModel.searchPlaces(query, bounded) },
                onSelectPlace = { place ->
                    showPlaceSearch = false
                    searchForWaypoint = false
                    viewModel.selectSearchResult(place)
                },
                onAddWaypoint = { place ->
                    showPlaceSearch = false
                    searchForWaypoint = false
                    if (activeNavigation != null) {
                        viewModel.addWaypointToActiveNavigation(place)
                    } else {
                        viewModel.addWaypointToPreview(place)
                    }
                },
                onNavigateSaved = { place ->
                    showPlaceSearch = false
                    searchForWaypoint = false
                    viewModel.navigateToSavedPlace(place)
                },
                onSetHome = { place -> viewModel.saveAsHome(place.name, place.subtitle, place.lat, place.lon) },
                onSetWork = { place -> viewModel.saveAsWork(place.name, place.subtitle, place.lat, place.lon) },
                onSaveCurrentAsHome = { viewModel.saveCurrentLocationAs(isHome = true) },
                onSaveCurrentAsWork = { viewModel.saveCurrentLocationAs(isHome = false) },
                onToggleFavorite = { place -> viewModel.toggleFavorite(place.name, place.subtitle, place.lat, place.lon) },
                onRemoveFavorite = { id -> viewModel.removeFavorite(id) },
                onDismiss = {
                    showPlaceSearch = false
                    searchForWaypoint = false
                },
            )
        }

        if (showApps) {
            AppsSheet(
                apps = apps,
                showBackButton = settings.fullscreenImmersive,
                loadIcon = { app -> viewModel.appRepository.loadIcon(app) },
                onLaunchApp = { app ->
                    val ok = viewModel.appRepository.launchApp(app)
                    if (ok) showApps = false else viewModel.showToast("Не удалось открыть ${app.label}")
                },
                onOpenSettings = {
                    showApps = false
                    showSettings = true
                },
                onDismiss = { showApps = false },
            )
        }

        if (showLibrary) {
            LibrarySheet(
                viewModel = viewModel,
                showBackButton = settings.fullscreenImmersive,
                initialSection = libraryInitialSection,
                onOpenSettings = {
                    showLibrary = false
                    showSettings = true
                },
                onDismiss = { showLibrary = false },
            )
        }

        if (showSettings) {
            SettingsDialog(
                settings = settings,
                apps = apps,
                solarTimes = solarTimes,
                fmState = fmRadioState,
                authState = authState,
                tomtomKeyState = tomtomKeyState,
                speedcamInfo = speedcamInfo,
                offlineRegionsCount = offlineRegions.count { it.isComplete },
                trackCacheStats = trackCacheStats,
                likedDownloadProgress = likedDownloadProgress,
                updateState = updateState,
                showBackButton = settings.fullscreenImmersive,
                hasLocationPermission = hasLocationPermission,
                hasNotificationPermission = hasNotificationPermission,
                hasWriteSettings = hasWriteSettings,
                isDefaultHome = isDefaultHome,
                onOpenPhoneSetup = {
                    showSettings = false
                    showPhoneSetup = true
                },
                onSaveToken = { token -> viewModel.saveAndVerifyYandexToken(token) },
                onLogoutYandex = { viewModel.setYandexToken("") },
                onToggleAutoPlayMusic = { enabled -> viewModel.setAutoPlayMusicOnStart(enabled) },
                onSaveAndVerifyTomTomKey = { key -> viewModel.saveAndVerifyTomTomKey(key) },
                onClearTomTomKey = { viewModel.clearTomTomKey() },
                onToggleTrafficLayer = { enabled -> viewModel.setTrafficLayerEnabled(enabled) },
                onToggleIncidentsLayer = { enabled -> viewModel.setIncidentsLayerEnabled(enabled) },
                onOpenTomTomPortal = { PermissionHelper.openExternalUrl(context, TOMTOM_DEV_PORTAL_URL) },
                onReopenOnboarding = {
                    showSettings = false
                    forceShowOnboarding = true
                },
                onPickSpeedcamFile = onPickSpeedcamFile,
                onResetSpeedcamDemo = { viewModel.resetSpeedcamToDemo() },
                onTestSpeedcamAlert = {
                    viewModel.triggerTestSpeedcamAlert()
                    showSettings = false
                },
                onChangeThreshold = { viewModel.setOverspeedThreshold(it) },
                onToggleSpeedcamSound = { viewModel.setSpeedcamSoundEnabled(it) },
                onToggleSpeedcamVoice = { viewModel.setSpeedcamVoiceEnabled(it) },
                onChangeVoiceMargin = { viewModel.setSpeedcamVoiceMargin(it) },
                onToggleDemoGps = { viewModel.setDemoGpsEnabled(it) },
                onToggleFullscreen = { viewModel.setFullscreen(it) },
                onToggleMcuDim = { viewModel.setMcuDimEnabled(it, activity?.window) },
                onChangeDayNightMode = { viewModel.setDayNightMode(it) },
                onToggleAutoBrightnessSolar = { viewModel.setAutoBrightnessSolar(it) },
                onSelectStockRadioPackage = { pkg -> viewModel.setStockRadioPackage(pkg) },
                onOpenRadioDiagnostics = {
                    showRadioDiagnostics = true
                },
                onOpenOfflineMaps = {
                    showSettings = false
                    showOfflineMaps = true
                },
                onOpenOfflineSongs = {
                    showSettings = false
                    libraryInitialSection = MusicFeedSection.OFFLINE
                    showLibrary = true
                },
                onToggleAutoCacheTracks = { viewModel.setAutoCacheTracks(it) },
                onChangeTrackCacheLimitMb = { viewModel.setTrackCacheLimitMb(it) },
                onDownloadLikedTracks = { viewModel.downloadLikedTracks() },
                onClearTrackCache = { viewModel.clearTrackCache() },
                onCheckForUpdates = { viewModel.checkForUpdates() },
                onDownloadUpdate = { viewModel.downloadUpdate() },
                onRequestLocationPermission = onRequestLocationPermission,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenWriteSettings = { PermissionHelper.openWriteSettings(context) },
                onOpenHomeSettings = { PermissionHelper.openHomeLauncherSettings(context) },
                onDismiss = { showSettings = false },
            )
        }

        if (showVideo) {
            VideoTheaterOverlay(
                bookmarks = videoBookmarks,
                onAddBookmark = { title, url -> viewModel.addVideoBookmark(title, url) },
                onRemoveBookmark = { id -> viewModel.removeVideoBookmark(id) },
                onOpenPhoneSetup = {
                    showPhoneSetup = true
                },
                onShowToast = { msg -> viewModel.showToast(msg) },
                onDismiss = {
                    showVideo = false
                    viewModel.onVideoTheaterClosed()
                },
            )
        }

        if (showPhoneSetup) {
            PhoneSetupDialog(
                state = phoneSetupState,
                showBackButton = settings.fullscreenImmersive,
                onStartServer = { viewModel.startPhoneSetupServer() },
                onStopServer = { viewModel.stopPhoneSetupServer() },
                onDismiss = { showPhoneSetup = false },
            )
        }

        if (showRadioDiagnostics) {
            RadioDiagnosticsDialog(
                fmState = fmRadioState,
                capturedEvents = capturedRadioBroadcasts,
                customMapping = customRadioMapping,
                showBackButton = settings.fullscreenImmersive,
                onOpenStockRadio = { viewModel.openStockRadioApp() },
                onSimulateTestBroadcast = { viewModel.simulateTestRadioBroadcast() },
                onClearEvents = { viewModel.clearCapturedRadioBroadcasts() },
                onSaveCustomMapping = { mapping -> viewModel.saveCustomRadioMapping(mapping) },
                onCopyToast = { viewModel.showToast("Лог скопирован в буфер") },
                onDismiss = { showRadioDiagnostics = false },
            )
        }

        if (showOfflineMaps) {
            OfflineMapsSheet(
                regions = offlineRegions,
                currentMapStyle = effectiveMapStyle,
                carLat = carLocation.latitude,
                carLon = carLocation.longitude,
                showBackButton = settings.fullscreenImmersive,
                onApplyStyle = { viewModel.setMapStyle(it) },
                onDownloadAroundMe = { isDay -> viewModel.downloadOfflineAroundMe(isDay) },
                onDownloadPreset = { preset, isDay -> viewModel.downloadOfflinePreset(preset, isDay) },
                onDeleteRegion = { id -> viewModel.deleteOfflineRegion(id) },
                onRefreshRegions = { viewModel.refreshOfflineRegions() },
                onClearCache = { viewModel.clearOfflineAmbientCache() },
                onDismiss = { showOfflineMaps = false },
            )
        }

        if (showOnboarding) {
            OnboardingWizard(
                initialTomTomKey = settings.tomtomApiKey,
                tomtomKeyState = tomtomKeyState,
                initialYandexToken = settings.yandexToken,
                yandexAuthState = authState,
                hasLocationPermission = hasLocationPermission,
                hasNotificationPermission = hasNotificationPermission,
                hasWriteSettings = hasWriteSettings,
                isDefaultHome = isDefaultHome,
                onRequestLocationPermission = onRequestLocationPermission,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenWriteSettings = { PermissionHelper.openWriteSettings(context) },
                onOpenHomeSettings = { PermissionHelper.openHomeLauncherSettings(context) },
                onOpenTomTomPortal = { PermissionHelper.openExternalUrl(context, TOMTOM_DEV_PORTAL_URL) },
                onSaveAndVerifyTomTomKey = { key -> viewModel.saveAndVerifyTomTomKey(key) },
                onSaveAndVerifyYandexToken = { token -> viewModel.saveAndVerifyYandexToken(token) },
                onComplete = {
                    forceShowOnboarding = false
                    viewModel.completeOnboarding()
                },
            )
        }

        AnimatedVisibility(
            visible = !isOnline,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xD91A1F29))
                    .border(1.dp, Color(0x66FFB74D), RoundedCornerShape(18.dp))
                    .clickable {
                        libraryInitialSection = MusicFeedSection.OFFLINE
                        showLibrary = true
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Офлайн • Офлайн песни (${trackCacheStats.tracksCount})",
                    color = Color(0xFFFFD180),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        AnimatedVisibility(
            visible = !statusToast.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xF01C2636))
                    .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = statusToast.orEmpty(),
                    color = CarColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (dimOverlayAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimOverlayAlpha)),
            )
        }
    }
}
