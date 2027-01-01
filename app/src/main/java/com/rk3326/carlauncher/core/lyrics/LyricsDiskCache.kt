package com.rk3326.carlauncher.core.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * SHA-256 keyed LRC disk cache with LRU eviction (default 200 files).
 */
class LyricsDiskCache(
    private val cacheDir: File,
    private val maxEntries: Int = 200,
) {
    suspend fun get(key: String): String? = withContext(Dispatchers.IO) {
        val file = fileForKey(key)
        if (!file.exists()) return@withContext null
        runCatching {
            file.setLastModified(System.currentTimeMillis())
            file.readText(Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun put(key: String, lrcText: String) = withContext(Dispatchers.IO) {
        if (lrcText.isBlank()) return@withContext
        runCatching {
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val file = fileForKey(key)
            file.writeText(lrcText, Charsets.UTF_8)
            evictIfNeeded()
        }
    }

    private fun fileForKey(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        val hex = buildString(digest.size * 2) {
            for (b in digest) {
                val i = b.toInt() and 0xFF
                append(HEX_CHARS[i ushr 4])
                append(HEX_CHARS[i and 0x0F])
            }
        }
        return File(cacheDir, "$hex.lrc")
    }

    private fun evictIfNeeded() {
        val files = cacheDir.listFiles { f -> f.isFile && f.extension == "lrc" } ?: return
        if (files.size <= maxEntries) return
        val sorted = files.sortedBy { it.lastModified() }
        val toRemove = sorted.size - maxEntries
        for (i in 0 until toRemove) {
            sorted[i].delete()
        }
    }

    companion object {
        private const val HEX_CHARS = "0123456789abcdef"

        fun makeKey(artist: String, title: String, durationSec: Int): String {
            return "v2|${artist.trim().lowercase()}|${title.trim().lowercase()}|$durationSec"
        }
    }
}
