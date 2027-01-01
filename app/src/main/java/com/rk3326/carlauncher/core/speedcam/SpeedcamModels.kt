package com.rk3326.carlauncher.core.speedcam

enum class SpeedcamType(
    val code: Int,
    val labelRu: String,
    val isCamera: Boolean = true,
) {
    STATIC_CAMERA(1, "Камера скорости", true),
    RED_LIGHT_CAMERA(2, "Светофор + скорость", true),
    SPEED_CONTROL_SECTION(3, "Контроль средней скорости", true),
    MOBILE_CAMERA(4, "Мобильная засада", true),
    RAILWAY_CROSSING(5, "Камера / переезд", true),
    BUS_LANE_CAMERA(6, "Полоса ОТ", true),
    AVERAGE_SPEED_END(7, "Конец участка контроля", true),
    HIGH_ACCIDENT_ZONE(8, "Опасный участок", false),
    SCHOOL_ZONE(9, "Школьная зона", false),
    TOWN_ENTRY(10, "Населённый пункт", false),
    RED_LIGHT_SPEED_CAMERA(11, "Светофор + скорость", true),
    TOLL_BOOTH(12, "Пункт оплаты", false),
    DANGEROUS_AREA(31, "Опасная зона", false),
    UNKNOWN(0, "Камера", true),
    ;

    companion object {
        fun fromCode(code: Int): SpeedcamType = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

enum class DirectionType(val code: Int) {
    ALL(0),
    ONE_DIRECTION(1),
    BOTH_DIRECTIONS(2),
    ;

    companion object {
        fun fromCode(code: Int): DirectionType = when (code) {
            1 -> ONE_DIRECTION
            2 -> BOTH_DIRECTIONS
            else -> ALL
        }
    }
}

data class Speedcam(
    val id: Long,
    val latitude: Double,
    val longitude: Double,
    val type: SpeedcamType,
    val speedLimitKmh: Int,
    val dirType: DirectionType,
    val directionDeg: Int,
)

enum class SpeedcamSoundEvent {
    NONE,
    APPROACH_BEEP,
    OVERSPEED_BEEP,
}

data class ActiveSpeedcamAlert(
    val camera: Speedcam,
    val distanceMeters: Int,
    val isOverspeed: Boolean,
    val currentSpeedKmh: Int,
    val excessKmh: Int,
    val soundEvent: SpeedcamSoundEvent = SpeedcamSoundEvent.NONE,
    val shouldSpeakWarning: Boolean = false,
)

data class SpeedcamDatasetInfo(
    val count: Int,
    val sourceName: String,
    val isUserImported: Boolean,
)
