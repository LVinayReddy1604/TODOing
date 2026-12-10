package com.aitestdevelop.todong.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aitestdevelop.todong.domain.ItemStatus
import com.aitestdevelop.todong.domain.Recurrence
import com.aitestdevelop.todong.domain.Repeat
import com.aitestdevelop.todong.domain.TaskType
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String?,
    val type: TaskType,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val time: LocalTime?,
    val link: String?,
    val notify: Boolean,
    val notifyTime: LocalTime?,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
    /** Free-text vibe for OTHER tasks, e.g. "🎸 band practice". */
    @ColumnInfo(defaultValue = "NULL") val customVibe: String? = null,
    /** Repeat rule; each occurrence keeps its own done/skip/postpone state per day. */
    @ColumnInfo(defaultValue = "'NONE'") val repeat: Repeat = Repeat.NONE,
    /** Last day an occurrence may start (inclusive); null = forever. */
    @ColumnInfo(defaultValue = "NULL") val repeatUntil: LocalDate? = null,
) {
    fun occursOn(date: LocalDate) = Recurrence.occursOn(startDate, endDate, repeat, repeatUntil, date)
    fun occurrenceStart(date: LocalDate) = Recurrence.occurrenceStart(startDate, endDate, repeat, repeatUntil, date)
}

/**
 * Per-day state of a task or calendar event. Absence of a row means "pending".
 * [title] and [type] are snapshots so postponed calendar events and stats work without lookups.
 */
@Entity(tableName = "item_states", primaryKeys = ["itemKey", "date"])
data class ItemStateEntity(
    val itemKey: String,
    val date: LocalDate,
    val status: ItemStatus,
    val postponedTo: LocalDate?,
    val postponedDone: Boolean,
    val title: String,
    val type: TaskType,
    val updatedAt: Long,
    val dirty: Boolean = true,
)

/** Custom (drag-and-drop) position of an agenda row on a given day. [uid] = AgendaItem.uid. */
@Entity(tableName = "item_order", primaryKeys = ["date", "uid"])
data class ItemOrderEntity(
    val date: LocalDate,
    val uid: String,
    val position: Int,
)

/**
 * Local cache of Google Tasks (the checklist items you add in Google Calendar).
 * Google is the source of truth for [completed]; [dirty] marks a local check/uncheck
 * that still has to be pushed back.
 */
@Entity(tableName = "google_tasks", indices = [Index("due")])
data class GoogleTaskEntity(
    @PrimaryKey val id: String,
    val listId: String,
    val listTitle: String,
    val title: String,
    val notes: String?,
    val due: LocalDate,
    val completed: Boolean,
    val completedAt: Long?,
    val webLink: String?,
    val syncGen: Long,
    val dirty: Boolean = false,
)
