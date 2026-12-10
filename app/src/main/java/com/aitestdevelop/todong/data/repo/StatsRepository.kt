package com.aitestdevelop.todong.data.repo

import com.aitestdevelop.todong.data.calendar.CalendarSource
import com.aitestdevelop.todong.data.local.AppDatabase
import com.aitestdevelop.todong.data.prefs.SettingsRepository
import com.aitestdevelop.todong.domain.ItemStatus
import com.aitestdevelop.todong.domain.Recurrence
import com.aitestdevelop.todong.domain.Repeat
import com.aitestdevelop.todong.domain.TaskType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class StatsRange(val label: String) { WEEK("Week"), MONTH("Month"), ALL("All time") }

data class Stats(
    val from: LocalDate,
    val to: LocalDate,
    val completed: Int,
    val created: Int,
    val skipped: Int,
    val postponed: Int,
    val scheduledTasks: Int,
    val completedTasks: Int,
    val eventsChecked: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val perDay: List<Pair<LocalDate, Int>>,
    val byType: List<Pair<TaskType, Int>>,
    val upcomingBirthdays: List<Pair<LocalDate, String>>,
) {
    val completionRate: Float =
        if (scheduledTasks == 0) 0f else (completedTasks.toFloat() / scheduledTasks).coerceIn(0f, 1f)

    val verdict: String
        get() = when {
            completed == 0 && scheduledTasks == 0 -> "blank canvas era. add something fun 🎨"
            completionRate >= 0.9f -> "you ate this. no crumbs 💅"
            completionRate >= 0.7f -> "main character energy ✨"
            completionRate >= 0.4f -> "lowkey productive, highkey proud 🫶"
            completionRate > 0f -> "it's giving... procrastination 😭"
            else -> "bestie, the to-do list misses you 🥲"
        }
}

class StatsRepository(
    private val db: AppDatabase,
    private val calendar: CalendarSource,
    private val settings: SettingsRepository,
) {
    suspend fun compute(range: StatsRange): Stats {
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val tasks = db.tasks().active()
        val from = when (range) {
            StatsRange.WEEK -> today.minusDays(6)
            StatsRange.MONTH -> today.minusDays(29)
            StatsRange.ALL -> listOfNotNull(
                db.states().earliestDate(),
                tasks.minOfOrNull { it.startDate },
                tasks.minOfOrNull { Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() },
            ).minOrNull()?.coerceAtMost(today) ?: today.minusDays(6)
        }
        val states = db.states().between(from, today)

        fun isDone(s: com.aitestdevelop.todong.data.local.ItemStateEntity) =
            s.status == ItemStatus.DONE || (s.status == ItemStatus.POSTPONED && s.postponedDone)

        val doneStates = states.filter(::isDone)
        // Google Tasks: completion lives in their own table (Google is the source of truth).
        val gTasks = db.googleTasks().between(from, today)
        val gDone = gTasks.filter { it.completed }
        val completedTasks = doneStates.count { it.itemKey.startsWith("t:") } + gDone.size

        val scheduled = tasks.sumOf { t ->
            if (t.repeat == Repeat.NONE) {
                val s = maxOf(t.startDate, from)
                val e = minOf(t.endDate, today)
                if (e.isBefore(s)) 0L else ChronoUnit.DAYS.between(s, e) + 1
            } else {
                generateSequence(maxOf(t.startDate, from)) { it.plusDays(1) }
                    .takeWhile { !it.isAfter(today) }
                    .count { t.occursOn(it) }.toLong()
            }
        }.toInt() + gTasks.size

        val created = tasks.count {
            val d = Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate()
            !d.isBefore(from) && !d.isAfter(today)
        }

        val perDayCounts = (doneStates.map { it.date } + gDone.map { it.due }).groupingBy { it }.eachCount()
        val chartFrom = if (ChronoUnit.DAYS.between(from, today) > 29) today.minusDays(29) else from
        val perDay = generateSequence(chartFrom) { it.plusDays(1) }
            .takeWhile { !it.isAfter(today) }
            .map { it to (perDayCounts[it] ?: 0) }
            .toList()

        val byType = (doneStates.map { it.type } + gDone.map { TaskType.GOOGLE_TASK }).groupingBy { it }.eachCount()
            .toList().sortedByDescending { it.second }

        // Streaks: consecutive days with at least one completion.
        val doneDays = (db.states().doneDates() + gDone.map { it.due }).toSortedSet()
        var current = 0
        var cursor = if (today in doneDays) today else today.minusDays(1)
        while (cursor in doneDays) { current++; cursor = cursor.minusDays(1) }
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in doneDays) {
            run = if (prev != null && d == prev.plusDays(1)) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }

        val excluded = settings.current().excludedCalendars
        val birthdays = (
            calendar.events(today, today.plusDays(30), excluded)
                .filter { it.isBirthday }
                .map { it.startDate to it.title } +
                tasks.filter { it.type == TaskType.BIRTHDAY }
                    .mapNotNull { t ->
                        Recurrence.nextOccurrence(t.startDate, t.endDate, t.repeat, t.repeatUntil, today)
                            ?.takeIf { !it.isAfter(today.plusDays(30)) }
                            ?.let { it to t.title }
                    }
            ).distinct().sortedBy { it.first }.take(10)

        return Stats(
            from = from,
            to = today,
            completed = doneStates.size + gDone.size,
            created = created,
            skipped = states.count { it.status == ItemStatus.SKIPPED },
            postponed = states.count { it.status == ItemStatus.POSTPONED },
            scheduledTasks = scheduled,
            completedTasks = completedTasks,
            eventsChecked = doneStates.count { it.itemKey.startsWith("e:") },
            currentStreak = current,
            bestStreak = best,
            perDay = perDay,
            byType = byType,
            upcomingBirthdays = birthdays,
        )
    }
}
