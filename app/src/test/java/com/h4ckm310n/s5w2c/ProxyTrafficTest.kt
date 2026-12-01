package com.h4ckm310n.s5w2c

import org.junit.Assert.assertEquals
import org.junit.Test

class ProxyTrafficTest {
    @Test
    fun ratesUseTheActualSampleIntervalWithoutChangingTotals() {
        val counter = ProxyTrafficCounter()
        counter.recordUpload(400)
        counter.recordDownload(900)
        val previous = counter.snapshot()

        counter.recordUpload(600)
        counter.recordDownload(1500)
        val sample = counter.snapshot()

        assertEquals(
            ProxyTraffic(
                uploadedBytes = 1000,
                downloadedBytes = 2400,
                uploadBytesPerSecond = 400,
                downloadBytesPerSecond = 1000
            ),
            sample.withRatesSince(previous, elapsedMillis = 1500)
        )
        assertEquals(sample, counter.snapshot().withRatesSince(sample, elapsedMillis = 1000))
        assertEquals(sample, sample.withRatesSince(previous, elapsedMillis = 0))
    }

    @Test
    fun countersKeepIndependentSessionsAndSupportTotalsLargerThanInt() {
        val previousSession = ProxyTrafficCounter()
        previousSession.recordDownload(Int.MAX_VALUE)
        previousSession.recordDownload(42)

        assertEquals(Int.MAX_VALUE.toLong() + 42, previousSession.snapshot().downloadedBytes)
        assertEquals(ProxyTraffic(), ProxyTrafficCounter().snapshot())
    }
}
