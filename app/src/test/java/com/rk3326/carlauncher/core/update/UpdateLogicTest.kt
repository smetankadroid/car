package com.rk3326.carlauncher.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {
    @Test
    fun versionComparison() {
        assertTrue(UpdateLogic.isNewer("v1.9.0", "1.8.1"))
        assertTrue(UpdateLogic.isNewer("1.10.0", "1.9.9"))
        assertTrue(UpdateLogic.isNewer("2.0.0", "1.99.99"))
        assertFalse(UpdateLogic.isNewer("v1.9.0", "1.9.0"))
        assertFalse(UpdateLogic.isNewer("1.8.1", "1.9.0"))
    }

    @Test
    fun abiSelection() {
        assertEquals("arm64-v8a", UpdateLogic.abiSuffix(listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("armeabi-v7a", UpdateLogic.abiSuffix(listOf("armeabi-v7a", "armeabi")))
        assertEquals("armeabi-v7a", UpdateLogic.abiSuffix(emptyList()))
    }

    @Test
    fun parseReleaseSelectsMatchingApk() {
        val json = """
            {
              "tag_name": "v1.9.0",
              "body": "Офлайн песни и обновления",
              "html_url": "https://github.com/smetankadroid/car/releases/tag/v1.9.0",
              "assets": [
                {"name": "car-launcher-v1.9.0-rk3326-armeabi-v7a.apk", "browser_download_url": "https://example.com/32.apk"},
                {"name": "car-launcher-v1.9.0-pixel-arm64-v8a.apk", "browser_download_url": "https://example.com/64.apk"}
              ]
            }
        """.trimIndent()
        val pixel = UpdateLogic.parseRelease(json, listOf("arm64-v8a"))
        assertNotNull(pixel)
        assertEquals("1.9.0", pixel!!.version)
        assertEquals("https://example.com/64.apk", pixel.apkUrl)

        val headUnit = UpdateLogic.parseRelease(json, listOf("armeabi-v7a"))
        assertEquals("https://example.com/32.apk", headUnit!!.apkUrl)
    }
}
