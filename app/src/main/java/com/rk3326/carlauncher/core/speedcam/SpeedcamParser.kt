package com.rk3326.carlauncher.core.speedcam

import java.io.BufferedReader
import java.io.Reader
import java.io.StringReader

/**
 * Parser for open iGO / Navitel / OpenSpeedcam `speedcam.txt` format.
 * Supports:
 * - 7 columns: `IDX,LON,LAT,TYPE,SPEED,DIRTYPE,DIRECTION`
 * - 6 columns: `LON,LAT,TYPE,SPEED,DIRTYPE,DIRECTION`
 */
object SpeedcamParser {

    fun parse(content: String): List<Speedcam> = parse(StringReader(content))

    fun parse(reader: Reader): List<Speedcam> {
        val result = ArrayList<Speedcam>()
        var autoId = 1L

        BufferedReader(reader).useLines { lines ->
            for (rawLine in lines) {
                val line = rawLine.removePrefix("\uFEFF").trim()
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("//") || line.startsWith(";")) {
                    continue
                }
                val upper = line.uppercase()
                if (upper.startsWith("X,Y,") || upper.startsWith("IDX,")) {
                    continue
                }

                val cam = parseLine(line, fallbackId = autoId) ?: continue
                result.add(cam)
                autoId++
            }
        }
        return result
    }

    internal fun parseLine(line: String, fallbackId: Long): Speedcam? {
        val parts = line.split(',')
        if (parts.size < 6) return null

        return runCatching {
            val id: Long
            val lon: Double
            val lat: Double
            val typeCode: Int
            val speed: Int
            val dirTypeCode: Int
            val rawDirection: Int

            if (parts.size >= 7) {
                id = parts[0].trim().toLongOrNull() ?: fallbackId
                lon = parts[1].trim().toDouble()
                lat = parts[2].trim().toDouble()
                typeCode = parts[3].trim().toInt()
                speed = parts[4].trim().toInt()
                dirTypeCode = parts[5].trim().toInt()
                rawDirection = parts[6].trim().toInt()
            } else {
                id = fallbackId
                lon = parts[0].trim().toDouble()
                lat = parts[1].trim().toDouble()
                typeCode = parts[2].trim().toInt()
                speed = parts[3].trim().toInt()
                dirTypeCode = parts[4].trim().toInt()
                rawDirection = parts[5].trim().toInt()
            }

            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
            if (speed < 0 || speed > 300) return null
            if (!lat.isFinite() || !lon.isFinite()) return null

            val normalizedDir = ((rawDirection % 360) + 360) % 360

            Speedcam(
                id = id,
                latitude = lat,
                longitude = lon,
                type = SpeedcamType.fromCode(typeCode),
                speedLimitKmh = speed,
                dirType = DirectionType.fromCode(dirTypeCode),
                directionDeg = normalizedDir,
            )
        }.getOrNull()
    }
}
