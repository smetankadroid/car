package com.rk3326.carlauncher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk3326.carlauncher.core.system.ClockState
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Sleek Coolwalk-style single-column left dock.
 * Adapts automatically between RK3326 widescreen (>= 460dp tall) and compact phone landscape (< 460dp tall).
 */
@Composable
fun LeftRail(
    clockFlow: StateFlow<ClockState>,
    brightnessLevel: Float,
    isPlaying: Boolean,
    isLiked: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenBrightness: () -> Unit,
    onOpenApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColors = LocalTrackColors.current

    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val compact = maxHeight < 460.dp

        val railCorner = if (compact) 22.dp else 26.dp
        val vPad = if (compact) 8.dp else 14.dp
        val hPad = if (compact) 4.dp else 6.dp
        val stackSpacing = if (compact) 5.dp else 10.dp
        val clockSize = if (compact) 18.sp else 23.sp
        val dateSize = if (compact) 9.sp else 11.sp
        val playSize = if (compact) 46.dp else 58.dp
        val playIconSize = if (compact) 26.dp else 32.dp
        val btnSize = if (compact) 40.dp else 48.dp
        val btnIconSize = if (compact) 20.dp else 24.dp
        val likeIconSize = if (compact) 20.dp else 24.dp
        val brightW = if (compact) 48.dp else 58.dp
        val brightH = if (compact) 42.dp else 50.dp
        val brightIconSize = if (compact) 16.dp else 20.dp
        val brightFontSize = if (compact) 10.sp else 11.sp
        val appsSize = if (compact) 44.dp else 54.dp
        val appsIconSize = if (compact) 24.dp else 28.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .clip(RoundedCornerShape(railCorner))
                .background(CarColors.SurfaceCard)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(railCorner))
                .padding(horizontal = hPad, vertical = vPad),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Isolated clock composable — only recomposes once per minute on ACTION_TIME_TICK
            ClockHeader(
                clockFlow = clockFlow,
                timeSize = clockSize,
                dateSize = dateSize,
            )

            // Single-column vertical media controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(stackSpacing),
            ) {
                RailIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    onClick = onPrevious,
                    iconSize = btnIconSize,
                    modifier = Modifier.size(btnSize),
                )

                // Morphing Play/Pause button: Circle (paused) <-> Rounded square (playing)
                val cornerRadius by animateDpAsState(
                    targetValue = if (isPlaying) {
                        if (compact) 14.dp else 18.dp
                    } else {
                        playSize / 2
                    },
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
                        .size(playSize)
                        .clip(RoundedCornerShape(cornerRadius))
                        .background(playBgColor)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Пауза" else "Воспроизведение",
                        tint = playIconColor,
                        modifier = Modifier.size(playIconSize),
                    )
                }

                RailIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Следующий трек",
                    onClick = onNext,
                    iconSize = btnIconSize,
                    modifier = Modifier.size(btnSize),
                )

                val likeTint by animateColorAsState(
                    targetValue = if (isLiked) Color(0xFFFF4D7D) else CarColors.TextSecondary,
                    animationSpec = tween(200),
                    label = "likeTint",
                )
                val likeBg by animateColorAsState(
                    targetValue = if (isLiked) Color(0x2EFF4D7D) else CarColors.SurfaceCardAlt,
                    animationSpec = tween(200),
                    label = "likeBg",
                )
                Box(
                    modifier = Modifier
                        .size(btnSize)
                        .clip(CircleShape)
                        .background(likeBg)
                        .clickable(onClick = onToggleLike),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Лайк в Яндексе",
                        tint = likeTint,
                        modifier = Modifier.size(likeIconSize),
                    )
                }
            }

            // Bottom utility stack: Brightness & Apps
            Column(
                verticalArrangement = Arrangement.spacedBy(stackSpacing),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .size(width = brightW, height = brightH)
                        .clip(RoundedCornerShape(if (compact) 13.dp else 16.dp))
                        .background(CarColors.SurfaceCardAlt)
                        .clickable(onClick = onOpenBrightness),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Brightness6,
                        contentDescription = "Яркость",
                        tint = CarColors.WarningAmber,
                        modifier = Modifier.size(brightIconSize),
                    )
                    Text(
                        text = "${(brightnessLevel * 100f).roundToInt()}%",
                        color = CarColors.TextPrimary,
                        fontSize = brightFontSize,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(appsSize)
                        .clip(RoundedCornerShape(if (compact) 15.dp else 18.dp))
                        .background(trackColors.musicCardElevated)
                        .border(
                            1.dp,
                            trackColors.accent.copy(alpha = 0.45f),
                            RoundedCornerShape(if (compact) 15.dp else 18.dp),
                        )
                        .clickable(onClick = onOpenApps),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = "Приложения",
                        tint = trackColors.accent,
                        modifier = Modifier.size(appsIconSize),
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockHeader(
    clockFlow: StateFlow<ClockState>,
    timeSize: TextUnit,
    dateSize: TextUnit,
) {
    val clock by clockFlow.collectAsStateWithLifecycle()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = clock.timeText,
            color = CarColors.TextPrimary,
            fontSize = timeSize,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        Text(
            text = clock.dateText,
            color = CarColors.TextSecondary,
            fontSize = dateSize,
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
    iconSize: Dp,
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
            modifier = Modifier.size(iconSize),
        )
    }
}
