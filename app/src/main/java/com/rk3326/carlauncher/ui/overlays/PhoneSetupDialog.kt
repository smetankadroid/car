package com.rk3326.carlauncher.ui.overlays

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.core.remote.QrCodeGenerator
import com.rk3326.carlauncher.ui.PhoneSetupUiState
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors

@Composable
fun PhoneSetupDialog(
    state: PhoneSetupUiState,
    showBackButton: Boolean,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current

    DisposableEffect(Unit) {
        onStartServer()
        onDispose { onStopServer() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE0070A0F))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(CarColors.SurfaceCard)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(28.dp))
                .padding(22.dp),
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
                    text = "Настройка с телефона",
                    color = CarColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = CarColors.TextSecondary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (state) {
                PhoneSetupUiState.Stopped -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = trackColors.accent)
                    }
                }

                is PhoneSetupUiState.NoNetwork -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(CarColors.SurfaceCardAlt)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = CarColors.OverspeedRed,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = state.message,
                            color = CarColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onStartServer,
                                modifier = Modifier.height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Повторить")
                            }
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Закрыть")
                            }
                        }
                    }
                }

                is PhoneSetupUiState.Running -> {
                    val qrBitmap = remember(state.url) {
                        runCatching { QrCodeGenerator.toBitmap(state.url, sizePx = 512) }.getOrNull()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(240.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.White)
                                .padding(14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "QR-код для настройки с телефона",
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text("Ошибка QR", color = Color.Black)
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "1. Подключите телефон и магнитолу к одному Wi-Fi (или раздайте интернет с телефона).",
                                color = CarColors.TextPrimary,
                                fontSize = 15.sp,
                            )
                            Text(
                                text = "2. Наведите камеру телефона на QR-код и откройте страницу.",
                                color = CarColors.TextPrimary,
                                fontSize = 15.sp,
                            )
                            Text(
                                text = "3. Введите токен Яндекса, выберите Дом/Работу, загрузите камеры и нажмите «Сохранить».",
                                color = CarColors.TextPrimary,
                                fontSize = 15.sp,
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CarColors.SurfaceCardAlt)
                                    .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = state.url,
                                    color = trackColors.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val hasActivity = !state.lastActivity.isNullOrBlank()
                                if (hasActivity) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = CarColors.SuccessGreen,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = state.lastActivity ?: "Ожидаю подключение…",
                                    color = if (hasActivity) CarColors.SuccessGreen else CarColors.TextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .width(180.dp)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Готово", fontSize = 15.sp)
                                }
                                Text(
                                    text = "Сервер выключится при закрытии окна.",
                                    color = CarColors.TextMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
