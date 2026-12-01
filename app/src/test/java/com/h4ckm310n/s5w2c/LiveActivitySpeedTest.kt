package com.h4ckm310n.s5w2c

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveActivitySpeedTest {
    @Test
    fun displayModesSelectTheExpectedRate() {
        val traffic = ProxyTraffic(uploadBytesPerSecond = 270, downloadBytesPerSecond = 1050)

        assertEquals(1050L, LiveActivitySpeed.DOWNLOAD.bytesPerSecond(traffic))
        assertEquals(270L, LiveActivitySpeed.UPLOAD.bytesPerSecond(traffic))
        assertEquals(1320L, LiveActivitySpeed.COMBINED.bytesPerSecond(traffic))
    }

    @Test
    fun chipUsesCompactUnitsAndLocalizedDecimals() {
        val examples = mapOf(0L to "0B/s", 999L to "999B/s", 1200L to "1.2kB/s", 999_999L to "1MB/s")
        examples.forEach { (speed, label) -> assertEquals(label, formatLiveActivityChip(speed, Locale.US)) }
        assertEquals("1,2kB/s", formatLiveActivityChip(1200L, Locale.GERMANY))
        assertTrue(formatLiveActivityChip(Long.MAX_VALUE, Locale.US).length <= 7)
    }
}
