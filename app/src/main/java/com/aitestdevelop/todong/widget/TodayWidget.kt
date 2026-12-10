package com.aitestdevelop.todong.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.CheckboxDefaults
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.aitestdevelop.todong.MainActivity
import com.aitestdevelop.todong.R
import com.aitestdevelop.todong.appContainer
import com.aitestdevelop.todong.data.prefs.DailyContent
import com.aitestdevelop.todong.domain.AgendaItem
import com.aitestdevelop.todong.domain.ItemRef
import com.aitestdevelop.todong.domain.TaskType
import com.aitestdevelop.todong.notify.EXTRA_OPEN_ADD
import com.aitestdevelop.todong.notify.EXTRA_OPEN_DATE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// ---------- Palette ----------
private val White = ColorProvider(Color.White)
private val Dim = ColorProvider(Color(0xB3FFFFFF))
private val Faint = ColorProvider(Color(0x66FFFFFF))
private val Lime = ColorProvider(Color(0xFFC6FF3D))
private val Pink = ColorProvider(Color(0xFFFF4FD8))
private val RowBg = Color(0x1FFFFFFF)

// ---------- Per-widget selected date ----------
object WidgetDate {
    val KEY_DATE = longPreferencesKey("date")
    val KEY_SET_ON = longPreferencesKey("set_on")

    /** The widget returns to "today" automatically when the day rolls over. */
    fun resolve(p: Preferences): LocalDate {
        val today = LocalDate.now()
        return if (p[KEY_SET_ON] == today.toEpochDay()) p[KEY_DATE]?.let(LocalDate::ofEpochDay) ?: today else today
    }

    suspend fun set(context: Context, glanceId: GlanceId, date: LocalDate) {
        updateAppWidgetState(context, glanceId) {
            it[KEY_DATE] = date.toEpochDay()
            it[KEY_SET_ON] = LocalDate.now().toEpochDay()
        }
        TodayWidget().update(context, glanceId)
    }
}

class TodayWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, TALL))
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = context.appContainer
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val initialDate = WidgetDate.resolve(getAppWidgetState(context, PreferencesGlanceStateDefinition, id))
        val initialItems = runCatching { c.repo.agendaOnce(initialDate) }.getOrDefault(emptyList())
        val initialJoke = c.settings.dailyContent.first()

        provideContent {
            val date = WidgetDate.resolve(currentState<Preferences>())
            val items by remember(date) { c.repo.agenda(date) }
                .collectAsState(initial = if (date == initialDate) initialItems else null)
            val joke by c.settings.dailyContent.collectAsState(initialJoke)
            WidgetBody(context, appWidgetId, date, items, joke)
        }
    }

    companion object {
        val SMALL = DpSize(180.dp, 110.dp)
        val MEDIUM = DpSize(250.dp, 220.dp)
        val TALL = DpSize(250.dp, 380.dp)
    }
}

@Composable
private fun WidgetBody(
    context: Context,
    appWidgetId: Int,
    date: LocalDate,
    items: List<AgendaItem>?,
    joke: DailyContent?,
) {
    val size = LocalSize.current
    val compact = size.width < 230.dp || size.height < 200.dp
    val showJoke = size.height >= 330.dp

    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(ImageProvider(R.drawable.widget_bg))
            .cornerRadius(28.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Header(context, appWidgetId, date, compact)
        Spacer(GlanceModifier.height(6.dp))

        if (items == null) {
            Text("loading the vibes…", style = TextStyle(color = Dim, fontSize = 13.sp))
        } else {
            val countable = items.filter { !it.skipped }
            val done = countable.count { it.done }
            if (countable.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                    Text(
                        "$done/${countable.size} done",
                        style = TextStyle(color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    LinearProgressIndicator(
                        progress = done.toFloat() / countable.size,
                        modifier = GlanceModifier.defaultWeight().height(6.dp),
                        color = Pink,
                        backgroundColor = Faint,
                    )
                }
                Spacer(GlanceModifier.height(6.dp))
            }
            if (items.isEmpty()) {
                Box(
                    modifier = GlanceModifier.defaultWeight().fillMaxWidth()
                        .clickable(actionStartActivity(quickAddIntent(context, date))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "nothing planned. touch grass 🌱\ntap to add something",
                        style = TextStyle(color = Dim, fontSize = 13.sp),
                    )
                }
            } else {
                LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
                    items(items, itemId = { (it.key + it.stateDate).hashCode().toLong() }) { item ->
                        Column(GlanceModifier.fillMaxWidth().padding(bottom = 5.dp)) {
                            ItemRow(context, item, date, compact)
                        }
                    }
                }
            }
        }

        if (showJoke && joke != null) {
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = "😂 " + joke.jokeSetup + (joke.jokePunchline?.let { " — $it" } ?: ""),
                maxLines = 2,
                style = TextStyle(color = Dim, fontSize = 11.sp),
                modifier = GlanceModifier.fillMaxWidth()
                    .clickable(actionStartActivity(openAppIntent(context, date))),
            )
        }
    }
}

@Composable
private fun Header(context: Context, appWidgetId: Int, date: LocalDate, compact: Boolean) {
    val today = LocalDate.now()
    val rel = when (date) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        today.minusDays(1) -> "yesterday"
        else -> null
    }
    val label = date.format(DateTimeFormatter.ofPattern(if (compact) "EEE d MMM" else "EEEE, d MMM"))

    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = GlanceModifier.defaultWeight()
                .clickable(
                    actionStartActivity(
                        Intent(context, WidgetDatePickerActivity::class.java)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            .putExtra(EXTRA_OPEN_DATE, date.toEpochDay())
                            .setData(Uri.parse("todong://pick/$appWidgetId")),
                    ),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label + " ▾", style = TextStyle(color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(
                rel ?: "↺ back to today",
                style = TextStyle(color = if (rel == "today") Lime else Pink, fontSize = 11.sp),
                modifier = if (rel == null) GlanceModifier.clickable(actionRunCallback<ResetDateAction>()) else GlanceModifier,
            )
        }
        if (!compact) {
            Text(
                "＋", style = TextStyle(color = Lime, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.padding(horizontal = 6.dp)
                    .clickable(actionStartActivity(quickAddIntent(context, date))),
            )
            Text(
                "📊", style = TextStyle(fontSize = 16.sp),
                modifier = GlanceModifier.padding(start = 4.dp)
                    .clickable(actionStartActivity(openAppIntent(context, date, stats = true))),
            )
        }
    }
    Spacer(GlanceModifier.height(6.dp))
    DayStrip(date, if (compact) 5 else 7)
}

/**
 * Rolling day strip that replaces the old ‹ › arrows. Home-screen widgets (RemoteViews)
 * can't detect horizontal swipes, so the strip stays centred on the selected day:
 * tapping an edge day "scrolls" it, much like swiping through dates.
 */
@Composable
private fun DayStrip(selected: LocalDate, count: Int) {
    val today = LocalDate.now()
    val half = count / 2
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        for (i in -half..half) {
            val day = selected.plusDays(i.toLong())
            val isSel = i == 0
            val isToday = day == today
            val monthStart = day.dayOfMonth == 1 && !isSel
            Column(
                modifier = GlanceModifier.defaultWeight()
                    .padding(horizontal = 2.dp)
                    .then(
                        if (isSel) GlanceModifier.background(ImageProvider(R.drawable.widget_day_selected))
                        else GlanceModifier.background(RowBg),
                    )
                    .cornerRadius(12.dp)
                    .padding(vertical = 3.dp)
                    .clickable(actionRunCallback<SetDateAction>(actionParametersOf(P.day to day.toEpochDay()))),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (monthStart) day.format(DateTimeFormatter.ofPattern("MMM")).uppercase()
                    else day.format(DateTimeFormatter.ofPattern("EEEEE")),
                    style = TextStyle(
                        color = if (isSel) White else if (monthStart) Pink else Faint,
                        fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    day.dayOfMonth.toString(),
                    style = TextStyle(
                        color = when {
                            isSel -> White
                            isToday -> Lime
                            else -> Dim
                        },
                        fontSize = 13.sp,
                        fontWeight = if (isSel || isToday) FontWeight.Bold else FontWeight.Normal,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ItemRow(context: Context, item: AgendaItem, showDate: LocalDate, compact: Boolean) {
    val struck = item.done || item.skipped
    val params = item.params(showDate)
    Row(
        modifier = GlanceModifier.fillMaxWidth()
            .background(RowBg)
            .cornerRadius(16.dp)
            .padding(start = 2.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(
            checked = item.done,
            onCheckedChange = actionRunCallback<ToggleAction>(params),
            colors = CheckboxDefaults.colors(checkedColor = Lime, uncheckedColor = Dim),
        )
        Text(item.emoji, style = TextStyle(fontSize = 15.sp))
        Spacer(GlanceModifier.width(6.dp))
        Column(
            modifier = GlanceModifier.defaultWeight()
                .clickable(actionStartActivity(openAppIntent(context, showDate))),
        ) {
            Text(
                item.title,
                maxLines = if (compact) 1 else 2,
                style = TextStyle(
                    color = if (struck) Faint else White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (struck) TextDecoration.LineThrough else TextDecoration.None,
                ),
            )
            val meta = listOfNotNull(
                item.time?.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                if (item.skipped) "skipped" else null,
                if (item.type == TaskType.EVENT) "📅" else null,
                item.subtitle,
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, maxLines = 1, style = TextStyle(color = Faint, fontSize = 11.sp))
            }
        }
        if (item.link != null) {
            Text(
                "🔗", style = TextStyle(fontSize = 15.sp),
                modifier = GlanceModifier.padding(horizontal = 4.dp).clickable(
                    actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link))),
                ),
            )
        }
        if (!compact && !item.done) {
            Text(
                "⏭", style = TextStyle(fontSize = 15.sp),
                modifier = GlanceModifier.padding(horizontal = 4.dp)
                    .clickable(actionRunCallback<SkipAction>(params)),
            )
            Text(
                "⏩", style = TextStyle(fontSize = 15.sp),
                modifier = GlanceModifier.padding(start = 4.dp)
                    .clickable(actionRunCallback<PostponeAction>(params)),
            )
        }
    }
}

private fun quickAddIntent(context: Context, date: LocalDate) =
    Intent(context, QuickAddActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        .setData(Uri.parse("todong://quickadd/${date.toEpochDay()}"))
        .putExtra(EXTRA_OPEN_DATE, date.toEpochDay())

private fun openAppIntent(context: Context, date: LocalDate, add: Boolean = false, stats: Boolean = false) =
    Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .setData(Uri.parse("todong://open/${date.toEpochDay()}?add=$add&stats=$stats"))
        .putExtra(EXTRA_OPEN_DATE, date.toEpochDay())
        .putExtra(EXTRA_OPEN_ADD, add)
        .putExtra(MainActivity.EXTRA_OPEN_STATS, stats)

// ---------- Actions ----------

private object P {
    val key = ActionParameters.Key<String>("key")
    val date = ActionParameters.Key<Long>("stateDate")
    val copy = ActionParameters.Key<Boolean>("copy")
    val title = ActionParameters.Key<String>("title")
    val type = ActionParameters.Key<String>("type")
    val show = ActionParameters.Key<Long>("show")
    val delta = ActionParameters.Key<Int>("delta")
    val day = ActionParameters.Key<Long>("day")
}

private fun AgendaItem.params(showDate: LocalDate) = actionParametersOf(
    P.key to key,
    P.date to stateDate.toEpochDay(),
    P.copy to (postponedFrom != null),
    P.title to title,
    P.type to type.name,
    P.show to showDate.toEpochDay(),
)

private fun ActionParameters.ref() = ItemRef(
    key = this[P.key]!!,
    stateDate = LocalDate.ofEpochDay(this[P.date]!!),
    postponedCopy = this[P.copy] ?: false,
    title = this[P.title] ?: "",
    type = TaskType.fromName(this[P.type]),
)

class ToggleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.appContainer.repo.toggle(parameters.ref())
    }
}

class SkipAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.appContainer.repo.skip(parameters.ref())
    }
}

class PostponeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val show = parameters[P.show]?.let(LocalDate::ofEpochDay) ?: LocalDate.now()
        context.appContainer.repo.postpone(parameters.ref(), show.plusDays(1))
    }
}

class SetDateAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val day = parameters[P.day] ?: return
        WidgetDate.set(context, glanceId, LocalDate.ofEpochDay(day))
    }
}

/** Kept so widgets still rendered with the old arrow buttons keep working until they refresh. */
class ShiftDateAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val delta = parameters[P.delta] ?: 0
        val current = WidgetDate.resolve(getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId))
        WidgetDate.set(context, glanceId, current.plusDays(delta.toLong()))
    }
}

class ResetDateAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetDate.set(context, glanceId, LocalDate.now())
    }
}

// ---------- Receiver & midnight refresh ----------

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetScheduler.scheduleMidnight(context)
    }
}

object WidgetScheduler {
    fun scheduleMidnight(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault())
            .plusSeconds(5).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(
            context, 4242, Intent(context, MidnightReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC, next, pi)
    }
}

class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetScheduler.scheduleMidnight(context)
        val c = context.appContainer
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                runCatching { c.jokes.refresh() }
                c.refreshSurfaces()
            } finally {
                pending.finish()
            }
        }
    }
}
