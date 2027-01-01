package com.rk3326.carlauncher.core.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.abs

@Serializable
data class LrcLibResponse(
    val id: Long? = null,
    @SerialName("trackName") val trackName: String? = null,
    @SerialName("artistName") val artistName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean = false,
    @SerialName("plainLyrics") val plainLyrics: String? = null,
    @SerialName("syncedLyrics") val syncedLyrics: String? = null,
)

/**
 * Fallback client querying the free LRCLIB API:
 * 1. Exact lookup via `/api/get`
 * 2. Search fallback via `/api/search` preferring `syncedLyrics` closest to `durationSeconds`
 * 3. Plain unsynced lyrics only as a last resort when no synced LRC exists anywhere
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
        val cleanArtist = artistName.trim()
        val cleanTrack = trackName.trim()
        if (cleanArtist.isBlank() || cleanTrack.isBlank()) return@withContext null

        val exact = fetchExact(cleanArtist, cleanTrack, durationSeconds)
        if (!exact?.syncedLyrics.isNullOrBlank()) {
            return@withContext exact!!.syncedLyrics
        }

        val searchItems = fetchSearch(cleanArtist, cleanTrack)
        val bestSynced = searchItems
            .filter { !it.syncedLyrics.isNullOrBlank() }
            .minByOrNull { item ->
                val d = item.duration ?: return@minByOrNull Double.MAX_VALUE
                if (durationSeconds > 0) abs(d - durationSeconds) else 0.0
            }
        if (bestSynced != null) {
            return@withContext bestSynced.syncedLyrics
        }

        when {
            !exact?.plainLyrics.isNullOrBlank() -> exact!!.plainLyrics
            else -> searchItems.firstOrNull { !it.plainLyrics.isNullOrBlank() }?.plainLyrics
        }
    }

    private fun fetchExact(
        artistName: String,
        trackName: String,
        durationSeconds: Int,
    ): LrcLibResponse? = runCatching {
        val urlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("artist_name", artistName)
            .addQueryParameter("track_name", trackName)
        if (durationSeconds > 0) {
            urlBuilder.addQueryParameter("duration", durationSeconds.toString())
        }
        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body?.string() ?: return@use null
            json.decodeFromString<LrcLibResponse>(body)
        }
    }.getOrNull()

    private fun fetchSearch(
        artistName: String,
        trackName: String,
    ): List<LrcLibResponse> = runCatching {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", trackName)
            .addQueryParameter("artist_name", artistName)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val body = response.body?.string() ?: return@use emptyList()
            json.decodeFromString<List<LrcLibResponse>>(body)
        }
    }.getOrDefault(emptyList())

    companion object {
        private const val USER_AGENT = "CarLauncherRK3326/1.2 (Android)"
    }
}
