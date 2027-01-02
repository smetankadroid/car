package com.rk3326.carlauncher.core.remote

import com.rk3326.carlauncher.core.navigation.SavedPlace
import com.rk3326.carlauncher.core.video.VideoBookmark
import kotlinx.serialization.Serializable
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLDecoder
import java.security.SecureRandom

@Serializable
data class PhoneSetupStateDto(
    val version: String,
    val hasYandexToken: Boolean,
    val yandexAccountName: String = "",
    val hasTomTomKey: Boolean,
    val homeName: String = "",
    val workName: String = "",
    val speedcamSource: String = "",
    val speedcamCount: Int = 0,
    val autoPlayMusicOnStart: Boolean = true,
    val autoCacheTracks: Boolean = true,
    val trackCacheLimitMb: Int = 2048,
    val dayNightMode: String = "NIGHT",
    val trafficLayerEnabled: Boolean = true,
    val incidentsLayerEnabled: Boolean = true,
    val speedcamOverspeedThresholdKmh: Int = 20,
    val speedcamSoundEnabled: Boolean = true,
    val speedcamVoiceEnabled: Boolean = true,
    val speedcamVoiceMarginKmh: Int = 10,
    val videoBookmarks: List<VideoBookmark> = emptyList(),
)

@Serializable
data class PhoneSetupPatch(
    val yandexToken: String? = null,
    val clearYandexToken: Boolean = false,
    val tomtomApiKey: String? = null,
    val clearTomTomKey: Boolean = false,
    val homePlace: SavedPlace? = null,
    val clearHome: Boolean = false,
    val workPlace: SavedPlace? = null,
    val clearWork: Boolean = false,
    val autoPlayMusicOnStart: Boolean? = null,
    val autoCacheTracks: Boolean? = null,
    val trackCacheLimitMb: Int? = null,
    val dayNightMode: String? = null,
    val trafficLayerEnabled: Boolean? = null,
    val incidentsLayerEnabled: Boolean? = null,
    val speedcamOverspeedThresholdKmh: Int? = null,
    val speedcamSoundEnabled: Boolean? = null,
    val speedcamVoiceEnabled: Boolean? = null,
    val speedcamVoiceMarginKmh: Int? = null,
    val addVideoUrl: String? = null,
    val addVideoTitle: String? = null,
    val removeVideoBookmarkId: String? = null,
)

@Serializable
data class PlaceResultDto(
    val name: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
)

/** Pure helpers for the local Wi-Fi phone setup server. */
object PhoneSetupLogic {
    private const val SESSION_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789"
    private val random = SecureRandom()

    fun extractYandexToken(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val marker = "access_token="
        val idx = trimmed.indexOf(marker)
        if (idx >= 0) {
            val start = idx + marker.length
            val rest = trimmed.substring(start)
            val end = rest.indexOfFirst { it == '&' || it == '#' || it.isWhitespace() }
            val value = if (end >= 0) rest.substring(0, end) else rest
            return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value).trim()
        }
        return trimmed
    }

    fun generateSessionToken(): String = buildString(6) {
        repeat(6) { append(SESSION_ALPHABET[random.nextInt(SESSION_ALPHABET.length)]) }
    }

    fun findLocalIpv4Address(): String? {
        val preferredPrefixes = listOf("wlan", "ap", "swlan", "rndis", "usb", "eth")
        val candidates = ArrayList<Pair<Int, String>>()

        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.orEmpty().lowercase()
                val priority = preferredPrefixes.indexOfFirst { name.startsWith(it) }
                    .let { if (it >= 0) it else preferredPrefixes.size + 1 }

                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val rank = if (addr.isSiteLocalAddress) priority else priority + 10
                        candidates.add(rank to ip)
                    }
                }
            }
        }

        return candidates.minByOrNull { it.first }?.second
    }
}
