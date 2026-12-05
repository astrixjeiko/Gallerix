package com.astrix.gallerix.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Turns a time in milliseconds into text for the Details screen. Plain Kotlin, so it is easy to test. */
object DateText {

    /**
     * For example "Sat, 5 Dec 2026, 3:42:17 PM" (or "15:42:17" when [use24h]).
     * Returns "Unknown" when the time is missing (0 or less).
     */
    fun full(ms: Long, zone: ZoneId, locale: Locale, use24h: Boolean): String {
        if (ms <= 0L) return "Unknown"
        val pattern = if (use24h) "EEE, d MMM yyyy, HH:mm:ss" else "EEE, d MMM yyyy, h:mm:ss a"
        return DateTimeFormatter.ofPattern(pattern, locale).withZone(zone).format(Instant.ofEpochMilli(ms))
    }

    /** For a time given in seconds (Android's "date added"). */
    fun fullFromSeconds(seconds: Long, zone: ZoneId, locale: Locale, use24h: Boolean): String =
        full(seconds * 1000L, zone, locale, use24h)
}
