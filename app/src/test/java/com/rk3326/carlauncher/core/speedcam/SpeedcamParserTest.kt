package com.rk3326.carlauncher.core.speedcam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedcamParserTest {

    @Test
    fun parses7ColumnAnd6ColumnIgoFormatsAndSkipsInvalidLines() {
        val raw = """
            IDX,X,Y,TYPE,SPEED,DIRTYPE,DIRECTION
            # Comment line
            // Another comment
            
            101,37.6173,55.7558,1,60,1,320
            37.6200,55.7600,6,80,2,370
            103,999.0,55.7558,1,60,0,0
            104,37.6173,55.7558,1,450,0,0
            broken,line
            105,30.3351,59.9343,2,40,0,-30
        """.trimIndent()

        val cams = SpeedcamParser.parse(raw)
        assertEquals(3, cams.size)

        assertEquals(101L, cams[0].id)
        assertEquals(55.7558, cams[0].latitude, 1e-6)
        assertEquals(37.6173, cams[0].longitude, 1e-6)
        assertEquals(SpeedcamType.STATIC_CAMERA, cams[0].type)
        assertEquals(60, cams[0].speedLimitKmh)
        assertEquals(DirectionType.ONE_DIRECTION, cams[0].dirType)
        assertEquals(320, cams[0].directionDeg)

        assertEquals(SpeedcamType.BUS_LANE_CAMERA, cams[1].type)
        assertEquals(DirectionType.BOTH_DIRECTIONS, cams[1].dirType)
        assertEquals(10, cams[1].directionDeg) // 370 normalized

        assertEquals(105L, cams[2].id)
        assertEquals(SpeedcamType.RED_LIGHT_CAMERA, cams[2].type)
        assertEquals(DirectionType.ALL, cams[2].dirType)
        assertEquals(330, cams[2].directionDeg) // -30 normalized
    }

    @Test
    fun spatialIndexFindsNearbyCamerasAccuratelyAtHighLatitude() {
        // Near Saint Petersburg (~60°N), where 1° lon is only ~55.8 km (half of equator!)
        val spbCenter = Speedcam(1, 59.9343, 30.3351, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        // ~1.4 km east at 60°N is ~0.025 deg longitude (> 0.02 default cell size)
        val spbEast = Speedcam(2, 59.9343, 30.3600, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        // Far away (~3.5 km east)
        val spbFar = Speedcam(3, 59.9343, 30.4000, SpeedcamType.STATIC_CAMERA, 60, DirectionType.ALL, 0)
        // Moscow control
        val moscow = Speedcam(4, 55.7558, 37.6173, SpeedcamType.STATIC_CAMERA, 80, DirectionType.ALL, 0)

        val index = SpeedcamSpatialIndex(listOf(spbCenter, spbEast, spbFar, moscow))

        val hits = index.queryNearby(lat = 59.9343, lon = 30.3351, radiusMeters = 1800.0)
        val ids = hits.map { it.id }.toSet()
        assertEquals(setOf(1L, 2L), ids)

        val moscowHits = index.queryNearby(lat = 55.7558, lon = 37.6173, radiusMeters = 500.0)
        assertTrue(moscowHits.map { it.id } == listOf(4L))
    }
}
