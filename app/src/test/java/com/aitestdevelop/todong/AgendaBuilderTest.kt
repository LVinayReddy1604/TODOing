package com.aitestdevelop.todong

import com.aitestdevelop.todong.data.calendar.CalEvent
import com.aitestdevelop.todong.data.local.ItemStateEntity
import com.aitestdevelop.todong.data.local.TaskEntity
import com.aitestdevelop.todong.data.repo.TodoRepository.Companion.buildAgenda
import com.aitestdevelop.todong.data.repo.TodoRepository.Companion.normalizeLink
import com.aitestdevelop.todong.domain.ItemStatus
import com.aitestdevelop.todong.domain.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AgendaBuilderTest {
    private val d1 = LocalDate.of(2026, 12, 10)

    private fun task(id: String, start: LocalDate, end: LocalDate = start) = TaskEntity(
        id = id, title = "task $id", notes = null, type = TaskType.LEARNING,
        startDate = start, endDate = end, time = null, link = null, notify = false,
        notifyTime = null, createdAt = 0, updatedAt = 0,
    )

    private fun state(key: String, date: LocalDate, status: ItemStatus, to: LocalDate? = null, pDone: Boolean = false) =
        ItemStateEntity(key, date, status, to, pDone, "t", TaskType.OTHER, 1)

    @Test
    fun rangeTaskAppearsEveryDayInRange() {
        val t = task("a", d1, d1.plusDays(2))
        (0L..2L).forEach { assertEquals(1, buildAgenda(d1.plusDays(it), listOf(t), emptyList(), emptyList(), true).size) }
        assertTrue(buildAgenda(d1.plusDays(3), listOf(t), emptyList(), emptyList(), true).isEmpty())
        assertEquals("day 2/3", buildAgenda(d1.plusDays(1), listOf(t), emptyList(), emptyList(), true)[0].subtitle)
    }

    @Test
    fun postponedItemMovesToTargetDay() {
        val t = task("a", d1)
        val s = state("t:a", d1, ItemStatus.POSTPONED, d1.plusDays(1))
        assertTrue(buildAgenda(d1, listOf(t), listOf(s), emptyList(), true).isEmpty())
        val next = buildAgenda(d1.plusDays(1), listOf(t), listOf(s), emptyList(), true)
        assertEquals(1, next.size)
        assertEquals(d1, next[0].postponedFrom)
        assertEquals(d1, next[0].stateDate)
    }

    @Test
    fun postponedRangeOccurrenceDoesNotCollideWithNextDay() {
        val t = task("a", d1, d1.plusDays(1))
        val s = state("t:a", d1, ItemStatus.POSTPONED, d1.plusDays(1), pDone = true)
        val next = buildAgenda(d1.plusDays(1), listOf(t), listOf(s), emptyList(), true)
        assertEquals(2, next.size) // its own day-2 occurrence + the postponed day-1 copy
        assertEquals(1, next.count { it.done })
    }

    @Test
    fun skippedHiddenWhenSettingOff() {
        val t = task("a", d1)
        val s = state("t:a", d1, ItemStatus.SKIPPED)
        assertTrue(buildAgenda(d1, listOf(t), listOf(s), emptyList(), false).isEmpty())
        assertTrue(buildAgenda(d1, listOf(t), listOf(s), emptyList(), true)[0].skipped)
    }

    @Test
    fun birthdaysFirstAndDoneLast() {
        val bday = CalEvent("uid1", "Rahul's birthday", d1, d1, null, true, 0, "Birthdays", true)
        val t1 = task("a", d1)
        val t2 = task("b", d1)
        val s = state("t:a", d1, ItemStatus.DONE)
        val list = buildAgenda(d1, listOf(t1, t2), listOf(s), listOf(bday), true)
        assertEquals(TaskType.BIRTHDAY, list.first().type)
        assertTrue(list.last().done)
    }

    @Test
    fun linksAreNormalized() {
        assertEquals("https://youtube.com/x", normalizeLink("youtube.com/x"))
        assertEquals("http://a.b", normalizeLink(" http://a.b "))
        assertEquals(null, normalizeLink("  "))
    }
}
