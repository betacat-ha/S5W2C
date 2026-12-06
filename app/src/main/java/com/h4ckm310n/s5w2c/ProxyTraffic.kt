package com.h4ckm310n.s5w2c

import java.net.InetAddress
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToLong

private const val DEVICE_DISCONNECT_GRACE_MILLIS = 5_000L

internal data class ProxyTraffic(
    val uploadedBytes: Long = 0,
    val downloadedBytes: Long = 0,
    val uploadBytesPerSecond: Long = 0,
    val downloadBytesPerSecond: Long = 0,
    val onlineDevices: Int = 0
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

internal class ProxyTrafficCounter(
    private val elapsedMillis: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private class ClientConnections {
        var count = 0
        var disconnectedAtMillis = 0L
    }

    private val uploaded = AtomicLong()
    private val downloaded = AtomicLong()
    private val clients = mutableMapOf<InetAddress, ClientConnections>()

    fun recordUpload(bytes: Int) {
        uploaded.addAndGet(bytes.toLong())
    }

    fun recordDownload(bytes: Int) {
        downloaded.addAndGet(bytes.toLong())
    }

    fun withClient(address: InetAddress, action: () -> Unit) {
        synchronized(clients) {
            clients.getOrPut(address) { ClientConnections() }.count++
        }
        try {
            action()
        } finally {
            synchronized(clients) {
                val connections = clients.getValue(address)
                connections.count--
                if (connections.count == 0) connections.disconnectedAtMillis = elapsedMillis()
            }
        }
    }

    fun snapshot() = ProxyTraffic(
        uploadedBytes = uploaded.get(),
        downloadedBytes = downloaded.get(),
        onlineDevices = synchronized(clients) {
            val now = elapsedMillis()
            clients.values.removeAll { connections ->
                connections.count == 0 &&
                    now - connections.disconnectedAtMillis >= DEVICE_DISCONNECT_GRACE_MILLIS
            }
            clients.size
        }
    )
}
