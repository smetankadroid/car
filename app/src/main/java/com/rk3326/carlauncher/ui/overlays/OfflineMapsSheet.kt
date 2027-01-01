package com.rk3326.carlauncher.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.core.map.OfflineRegionInfo
import com.rk3326.carlauncher.core.map.OfflineRegionPreset
import com.rk3326.carlauncher.core.system.MapStylePref
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import java.util.Locale

@Composable
fun OfflineMapsSheet(
    regions: List<OfflineRegionInfo>,
    currentMapStyle: MapStylePref,
    carLat: Double,
    carLon: Double,
    showBackButton: Boolean,
    onApplyStyle: (MapStylePref) -> Unit,
    onDownloadAroundMe: (isDay: Boolean) -> Unit,
    onDownloadPreset: (OfflineRegionPreset, isDay: Boolean) -> Unit,
    onDeleteRegion: (Long) -> Unit,
    onRefreshRegions: () -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    var downloadDayStyle by remember { mutableStateOf(currentMapStyle.isDay) }

    LaunchedEffect(Unit) {
        onRefreshRegions()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE806080C))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(CarColors.SurfaceCard)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(28.dp))
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showBackButton) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0x16FFFFFF))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад",
                            tint = CarColors.TextPrimary,
                        )
                    }
                }
                Text(
                    text = "Офлайн-карты",
                    color = CarColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onRefreshRegions) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Обновить список",
                        tint = CarColors.TextSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = CarColors.TextSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Left column: Style selector & download presets
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Стиль для скачивания (OpenFreeMap вектор):",
                        color = CarColors.TextSecondary,
                        fontSize = 13.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StyleChoiceChip(
                            label = "Тёмная вектор",
                            selected = !downloadDayStyle,
                            onClick = { downloadDayStyle = false },
                            modifier = Modifier.weight(1f),
                        )
                        StyleChoiceChip(
                            label = "Дневная вектор",
                            selected = downloadDayStyle,
                            onClick = { downloadDayStyle = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onApplyStyle(if (downloadDayStyle) MapStylePref.DAY_VECTOR else MapStylePref.DARK_AUTO)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                    ) {
                        Text("Включить этот стиль на карте", fontSize = 13.sp, maxLines = 1)
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    PresetDownloadCard(
                        title = "Вокруг меня (±40 км)",
                        subtitle = String.format(Locale.US, "Центр: %.3f, %.3f • зум 8–14", carLat, carLon),
                        isAroundMe = true,
                        onDownload = { onDownloadAroundMe(downloadDayStyle) },
                    )

                    OfflineRegionPreset.ALL.forEach { preset ->
                        PresetDownloadCard(
                            title = preset.title,
                            subtitle = preset.subtitle,
                            isAroundMe = false,
                            onDownload = { onDownloadPreset(preset, downloadDayStyle) },
                        )
                    }

                    OutlinedButton(
                        onClick = onClearCache,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                    ) {
                        Text("Очистить временный кэш", fontSize = 13.sp, maxLines = 1)
                    }
                }

                // Right column: Downloaded / active regions list
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Загруженные регионы (${regions.size}):",
                        color = CarColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (regions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                                .background(CarColors.SurfaceCardAlt)
                                .padding(18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Пока нет скачанных регионов. Выберите область слева — карта будет работать на трассе без интернета.",
                                color = CarColors.TextSecondary,
                                fontSize = 14.sp,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(regions, key = { it.id }) { info ->
                                OfflineRegionRow(
                                    info = info,
                                    accent = trackColors.accent,
                                    onDelete = { onDeleteRegion(info.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColors = LocalTrackColors.current
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) trackColors.accent else CarColors.SurfaceCardAlt)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) trackColors.onAccent else CarColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun PresetDownloadCard(
    title: String,
    subtitle: String,
    isAroundMe: Boolean,
    onDownload: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CarColors.SurfaceCardAlt)
            .border(1.dp, CarColors.SurfaceBorder.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(trackColors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isAroundMe) Icons.Rounded.MyLocation else Icons.Rounded.CloudDownload,
                contentDescription = null,
                tint = trackColors.accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = CarColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = CarColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onDownload,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(40.dp),
        ) {
            Text("Скачать", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun OfflineRegionRow(
    info: OfflineRegionInfo,
    accent: Color,
    onDelete: () -> Unit,
) {
    val sizeMb = String.format(Locale.US, "%.1f МБ", info.sizeBytes / (1024.0 * 1024.0))
    val progress = if (info.requiredResources > 0L) {
        (info.completedResources.toFloat() / info.requiredResources.toFloat()).coerceIn(0f, 1f)
    } else if (info.isComplete) {
        1f
    } else {
        0f
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CarColors.SurfaceCardAlt)
            .border(1.dp, CarColors.SurfaceBorder.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (info.isComplete) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = CarColors.SuccessGreen,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info.name,
                    color = CarColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (info.isComplete) {
                        "${info.styleLabel} • $sizeMb • готово"
                    } else if (info.isDownloading) {
                        "${info.styleLabel} • ${(progress * 100).toInt()}% ($sizeMb)"
                    } else {
                        "${info.styleLabel} • $sizeMb • пауза"
                    },
                    color = CarColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Удалить регион",
                    tint = CarColors.OverspeedRed,
                )
            }
        }
        if (info.isDownloading) {
            LinearProgressIndicator(
                progress = { progress },
                color = accent,
                trackColor = Color(0x28FFFFFF),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )
        }
    }
}
