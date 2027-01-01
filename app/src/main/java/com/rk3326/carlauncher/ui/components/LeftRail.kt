package com.rk3326.carlauncher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk3326.carlauncher.core.system.ClockState
import com.rk3326.carlauncher.core.system.VolumeState
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Narrow left rail (~10–11% width) placed for easy reach of the driver's right hand.
 * Zero Back button on the home screen (head unit provides a hardware back button).
 */
@Composable
fun LeftRail(
    clockFlow: StateFlow<ClockState>,
    volumeState: VolumeState,
    brightnessLevel: Float,
    isPlaying: Boolean,
    isLiked: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onVolumeDown: () -> Unit,
    onVolumeUp: () -> Unit,
    onOpenBrightness: () -> Unit,
    onOpenApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColors = LocalTrackColors.current

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(28.dp))
            .background(CarColors.SurfaceCard)
            .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(28.dp))
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Isolated clock composable — only recomposes once per minute on ACTION_TIME_TICK
        ClockHeader(clockFlow = clockFlow)

        // Media transport block
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Morphing Play/Pause button: Circle (paused) <-> Rounded square (playing)
            val cornerRadius by animateDpAsState(
                targetValue = if (isPlaying) 18.dp else 32.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "playPauseMorph",
            )
            val playBgColor by animateColorAsState(
                targetValue = if (isPlaying) trackColors.accent else trackColors.musicCardElevated,
                animationSpec = tween(250),
                label = "playBg",
            )
            val playIconColor by animateColorAsState(
                targetValue = if (isPlaying) trackColors.onAccent else CarColors.TextPrimary,
                animationSpec = tween(250),
                label = "playFg",
            )

            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(playBgColor)
                    .clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Пауза" else "Воспроизведение",
                    tint = playIconColor,
                    modifier = Modifier.size(34.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RailIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    onClick = onPrevious,
                    modifier = Modifier.size(48.dp),
                )
                RailIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Следующий трек",
                    onClick = onNext,
                    modifier = Modifier.size(48.dp),
                )
            }

            val likeTint by animateColorAsState(
                targetValue = if (isLiked) Color(0xFFFF4F79) else CarColors.TextSecondary,
                animationSpec = tween(200),
                label = "likeTint",
            )
            val likeBg by animateColorAsState(
                targetValue = if (isLiked) Color(0x33FF4F79) else CarColors.SurfaceCardAlt,
                animationSpec = tween(200),
                label = "likeBg",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(likeBg)
                    .clickable(onClick = onToggleLike),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Лайк в Яндексе",
                    tint = likeTint,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        // Volume control block (+ / level / -)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(CarColors.SurfaceCardAlt)
                .padding(vertical = 4.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactStepButton(
                    icon = Icons.Rounded.Remove,
                    contentDescription = "Тише",
                    onClick = onVolumeDown,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = CarColors.TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = volumeState.current.toString(),
                        color = CarColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                CompactStepButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Громче",
                    onClick = onVolumeUp,
                )
            }
        }

        // Bottom quick buttons: Brightness & Apps
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CarColors.SurfaceCardAlt)
                    .clickable(onClick = onOpenBrightness)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Brightness6,
                    contentDescription = "Яркость",
                    tint = CarColors.WarningAmber,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "${(brightnessLevel * 100f).roundToInt()}%",
                    color = CarColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(trackColors.musicCardElevated)
                    .border(1.dp, trackColors.accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenApps),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = "Приложения",
                    tint = trackColors.accent,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun ClockHeader(clockFlow: StateFlow<ClockState>) {
    val clock by clockFlow.collectAsStateWithLifecycle()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = clock.timeText,
            color = CarColors.TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        Text(
            text = clock.dateText,
            color = CarColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun RailIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(CarColors.SurfaceCardAlt)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = CarColors.TextPrimary,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun CompactStepButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = CarColors.TextPrimary,
            modifier = Modifier.size(24.dp),
        )
    }
}
