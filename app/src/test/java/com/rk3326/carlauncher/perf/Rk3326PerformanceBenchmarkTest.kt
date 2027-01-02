package com.rk3326.carlauncher.perf

import com.rk3326.carlauncher.core.lyrics.LrcParser
import com.rk3326.carlauncher.core.map.YandexTrafficTileMath
import com.rk3326.carlauncher.core.navigation.LaneDirection
import com.rk3326.carlauncher.core.navigation.LaneGuidanceItem
import com.rk3326.carlauncher.core.navigation.ManeuverType
import com.rk3326.carlauncher.core.navigation.NavigationRoute
import com.rk3326.carlauncher.core.navigation.NavigationTracker
import com.rk3326.carlauncher.core.navigation.RoutePoint
import com.rk3326.carlauncher.core.navigation.RouteStep
import com.rk3326.carlauncher.core.navigation.RouteWaypoint
import com.rk3326.carlauncher.core.speedcam.SpeedcamAlertEngine
import com.rk3326.carlauncher.core.speedcam.SpeedcamParser
import com.rk3326.carlauncher.core.speedcam.SpeedcamSpatialIndex
import com.rk3326.carlauncher.core.weather.SolarCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import kotlin.math.cos
import kotlin.math.sin

/**
 * Automated JVM benchmark & static-constraint suite verifying RK3326 hot-path latency budgets.
 * Expected Cortex-A35 scaling: ~3–5× slower than desktop JVM, so desktop budgets stay strictly tight.
 */
class Rk3326PerformanceBenchmarkTest {

    private fun resolveSpeedcamAsset(): File {
        val candidates = listOf(
            File("src/main/assets/speedcam_ru.dat"),
            File("app/src/main/assets/speedcam_ru.dat"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate speedcam_ru.dat from ${File(".").absolutePath}")
    }

    private fun resolveSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java"),
            File("app/src/main/java"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main/java from ${File(".").absolutePath}")
    }

    private fun percentile95Ms(samplesNs: LongArray): Double {
        val sorted = samplesNs.sortedArray()
        val idx = ((sorted.size - 1) * 0.95).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx] / 1_000_000.0
    }

    @Test
    fun benchmarkFullRussiaSpeedcamsAndDrivingHotPaths() {
        val assetFile = resolveSpeedcamAsset()
        val loadStart = System.nanoTime()
        val parsed = GZIPInputStream(assetFile.inputStream().buffered()).use { gz ->
            InputStreamReader(gz, Charsets.UTF_8).use { reader ->
                SpeedcamParser.parse(reader)
            }
        }
        val cameras = parsed.filter { it.type.isCamera }
        val parseMs = (System.nanoTime() - loadStart) / 1_000_000.0

        val indexStart = System.nanoTime()
        val index = SpeedcamSpatialIndex(cameras)
        val indexMs = (System.nanoTime() - indexStart) / 1_000_000.0

        println(
            "RK3326_BENCH speedcam_load: raw=${parsed.size}, cameras=${cameras.size}, " +
                "parse=${"%.1f".format(parseMs)}ms, index=${"%.1f".format(indexMs)}ms",
        )
        assertTrue("Expected > 70,000 cameras in speedcam_ru.dat, got ${cameras.size}", cameras.size > 70_000)

        // 1. Viewport bounds query over Orenburg city × 500 iterations
        repeat(5) {
            index.queryBounds(51.70, 55.02, 51.84, 55.18, 51.768, 55.097, maxCount = 250)
        }
        val vpSamples = LongArray(500)
        var lastCount = 0
        repeat(500) { i ->
            val shift = (i % 10) * 0.001
            val t0 = System.nanoTime()
            val found = index.queryBounds(
                southLat = 51.70 + shift,
                westLon = 55.02 + shift,
                northLat = 51.84 + shift,
                eastLon = 55.18 + shift,
                centerLat = 51.768 + shift,
                centerLon = 55.097 + shift,
                maxCount = 250,
            )
            vpSamples[i] = System.nanoTime() - t0
            lastCount = found.size
        }
        val vpAvgMs = vpSamples.average() / 1_000_000.0
        val vpP95Ms = percentile95Ms(vpSamples)
        println("RK3326_BENCH queryBounds_orenburg: count=$lastCount, avg=${"%.3f".format(vpAvgMs)}ms, p95=${"%.3f".format(vpP95Ms)}ms")
        assertTrue("Expected > 50 cameras in Orenburg viewport (vs old 25 cap), got $lastCount", lastCount > 50)
        assertTrue("queryBounds avg too slow: ${vpAvgMs}ms", vpAvgMs < 10.0)
        assertTrue("queryBounds p95 too slow: ${vpP95Ms}ms", vpP95Ms < 25.0)

        // 2. SpeedcamAlertEngine.evaluate × 1,000 simulated driving ticks
        val engine = SpeedcamAlertEngine()
        repeat(10) {
            engine.evaluate(index, 51.750, 55.090, 35.0, speedKmh = 70, overspeedThresholdKmh = 20, nowMs = 1_000L)
        }
        engine.reset()
        val alertSamples = LongArray(1000)
        repeat(1000) { i ->
            val lat = 51.750 + (i % 200) * 0.00025
            val lon = 55.090 + (i % 200) * 0.00018
            val speed = 60 + (i % 35)
            val t0 = System.nanoTime()
            engine.evaluate(
                index = index,
                carLat = lat,
                carLon = lon,
                carBearingDeg = 35.0,
                speedKmh = speed,
                overspeedThresholdKmh = 20,
                nowMs = 10_000L + i * 750L,
                voiceMarginKmh = 10,
            )
            alertSamples[i] = System.nanoTime() - t0
        }
        val alertAvgMs = alertSamples.average() / 1_000_000.0
        val alertP95Ms = percentile95Ms(alertSamples)
        println("RK3326_BENCH alert_evaluate: avg=${"%.3f".format(alertAvgMs)}ms, p95=${"%.3f".format(alertP95Ms)}ms")
        assertTrue("alert_evaluate avg too slow: ${alertAvgMs}ms", alertAvgMs < 5.0)
        assertTrue("alert_evaluate p95 too slow: ${alertP95Ms}ms", alertP95Ms < 15.0)
    }

    @Test
    fun benchmarkNavigationTrackerLrcTrafficAndSolar() {
        // 1. 1,000-point route with 20 maneuvers, 3 waypoints, and lane guidance × 500 ticks
        val geom = List(1000) { i ->
            RoutePoint(
                lat = 51.76 + i * 0.0001 + sin(i * 0.05) * 0.0002,
                lon = 55.09 + i * 0.00012 + cos(i * 0.05) * 0.0002,
            )
        }
        val steps = List(20) { s ->
            val idx = (s * 48).coerceAtMost(geom.lastIndex)
            RouteStep(
                instructionRu = "Поверните направо",
                roadName = "ул. Чкалова",
                maneuver = if (s == 19) ManeuverType.ARRIVE else ManeuverType.TURN_RIGHT,
                distanceMeters = 250.0,
                shapeIndex = idx,
                targetLat = geom[idx].lat,
                targetLon = geom[idx].lon,
            )
        }
        val waypoints = listOf(
            RouteWaypoint("wp1", "АЗС", "", geom[250].lat, geom[250].lon),
            RouteWaypoint("wp2", "Кафе", "", geom[500].lat, geom[500].lon),
            RouteWaypoint("wp3", "Магазин", "", geom[750].lat, geom[750].lon),
        )
        val lanes = listOf(
            com.rk3326.carlauncher.core.navigation.LaneSection(
                startPointIndex = 0,
                endPointIndex = 999,
                lanes = listOf(
                    LaneGuidanceItem(listOf(LaneDirection.STRAIGHT), LaneDirection.STRAIGHT),
                    LaneGuidanceItem(listOf(LaneDirection.RIGHT), null),
                ),
            ),
        )
        val route = NavigationRoute(
            destinationName = "Финиш",
            destLat = geom.last().lat,
            destLon = geom.last().lon,
            geometry = geom,
            steps = steps,
            totalDistanceMeters = 15_000.0,
            totalDurationSeconds = 1_200.0,
            laneSections = lanes,
            waypoints = waypoints,
            waypointVertexIndices = listOf(250, 500, 750),
        )

        repeat(5) {
            NavigationTracker.evaluate(route, geom[0].lat, geom[0].lon, isRerouting = false)
        }
        val navSamples = LongArray(500)
        repeat(500) { i ->
            val pt = geom[(i * 2).coerceAtMost(geom.lastIndex)]
            val t0 = System.nanoTime()
            NavigationTracker.evaluate(route, pt.lat, pt.lon, isRerouting = false)
            navSamples[i] = System.nanoTime() - t0
        }
        val navAvgMs = navSamples.average() / 1_000_000.0
        val navP95Ms = percentile95Ms(navSamples)
        println("RK3326_BENCH nav_tracker_1000pts: avg=${"%.3f".format(navAvgMs)}ms, p95=${"%.3f".format(navP95Ms)}ms")
        assertTrue("nav_tracker avg too slow: ${navAvgMs}ms", navAvgMs < 10.0)
        assertTrue("nav_tracker p95 too slow: ${navP95Ms}ms", navP95Ms < 25.0)

        // 2. LrcParser + 10,000 binary searches on 120-line LRC (warmed)
        val lrcText = buildString {
            repeat(120) { i ->
                val sec = i * 2
                appendLine("[%02d:%02d.00] Тестовая строка караоке номер %d".format(sec / 60, sec % 60, i))
            }
        }
        val warmDoc = LrcParser.parse(lrcText)
        LrcParser.findActiveLineIndex(warmDoc.lines, 12_000L)

        val lrcParseStart = System.nanoTime()
        val doc = LrcParser.parse(lrcText)
        val lrcParseMs = (System.nanoTime() - lrcParseStart) / 1_000_000.0
        assertEquals(120, doc.lines.size)

        val lrcSearchStart = System.nanoTime()
        var lastIdx = 0
        repeat(10_000) { i ->
            lastIdx = LrcParser.findActiveLineIndex(doc.lines, (i * 23L) % 240_000L)
        }
        val lrcSearchMs = (System.nanoTime() - lrcSearchStart) / 1_000_000.0
        println("RK3326_BENCH lrc_parse: ${"%.2f".format(lrcParseMs)}ms, lrc_10k_searches: ${"%.2f".format(lrcSearchMs)}ms, lastIdx=$lastIdx")
        assertTrue("LRC parse too slow: ${lrcParseMs}ms", lrcParseMs < 100.0)
        assertTrue("LRC 10k searches too slow: ${lrcSearchMs}ms", lrcSearchMs < 100.0)

        // 3. YandexTrafficTileMath × 5,000 + SolarCalculator × 1,000 (warmed)
        YandexTrafficTileMath.computeSlice(z = 14, x = 9900, y = 5120)
        SolarCalculator.calculate(51.7682, 55.0968, 1_798_860_000_000L)

        val tileStart = System.nanoTime()
        repeat(5_000) { i ->
            YandexTrafficTileMath.computeSlice(z = 14, x = 9900 + (i % 40), y = 5120 + (i % 40))
        }
        val tileTotalMs = (System.nanoTime() - tileStart) / 1_000_000.0

        val solarStart = System.nanoTime()
        val tz = java.util.TimeZone.getDefault()
        repeat(1_000) { i ->
            SolarCalculator.calculate(51.7682, 55.0968, 1_798_860_000_000L + i * 60_000L, timeZone = tz)
        }
        val solarTotalMs = (System.nanoTime() - solarStart) / 1_000_000.0

        println("RK3326_BENCH tile_math_5k: total=${"%.2f".format(tileTotalMs)}ms, solar_1k: total=${"%.2f".format(solarTotalMs)}ms")
        assertTrue("Tile math benchmark too slow: ${tileTotalMs}ms", tileTotalMs < 100.0)
        assertTrue("Solar math benchmark too slow: ${solarTotalMs}ms", solarTotalMs < 250.0)
    }

    @Test
    fun staticGuardForbidsHeavyEffectsAndSensitiveServices() {
        val srcRoot = resolveSourceRoot()
        val forbidden = listOf(
            "RenderEffect",
            ".blur(",
            "textureMode(true)",
            "BIND_NOTIFICATION_LISTENER_SERVICE",
        )
        val violations = mutableListOf<String>()
        srcRoot.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .forEach { file ->
                val text = file.readText()
                forbidden.forEach { token ->
                    if (text.contains(token)) {
                        violations.add("${file.path}: contains '$token'")
                    }
                }
            }
        println("RK3326_BENCH static_guard_violations: ${violations.size}")
        assertTrue("Static RK3326 guard violations found:\n${violations.joinToString("\n")}", violations.isEmpty())
    }
}
