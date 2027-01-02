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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.BuildConfig
import com.rk3326.carlauncher.core.cache.TrackCacheStats
import com.rk3326.carlauncher.core.navigation.TomTomKeyState
import com.rk3326.carlauncher.core.radio.FmRadioState
import com.rk3326.carlauncher.core.speedcam.SpeedcamDatasetInfo
import com.rk3326.carlauncher.core.system.DayNightMode
import com.rk3326.carlauncher.core.system.InstalledApp
import com.rk3326.carlauncher.core.system.LauncherSettings
import com.rk3326.carlauncher.core.update.UpdateUiState
import com.rk3326.carlauncher.core.weather.SolarTimes
import com.rk3326.carlauncher.core.yandex.AuthState
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import java.util.Locale

@Composable
fun SettingsDialog(
    settings: LauncherSettings,
    apps: List<InstalledApp>,
    solarTimes: SolarTimes,
    fmState: FmRadioState,
    authState: AuthState,
    tomtomKeyState: TomTomKeyState,
    speedcamInfo: SpeedcamDatasetInfo,
    offlineRegionsCount: Int,
    trackCacheStats: TrackCacheStats,
    likedDownloadProgress: Pair<Int, Int>?,
    updateState: UpdateUiState,
    showBackButton: Boolean,
    hasLocationPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasWriteSettings: Boolean,
    isDefaultHome: Boolean,
    onOpenPhoneSetup: () -> Unit,
    onSaveToken: (String) -> Unit,
    onLogoutYandex: () -> Unit,
    onToggleAutoPlayMusic: (Boolean) -> Unit,
    onSaveAndVerifyTomTomKey: (String) -> Unit,
    onClearTomTomKey: () -> Unit,
    onToggleTrafficLayer: (Boolean) -> Unit,
    onToggleIncidentsLayer: (Boolean) -> Unit,
    onOpenTomTomPortal: () -> Unit,
    onReopenOnboarding: () -> Unit,
    onPickSpeedcamFile: () -> Unit,
    onResetSpeedcamDemo: () -> Unit,
    onTestSpeedcamAlert: () -> Unit,
    onChangeThreshold: (Int) -> Unit,
    onToggleSpeedcamSound: (Boolean) -> Unit,
    onToggleSpeedcamVoice: (Boolean) -> Unit,
    onChangeVoiceMargin: (Int) -> Unit,
    onToggleDemoGps: (Boolean) -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
    onToggleMcuDim: (Boolean) -> Unit,
    onChangeDayNightMode: (DayNightMode) -> Unit,
    onToggleAutoBrightnessSolar: (Boolean) -> Unit,
    onSelectStockRadioPackage: (String) -> Unit,
    onOpenRadioDiagnostics: () -> Unit,
    onOpenOfflineMaps: () -> Unit,
    onOpenOfflineSongs: () -> Unit,
    onToggleAutoCacheTracks: (Boolean) -> Unit,
    onChangeTrackCacheLimitMb: (Int) -> Unit,
    onDownloadLikedTracks: () -> Unit,
    onClearTrackCache: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    var tokenInput by remember(settings.yandexToken) { mutableStateOf(settings.yandexToken) }
    var tomtomInput by remember(settings.tomtomApiKey) { mutableStateOf(settings.tomtomApiKey) }
    var showOAuthWebView by remember { mutableStateOf(false) }
    var showManualToken by remember { mutableStateOf(false) }
    var showRadioPicker by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE0070A0F))
            .padding(18.dp),
    ) {
        if (showOAuthWebView) {
            YandexOAuthWebViewOverlay(
                onTokenExtracted = { extracted ->
                    tokenInput = extracted
                    showOAuthWebView = false
                    onSaveToken(extracted)
                },
                onClose = { showOAuthWebView = false },
            )
            return@Box
        }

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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showBackButton) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CarColors.SurfaceCardAlt)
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
                    text = "Настройки",
                    color = CarColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = onOpenPhoneSetup,
                    modifier = Modifier.height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("С телефона (QR)", fontSize = 14.sp, maxLines = 1)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = CarColors.TextSecondary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Left column: Music, Offline Songs & Cameras
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SectionCard(title = "Яндекс.Музыка") {
                        val statusText = when (authState) {
                            AuthState.DemoMode -> "Не подключено (демо-режим)"
                            AuthState.Checking -> "Проверка токена…"
                            is AuthState.Authenticated -> "Вошёл: ${authState.displayName}"
                            is AuthState.Error -> "Ошибка: ${authState.message}"
                        }
                        Text(
                            text = statusText,
                            color = when (authState) {
                                is AuthState.Authenticated -> CarColors.SuccessGreen
                                is AuthState.Error -> CarColors.OverspeedRed
                                else -> CarColors.TextSecondary
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { showOAuthWebView = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Войти", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenPhoneSetup,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("По QR", maxLines = 1)
                            }
                        }
                        TextButton(
                            onClick = { showManualToken = !showManualToken },
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text(
                                text = if (showManualToken) "Скрыть ручной ввод" else "Ввести токен вручную",
                                color = CarColors.TextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                        if (showManualToken) {
                            OutlinedTextField(
                                value = tokenInput,
                                onValueChange = { tokenInput = it },
                                label = { Text("OAuth-токен") },
                                placeholder = { Text("y0_AgAAAA...") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = trackColors.accent,
                                    unfocusedBorderColor = CarColors.SurfaceBorder,
                                    focusedTextColor = CarColors.TextPrimary,
                                    unfocusedTextColor = CarColors.TextPrimary,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = { onSaveToken(tokenInput) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Сохранить")
                            }
                        }
                        if (authState is AuthState.Authenticated) {
                            OutlinedButton(
                                onClick = {
                                    tokenInput = ""
                                    onLogoutYandex()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CarColors.OverspeedRed),
                            ) {
                                Text("Выйти")
                            }
                        }
                        SwitchRow(
                            title = "Автозапуск музыки при входе",
                            checked = settings.autoPlayMusicOnStart,
                            onCheckedChange = onToggleAutoPlayMusic,
                        )
                    }

                    SectionCard(title = "Офлайн песни и кэш") {
                        val usedMb = (trackCacheStats.usedBytes / (1024L * 1024L)).toInt()
                        Text(
                            text = "Сохранено: ${trackCacheStats.tracksCount} • $usedMb МБ из ${settings.trackCacheLimitMb} МБ",
                            color = CarColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        SwitchRow(
                            title = "Автокэш песен",
                            subtitle = "Сохраняет текущую и 2 следующие песни для игры без интернета",
                            checked = settings.autoCacheTracks,
                            onCheckedChange = onToggleAutoCacheTracks,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(512 to "512 МБ", 1024 to "1 ГБ", 2048 to "2 ГБ", 4096 to "4 ГБ").forEach { (mb, label) ->
                                val selected = settings.trackCacheLimitMb == mb
                                if (selected) {
                                    Button(
                                        onClick = { onChangeTrackCacheLimitMb(mb) },
                                        modifier = Modifier.weight(1f).height(40.dp),
                                        shape = RoundedCornerShape(12.dp),
                                    ) { Text(label, fontSize = 12.sp, maxLines = 1) }
                                } else {
                                    OutlinedButton(
                                        onClick = { onChangeTrackCacheLimitMb(mb) },
                                        modifier = Modifier.weight(1f).height(40.dp),
                                        shape = RoundedCornerShape(12.dp),
                                    ) { Text(label, fontSize = 12.sp, maxLines = 1) }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onOpenOfflineSongs,
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Офлайн песни", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onDownloadLikedTracks,
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                val label = if (likedDownloadProgress != null) {
                                    "Стоп (${likedDownloadProgress.first}/${likedDownloadProgress.second})"
                                } else {
                                    "Скачать любимые"
                                }
                                Text(label, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onClearTrackCache,
                                modifier = Modifier.height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Очистить", maxLines = 1)
                            }
                        }
                    }

                    SectionCard(title = "Камеры") {
                        Text(
                            text = "${speedcamInfo.sourceName} • ${speedcamInfo.count} камер",
                            color = CarColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = "Порог превышения (км/ч):",
                            color = CarColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 10, 15, 20).forEach { threshold ->
                                val selected = settings.speedcamOverspeedThresholdKmh == threshold
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) trackColors.accent else CarColors.SurfaceCard)
                                        .clickable { onChangeThreshold(threshold) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (threshold == 0) "0" else "+$threshold",
                                        color = if (selected) trackColors.onAccent else CarColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        SwitchRow(
                            title = "Звук камер",
                            checked = settings.speedcamSoundEnabled,
                            onCheckedChange = onToggleSpeedcamSound,
                        )
                        SwitchRow(
                            title = "Голос о камерах",
                            subtitle = "Озвучивать только при превышении лимита",
                            checked = settings.speedcamVoiceEnabled,
                            onCheckedChange = onToggleSpeedcamVoice,
                        )
                        if (settings.speedcamVoiceEnabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0, 10, 15, 20).forEach { margin ->
                                    val selected = settings.speedcamVoiceMarginKmh == margin
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) trackColors.accent else CarColors.SurfaceCard)
                                            .clickable { onChangeVoiceMargin(margin) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (margin == 0) "0" else "+$margin",
                                            color = if (selected) trackColors.onAccent else CarColors.TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Right column: Map & Traffic, FM Radio, Updates & Collapsed Advanced
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SectionCard(title = "Карта и пробки") {
                        if (!hasLocationPermission) {
                            PermissionRow(
                                title = "Нет доступа к GPS",
                                granted = false,
                                actionLabel = "Выдать",
                                onClick = onRequestLocationPermission,
                            )
                        }
                        Text(
                            text = "Тема (Восход ${solarTimes.sunriseFormatted} • Закат ${solarTimes.sunsetFormatted}):",
                            color = CarColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DayNightMode.entries.forEach { mode ->
                                val selected = settings.dayNightMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) trackColors.accent else CarColors.SurfaceCard)
                                        .clickable { onChangeDayNightMode(mode) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = mode.labelRu,
                                        color = if (selected) trackColors.onAccent else CarColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (settings.dayNightMode == DayNightMode.AUTO_SOLAR) {
                            SwitchRow(
                                title = "Авто-яркость по солнцу",
                                subtitle = "Рассвет — 90%, закат — 30%",
                                checked = settings.autoBrightnessSolar,
                                onCheckedChange = onToggleAutoBrightnessSolar,
                            )
                        }
                        SwitchRow(
                            title = "Пробки на карте",
                            checked = settings.trafficLayerEnabled,
                            onCheckedChange = onToggleTrafficLayer,
                        )
                        SwitchRow(
                            title = "ДТП и перекрытия",
                            checked = settings.incidentsLayerEnabled,
                            onCheckedChange = onToggleIncidentsLayer,
                        )
                        OutlinedButton(
                            onClick = onOpenOfflineMaps,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(
                                text = if (offlineRegionsCount > 0) {
                                    "Офлайн-карты (скачано: $offlineRegionsCount)"
                                } else {
                                    "Офлайн-карты (скачать регион)"
                                },
                                maxLines = 1,
                            )
                        }
                    }

                    SectionCard(title = "FM-радио") {
                        val selectedAppLabel = remember(settings.stockRadioPackage, apps) {
                            apps.firstOrNull { it.packageName == settings.stockRadioPackage }?.label
                                ?: settings.stockRadioPackage.ifBlank { "Не выбрано (автопоиск)" }
                        }
                        Text(
                            text = "Сигнал: ${fmState.frequencyLabel}${if (fmState.stationName.isNotBlank()) " • ${fmState.stationName}" else ""}",
                            color = if (fmState.frequencyKhz != null) CarColors.SuccessGreen else CarColors.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Приложение: $selectedAppLabel",
                            color = CarColors.TextPrimary,
                            fontSize = 13.sp,
                        )
                        OutlinedButton(
                            onClick = { showRadioPicker = !showRadioPicker },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(if (showRadioPicker) "Скрыть список" else "Выбрать приложение", maxLines = 1)
                        }
                        if (showRadioPicker) {
                            val sortedApps = remember(apps) {
                                apps.sortedByDescending { app ->
                                    val p = app.packageName.lowercase(Locale.ROOT)
                                    val l = app.label.lowercase(Locale.ROOT)
                                    p.contains("radio") || l.contains("radio") || l.contains("радио")
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                sortedApps.take(16).forEach { app ->
                                    val selected = app.packageName == settings.stockRadioPackage
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) trackColors.accent.copy(alpha = 0.2f) else CarColors.SurfaceCard)
                                            .clickable {
                                                onSelectStockRadioPackage(app.packageName)
                                                showRadioPicker = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = app.label,
                                            color = CarColors.TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = app.packageName,
                                            color = CarColors.TextMuted,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SectionCard(title = "Обновления") {
                        Text(
                            text = "Установлена версия ${BuildConfig.VERSION_NAME}",
                            color = CarColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        val statusText = when (updateState) {
                            UpdateUiState.Idle -> null
                            UpdateUiState.Checking -> "Проверка обновлений…"
                            is UpdateUiState.UpToDate -> "У вас последняя версия (${updateState.version})"
                            is UpdateUiState.Available -> "Доступна версия ${updateState.release.version}" +
                                if (updateState.release.notes.isNotBlank()) "\n${updateState.release.notes.take(260)}" else ""
                            is UpdateUiState.Downloading -> "Загрузка ${updateState.release.version}… По готовности нажмите на уведомление."
                            is UpdateUiState.Error -> updateState.message
                        }
                        if (statusText != null) {
                            Text(
                                text = statusText,
                                color = CarColors.TextPrimary,
                                fontSize = 13.sp,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onCheckForUpdates,
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Проверить обновления", maxLines = 1)
                            }
                            if (updateState is UpdateUiState.Available) {
                                Button(
                                    onClick = onDownloadUpdate,
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Скачать ${updateState.release.version}", maxLines = 1)
                                }
                            }
                        }
                    }

                    // Collapsed Advanced section
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(CarColors.SurfaceCardAlt)
                            .border(1.dp, CarColors.SurfaceBorder.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvanced = !showAdvanced }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Дополнительно",
                                    color = CarColors.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Экран ГУ, TomTom, база камер, диагностика и разрешения",
                                    color = CarColors.TextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                            Icon(
                                imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showAdvanced) "Свернуть" else "Развернуть",
                                tint = CarColors.TextSecondary,
                                modifier = Modifier.size(26.dp),
                            )
                        }

                        if (showAdvanced) {
                            HorizontalDivider(color = CarColors.SurfaceBorder.copy(alpha = 0.5f))

                            SubHeader("Экран (ГУ)")
                            SwitchRow(
                                title = "Полноэкранный режим",
                                subtitle = "Скрывает системный бар",
                                checked = settings.fullscreenImmersive,
                                onCheckedChange = onToggleFullscreen,
                            )
                            SwitchRow(
                                title = "Программное затемнение (MCU)",
                                subtitle = "Если ГУ игнорирует системную яркость",
                                checked = settings.mcuSoftwareDimEnabled,
                                onCheckedChange = onToggleMcuDim,
                            )

                            HorizontalDivider(color = CarColors.SurfaceBorder.copy(alpha = 0.5f))

                            SubHeader("TomTom API (пробки за рубежом)")
                            TomTomStatusBadge(keyState = tomtomKeyState)
                            OutlinedTextField(
                                value = tomtomInput,
                                onValueChange = { tomtomInput = it },
                                label = { Text("TomTom API Key") },
                                placeholder = { Text("my.tomtom.com") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = trackColors.accent,
                                    unfocusedBorderColor = CarColors.SurfaceBorder,
                                    focusedTextColor = CarColors.TextPrimary,
                                    unfocusedTextColor = CarColors.TextPrimary,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { onSaveAndVerifyTomTomKey(tomtomInput) },
                                    enabled = tomtomInput.isNotBlank() && tomtomKeyState !is TomTomKeyState.Checking,
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Проверить")
                                }
                                OutlinedButton(
                                    onClick = onOpenTomTomPortal,
                                    modifier = Modifier.height(44.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInBrowser,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Получить")
                                }
                            }
                            if (settings.tomtomApiKey.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        tomtomInput = ""
                                        onClearTomTomKey()
                                    },
                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CarColors.OverspeedRed),
                                ) {
                                    Text("Удалить ключ")
                                }
                            }

                            HorizontalDivider(color = CarColors.SurfaceBorder.copy(alpha = 0.5f))

                            SubHeader("База камер и тесты")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onPickSpeedcamFile,
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Загрузить свой speedcam.txt", maxLines = 1, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = onTestSpeedcamAlert,
                                    modifier = Modifier.height(44.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Тест", maxLines = 1)
                                }
                            }
                            if (speedcamInfo.isUserImported) {
                                OutlinedButton(
                                    onClick = onResetSpeedcamDemo,
                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Вернуть встроенную базу РФ")
                                }
                            }
                            SwitchRow(
                                title = "Демо GPS-маршрут",
                                subtitle = "Симуляция движения для теста в помещении",
                                checked = settings.demoGpsEnabled,
                                onCheckedChange = onToggleDemoGps,
                            )

                            HorizontalDivider(color = CarColors.SurfaceBorder.copy(alpha = 0.5f))

                            SubHeader("FM-радио диагностика")
                            OutlinedButton(
                                onClick = onOpenRadioDiagnostics,
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Диагностика broadcast'ов", maxLines = 1)
                            }

                            HorizontalDivider(color = CarColors.SurfaceBorder.copy(alpha = 0.5f))

                            SubHeader("Разрешения и система")
                            PermissionRow(
                                title = "Геолокация (GPS / скорость / камеры)",
                                granted = hasLocationPermission,
                                actionLabel = "Выдать",
                                onClick = onRequestLocationPermission,
                            )
                            PermissionRow(
                                title = "Уведомления",
                                granted = hasNotificationPermission,
                                actionLabel = "Выдать",
                                onClick = onRequestNotificationPermission,
                            )
                            PermissionRow(
                                title = "Системная яркость",
                                granted = hasWriteSettings,
                                actionLabel = "Открыть",
                                onClick = onOpenWriteSettings,
                            )
                            PermissionRow(
                                title = "Лаунчер по умолчанию (HOME)",
                                granted = isDefaultHome,
                                actionLabel = "Выбрать",
                                onClick = onOpenHomeSettings,
                            )
                            OutlinedButton(
                                onClick = onReopenOnboarding,
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Мастер настройки заново")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(CarColors.SurfaceCardAlt)
            .border(1.dp, CarColors.SurfaceBorder.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            color = CarColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        content()
    }
}

@Composable
private fun SubHeader(text: String) {
    Text(
        text = text,
        color = CarColors.TextSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(text = title, color = CarColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, color = CarColors.TextSecondary, fontSize = 12.sp)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CarColors.SurfaceCard)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (granted) CarColors.SuccessGreen else CarColors.WarningAmber,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            color = CarColors.TextPrimary,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = onClick, shape = RoundedCornerShape(12.dp)) {
            Text(if (granted) "ОК" else actionLabel)
        }
    }
}
