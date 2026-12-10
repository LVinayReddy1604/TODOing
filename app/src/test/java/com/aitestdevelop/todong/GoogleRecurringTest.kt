package com.aitestdevelop.todong

import com.aitestdevelop.todong.data.google.GoogleTasksMcp
import com.aitestdevelop.todong.data.google.McpRule
import com.aitestdevelop.todong.data.google.McpTask
import com.aitestdevelop.todong.data.local.ItemStateEntity
import com.aitestdevelop.todong.data.repo.TodoRepository.Companion.buildAgenda
import com.aitestdevelop.todong.domain.ItemStatus
import com.aitestdevelop.todong.domain.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GoogleRecurringTest {
    private val decStart = LocalDate.of(2026, 12, 1)
    private val decEnd = LocalDate.of(2026, 12, 31)

    private fun task(date: String, rule: McpRule?, completed: Boolean = false) = McpTask(
        id = "abc", title = "Sirisha akka bday ", completed = completed, scheduledDate = date, recurrenceRule = rule,
    )

    @Test fun yearlySeriesGivesTheReturnedOccurrence() {
        val occ = GoogleTasksMcp.expand(task("2026-12-14", McpRule(1, yearlySchedule = emptyMap())), decStart, decEnd)
        assertEquals(1, occ.size)
        assertEquals(LocalDate.of(2026, 12, 14), occ[0].date)
        assertEquals("Sirisha akka bday", occ[0].title) // trimmed
        assertEquals("mcp:abc:2026-12-14", occ[0].toEntity(1).id)
    }

    @Test fun nonRepeatingTasksAreLeftToRest() {
        assertTrue(GoogleTasksMcp.expand(task("2026-12-14", null), decStart, decEnd).isEmpty())
    }

    @Test fun weeklySeriesFillsTheMonth() {
        val occ = GoogleTasksMcp.expand(task("2026-12-03", McpRule(1, weeklySchedule = emptyMap()), completed = true), decStart, decEnd)
        assertEquals(listOf(3, 10, 17, 24, 31), occ.map { it.date.dayOfMonth })
        // Google's completed flag applies to the returned occurrence only.
        assertTrue(occ.first().completed)
        assertFalse(occ.drop(1).any { it.completed })
    }

    @Test fun everyOtherDay() {
        val occ = GoogleTasksMcp.expand(task("2026-12-28", McpRule(2, dailySchedule = emptyMap())), decStart, decEnd)
        assertEquals(listOf(28, 30), occ.map { it.date.dayOfMonth })
    }

    @Test fun recurringGoogleOccurrenceUsesLocalDoneState() {
        val d = LocalDate.of(2026, 12, 14)
        val row = GoogleTasksMcp.expand(task("2026-12-14", McpRule(1, yearlySchedule = emptyMap())), decStart, decEnd)
            .single().toEntity(1)
        val pending = buildAgenda(d, emptyList(), emptyList(), emptyList(), true, listOf(row)).single()
        assertFalse(pending.done)
        assertEquals("🎂", pending.emoji)
        assertTrue(pending.subtitle!!.contains("🔁"))

        val state = ItemStateEntity(pending.key, d, ItemStatus.DONE, null, false, pending.title, TaskType.GOOGLE_TASK, 1)
        assertTrue(buildAgenda(d, emptyList(), listOf(state), emptyList(), true, listOf(row)).single().done)
    }
}
