package com.rk3326.carlauncher.core.radio

import kotlinx.serialization.Serializable

enum class MediaSourceMode {
    YANDEX,
    FM_RADIO,
}

@Serializable
data class CustomRadioMapping(
    val listenAction: String = "",
    val freqExtraKey: String = "",
    val stationExtraKey: String = "",
    val nextAction: String = "",
    val prevAction: String = "",
    val toggleAction: String = "",
)

data class FmRadioState(
    val frequencyLabel: String = "FM Радио",
    val frequencyKhz: Int? = null,
    val stationName: String = "",
    val band: String = "FM",
    val isActive: Boolean = false,
    val isMuted: Boolean = false,
    val sourceDriver: String = "",
    val stockRadioPackage: String = "",
    val lastUpdatedMs: Long = 0L,
)

data class CapturedBroadcastEvent(
    val timestampMs: Long,
    val action: String,
    val extras: Map<String, String>,
    val parsedFrequency: String?,
    val parsedStation: String?,
)

data class ParsedRadioSignal(
    val frequencyLabel: String?,
    val frequencyKhz: Int?,
    val stationName: String?,
    val band: String?,
    val isMuted: Boolean?,
    val isActive: Boolean?,
    val driver: String,
)
