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
 * Right main card:
 * Karaoke (synchronized LRC) is ENABLED by default with large, high-contrast automotive typography.
 * Automatically scales cleanly for compact phone landscape (< 460dp height) while preserving RK3326 sizes.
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
        val coverSize = if (compact) 46.dp else 62.dp
        val titleSize = if (compact) 17.sp else 22.sp
        val artistSize = if (compact) 13.sp else 16.sp
        val headerBtnSize = if (compact) 42.dp else 48.dp
        val headerIconSize = if (compact) 20.dp else 24.dp
        val seekHeight = if (compact) 36.dp else 48.dp
        val timerSize = if (compact) 13.sp else 16.sp
        val sourceSize = if (compact) 11.sp else 13.sp
        val strokeDp = if (compact) 4.5.dp else 5.5.dp

        val waveStroke = remember(density, strokeDp) {
            with(density) {
                Stroke(width = strokeDp.toPx(), cap = StrokeCap.Round)
            }
        }
        val cardGradient = remember(trackColors.musicCardElevated, trackColors.musicCardBg) {
            Brush.verticalGradient(
                listOf(
                    trackColors.musicCardElevated.copy(alpha = 0.55f),
                    trackColors.musicCardBg,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cardCorner))
                .background(cardGradient)
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(cardCorner))
                .padding(horizontal = hPad, vertical = vPad),
        ) {
            // Top header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(if (compact) 16.dp else 20.dp))
                    .background(trackColors.musicCardElevated.copy(alpha = 0.72f))
                    .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(if (compact) 16.dp else 20.dp))
                    .clickable(onClick = onOpenLibrary)
                    .padding(if (compact) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackCoverArt(
                    track = track,
                    modifier = Modifier
                        .size(coverSize)
                        .clip(RoundedCornerShape(if (compact) 12.dp else 16.dp)),
                )
                Spacer(modifier = Modifier.width(if (compact) 10.dp else 14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track?.title ?: "Нет трека",
                        color = CarColors.TextPrimary,
                        fontSize = titleSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(if (compact) 1.dp else 2.dp))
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
                                fontSize = if (compact) 10.sp else 11.sp,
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
                Box(
                    modifier = Modifier
                        .size(headerBtnSize)
                        .clip(RoundedCornerShape(if (compact) 13.dp else 16.dp))
                        .background(if (karaokeEnabled) trackColors.accent.copy(alpha = 0.22f) else Color(0x14FFFFFF))
                        .clickable(onClick = onToggleKaraoke),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (karaokeEnabled) Icons.Rounded.Lyrics else Icons.Rounded.Album,
                        contentDescription = "Переключить караоке",
                        tint = if (karaokeEnabled) trackColors.accent else CarColors.TextSecondary,
                        modifier = Modifier.size(headerIconSize),
                    )
                }
                Spacer(modifier = Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .size(headerBtnSize)
                        .clip(RoundedCornerShape(if (compact) 13.dp else 16.dp))
                        .background(Color(0x14FFFFFF))
                        .clickable(onClick = onOpenLibrary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = "Библиотека и Моя волна",
                        tint = CarColors.TextSecondary,
                        modifier = Modifier.size(headerIconSize),
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))

            // Center karaoke area
            val showLyrics = karaokeEnabled && lyricsDoc.lines.isNotEmpty()
            Crossfade(
                targetState = showLyrics,
                animationSpec = tween(280),
                label = "lyricsCoverSwitch",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { displayLyrics ->
                if (displayLyrics) {
                    SyncedLyricsView(
                        lyricsDoc = lyricsDoc,
                        compact = compact,
                        fadeColor = trackColors.musicCardBg,
                        positionMsProvider = { playbackState.positionMs },
                        onLineTap = onSeek,
                    )
                } else {
                    FallbackCoverView(
                        track = track,
                        statusText = when {
                            isLyricsLoading && karaokeEnabled -> "Поиск текста…"
                            !karaokeEnabled -> "Режим обложки"
                            else -> "Текст не найден"
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))

            // Bottom wavy seek bar + tabular timers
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
                        trackColor = trackColors.musicCardElevated,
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
                            fontSize = sourceSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            textAlign = TextAlign.Center,
                        )
                    } else if (lyricsDoc.source != "none" && karaokeEnabled) {
                        Text(
                            text = when (lyricsDoc.source) {
                                "yandex" -> "Яндекс LRC"
                                "lrclib" -> "LRCLIB"
                                "cache" -> "Кэш LRC"
                                "demo" -> "Демо LRC"
                                else -> "LRC"
                            },
                            color = trackColors.accent.copy(alpha = 0.8f),
                            fontSize = sourceSize,
                            fontWeight = FontWeight.SemiBold,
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
private fun SyncedLyricsView(
    lyricsDoc: LrcDocument,
    compact: Boolean,
    fadeColor: Color,
    positionMsProvider: () -> Long,
    onLineTap: (Long) -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val listState = rememberLazyListState()

    val activeIndex by remember(lyricsDoc) {
        derivedStateOf {
            if (!lyricsDoc.isSynced) 0
            else LrcParser.findActiveLineIndex(lyricsDoc.lines, positionMsProvider())
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val scrollOffsetPx = -(constraints.maxHeight / 3)

        LaunchedEffect(activeIndex, lyricsDoc.lines.size, scrollOffsetPx) {
            if (lyricsDoc.isSynced && activeIndex >= 0 && activeIndex < lyricsDoc.lines.size) {
                listState.animateScrollToItem(index = activeIndex, scrollOffset = scrollOffsetPx)
            }
        }

        val activeSize = if (compact) 22.sp else 30.sp
        val activeLineH = if (compact) 28.sp else 37.sp
        val upcomingSize = if (compact) 16.sp else 22.sp
        val upcomingLineH = if (compact) 22.sp else 29.sp
        val pastSize = if (compact) 15.sp else 20.sp
        val pastLineH = if (compact) 20.sp else 27.sp
        val spacing = if (compact) 10.dp else 16.dp
        val vPadding = if (compact) 40.dp else 64.dp

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = vPadding, horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            itemsIndexed(
                items = lyricsDoc.lines,
                key = { index, line -> "$index-${line.timeMs}" },
            ) { index, line ->
                val isActive = lyricsDoc.isSynced && index == activeIndex
                val isPast = lyricsDoc.isSynced && activeIndex >= 0 && index < activeIndex

                val textColor = when {
                    isActive -> Color.White
                    isPast -> Color(0x5CA2AEC2)
                    else -> Color(0xBDE6EDF8)
                }
                val fontSize = when {
                    isActive -> activeSize
                    isPast -> pastSize
                    else -> upcomingSize
                }
                val lineHeight = when {
                    isActive -> activeLineH
                    isPast -> pastLineH
                    else -> upcomingLineH
                }
                val fontWeight = when {
                    isActive -> FontWeight.ExtraBold
                    isPast -> FontWeight.Medium
                    else -> FontWeight.SemiBold
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (compact) 14.dp else 18.dp))
                        .background(if (isActive) trackColors.accent.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable {
                            if (lyricsDoc.isSynced) onLineTap(line.timeMs)
                        }
                        .padding(
                            horizontal = if (isActive) 10.dp else 8.dp,
                            vertical = if (isActive) (if (compact) 8.dp else 12.dp) else 3.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(if (compact) 24.dp else 32.dp)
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

        // Subtle edge fade gradients (zero blur cost)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(if (compact) 18.dp else 24.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(fadeColor.copy(alpha = 0.72f), Color.Transparent),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(if (compact) 18.dp else 24.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, fadeColor.copy(alpha = 0.90f)),
                    ),
                ),
        )
    }
}

@Composable
private fun FallbackCoverView(
    track: Track?,
    statusText: String,
) {
    val trackColors = LocalTrackColors.current
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TrackCoverArt(
            track = track,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(vertical = 12.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(24.dp)),
        )
        Text(
            text = statusText,
            color = trackColors.accent.copy(alpha = 0.85f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun TrackCoverArt(
    track: Track?,
    modifier: Modifier = Modifier,
) {
    val trackColors = LocalTrackColors.current
    val gradient = remember(track?.id, track?.demoAccentHex, track?.demoSecondaryHex) {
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
