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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.core.system.BrightnessPreset
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun BrightnessPopup(
    brightnessLevel: Float,
    mcuDimEnabled: Boolean,
    hasWriteSettings: Boolean,
    onChangeBrightness: (Float) -> Unit,
    onToggleMcuDim: (Boolean) -> Unit,
    onOpenWriteSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier
                .padding(start = 180.dp, end = 24.dp)
                .widthIn(min = 380.dp, max = 500.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(CarColors.SurfaceCard)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(28.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Яркость экрана",
                    color = CarColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${(brightnessLevel * 100f).roundToInt()}%",
                        color = trackColors.accent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = CarColors.TextSecondary,
                        )
                    }
                }
            }

            // Presets: День / Вечер / Ночь
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BrightnessPreset.entries.forEach { preset ->
                    val selected = abs(brightnessLevel - preset.level) < 0.08f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) trackColors.accent else CarColors.SurfaceCardAlt)
                            .clickable { onChangeBrightness(preset.level) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = preset.labelRu,
                            color = if (selected) trackColors.onAccent else CarColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Slider(
                value = brightnessLevel,
                onValueChange = onChangeBrightness,
                valueRange = 0.05f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = trackColors.accent,
                    activeTrackColor = trackColors.accent,
                    inactiveTrackColor = CarColors.SurfaceCardAlt,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Программное затемнение (MCU)",
                        color = CarColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Помогает, если магнитола игнорирует системную яркость",
                        color = CarColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                Switch(checked = mcuDimEnabled, onCheckedChange = onToggleMcuDim)
            }

            if (!hasWriteSettings) {
                Spacer(modifier = Modifier.height(2.dp))
                Button(
                    onClick = onOpenWriteSettings,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Разрешить системную яркость (WRITE_SETTINGS)")
                }
            }
        }
    }
}
