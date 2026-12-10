package com.aitestdevelop.todong.domain

import java.time.LocalDate
import java.time.LocalTime

/** Task categories, each with an emoji used in the app and in the widget. */
enum class TaskType(val emoji: String, val label: String) {
    MEET_FRIEND("🤝", "Meet friend"),
    VISIT_RELATIVE("🏠", "Visit fam"),
    PICKUP("🚗", "Pickup"),
    PLAN_TRIP("🗺️", "Plan trip"),
    TRIP("✈️", "Trip"),
    BIRTHDAY("🎂", "Birthday"),
    LEARNING("📚", "Learning"),
    ERRAND("🛒", "Errand"),
    HEALTH("💪", "Health"),
    WORK("💼", "Work"),
    EVENT("📅", "Event"),
    GOOGLE_TASK("☑️", "Google Task"),
    OTHER("✨", "Other");

    companion object {
        /** Types a user can pick when creating a task (EVENT / GOOGLE_TASK are reserved for imports). */
        val userSelectable = entries.filter { it != EVENT && it != GOOGLE_TASK }

        fun fromName(name: String?): TaskType = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

enum class ItemStatus { PENDING, DONE, SKIPPED, POSTPONED }

/** How a day's list is ordered (app and widget). */
enum class SortMode(val label: String, val emoji: String) {
    SMART("Smart", "✨"),
    TIME("By time", "⏰"),
    ADDED("Recently added", "🆕"),
    TYPE("By vibe", "🎭"),
    ALPHA("A → Z", "🔤"),
    CUSTOM("My order", "✋");

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: SMART
    }
}

/**
 * A single row in a day's agenda: either a TODOing task or a Google Calendar event.
 *
 * State (done / skipped / postponed) is always stored against [key] + [stateDate].
 * For an item that was postponed to this day, [stateDate] is the original day and
 * [postponedFrom] is non-null.
 */
data class AgendaItem(
    val key: String,
    val stateDate: LocalDate,
    val title: String,
    val type: TaskType,
    /** Emoji shown for the row (custom vibe emoji for "Other" tasks, else the type's emoji). */
    val emoji: String,
    val isEvent: Boolean,
    val allDay: Boolean,
    val time: LocalTime?,
    val subtitle: String?,
    val link: String?,
    val done: Boolean,
    val skipped: Boolean,
    val postponedFrom: LocalDate?,
    val color: Int?,
    val taskId: String?,
    val notifyTime: LocalTime?,
    /** When the task was created (null for calendar/Google items). */
    val createdAt: Long? = null,
) {
    val ref: ItemRef get() = ItemRef(key, stateDate, postponedFrom != null, title, type)

    /** Unique within a day (a postponed copy can share [key] with that day's own occurrence). */
    val uid: String get() = "$key@$stateDate"
}

/** Minimal identity of an agenda item, enough to change its state (used by widget & notifications). */
data class ItemRef(
    val key: String,
    val stateDate: LocalDate,
    val postponedCopy: Boolean,
    val title: String,
    val type: TaskType,
)

/** Form state for creating / editing a task. */
data class TaskDraft(
    val id: String? = null,
    val title: String = "",
    val notes: String = "",
    val type: TaskType = TaskType.OTHER,
    val startDate: LocalDate = LocalDate.now(),
    val endDate: LocalDate = LocalDate.now(),
    val time: LocalTime? = null,
    val link: String = "",
    val notify: Boolean = false,
    val notifyTime: LocalTime? = null,
    /** Free text for the "Other" vibe, e.g. "🎸 band practice" or just "gym". */
    val customVibe: String = "",
    val repeat: Repeat = Repeat.NONE,
    /** Last day the series may start an occurrence (null = forever). */
    val repeatUntil: LocalDate? = null,
) {
    val isMultiDay get() = endDate.isAfter(startDate)
}

object Keys {
    fun task(id: String) = "t:$id"
    fun event(stableId: String) = "e:$stableId"
    fun googleTask(id: String) = "g:$id"
    fun googleTaskIdOf(key: String): String? = if (key.startsWith("g:")) key.removePrefix("g:") else null

    /** Occurrence of a repeating Google task ("mcp:<taskId>:<date>"); its done-state is kept locally. */
    fun isGoogleRecurring(googleTaskId: String) = googleTaskId.startsWith("mcp:")
    fun taskIdOf(key: String): String? = if (key.startsWith("t:")) key.removePrefix("t:") else null
}
