package com.rk3326.carlauncher.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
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
 * Strictly 2D MapLibre SurfaceView with corner masks, speed badge, speedcam road sign,
 * tap-to-navigate destination picker, address search button, and Coolwalk turn-by-turn guidance banner.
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
    mapStyle: MapStylePref,
    onRequestLocationPermission: () -> Unit,
    onMapTap: (Double, Double) -> Unit,
    onStartNavigation: (Double, Double, String) -> Unit,
    onDismissPickedPoint: () -> Unit,
    onCancelNavigation: () -> Unit,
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
        // Strictly 2D MapLibre SurfaceView
        AndroidView(
            factory = { mapController.mapView },
            modifier = Modifier.fillMaxSize(),
        )

        // Lightweight rounded-corner mask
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
                .border(2.dp, speedBorder, RoundedCornerShape(22.dp))
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = carLocation.speedKmh.toString(),
                color = speedTextColor,
                fontSize = 42.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            Text(
                text = "км/ч",
                color = if (isOverspeed) CarColors.OverspeedRed else CarColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }

        // Top-center Turn-by-Turn Navigation Banner
        AnimatedVisibility(
            visible = activeNavigation != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp, start = 112.dp, end = if (activeAlert != null) 210.dp else 14.dp),
        ) {
            activeNavigation?.let { nav ->
                NavigationBanner(
                    nav = nav,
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

        // Bottom-left GPS status chip
        val chipText = when {
            carLocation.isDemo -> "ДЕМО GPS"
            !hasLocationPermission -> "Нет GPS-доступа"
            !hasGpsFix -> "Поиск GPS…"
            else -> "GPS • ${carLocation.accuracyMeters.toInt()} м"
        }
        val chipModifier = Modifier
            .align(Alignment.BottomStart)
            .padding(14.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xEB0D1119))
            .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(16.dp))
            .then(
                if (!hasLocationPermission) {
                    Modifier.clickable(onClick = onRequestLocationPermission)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)

        Row(
            modifier = chipModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.GpsFixed,
                contentDescription = null,
                tint = when {
                    carLocation.isDemo -> CarColors.WarningAmber
                    hasGpsFix -> CarColors.SuccessGreen
                    else -> CarColors.TextSecondary
                },
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = chipText,
                color = CarColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        // Bottom-center destination preview bar when user tapped the map
        AnimatedVisibility(
            visible = pickedPoint != null && activeNavigation == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp, start = 130.dp, end = 78.dp),
        ) {
            pickedPoint?.let { point ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xF20D121B))
                        .border(1.dp, trackColors.accent.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = "Точка на карте",
                            color = CarColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = point.label,
                            color = CarColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = { onStartNavigation(point.lat, point.lon, point.label) },
                        enabled = !isRouting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = trackColors.accent,
                            contentColor = trackColors.onAccent,
                        ),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        if (isRouting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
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
                        Text("Поехать", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x1EFFFFFF))
                            .clickable {
                                val geoUri = Uri.parse(
                                    String.format(
                                        Locale.US,
                                        "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                                        point.lat,
                                        point.lon,
                                        point.lat,
                                        point.lon,
                                        Uri.encode(point.label),
                                    ),
                                )
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, geoUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Внешний навигатор",
                            tint = CarColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x1EFFFFFF))
                            .clickable(onClick = onDismissPickedPoint),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Отмена",
                            tint = CarColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Right-bottom crisp map controls: Search, +, -, follow mode, recenter
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            MapControlButton(
                icon = Icons.Rounded.Search,
                contentDescription = "Поиск адреса",
                tint = trackColors.accent,
                onClick = onOpenSearch,
            )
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
            .widthIn(max = 420.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xF20D1826))
            .border(1.5.dp, trackColors.accent.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(trackColors.accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = trackColors.accent,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDistance(nav.distanceToNextStepMeters),
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (nav.isRerouting) "Перестроение…" else (step?.instructionRu ?: "Прямо"),
                    color = CarColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = buildString {
                    if (!step?.roadName.isNullOrBlank()) {
                        append(step!!.roadName)
                        append(" • ")
                    }
                    append(formatDistance(nav.remainingDistanceMeters))
                    append(" • ")
                    append("$etaMin мин ($etaClock)")
                },
                color = CarColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color(0x1EFFFFFF))
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Отменить маршрут",
                tint = CarColors.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(6.dp, Color(0xFFE53935), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (alert.camera.speedLimitKmh > 0) alert.camera.speedLimitKmh.toString() else "!",
                color = Color(0xFF141418),
                fontSize = if (alert.camera.speedLimitKmh >= 100) 17.sp else 22.sp,
                fontWeight = FontWeight.Black,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = "${alert.distanceMeters} м",
                color = if (alert.isOverspeed) Color(0xFFFFCCCC) else CarColors.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = if (alert.isOverspeed) {
                    "Превышение +${alert.excessKmh} км/ч"
                } else {
                    alert.camera.type.labelRu
                },
                color = if (alert.isOverspeed) CarColors.OverspeedRed else CarColors.TextSecondary,
                fontSize = 13.sp,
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
            .size(48.dp)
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
            modifier = Modifier.size(24.dp),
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
