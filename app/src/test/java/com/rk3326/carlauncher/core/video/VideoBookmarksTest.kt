package com.rk3326.carlauncher.core.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoBookmarksTest {
    @Test
    fun defaultsIncludeRutubeAndVkVideo() {
        assertEquals(listOf("rutube", "vkvideo"), VideoBookmarks.defaults.map { it.id })
        assertEquals("https://rutube.ru", VideoBookmarks.defaults[0].url)
        assertEquals("https://vkvideo.ru", VideoBookmarks.defaults[1].url)
    }

    @Test
    fun normalizeAndValidateUrls() {
        assertEquals("https://rutube.ru", VideoBookmarks.normalizeUrl("  rutube.ru  "))
        assertEquals("http://example.com/video", VideoBookmarks.normalizeUrl("http://example.com/video"))
        assertEquals("https://vkvideo.ru/@club123", VideoBookmarks.normalizeUrl("https://vkvideo.ru/@club123"))
        assertNull(VideoBookmarks.normalizeUrl(""))
        assertNull(VideoBookmarks.normalizeUrl("not a url"))
        assertNull(VideoBookmarks.normalizeUrl("javascript:alert(1)"))
        assertNull(VideoBookmarks.normalizeUrl("intent://foo#Intent;end"))
        assertNull(VideoBookmarks.normalizeUrl("file:///etc/passwd"))
        assertNull(VideoBookmarks.normalizeUrl("localhost"))
    }

    @Test
    fun titleFromUrlAndAdBlocking() {
        assertEquals("Rutube.ru", VideoBookmarks.titleFromUrl("https://www.rutube.ru/video/1"))
        assertEquals("Vkvideo.ru", VideoBookmarks.titleFromUrl("https://m.vkvideo.ru"))
        assertTrue(VideoBookmarks.isAllowedNavigationUrl("https://rutube.ru"))
        assertFalse(VideoBookmarks.isAllowedNavigationUrl("intent://open"))
        assertTrue(VideoBookmarks.isBlockedAdUrl("https://pagead2.googlesyndication.com/pagead/js"))
        assertTrue(VideoBookmarks.isBlockedAdUrl("https://an.yandex.ru/system/context.js"))
        assertFalse(VideoBookmarks.isBlockedAdUrl("https://rutube.ru/video/123"))
    }

    @Test
    fun customSerializationRoundTripDropsBuiltIns() {
        val mixed = VideoBookmarks.defaults + VideoBookmark("c1", "Мой сайт", "https://example.com/v")
        val json = VideoBookmarks.serializeCustom(mixed)
        val loaded = VideoBookmarks.parseCustom(json)
        assertEquals(1, loaded.size)
        assertEquals("c1", loaded[0].id)
        assertEquals("Мой сайт", loaded[0].title)
        assertEquals("https://example.com/v", loaded[0].url)
    }
}
