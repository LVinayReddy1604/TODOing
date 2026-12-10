package com.aitestdevelop.todong

import com.aitestdevelop.todong.data.repo.TodoRepository.Companion.sortItems
import com.aitestdevelop.todong.domain.AgendaItem
import com.aitestdevelop.todong.domain.SortMode
import com.aitestdevelop.todong.domain.TaskType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SortTest {
    private val d = LocalDate.of(2026, 12, 10)

    private fun item(title: String, time: LocalTime? = null, created: Long? = null, type: TaskType = TaskType.OTHER) =
        AgendaItem(
            key = "t:$title", stateDate = d, title = title, type = type, emoji = type.emoji,
            isEvent = false, allDay = time == null, time = time, subtitle = null, link = null,
            done = false, skipped = false, postponedFrom = null, color = null, taskId = title,
            notifyTime = null, createdAt = created,
        )

    private val a = item("banana", LocalTime.of(18, 0), created = 1)
    private val b = item("apple", LocalTime.of(9, 0), created = 3)
    private val c = item("cherry", null, created = 2, type = TaskType.BIRTHDAY)
    private val all = listOf(a, b, c)

    private fun titles(m: SortMode, pos: Map<String, Int> = emptyMap()) = sortItems(all, m, pos).map { it.title }

    @Test fun smart() = assertEquals(listOf("cherry", "apple", "banana"), titles(SortMode.SMART))
    @Test fun time() = assertEquals(listOf("apple", "banana", "cherry"), titles(SortMode.TIME))
    @Test fun added() = assertEquals(listOf("apple", "cherry", "banana"), titles(SortMode.ADDED))
    @Test fun alpha() = assertEquals(listOf("apple", "banana", "cherry"), titles(SortMode.ALPHA))

    @Test fun custom() = assertEquals(
        listOf("banana", "cherry", "apple"),
        titles(SortMode.CUSTOM, mapOf(a.uid to 0, c.uid to 1)), // apple unplaced → last
    )
}
