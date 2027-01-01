package com.rk3326.carlauncher.core.speedcam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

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
    fun parsesOpenSpeedcamCodesAndMarksNonCameras() {
        val raw = """
            55.1000,51.7600,8,40,0,0
            55.1100,51.7600,9,20,0,0
            55.1200,51.7600,10,60,0,0
            55.1300,51.7600,11,60,1,90
            55.1400,51.7600,12,30,0,0
            55.1500,51.7600,31,50,0,0
        """.trimIndent()

        val parsed = SpeedcamParser.parse(raw)
        assertEquals(6, parsed.size)

        assertEquals(SpeedcamType.HIGH_ACCIDENT_ZONE, parsed[0].type)
        assertFalse(parsed[0].type.isCamera)

        assertEquals(SpeedcamType.SCHOOL_ZONE, parsed[1].type)
        assertFalse(parsed[1].type.isCamera)

        assertEquals(SpeedcamType.TOWN_ENTRY, parsed[2].type)
        assertFalse(parsed[2].type.isCamera)

        assertEquals(SpeedcamType.RED_LIGHT_SPEED_CAMERA, parsed[3].type)
        assertTrue(parsed[3].type.isCamera)

        assertEquals(SpeedcamType.TOLL_BOOTH, parsed[4].type)
        assertFalse(parsed[4].type.isCamera)

        assertEquals(SpeedcamType.DANGEROUS_AREA, parsed[5].type)
        assertFalse(parsed[5].type.isCamera)
    }

    @Test
    fun bundledRussiaSpeedcamAssetParsesCleanlyAndIncludesOrenburg() {
        val assetFile = File("src/main/assets/speedcam_ru.dat")
            .takeIf { it.exists() }
            ?: File("app/src/main/assets/speedcam_ru.dat")
        assertTrue("Expected bundled speedcam_ru.dat at ${assetFile.path}", assetFile.exists())

        val all = GZIPInputStream(assetFile.inputStream().buffered()).use { gz ->
            gz.bufferedReader(Charsets.UTF_8).use { reader ->
                SpeedcamParser.parse(reader)
            }
        }
        assertTrue("Expected >100k records, got ${all.size}", all.size > 100_000)

        val cameras = all.filter { it.type.isCamera }
        assertTrue("Expected >70k cameras, got ${cameras.size}", cameras.size > 70_000)

        val orenburgCount = cameras.count {
            it.latitude in 50.5..54.5 && it.longitude in 50.5..62.0
        }
        assertTrue("Expected >1k Orenburg cameras, got $orenburgCount", orenburgCount > 1_000)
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
