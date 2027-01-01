package com.rk3326.carlauncher.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceSearchRankingTest {

    // Orenburg center
    private val userLat = 51.7682
    private val userLon = 55.0969

    @Test
    fun matchesCommonRussianPoiCategories() {
        val cafe = matchRussianPoiCategory("кафе")
        assertNotNull(cafe)
        assertTrue(cafe!!.nominatimKeywords.contains("cafe"))

        val fuel = matchRussianPoiCategory("ближайшая АЗС рядом")
        assertNotNull(fuel)
        assertTrue(fuel!!.nominatimKeywords.contains("fuel"))

        val wash = matchRussianPoiCategory("мойка")
        assertNotNull(wash)
        assertEquals("Автомойка", wash!!.fallbackLabelRu)

        // Specific venue name must stay free-text search
        assertNull(matchRussianPoiCategory("кафе пушкин"))
        assertNull(matchRussianPoiCategory("улица Советская 31"))
    }

    @Test
    fun ranksByDistanceDeduplicatesAndDropsFarPoiMatches() {
        val candidates = listOf(
            // ~1200+ km away (Moscow) — must be filtered out when maxDistanceMeters = 80_000
            PlaceSearchResult("Кафе Москва", "Тверская", 55.7558, 37.6173),
            // ~3.0 km away
            PlaceSearchResult("Кафе Восток", "ул. Чкалова", 51.7700, 55.1400),
            // ~0.4 km away (short name)
            PlaceSearchResult("Кофе", "Советская", 51.7646, 55.0969),
            // Duplicate ~10 m from Кофе with richer name/subtitle — should win dedup
            PlaceSearchResult("Кофейня Атлас", "Советская улица, 34", 51.76468, 55.09692),
        )

        val local = rankAndDeduplicatePlaces(
            candidates = candidates,
            biasLat = userLat,
            biasLon = userLon,
            maxDistanceMeters = 80_000,
        )

        assertEquals(2, local.size)
        assertEquals("Кофейня Атлас", local[0].name)
        assertEquals("Кафе Восток", local[1].name)
        assertTrue((local[0].distanceMeters ?: Int.MAX_VALUE) < 600)
        assertTrue((local[1].distanceMeters ?: 0) in 2500..3500)
    }

    @Test
    fun keepsLocalResultsAheadOfGlobalFallback() {
        val candidates = listOf(
            PlaceSearchResult("Красная площадь", "Москва", 55.7539, 37.6208),
            PlaceSearchResult("Площадь Ленина", "Оренбург", 51.7675, 55.1010),
        )

        val ranked = rankAndDeduplicatePlaces(
            candidates = candidates,
            biasLat = userLat,
            biasLon = userLon,
            maxDistanceMeters = null,
        )

        assertEquals("Площадь Ленина", ranked[0].name)
        assertEquals("Красная площадь", ranked[1].name)
        assertTrue((ranked[1].distanceMeters ?: 0) > 1_000_000)
    }
}
