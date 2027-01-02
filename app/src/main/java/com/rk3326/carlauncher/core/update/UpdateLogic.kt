package com.rk3326.carlauncher.core.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ReleaseInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    val apkName: String?,
)

/** Pure helpers (unit-tested) for the GitHub-release based update checker. */
object UpdateLogic {
    private val json = Json { ignoreUnknownKeys = true }

    fun normalizeVersion(raw: String): String = raw.trim().removePrefix("v").removePrefix("V")

    fun parseVersion(raw: String): List<Int> =
        normalizeVersion(raw).split('.', '-', '+').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    fun isNewer(latest: String, current: String): Boolean {
        val a = parseVersion(latest)
        val b = parseVersion(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** arm64 devices (Pixel) get the `pixel-arm64-v8a` build, everything else the 32-bit head-unit build. */
    fun abiSuffix(supportedAbis: List<String>): String =
        if (supportedAbis.firstOrNull() == "arm64-v8a") "arm64-v8a" else "armeabi-v7a"

    fun parseRelease(body: String, supportedAbis: List<String>): ReleaseInfo? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val tag = root.str("tag_name") ?: return null
        val suffix = abiSuffix(supportedAbis)
        val assets = (root["assets"] as? JsonArray) ?: JsonArray(emptyList())
        val asset = assets.mapNotNull { it as? JsonObject }
            .firstOrNull { (it.str("name") ?: "").let { n -> n.endsWith(".apk") && n.contains(suffix) } }
        return ReleaseInfo(
            tag = tag,
            version = normalizeVersion(tag),
            notes = root.str("body").orEmpty().trim(),
            pageUrl = root.str("html_url").orEmpty(),
            apkUrl = asset?.str("browser_download_url"),
            apkName = asset?.str("name"),
        )
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
}
