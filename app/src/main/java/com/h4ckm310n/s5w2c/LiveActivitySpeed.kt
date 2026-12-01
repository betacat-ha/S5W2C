package com.h4ckm310n.s5w2c

import androidx.annotation.StringRes
import java.text.NumberFormat
import java.util.Locale

internal enum class LiveActivitySpeed(@StringRes val label: Int) {
    DOWNLOAD(R.string.proxy_traffic_download),
    UPLOAD(R.string.proxy_traffic_upload),
    COMBINED(R.string.proxy_live_activity_combined);

    fun bytesPerSecond(traffic: ProxyTraffic): Long = when (this) {
        DOWNLOAD -> traffic.downloadBytesPerSecond
        UPLOAD -> traffic.uploadBytesPerSecond
        COMBINED -> traffic.downloadBytesPerSecond + traffic.uploadBytesPerSecond
    }
}

private val speedUnits = listOf("B/s", "kB/s", "MB/s", "GB/s", "TB/s", "PB/s", "EB/s")

internal fun formatLiveActivityChip(bytesPerSecond: Long, locale: Locale): String {
    var speed = bytesPerSecond.toDouble()
    var unit = 0
    while (speed >= 999.5 && unit < speedUnits.lastIndex) {
        speed /= 1_000
        unit++
    }
    val number = NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = false
        maximumFractionDigits = if (unit > 0 && speed < 9.95) 1 else 0
    }
    return number.format(speed) + speedUnits[unit]
}
