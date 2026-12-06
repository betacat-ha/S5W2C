package com.h4ckm310n.s5w2c

import androidx.annotation.StringRes
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

internal enum class LiveActivitySpeed(@StringRes val label: Int) {
    BOTH(R.string.proxy_live_activity_both),
    DOWNLOAD(R.string.proxy_traffic_download),
    UPLOAD(R.string.proxy_traffic_upload),
    COMBINED(R.string.proxy_live_activity_combined);

    fun rates(traffic: ProxyTraffic): List<Long> = when (this) {
        BOTH -> listOf(traffic.uploadBytesPerSecond, traffic.downloadBytesPerSecond)
        DOWNLOAD -> listOf(traffic.downloadBytesPerSecond)
        UPLOAD -> listOf(traffic.uploadBytesPerSecond)
        COMBINED -> listOf(traffic.downloadBytesPerSecond + traffic.uploadBytesPerSecond)
    }
}

private val speedUnits = listOf("B/s", "kB/s", "MB/s", "GB/s", "TB/s", "PB/s", "EB/s")

internal fun formatDualLiveActivityChip(upload: Long, download: Long): String =
    "${formatChipColumn(upload)}·${formatChipColumn(download)}"

private fun formatChipColumn(bytesPerSecond: Long): String {
    val units = "BkMGTPE"
    var speed = bytesPerSecond.toDouble()
    var unit = 0
    while (speed >= 99.5 && unit < units.lastIndex) {
        speed /= 1_000
        unit++
    }
    val number = if (speed < 0.95 && unit > 0) {
        ".${(speed * 10).roundToInt()}"
    } else {
        speed.roundToInt().toString()
    }
    // A figure space reserves the width of a digit without showing a leading zero.
    return number.padStart(2, '\u2007') + units[unit]
}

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
