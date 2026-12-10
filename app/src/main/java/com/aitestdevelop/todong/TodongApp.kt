package com.aitestdevelop.todong

import android.app.Application
import android.content.Context
import com.aitestdevelop.todong.auth.AuthManager
import com.aitestdevelop.todong.data.calendar.CalendarSource
import com.aitestdevelop.todong.data.google.GoogleTasksClient
import com.aitestdevelop.todong.data.google.GoogleTasksWorker
import com.aitestdevelop.todong.data.local.AppDatabase
import com.aitestdevelop.todong.data.prefs.SettingsRepository
import com.aitestdevelop.todong.data.remote.FunRepository
import com.aitestdevelop.todong.data.repo.StatsRepository
import com.aitestdevelop.todong.data.repo.TodoRepository
import com.aitestdevelop.todong.notify.ReminderScheduler
import com.aitestdevelop.todong.sync.MaintenanceWorker
import com.aitestdevelop.todong.sync.SyncWorker
import com.aitestdevelop.todong.widget.TodayWidget
import com.aitestdevelop.todong.widget.WidgetScheduler
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TodongApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderScheduler.createChannels(this)
        MaintenanceWorker.schedule(this)
        SyncWorker.schedulePeriodic(this)
        WidgetScheduler.scheduleMidnight(this)
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as TodongApp).container

/** Manual dependency container. */
class AppContainer(private val context: Context) {
    val appContext: Context get() = context
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val db: AppDatabase = AppDatabase.build(context)
    val settings = SettingsRepository(context)
    val calendar = CalendarSource(context)
    val auth = AuthManager(context)
    val jokes = FunRepository(settings)
    val reminders = ReminderScheduler(context)
    val googleTasks = GoogleTasksClient(context, db, settings)

    val repo: TodoRepository = TodoRepository(db, calendar, settings) { onDataChanged() }
    val stats = StatsRepository(db, calendar, settings)

    private var pending: Job? = null

    private fun onDataChanged() {
        refreshSurfaces()
        appScope.launch {
            if (db.googleTasks().dirty().isNotEmpty()) GoogleTasksWorker.enqueue(context, delaySeconds = 2)
        }
        if (auth.currentAccount != null) SyncWorker.enqueue(context)
    }

    /** Re-render widgets and reschedule reminders (debounced). */
    fun refreshSurfaces() {
        pending?.cancel()
        pending = appScope.launch {
            delay(150)
            runCatching { TodayWidget().updateAll(context) }
            runCatching { reminders.rescheduleAll(repo) }
        }
    }
}
