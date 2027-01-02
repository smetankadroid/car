package com.rk3326.carlauncher.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rk3326.carlauncher.core.audio.PlaybackState
import com.rk3326.carlauncher.core.lyrics.LrcDocument
import com.rk3326.carlauncher.core.lyrics.LrcParser
import com.rk3326.carlauncher.core.yandex.Track
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import java.util.Locale

/**
 * Right main card with two crisp modes:
 * 1. Karaoke mode: compact header + top-anchored synced LRC (current line always at top, upcoming lines below).
 * 2. Cover showcase mode: pure untouched hero artwork + clean bottom row with title/artist & circular icon buttons.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KaraokeMusicCard(
    track: Track?,
    playbackState: PlaybackState,
    lyricsDoc: LrcDocument,
    isLyricsLoading: Boolean,
    karaokeEnabled: Boolean,
    isDemoMode: Boolean,
    onOpenLibrary: () -> Unit,
    onToggleKaraoke: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColors = LocalTrackColors.current
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val compact = maxHeight < 460.dp

        val cardCorner = if (compact) 24.dp else 28.dp
        val hPad = if (compact) 12.dp else 16.dp
        val vPad = if (compact) 10.dp else 14.dp
        val actionBtnSize = if (compact) 34.dp else 38.dp
        val actionIconSize = if (compact) 18.dp else 20.dp
        val seekHeight = if (compact) 34.dp else 44.dp
        val timerSize = if (compact) 13.sp else 15.sp
        val strokeDp = if (compact) 4.5.dp else 5.5.dp

        val waveStroke = remember(density, strokeDp) {
            with(density) {
                Stroke(width = strokeDp.toPx(), cap = StrokeCap.Round)
            }
        }
        val cardGradient = remember(trackColors.musicCardElevated, trackColors.musicCardBg) {
            Brush.verticalGradient(
                listOf(
                    trackColors.musicCardElevated.copy(alpha = 0.62f),
                    trackColors.musicCardBg,
                ),
            )
        }

        val hasLyrics = lyricsDoc.lines.isNotEmpty()
        val showLyricsMode = karaokeEnabled && hasLyrics

        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cardCorner))
                .background(cardGradient)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(cardCorner))
                .padding(horizontal = hPad, vertical = vPad),
        ) {
            Crossfade(
                targetState = showLyricsMode,
                animationSpec = tween(260),
                label = "musicCardMode",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { displayLyrics ->
                if (displayLyrics) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        KaraokeCompactHeader(
                            track = track,
                            compact = compact,
                            isDemoMode = isDemoMode,
                            btnSize = actionBtnSize,
                            iconSize = actionIconSize,
                            onOpenLibrary = onOpenLibrary,
                            onToggleKaraoke = onToggleKaraoke,
                        )
                        Spacer(modifier = Modifier.height(if (compact) 8.dp else 12.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            SyncedLyricsView(
                                lyricsDoc = lyricsDoc,
                                positionMs = playbackState.positionMs,
                                compact = compact,
                                fadeColor = trackColors.musicCardBg,
                                onLineTap = onSeek,
                            )
                        }
                    }
                } else {
                    CoverShowcaseView(
                        track = track,
                        compact = compact,
                        isDemoMode = isDemoMode,
                        hasLyrics = hasLyrics,
                        btnSize = actionBtnSize,
                        iconSize = actionIconSize,
                        onOpenLibrary = onOpenLibrary,
                        onToggleKaraoke = onToggleKaraoke,
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))

            // Bottom wavy seek bar + clean timers
            val durationMs = playbackState.durationMs.coerceAtLeast(1L)
            val fraction = (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(seekHeight)
                        .pointerInput(durationMs) {
                            detectTapGestures { offset ->
                                val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onSeek((ratio * durationMs).toLong())
                            }
                        }
                        .pointerInput(durationMs) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onSeek((ratio * durationMs).toLong())
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LinearWavyProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp),
                        color = trackColors.accent,
                        trackColor = Color(0x28FFFFFF),
                        stroke = waveStroke,
                        trackStroke = waveStroke,
                        amplitude = { if (playbackState.isPlaying) 1f else 0f },
                        waveSpeed = if (playbackState.isPlaying) {
                            WavyProgressIndicatorDefaults.LinearDeterminateWavelength
                        } else {
                            0.dp
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatTimeMs(playbackState.positionMs),
                        color = CarColors.TextSecondary,
                        fontSize = timerSize,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    if (!playbackState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = playbackState.errorMessage,
                            color = CarColors.OverspeedRed,
                            fontSize = if (compact) 11.sp else 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                    Text(
                        text = formatTimeMs(playbackState.durationMs),
                        color = CarColors.TextSecondary,
                        fontSize = timerSize,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

@Composable
private fun KaraokeCompactHeader(
    track: Track?,
    compact: Boolean,
    isDemoMode: Boolean,
    btnSize: Dp,
    iconSize: Dp,
    onOpenLibrary: () -> Unit,
    onToggleKaraoke: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val coverSize = if (compact) 44.dp else 56.dp
    val titleSize = if (compact) 16.sp else 20.sp
    val artistSize = if (compact) 13.sp else 15.sp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compact) 16.dp else 20.dp))
            .background(Color(0x18FFFFFF))
            .clickable(onClick = onOpenLibrary)
            .padding(if (compact) 7.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackCoverArt(
            track = track,
            modifier = Modifier
                .size(coverSize)
                .clip(RoundedCornerShape(if (compact) 12.dp else 14.dp)),
        )
        Spacer(modifier = Modifier.width(if (compact) 10.dp else 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track?.title ?: "Нет трека",
                color = CarColors.TextPrimary,
                fontSize = titleSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track?.artist ?: "Откройте библиотеку",
                    color = CarColors.TextSecondary,
                    fontSize = artistSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isDemoMode) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ДЕМО",
                        color = trackColors.onAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(trackColors.accent)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        LabeledMusicChip(
            icon = Icons.Rounded.Album,
            label = "Обложка",
            active = false,
            compact = compact,
            onClick = onToggleKaraoke,
        )
        Spacer(modifier = Modifier.width(6.dp))
        CircularLibraryButton(
            btnSize = btnSize,
            iconSize = iconSize,
            onClick = onOpenLibrary,
        )
    }
}

@Composable
private fun CoverShowcaseView(
    track: Track?,
    compact: Boolean,
    isDemoMode: Boolean,
    hasLyrics: Boolean,
    btnSize: Dp,
    iconSize: Dp,
    onOpenLibrary: () -> Unit,
    onToggleKaraoke: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val coverCorner = if (compact) 20.dp else 24.dp
    val titleSize = if (compact) 18.sp else 22.sp
    val artistSize = if (compact) 13.sp else 15.sp

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Pure, untouched album artwork (ZERO overlays blocking the art!)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = if (compact) 2.dp else 4.dp, bottom = if (compact) 8.dp else 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            TrackCoverArt(
                track = track,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(coverCorner))
                    .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(coverCorner))
                    .clickable(onClick = onOpenLibrary),
            )
        }

        // Balanced bottom metadata + crystal-clear controls row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenLibrary),
            ) {
                Text(
                    text = track?.title ?: "Нет трека",
                    color = CarColors.TextPrimary,
                    fontSize = titleSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = track?.artist ?: "Откройте библиотеку",
                        color = CarColors.TextSecondary,
                        fontSize = artistSize,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isDemoMode) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ДЕМО",
                            color = trackColors.onAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(trackColors.accent)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (hasLyrics) {
                LabeledMusicChip(
                    icon = Icons.Rounded.Lyrics,
                    label = "Текст",
                    active = true,
                    compact = compact,
                    onClick = onToggleKaraoke,
                )
                Spacer(modifier = Modifier.width(6.dp))
                CircularLibraryButton(
                    btnSize = btnSize,
                    iconSize = iconSize,
                    onClick = onOpenLibrary,
                )
            } else {
                LabeledMusicChip(
                    icon = Icons.Rounded.LibraryMusic,
                    label = "Музыка",
                    active = false,
                    compact = compact,
                    onClick = onOpenLibrary,
                )
            }
        }
    }
}

@Composable
private fun LabeledMusicChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val height = if (compact) 34.dp else 38.dp
    val bg = if (active) trackColors.accent.copy(alpha = 0.22f) else Color(0x18FFFFFF)
    val fg = if (active) trackColors.accent else CarColors.TextPrimary
    Row(
        modifier = Modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(bg)
            .border(
                1.dp,
                if (active) trackColors.accent.copy(alpha = 0.55f) else Color(0x1EFFFFFF),
                RoundedCornerShape(height / 2),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(if (compact) 16.dp else 18.dp),
        )
        Text(
            text = label,
            color = fg,
            fontSize = if (compact) 12.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun CircularLibraryButton(
    btnSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(btnSize)
            .clip(CircleShape)
            .background(Color(0x18FFFFFF))
            .border(1.dp, Color(0x1EFFFFFF), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = "Яндекс.Музыка",
            tint = CarColors.TextSecondary,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun SyncedLyricsView(
    lyricsDoc: LrcDocument,
    positionMs: Long,
    compact: Boolean,
    fadeColor: Color,
    onLineTap: (Long) -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val listState = rememberLazyListState()
    val livePositionMs by rememberUpdatedState(positionMs)

    val activeIndex by remember(lyricsDoc) {
        derivedStateOf {
            if (!lyricsDoc.isSynced) -1
            else LrcParser.findActiveLineIndex(lyricsDoc.lines, livePositionMs)
        }
    }

    // Top-anchored karaoke: current active line ALWAYS scrolls straight to the top,
    // revealing all upcoming lines clearly underneath!
    LaunchedEffect(activeIndex, lyricsDoc.lines.size) {
        if (lyricsDoc.isSynced && activeIndex >= 0 && activeIndex < lyricsDoc.lines.size) {
            listState.animateScrollToItem(index = activeIndex, scrollOffset = 0)
        }
    }

    val activeSize = if (compact) 21.sp else 28.sp
    val activeLineH = if (compact) 27.sp else 35.sp
    val upcomingSize = if (compact) 16.sp else 21.sp
    val upcomingLineH = if (compact) 22.sp else 28.sp
    val pastSize = if (compact) 15.sp else 19.sp
    val pastLineH = if (compact) 20.sp else 25.sp
    val spacing = if (compact) 10.dp else 14.dp

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 160.dp, start = 2.dp, end = 2.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            itemsIndexed(
                items = lyricsDoc.lines,
                key = { index, line -> "$index-${line.timeMs}" },
            ) { index, line ->
                val isActive = lyricsDoc.isSynced && index == activeIndex
                val isPast = lyricsDoc.isSynced && activeIndex >= 0 && index < activeIndex

                val textColor = when {
                    !lyricsDoc.isSynced -> Color(0xD4EDF2FA)
                    isActive -> Color.White
                    isPast -> Color(0x45A2AEC2)
                    else -> Color(0xD4EDF2FA)
                }
                val fontSize = when {
                    !lyricsDoc.isSynced -> upcomingSize
                    isActive -> activeSize
                    isPast -> pastSize
                    else -> upcomingSize
                }
                val lineHeight = when {
                    !lyricsDoc.isSynced -> upcomingLineH
                    isActive -> activeLineH
                    isPast -> pastLineH
                    else -> upcomingLineH
                }
                val fontWeight = when {
                    !lyricsDoc.isSynced -> FontWeight.Medium
                    isActive -> FontWeight.ExtraBold
                    isPast -> FontWeight.Medium
                    else -> FontWeight.SemiBold
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (compact) 14.dp else 16.dp))
                        .background(if (isActive) trackColors.accent.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable(enabled = lyricsDoc.isSynced) {
                            onLineTap(line.timeMs)
                        }
                        .padding(
                            horizontal = if (isActive) 10.dp else 6.dp,
                            vertical = if (isActive) (if (compact) 8.dp else 10.dp) else 2.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(if (compact) 24.dp else 30.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(trackColors.accent),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = line.text.ifBlank { "• • •" },
                        color = textColor,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = fontWeight,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Bottom-only smooth fade so upcoming lines disappear gracefully (top line stays razor sharp!)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(28.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, fadeColor),
                    ),
                ),
        )
    }
}

@Composable
fun TrackCoverArt(
    track: Track?,
    modifier: Modifier = Modifier,
) {
    val trackColors = LocalTrackColors.current
    val gradient = remember(
        track?.id,
        track?.demoAccentHex,
        track?.demoSecondaryHex,
        trackColors.accent,
        trackColors.musicCardElevated,
    ) {
        val c1 = if (track != null && track.isDemo) Color(track.demoAccentHex.toInt()) else trackColors.accent
        val c2 = if (track != null && track.isDemo) Color(track.demoSecondaryHex.toInt()) else trackColors.musicCardElevated
        Brush.linearGradient(listOf(c1, c2))
    }

    Box(
        modifier = modifier.background(gradient),
        contentAlignment = Alignment.Center,
    ) {
        if (!track?.coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = track?.coverUrl,
                contentDescription = track?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxSize(0.45f),
            )
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}
