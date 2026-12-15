package com.skeptical.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Format {
    private val dateTime = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH)
    private val timeOnly = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ENGLISH)

    fun bytes(value: Long, decimals: Int = 1): String {
        if (value <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (kotlin.math.ln(value.toDouble()) / kotlin.math.ln(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val scaled = value / Math.pow(1024.0, digitGroups.toDouble())
        return if (digitGroups == 0) "${value} B" else String.format(Locale.ENGLISH, "%.${decimals}f %s", scaled, units[digitGroups])
    }

    fun bytesPerSec(value: Double): String = "${bytes(value.toLong(), 1)}/s"

    fun percent(value: Double, decimals: Int = 0): String =
        String.format(Locale.ENGLISH, "%.${decimals}f%%", value.coerceIn(0.0, 100.0))

    fun mhz(value: Double): String = if (value >= 1000) String.format(Locale.ENGLISH, "%.2f GHz", value / 1000.0) else "${value.roundToInt()} MHz"

    fun temp(value: Double?): String = if (value == null || value <= 0.0) "N/A" else String.format(Locale.ENGLISH, "%.0f°C", value)

    fun uptime(seconds: Long): String {
        val d = seconds / 86400
        val h = (seconds % 86400) / 3600
        val m = (seconds % 3600) / 60
        return when {
            d > 0 -> "${d}d ${h}h ${m}m"
            h > 0 -> "${h}h ${m}m"
            else -> "${m}m"
        }
    }

    fun dateTime(epochMillis: Long): String =
        if (epochMillis <= 0) "—" else dateTime.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault()))

    fun time(epochMillis: Long): String =
        if (epochMillis <= 0) "—" else timeOnly.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault()))

    fun relative(epochMillis: Long): String {
        if (epochMillis <= 0) return "—"
        val diff = abs(System.currentTimeMillis() - epochMillis) / 1000
        return when {
            diff < 10 -> "just now"
            diff < 60 -> "${diff}s ago"
            diff < 3600 -> "${diff / 60}m ago"
            diff < 86400 -> "${diff / 3600}h ago"
            diff < 604800 -> "${diff / 86400}d ago"
            else -> dateTime(epochMillis).substringBefore(",")
        }
    }

    fun num1(value: Double?): String = if (value == null) "—" else String.format(Locale.ENGLISH, "%.1f", value)

    fun isoNow(): String = java.time.OffsetDateTime.now().toString()
}

fun truncateSafe(text: String, max: Int): String =
    if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"
