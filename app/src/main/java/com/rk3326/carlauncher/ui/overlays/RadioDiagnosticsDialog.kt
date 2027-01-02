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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.core.radio.CapturedBroadcastEvent
import com.rk3326.carlauncher.core.radio.CustomRadioMapping
import com.rk3326.carlauncher.core.radio.FmRadioState
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Live head-unit FM broadcast & MediaSession scanner ("Поиск broadcast'ов радио").
 * Lets the user capture undocumented MCU intents, auto-fill custom action/extra mappings, or copy logs.
 */
@Composable
fun RadioDiagnosticsDialog(
    fmState: FmRadioState,
    capturedEvents: List<CapturedBroadcastEvent>,
    activeMediaSessions: List<String>,
    customMapping: CustomRadioMapping,
    hasNotificationListener: Boolean,
    showBackButton: Boolean,
    onOpenStockRadio: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onRefreshSessions: () -> Unit,
    onSimulateTestBroadcast: () -> Unit,
    onClearEvents: () -> Unit,
    onSaveCustomMapping: (CustomRadioMapping) -> Unit,
    onCopyToast: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val clipboard = LocalClipboardManager.current

    var listenAction by remember(customMapping) { mutableStateOf(customMapping.listenAction) }
    var freqKey by remember(customMapping) { mutableStateOf(customMapping.freqExtraKey) }
    var stationKey by remember(customMapping) { mutableStateOf(customMapping.stationExtraKey) }
    var nextAction by remember(customMapping) { mutableStateOf(customMapping.nextAction) }
    var prevAction by remember(customMapping) { mutableStateOf(customMapping.prevAction) }
    var toggleAction by remember(customMapping) { mutableStateOf(customMapping.toggleAction) }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE8070A0F))
            .padding(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(CarColors.SurfaceCard)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(28.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = null,
                    tint = trackColors.accent,
                    modifier = Modifier.size(24.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Поиск broadcast'ов FM-радио",
                        color = CarColors.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Статус: ${fmState.frequencyLabel} ${if (fmState.stationName.isNotBlank()) "• ${fmState.stationName}" else ""} (${fmState.sourceDriver.ifBlank { "ожидание" }})",
                        color = CarColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = CarColors.TextSecondary)
                }
            }

            // Action toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onRefreshSessions()
                        onOpenStockRadio()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Открыть радио", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onSimulateTestBroadcast,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Text("Тест 104.2 FM", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val logText = buildString {
                            appendLine("RadioPkg: ${fmState.stockRadioPackage}")
                            appendLine("Sessions: ${activeMediaSessions.joinToString()}")
                            capturedEvents.forEach { ev ->
                                appendLine("[${timeFmt.format(Date(ev.timestampMs))}] ${ev.action} extras=${ev.extras}")
                            }
                        }
                        clipboard.setText(AnnotatedString(logText))
                        onCopyToast()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Копировать", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onClearEvents,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Очистить", fontSize = 12.sp, maxLines = 1)
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Left: Captured broadcasts & MediaSessions
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CarColors.SurfaceCardAlt)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "MediaSessions: ${if (hasNotificationListener) activeMediaSessions.size else "нет доступа"}",
                            color = if (hasNotificationListener) CarColors.SuccessGreen else CarColors.WarningAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (!hasNotificationListener) {
                            Text(
                                text = "Разрешить →",
                                color = trackColors.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable(onClick = onOpenNotificationListenerSettings),
                            )
                        }
                    }
                    if (activeMediaSessions.isNotEmpty()) {
                        Text(
                            text = activeMediaSessions.joinToString(" • "),
                            color = CarColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = "Пойманные broadcast'ы (${capturedEvents.size}) — тап заполняет форму:",
                        color = CarColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )

                    if (capturedEvents.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Откройте штатное радио и переключите станцию — события появятся здесь.",
                                color = CarColors.TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(capturedEvents, key = { "${it.timestampMs}_${it.action}" }) { ev ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CarColors.SurfaceCard)
                                        .clickable {
                                            listenAction = ev.action
                                            val fGuess = ev.extras.keys.firstOrNull {
                                                it.contains("freq", ignoreCase = true)
                                            }
                                            val sGuess = ev.extras.keys.firstOrNull {
                                                it.contains("ps", ignoreCase = true) ||
                                                    it.contains("rds", ignoreCase = true) ||
                                                    it.contains("name", ignoreCase = true) ||
                                                    it.contains("title", ignoreCase = true) ||
                                                    it.contains("station", ignoreCase = true)
                                            }
                                            if (fGuess != null) freqKey = fGuess
                                            if (sGuess != null) stationKey = sGuess
                                        }
                                        .padding(10.dp),
                                ) {
                                    Text(
                                        text = "${timeFmt.format(Date(ev.timestampMs))}  ${ev.action}",
                                        color = trackColors.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!ev.parsedFrequency.isNullOrBlank() || !ev.parsedStation.isNullOrBlank()) {
                                        Text(
                                            text = "Распознано: ${ev.parsedFrequency.orEmpty()} ${ev.parsedStation.orEmpty()}".trim(),
                                            color = CarColors.SuccessGreen,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    if (ev.extras.isNotEmpty()) {
                                        Text(
                                            text = ev.extras.entries.joinToString(", ") { "${it.key}=${it.value}" },
                                            color = CarColors.TextSecondary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Right: Custom mapping editor
                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CarColors.SurfaceCardAlt)
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Своя привязка MCU (если не определилось само):",
                        color = CarColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    CompactMappingField("Action (приём)", listenAction, "com.vendor.radio.UPDATE") { listenAction = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactMappingField(
                            "Ключ частоты",
                            freqKey,
                            "freq",
                            Modifier.weight(1f),
                        ) { freqKey = it }
                        CompactMappingField(
                            "Ключ RDS",
                            stationKey,
                            "ps",
                            Modifier.weight(1f),
                        ) { stationKey = it }
                    }
                    CompactMappingField("Action «След. станция»", nextAction, "com.vendor.radio.NEXT") { nextAction = it }
                    CompactMappingField("Action «Пред. станция»", prevAction, "com.vendor.radio.PREV") { prevAction = it }
                    CompactMappingField("Action «Пауза/Звук»", toggleAction, "com.vendor.radio.MUTE") { toggleAction = it }

                    Button(
                        onClick = {
                            onSaveCustomMapping(
                                CustomRadioMapping(
                                    listenAction = listenAction.trim(),
                                    freqExtraKey = freqKey.trim(),
                                    stationExtraKey = stationKey.trim(),
                                    nextAction = nextAction.trim(),
                                    prevAction = prevAction.trim(),
                                    toggleAction = toggleAction.trim(),
                                ),
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                    ) {
                        Text("Сохранить привязку")
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactMappingField(
    label: String,
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    val trackColors = LocalTrackColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
        placeholder = { Text(placeholder, fontSize = 11.sp, color = CarColors.TextMuted) },
        singleLine = true,
        textStyle = TextStyle(fontSize = 12.sp, fontFamily = FontFamily.Monospace),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = trackColors.accent,
            unfocusedBorderColor = CarColors.SurfaceBorder,
            focusedTextColor = CarColors.TextPrimary,
            unfocusedTextColor = CarColors.TextPrimary,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}
