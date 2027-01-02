package com.rk3326.carlauncher.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.rk3326.carlauncher.core.yandex.AuthState
import com.rk3326.carlauncher.core.yandex.MusicFeedSection
import com.rk3326.carlauncher.core.yandex.PlaylistSummary
import com.rk3326.carlauncher.core.yandex.Track
import com.rk3326.carlauncher.core.yandex.WaveStation
import com.rk3326.carlauncher.ui.MainViewModel
import com.rk3326.carlauncher.ui.components.TrackCoverArt
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import kotlinx.coroutines.delay

@Composable
fun LibrarySheet(
    viewModel: MainViewModel,
    showBackButton: Boolean,
    initialSection: MusicFeedSection = MusicFeedSection.MY_WAVE,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val activeStation by viewModel.activeWaveStation.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedTrackIds.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracksList.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLibraryLoading.collectAsStateWithLifecycle()
    val offlineTracks by viewModel.offlineTracks.collectAsStateWithLifecycle()
    val cacheStats by viewModel.trackCacheStats.collectAsStateWithLifecycle()
    val likedDownloadProgress by viewModel.likedDownloadProgress.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    var section by remember(initialSection) { mutableStateOf(initialSection) }
    var searchQuery by remember { mutableStateOf("") }

    // Live debounced track search in Yandex Music
    LaunchedEffect(searchQuery, section) {
        if (section == MusicFeedSection.SEARCH) {
            val trimmed = searchQuery.trim()
            if (trimmed.length >= 2) {
                delay(450L)
                viewModel.searchTracks(trimmed)
            }
        }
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
                .padding(horizontal = 22.dp, vertical = 18.dp),
        ) {
            // Header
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
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = "Яндекс.Музыка",
                    color = CarColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(6.dp))

                // Horizontally scrollable pill tabs
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MusicFeedSection.entries.forEach { tab ->
                        val selected = tab == section
                        Box(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(if (selected) trackColors.accent else Color(0x14FFFFFF))
                                .clickable {
                                    section = tab
                                    when (tab) {
                                        MusicFeedSection.LIKED -> viewModel.refreshLikedTracks()
                                        MusicFeedSection.PLAYLISTS -> viewModel.refreshPlaylists()
                                        else -> Unit
                                    }
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tab.labelRu,
                                color = if (selected) trackColors.onAccent else CarColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(trackColors.accent.copy(alpha = 0.14f))
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Настройки входа",
                        tint = trackColors.accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x16FFFFFF))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = CarColors.TextSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            if (authState is AuthState.DemoMode) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(trackColors.musicCardElevated.copy(alpha = 0.85f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Демо-режим. Войдите по OAuth-токену для Моей волны, лайков и плейлистов.",
                        color = CarColors.TextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text("Войти")
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (section) {
                MusicFeedSection.MY_WAVE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WaveStation.entries.forEach { station ->
                                val selected = station == activeStation
                                Box(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            if (selected) trackColors.accent.copy(alpha = 0.24f) else Color(0x10FFFFFF),
                                        )
                                        .clickable {
                                            viewModel.loadMyWaveAndPlay(autoPlay = true, station = station)
                                        }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = station.labelRu,
                                        color = if (selected) trackColors.accent else CarColors.TextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0x14FFFFFF))
                                .clickable {
                                    viewModel.loadMyWaveAndPlay(autoPlay = true, station = activeStation)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Обновить волну",
                                tint = CarColors.TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    TrackList(
                        tracks = queue,
                        currentTrackId = currentTrack?.id,
                        likedIds = likedIds,
                        isLoading = isLoading,
                        onToggleLike = { viewModel.toggleLikeTrack(it) },
                        onSelect = { idx ->
                            viewModel.playFromQueue(queue, idx)
                            onDismiss()
                        },
                    )
                }

                MusicFeedSection.LIKED -> {
                    TrackList(
                        tracks = likedTracks,
                        currentTrackId = currentTrack?.id,
                        likedIds = likedIds,
                        isLoading = isLoading,
                        onToggleLike = { viewModel.toggleLikeTrack(it) },
                        onSelect = { idx ->
                            viewModel.playFromQueue(likedTracks, idx)
                            onDismiss()
                        },
                    )
                }

                MusicFeedSection.PLAYLISTS -> {
                    PlaylistGrid(
                        playlists = playlists,
                        isLoading = isLoading,
                        onSelect = { pl ->
                            viewModel.openPlaylist(pl)
                            onDismiss()
                        },
                    )
                }


                MusicFeedSection.OFFLINE -> {
                    val usedMb = (cacheStats.usedBytes / (1024L * 1024L)).toInt()
                    val limitMb = (cacheStats.limitBytes / (1024L * 1024L)).toInt()
                    val progress = likedDownloadProgress
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x12FFFFFF))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = null,
                            tint = trackColors.accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Сохранено песен: ${offlineTracks.size}" +
                                    if (!isOnline) " • Нет сети" else "",
                                color = CarColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Кэш: $usedMb МБ из $limitMb МБ",
                                color = CarColors.TextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(19.dp))
                                .background(trackColors.accent.copy(alpha = 0.2f))
                                .clickable { viewModel.downloadLikedTracks() }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = trackColors.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (progress != null) "Стоп (${progress.first}/${progress.second})" else "Скачать любимые",
                                    color = trackColors.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (offlineTracks.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x18FFFFFF))
                                    .clickable { viewModel.clearTrackCache() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Очистить кэш",
                                    tint = CarColors.TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    TrackList(
                        tracks = offlineTracks,
                        currentTrackId = currentTrack?.id,
                        likedIds = likedIds,
                        isLoading = false,
                        emptyHint = "Пока нет сохранённых песен.\nВключайте музыку онлайн — она кэшируется сама — или нажмите «Скачать любимые».",
                        onToggleLike = { viewModel.toggleLikeTrack(it) },
                        onSelect = { idx ->
                            viewModel.playOfflineTrack(idx)
                            onDismiss()
                        },
                    )
                }

                MusicFeedSection.SEARCH -> {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text("Исполнитель, песня или альбом…", color = CarColors.TextSecondary)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = CarColors.TextSecondary,
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Очистить",
                                    tint = CarColors.TextSecondary,
                                    modifier = Modifier.clickable { searchQuery = "" },
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { viewModel.searchTracks(searchQuery) },
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = trackColors.accent.copy(alpha = 0.6f),
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = CarColors.TextPrimary,
                            unfocusedTextColor = CarColors.TextPrimary,
                            focusedContainerColor = Color(0x1AFFFFFF),
                            unfocusedContainerColor = Color(0x12FFFFFF),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TrackList(
                        tracks = searchResults,
                        currentTrackId = currentTrack?.id,
                        likedIds = likedIds,
                        isLoading = isLoading,
                        emptyHint = if (searchQuery.isBlank()) "Начните вводить название трека или артиста" else "Ничего не найдено",
                        onToggleLike = { viewModel.toggleLikeTrack(it) },
                        onSelect = { idx ->
                            viewModel.playFromQueue(searchResults, idx)
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackList(
    tracks: List<Track>,
    currentTrackId: String?,
    likedIds: Set<String>,
    isLoading: Boolean,
    emptyHint: String = "Список пуст",
    onToggleLike: (Track) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val trackColors = LocalTrackColors.current
    if (isLoading && tracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = trackColors.accent)
        }
        return
    }
    if (tracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyHint, color = CarColors.TextSecondary, fontSize = 16.sp)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(tracks, key = { idx, t -> "${t.id}-$idx" }) { index, track ->
            val isPlayingNow = track.id == currentTrackId
            val isLiked = track.id in likedIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isPlayingNow) trackColors.accent.copy(alpha = 0.14f) else Color(0x0BFFFFFF))
                    .clickable { onSelect(index) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackCoverArt(
                    track = track,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (isPlayingNow) trackColors.accent else CarColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = if (isPlayingNow) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        color = CarColors.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isPlayingNow) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = trackColors.accent,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { onToggleLike(track) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Лайк",
                        tint = if (isLiked) Color(0xFFFF4D7D) else CarColors.TextSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistGrid(
    playlists: List<PlaylistSummary>,
    isLoading: Boolean,
    onSelect: (PlaylistSummary) -> Unit,
) {
    val trackColors = LocalTrackColors.current
    if (isLoading && playlists.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = trackColors.accent)
        }
        return
    }
    if (playlists.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Плейлисты не найдены", color = CarColors.TextSecondary, fontSize = 16.sp)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 148.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(playlists, key = { "${it.ownerUid}-${it.kind}" }) { playlist ->
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onSelect(playlist) }
                    .padding(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(CarColors.SurfaceCardAlt),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!playlist.coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = playlist.coverUrl,
                            contentDescription = playlist.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = trackColors.accent.copy(alpha = 0.7f),
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = playlist.title,
                    color = CarColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${playlist.trackCount} треков",
                    color = CarColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
        }
    }
}
