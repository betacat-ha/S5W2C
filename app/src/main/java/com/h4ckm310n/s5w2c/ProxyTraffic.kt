package com.h4ckm310n.s5w2c

import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToLong

internal data class ProxyTraffic(
    val uploadedBytes: Long = 0,
    val downloadedBytes: Long = 0,
    val uploadBytesPerSecond: Long = 0,
    val downloadBytesPerSecond: Long = 0
) {
    fun withRatesSince(previous: ProxyTraffic, elapsedMillis: Long): ProxyTraffic {
        if (elapsedMillis <= 0) return this
        val samplesPerSecond = 1_000.0 / elapsedMillis
        return copy(
            uploadBytesPerSecond = ((uploadedBytes - previous.uploadedBytes) * samplesPerSecond).roundToLong(),
            downloadBytesPerSecond = ((downloadedBytes - previous.downloadedBytes) * samplesPerSecond).roundToLong()
        )
    }
}

internal class ProxyTrafficCounter {
    private val uploaded = AtomicLong()
    private val downloaded = AtomicLong()

    fun recordUpload(bytes: Int) {
        uploaded.addAndGet(bytes.toLong())
    }

    fun recordDownload(bytes: Int) {
        downloaded.addAndGet(bytes.toLong())
    }

    fun snapshot() = ProxyTraffic(uploadedBytes = uploaded.get(), downloadedBytes = downloaded.get())
}
