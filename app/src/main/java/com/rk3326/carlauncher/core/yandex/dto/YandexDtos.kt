package com.rk3326.carlauncher.core.yandex.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AccountStatusEnvelope(
    val result: AccountStatusResult? = null,
)

@Serializable
data class AccountStatusResult(
    val account: AccountDto? = null,
)

@Serializable
data class AccountDto(
    val uid: Long? = null,
    val login: String? = null,
    val displayName: String? = null,
    val fullName: String? = null,
)

@Serializable
data class RotorTracksEnvelope(
    val result: RotorTracksResult? = null,
)

@Serializable
data class RotorTracksResult(
    val batchId: String? = null,
    val sequence: List<RotorSequenceItem> = emptyList(),
)

@Serializable
data class RotorSequenceItem(
    val type: String? = null,
    val track: TrackDto? = null,
)

@Serializable
data class TrackDto(
    val id: String? = null,
    val title: String? = null,
    val durationMs: Long? = null,
    val coverUri: String? = null,
    val ogImage: String? = null,
    val artists: List<ArtistDto> = emptyList(),
    val albums: List<AlbumDto> = emptyList(),
    val available: Boolean = true,
)

@Serializable
data class ArtistDto(
    val id: Long? = null,
    val name: String? = null,
)

@Serializable
data class AlbumDto(
    val id: Long? = null,
    val title: String? = null,
    val coverUri: String? = null,
)

@Serializable
data class PlaylistsListEnvelope(
    val result: List<PlaylistDto> = emptyList(),
)

@Serializable
data class PlaylistDetailEnvelope(
    val result: PlaylistDto? = null,
)

@Serializable
data class PlaylistDto(
    val kind: Long? = null,
    val uid: Long? = null,
    val title: String? = null,
    val trackCount: Int = 0,
    val cover: CoverDto? = null,
    val ogImage: String? = null,
    val owner: OwnerDto? = null,
    val tracks: List<TrackShortItem> = emptyList(),
)

@Serializable
data class OwnerDto(
    val uid: Long? = null,
    val name: String? = null,
)

@Serializable
data class CoverDto(
    val uri: String? = null,
    @SerialName("itemsUri") val itemsUri: List<String> = emptyList(),
)

@Serializable
data class TrackShortItem(
    val id: Long? = null,
    val track: TrackDto? = null,
)

@Serializable
data class LikesTracksEnvelope(
    val result: LikesTracksResult? = null,
)

@Serializable
data class LikesTracksResult(
    val library: LikesLibraryDto? = null,
)

@Serializable
data class LikesLibraryDto(
    val uid: Long? = null,
    val tracks: List<LikedTrackRef> = emptyList(),
)

@Serializable
data class LikedTrackRef(
    val id: String? = null,
    val albumId: String? = null,
)

@Serializable
data class TracksBatchEnvelope(
    val result: List<TrackDto> = emptyList(),
)

@Serializable
data class SearchEnvelope(
    val result: SearchResult? = null,
)

@Serializable
data class SearchResult(
    val tracks: SearchTracksPage? = null,
)

@Serializable
data class SearchTracksPage(
    val results: List<TrackDto> = emptyList(),
)

@Serializable
data class DownloadInfoEnvelope(
    val result: List<DownloadInfoDto> = emptyList(),
)

@Serializable
data class DownloadInfoDto(
    val codec: String? = null,
    val gain: Boolean = false,
    val preview: Boolean = false,
    val downloadInfoUrl: String? = null,
    val direct: Boolean = false,
    val bitrateInKbps: Int = 0,
)

@Serializable
data class DownloadInfoPayloadDto(
    val host: String? = null,
    val path: String? = null,
    val ts: String? = null,
    val s: String? = null,
)

@Serializable
data class LyricsInfoEnvelope(
    val result: LyricsInfoDto? = null,
)

@Serializable
data class LyricsInfoDto(
    val downloadUrl: String? = null,
    val lyricId: Long? = null,
    val hasRights: Boolean = false,
)
