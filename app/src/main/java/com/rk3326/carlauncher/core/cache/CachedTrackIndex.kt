package com.rk3326.carlauncher.core.cache

import com.rk3326.carlauncher.core.yandex.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class CachedTrackMeta(
    val id: String,
    val albumId: String? = null,
    val title: String,
    val artist: String,
    val durationMs: Long = 0L,
    val coverUrl: String? = null,
    val lastUsedMs: Long = 0L,
) {
    fun toTrack(): Track = Track(
        id = id,
        albumId = albumId,
        title = title,
        artist = artist,
        durationMs = durationMs,
        coverUrl = coverUrl,
    )

    companion object {
        fun from(track: Track, nowMs: Long): CachedTrackMeta = CachedTrackMeta(
            id = track.id,
            albumId = track.albumId,
            title = track.title,
            artist = track.artist,
            durationMs = track.durationMs,
            coverUrl = track.coverUrl,
            lastUsedMs = nowMs,
        )
    }
}

/**
 * In-memory metadata index (which tracks we have ever streamed/cached) with JSON persistence.
 * Whether the audio bytes are really present is decided by the cache itself, not by this index.
 */
class CachedTrackIndex(private val maxEntries: Int = 2_000) {
    private val entries = LinkedHashMap<String, CachedTrackMeta>()

    @Synchronized
    fun put(meta: CachedTrackMeta) {
        entries.remove(meta.id)
        entries[meta.id] = meta
        while (entries.size > maxEntries) {
            val oldest = entries.values.minByOrNull { it.lastUsedMs } ?: break
            entries.remove(oldest.id)
        }
    }

    @Synchronized
    fun remove(id: String) {
        entries.remove(id)
    }

    @Synchronized
    fun clear() = entries.clear()

    /** Most recently used first. */
    @Synchronized
    fun all(): List<CachedTrackMeta> = entries.values.sortedByDescending { it.lastUsedMs }

    @Synchronized
    fun get(id: String): CachedTrackMeta? = entries[id]

    @Synchronized
    fun toJson(): String = json.encodeToString(ListSerializer(CachedTrackMeta.serializer()), entries.values.toList())

    @Synchronized
    fun loadJson(text: String) {
        entries.clear()
        if (text.isBlank()) return
        runCatching {
            json.decodeFromString(ListSerializer(CachedTrackMeta.serializer()), text)
        }.getOrDefault(emptyList()).forEach { entries[it.id] = it }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
