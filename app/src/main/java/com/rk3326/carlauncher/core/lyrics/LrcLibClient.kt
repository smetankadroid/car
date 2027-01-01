package com.rk3326.carlauncher.core.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class LrcLibResponse(
    val id: Long? = null,
    @SerialName("trackName") val trackName: String? = null,
    @SerialName("artistName") val artistName: String? = null,
    val instrumental: Boolean = false,
    @SerialName("plainLyrics") val plainLyrics: String? = null,
    @SerialName("syncedLyrics") val syncedLyrics: String? = null,
)

/**
 * Fallback client querying the free LRCLIB API (`https://lrclib.net/api/get`).
 */
class LrcLibClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
) {
    suspend fun fetchLyrics(
        artistName: String,
        trackName: String,
        durationSeconds: Int,
    ): String? = withContext(Dispatchers.IO) {
        if (artistName.isBlank() || trackName.isBlank()) return@withContext null

        runCatching {
            val urlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("artist_name", artistName.trim())
                .addQueryParameter("track_name", trackName.trim())
            if (durationSeconds > 0) {
                urlBuilder.addQueryParameter("duration", durationSeconds.toString())
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "RK3326CarLauncher/1.0 (Android 11)")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val dto = json.decodeFromString<LrcLibResponse>(body)
                when {
                    !dto.syncedLyrics.isNullOrBlank() -> dto.syncedLyrics
                    !dto.plainLyrics.isNullOrBlank() -> dto.plainLyrics
                    else -> null
                }
            }
        }.getOrNull()
    }
}
