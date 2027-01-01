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
import androidx.compose.foundation.layout.Column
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
 * zero GPS badge): multi-route preview with selectable alternatives, lower-third guidance camera,
 * road snapping, top maneuver + "Затем" lookahead, bottom compact trip bar, speed badge & speedcams.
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
                mapController.setNavigationActive(false)
            }
            else -> {
                mapController.updateRoutes(primaryRoute = null, alternativeRoutes = emptyList(), destination = null)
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
            mapController.fitRoutesOverview(preview.routes, carLocation)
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
                active != null -> mapController.fitRoutesOverview(listOf(active.route), effectiveCarLocation)
                preview != null && preview.routes.isNotEmpty() -> {
                    mapController.fitRoutesOverview(preview.routes, carLocation)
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

    Box(modifier = modifier.background(CarColors.RootBackground)) {
        AndroidView(
            factory = { mapController.mapView },
            modifier = Modifier.fillMaxSize(),
        )

        SurfaceCornerMask(
            maskColor = CarColors.RootBackground,
            borderColor = CarColors.SurfaceBorder,
            cornerRadiusDp = 28f,
            modifier = Modifier.fillMaxSize(),
        )

        // Top-left Speed badge + Road Speed Limit Sign
        val displayedSpeedLimit = roadSpeedLimitKmh ?: activeAlert?.camera?.speedLimitKmh?.takeIf { it > 0 }
        val isOverspeed = activeAlert?.isOverspeed == true ||
            (displayedSpeedLimit != null && carLocation.speedKmh > displayedSpeedLimit + overspeedThresholdKmh)
        val speedBg = if (isOverspeed) CarColors.OverspeedContainer else Color(0xEB0D1119)
        val speedBorder = if (isOverspeed) CarColors.OverspeedRed else CarColors.SurfaceBorder
        val speedTextColor = if (isOverspeed) Color(0xFFFFB4B4) else CarColors.TextPrimary

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(speedBg)
                    .border(1.5.dp, speedBorder, RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = carLocation.speedKmh.toString(),
                    color = speedTextColor,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
                Text(
                    text = "км/ч",
                    color = if (isOverspeed) CarColors.OverspeedRed else CarColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            if (displayedSpeedLimit != null) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(5.dp, Color(0xFFD92B2B), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = displayedSpeedLimit.toString(),
                        color = Color(0xFF111116),
                        fontSize = if (displayedSpeedLimit >= 100) 17.sp else 21.sp,
                        fontWeight = FontWeight.Black,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                    )
                }
            }
        }

        // Top-center Active Maneuver Card + "Затем" lookahead pill (Yandex Navigator layout)
        AnimatedVisibility(
            visible = activeNavigation != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = 14.dp,
                    start = if (displayedSpeedLimit != null) 162.dp else 98.dp,
                    end = if (activeAlert != null) 196.dp else 14.dp,
                ),
        ) {
            activeNavigation?.let { nav ->
                ManeuverHeaderCard(nav = nav)
            }
        }

        // Top-end Speedcam Alert Banner
        AnimatedVisibility(
            visible = activeAlert != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp),
        ) {
            activeAlert?.let { alert ->
                SpeedcamAlertBanner(alert = alert)
            }
        }

        // Bottom-left "Куда?" search pill + Home/Work quick chips
        AnimatedVisibility(
            visible = routePreview == null && activeNavigation == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, end = 72.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xEE0D131F))
                        .border(1.dp, trackColors.accent.copy(alpha = 0.48f), RoundedCornerShape(24.dp))
                        .clickable(onClick = onOpenSearch)
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Поиск адреса",
                        tint = trackColors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Куда?",
                        color = CarColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (homePlace != null) {
                    QuickSavedChip(
                        icon = Icons.Rounded.Home,
                        label = "Дом",
                        tint = trackColors.accent,
                        onClick = { onNavigateSavedPlace(homePlace) },
                    )
                }

                if (workPlace != null) {
                    QuickSavedChip(
                        icon = Icons.Rounded.Work,
                        label = "Работа",
                        tint = trackColors.accent,
                        onClick = { onNavigateSavedPlace(workPlace) },
                    )
                }

                if (!hasLocationPermission) {
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xE82A1618))
                            .border(1.dp, CarColors.OverspeedRed.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                            .clickable(onClick = onRequestLocationPermission)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOff,
                            contentDescription = null,
                            tint = Color(0xFFFFB4B4),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Включить геолокацию",
                            color = Color(0xFFFFD6D6),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Bottom-center Multi-Route Preview Card
        AnimatedVisibility(
            visible = routePreview != null && activeNavigation == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 14.dp, end = 72.dp, bottom = 14.dp),
        ) {
            routePreview?.let { preview ->
                val isPreviewFavorite = favoritePlaces.any {
                    abs(it.lat - preview.destLat) < 0.0005 && abs(it.lon - preview.destLon) < 0.0005
                }
                RoutePreviewCard(
                    preview = preview,
                    isLoading = isPreviewLoading,
                    isFavorite = isPreviewFavorite,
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
                .padding(start = 14.dp, end = 72.dp, bottom = 14.dp),
        ) {
            activeNavigation?.let { nav ->
                ActiveTripBar(
                    nav = nav,
                    isVoiceMuted = isVoiceMuted,
                    onToggleMute = onToggleVoiceMute,
                    onOverview = onRequestOverview,
                    onStop = onCancelNavigation,
                )
            }
        }

        // Right-bottom crisp map controls: traffic (TomTom), +, -, follow mode, recenter
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (tomtomApiKey.isNotBlank()) {
                MapControlButton(
                    icon = Icons.Rounded.Traffic,
                    contentDescription = "Пробки",
                    tint = if (trafficEnabled) CarColors.SuccessGreen else CarColors.TextMuted,
                    onClick = onToggleTraffic,
                )
            }
            MapControlButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Приблизить",
                onClick = { mapController.zoomIn() },
            )
            MapControlButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "Отдалить",
                onClick = { mapController.zoomOut() },
            )
            MapControlButton(
                icon = if (followMode == CameraFollowMode.COURSE_UP) Icons.Rounded.Navigation else Icons.Rounded.Explore,
                contentDescription = if (followMode == CameraFollowMode.COURSE_UP) "Курс сверху" else "Север сверху",
                tint = if (followMode == CameraFollowMode.COURSE_UP) trackColors.accent else CarColors.TextPrimary,
                onClick = { followMode = mapController.toggleFollowMode() },
            )
            MapControlButton(
                icon = Icons.Rounded.MyLocation,
                contentDescription = "Центрировать на авто",
                tint = if (isCentered) trackColors.accent else CarColors.WarningAmber,
                onClick = { mapController.recenter() },
            )
        }
    }
}

@Composable
private fun ManeuverHeaderCard(nav: ActiveNavigationState) {
    val trackColors = LocalTrackColors.current
    val step = nav.nextStep
    val icon = maneuverIcon(step?.maneuver ?: ManeuverType.STRAIGHT)
    val following = nav.followingStep?.takeIf {
        it.maneuver != ManeuverType.ARRIVE && it.maneuver != ManeuverType.DEPART
    }

    Column(horizontalAlignment = Alignment.Start) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF50B1626))
                .border(1.2.dp, trackColors.accent.copy(alpha = 0.52f), RoundedCornerShape(22.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(trackColors.accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = trackColors.accent,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = formatDistance(nav.distanceToNextStepMeters),
                        color = Color.White,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                    )
                    Text(
                        text = if (nav.isRerouting) "Перестроение…" else (step?.instructionRu ?: "Прямо"),
                        color = CarColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!step?.roadName.isNullOrBlank()) {
                    Text(
                        text = step!!.roadName,
                        color = CarColors.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (following != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xE80D1522))
                    .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(14.dp))
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "Затем",
                    color = CarColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Icon(
                    imageVector = maneuverIcon(following.maneuver),
                    contentDescription = null,
                    tint = CarColors.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = following.instructionRu,
                    color = CarColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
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
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xEE0D131F))
            .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = CarColors.TextPrimary,
            fontSize = 14.sp,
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
    onSelectRoute: (Int) -> Unit,
    onSaveAsHome: () -> Unit,
    onSaveAsWork: () -> Unit,
    onToggleFavorite: () -> Unit,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xF50E1420))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x28FF4D4F)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Place,
                    contentDescription = null,
                    tint = CarColors.OverspeedRed,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preview.destinationName,
                    color = CarColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (preview.destinationSubtitle.isNotBlank()) {
                    Text(
                        text = preview.destinationSubtitle,
                        color = CarColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0x16FFFFFF))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    tint = CarColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (isLoading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = trackColors.accent,
                )
                Text(
                    text = "Подбор маршрутов…",
                    color = CarColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        } else if (preview.routes.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                preview.routes.forEachIndexed { idx, route ->
                    val selected = idx == preview.selectedIndex
                    RouteOptionChip(
                        route = route,
                        selected = selected,
                        label = if (idx == 0) "Быстрый" else "Вариант ${idx + 1}",
                        onClick = { onSelectRoute(idx) },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SavePreviewChip(
                icon = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                label = if (isFavorite) "В избранном" else "Избранное",
                tint = if (isFavorite) CarColors.WarningAmber else CarColors.TextSecondary,
                active = isFavorite,
                onClick = onToggleFavorite,
            )
            SavePreviewChip(
                icon = Icons.Rounded.Home,
                label = "Дом",
                tint = trackColors.accent,
                active = false,
                onClick = onSaveAsHome,
            )
            SavePreviewChip(
                icon = Icons.Rounded.Work,
                label = "Работа",
                tint = trackColors.accent,
                active = false,
                onClick = onSaveAsWork,
            )
        }

        Button(
            onClick = onStart,
            enabled = preview.selectedRoute != null && !isLoading,
            colors = ButtonDefaults.buttonColors(
                containerColor = trackColors.accent,
                contentColor = trackColors.onAccent,
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Navigation,
                contentDescription = null,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Поехать", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun SavePreviewChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    active: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (active) tint.copy(alpha = 0.16f) else Color(0x12FFFFFF)
    val border = if (active) tint.copy(alpha = 0.6f) else Color(0x1CFFFFFF)
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = if (active) Color.White else CarColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun RouteOptionChip(
    route: NavigationRoute,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val minutes = (route.totalDurationSeconds / 60.0).toInt().coerceAtLeast(1)
    val bg = if (selected) trackColors.accent.copy(alpha = 0.20f) else Color(0x12FFFFFF)
    val border = if (selected) trackColors.accent else Color(0x1CFFFFFF)

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.2.dp, border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "$minutes мин",
                color = if (selected) Color.White else CarColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            Text(
                text = formatDistance(route.totalDistanceMeters.toInt()),
                color = if (selected) trackColors.accent else CarColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                color = if (selected) trackColors.accent else CarColors.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
            )
            if (route.trafficDelaySeconds >= 60) {
                val delayMin = route.trafficDelaySeconds / 60
                val delayColor = if (delayMin >= 10) CarColors.OverspeedRed else CarColors.WarningAmber
                Text(
                    text = "+$delayMin мин пробки",
                    color = delayColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ActiveTripBar(
    nav: ActiveNavigationState,
    isVoiceMuted: Boolean,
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xF50C1422))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "$etaMin мин",
                    color = trackColors.accent,
                    fontSize = 20.sp,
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
                            .clip(RoundedCornerShape(8.dp))
                            .background(delayColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = "${formatDistance(nav.remainingDistanceMeters)} • $etaClock",
                color = CarColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0x16FFFFFF))
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isVoiceMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Голосовые подсказки",
                    tint = if (isVoiceMuted) CarColors.TextMuted else trackColors.accent,
                    modifier = Modifier.size(21.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0x16FFFFFF))
                    .clickable(onClick = onOverview),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Route,
                    contentDescription = "Обзор маршрута",
                    tint = CarColors.TextPrimary,
                    modifier = Modifier.size(21.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0x30FF4D4F))
                    .clickable(onClick = onStop),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Завершить маршрут",
                    tint = Color(0xFFFF8F8F),
                    modifier = Modifier.size(22.dp),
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
private fun SpeedcamAlertBanner(alert: ActiveSpeedcamAlert) {
    val bgColor = if (alert.isOverspeed) Color(0xF2521216) else Color(0xF00D1119)
    val borderColor = if (alert.isOverspeed) CarColors.OverspeedRed else CarColors.WarningAmber

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(26.dp))
            .background(bgColor)
            .border(2.dp, borderColor, RoundedCornerShape(26.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(6.dp, Color(0xFFE53935), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (alert.camera.speedLimitKmh > 0) alert.camera.speedLimitKmh.toString() else "!",
                color = Color(0xFF141418),
                fontSize = if (alert.camera.speedLimitKmh >= 100) 16.sp else 20.sp,
                fontWeight = FontWeight.Black,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = "${alert.distanceMeters} м",
                color = if (alert.isOverspeed) Color(0xFFFFCCCC) else CarColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = if (alert.isOverspeed) {
                    "Превышение +${alert.excessKmh}"
                } else {
                    alert.camera.type.labelRu
                },
                color = if (alert.isOverspeed) CarColors.OverspeedRed else CarColors.TextSecondary,
                fontSize = 12.sp,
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
    onClick: () -> Unit,
    tint: Color = CarColors.TextPrimary,
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Color(0xEB0D1119))
            .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(15.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp),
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
