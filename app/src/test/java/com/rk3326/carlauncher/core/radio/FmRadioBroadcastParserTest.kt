package com.rk3326.carlauncher.core.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FmRadioBroadcastParserTest {

    @Test
    fun normalizeFrequency_handlesAllHeadUnitUnits() {
        assertEquals("104.2 FM" to 104200, FmRadioBroadcastParser.normalizeFrequency(104200))
        assertEquals("104.2 FM" to 104200, FmRadioBroadcastParser.normalizeFrequency(10420))
        assertEquals("104.2 FM" to 104200, FmRadioBroadcastParser.normalizeFrequency(1042))
        assertEquals("104.2 FM" to 104200, FmRadioBroadcastParser.normalizeFrequency(104.2))
        assertEquals("101.7 FM" to 101700, FmRadioBroadcastParser.normalizeFrequency("FM 101.70 MHz"))
        assertEquals("88.5 FM" to 88500, FmRadioBroadcastParser.normalizeFrequency("88,5 FM"))
        assertEquals("1035 AM" to 1035, FmRadioBroadcastParser.normalizeFrequency(1035, bandHint = "AM"))
        assertNull(FmRadioBroadcastParser.normalizeFrequency("not a freq"))
        assertNull(FmRadioBroadcastParser.normalizeFrequency(0))
    }

    @Test
    fun parseBroadcast_handlesVendorIntents() {
        val fyt = FmRadioBroadcastParser.parseBroadcast(
            action = "com.syu.radio.update",
            extras = mapOf("freq" to 104200, "ps" to "Европа Плюс", "band" to "FM", "playing" to true),
        )
        assertNotNull(fyt)
        assertEquals("104.2 FM", fyt!!.frequencyLabel)
        assertEquals("Европа Плюс", fyt.stationName)
        assertEquals("FYT/SYU", fyt.driver)
        assertEquals(true, fyt.isActive)

        val mtc = FmRadioBroadcastParser.parseBroadcast(
            action = "com.microntek.radio.report",
            extras = mapOf("frequency" to 9940, "rds_name" to "Дорожное Радио", "mute" to 0),
        )
        assertNotNull(mtc)
        assertEquals("99.4 FM", mtc!!.frequencyLabel)
        assertEquals("Дорожное Радио", mtc.stationName)
        assertEquals("MTC/HCT", mtc.driver)
        assertEquals(false, mtc.isMuted)

        val topway = FmRadioBroadcastParser.parseBroadcast(
            action = "com.ts.MainUI.RADIO_INFO",
            extras = mapOf("cur_freq" to 1068, "station_name" to "Ретро FM"),
        )
        assertNotNull(topway)
        assertEquals("106.8 FM", topway!!.frequencyLabel)
        assertEquals("Topway/TS", topway.driver)
    }

    @Test
    fun parseBroadcast_appliesCustomMappingOverride() {
        val mapping = CustomRadioMapping(
            listenAction = "com.custom.mcu.RADIO_STATE",
            freqExtraKey = "hz_val",
            stationExtraKey = "rds_txt",
        )
        val parsed = FmRadioBroadcastParser.parseBroadcast(
            action = "com.custom.mcu.RADIO_STATE",
            extras = mapOf("hz_val" to "102.5", "rds_txt" to "DFM"),
            custom = mapping,
        )
        assertNotNull(parsed)
        assertEquals("102.5 FM", parsed!!.frequencyLabel)
        assertEquals("DFM", parsed.stationName)
        assertEquals("Пользовательский", parsed.driver)
    }

    @Test
    fun detectStockRadioPackage_prefersKnownPackagesThenKeywords() {
        val withKnown = listOf(
            "com.example.music" to "Music",
            "com.example.fm" to "FM Радио",
            "com.syu.radio" to "Radio",
        )
        assertEquals("com.syu.radio", FmRadioBroadcastParser.detectStockRadioPackage(withKnown))

        val withKeyword = listOf(
            "com.rk3326.carlauncher" to "Радио Лаунчер",
            "com.vendor.tuner" to "Штатное Радио",
        )
        assertEquals("com.vendor.tuner", FmRadioBroadcastParser.detectStockRadioPackage(withKeyword))
        assertTrue(FmRadioBroadcastParser.KNOWN_RADIO_ACTIONS.contains("com.syu.radio.update"))
    }
}
