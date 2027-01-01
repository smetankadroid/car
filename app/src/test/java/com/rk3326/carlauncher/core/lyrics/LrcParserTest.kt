package com.rk3326.carlauncher.core.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesStandardAndMillisecondTimestamps() {
        val raw = """
            [ar:Тестовый Артист]
            [ti:Ночная Дорога]
            [al:Альбом]
            [00:05.50]Первая строка
            [00:12.345]Вторая строка
            [01:02:25]Третья строка
            [01:10]Четвёртая строка
        """.trimIndent()

        val doc = LrcParser.parse(raw, source = "test")
        assertTrue(doc.isSynced)
        assertEquals(4, doc.lines.size)
        assertEquals(5_500L, doc.lines[0].timeMs)
        assertEquals("Первая строка", doc.lines[0].text)
        assertEquals(12_345L, doc.lines[1].timeMs)
        assertEquals(62_250L, doc.lines[2].timeMs)
        assertEquals(70_000L, doc.lines[3].timeMs)
    }

    @Test
    fun expandsMultipleTimestampsPerLineAndSorts() {
        val raw = """
            [00:30.00][00:10.00]Припев звучит громко
            [00:20.00]Куплет между ними
        """.trimIndent()

        val doc = LrcParser.parse(raw)
        assertEquals(3, doc.lines.size)
        assertEquals(10_000L, doc.lines[0].timeMs)
        assertEquals("Припев звучит громко", doc.lines[0].text)
        assertEquals(20_000L, doc.lines[1].timeMs)
        assertEquals(30_000L, doc.lines[2].timeMs)
    }

    @Test
    fun appliesOffsetAndStripsInlineWordTags() {
        val raw = """
            [offset:500]
            [00:01.00]<00:01.00>Свет <00:01.40>фар <00:01.80>впереди
            [00:00.20]Раннее вступление
        """.trimIndent()

        val doc = LrcParser.parse(raw)
        assertEquals(2, doc.lines.size)
        assertEquals(0L, doc.lines[0].timeMs)
        assertEquals("Раннее вступление", doc.lines[0].text)
        assertEquals(500L, doc.lines[1].timeMs)
        assertEquals("Свет фар впереди", doc.lines[1].text)
    }

    @Test
    fun handlesPlainUnsyncedLyricsGracefully() {
        val raw = """
            [ar:Artist]
            Первая строка без таймкода
            Вторая строка без таймкода
        """.trimIndent()

        val doc = LrcParser.parse(raw)
        assertFalse(doc.isSynced)
        assertEquals(2, doc.lines.size)
        assertEquals("Первая строка без таймкода", doc.lines[0].text)
    }

    @Test
    fun binarySearchFindsExpectedActiveLine() {
        val lines = listOf(
            LrcLine(2_000L, "A"),
            LrcLine(5_000L, "B"),
            LrcLine(5_000L, "B2"),
            LrcLine(12_000L, "C"),
            LrcLine(25_000L, "D"),
        )

        assertEquals(-1, LrcParser.findActiveLineIndex(emptyList(), 5_000L))
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 0L))
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 1_999L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 2_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 4_999L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 5_000L))
        assertEquals(3, LrcParser.findActiveLineIndex(lines, 15_000L))
        assertEquals(4, LrcParser.findActiveLineIndex(lines, 99_999L))
    }
}
