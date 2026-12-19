package com.karuhundeveloper.tonedrop.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDurationSec(durationMs: Long): String {
    val sec = durationMs / 1000.0
    return String.format(Locale.US, "%.1fs", sec)
}

fun formatSnr(snrDb: Double): String = String.format(Locale.US, "%.1f dB", snrDb)

fun formatScore(score: Double): String = String.format(Locale.US, "%.2f", score)

fun formatTime(timestampMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return formatter.format(Date(timestampMs))
}
