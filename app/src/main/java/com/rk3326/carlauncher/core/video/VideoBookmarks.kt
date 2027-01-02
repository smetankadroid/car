package com.rk3326.carlauncher.core.video

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.net.URI

@Serializable
data class VideoBookmark(
    val id: String,
    val title: String,
    val url: String,
    val isBuiltIn: Boolean = false,
)

/**
 * Default video sites, URL normalization, safe navigation checks, and lightweight popup/ad-host
 * filtering used by the fullscreen «Видео» theater overlay.
 */
object VideoBookmarks {
    private val json = Json { ignoreUnknownKeys = true }

    val defaults: List<VideoBookmark> = listOf(
        VideoBookmark(
            id = "rutube",
            title = "Rutube",
            url = "https://rutube.ru",
            isBuiltIn = true,
        ),
        VideoBookmark(
            id = "vkvideo",
            title = "VK Видео",
            url = "https://vkvideo.ru",
            isBuiltIn = true,
        ),
    )

    private val blockedAdHostSuffixes: Set<String> = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "an.yandex.ru",
        "mc.yandex.ru",
        "ads.adfox.ru",
        "adfox.ru",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "trafficjunky.com",
        "juicyads.com",
        "adsterra.com",
        "clickadu.com",
        "hilltopads.net",
        "onclkds.com",
        "realsrv.com",
        "tsyndicate.com",
    )

    /** Normalizes a user-entered URL to https://... or returns null if invalid/unsafe. */
    fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ') || trimmed.contains('\n')) return null
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.contains("://") -> return null
            trimmed.startsWith("javascript:", ignoreCase = true) ||
                trimmed.startsWith("data:", ignoreCase = true) ||
                trimmed.startsWith("file:", ignoreCase = true) ||
                trimmed.startsWith("intent:", ignoreCase = true) -> return null
            else -> "https://$trimmed"
        }
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase() ?: return null
        if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) return null
        return withScheme
    }

    /** Generates a short human-readable title from a URL when the user leaves title blank. */
    fun titleFromUrl(url: String): String {
        val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
            .removePrefix("www.")
            .removePrefix("m.")
        return host.ifBlank { "Моя ссылка" }
            .replaceFirstChar { it.uppercase() }
    }

    /** True only for safe http/https URLs (blocks intent://, market://, tel:, etc. redirects). */
    fun isAllowedNavigationUrl(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val lower = raw.trim().lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    /** True if host matches a known ad/popunder domain suffix. */
    fun isBlockedAdUrl(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val host = runCatching { URI(raw).host?.lowercase().orEmpty() }.getOrDefault("")
        if (host.isEmpty()) return false
        return blockedAdHostSuffixes.any { suffix ->
            host == suffix || host.endsWith(".$suffix")
        }
    }

    fun parseCustom(rawJson: String): List<VideoBookmark> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(VideoBookmark.serializer()), rawJson)
                .filter { !it.isBuiltIn && normalizeUrl(it.url) != null }
        }.getOrDefault(emptyList())
    }

    fun serializeCustom(items: List<VideoBookmark>): String {
        val customOnly = items.filter { !it.isBuiltIn }
        return json.encodeToString(ListSerializer(VideoBookmark.serializer()), customOnly)
    }
}
