package com.aitestdevelop.todong

import com.aitestdevelop.todong.data.local.ItemStateEntity
import com.aitestdevelop.todong.data.local.TaskEntity
import com.aitestdevelop.todong.data.repo.TodoRepository.Companion.buildAgenda
import com.aitestdevelop.todong.domain.ItemStatus
import com.aitestdevelop.todong.domain.Recurrence
import com.aitestdevelop.todong.domain.Repeat
import com.aitestdevelop.todong.domain.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {
    private val d = LocalDate.of(2026, 12, 14) // a Monday

    private fun on(start: LocalDate, repeat: Repeat, date: LocalDate, end: LocalDate = start, until: LocalDate? = null) =
        Recurrence.occursOn(start, end, repeat, until, date)

    @Test fun yearlyBirthdayComesBackEveryYear() {
        assertTrue(on(d, Repeat.YEARLY, d))
        assertTrue(on(d, Repeat.YEARLY, d.plusYears(1)))
        assertTrue(on(d, Repeat.YEARLY, d.plusYears(5)))
        assertFalse(on(d, Repeat.YEARLY, d.plusYears(1).plusDays(1)))
        assertFalse(on(d, Repeat.YEARLY, d.minusYears(1))) // never before the start
    }

    @Test fun weeklyAndDaily() {
        assertTrue(on(d, Repeat.WEEKLY, d.plusWeeks(3)))
        assertFalse(on(d, Repeat.WEEKLY, d.plusDays(3)))
        assertTrue(on(d, Repeat.DAILY, d.plusDays(17)))
    }

    @Test fun weekdaysSkipWeekends() {
        assertTrue(on(d, Repeat.WEEKDAYS, d.plusDays(4)))  // Friday
        assertFalse(on(d, Repeat.WEEKDAYS, d.plusDays(5))) // Saturday
        assertFalse(on(d, Repeat.WEEKDAYS, d.plusDays(6))) // Sunday
        assertTrue(on(d, Repeat.WEEKDAYS, d.plusDays(7)))  // Monday
    }

    @Test fun monthlyClampsShortMonths() {
        val jan31 = LocalDate.of(2027, 1, 31)
        assertTrue(on(jan31, Repeat.MONTHLY, LocalDate.of(2027, 2, 28)))
        assertTrue(on(jan31, Repeat.MONTHLY, LocalDate.of(2027, 3, 31)))
        assertFalse(on(jan31, Repeat.MONTHLY, LocalDate.of(2027, 3, 28)))
    }

    @Test fun untilStopsTheSeries() {
        val until = d.plusWeeks(2)
        assertTrue(on(d, Repeat.WEEKLY, d.plusWeeks(2), until = until))
        assertFalse(on(d, Repeat.WEEKLY, d.plusWeeks(3), until = until))
    }

    @Test fun multiDaySpanRepeats() {
        // A 3-day trip every month: 14th-16th each month.
        val end = d.plusDays(2)
        assertTrue(on(d, Repeat.MONTHLY, LocalDate.of(2027, 1, 16), end))
        assertFalse(on(d, Repeat.MONTHLY, LocalDate.of(2027, 1, 17), end))
        assertEquals(
            LocalDate.of(2027, 1, 14),
            Recurrence.occurrenceStart(d, end, Repeat.MONTHLY, null, LocalDate.of(2027, 1, 15)),
        )
    }

    @Test fun nextOccurrenceFindsUpcomingBirthday() {
        val bday = LocalDate.of(2020, 12, 14)
        assertEquals(d, Recurrence.nextOccurrence(bday, bday, Repeat.YEARLY, null, LocalDate.of(2026, 12, 10)))
        assertNull(Recurrence.nextOccurrence(bday, bday, Repeat.NONE, null, LocalDate.of(2026, 12, 10)))
    }

    @Test fun eachOccurrenceKeepsItsOwnState() {
        val t = TaskEntity(
            id = "b", title = "Friend's bday", notes = null, type = TaskType.BIRTHDAY,
            startDate = d, endDate = d, time = null, link = null, notify = false, notifyTime = null,
            createdAt = 0, updatedAt = 0, repeat = Repeat.YEARLY,
        )
        val doneThisYear = ItemStateEntity("t:b", d, ItemStatus.DONE, null, false, t.title, t.type, 1)
        val thisYear = buildAgenda(d, listOf(t), listOf(doneThisYear), emptyList(), true)
        val nextYear = buildAgenda(d.plusYears(1), listOf(t), emptyList(), emptyList(), true)
        assertTrue(thisYear.single().done)
        assertFalse(nextYear.single().done)
        assertTrue(nextYear.single().subtitle!!.contains("🔁 yearly"))
    }
}
