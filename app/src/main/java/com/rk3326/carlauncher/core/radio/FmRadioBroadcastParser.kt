package com.rk3326.carlauncher.core.radio

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Kotlin parser for Chinese Android head-unit FM radio broadcasts
 * (FYT/SYU, Topway/TS, MTC/HCT, XYAUTO, QF, Jancar, MediaTek/Android FM) and user custom mappings.
 */
object FmRadioBroadcastParser {

    val KNOWN_RADIO_ACTIONS: List<String> = listOf(
        "com.syu.radio.update",
        "com.syu.ms.radio",
        "com.syu.music.info",
        "com.fyt.radio.info",
        "com.ts.MainUI.RADIO_INFO",
        "com.tw.radio.STATUS",
        "com.topway.radio.info",
        "com.forfan.car.radio.info",
        "com.microntek.radio.report",
        "com.hct.radio.info",
        "hct.radio.state",
        "com.xyauto.broadcast.radio",
        "com.xyauto.radio.info",
        "com.qf.radio.info",
        "com.jancar.radio.info",
        "com.android.fmradio.info",
        "com.mediatek.FMRadio.FMRadioService.ACTION_STATE_CHANGED",
        "com.android.radio.info",
        "com.android.music.metachanged",
        "com.android.music.playstatechanged",
    )

    val KNOWN_RADIO_PACKAGES: List<String> = listOf(
        "com.syu.radio",
        "com.microntek.radio",
        "com.hct.radio",
        "com.ts.MainUI",
        "com.tw.radio",
        "com.xyauto.radio",
        "com.qf.radio",
        "com.jancar.radio",
        "com.fyt.radio",
        "com.android.fmradio",
        "com.mediatek.fmradio",
    )

    private val FREQ_KEYS = listOf(
        "freq",
        "frequency",
        "fm_freq",
        "cur_freq",
        "channel",
        "freq_value",
        "radio_freq",
        "current_freq",
        "curfreq",
    )

    private val STATION_KEYS = listOf(
        "ps",
        "rds",
        "rds_name",
        "ps_name",
        "station",
        "station_name",
        "channel_name",
        "name",
        "title",
        "track",
        "artist",
    )

    private val BAND_KEYS = listOf("band", "radio_band", "type")
    private val MUTE_KEYS = listOf("mute", "is_mute", "muted")
    private val PLAYING_KEYS = listOf("playing", "isplaying", "is_playing", "power", "on", "state")

    private val NUMERIC_REGEX = Regex("""\d+(?:[.,]\d+)?""")

    fun normalizeFrequency(raw: Any?, bandHint: String? = null): Pair<String, Int>? {
        if (raw == null) return null
        val rawStr = raw.toString().trim()
        if (rawStr.isEmpty()) return null

        val isAmHint = bandHint?.uppercase(Locale.ROOT)?.contains("AM") == true ||
            rawStr.uppercase(Locale.ROOT).contains("AM") ||
            rawStr.uppercase(Locale.ROOT).contains("KHZ") && !rawStr.contains(".")

        val numeric: Double = when (raw) {
            is Number -> raw.toDouble()
            is String -> {
                val match = NUMERIC_REGEX.find(rawStr) ?: return null
                match.value.replace(',', '.').toDoubleOrNull() ?: return null
            }
            else -> return null
        }

        if (numeric <= 0.0 || numeric.isNaN() || numeric.isInfinite()) return null

        // FM ranges: MHz (87.5..108.0), 100kHz (875..1080), 10kHz (8750..10800), kHz (87500..108000)
        return when {
            numeric in 87.0..108.5 -> {
                val khz = (numeric * 1000.0).roundToInt()
                formatFm(khz) to khz
            }
            numeric in 87000.0..108500.0 -> {
                val khz = numeric.roundToInt()
                formatFm(khz) to khz
            }
            numeric in 8700.0..10850.0 -> {
                val khz = (numeric * 10.0).roundToInt()
                formatFm(khz) to khz
            }
            numeric in 870.0..1085.0 && !isAmHint -> {
                val khz = (numeric * 100.0).roundToInt()
                formatFm(khz) to khz
            }
            isAmHint && numeric in 520.0..1710.0 -> {
                val khz = numeric.roundToInt()
                "$khz AM" to khz
            }
            else -> null
        }
    }

    private fun formatFm(khz: Int): String {
        val mhz = khz / 1000.0
        return String.format(Locale.US, "%.1f FM", mhz)
    }

    fun parseBroadcast(
        action: String,
        extras: Map<String, Any?>,
        custom: CustomRadioMapping = CustomRadioMapping(),
    ): ParsedRadioSignal? {
        if (action.isBlank()) return null
        val lowerMap = extras.entries.associate { (k, v) -> k.lowercase(Locale.ROOT) to v }

        val customMatched = custom.listenAction.isNotBlank() && action == custom.listenAction
        val bandRaw = findValue(lowerMap, BAND_KEYS)?.toString()?.uppercase(Locale.ROOT)
        val band = when {
            bandRaw == null -> null
            bandRaw.contains("AM") || bandRaw == "3" || bandRaw == "4" -> "AM"
            bandRaw.contains("FM") || bandRaw == "0" || bandRaw == "1" || bandRaw == "2" -> "FM"
            else -> null
        }

        val freqCandidate: Any? = if (customMatched && custom.freqExtraKey.isNotBlank()) {
            extras[custom.freqExtraKey] ?: lowerMap[custom.freqExtraKey.lowercase(Locale.ROOT)]
        } else {
            findValue(lowerMap, FREQ_KEYS)
                ?: lowerMap.entries.firstOrNull { it.key.contains("freq") }?.value
        }
        val normalizedFreq = normalizeFrequency(freqCandidate, band)

        val stationRaw: String? = if (customMatched && custom.stationExtraKey.isNotBlank()) {
            (extras[custom.stationExtraKey] ?: lowerMap[custom.stationExtraKey.lowercase(Locale.ROOT)])?.toString()
        } else {
            findStringValue(lowerMap, STATION_KEYS)
        }?.trim()?.takeIf { it.isNotEmpty() }

        // Handle case where station/title itself carries "104.2 FM"
        val fallbackFreqFromStation = if (normalizedFreq == null && stationRaw != null) {
            normalizeFrequency(stationRaw, band)
        } else {
            null
        }
        val finalFreq = normalizedFreq ?: fallbackFreqFromStation

        val isMuted = findBooleanValue(lowerMap, MUTE_KEYS)
        val isActive = findBooleanValue(lowerMap, PLAYING_KEYS)

        if (finalFreq == null && stationRaw == null && isMuted == null && isActive == null) {
            return null
        }

        val driver = if (customMatched) "Пользовательский" else inferDriver(action)
        val finalBand = finalFreq?.first?.substringAfterLast(' ', "FM") ?: band

        return ParsedRadioSignal(
            frequencyLabel = finalFreq?.first,
            frequencyKhz = finalFreq?.second,
            stationName = stationRaw,
            band = finalBand,
            isMuted = isMuted,
            isActive = isActive,
            driver = driver,
        )
    }

    fun inferDriver(action: String): String {
        val lower = action.lowercase(Locale.ROOT)
        return when {
            lower.contains("syu") || lower.contains("fyt") -> "FYT/SYU"
            lower.contains("ts.") || lower.contains("tw.") || lower.contains("topway") || lower.contains("forfan") -> "Topway/TS"
            lower.contains("microntek") || lower.contains("hct") -> "MTC/HCT"
            lower.contains("xyauto") -> "XYAUTO"
            lower.contains("qf.") -> "QF"
            lower.contains("jancar") -> "Jancar"
            lower.contains("mediatek") || lower.contains("fmradio") || lower.contains("android.radio") -> "Android FM"
            else -> "Media"
        }
    }

    fun detectStockRadioPackage(installedPackages: List<Pair<String, String>>): String? {
        val pkgSet = installedPackages.associate { it.first to it.second }
        for (known in KNOWN_RADIO_PACKAGES) {
            if (known in pkgSet) return known
        }
        return installedPackages.firstOrNull { (pkg, label) ->
            val pLower = pkg.lowercase(Locale.ROOT)
            val lLower = label.lowercase(Locale.ROOT)
            !pLower.contains("carlauncher") && (
                pLower.contains("radio") ||
                    lLower.contains("radio") ||
                    lLower.contains("радио")
                )
        }?.first
    }

    private fun findValue(lowerMap: Map<String, Any?>, keys: List<String>): Any? {
        for (key in keys) {
            val v = lowerMap[key]
            if (v != null && v.toString().isNotBlank()) return v
        }
        return null
    }

    private fun findStringValue(lowerMap: Map<String, Any?>, keys: List<String>): String? {
        for (key in keys) {
            val v = lowerMap[key] ?: continue
            val s = v.toString().trim()
            if (s.isNotEmpty() && s != "null" && s != "0") return s
        }
        return null
    }

    private fun findBooleanValue(lowerMap: Map<String, Any?>, keys: List<String>): Boolean? {
        for (key in keys) {
            val v = lowerMap[key] ?: continue
            return when (v) {
                is Boolean -> v
                is Number -> v.toInt() != 0
                is String -> when (v.lowercase(Locale.ROOT).trim()) {
                    "true", "1", "on", "playing", "yes" -> true
                    "false", "0", "off", "paused", "stopped", "no" -> false
                    else -> continue
                }
                else -> continue
            }
        }
        return null
    }
}
