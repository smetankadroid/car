package com.rk3326.carlauncher.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rk3326.carlauncher.core.map.CameraFollowMode
import com.rk3326.carlauncher.core.map.CarLocation
import com.rk3326.carlauncher.core.map.MapLibreMapController
import com.rk3326.carlauncher.core.navigation.ActiveNavigationState
import com.rk3326.carlauncher.core.navigation.ManeuverType
import com.rk3326.carlauncher.core.navigation.NavigationRoute
import com.rk3326.carlauncher.core.navigation.PickedMapPoint
import com.rk3326.carlauncher.core.navigation.RoutePoint
import com.rk3326.carlauncher.core.navigation.RoutePreviewState
import com.rk3326.carlauncher.core.navigation.SavedPlace
import com.rk3326.carlauncher.core.speedcam.ActiveSpeedcamAlert
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.system.MapStylePref
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Center-left main card:
 * Built-in 2D turn-by-turn navigator on MapLibre SurfaceView (zero external navigator handoff,
 * zero GPS badge): multi-route preview with selectable on-map badges, lower-third guidance camera,
 * road snapping, clean single-bar maneuver banner, compact trip bar, speed badge & speedcams.
 */
@Composable
fun MapCard(
    carLocation: CarLocation,
    hasLocationPermission: Boolean,
    nearbyCameras: List<Speedcam>,
    activeAlert: ActiveSpeedcamAlert?,
    roadSpeedLimitKmh: Int?,
    overspeedThresholdKmh: Int,
    pickedPoint: PickedMapPoint?,
    routePreview: RoutePreviewState?,
    isPreviewLoading: Boolean,
    activeNavigation: ActiveNavigationState?,
    isVoiceMuted: Boolean,
    navCameraPulse: Int,
    overviewPulse: Int,
    recenterPulse: Int,
    tomtomApiKey: String,
    trafficEnabled: Boolean,
    incidentsEnabled: Boolean,
    mapStyle: MapStylePref,
    homePlace: SavedPlace?,
    workPlace: SavedPlace?,
    favoritePlaces: List<SavedPlace>,
    onRequestLocationPermission: () -> Unit,
    onMapTap: (Double, Double) -> Unit,
    onSelectPreviewRoute: (Int) -> Unit,
    onConfirmStartNavigation: () -> Unit,
    onDismissRoutePreview: () -> Unit,
    onCancelNavigation: () -> Unit,
    onToggleVoiceMute: () -> Unit,
    onRequestOverview: () -> Unit,
    onToggleTraffic: () -> Unit,
    onOpenSearch: () -> Unit,
    onNavigateSavedPlace: (SavedPlace) -> Unit,
    onSavePreviewAsHome: () -> Unit,
    onSavePreviewAsWork: () -> Unit,
    onTogglePreviewFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val trackColors = LocalTrackColors.current

    var followMode by remember { mutableStateOf(CameraFollowMode.COURSE_UP) }
    var isCentered by remember { mutableStateOf(true) }

    val mapController = remember {
        MapLibreMapController(
            context = context,
            initialStyle = mapStyle,
            onFollowStateChanged = { mode, centered ->
                followMode = mode
                isCentered = centered
            },
            onMapTap = onMapTap,
            onMapLongPress = onMapTap,
            onPreviewRouteTapped = onSelectPreviewRoute,
        )
    }

    val effectiveCarLocation = remember(carLocation, activeNavigation) {
        if (activeNavigation != null && activeNavigation.snappedLat != 0.0) {
            carLocation.copy(
                latitude = activeNavigation.snappedLat,
                longitude = activeNavigation.snappedLon,
                bearingDeg = activeNavigation.snappedBearingDeg ?: carLocation.bearingDeg,
            )
        } else {
            carLocation
        }
    }

    LaunchedEffect(mapStyle) {
        mapController.setMapStyle(mapStyle)
    }

    LaunchedEffect(tomtomApiKey, trafficEnabled, incidentsEnabled) {
        mapController.setTrafficOverlay(tomtomApiKey, trafficEnabled, incidentsEnabled)
    }

    LaunchedEffect(effectiveCarLocation) {
        mapController.updateCarLocation(effectiveCarLocation, animate = true)
    }

    LaunchedEffect(nearbyCameras) {
        mapController.updateVisibleSpeedcams(nearbyCameras)
    }

    LaunchedEffect(activeNavigation, routePreview) {
        when {
            activeNavigation != null -> {
                val primary = activeNavigation.remainingGeometry.ifEmpty { activeNavigation.route.geometry }
                val dest = RoutePoint(activeNavigation.route.destLat, activeNavigation.route.destLon)
                mapController.updateRoutes(
                    primaryRoute = primary,
                    alternativeRoutes = emptyList(),
                    destination = dest,
                )
                mapController.updatePreviewRouteBadges(emptyList(), 0)
                mapController.setNavigationActive(true)
            }
            routePreview != null -> {
                val selected = routePreview.selectedRoute
                val alternatives = routePreview.routes.filterIndexed { idx, _ ->
                    idx != routePreview.selectedIndex
                }.map { it.geometry }
                mapController.updateRoutes(
                    primaryRoute = selected?.geometry,
                    alternativeRoutes = alternatives,
                    destination = RoutePoint(routePreview.destLat, routePreview.destLon),
                )
                mapController.updatePreviewRouteBadges(routePreview.routes, routePreview.selectedIndex)
                mapController.setNavigationActive(false)
            }
            else -> {
                mapController.updateRoutes(primaryRoute = null, alternativeRoutes = emptyList(), destination = null)
                mapController.updatePreviewRouteBadges(emptyList(), 0)
                mapController.setNavigationActive(false)
            }
        }
    }

    LaunchedEffect(pickedPoint) {
        mapController.updatePickedPoint(pickedPoint)
    }

    LaunchedEffect(routePreview?.destLat, routePreview?.destLon, routePreview?.routes?.size) {
        val preview = routePreview
        if (preview != null && preview.routes.isNotEmpty() && activeNavigation == null) {
            mapController.fitRoutesOverview(preview.routes, carLocation, isPreview = true)
        }
    }

    LaunchedEffect(navCameraPulse) {
        if (navCameraPulse > 0) {
            mapController.enterNavigationCamera()
        }
    }

    LaunchedEffect(recenterPulse) {
        if (recenterPulse > 0) {
            mapController.recenter()
        }
    }

    LaunchedEffect(overviewPulse) {
        if (overviewPulse > 0) {
            val active = activeNavigation
            val preview = routePreview
            when {
                active != null -> mapController.fitRoutesOverview(listOf(active.route), effectiveCarLocation, isPreview = false)
                preview != null && preview.routes.isNotEmpty() -> {
                    mapController.fitRoutesOverview(preview.routes, carLocation, isPreview = true)
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapController) {
        val mapView = mapController.mapView
        // Sync immediately when attached mid-lifecycle (fixes blank map before next resume)
        val currentState = lifecycleOwner.lifecycle.currentState
        if (currentState.isAtLeast(Lifecycle.State.STARTED)) {
            mapView.onStart()
        }
        if (currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    BoxWithConstraints(modifier = modifier.background(CarColors.RootBackground)) {
        val compact = maxHeight < 480.dp
        val hudPad = if (compact) 10.dp else 12.dp
        val ctrlEndReserve = if (compact) 56.dp else 62.dp

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { mapController.mapView },
                modifier = Modifier.fillMaxSize(),
            )

            SurfaceCornerMask(
                maskColor = CarColors.RootBackground,
                borderColor = CarColors.SurfaceBorder,
                cornerRadiusDp = if (compact) 24f else 28f,
                modifier = Modifier.fillMaxSize(),
            )

            // Single non-overlapping Top HUD Row
            val effectiveLimit = activeAlert?.camera?.speedLimitKmh?.takeIf { it > 0 } ?: roadSpeedLimitKmh
            val isOverspeed = activeAlert?.isOverspeed == true ||
                (effectiveLimit != null && carLocation.speedKmh > effectiveLimit + overspeedThresholdKmh)
            // Show road limit sign ONLY when speedcam banner is absent so limit is never duplicated!
            val showRoadLimitSign = roadSpeedLimitKmh != null && activeAlert == null
            val speedBg = if (isOverspeed) CarColors.OverspeedContainer else Color(0xEB0D1119)
            val speedBorder = if (isOverspeed) CarColors.OverspeedRed else CarColors.SurfaceBorder
            val speedTextColor = if (isOverspeed) Color(0xFFFFB4B4) else CarColors.TextPrimary

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(hudPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(if (compact) 16.dp else 18.dp))
                            .background(speedBg)
                            .border(1.5.dp, speedBorder, RoundedCornerShape(if (compact) 16.dp else 18.dp))
                            .padding(
                                horizontal = if (compact) 11.dp else 13.dp,
                                vertical = if (compact) 5.dp else 6.dp,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = carLocation.speedKmh.toString(),
                            color = speedTextColor,
                            fontSize = if (compact) 26.sp else 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                        Text(
                            text = "км/ч",
                            color = if (isOverspeed) CarColors.OverspeedRed else CarColors.TextSecondary,
                            fontSize = if (compact) 10.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }

                    if (showRoadLimitSign) {
                        val limit = roadSpeedLimitKmh!!
                        val signSize = if (compact) 38.dp else 44.dp
                        Box(
                            modifier = Modifier
                                .size(signSize)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(3.5.dp, Color(0xFFD92B2B), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = limit.toString(),
                                color = Color(0xFF111116),
                                fontSize = if (limit >= 100) {
                                    if (compact) 13.sp else 15.sp
                                } else {
                                    if (compact) 15.sp else 17.sp
                                },
                                fontWeight = FontWeight.Black,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = activeNavigation != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        activeNavigation?.let { nav ->
                            ManeuverHeaderCard(nav = nav, compact = compact)
                        }
                    }
                }

                AnimatedVisibility(
                    visible = activeAlert != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    activeAlert?.let { alert ->
                        SpeedcamAlertBanner(alert = alert, compact = compact)
                    }
                }
            }

            // Bottom-left "Куда?" search pill + Home/Work quick chips
            AnimatedVisibility(
                visible = routePreview == null && activeNavigation == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = hudPad, end = ctrlEndReserve, bottom = hudPad),
            ) {
                val chipH = if (compact) 36.dp else 40.dp
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .height(chipH)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xEE0D131F))
                            .border(1.dp, trackColors.accent.copy(alpha = 0.48f), RoundedCornerShape(18.dp))
                            .clickable(onClick = onOpenSearch)
                            .padding(horizontal = if (compact) 12.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Поиск адреса",
                            tint = trackColors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Куда?",
                            color = CarColors.TextPrimary,
                            fontSize = if (compact) 13.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }

                    if (homePlace != null) {
                        QuickSavedChip(
                            icon = Icons.Rounded.Home,
                            label = "Дом",
                            tint = trackColors.accent,
                            compact = compact,
                            onClick = { onNavigateSavedPlace(homePlace) },
                        )
                    }

                    if (workPlace != null) {
                        QuickSavedChip(
                            icon = Icons.Rounded.Work,
                            label = "Работа",
                            tint = trackColors.accent,
                            compact = compact,
                            onClick = { onNavigateSavedPlace(workPlace) },
                        )
                    }

                    if (!hasLocationPermission) {
                        Row(
                            modifier = Modifier
                                .height(chipH)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xE82A1618))
                                .border(1.dp, CarColors.OverspeedRed.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                .clickable(onClick = onRequestLocationPermission)
                                .padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOff,
                                contentDescription = null,
                                tint = Color(0xFFFFB4B4),
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Включить геолокацию",
                                color = Color(0xFFFFD6D6),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Bottom-center Ultra-Compact 2-row Multi-Route Preview Card
            AnimatedVisibility(
                visible = routePreview != null && activeNavigation == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(hudPad),
            ) {
                routePreview?.let { preview ->
                    val isPreviewFavorite = favoritePlaces.any {
                        abs(it.lat - preview.destLat) < 0.0005 && abs(it.lon - preview.destLon) < 0.0005
                    }
                    RoutePreviewCard(
                        preview = preview,
                        isLoading = isPreviewLoading,
                        isFavorite = isPreviewFavorite,
                        compact = compact,
                        onSelectRoute = onSelectPreviewRoute,
                        onSaveAsHome = onSavePreviewAsHome,
                        onSaveAsWork = onSavePreviewAsWork,
                        onToggleFavorite = onTogglePreviewFavorite,
                        onStart = onConfirmStartNavigation,
                        onDismiss = onDismissRoutePreview,
                    )
                }
            }

            // Bottom-center Compact Trip Bar during active navigation
            AnimatedVisibility(
                visible = activeNavigation != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = hudPad, end = ctrlEndReserve, bottom = hudPad),
            ) {
                activeNavigation?.let { nav ->
                    ActiveTripBar(
                        nav = nav,
                        isVoiceMuted = isVoiceMuted,
                        compact = compact,
                        onToggleMute = onToggleVoiceMute,
                        onOverview = onRequestOverview,
                        onStop = onCancelNavigation,
                    )
                }
            }

            // Right-bottom crisp map controls (hidden during route preview so map stays unobstructed)
            AnimatedVisibility(
                visible = routePreview == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(hudPad),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    // Always visible: live Yandex traffic works in Russia/CIS with zero API key!
                    MapControlButton(
                        icon = Icons.Rounded.Traffic,
                        contentDescription = "Пробки",
                        compact = compact,
                        tint = if (trafficEnabled) CarColors.SuccessGreen else CarColors.TextMuted,
                        onClick = onToggleTraffic,
                    )
                    MapControlButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Приблизить",
                        compact = compact,
                        onClick = { mapController.zoomIn() },
                    )
                    MapControlButton(
                        icon = Icons.Rounded.Remove,
                        contentDescription = "Отдалить",
                        compact = compact,
                        onClick = { mapController.zoomOut() },
                    )
                    MapControlButton(
                        icon = if (followMode == CameraFollowMode.COURSE_UP) Icons.Rounded.Navigation else Icons.Rounded.Explore,
                        contentDescription = if (followMode == CameraFollowMode.COURSE_UP) "Курс сверху" else "Север сверху",
                        compact = compact,
                        tint = if (followMode == CameraFollowMode.COURSE_UP) trackColors.accent else CarColors.TextPrimary,
                        onClick = { followMode = mapController.toggleFollowMode() },
                    )
                    MapControlButton(
                        icon = Icons.Rounded.MyLocation,
                        contentDescription = "Центрировать на авто",
                        compact = compact,
                        tint = if (isCentered) trackColors.accent else CarColors.WarningAmber,
                        onClick = { mapController.recenter() },
                    )
                }
            }
        }
    }
}

@Composable
private fun ManeuverHeaderCard(
    nav: ActiveNavigationState,
    compact: Boolean,
) {
    val trackColors = LocalTrackColors.current
    val step = nav.nextStep
    val icon = maneuverIcon(step?.maneuver ?: ManeuverType.STRAIGHT)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compact) 16.dp else 18.dp))
            .background(Color(0xF50B1626))
            .border(1.dp, trackColors.accent.copy(alpha = 0.48f), RoundedCornerShape(if (compact) 16.dp else 18.dp))
            .padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (compact) 7.dp else 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 36.dp else 40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(trackColors.accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = trackColors.accent,
                modifier = Modifier.size(if (compact) 22.dp else 24.dp),
            )
        }
        Spacer(modifier = Modifier.width(if (compact) 8.dp else 10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = formatDistance(nav.distanceToNextStepMeters),
                    color = Color.White,
                    fontSize = if (compact) 18.sp else 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
                Text(
                    text = if (nav.isRerouting) "Перестроение…" else (step?.instructionRu ?: "Прямо"),
                    color = CarColors.TextPrimary,
                    fontSize = if (compact) 13.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!step?.roadName.isNullOrBlank()) {
                Text(
                    text = step!!.roadName,
                    color = CarColors.TextSecondary,
                    fontSize = if (compact) 11.sp else 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QuickSavedChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    compact: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(if (compact) 36.dp else 40.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xEE0D131F))
            .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = CarColors.TextPrimary,
            fontSize = if (compact) 12.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun RoutePreviewCard(
    preview: RoutePreviewState,
    isLoading: Boolean,
    isFavorite: Boolean,
    compact: Boolean,
    onSelectRoute: (Int) -> Unit,
    onSaveAsHome: () -> Unit,
    onSaveAsWork: () -> Unit,
    onToggleFavorite: () -> Unit,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val selectedMin = preview.selectedRoute?.let {
        (it.totalDurationSeconds / 60.0).toInt().coerceAtLeast(1)
    } ?: 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xF20D1320))
            .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(18.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Row 1: destination title + compact icon actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Place,
                contentDescription = null,
                tint = CarColors.OverspeedRed,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = preview.destinationName,
                color = CarColors.TextPrimary,
                fontSize = if (compact) 13.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            PreviewMiniIconButton(
                icon = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = "Избранное",
                tint = if (isFavorite) CarColors.WarningAmber else CarColors.TextSecondary,
                bg = if (isFavorite) CarColors.WarningAmber.copy(alpha = 0.16f) else Color(0x14FFFFFF),
                onClick = onToggleFavorite,
            )
            PreviewMiniIconButton(
                icon = Icons.Rounded.Home,
                contentDescription = "Сохранить как Дом",
                tint = trackColors.accent,
                bg = Color(0x14FFFFFF),
                onClick = onSaveAsHome,
            )
            PreviewMiniIconButton(
                icon = Icons.Rounded.Work,
                contentDescription = "Сохранить как Работа",
                tint = trackColors.accent,
                bg = Color(0x14FFFFFF),
                onClick = onSaveAsWork,
            )
            PreviewMiniIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Закрыть",
                tint = CarColors.TextSecondary,
                bg = Color(0x1CFFFFFF),
                onClick = onDismiss,
            )
        }

        // Row 2: scrollable route options + compact "Поехать" button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isLoading) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = trackColors.accent,
                    )
                    Text(
                        text = "Подбор маршрутов…",
                        color = CarColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    preview.routes.forEachIndexed { idx, route ->
                        val selected = idx == preview.selectedIndex
                        val routeMin = (route.totalDurationSeconds / 60.0).toInt().coerceAtLeast(1)
                        val diffMin = if (!selected && selectedMin > 0) routeMin - selectedMin else null
                        RouteOptionChip(
                            route = route,
                            selected = selected,
                            diffMinutes = diffMin,
                            onClick = { onSelectRoute(idx) },
                        )
                    }
                }
            }

            Button(
                onClick = onStart,
                enabled = preview.selectedRoute != null && !isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = trackColors.accent,
                    contentColor = trackColors.onAccent,
                ),
                shape = RoundedCornerShape(13.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(if (compact) 38.dp else 42.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text("Поехать", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PreviewMiniIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun RouteOptionChip(
    route: NavigationRoute,
    selected: Boolean,
    diffMinutes: Int?,
    onClick: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val minutes = (route.totalDurationSeconds / 60.0).toInt().coerceAtLeast(1)
    val bg = if (selected) trackColors.accent.copy(alpha = 0.22f) else Color(0x14FFFFFF)
    val border = if (selected) trackColors.accent else Color(0x289DB2CE)
    val dotColor = if (selected) Color(0xFF2EB8FF) else Color(0xFF9DB2CE)

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.2.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = "$minutes мин",
            color = if (selected) Color.White else CarColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        if (diffMinutes != null && diffMinutes != 0) {
            val diffColor = if (diffMinutes > 0) CarColors.WarningAmber else CarColors.SuccessGreen
            val diffLabel = if (diffMinutes > 0) "+$diffMinutes" else "$diffMinutes"
            Text(
                text = diffLabel,
                color = diffColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
        Text(
            text = formatDistance(route.totalDistanceMeters.toInt()),
            color = if (selected) trackColors.accent else CarColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        if (route.trafficDelaySeconds >= 60) {
            val delayMin = route.trafficDelaySeconds / 60
            val delayColor = if (delayMin >= 10) CarColors.OverspeedRed else CarColors.WarningAmber
            Text(
                text = "+${delayMin}м",
                color = delayColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(delayColor.copy(alpha = 0.16f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun ActiveTripBar(
    nav: ActiveNavigationState,
    isVoiceMuted: Boolean,
    compact: Boolean,
    onToggleMute: () -> Unit,
    onOverview: () -> Unit,
    onStop: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val etaMin = (nav.remainingDurationSeconds / 60).coerceAtLeast(1)
    val etaClock = remember(nav.remainingDurationSeconds) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        fmt.format(Date(System.currentTimeMillis() + nav.remainingDurationSeconds * 1000L))
    }
    val actionSize = if (compact) 34.dp else 38.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xF50C1422))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = "$etaMin мин",
                    color = trackColors.accent,
                    fontSize = if (compact) 17.sp else 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
                if (nav.route.trafficDelaySeconds >= 60) {
                    val delayMin = nav.route.trafficDelaySeconds / 60
                    val delayColor = if (delayMin >= 10) CarColors.OverspeedRed else CarColors.WarningAmber
                    Text(
                        text = "+$delayMin мин пробки",
                        color = delayColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(delayColor.copy(alpha = 0.16f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Text(
                text = "${formatDistance(nav.remainingDistanceMeters)} • $etaClock",
                color = CarColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(actionSize)
                    .clip(CircleShape)
                    .background(Color(0x16FFFFFF))
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isVoiceMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Голосовые подсказки",
                    tint = if (isVoiceMuted) CarColors.TextMuted else trackColors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(actionSize)
                    .clip(CircleShape)
                    .background(Color(0x16FFFFFF))
                    .clickable(onClick = onOverview),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Route,
                    contentDescription = "Обзор маршрута",
                    tint = CarColors.TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(actionSize)
                    .clip(CircleShape)
                    .background(Color(0x30FF4D4F))
                    .clickable(onClick = onStop),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Завершить маршрут",
                    tint = Color(0xFFFF8F8F),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun maneuverIcon(type: ManeuverType): ImageVector = when (type) {
    ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> Icons.Rounded.TurnLeft
    ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> Icons.Rounded.TurnRight
    ManeuverType.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    ManeuverType.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    ManeuverType.UTURN -> Icons.Rounded.UTurnLeft
    ManeuverType.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
    ManeuverType.ARRIVE -> Icons.Rounded.Flag
    else -> Icons.Rounded.Straight
}

private fun formatDistance(meters: Int): String {
    return if (meters >= 1000) {
        String.format(Locale.US, "%.1f км", meters / 1000.0).replace('.', ',')
    } else {
        "$meters м"
    }
}

@Composable
private fun SpeedcamAlertBanner(
    alert: ActiveSpeedcamAlert,
    compact: Boolean,
) {
    val bgColor = if (alert.isOverspeed) Color(0xF2521216) else Color(0xF00D1119)
    val borderColor = if (alert.isOverspeed) CarColors.OverspeedRed else CarColors.WarningAmber
    val signSize = if (compact) 38.dp else 44.dp

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(if (compact) 18.dp else 20.dp))
            .background(bgColor)
            .border(1.5.dp, borderColor, RoundedCornerShape(if (compact) 18.dp else 20.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(signSize)
                .clip(CircleShape)
                .background(Color.White)
                .border(4.dp, Color(0xFFE53935), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (alert.camera.speedLimitKmh > 0) alert.camera.speedLimitKmh.toString() else "!",
                color = Color(0xFF141418),
                fontSize = if (alert.camera.speedLimitKmh >= 100) {
                    if (compact) 13.sp else 15.sp
                } else {
                    if (compact) 15.sp else 17.sp
                },
                fontWeight = FontWeight.Black,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = "${alert.distanceMeters} м",
                color = if (alert.isOverspeed) Color(0xFFFFCCCC) else CarColors.TextPrimary,
                fontSize = if (compact) 17.sp else 19.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            Text(
                text = if (alert.isOverspeed) {
                    "Превышение +${alert.excessKmh}"
                } else {
                    alert.camera.type.labelRu
                },
                color = if (alert.isOverspeed) CarColors.OverspeedRed else CarColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MapControlButton(
    icon: ImageVector,
    contentDescription: String,
    compact: Boolean,
    onClick: () -> Unit,
    tint: Color = CarColors.TextPrimary,
) {
    Box(
        modifier = Modifier
            .size(if (compact) 36.dp else 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xEB0D1119))
            .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(if (compact) 18.dp else 20.dp),
        )
    }
}

@Composable
private fun SurfaceCornerMask(
    maskColor: Color,
    borderColor: Color,
    cornerRadiusDp: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val r = cornerRadiusDp * density
        val w = size.width
        val h = size.height

        val tl = Path().apply {
            moveTo(0f, 0f)
            lineTo(r, 0f)
            quadraticTo(0f, 0f, 0f, r)
            close()
        }
        val tr = Path().apply {
            moveTo(w, 0f)
            lineTo(w - r, 0f)
            quadraticTo(w, 0f, w, r)
            close()
        }
        val bl = Path().apply {
            moveTo(0f, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            close()
        }
        val br = Path().apply {
            moveTo(w, h)
            lineTo(w - r, h)
            quadraticTo(w, h, w, h - r)
            close()
        }

        drawPath(tl, maskColor)
        drawPath(tr, maskColor)
        drawPath(bl, maskColor)
        drawPath(br, maskColor)

        val stroke = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
        drawRoundRect(
            color = borderColor,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            style = stroke,
        )
    }
}
