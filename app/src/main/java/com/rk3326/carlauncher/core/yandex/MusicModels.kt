package com.rk3326.carlauncher.core.yandex

data class Track(
    val id: String,
    val albumId: String?,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val coverUrl: String?,
    val isDemo: Boolean = false,
    val demoAccentHex: Long = 0xFF7CC4FF,
    val demoSecondaryHex: Long = 0xFF2B4162,
    val demoLrc: String? = null,
) {
    /** Key accepted by Yandex likes endpoints (`trackId:albumId` or `trackId`). */
    val likeKey: String
        get() = if (!albumId.isNullOrBlank()) "$id:$albumId" else id
}

data class PlaylistSummary(
    val kind: Long,
    val ownerUid: Long,
    val title: String,
    val trackCount: Int,
    val coverUrl: String?,
)

sealed interface AuthState {
    data object DemoMode : AuthState
    data object Checking : AuthState
    data class Authenticated(val uid: Long, val displayName: String) : AuthState
    data class Error(val message: String) : AuthState
}

enum class MusicFeedSection(val labelRu: String) {
    MY_WAVE("Моя волна"),
    LIKED("Мне нравится"),
    PLAYLISTS("Плейлисты"),
    SEARCH("Поиск"),
    OFFLINE("Офлайн песни"),
}

enum class WaveStation(val stationId: String, val labelRu: String) {
    MY_WAVE("user:onyourwave", "Моя волна"),
    DRIVING("activity:driving", "В дорогу"),
    ENERGETIC("mood:energetic", "Бодрое"),
    CALM("mood:calm", "Спокойное"),
}

data class RotorBatch(
    val batchId: String?,
    val tracks: List<Track>,
)
