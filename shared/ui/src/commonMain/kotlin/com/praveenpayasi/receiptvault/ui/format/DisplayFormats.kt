package com.praveenpayasi.receiptvault.ui.format

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.format.DayOfWeekNames
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.Padding
import kotlinx.datetime.format.char
import kotlinx.datetime.minus
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Locale-independent English formatting shared by the Compose and native screens. */
object DisplayFormats {
    private val shortDate =
        LocalDate.Format {
            dayOfWeek(DayOfWeekNames.ENGLISH_ABBREVIATED)
            chars(", ")
            day(padding = Padding.NONE)
            char(' ')
            monthName(MonthNames.ENGLISH_ABBREVIATED)
        }

    private val longDate =
        LocalDate.Format {
            day(padding = Padding.NONE)
            char(' ')
            monthName(MonthNames.ENGLISH_ABBREVIATED)
            char(' ')
            year()
        }

    /** "December 2026" */
    fun month(month: YearMonth): String = "${MonthNames.ENGLISH_FULL.names[month.month.ordinal]} ${month.year}"

    /** "Today", "Yesterday", "Fri, 18 Dec" or "18 Dec 2025" for other years. */
    fun expenseDate(
        date: LocalDate,
        today: LocalDate,
    ): String =
        when {
            date == today -> "Today"
            date == today.minus(DatePeriod(days = 1)) -> "Yesterday"
            date.year == today.year -> shortDate.format(date)
            else -> longDate.format(date)
        }

    /** "18 Dec 2026" */
    fun fullDate(date: LocalDate): String = longDate.format(date)

    /** "just now", "5 min ago", "3 h ago", "2 d ago". */
    fun relative(
        instant: Instant,
        now: Instant,
    ): String {
        val elapsed = now - instant
        return when {
            elapsed < 1.minutes -> "just now"
            elapsed < 1.hours -> "${elapsed.inWholeMinutes} min ago"
            elapsed < 24.hours -> "${elapsed.inWholeHours} h ago"
            else -> "${elapsed.inWholeDays} d ago"
        }
    }
}
