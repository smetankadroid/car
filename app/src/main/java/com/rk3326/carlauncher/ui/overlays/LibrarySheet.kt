package com.rk3326.carlauncher.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk3326.carlauncher.core.yandex.AuthState
import com.rk3326.carlauncher.core.yandex.MusicFeedSection
import com.rk3326.carlauncher.core.yandex.PlaylistSummary
import com.rk3326.carlauncher.core.yandex.Track
import com.rk3326.carlauncher.ui.MainViewModel
import com.rk3326.carlauncher.ui.components.TrackCoverArt
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors

@Composable
fun LibrarySheet(
    viewModel: MainViewModel,
    showBackButton: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracksList.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLibraryLoading.collectAsStateWithLifecycle()

    var section by remember { mutableStateOf(MusicFeedSection.MY_WAVE) }
    var searchQuery by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9070A0F))
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(CarColors.SurfaceCard)
                .border(1.dp, CarColors.SurfaceBorder, RoundedCornerShape(28.dp))
                .padding(20.dp),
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
                    text = "Яндекс.Музыка",
                    color = CarColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.weight(1f))

                // Tabs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MusicFeedSection.entries.forEach { tab ->
                        val selected = tab == section
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) trackColors.accent else CarColors.SurfaceCardAlt)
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
                            )
                        }
                    }
                }

                IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Настройки входа",
                        tint = trackColors.accent,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = CarColors.TextSecondary,
                    )
                }
            }

            if (authState is AuthState.DemoMode) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(trackColors.musicCardElevated)
                        .border(1.dp, trackColors.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Активен демо-режим с готовым караоке LRC. Войдите по OAuth-токену для «Моей волны» и плейлистов.",
                        color = CarColors.TextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Войти")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (section) {
                MusicFeedSection.MY_WAVE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Текущая очередь (${queue.size})",
                            color = CarColors.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Button(
                            onClick = {
                                viewModel.loadMyWaveAndPlay(autoPlay = true)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Обновить Мою волну")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TrackList(
                        tracks = queue,
                        isLoading = isLoading,
                        onSelect = { idx ->
                            viewModel.playFromQueue(queue, idx)
                            onDismiss()
                        },
                    )
                }

                MusicFeedSection.LIKED -> {
                    TrackList(
                        tracks = likedTracks,
                        isLoading = isLoading,
                        onSelect = { idx ->
                            viewModel.playFromQueue(likedTracks, idx)
                            onDismiss()
                        },
                    )
                }

                MusicFeedSection.PLAYLISTS -> {
                    PlaylistList(
                        playlists = playlists,
                        isLoading = isLoading,
                        onSelect = { pl ->
                            viewModel.openPlaylist(pl)
                            onDismiss()
                        },
                    )
                }

                MusicFeedSection.SEARCH -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Исполнитель или название трека…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = trackColors.accent,
                                unfocusedBorderColor = CarColors.SurfaceBorder,
                                focusedTextColor = CarColors.TextPrimary,
                                unfocusedTextColor = CarColors.TextPrimary,
                                focusedContainerColor = CarColors.SurfaceCardAlt,
                                unfocusedContainerColor = CarColors.SurfaceCardAlt,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { viewModel.searchTracks(searchQuery) },
                            modifier = Modifier.height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text("Найти")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    TrackList(
                        tracks = searchResults,
                        isLoading = isLoading,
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
    isLoading: Boolean,
    onSelect: (Int) -> Unit,
) {
    if (isLoading && tracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (tracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Список пуст", color = CarColors.TextSecondary, fontSize = 16.sp)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(tracks, key = { idx, t -> "${t.id}-$idx" }) { index, track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CarColors.SurfaceCardAlt)
                    .clickable { onSelect(index) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackCoverArt(
                    track = track,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = CarColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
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
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Играть",
                    tint = CarColors.TextSecondary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaylistList(
    playlists: List<PlaylistSummary>,
    isLoading: Boolean,
    onSelect: (PlaylistSummary) -> Unit,
) {
    if (isLoading && playlists.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (playlists.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Плейлисты не найдены", color = CarColors.TextSecondary, fontSize = 16.sp)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(playlists, key = { "${it.ownerUid}-${it.kind}" }) { playlist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CarColors.SurfaceCardAlt)
                    .clickable { onSelect(playlist) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CarColors.SurfaceCard),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = CarColors.TextSecondary)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.title,
                        color = CarColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${playlist.trackCount} треков",
                        color = CarColors.TextSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}
