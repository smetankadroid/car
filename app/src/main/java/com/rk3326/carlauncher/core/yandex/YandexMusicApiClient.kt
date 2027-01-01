package com.rk3326.carlauncher.core.yandex

import android.util.Base64
import com.rk3326.carlauncher.core.yandex.dto.AccountStatusEnvelope
import com.rk3326.carlauncher.core.yandex.dto.DownloadInfoEnvelope
import com.rk3326.carlauncher.core.yandex.dto.DownloadInfoPayloadDto
import com.rk3326.carlauncher.core.yandex.dto.LikesTracksEnvelope
import com.rk3326.carlauncher.core.yandex.dto.LyricsInfoEnvelope
import com.rk3326.carlauncher.core.yandex.dto.PlaylistDetailEnvelope
import com.rk3326.carlauncher.core.yandex.dto.PlaylistsListEnvelope
import com.rk3326.carlauncher.core.yandex.dto.RotorTracksEnvelope
import com.rk3326.carlauncher.core.yandex.dto.SearchEnvelope
import com.rk3326.carlauncher.core.yandex.dto.TrackDto
import com.rk3326.carlauncher.core.yandex.dto.TracksBatchEnvelope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.security.MessageDigest
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Lightweight Kotlin client for the unofficial Yandex Music API (MarshalX/yandex-music-api endpoints).
 * All operations execute on [Dispatchers.IO]. No secrets are hardcoded — OAuth token is supplied at runtime.
 */
class YandexMusicApiClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
) {
    suspend fun getAccountStatus(token: String): Result<AuthState.Authenticated> = withContext(Dispatchers.IO) {
        runCatching {
            val body = executeGet("$BASE_URL/account/status", token)
            val env = json.decodeFromString<AccountStatusEnvelope>(body)
            val account = env.result?.account ?: error("Пустой ответ account/status")
            val uid = account.uid ?: error("Не удалось получить uid аккаунта")
            val display = account.displayName
                ?.takeIf { it.isNotBlank() }
                ?: account.fullName?.takeIf { it.isNotBlank() }
                ?: account.login
                ?: "ID $uid"
            AuthState.Authenticated(uid = uid, displayName = display)
        }
    }

    suspend fun getMyWaveTracks(
        token: String,
        queueSeedTrackId: String? = null,
        stationId: String = WaveStation.MY_WAVE.stationId,
    ): Result<RotorBatch> = withContext(Dispatchers.IO) {
        val primary = fetchStationTracks(token, queueSeedTrackId, stationId)
        if (primary.isSuccess && primary.getOrNull()?.tracks?.isNotEmpty() == true) {
            return@withContext primary
        }
        if (stationId != WaveStation.MY_WAVE.stationId) {
            return@withContext fetchStationTracks(token, queueSeedTrackId, WaveStation.MY_WAVE.stationId)
        }
        primary
    }

    private fun fetchStationTracks(
        token: String,
        queueSeedTrackId: String?,
        stationId: String,
    ): Result<RotorBatch> = runCatching {
        val urlBuilder = "$BASE_URL/rotor/station/$stationId/tracks".toHttpUrl().newBuilder()
            .addQueryParameter("settings2", "true")
        if (!queueSeedTrackId.isNullOrBlank()) {
            urlBuilder.addQueryParameter("queue", queueSeedTrackId)
        }
        val body = executeGet(urlBuilder.build().toString(), token)
        val env = json.decodeFromString<RotorTracksEnvelope>(body)
        val result = env.result ?: error("Пустой ответ волны")
        val tracks = result.sequence.mapNotNull { it.track?.toDomain() }
        RotorBatch(batchId = result.batchId, tracks = tracks)
    }

    suspend fun sendWaveFeedback(
        token: String,
        type: String,
        trackId: String?,
        batchId: String?,
        totalPlayedSeconds: Double,
        stationId: String = WaveStation.MY_WAVE.stationId,
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val urlBuilder = "$BASE_URL/rotor/station/$stationId/feedback".toHttpUrl().newBuilder()
            if (!batchId.isNullOrBlank()) {
                urlBuilder.addQueryParameter("batch-id", batchId)
            }
            val payload = buildJsonObject {
                put("type", type)
                put("timestamp", Instant.now().toString())
                if (!trackId.isNullOrBlank()) {
                    put("trackId", trackId)
                }
                if (totalPlayedSeconds > 0.0) {
                    put("totalPlayedSeconds", totalPlayedSeconds)
                }
            }.toString()

            val request = baseRequestBuilder(urlBuilder.build().toString(), token)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().close()
        }
    }

    suspend fun getPlaylists(token: String, uid: Long): Result<List<PlaylistSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val body = executeGet("$BASE_URL/users/$uid/playlists/list", token)
            val env = json.decodeFromString<PlaylistsListEnvelope>(body)
            env.result.mapNotNull { dto ->
                val kind = dto.kind ?: return@mapNotNull null
                val ownerUid = dto.owner?.uid ?: dto.uid ?: uid
                val coverRaw = dto.cover?.uri ?: dto.cover?.itemsUri?.firstOrNull() ?: dto.ogImage
                PlaylistSummary(
                    kind = kind,
                    ownerUid = ownerUid,
                    title = dto.title ?: "Плейлист $kind",
                    trackCount = dto.trackCount,
                    coverUrl = formatCoverUrl(coverRaw),
                )
            }
        }
    }

    suspend fun getPlaylistTracks(token: String, ownerUid: Long, kind: Long): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = executeGet("$BASE_URL/users/$ownerUid/playlists/$kind", token)
                val env = json.decodeFromString<PlaylistDetailEnvelope>(body)
                env.result?.tracks?.mapNotNull { it.track?.toDomain() }.orEmpty()
            }
        }

    suspend fun getLikedTrackIds(token: String, uid: Long): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val body = executeGet("$BASE_URL/users/$uid/likes/tracks", token)
            val env = json.decodeFromString<LikesTracksEnvelope>(body)
            env.result?.library?.tracks?.mapNotNull { it.id }.orEmpty()
        }
    }

    suspend fun getTracksByIds(token: String, trackIds: List<String>): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (trackIds.isEmpty()) return@runCatching emptyList()
                val chunks = trackIds.chunked(50)
                val all = ArrayList<Track>(trackIds.size)
                for (chunk in chunks) {
                    val form = FormBody.Builder()
                        .add("track-ids", chunk.joinToString(","))
                        .build()
                    val request = baseRequestBuilder("$BASE_URL/tracks", token)
                        .post(form)
                        .build()
                    val body = executeRaw(request)
                    val env = json.decodeFromString<TracksBatchEnvelope>(body)
                    for (dto in env.result) {
                        dto.toDomain()?.let(all::add)
                    }
                }
                all
            }
        }

    suspend fun addLike(token: String, uid: Long, trackLikeKey: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val form = FormBody.Builder()
                    .add("track-ids", trackLikeKey)
                    .build()
                val request = baseRequestBuilder("$BASE_URL/users/$uid/likes/tracks/add-multiple", token)
                    .post(form)
                    .build()
                executeRaw(request)
                Unit
            }
        }

    suspend fun removeLike(token: String, uid: Long, trackLikeKey: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val form = FormBody.Builder()
                    .add("track-ids", trackLikeKey)
                    .build()
                val request = baseRequestBuilder("$BASE_URL/users/$uid/likes/tracks/remove", token)
                    .post(form)
                    .build()
                executeRaw(request)
                Unit
            }
        }

    suspend fun searchTracks(token: String, query: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$BASE_URL/search".toHttpUrl().newBuilder()
                .addQueryParameter("text", query.trim())
                .addQueryParameter("type", "track")
                .addQueryParameter("page", "0")
                .build()
            val body = executeGet(url.toString(), token)
            val env = json.decodeFromString<SearchEnvelope>(body)
            env.result?.tracks?.results?.mapNotNull { it.toDomain() }.orEmpty()
        }
    }

    /**
     * Resolves a direct MP3 playback URL for ExoPlayer:
     * `GET /tracks/{id}/download-info` -> fetch info JSON/XML -> `MD5(SALT + path + s)` -> `https://{host}/get-mp3/{sign}/{ts}{path}`
     */
    suspend fun resolveStreamUrl(token: String, trackId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val infoBody = executeGet("$BASE_URL/tracks/$trackId/download-info", token)
            val env = json.decodeFromString<DownloadInfoEnvelope>(infoBody)
            val best = env.result
                .filter { !it.downloadInfoUrl.isNullOrBlank() && !it.preview }
                .sortedWith(
                    compareByDescending<com.rk3326.carlauncher.core.yandex.dto.DownloadInfoDto> {
                        it.codec.equals("mp3", ignoreCase = true)
                    }.thenByDescending { it.bitrateInKbps },
                )
                .firstOrNull()
                ?: error("Нет доступных аудиопотоков для трека $trackId")

            val infoUrl = best.downloadInfoUrl!!
            val rawInfo = executeGet(infoUrl, token = null)
            val payload = parseDownloadPayload(rawInfo)
            val host = payload.host ?: error("Отсутствует host в download-info")
            val path = payload.path ?: error("Отсутствует path в download-info")
            val ts = payload.ts ?: error("Отсутствует ts в download-info")
            val s = payload.s ?: error("Отсутствует s в download-info")

            val signInput = DOWNLOAD_SIGN_SALT + path.removePrefix("/") + s
            val sign = md5Hex(signInput)
            "https://$host/get-mp3/$sign/$ts$path"
        }
    }

    /**
     * Fetches synchronized LRC text from Yandex Music API using HMAC-SHA256 request signing.
     */
    suspend fun fetchSyncedLyrics(token: String, trackId: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = (System.currentTimeMillis() / 1000L).toString()
            val sign = hmacSha256Base64(LYRICS_SIGN_KEY, "$trackId$timestamp")
            val url = "$BASE_URL/tracks/$trackId/lyrics".toHttpUrl().newBuilder()
                .addQueryParameter("format", "LRC")
                .addQueryParameter("timeStamp", timestamp)
                .addQueryParameter("sign", sign)
                .build()

            val body = executeGet(url.toString(), token)
            val env = json.decodeFromString<LyricsInfoEnvelope>(body)
            val downloadUrl = env.result?.downloadUrl ?: return@runCatching null
            executeGet(downloadUrl, token = null)
        }.getOrNull()
    }

    private fun parseDownloadPayload(raw: String): DownloadInfoPayloadDto {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            return json.decodeFromString<DownloadInfoPayloadDto>(trimmed)
        }
        // XML parsing (<download-info><host>...</host><path>...</path><ts>...</ts><s>...</s></download-info>)
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(trimmed))

        var host: String? = null
        var path: String? = null
        var ts: String? = null
        var s: String? = null
        var currentTag: String? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> currentTag = parser.name
                XmlPullParser.TEXT -> {
                    val value = parser.text?.trim()
                    if (!value.isNullOrEmpty()) {
                        when (currentTag) {
                            "host" -> host = value
                            "path" -> path = value
                            "ts" -> ts = value
                            "s" -> s = value
                        }
                    }
                }
                XmlPullParser.END_TAG -> currentTag = null
            }
            event = parser.next()
        }
        return DownloadInfoPayloadDto(host = host, path = path, ts = ts, s = s)
    }

    private fun executeGet(url: String, token: String?): String {
        val request = baseRequestBuilder(url, token).get().build()
        return executeRaw(request)
    }

    private fun executeRaw(request: Request): String {
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("HTTP ${response.code}: ${request.url.encodedPath}")
            }
            return body
        }
    }

    private fun baseRequestBuilder(url: String, token: String?): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("X-Yandex-Music-Client", CLIENT_HEADER)
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "OAuth ${token.trim()}")
        }
        return builder
    }

    private fun TrackDto.toDomain(): Track? {
        val safeId = id?.takeIf { it.isNotBlank() } ?: return null
        val safeTitle = title?.takeIf { it.isNotBlank() } ?: "Без названия"
        val artistName = artists.mapNotNull { it.name?.takeIf(String::isNotBlank) }
            .joinToString(", ")
            .ifBlank { "Неизвестный исполнитель" }
        val albumId = albums.firstOrNull()?.id?.toString()
        val coverRaw = coverUri ?: albums.firstOrNull()?.coverUri ?: ogImage
        return Track(
            id = safeId,
            albumId = albumId,
            title = safeTitle,
            artist = artistName,
            durationMs = durationMs ?: 0L,
            coverUrl = formatCoverUrl(coverRaw),
            isDemo = false,
        )
    }

    companion object {
        private const val BASE_URL = "https://api.music.yandex.net"
        private const val CLIENT_HEADER = "YandexMusicAndroid/24023621"
        private const val DOWNLOAD_SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA"
        private const val LYRICS_SIGN_KEY = "p93jhgh689SBReK6ghtw62"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun formatCoverUrl(rawUri: String?, size: String = "400x400"): String? {
            if (rawUri.isNullOrBlank()) return null
            val cleaned = rawUri.removePrefix("https://").removePrefix("http://")
            return "https://" + cleaned.replace("%%", size)
        }

        private fun md5Hex(input: String): String {
            val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            return buildString(bytes.size * 2) {
                for (b in bytes) {
                    val v = b.toInt() and 0xFF
                    append("0123456789abcdef"[v ushr 4])
                    append("0123456789abcdef"[v and 0x0F])
                }
            }
        }

        private fun hmacSha256Base64(key: String, data: String): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val raw = mac.doFinal(data.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(raw, Base64.NO_WRAP)
        }
    }
}
