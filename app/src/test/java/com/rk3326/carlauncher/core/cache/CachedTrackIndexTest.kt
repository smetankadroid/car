package com.rk3326.carlauncher.core.cache

import com.rk3326.carlauncher.core.yandex.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CachedTrackIndexTest {
    @Test
    fun roundTripJsonAndMruOrder() {
        val index = CachedTrackIndex(maxEntries = 2)
        index.put(CachedTrackMeta.from(Track("1", "a1", "One", "Artist A", 100_000, "https://c/1"), nowMs = 10))
        index.put(CachedTrackMeta.from(Track("2", null, "Two", "Artist B", 200_000, null), nowMs = 30))
        index.put(CachedTrackMeta.from(Track("3", "a3", "Three", "Artist C", 300_000, null), nowMs = 20))

        // Entry "1" (oldest lastUsedMs=10) must be evicted
        assertNull(index.get("1"))
        val loaded = CachedTrackIndex()
        loaded.loadJson(index.toJson())
        val all = loaded.all()
        assertEquals(listOf("2", "3"), all.map { it.id })
        assertEquals("Two", all[0].toTrack().title)
        assertEquals("Artist C", all[1].toTrack().artist)
    }
}
