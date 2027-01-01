package com.rk3326.carlauncher.core.yandex

import kotlinx.coroutines.flow.StateFlow

interface MusicRepository {
    val authState: StateFlow<AuthState>
    val likedTrackIds: StateFlow<Set<String>>
    val isDemoMode: Boolean

    suspend fun applyToken(token: String): AuthState
    suspend fun logout()

    suspend fun fetchMyWave(
        queueSeedTrackId: String? = null,
        stationId: String = WaveStation.MY_WAVE.stationId,
    ): Result<RotorBatch>

    suspend fun sendWaveFeedback(
        type: String,
        trackId: String?,
        batchId: String?,
        totalPlayedSeconds: Double = 0.0,
        stationId: String = WaveStation.MY_WAVE.stationId,
    )

    suspend fun fetchPlaylists(): Result<List<PlaylistSummary>>
    suspend fun fetchPlaylistTracks(playlist: PlaylistSummary): Result<List<Track>>
    suspend fun fetchLikedTracks(): Result<List<Track>>
    suspend fun searchTracks(query: String): Result<List<Track>>

    suspend fun resolveStreamUrl(track: Track): Result<String>
    suspend fun fetchYandexLyrics(track: Track): String?
    suspend fun toggleLike(track: Track): Result<Boolean>
}
