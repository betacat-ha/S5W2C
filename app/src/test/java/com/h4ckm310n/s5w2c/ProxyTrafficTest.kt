package com.h4ckm310n.s5w2c

import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Test

class ProxyTrafficTest {
    @Test
    fun onlineDevicesCountsEachAddressOnceAndKeepsItDuringBriefDisconnects() {
        var now = 0L
        val counter = ProxyTrafficCounter { now }
        val first = InetAddress.getByName("192.0.2.1")
        val second = InetAddress.getByName("192.0.2.2")

        counter.withClient(first) {
            counter.withClient(first) {
                assertEquals(1, counter.snapshot().onlineDevices)
                counter.withClient(second) {
                    assertEquals(2, counter.snapshot().onlineDevices)
                }
            }
            now = 5_000
            assertEquals(1, counter.snapshot().onlineDevices)
        }
        now = 9_999
        assertEquals(1, counter.snapshot().onlineDevices)
        counter.withClient(first) {
            now = 10_000
            assertEquals(1, counter.snapshot().onlineDevices)
        }
        now = 14_999
        assertEquals(1, counter.snapshot().onlineDevices)
        now = 15_000
        assertEquals(0, counter.snapshot().onlineDevices)
    }

    @Test
    fun failedConnectionExpiresAfterTheDisconnectGracePeriod() {
        var now = 0L
        val counter = ProxyTrafficCounter { now }
        val client = InetAddress.getByName("192.0.2.1")
        val failure = IllegalStateException("Connection failed")

        val result = runCatching { counter.withClient(client) { throw failure } }
        assertEquals(failure, result.exceptionOrNull())
        assertEquals(1, counter.snapshot().onlineDevices)
        now = 5_000
        assertEquals(0, counter.snapshot().onlineDevices)
    }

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
