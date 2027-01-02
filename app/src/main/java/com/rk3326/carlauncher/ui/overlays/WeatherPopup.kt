package com.rk3326.carlauncher.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.core.system.DayNightMode
import com.rk3326.carlauncher.core.weather.SolarTimes
import com.rk3326.carlauncher.core.weather.WeatherIconKind
import com.rk3326.carlauncher.core.weather.WeatherSnapshot
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import java.util.Locale
import kotlin.math.roundToInt

fun weatherIconVector(kind: WeatherIconKind, isDay: Boolean): ImageVector = when (kind) {
    WeatherIconKind.CLEAR -> if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
    WeatherIconKind.PARTLY_CLOUDY -> Icons.Rounded.WbCloudy
    WeatherIconKind.CLOUDY -> Icons.Rounded.Cloud
    WeatherIconKind.FOG -> Icons.Rounded.Cloud
    WeatherIconKind.RAIN -> Icons.Rounded.Grain
    WeatherIconKind.SNOW -> Icons.Rounded.AcUnit
    WeatherIconKind.STORM -> Icons.Rounded.Thunderstorm
}

fun weatherIconTint(kind: WeatherIconKind, isDay: Boolean): Color = when (kind) {
    WeatherIconKind.CLEAR -> if (isDay) Color(0xFFFFCA28) else Color(0xFFB3C5FF)
    WeatherIconKind.PARTLY_CLOUDY -> if (isDay) Color(0xFFFFD54F) else Color(0xFF9FB4D6)
    WeatherIconKind.CLOUDY, WeatherIconKind.FOG -> Color(0xFFB0BEC5)
    WeatherIconKind.RAIN -> Color(0xFF4FC3F7)
    WeatherIconKind.SNOW -> Color(0xFFBCE6FF)
    WeatherIconKind.STORM -> Color(0xFFFFB74D)
}

@Composable
fun WeatherPopup(
    weather: WeatherSnapshot?,
    solarTimes: SolarTimes,
    dayNightMode: DayNightMode,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA606090F))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(CarColors.SurfaceCard)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(28.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Погода и солнце",
                    color = CarColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0x16FFFFFF))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = CarColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (weather != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(CarColors.SurfaceCardAlt),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = weatherIconVector(weather.iconKind, weather.isDay),
                            contentDescription = weather.descriptionRu,
                            tint = weatherIconTint(weather.iconKind, weather.isDay),
                            modifier = Modifier.size(38.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${formatTemp(weather.temperatureC)}°C",
                            color = CarColors.TextPrimary,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            text = "${weather.descriptionRu} • ощущается как ${formatTemp(weather.apparentTempC)}°",
                            color = CarColors.TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                        if (weather.tempMinC != null && weather.tempMaxC != null) {
                            Text(
                                text = "Днём ${formatTemp(weather.tempMaxC)}°  /  Ночью ${formatTemp(weather.tempMinC)}°",
                                color = trackColors.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WeatherStatPill(
                        icon = Icons.Rounded.Air,
                        label = "Ветер",
                        value = "${String.format(Locale.US, "%.1f", weather.windSpeedMs).replace('.', ',')} м/с",
                        modifier = Modifier.weight(1f),
                    )
                    WeatherStatPill(
                        icon = Icons.Rounded.WaterDrop,
                        label = "Влажность",
                        value = "${weather.humidityPercent}%",
                        modifier = Modifier.weight(1f),
                    )
                    if (weather.precipProbPercent != null) {
                        WeatherStatPill(
                            icon = Icons.Rounded.Grain,
                            label = "Осадки",
                            value = "${weather.precipProbPercent}%",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CarColors.SurfaceCardAlt)
                        .padding(18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isLoading) "Загрузка погоды (Open-Meteo)…" else "Нет данных погоды (проверьте интернет)",
                        color = CarColors.TextSecondary,
                        fontSize = 14.sp,
                    )
                }
            }

            // Sunrise / sunset + auto day/night status (works offline via NOAA!)
            val sunrise = weather?.sunriseHHmm ?: solarTimes.sunriseFormatted
            val sunset = weather?.sunsetHHmm ?: solarTimes.sunsetFormatted
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CarColors.SurfaceCardAlt)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WbTwilight,
                        contentDescription = null,
                        tint = Color(0xFFFFB74D),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Восход $sunrise • Закат $sunset",
                        color = CarColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Text(
                    text = dayNightMode.labelRu,
                    color = trackColors.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = trackColors.onAccent,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Обновить")
                }
            }
        }
    }
}

@Composable
private fun WeatherStatPill(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CarColors.SurfaceCardAlt)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = CarColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = value,
            color = CarColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        Text(
            text = label,
            color = CarColors.TextMuted,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

private fun formatTemp(value: Double): String {
    val r = value.roundToInt()
    return if (r > 0) "+$r" else "$r"
}
