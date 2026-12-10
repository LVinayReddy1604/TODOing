package com.aitestdevelop.todong.ui.home

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.SolidColor
import com.aitestdevelop.todong.ui.components.rememberGoogleTasksConnect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.aitestdevelop.todong.domain.SortMode
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aitestdevelop.todong.data.prefs.DailyContent
import com.aitestdevelop.todong.domain.AgendaItem
import com.aitestdevelop.todong.domain.TaskDraft
import com.aitestdevelop.todong.ui.components.ConfettiBurst
import com.aitestdevelop.todong.ui.components.GradientButton
import com.aitestdevelop.todong.ui.components.GradientProgress
import com.aitestdevelop.todong.ui.components.SingleDateDialog
import com.aitestdevelop.todong.ui.components.VibeCard
import com.aitestdevelop.todong.ui.edit.EditTaskSheet
import com.aitestdevelop.todong.ui.theme.Ink
import com.aitestdevelop.todong.ui.theme.Ink3
import com.aitestdevelop.todong.ui.theme.Lime
import com.aitestdevelop.todong.ui.theme.TextLo
import com.aitestdevelop.todong.ui.theme.VibeGradient
import com.aitestdevelop.todong.ui.theme.VibeGradientWide
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val date by vm.date.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val joke by vm.joke.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val calendarGranted by vm.calendarGranted.collectAsStateWithLifecycle()
    val addRequest by vm.addRequest.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var editing by remember { mutableStateOf<TaskDraft?>(null) }
    var pickDate by remember { mutableStateOf(false) }
    var postponeTarget by remember { mutableStateOf<AgendaItem?>(null) }
    var confetti by remember { mutableIntStateOf(0) }

    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.onCalendarPermission(it)
    }
    val connectTasks = rememberGoogleTasksConnect { err ->
        scope.launch { snackbar.showSnackbar(err ?: "Google Tasks connected ☑️ syncing…") }
    }

    LaunchedEffect(addRequest) {
        if (addRequest) {
            editing = TaskDraft(startDate = date, endDate = date)
            vm.consumeAdd()
        }
    }

    // Confetti when the day hits 100%.
    val list = items.orEmpty()
    val countable = list.filter { !it.skipped }
    val done = countable.count { it.done }
    var wasComplete by remember(date) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(done, countable.size, items == null) {
        if (items == null) return@LaunchedEffect
        val complete = countable.isNotEmpty() && done == countable.size
        if (wasComplete == false && complete) confetti++
        wasComplete = complete
    }

    // Local copy that follows drag moves instantly; reset whenever the source list changes.
    var rows by remember(list) { mutableStateOf(list) }
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIdx = rows.indexOfFirst { it.uid == from.key }
        val toIdx = rows.indexOfFirst { it.uid == to.key }
        if (fromIdx >= 0 && toIdx >= 0) {
            rows = rows.toMutableList().apply { add(toIdx, removeAt(fromIdx)) }
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    fun openLink(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("no app can open that link 😬") }
        }
    }

    fun postponeWithUndo(item: AgendaItem, to: LocalDate) {
        vm.postpone(item, to)
        scope.launch {
            val r = snackbar.showSnackbar(
                "moved to ${to.format(DateTimeFormatter.ofPattern("EEE d MMM"))} ⏩",
                actionLabel = "undo",
            )
            if (r == SnackbarResult.ActionPerformed) vm.undoPostpone(item)
        }
    }

    Scaffold(
        containerColor = Ink,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(VibeGradient)
                    .clickable { editing = TaskDraft(startDate = date, endDate = date) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Add, "Add task", tint = Ink, modifier = Modifier.size(32.dp)) }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
            ) {
                item { TopBar(onOpenStats, onOpenSettings) }
                item {
                    DateHeader(
                        date = date,
                        onPrev = { vm.shift(-1) },
                        onNext = { vm.shift(1) },
                        onPick = { pickDate = true },
                        onToday = { vm.setDate(LocalDate.now()) },
                    )
                }
                item { WeekPager(date) { vm.setDate(it) } }
                item { ProgressCard(done, countable.size) }

                if (!calendarGranted) {
                    item {
                        VibeCard(glow = true) {
                            Text("sync Google Calendar 📅🎂", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "see your events & friends' birthdays right next to your to-dos",
                                style = MaterialTheme.typography.bodySmall, color = TextLo,
                            )
                            Spacer(Modifier.height(10.dp))
                            GradientButton("connect calendar") {
                                calendarPermission.launch(Manifest.permission.READ_CALENDAR)
                            }
                        }
                    }
                }

                if (!settings.googleTasksConnected && !settings.googleTasksPromptDismissed) {
                    item {
                        VibeCard(glow = true) {
                            Text("import Google Tasks ☑️", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "to-dos you add in Google Calendar (done or not) show up here, and ticking them syncs back",
                                style = MaterialTheme.typography.bodySmall, color = TextLo,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GradientButton("connect") { connectTasks() }
                                TextButton(onClick = { vm.dismissTasksPrompt() }) { Text("not now") }
                            }
                        }
                    }
                }

                if (settings.jokesEnabled) {
                    joke?.let { j -> item { JokeCard(j, onRefresh = { vm.refreshJoke() }) } }
                }

                if (items != null && list.isEmpty()) {
                    item { EmptyState { editing = TaskDraft(startDate = date, endDate = date) } }
                }

                if (list.isNotEmpty()) {
                    item(key = "sort-bar") {
                        SortBar(
                            count = list.size,
                            mode = settings.sortMode,
                            onMode = { vm.setSortMode(it) },
                        )
                    }
                }

                items(rows, key = { it.uid }) { item ->
                    ReorderableItem(reorderState, key = item.uid) { isDragging ->
                    AgendaRow(
                        item = item,
                        dragging = isDragging,
                        dragHandle = {
                            Icon(
                                Icons.Rounded.DragIndicator,
                                contentDescription = "Drag to reorder",
                                tint = TextLo,
                                modifier = Modifier
                                    .draggableHandle(
                                        onDragStarted = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragStopped = {
                                            vm.saveOrder(rows.map { it.uid })
                                            if (settings.sortMode != SortMode.CUSTOM) {
                                                scope.launch { snackbar.showSnackbar("switched to your own order ✋") }
                                            }
                                        },
                                    )
                                    .padding(horizontal = 4.dp, vertical = 20.dp)
                                    .size(20.dp),
                            )
                        },
                        onToggle = { vm.toggle(item) },
                        onSkip = { vm.skip(item) },
                        onPostponeTomorrow = { postponeWithUndo(item, date.plusDays(1)) },
                        onPostponePick = { postponeTarget = item },
                        onEdit = item.taskId?.let { id ->
                            { scope.launch { vm.draftFor(id)?.let { editing = it } } }
                        },
                        onDelete = item.taskId?.let { id -> { vm.delete(id) } },
                        onOpenLink = ::openLink,
                    )
                    }
                }
            }
            ConfettiBurst(confetti)
        }
    }

    editing?.let { d ->
        EditTaskSheet(
            initial = d,
            onDismiss = { editing = null },
            onSave = {
                vm.save(it)
                editing = null
                scope.launch { snackbar.showSnackbar(if (it.id == null) "added ✨ let's gooo" else "saved 💾") }
            },
            onDelete = { id -> vm.delete(id); editing = null },
        )
    }
    if (pickDate) {
        SingleDateDialog(date, { pickDate = false }) { vm.setDate(it) }
    }
    postponeTarget?.let { item ->
        SingleDateDialog(date.plusDays(1), { postponeTarget = null }) { postponeWithUndo(item, it) }
    }
}

@Composable
private fun SortBar(count: Int, mode: SortMode, onMode: (SortMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$count on the list",
            style = MaterialTheme.typography.labelLarge,
            color = TextLo,
            modifier = Modifier.weight(1f),
        )
        Box {
            AssistChip(
                onClick = { open = true },
                label = { Text("${mode.emoji} ${mode.label}") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(18.dp)) },
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                SortMode.entries.forEach { m ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text("${m.emoji} ${m.label}", fontWeight = if (m == mode) FontWeight.Bold else null)
                                if (m == SortMode.CUSTOM) {
                                    Text("drag ⠿ to arrange", style = MaterialTheme.typography.bodySmall, color = TextLo)
                                }
                            }
                        },
                        onClick = { open = false; onMode(m) },
                        trailingIcon = if (m == mode) {
                            { Icon(Icons.Rounded.Check, null, tint = Lime) }
                        } else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBar(onOpenStats: () -> Unit, onOpenSettings: () -> Unit) {
    val hour = LocalTime.now().hour
    val greeting = when (hour) {
        in 5..11 -> "gm bestie ☀️"
        in 12..16 -> "afternoon grind 💅"
        in 17..21 -> "evening check-in 🌆"
        else -> "up late huh 🌙"
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "TODOing",
                style = MaterialTheme.typography.displaySmall.merge(TextStyle(brush = VibeGradientWide)),
            )
            Text(greeting, style = MaterialTheme.typography.bodyMedium, color = TextLo)
        }
        IconButton(onClick = onOpenStats) { Icon(Icons.Rounded.Insights, "Stats") }
        IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, "Settings") }
    }
}

@Composable
private fun DateHeader(
    date: LocalDate,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPick: () -> Unit,
    onToday: () -> Unit,
) {
    val today = LocalDate.now()
    val rel = when (date) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        today.minusDays(1) -> "yesterday"
        else -> null
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous day") }
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClick = onPick).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")) + " ▾", style = MaterialTheme.typography.titleLarge)
            if (rel != null) {
                Text(rel, color = Lime, style = MaterialTheme.typography.labelMedium)
            } else {
                Text(
                    "↺ back to today", color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clickable(onClick = onToday),
                )
            }
        }
        IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next day") }
    }
}

private const val WEEK_PAGES = 2001
private const val WEEK_CENTER = 1000

/** Swipe left/right to browse weeks; the header shows which month(s) you're looking at. */
@Composable
private fun WeekPager(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val baseMonday = remember { LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
    fun pageOf(d: LocalDate) = WEEK_CENTER + ChronoUnit.WEEKS.between(
        baseMonday, d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
    ).toInt()
    fun mondayOf(page: Int) = baseMonday.plusWeeks((page - WEEK_CENTER).toLong())

    val pager = rememberPagerState(initialPage = pageOf(selected)) { WEEK_PAGES }
    val scope = rememberCoroutineScope()
    // Follow the selected date when it changes from arrows / date picker.
    LaunchedEffect(selected) {
        val target = pageOf(selected)
        if (pager.currentPage != target) pager.animateScrollToPage(target)
    }

    val visibleMonday = mondayOf(pager.currentPage)
    val visibleSunday = visibleMonday.plusDays(6)
    val monthLabel = if (visibleMonday.month == visibleSunday.month) {
        visibleMonday.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    } else if (visibleMonday.year == visibleSunday.year) {
        visibleMonday.format(DateTimeFormatter.ofPattern("MMM")) + " – " +
            visibleSunday.format(DateTimeFormatter.ofPattern("MMM yyyy"))
    } else {
        visibleMonday.format(DateTimeFormatter.ofPattern("MMM yyyy")) + " – " +
            visibleSunday.format(DateTimeFormatter.ofPattern("MMM yyyy"))
    }
    val weekDelta = pager.currentPage - WEEK_CENTER
    val weekTag = when (weekDelta) {
        0 -> "this week"
        1 -> "next week"
        -1 -> "last week"
        else -> if (weekDelta > 0) "in $weekDelta weeks" else "${-weekDelta} weeks ago"
    }

    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(monthLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(weekTag, style = MaterialTheme.typography.labelSmall, color = if (weekDelta == 0) Lime else TextLo)
            Spacer(Modifier.weight(1f))
            if (weekDelta != 0) {
                Text(
                    "↺ this week",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { scope.launch { pager.animateScrollToPage(WEEK_CENTER) } }
                        .padding(4.dp),
                )
            } else {
                Text("swipe ↔", style = MaterialTheme.typography.labelSmall, color = TextLo)
            }
        }
        Spacer(Modifier.height(6.dp))
        HorizontalPager(state = pager, beyondViewportPageCount = 1) { page ->
            WeekRow(mondayOf(page), selected, onSelect)
        }
    }
}

@Composable
private fun WeekRow(monday: LocalDate, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0L..6L).map { monday.plusDays(it) }.forEach { d ->
            val isSel = d == selected
            val newMonth = d.dayOfMonth == 1
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSel) VibeGradient else SolidColor(Ink3))
                    .then(if (newMonth && !isSel) Modifier.border(1.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(16.dp)) else Modifier)
                    .clickable { onSelect(d) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (newMonth) d.format(DateTimeFormatter.ofPattern("MMM")) else d.dayOfWeek.name.take(1),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (newMonth) FontWeight.Bold else null,
                    color = if (isSel) Ink else if (newMonth) MaterialTheme.colorScheme.secondary else TextLo,
                )
                Text(
                    d.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isSel) Ink else if (d == today) Lime else Color.Unspecified,
                )
                Box(
                    Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape)
                        .background(if (d == today && !isSel) Lime else Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun ProgressCard(done: Int, total: Int) {
    val p = if (total == 0) 0f else done.toFloat() / total
    val vibe = when {
        total == 0 -> "free day unlocked 🕊️"
        p >= 1f -> "100%. you're literally HIM/HER 🏆"
        p >= 0.6f -> "almost there, don't fumble 🔥"
        p > 0f -> "we're cooking 🍳"
        else -> "let's get this bread 🍞"
    }
    VibeCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$done/$total", style = MaterialTheme.typography.headlineMedium, color = Lime)
            Spacer(Modifier.padding(start = 8.dp))
            Text("done · $vibe", style = MaterialTheme.typography.bodyMedium, color = TextLo, modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        GradientProgress(p)
    }
}

@Composable
private fun JokeCard(j: DailyContent, onRefresh: () -> Unit) {
    var reveal by remember(j.jokeSetup) { mutableStateOf(false) }
    VibeCard(onClick = { reveal = !reveal }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("daily giggle 😂", style = MaterialTheme.typography.labelLarge, color = TextLo, modifier = Modifier.weight(1f))
            IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Refresh, "Another one", modifier = Modifier.size(18.dp))
            }
        }
        Text(j.jokeSetup, style = MaterialTheme.typography.bodyLarge)
        if (j.jokePunchline != null) {
            AnimatedVisibility(reveal) {
                Text(j.jokePunchline, style = MaterialTheme.typography.titleMedium, color = Lime, modifier = Modifier.padding(top = 6.dp))
            }
            if (!reveal) {
                Text("tap for the punchline 👀", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (j.memeUrl != null) {
            Spacer(Modifier.height(10.dp))
            AsyncImage(
                model = j.memeUrl,
                contentDescription = j.memeTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)),
            )
            j.memeTitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = TextLo, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(Ink3), contentAlignment = Alignment.Center) {
            Text("🌱", style = MaterialTheme.typography.displaySmall)
        }
        Spacer(Modifier.height(12.dp))
        Text("nothing today. touch grass?", style = MaterialTheme.typography.titleMedium)
        Text("or plan something iconic", style = MaterialTheme.typography.bodyMedium, color = TextLo)
        TextButton(onClick = onAdd) { Text("+ add a task") }
    }
}
