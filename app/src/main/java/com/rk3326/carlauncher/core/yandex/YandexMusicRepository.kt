package com.rk3326.carlauncher.core.yandex

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [MusicRepository] backed by [YandexMusicApiClient], automatically falling back to
 * [DemoMusicCatalog] while no OAuth token is configured.
 */
class YandexMusicRepository(
    private val apiClient: YandexMusicApiClient,
) : MusicRepository {

    private var token: String = ""
    private var uid: Long = 0L

    private val _authState = MutableStateFlow<AuthState>(AuthState.DemoMode)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _likedTrackIds = MutableStateFlow<Set<String>>(setOf("demo-1"))
    override val likedTrackIds: StateFlow<Set<String>> = _likedTrackIds.asStateFlow()

    override val isDemoMode: Boolean
        get() = token.isBlank() || uid == 0L

    override suspend fun applyToken(token: String): AuthState {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            logout()
            return AuthState.DemoMode
        }

        _authState.value = AuthState.Checking
        val result = apiClient.getAccountStatus(trimmed)
        return result.fold(
            onSuccess = { auth ->
                this.token = trimmed
                this.uid = auth.uid
                _authState.value = auth
                // Refresh liked IDs cache for instant heart toggle status
                apiClient.getLikedTrackIds(trimmed, auth.uid).onSuccess { ids ->
                    _likedTrackIds.value = ids.toSet()
                }
                auth
            },
            onFailure = { err ->
                this.token = ""
                this.uid = 0L
                val errorState = AuthState.Error(err.message ?: "Ошибка авторизации Яндекс.Музыки")
                _authState.value = errorState
                errorState
            },
        )
    }

    override suspend fun logout() {
        token = ""
        uid = 0L
        _likedTrackIds.value = setOf("demo-1")
        _authState.value = AuthState.DemoMode
    }

    override suspend fun fetchMyWave(
        queueSeedTrackId: String?,
        stationId: String,
    ): Result<RotorBatch> {
        if (isDemoMode) {
            return Result.success(RotorBatch(batchId = "demo-batch", tracks = DemoMusicCatalog.tracks))
        }
        return apiClient.getMyWaveTracks(token, queueSeedTrackId, stationId)
    }

    override suspend fun sendWaveFeedback(
        type: String,
        trackId: String?,
        batchId: String?,
        totalPlayedSeconds: Double,
        stationId: String,
    ) {
        if (isDemoMode) return
        apiClient.sendWaveFeedback(token, type, trackId, batchId, totalPlayedSeconds, stationId)
    }

    override suspend fun fetchPlaylists(): Result<List<PlaylistSummary>> {
        if (isDemoMode) return Result.success(DemoMusicCatalog.playlists)
        return apiClient.getPlaylists(token, uid)
    }

    override suspend fun fetchPlaylistTracks(playlist: PlaylistSummary): Result<List<Track>> {
        if (isDemoMode) return Result.success(DemoMusicCatalog.tracks)
        return apiClient.getPlaylistTracks(token, playlist.ownerUid, playlist.kind)
    }

    override suspend fun fetchLikedTracks(): Result<List<Track>> {
        if (isDemoMode) {
            val liked = _likedTrackIds.value
            return Result.success(DemoMusicCatalog.tracks.filter { it.id in liked })
        }
        val idsResult = apiClient.getLikedTrackIds(token, uid)
        return idsResult.fold(
            onSuccess = { ids ->
                _likedTrackIds.value = ids.toSet()
                apiClient.getTracksByIds(token, ids.take(100))
            },
            onFailure = { Result.failure(it) },
        )
    }

    override suspend fun searchTracks(query: String): Result<List<Track>> {
        val clean = query.trim()
        if (clean.isEmpty()) return Result.success(emptyList())
        if (isDemoMode) {
            return Result.success(
                DemoMusicCatalog.tracks.filter {
                    it.title.contains(clean, ignoreCase = true) ||
                        it.artist.contains(clean, ignoreCase = true)
                },
            )
        }
        return apiClient.searchTracks(token, clean)
    }

    override suspend fun resolveStreamUrl(track: Track): Result<String> {
        if (track.isDemo || isDemoMode) {
            return Result.failure(IllegalStateException("DEMO_TRACK"))
        }
        return apiClient.resolveStreamUrl(token, track.id)
    }

    override suspend fun fetchYandexLyrics(track: Track): String? {
        if (track.isDemo || isDemoMode) return track.demoLrc
        return apiClient.fetchSyncedLyrics(token, track.id)
    }

    override suspend fun toggleLike(track: Track): Result<Boolean> {
        val currentlyLiked = track.id in _likedTrackIds.value
        val targetLiked = !currentlyLiked

        if (track.isDemo || isDemoMode) {
            _likedTrackIds.value = if (targetLiked) {
                _likedTrackIds.value + track.id
            } else {
                _likedTrackIds.value - track.id
            }
            return Result.success(targetLiked)
        }

        // Optimistic update for snappy automotive UI
        val previous = _likedTrackIds.value
        _likedTrackIds.value = if (targetLiked) previous + track.id else previous - track.id

        val apiResult = if (targetLiked) {
            apiClient.addLike(token, uid, track.likeKey)
        } else {
            apiClient.removeLike(token, uid, track.likeKey)
        }

        return apiResult.fold(
            onSuccess = { Result.success(targetLiked) },
            onFailure = { err ->
                _likedTrackIds.value = previous
                Result.failure(err)
            },
        )
    }
}
