package com.aitestdevelop.todong.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How often a task comes back. Stored by name in Room and Firestore. */
enum class Repeat(val label: String, val unit: ChronoUnit?) {
    NONE("Doesn't repeat", null),
    DAILY("Every day", ChronoUnit.DAYS),
    WEEKDAYS("Weekdays", ChronoUnit.DAYS),
    WEEKLY("Every week", ChronoUnit.WEEKS),
    MONTHLY("Every month", ChronoUnit.MONTHS),
    YEARLY("Every year", ChronoUnit.YEARS);

    /** Short tag shown on rows, e.g. "🔁 yearly". */
    val tag: String
        get() = when (this) {
            NONE -> ""
            DAILY -> "🔁 daily"
            WEEKDAYS -> "🔁 weekdays"
            WEEKLY -> "🔁 weekly"
            MONTHLY -> "🔁 monthly"
            YEARLY -> "🔁 yearly"
        }

    companion object {
        fun fromName(name: String?): Repeat = entries.firstOrNull { it.name == name } ?: NONE
    }
}

/**
 * Pure recurrence maths. A task spans [start]..[end] (one or more days); when it repeats,
 * the same span starts again every period. Monthly/yearly repeats clamp to the end of short
 * months (31 Jan → 28 Feb), and yearly 29 Feb → 28 Feb.
 */
object Recurrence {

    /**
     * The start date of the occurrence that covers [date], or null if the task isn't on that day.
     * [until] (inclusive) stops the series: no occurrence may *start* after it.
     */
    fun occurrenceStart(
        start: LocalDate,
        end: LocalDate,
        repeat: Repeat,
        until: LocalDate?,
        date: LocalDate,
    ): LocalDate? {
        if (date.isBefore(start)) return null
        val len = ChronoUnit.DAYS.between(start, end).coerceAtLeast(0)
        if (repeat == Repeat.NONE) return if (date.isAfter(end)) null else start

        if (repeat == Repeat.WEEKDAYS) {
            // Single-day weekday series: every Mon–Fri on/after start.
            val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
            if (weekend || (until != null && date.isAfter(until))) return null
            return date
        }

        val unit = repeat.unit!!
        // +1: between() undercounts when start is clamped (31 Jan + 1 month = 28 Feb).
        var k = unit.between(start, date) + 1
        // Walk back over earlier occurrences that may still cover [date] (multi-day spans).
        while (k >= 0) {
            val occ = start.plus(k, unit)
            if (occ.isAfter(date)) { k--; continue }
            if (ChronoUnit.DAYS.between(occ, date) > len) return null
            if (until != null && occ.isAfter(until)) { k--; continue }
            return occ
        }
        return null
    }

    fun occursOn(start: LocalDate, end: LocalDate, repeat: Repeat, until: LocalDate?, date: LocalDate) =
        occurrenceStart(start, end, repeat, until, date) != null

    /** First occurrence start on or after [from] (used for "upcoming birthdays"). */
    fun nextOccurrence(start: LocalDate, end: LocalDate, repeat: Repeat, until: LocalDate?, from: LocalDate): LocalDate? {
        occurrenceStart(start, end, repeat, until, from)?.let { return maxOf(it, from) }
        if (repeat == Repeat.NONE) return if (start.isAfter(from)) start else null
        var d = from
        repeat(400) {
            d = d.plusDays(1)
            occurrenceStart(start, end, repeat, until, d)?.let { return it }
            if (until != null && d.isAfter(until)) return null
        }
        return null
    }
}
