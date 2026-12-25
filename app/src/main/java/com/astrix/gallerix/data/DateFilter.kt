package com.astrix.gallerix.data

import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * A date range for the filter button (Recent, Albums and every folder). It works on the day a picture was taken.
 *
 * key is one of: "any", "today", "7d", "30d", "y:2026" (a year) or "m:2026-11" (a month).
 * The range is worked out once when the filter is made, so checking thousands of pictures stays fast.
 */
class DateFilter(val key: String = "any") {
    private var lo = Long.MIN_VALUE
    private var hi = Long.MAX_VALUE

    init {
        val zone = ZoneId.systemDefault()
        fun start(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val today = LocalDate.now()
        when {
            key == "today" -> { lo = start(today); hi = start(today.plusDays(1)) - 1 }
            key == "7d" -> { lo = start(today.minusDays(6)); hi = start(today.plusDays(1)) - 1 }
            key == "30d" -> { lo = start(today.minusDays(29)); hi = start(today.plusDays(1)) - 1 }
            key.startsWith("y:") -> try {
                val y = Year.of(key.removePrefix("y:").toInt())
                lo = start(y.atDay(1)); hi = start(y.plusYears(1).atDay(1)) - 1
            } catch (_: Exception) {
                // not a year: no filter
            }
            key.startsWith("m:") -> try {
                val m = YearMonth.parse(key.removePrefix("m:"))
                lo = start(m.atDay(1)); hi = start(m.plusMonths(1).atDay(1)) - 1
            } catch (_: Exception) {
                // not a month: no filter
            }
        }
    }

    /** True when the key was understood and a range is really set. */
    val isOn: Boolean get() = lo != Long.MIN_VALUE

    fun accepts(item: GalleryItem): Boolean = !isOn || item.dateCreated in lo..hi

    val label: String
        get() = when {
            key == "today" -> "Today"
            key == "7d" -> "Last 7 days"
            key == "30d" -> "Last 30 days"
            key.startsWith("y:") -> key.removePrefix("y:")
            key.startsWith("m:") -> runCatching { monthName(YearMonth.parse(key.removePrefix("m:"))) }.getOrDefault("")
            else -> "Any time"
        }

    override fun equals(other: Any?): Boolean = other is DateFilter && other.key == key
    override fun hashCode(): Int = key.hashCode()

    companion object {
        val ANY = DateFilter("any")
        val PRESETS = listOf("today", "7d", "30d")

        fun year(y: Int) = DateFilter("y:$y")
        fun month(m: YearMonth) = DateFilter("m:$m")

        fun monthName(m: YearMonth): String =
            "${m.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${m.year}"
    }
}

/** The line shown when the type filter and/or the date filter hide everything. */
fun filterEmptyText(kind: MediaFilter, date: DateFilter): String =
    if (date.isOn) "Nothing from ${date.label.lowercase()}" else kind.emptyText