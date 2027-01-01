package com.rk3326.carlauncher.ui.overlays

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.core.navigation.TomTomKeyState
import com.rk3326.carlauncher.core.yandex.AuthState
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors

const val TOMTOM_DEV_PORTAL_URL = "https://my.tomtom.com/"

@Composable
fun OnboardingWizard(
    initialTomTomKey: String,
    tomtomKeyState: TomTomKeyState,
    initialYandexToken: String,
    yandexAuthState: AuthState,
    hasLocationPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasWriteSettings: Boolean,
    isDefaultHome: Boolean,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onOpenTomTomPortal: () -> Unit,
    onSaveAndVerifyTomTomKey: (String) -> Unit,
    onSaveAndVerifyYandexToken: (String) -> Unit,
    onComplete: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    var step by remember { mutableIntStateOf(0) }
    var showOAuthWebView by remember { mutableStateOf(false) }

    var tomtomInput by remember(initialTomTomKey) { mutableStateOf(initialTomTomKey) }
    var yandexInput by remember(initialYandexToken) { mutableStateOf(initialYandexToken) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF606080D))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val compact = maxHeight < 460.dp

        if (showOAuthWebView) {
            YandexOAuthWebViewOverlay(
                onTokenExtracted = { token ->
                    yandexInput = token
                    showOAuthWebView = false
                    onSaveAndVerifyYandexToken(token)
                },
                onClose = { showOAuthWebView = false },
            )
            return@BoxWithConstraints
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(CarColors.SurfaceCard)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(28.dp))
                .padding(horizontal = if (compact) 18.dp else 26.dp, vertical = if (compact) 12.dp else 20.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 40.dp else 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(trackColors.accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        tint = trackColors.accent,
                        modifier = Modifier.size(if (compact) 24.dp else 28.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Добро пожаловать в АвтоЛаунчер",
                        color = CarColors.TextPrimary,
                        fontSize = if (compact) 18.sp else 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Быстрая настройка перед первой поездкой (1 минута)",
                        color = CarColors.TextSecondary,
                        fontSize = if (compact) 11.sp else 13.sp,
                        maxLines = 1,
                    )
                }
                TextButton(onClick = onComplete) {
                    Text(
                        text = "Пропустить всё",
                        color = CarColors.TextSecondary,
                        fontSize = if (compact) 12.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 8.dp else 14.dp))

            // 3-step segmented indicator
            val stepLabels = listOf("1. Разрешения", "2. Навигатор TomTom", "3. Яндекс.Музыка")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stepLabels.forEachIndexed { idx, label ->
                    val active = idx == step
                    val done = idx < step
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                when {
                                    active -> trackColors.accent.copy(alpha = 0.22f)
                                    done -> CarColors.SuccessGreen.copy(alpha = 0.14f)
                                    else -> Color(0x10FFFFFF)
                                },
                            )
                            .border(
                                width = if (active) 1.2.dp else 0.dp,
                                color = if (active) trackColors.accent.copy(alpha = 0.7f) else Color.Transparent,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { step = idx }
                            .padding(vertical = if (compact) 7.dp else 9.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = when {
                                active -> Color.White
                                done -> CarColors.SuccessGreen
                                else -> CarColors.TextSecondary
                            },
                            fontSize = if (compact) 12.sp else 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 10.dp else 16.dp))

            // Step content
            Crossfade(
                targetState = step,
                animationSpec = tween(220),
                label = "onboardingStep",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { currentStep ->
                when (currentStep) {
                    0 -> PermissionsStep(
                        compact = compact,
                        hasLocationPermission = hasLocationPermission,
                        hasNotificationPermission = hasNotificationPermission,
                        hasWriteSettings = hasWriteSettings,
                        isDefaultHome = isDefaultHome,
                        onRequestLocation = onRequestLocationPermission,
                        onRequestNotification = onRequestNotificationPermission,
                        onOpenWriteSettings = onOpenWriteSettings,
                        onOpenHomeSettings = onOpenHomeSettings,
                    )
                    1 -> TomTomStep(
                        compact = compact,
                        apiKeyInput = tomtomInput,
                        keyState = tomtomKeyState,
                        onKeyChange = { tomtomInput = it },
                        onOpenPortal = onOpenTomTomPortal,
                        onVerifyAndSave = { onSaveAndVerifyTomTomKey(tomtomInput) },
                    )
                    else -> YandexMusicStep(
                        compact = compact,
                        tokenInput = yandexInput,
                        authState = yandexAuthState,
                        onTokenChange = { yandexInput = it },
                        onOpenWebView = { showOAuthWebView = true },
                        onVerifyAndSave = { onSaveAndVerifyYandexToken(yandexInput) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 8.dp else 14.dp))

            // Footer navigation bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step -= 1 },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(if (compact) 44.dp else 50.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Назад", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (step < 2) {
                    TextButton(
                        onClick = { step += 1 },
                        modifier = Modifier.height(if (compact) 44.dp else 50.dp),
                    ) {
                        Text(
                            text = "Пропустить шаг",
                            color = CarColors.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Button(
                    onClick = {
                        if (step < 2) step += 1 else onComplete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = trackColors.accent,
                        contentColor = trackColors.onAccent,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.height(if (compact) 44.dp else 50.dp),
                ) {
                    Text(
                        text = if (step < 2) "Далее" else "Готово — поехали!",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (step < 2) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsStep(
    compact: Boolean,
    hasLocationPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasWriteSettings: Boolean,
    isDefaultHome: Boolean,
    onRequestLocation: () -> Unit,
    onRequestNotification: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onOpenHomeSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        Text(
            text = "Выдайте нужные разрешения, чтобы карта, голос, плеер и яркость работали без ограничений.",
            color = CarColors.TextSecondary,
            fontSize = if (compact) 13.sp else 15.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WizardPermissionCard(
                icon = Icons.Rounded.LocationOn,
                title = "Геолокация (GPS)",
                subtitle = "Обязательно для карты, маршрутов и камер",
                granted = hasLocationPermission,
                buttonLabel = "Разрешить",
                compact = compact,
                onClick = onRequestLocation,
                modifier = Modifier.weight(1f),
            )
            WizardPermissionCard(
                icon = Icons.Rounded.Notifications,
                title = "Уведомления",
                subtitle = "Для системных и медиа-уведомлений",
                granted = hasNotificationPermission,
                buttonLabel = "Разрешить",
                compact = compact,
                onClick = onRequestNotification,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WizardPermissionCard(
                icon = Icons.Rounded.Brightness6,
                title = "Яркость экрана",
                subtitle = "Опционально — управление подсветкой",
                granted = hasWriteSettings,
                buttonLabel = "Открыть",
                compact = compact,
                onClick = onOpenWriteSettings,
                modifier = Modifier.weight(1f),
            )
            WizardPermissionCard(
                icon = Icons.Rounded.Home,
                title = "Лаунчер по умолчанию",
                subtitle = "Опционально — запуск по кнопке Home",
                granted = isDefaultHome,
                buttonLabel = "Выбрать",
                compact = compact,
                onClick = onOpenHomeSettings,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WizardPermissionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonLabel: String,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColors = LocalTrackColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(CarColors.SurfaceCardAlt)
            .border(
                width = 1.dp,
                color = if (granted) CarColors.SuccessGreen.copy(alpha = 0.45f) else CarColors.SurfaceBorder,
                shape = RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 38.dp else 44.dp)
                .clip(CircleShape)
                .background(
                    if (granted) CarColors.SuccessGreen.copy(alpha = 0.18f) else trackColors.accent.copy(alpha = 0.15f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) CarColors.SuccessGreen else trackColors.accent,
                modifier = Modifier.size(if (compact) 20.dp else 24.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = CarColors.TextPrimary,
                fontSize = if (compact) 14.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = CarColors.TextSecondary,
                fontSize = if (compact) 11.sp else 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            Text(
                text = "Готово",
                color = CarColors.SuccessGreen,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        } else {
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(buttonLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TomTomStep(
    compact: Boolean,
    apiKeyInput: String,
    keyState: TomTomKeyState,
    onKeyChange: (String) -> Unit,
    onOpenPortal: () -> Unit,
    onVerifyAndSave: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CarColors.SurfaceCardAlt)
                .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Traffic,
                contentDescription = null,
                tint = CarColors.SuccessGreen,
                modifier = Modifier.size(if (compact) 26.dp else 32.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Без ключа навигатор уже работает бесплатно (Valhalla + OSM).",
                    color = CarColors.TextPrimary,
                    fontSize = if (compact) 13.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Добавьте бесплатный ключ TomTom (без карты, ~2 мин), чтобы включить живые цветные пробки, объезд заторов и точный поиск мест.",
                    color = CarColors.TextSecondary,
                    fontSize = if (compact) 11.sp else 13.sp,
                )
            }
            OutlinedButton(
                onClick = onOpenPortal,
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInBrowser,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Открыть сайт", fontSize = 12.sp, maxLines = 1)
            }
        }

        Text(
            text = "1. Откройте my.tomtom.com → Keys → API & SDK Keys  →  2. Включите: Routing API, Search API, Reverse Geocoding API, Traffic API, Map Display API, Snap to Roads API  →  3. Скопируйте ключ ниже",
            color = CarColors.TextSecondary,
            fontSize = if (compact) 11.sp else 13.sp,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = onKeyChange,
                label = { Text("TomTom API Key") },
                placeholder = { Text("Вставьте ключ из личного кабинета") },
                leadingIcon = {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = trackColors.accent)
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = trackColors.accent,
                    unfocusedBorderColor = CarColors.SurfaceBorder,
                    focusedTextColor = CarColors.TextPrimary,
                    unfocusedTextColor = CarColors.TextPrimary,
                ),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onVerifyAndSave,
                enabled = apiKeyInput.isNotBlank() && keyState !is TomTomKeyState.Checking,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(54.dp),
            ) {
                if (keyState is TomTomKeyState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = trackColors.onAccent,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Проверить и сохранить", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }

        TomTomStatusBadge(keyState = keyState)
    }
}

@Composable
fun TomTomStatusBadge(keyState: TomTomKeyState) {
    when (keyState) {
        TomTomKeyState.NotConfigured -> {
            Text(
                text = "Сейчас используется бесплатный режим без ключа (Valhalla + OSM).",
                color = CarColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        TomTomKeyState.Checking -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text("Проверка ключа TomTom…", color = CarColors.TextSecondary, fontSize = 13.sp)
            }
        }
        TomTomKeyState.Valid -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = CarColors.SuccessGreen,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Ключ работает • Пробки и поиск TomTom включены",
                    color = CarColors.SuccessGreen,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        is TomTomKeyState.Invalid -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = CarColors.OverspeedRed,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = keyState.message,
                    color = CarColors.OverspeedRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun YandexMusicStep(
    compact: Boolean,
    tokenInput: String,
    authState: AuthState,
    onTokenChange: (String) -> Unit,
    onOpenWebView: () -> Unit,
    onVerifyAndSave: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CarColors.SurfaceCardAlt)
                .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = trackColors.accent,
                modifier = Modifier.size(if (compact) 26.dp else 32.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Подключите Яндекс.Музыку для «Моей волны», лайков, плейлистов и караоке.",
                    color = CarColors.TextPrimary,
                    fontSize = if (compact) 13.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Можно пропустить этот шаг — лаунчер включит демо-треки с караоке.",
                    color = CarColors.TextSecondary,
                    fontSize = if (compact) 11.sp else 13.sp,
                )
            }
            Button(
                onClick = onOpenWebView,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Войти (WebView)", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }

        val statusColor = when (authState) {
            is AuthState.Authenticated -> CarColors.SuccessGreen
            is AuthState.Error -> CarColors.OverspeedRed
            else -> CarColors.TextSecondary
        }
        val statusText = when (authState) {
            AuthState.DemoMode -> "Статус: демо-режим (вход не выполнен)"
            AuthState.Checking -> "Статус: проверка токена…"
            is AuthState.Authenticated -> "Вошли как ${authState.displayName}"
            is AuthState.Error -> "Ошибка: ${authState.message}"
        }
        Text(
            text = statusText,
            color = statusColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = tokenInput,
                onValueChange = onTokenChange,
                label = { Text("Или вставьте OAuth-токен вручную") },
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
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onVerifyAndSave,
                enabled = tokenInput.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(54.dp),
            ) {
                Text("Проверить токен", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}
