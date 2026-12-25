package com.rmc8.mionmobile.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFormat: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy/MM/dd", Locale.getDefault())
}

private val dateTimeFormat: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
}

internal fun formatDate(epochMs: Long): String? {
    if (epochMs <= 0L) return null
    return dateFormat.get()?.format(Date(epochMs))
}

internal fun formatHistoryDate(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return dateTimeFormat.get()?.format(Date(epochMs)).orEmpty()
}

internal fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L)) / 1000L
    return formatDurationSeconds(totalSeconds)
}

internal fun formatDurationSeconds(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val minutes = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, secs)
    } else {
        "%d:%02d".format(minutes, secs)
    }
}
