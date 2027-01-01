package com.rk3326.carlauncher.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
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
import com.rk3326.carlauncher.core.navigation.PickedMapPoint
import com.rk3326.carlauncher.core.speedcam.ActiveSpeedcamAlert
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.system.MapStylePref
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Center-left main card:
 * 2D MapLibre SurfaceView with sleek "Куда?" search pill, full-width destination preview card
 * (with real reverse-geocoded address + Yandex Navigator handoff), non-truncated navigation banner
 * with Russian TTS voice toggle, speed badge, and speedcam alerts.
 */
@Composable
fun MapCard(
    carLocation: CarLocation,
    hasGpsFix: Boolean,
    hasLocationPermission: Boolean,
    nearbyCameras: List<Speedcam>,
    activeAlert: ActiveSpeedcamAlert?,
    pickedPoint: PickedMapPoint?,
    activeNavigation: ActiveNavigationState?,
    isRouting: Boolean,
    isVoiceMuted: Boolean,
    navCameraPulse: Int,
    mapStyle: MapStylePref,
    onRequestLocationPermission: () -> Unit,
    onMapTap: (Double, Double) -> Unit,
    onStartNavigation: (Double, Double, String) -> Unit,
    onDismissPickedPoint: () -> Unit,
    onCancelNavigation: () -> Unit,
    onToggleVoiceMute: () -> Unit,
    onOpenSearch: () -> Unit,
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

    LaunchedEffect(mapStyle) {
        mapController.setMapStyle(mapStyle)
    }

    LaunchedEffect(carLocation) {
        mapController.updateCarLocation(carLocation, animate = true)
    }

    LaunchedEffect(nearbyCameras) {
        mapController.updateVisibleSpeedcams(nearbyCameras)
    }

    LaunchedEffect(activeNavigation?.route) {
        mapController.updateRoute(activeNavigation?.route)
    }

    LaunchedEffect(pickedPoint) {
        mapController.updatePickedPoint(pickedPoint)
    }

    LaunchedEffect(navCameraPulse) {
        if (navCameraPulse > 0) {
            mapController.enterNavigationCamera()
        }
    }

    DisposableEffect(lifecycleOwner, mapController) {
        val mapView = mapController.mapView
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

        // Top-left Speed badge
        val isOverspeed = activeAlert?.isOverspeed == true
        val speedBg = if (isOverspeed) CarColors.OverspeedContainer else Color(0xEB0D1119)
        val speedBorder = if (isOverspeed) CarColors.OverspeedRed else CarColors.SurfaceBorder
        val speedTextColor = if (isOverspeed) Color(0xFFFFB4B4) else CarColors.TextPrimary

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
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

        // Top-center Active Turn-by-Turn Navigation Banner (non-truncated two-section card)
        AnimatedVisibility(
            visible = activeNavigation != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = 14.dp,
                    start = 98.dp,
                    end = if (activeAlert != null) 196.dp else 14.dp,
                ),
        ) {
            activeNavigation?.let { nav ->
                NavigationBanner(
                    nav = nav,
                    isVoiceMuted = isVoiceMuted,
                    onToggleMute = onToggleVoiceMute,
                    onOpenYandexNav = {
                        openExternalNavigator(
                            context = context,
                            lat = nav.route.destLat,
                            lon = nav.route.destLon,
                            label = nav.route.destinationName,
                        )
                    },
                    onCancel = onCancelNavigation,
                )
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

        // Bottom-left "Куда?" search pill + compact GPS dot (hidden during destination preview)
        AnimatedVisibility(
            visible = pickedPoint == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .height(46.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xEE0D131F))
                        .border(1.dp, trackColors.accent.copy(alpha = 0.42f), RoundedCornerShape(24.dp))
                        .clickable(onClick = onOpenSearch)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Поиск адреса",
                        tint = trackColors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Куда?",
                        color = CarColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                // Minimal GPS status dot pill (no noisy "134 м"!)
                val dotColor = when {
                    carLocation.isDemo -> CarColors.WarningAmber
                    hasGpsFix -> CarColors.SuccessGreen
                    else -> CarColors.TextMuted
                }
                val gpsLabel = when {
                    carLocation.isDemo -> "ДЕМО"
                    !hasLocationPermission -> "Нет GPS"
                    else -> "GPS"
                }
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xD80D1119))
                        .then(
                            if (!hasLocationPermission) {
                                Modifier.clickable(onClick = onRequestLocationPermission)
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = gpsLabel,
                        color = CarColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Full-width bottom Destination Preview Card (fixes cramped "Поехать" pill!)
        AnimatedVisibility(
            visible = pickedPoint != null && activeNavigation == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 14.dp, end = 72.dp, bottom = 14.dp),
        ) {
            pickedPoint?.let { point ->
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
                                text = point.label,
                                color = CarColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = String.format(Locale.US, "%.5f, %.5f", point.lat, point.lon),
                                color = CarColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0x16FFFFFF))
                                .clickable(onClick = onDismissPickedPoint),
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onStartNavigation(point.lat, point.lon, point.label) },
                            enabled = !isRouting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = trackColors.accent,
                                contentColor = trackColors.onAccent,
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(46.dp),
                        ) {
                            if (isRouting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = trackColors.onAccent,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Navigation,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Поехать", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x1AFFFFFF))
                                .clickable {
                                    openExternalNavigator(context, point.lat, point.lon, point.label)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = CarColors.TextPrimary,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Я.Навигатор",
                                color = CarColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Right-bottom crisp map controls: +, -, follow mode, recenter
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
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
private fun NavigationBanner(
    nav: ActiveNavigationState,
    isVoiceMuted: Boolean,
    onToggleMute: () -> Unit,
    onOpenYandexNav: () -> Unit,
    onCancel: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val step = nav.nextStep
    val icon = maneuverIcon(step?.maneuver ?: ManeuverType.STRAIGHT)
    val etaMin = (nav.remainingDurationSeconds / 60).coerceAtLeast(1)
    val etaClock = remember(nav.remainingDurationSeconds) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        fmt.format(Date(System.currentTimeMillis() + nav.remainingDurationSeconds * 1000L))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xF50C1624))
            .border(1.dp, trackColors.accent.copy(alpha = 0.48f), RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Maneuver box
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(trackColors.accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = trackColors.accent,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))

        // Next turn + street name
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDistance(nav.distanceToNextStepMeters),
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (nav.isRerouting) "Перестроение…" else (step?.instructionRu ?: "Прямо"),
                    color = CarColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!step?.roadName.isNullOrBlank()) {
                Text(
                    text = step!!.roadName,
                    color = CarColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Dedicated non-truncated ETA pill
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x18FFFFFF))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "$etaMin мин",
                color = trackColors.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            Text(
                text = "${formatDistance(nav.remainingDistanceMeters)} • $etaClock",
                color = CarColors.TextSecondary,
                fontSize = 10.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .size(34.dp)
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
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0x16FFFFFF))
                .clickable(onClick = onOpenYandexNav),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Открыть в Я.Навигаторе",
                tint = CarColors.TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0x16FFFFFF))
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Отменить маршрут",
                tint = CarColors.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun openExternalNavigator(
    context: Context,
    lat: Double,
    lon: Double,
    label: String,
) {
    val candidates = listOf(
        Uri.parse(String.format(Locale.US, "yandexnavi://build_route_on_map?lat_to=%.6f&lon_to=%.6f", lat, lon)),
        Uri.parse(String.format(Locale.US, "google.navigation:q=%.6f,%.6f", lat, lon)),
        Uri.parse(
            String.format(
                Locale.US,
                "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                lat,
                lon,
                lat,
                lon,
                Uri.encode(label),
            ),
        ),
    )
    for (uri in candidates) {
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching { context.startActivity(intent) }.isSuccess
        if (launched) return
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
        String.format(Locale.US, "%.1f км", meters / 1000.0)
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
