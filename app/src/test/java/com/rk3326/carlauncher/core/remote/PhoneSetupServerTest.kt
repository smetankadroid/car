package com.rk3326.carlauncher.core.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class PhoneSetupServerTest {

    @Test
    fun extractYandexTokenHandlesRawAndRedirectUrls() {
        assertEquals("y0_abc123", PhoneSetupLogic.extractYandexToken("  y0_abc123  "))
        assertEquals(
            "y0_token_from_hash",
            PhoneSetupLogic.extractYandexToken(
                "https://music.yandex.ru/#access_token=y0_token_from_hash&token_type=bearer&expires_in=31536000",
            ),
        )
        assertEquals(
            "y0_token_from_query",
            PhoneSetupLogic.extractYandexToken(
                "https://example.com/cb?access_token=y0_token_from_query#frag",
            ),
        )
        assertEquals("", PhoneSetupLogic.extractYandexToken("   "))
    }

    @Test
    fun qrCodeGeneratorProducesValidSquareMatrix() {
        val matrix = QrCodeGenerator.encodeMatrix("http://192.168.1.10:8765/?t=abc123", size = 128)
        assertEquals(matrix.width, matrix.height)
        assertTrue(matrix.width >= 128)
        assertEquals(matrix.width * matrix.height, matrix.bits.size)
        assertTrue("QR matrix must have dark modules", matrix.bits.any { it })
        assertTrue("QR matrix must have light modules", matrix.bits.any { !it })
    }

    @Test
    fun serverLoopbackRoundTrip() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var capturedPatch: PhoneSetupPatch? = null
        var uploadedName: String? = null
        var uploadedBytes: ByteArray? = null

        val server = PhoneSetupServer(
            scope = scope,
            getState = {
                PhoneSetupStateDto(
                    version = "1.10.0",
                    hasYandexToken = true,
                    yandexAccountName = "driver",
                    hasTomTomKey = false,
                    homeName = "Дом",
                    speedcamSource = "База РФ",
                    speedcamCount = 1234,
                )
            },
            applyPatch = { patch ->
                capturedPatch = patch
                "OK saved"
            },
            searchPlaces = { q ->
                listOf(PlaceResultDto(name = q, subtitle = "Москва", lat = 55.75, lon = 37.61))
            },
            uploadSpeedcam = { bytes, name ->
                uploadedBytes = bytes
                uploadedName = name
                Result.success("Загружено")
            },
            onClientActivity = {},
        )

        try {
            val started = server.start(preferredPort = 0, bindHost = "127.0.0.1")
            assertTrue(started is PhoneSetupServer.StartResult.Started)
            started as PhoneSetupServer.StartResult.Started
            val base = "http://127.0.0.1:${started.port}"

            // 1. Missing token -> 403
            val conn403 = URL("$base/api/state").openConnection() as HttpURLConnection
            assertEquals(403, conn403.responseCode)
            conn403.disconnect()

            // 2. HTML page -> 200
            val connHtml = URL("$base/?t=${started.token}").openConnection() as HttpURLConnection
            assertEquals(200, connHtml.responseCode)
            val html = connHtml.inputStream.bufferedReader(Charsets.UTF_8).readText()
            assertTrue(html.contains("Настройка АвтоЛаунчера"))
            connHtml.disconnect()

            // 3. State JSON -> 200 and no raw secret token field
            val connState = URL("$base/api/state?t=${started.token}").openConnection() as HttpURLConnection
            assertEquals(200, connState.responseCode)
            val stateJson = connState.inputStream.bufferedReader(Charsets.UTF_8).readText()
            assertTrue(stateJson.contains("\"hasYandexToken\":true"))
            assertFalse(stateJson.contains("y0_"))
            assertFalse(stateJson.contains("\"yandexToken\""))
            connState.disconnect()

            // 4. POST /api/settings -> parses patch
            val patchJson = """{"yandexToken":"y0_new","autoPlayMusicOnStart":false,"dayNightMode":"AUTO_SOLAR"}"""
            val connPost = (URL("$base/api/settings?t=${started.token}").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            connPost.outputStream.use { it.write(patchJson.toByteArray(Charsets.UTF_8)) }
            assertEquals(200, connPost.responseCode)
            assertEquals("OK saved", connPost.inputStream.bufferedReader(Charsets.UTF_8).readText())
            connPost.disconnect()
            assertNotNull(capturedPatch)
            assertEquals("y0_new", capturedPatch!!.yandexToken)
            assertEquals(false, capturedPatch!!.autoPlayMusicOnStart)
            assertEquals("AUTO_SOLAR", capturedPatch!!.dayNightMode)

            // 5. POST /api/speedcam -> receives exact bytes
            val sampleFile = "IDX,X,Y,TYPE,SPEED,DIRTYPE,DIRECTION\n1,37.61,55.75,1,60,0,0\n".toByteArray(Charsets.UTF_8)
            val connCam = (URL("$base/api/speedcam?t=${started.token}&name=test.txt").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            connCam.outputStream.use { it.write(sampleFile) }
            assertEquals(200, connCam.responseCode)
            connCam.disconnect()
            assertEquals("test.txt", uploadedName)
            assertArrayEquals(sampleFile, uploadedBytes)
        } finally {
            server.stop()
            scope.cancel()
        }
    }
}
