package com.aitestdevelop.todong.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.aitestdevelop.todong.MainActivity
import com.aitestdevelop.todong.R
import com.aitestdevelop.todong.appContainer
import com.aitestdevelop.todong.data.repo.TodoRepository
import com.aitestdevelop.todong.domain.ItemRef
import com.aitestdevelop.todong.domain.TaskType
import com.aitestdevelop.todong.widget.WidgetScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private const val CHANNEL_REMINDERS = "reminders"
private const val EXTRA_KEY = "key"
private const val EXTRA_STATE_DATE = "stateDate"
private const val EXTRA_COPY = "copy"
private const val EXTRA_TITLE = "title"
private const val EXTRA_TYPE = "type"
private const val EXTRA_LINK = "link"
private const val EXTRA_SHOW_DATE = "showDate"
private const val EXTRA_EMOJI = "emoji"
const val EXTRA_OPEN_DATE = "open_date"
const val EXTRA_OPEN_ADD = "open_add"

fun Intent.putRef(ref: ItemRef): Intent = apply {
    putExtra(EXTRA_KEY, ref.key)
    putExtra(EXTRA_STATE_DATE, ref.stateDate.toEpochDay())
    putExtra(EXTRA_COPY, ref.postponedCopy)
    putExtra(EXTRA_TITLE, ref.title)
    putExtra(EXTRA_TYPE, ref.type.name)
}

fun Intent.getRef(): ItemRef? {
    val key = getStringExtra(EXTRA_KEY) ?: return null
    return ItemRef(
        key = key,
        stateDate = LocalDate.ofEpochDay(getLongExtra(EXTRA_STATE_DATE, LocalDate.now().toEpochDay())),
        postponedCopy = getBooleanExtra(EXTRA_COPY, false),
        title = getStringExtra(EXTRA_TITLE) ?: "",
        type = TaskType.fromName(getStringExtra(EXTRA_TYPE)),
    )
}

/** Schedules "notify me" alarms for the next 7 days. */
class ReminderScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    fun canScheduleExact(): Boolean = alarms.canScheduleExactAlarms()

    suspend fun rescheduleAll(repo: TodoRepository) {
        // Cancel what we scheduled previously.
        prefs.getStringSet("codes", emptySet())!!.forEach { code ->
            alarms.cancel(pending(code.toInt(), Intent(context, ReminderReceiver::class.java)))
        }
        val codes = mutableSetOf<String>()
        val now = LocalDateTime.now()
        val zone = ZoneId.systemDefault()
        for (offset in 0L..6L) {
            val day = LocalDate.now().plusDays(offset)
            repo.agendaOnce(day)
                .filter { !it.isEvent && it.notifyTime != null && !it.done && !it.skipped }
                .forEach { item ->
                    val at = day.atTime(item.notifyTime!!)
                    if (!at.isAfter(now)) return@forEach
                    val code = (item.key + day).hashCode()
                    val intent = Intent(context, ReminderReceiver::class.java)
                        .putRef(item.ref)
                        .putExtra(EXTRA_LINK, item.link)
                        .putExtra(EXTRA_EMOJI, item.emoji)
                        .putExtra(EXTRA_SHOW_DATE, day.toEpochDay())
                    val pi = pending(code, intent)
                    val trigger = at.atZone(zone).toInstant().toEpochMilli()
                    if (canScheduleExact()) {
                        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                    } else {
                        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                    }
                    codes += code.toString()
                }
        }
        prefs.edit { putStringSet("codes", codes) }
    }

    private fun pending(code: Int, intent: Intent) = PendingIntent.getBroadcast(
        context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_REMINDERS, "Task reminders", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "\"Notify me\" reminders for your tasks" },
            )
        }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

private fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val result = goAsync()
    receiverScope.launch {
        try { block() } finally { result.finish() }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ref = intent.getRef() ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val showDate = intent.getLongExtra(EXTRA_SHOW_DATE, LocalDate.now().toEpochDay())
        val link = intent.getStringExtra(EXTRA_LINK)
        val id = (ref.key + showDate).hashCode()

        fun action(action: String, req: Int) = PendingIntent.getBroadcast(
            context, id * 10 + req,
            Intent(context, NotificationActionReceiver::class.java).setAction(action).putRef(ref)
                .putExtra("notif_id", id).putExtra(EXTRA_SHOW_DATE, showDate),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_OPEN_DATE, showDate),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_todo)
            .setContentTitle("${intent.getStringExtra(EXTRA_EMOJI) ?: ref.type.emoji} ${ref.title}")
            .setContentText(listOf("you got this 💪", "don't ghost this one 👻", "slay it today ✨").random())
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, "✅ Done", action(NotificationActionReceiver.ACTION_DONE, 1))
            .addAction(0, "⏩ Tomorrow", action(NotificationActionReceiver.ACTION_TOMORROW, 2))
        if (link != null) {
            builder.addAction(
                0, "🔗 Open link",
                PendingIntent.getActivity(
                    context, id * 10 + 3,
                    Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ref = intent.getRef() ?: return
        val showDate = LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_SHOW_DATE, LocalDate.now().toEpochDay()))
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra("notif_id", 0))
        val repo = context.appContainer.repo
        async {
            when (intent.action) {
                ACTION_DONE -> repo.toggle(ref)
                ACTION_TOMORROW -> repo.postpone(ref, showDate.plusDays(1))
            }
        }
    }

    companion object {
        const val ACTION_DONE = "com.aitestdevelop.todong.DONE"
        const val ACTION_TOMORROW = "com.aitestdevelop.todong.TOMORROW"
    }
}

/** Re-arms reminders and the midnight widget refresh after reboot / time changes. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetScheduler.scheduleMidnight(context)
        context.appContainer.refreshSurfaces()
    }
}
