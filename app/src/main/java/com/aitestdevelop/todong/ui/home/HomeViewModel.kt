package com.aitestdevelop.todong.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aitestdevelop.todong.AppContainer
import com.aitestdevelop.todong.data.prefs.DailyContent
import com.aitestdevelop.todong.data.prefs.Settings
import com.aitestdevelop.todong.domain.AgendaItem
import com.aitestdevelop.todong.domain.SortMode
import com.aitestdevelop.todong.domain.TaskDraft
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class HomeViewModel(private val c: AppContainer) : ViewModel() {

    private val _date = MutableStateFlow(LocalDate.now())
    val date: StateFlow<LocalDate> = _date.asStateFlow()

    /** Bumped to force a re-query (e.g. after calendar permission is granted). */
    private val tick = MutableStateFlow(0)

    private val _calendarGranted = MutableStateFlow(c.calendar.hasPermission())
    val calendarGranted: StateFlow<Boolean> = _calendarGranted.asStateFlow()

    /** Set when the app is opened from the widget's ＋ button. */
    private val _addRequest = MutableStateFlow(false)
    val addRequest: StateFlow<Boolean> = _addRequest.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val items: StateFlow<List<AgendaItem>?> = combine(_date, tick) { d, _ -> d }
        .flatMapLatest { c.repo.agenda(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val joke: StateFlow<DailyContent?> = c.settings.dailyContent
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<Settings> = c.settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings(onboarded = true))

    init {
        viewModelScope.launch { runCatching { c.jokes.refresh() } }
        viewModelScope.launch {
            if (c.settings.current().googleTasksConnected) {
                com.aitestdevelop.todong.data.google.GoogleTasksWorker.enqueue(c.appContext)
            }
        }
    }

    fun setDate(d: LocalDate) { _date.value = d }
    fun shift(days: Long) { _date.value = _date.value.plusDays(days) }
    fun requestAdd() { _addRequest.value = true }
    fun consumeAdd() { _addRequest.value = false }

    fun toggle(item: AgendaItem) = viewModelScope.launch { c.repo.toggle(item.ref) }
    fun skip(item: AgendaItem) = viewModelScope.launch { c.repo.skip(item.ref) }
    fun postpone(item: AgendaItem, to: LocalDate) = viewModelScope.launch { c.repo.postpone(item.ref, to) }
    fun undoPostpone(item: AgendaItem) = viewModelScope.launch { c.repo.reset(item.ref) }
    fun delete(taskId: String) = viewModelScope.launch { c.repo.delete(taskId) }
    fun save(draft: TaskDraft) = viewModelScope.launch { c.repo.save(draft) }
    fun setSortMode(m: SortMode) = viewModelScope.launch { c.repo.setSortMode(m) }
    fun saveOrder(uids: List<String>) = viewModelScope.launch { c.repo.saveOrder(_date.value, uids) }
    fun dismissTasksPrompt() = viewModelScope.launch { c.settings.dismissGoogleTasksPrompt() }
    fun refreshJoke() = viewModelScope.launch { runCatching { c.jokes.refresh(force = true) } }

    suspend fun draftFor(taskId: String): TaskDraft? = c.repo.task(taskId)?.let {
        TaskDraft(
            id = it.id, title = it.title, notes = it.notes.orEmpty(), type = it.type,
            startDate = it.startDate, endDate = it.endDate, time = it.time,
            link = it.link.orEmpty(), notify = it.notify, notifyTime = it.notifyTime,
            customVibe = it.customVibe.orEmpty(),
            repeat = it.repeat, repeatUntil = it.repeatUntil,
        )
    }

    fun onCalendarPermission(granted: Boolean) {
        _calendarGranted.value = granted
        tick.value++
        c.refreshSurfaces()
    }
}
