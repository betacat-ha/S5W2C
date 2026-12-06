package com.h4ckm310n.s5w2c

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveActivitySpeedTest {
    @Test
    fun displayModesSelectTheExpectedRate() {
        val traffic = ProxyTraffic(uploadBytesPerSecond = 270, downloadBytesPerSecond = 1050)

        assertEquals(listOf(270L, 1050L), LiveActivitySpeed.BOTH.rates(traffic))
        assertEquals(listOf(1050L), LiveActivitySpeed.DOWNLOAD.rates(traffic))
        assertEquals(listOf(270L), LiveActivitySpeed.UPLOAD.rates(traffic))
        assertEquals(listOf(1320L), LiveActivitySpeed.COMBINED.rates(traffic))
    }

    @Test
    fun dualChipKeepsThreeCharactersPerDirectionAcrossUnitChanges() {
        assertEquals("\u20070B·99B", formatDualLiveActivityChip(0, 99))
        assertEquals(".1k·\u20071k", formatDualLiveActivityChip(100, 999))
        assertEquals("12k·34M", formatDualLiveActivityChip(12_345, 34_000_000))
        assertEquals(".1M·\u20079E", formatDualLiveActivityChip(99_500, Long.MAX_VALUE))
    }

    @Test
    fun chipUsesCompactUnitsAndLocalizedDecimals() {
        val examples = mapOf(0L to "0B/s", 999L to "999B/s", 1200L to "1.2kB/s", 999_999L to "1MB/s")
        examples.forEach { (speed, label) -> assertEquals(label, formatLiveActivityChip(speed, Locale.US)) }
        assertEquals("1,2kB/s", formatLiveActivityChip(1200L, Locale.GERMANY))
        assertTrue(formatLiveActivityChip(Long.MAX_VALUE, Locale.US).length <= 7)
    }
}
