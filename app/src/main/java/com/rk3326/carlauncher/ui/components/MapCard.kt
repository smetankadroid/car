package com.rk3326.carlauncher.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rk3326.carlauncher.core.map.CameraFollowMode
import com.rk3326.carlauncher.core.map.CarLocation
import com.rk3326.carlauncher.core.map.MapLibreMapController
import com.rk3326.carlauncher.core.speedcam.ActiveSpeedcamAlert
import com.rk3326.carlauncher.core.speedcam.Speedcam
import com.rk3326.carlauncher.core.system.MapStylePref
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors

/**
 * Center-left main card (~54.2% width):
 * Strictly 2D MapLibre SurfaceView with lightweight corner masks (zero blur/RenderEffect),
 * large speed badge, expressive Russian road-sign speedcam banner, and crisp 52dp map controls.
 */
@Composable
fun MapCard(
    carLocation: CarLocation,
    hasGpsFix: Boolean,
    hasLocationPermission: Boolean,
    nearbyCameras: List<Speedcam>,
    activeAlert: ActiveSpeedcamAlert?,
    mapStyle: MapStylePref,
    onRequestLocationPermission: () -> Unit,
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

        // Lightweight rounded-corner spandrel mask matching RootBackground
        // avoids Android 11 SurfaceView clipping artifacts with zero offscreen GPU cost.
        SurfaceCornerMask(
            maskColor = CarColors.RootBackground,
            borderColor = CarColors.SurfaceBorder,
            cornerRadiusDp = 28f,
            modifier = Modifier.fillMaxSize(),
        )

        // Speed badge (top-left)
        val isOverspeed = activeAlert?.isOverspeed == true
        val speedBg = if (isOverspeed) CarColors.OverspeedContainer else Color(0xEB0D1119)
        val speedBorder = if (isOverspeed) CarColors.OverspeedRed else CarColors.SurfaceBorder
        val speedTextColor = if (isOverspeed) Color(0xFFFFB4B4) else CarColors.TextPrimary

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(speedBg)
                .border(2.dp, speedBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = carLocation.speedKmh.toString(),
                color = speedTextColor,
                fontSize = 46.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            Text(
                text = "км/ч",
                color = if (isOverspeed) CarColors.OverspeedRed else CarColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }

        // Expressive Russian speedcam road-sign alert banner (top-end)
        AnimatedVisibility(
            visible = activeAlert != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp),
        ) {
            activeAlert?.let { alert ->
                SpeedcamAlertBanner(alert = alert)
            }
        }

        // GPS status chip (bottom-left) — taps request permission if missing
        val chipText = when {
            carLocation.isDemo -> "ДЕМО GPS"
            !hasLocationPermission -> "Нет GPS-доступа"
            !hasGpsFix -> "Поиск GPS…"
            else -> "GPS • ${carLocation.accuracyMeters.toInt()} м"
        }
        val chipModifier = Modifier
            .align(Alignment.BottomStart)
            .padding(16.dp)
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
            .padding(horizontal = 14.dp, vertical = 10.dp)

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
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = chipText,
                color = CarColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        // Right-bottom crisp non-blurred map controls: +, -, follow mode, recenter (52dp)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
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
private fun SpeedcamAlertBanner(alert: ActiveSpeedcamAlert) {
    val bgColor = if (alert.isOverspeed) Color(0xF2521216) else Color(0xF00D1119)
    val borderColor = if (alert.isOverspeed) CarColors.OverspeedRed else CarColors.WarningAmber

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(26.dp))
            .background(bgColor)
            .border(2.dp, borderColor, RoundedCornerShape(26.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Russian speed limit sign (64dp)
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(7.dp, Color(0xFFE53935), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (alert.camera.speedLimitKmh > 0) alert.camera.speedLimitKmh.toString() else "!",
                color = Color(0xFF141418),
                fontSize = if (alert.camera.speedLimitKmh >= 100) 19.sp else 24.sp,
                fontWeight = FontWeight.Black,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = "${alert.distanceMeters} м",
                color = if (alert.isOverspeed) Color(0xFFFFCCCC) else CarColors.TextPrimary,
                fontSize = 28.sp,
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
                fontSize = 14.sp,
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
            .size(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xEB0D1119))
            .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(26.dp),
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

        // Top-left spandrel
        val tl = Path().apply {
            moveTo(0f, 0f)
            lineTo(r, 0f)
            quadraticTo(0f, 0f, 0f, r)
            close()
        }
        // Top-right spandrel
        val tr = Path().apply {
            moveTo(w, 0f)
            lineTo(w - r, 0f)
            quadraticTo(w, 0f, w, r)
            close()
        }
        // Bottom-left spandrel
        val bl = Path().apply {
            moveTo(0f, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            close()
        }
        // Bottom-right spandrel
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
