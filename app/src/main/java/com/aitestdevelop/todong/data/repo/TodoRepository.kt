package com.aitestdevelop.todong.data.repo

import com.aitestdevelop.todong.data.calendar.CalEvent
import com.aitestdevelop.todong.data.calendar.CalendarSource
import com.aitestdevelop.todong.data.local.AppDatabase
import com.aitestdevelop.todong.data.local.GoogleTaskEntity
import com.aitestdevelop.todong.domain.Vibe
import com.aitestdevelop.todong.domain.SortMode
import com.aitestdevelop.todong.data.local.ItemStateEntity
import com.aitestdevelop.todong.data.local.TaskEntity
import com.aitestdevelop.todong.data.prefs.SettingsRepository
import com.aitestdevelop.todong.domain.AgendaItem
import com.aitestdevelop.todong.domain.ItemRef
import com.aitestdevelop.todong.domain.ItemStatus
import com.aitestdevelop.todong.domain.Keys
import com.aitestdevelop.todong.domain.Repeat
import com.aitestdevelop.todong.domain.TaskDraft
import com.aitestdevelop.todong.domain.TaskType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

class TodoRepository(
    private val db: AppDatabase,
    private val calendar: CalendarSource,
    private val settings: SettingsRepository,
    private val onDataChanged: () -> Unit,
) {
    private val tasks = db.tasks()
    private val states = db.states()
    private val gtasks = db.googleTasks()
    private val order = db.order()

    // ---------- Reading ----------

    @OptIn(ExperimentalCoroutinesApi::class)
    fun agenda(date: LocalDate): Flow<List<AgendaItem>> {
        val events: Flow<List<CalEvent>> = combine(
            calendar.changes(),
            settings.settings.map { it.excludedCalendars }.distinctUntilChanged(),
        ) { _, excluded -> excluded }
            .flatMapLatest { excluded ->
                kotlinx.coroutines.flow.flow { emit(calendar.events(date, date, excluded)) }
            }
        val prefs = settings.settings.map { it.showSkipped to it.sortMode }.distinctUntilChanged()
        val raw = combine(
            tasks.observeActive(),
            states.observeFor(date),
            events,
            gtasks.observeOn(date),
            prefs,
        ) { t, s, e, g, p -> buildAgenda(date, t, s, e, p.first, g) to p.second }
        return combine(raw, order.observeFor(date)) { built, o ->
            sortItems(built.first, built.second, o.associate { it.uid to it.position })
        }
    }

    suspend fun agendaOnce(date: LocalDate): List<AgendaItem> {
        val st = settings.current()
        val items = buildAgenda(
            date,
            tasks.active(),
            states.statesFor(date),
            calendar.events(date, date, st.excludedCalendars),
            st.showSkipped,
            gtasks.on(date),
        )
        return sortItems(items, st.sortMode, order.forDate(date).associate { it.uid to it.position })
    }

    suspend fun setSortMode(mode: SortMode) {
        settings.setSortMode(mode)
        onDataChanged()
    }

    /** Saves a drag-and-drop order for [date] and switches to [SortMode.CUSTOM]. */
    suspend fun saveOrder(date: LocalDate, uids: List<String>) {
        order.replace(date, uids)
        if (settings.current().sortMode != SortMode.CUSTOM) settings.setSortMode(SortMode.CUSTOM)
        onDataChanged()
    }

    suspend fun task(id: String): TaskEntity? = tasks.byId(id)

    // ---------- Writing ----------

    suspend fun save(draft: TaskDraft) {
        val now = System.currentTimeMillis()
        val existing = draft.id?.let { tasks.byId(it) }
        val start = minOf(draft.startDate, draft.endDate)
        val end = maxOf(draft.startDate, draft.endDate)
        tasks.upsert(
            TaskEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                title = draft.title.trim(),
                notes = draft.notes.trim().ifBlank { null },
                type = draft.type,
                startDate = start,
                endDate = end,
                time = draft.time,
                link = normalizeLink(draft.link),
                notify = draft.notify,
                notifyTime = if (draft.notify) draft.notifyTime ?: draft.time ?: java.time.LocalTime.of(9, 0) else null,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                customVibe = if (draft.type == TaskType.OTHER) draft.customVibe.trim().ifBlank { null } else null,
                repeat = draft.repeat,
                repeatUntil = if (draft.repeat == Repeat.NONE) null else draft.repeatUntil?.takeIf { !it.isBefore(start) },
            ),
        )
        onDataChanged()
    }

    suspend fun delete(taskId: String) {
        val t = tasks.byId(taskId) ?: return
        tasks.upsert(t.copy(deleted = true, updatedAt = System.currentTimeMillis(), dirty = true))
        onDataChanged()
    }

    /** Check / uncheck. */
    suspend fun toggle(ref: ItemRef) {
        val cur = states.get(ref.key, ref.stateDate)
        val gId = Keys.googleTaskIdOf(ref.key)
        // Repeating Google occurrences can't be completed through Google's APIs, so their
        // done-state lives in item_states like a calendar event (falls through below).
        if (gId != null && !ref.postponedCopy && !Keys.isGoogleRecurring(gId)) {
            // Google is the source of truth: flip it locally and push in the background.
            val g = gtasks.byId(gId) ?: return
            gtasks.upsert(
                g.copy(
                    completed = !g.completed,
                    completedAt = if (g.completed) null else System.currentTimeMillis(),
                    dirty = true,
                ),
            )
            onDataChanged()
            return
        }
        if (ref.postponedCopy && cur != null) {
            write(cur.copy(postponedDone = !cur.postponedDone))
            if (gId != null && !Keys.isGoogleRecurring(gId)) gtasks.byId(gId)?.let { g ->
                gtasks.upsert(g.copy(completed = !cur.postponedDone, dirty = true))
            }
        } else {
            val done = cur?.status == ItemStatus.DONE
            write(base(ref, cur).copy(status = if (done) ItemStatus.PENDING else ItemStatus.DONE, postponedTo = null))
        }
    }

    /** Skip (or un-skip) for that day. */
    suspend fun skip(ref: ItemRef) {
        val cur = states.get(ref.key, ref.stateDate)
        val skipped = cur?.status == ItemStatus.SKIPPED
        write(
            base(ref, cur).copy(
                status = if (skipped) ItemStatus.PENDING else ItemStatus.SKIPPED,
                postponedTo = null,
                postponedDone = false,
            ),
        )
    }

    /** Move the item from its day to [to] (default: the next day after where it currently shows). */
    suspend fun postpone(ref: ItemRef, to: LocalDate) {
        val cur = states.get(ref.key, ref.stateDate)
        write(base(ref, cur).copy(status = ItemStatus.POSTPONED, postponedTo = to, postponedDone = false))
    }

    /** Back to plain "pending" on its original day (used for undo). */
    suspend fun reset(ref: ItemRef) {
        val cur = states.get(ref.key, ref.stateDate)
        write(base(ref, cur).copy(status = ItemStatus.PENDING, postponedTo = null, postponedDone = false))
    }

    private fun base(ref: ItemRef, cur: ItemStateEntity?) = cur ?: ItemStateEntity(
        itemKey = ref.key,
        date = ref.stateDate,
        status = ItemStatus.PENDING,
        postponedTo = null,
        postponedDone = false,
        title = ref.title,
        type = ref.type,
        updatedAt = 0,
    )

    private suspend fun write(s: ItemStateEntity) {
        states.upsert(s.copy(updatedAt = System.currentTimeMillis(), dirty = true))
        onDataChanged()
    }

    companion object {
        fun normalizeLink(raw: String?): String? {
            val l = raw?.trim().orEmpty()
            if (l.isBlank()) return null
            return if (l.startsWith("http://") || l.startsWith("https://")) l else "https://$l"
        }

        /** Orders a day's items. Unplaced items in CUSTOM mode go after placed ones, smart-sorted. */
        fun sortItems(items: List<AgendaItem>, mode: SortMode, positions: Map<String, Int>): List<AgendaItem> {
            val smart = compareBy<AgendaItem>(
                { it.done || it.skipped },
                { it.type != TaskType.BIRTHDAY },
                { it.time != null },
                { it.time },
                { it.title.lowercase() },
            )
            val cmp: Comparator<AgendaItem> = when (mode) {
                SortMode.SMART -> smart
                SortMode.TIME -> compareBy<AgendaItem>({ it.time == null }, { it.time }).then(smart)
                SortMode.ADDED -> compareBy<AgendaItem>({ it.createdAt == null }, { -(it.createdAt ?: 0L) }).then(smart)
                SortMode.TYPE -> compareBy<AgendaItem>({ it.type.ordinal }, { it.emoji }).then(smart)
                SortMode.ALPHA -> compareBy<AgendaItem> { it.title.lowercase() }
                SortMode.CUSTOM -> compareBy<AgendaItem>({ positions[it.uid] ?: Int.MAX_VALUE }).then(smart)
            }
            return items.sortedWith(cmp)
        }

        fun buildAgenda(
            date: LocalDate,
            tasks: List<TaskEntity>,
            states: List<ItemStateEntity>,
            events: List<CalEvent>,
            showSkipped: Boolean,
            googleTasks: List<GoogleTaskEntity> = emptyList(),
        ): List<AgendaItem> {
            val own = states.filter { it.date == date }.associateBy { it.itemKey }
            val taskById = tasks.associateBy { it.id }
            val out = mutableListOf<AgendaItem>()

            fun addWithState(item: AgendaItem) {
                val s = own[item.key]
                when (s?.status) {
                    ItemStatus.POSTPONED -> Unit
                    ItemStatus.SKIPPED -> if (showSkipped) out += item.copy(skipped = true)
                    ItemStatus.DONE -> out += item.copy(done = true)
                    else -> out += item
                }
            }

            tasks.forEach { t ->
                val occ = t.occurrenceStart(date) ?: return@forEach
                addWithState(taskItem(t, date, date, null, false, occ))
            }
            events.filter { it.occursOn(date) }.forEach { e -> addWithState(eventItem(e, date)) }
            googleTasks.filter { it.due == date }.forEach { g -> addWithState(googleItem(g)) }

            states.filter { it.status == ItemStatus.POSTPONED && it.postponedTo == date && it.date != date }
                .forEach { s ->
                    val taskId = Keys.taskIdOf(s.itemKey)
                    if (taskId != null) {
                        val t = taskById[taskId] ?: return@forEach
                        out += taskItem(t, s.date, date, s.date, s.postponedDone)
                    } else {
                        out += AgendaItem(
                            key = s.itemKey, stateDate = s.date, title = s.title, type = s.type,
                            emoji = s.type.emoji, isEvent = true, allDay = true, time = null,
                            subtitle = "moved from ${s.date.dayOfMonth} ${s.date.month.name.take(3).lowercase()}",
                            link = null, done = s.postponedDone, skipped = false,
                            postponedFrom = s.date, color = null, taskId = null, notifyTime = null,
                        )
                    }
                }

            return sortItems(out, SortMode.SMART, emptyMap())
        }

        private fun taskItem(
            t: TaskEntity, stateDate: LocalDate, showDate: LocalDate,
            postponedFrom: LocalDate?, done: Boolean,
            occurrenceStart: LocalDate = t.startDate,
        ): AgendaItem {
            val total = ChronoUnit.DAYS.between(t.startDate, t.endDate) + 1
            val vibe = if (t.type == TaskType.OTHER) Vibe.parse(t.customVibe) else null
            val subtitle = buildList {
                vibe?.label?.takeIf { it.isNotBlank() }?.let { add(it) }
                if (postponedFrom != null) add("moved from ${postponedFrom.dayOfMonth} ${postponedFrom.month.name.take(3).lowercase()}")
                else if (total > 1) add("day ${ChronoUnit.DAYS.between(occurrenceStart, showDate) + 1}/$total")
                if (t.repeat != Repeat.NONE) add(t.repeat.tag)
                t.notes?.let { add(it) }
            }.joinToString(" · ").ifBlank { null }
            return AgendaItem(
                key = Keys.task(t.id), stateDate = stateDate, title = t.title, type = t.type,
                emoji = vibe?.emoji ?: t.type.emoji, isEvent = false, allDay = t.time == null, time = t.time, subtitle = subtitle,
                link = t.link, done = done, skipped = false, postponedFrom = postponedFrom,
                color = null, taskId = t.id, notifyTime = if (t.notify) t.notifyTime else null,
                createdAt = t.createdAt,
            )
        }

        private fun eventItem(e: CalEvent, date: LocalDate) = AgendaItem(
            key = Keys.event(e.stableId), stateDate = date, title = e.title,
            type = if (e.isBirthday) TaskType.BIRTHDAY else TaskType.EVENT,
            emoji = if (e.isBirthday) TaskType.BIRTHDAY.emoji else TaskType.EVENT.emoji,
            isEvent = true, allDay = e.allDay, time = e.startTime,
            subtitle = e.calendarName.ifBlank { null }, link = null, done = false, skipped = false,
            postponedFrom = null, color = e.color, taskId = null, notifyTime = null,
        )

        private val urlRegex = Regex("""https?://\S+""")

        private val bdayRegex = Regex("""\b(bday|b'day|birthday|bdau)\b""", RegexOption.IGNORE_CASE)

        private fun googleItem(g: GoogleTaskEntity) = AgendaItem(
            key = Keys.googleTask(g.id), stateDate = g.due, title = g.title.trim(),
            type = TaskType.GOOGLE_TASK,
            emoji = if (bdayRegex.containsMatchIn(g.title)) TaskType.BIRTHDAY.emoji else TaskType.GOOGLE_TASK.emoji,
            isEvent = true, allDay = true, time = null,
            subtitle = listOfNotNull(
                "Google Tasks · ${g.listTitle}",
                if (Keys.isGoogleRecurring(g.id)) "🔁 repeats" else null,
                g.notes?.lineSequence()?.firstOrNull(),
            ).joinToString(" · "),
            link = g.notes?.let { urlRegex.find(it)?.value },
            done = g.completed, skipped = false, postponedFrom = null,
            color = null, taskId = null, notifyTime = null,
        )
    }
}
