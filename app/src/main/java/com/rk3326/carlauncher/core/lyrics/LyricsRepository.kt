package com.rk3326.carlauncher.core.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coordinates lyrics resolution:
 * 1. Disk cache
 * 2. Yandex synced LRC (when available via provider lambda)
 * 3. LRCLIB fallback API
 * 4. Built-in demo LRC (if provided)
 */
class LyricsRepository(
    private val diskCache: LyricsDiskCache,
    private val lrcLibClient: LrcLibClient,
) {
    suspend fun loadLyrics(
        trackId: String,
        artist: String,
        title: String,
        durationMs: Long,
        demoLrc: String? = null,
        yandexLyricsProvider: (suspend () -> String?)? = null,
    ): LrcDocument = withContext(Dispatchers.Default) {
        val durationSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
        val cacheKey = LyricsDiskCache.makeKey(artist, title, durationSec)

        // Demo track short-circuit
        if (!demoLrc.isNullOrBlank()) {
            return@withContext LrcParser.parse(demoLrc, source = "demo")
        }

        // 1. Disk cache
        val cached = diskCache.get(cacheKey)
        if (!cached.isNullOrBlank()) {
            val doc = LrcParser.parse(cached, source = "cache")
            if (doc.lines.isNotEmpty()) return@withContext doc
        }

        // 2. Yandex Music API LRC
        val yandexRaw = yandexLyricsProvider?.let { provider ->
            runCatching { provider() }.getOrNull()
        }
        if (!yandexRaw.isNullOrBlank()) {
            val doc = LrcParser.parse(yandexRaw, source = "yandex")
            if (doc.lines.isNotEmpty()) {
                diskCache.put(cacheKey, yandexRaw)
                return@withContext doc
            }
        }

        // 3. LRCLIB fallback
        val lrcLibRaw = lrcLibClient.fetchLyrics(
            artistName = artist,
            trackName = title,
            durationSeconds = durationSec,
        )
        if (!lrcLibRaw.isNullOrBlank()) {
            val doc = LrcParser.parse(lrcLibRaw, source = "lrclib")
            if (doc.lines.isNotEmpty()) {
                diskCache.put(cacheKey, lrcLibRaw)
                return@withContext doc
            }
        }

        LrcDocument.EMPTY
    }
}
