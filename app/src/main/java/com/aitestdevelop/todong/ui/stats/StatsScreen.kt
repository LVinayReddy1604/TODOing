package com.aitestdevelop.todong.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aitestdevelop.todong.AppContainer
import com.aitestdevelop.todong.data.repo.Stats
import com.aitestdevelop.todong.data.repo.StatsRange
import com.aitestdevelop.todong.ui.components.VibeCard
import com.aitestdevelop.todong.ui.theme.Ink
import com.aitestdevelop.todong.ui.theme.Ink2
import com.aitestdevelop.todong.ui.theme.Ink4
import com.aitestdevelop.todong.ui.theme.Lime
import com.aitestdevelop.todong.ui.theme.NeonPurple
import com.aitestdevelop.todong.ui.theme.TextLo
import com.aitestdevelop.todong.ui.theme.VibeGradient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class StatsViewModel(private val c: AppContainer) : ViewModel() {
    private val _range = MutableStateFlow(StatsRange.WEEK)
    val range: StateFlow<StatsRange> = _range.asStateFlow()
    private val _stats = MutableStateFlow<Stats?>(null)
    val stats: StateFlow<Stats?> = _stats.asStateFlow()

    init { load() }

    fun setRange(r: StatsRange) { _range.value = r; load() }

    private fun load() = viewModelScope.launch {
        _stats.value = runCatching { c.stats.compute(_range.value) }.getOrNull()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: StatsViewModel, onBack: () -> Unit) {
    val range by vm.range.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text("your stats 📊") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink),
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    StatsRange.entries.forEachIndexed { i, r ->
                        SegmentedButton(
                            selected = r == range,
                            onClick = { vm.setRange(r) },
                            shape = SegmentedButtonDefaults.itemShape(i, StatsRange.entries.size),
                        ) { Text(r.label) }
                    }
                }
            }
            val s = stats
            if (s == null) {
                item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            } else {
                item { HeroCard(s) }
                item { TileGrid(s) }
                item { PerDayChart(s) }
                if (s.byType.isNotEmpty()) item { TypeBreakdown(s) }
                item { Birthdays(s) }
            }
        }
    }
}

@Composable
private fun HeroCard(s: Stats) {
    VibeCard(glow = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 12.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(Ink4, -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(
                        VibeGradient, -90f, 360f * s.completionRate, false, Offset(inset, inset), arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                Text("${(s.completionRate * 100).toInt()}%", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("completion rate", style = MaterialTheme.typography.labelLarge, color = TextLo)
                Text(s.verdict, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${s.completedTasks} of ${s.scheduledTasks} task-days done",
                    style = MaterialTheme.typography.bodySmall, color = TextLo,
                )
            }
        }
    }
}

@Composable
private fun TileGrid(s: Stats) {
    val tiles = listOf(
        Triple("✅", "completed", s.completed.toString()),
        Triple("🆕", "created", s.created.toString()),
        Triple("🔥", "streak", "${s.currentStreak}d"),
        Triple("🏆", "best streak", "${s.bestStreak}d"),
        Triple("⏭", "skipped", s.skipped.toString()),
        Triple("⏩", "postponed", s.postponed.toString()),
        Triple("📅", "events checked", s.eventsChecked.toString()),
        Triple("📆", "days tracked", (ChronoUnit.DAYS.between(s.from, s.to) + 1).toString()),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (emoji, label, value) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Ink2).padding(14.dp),
                    ) {
                        Text("$emoji  $label", style = MaterialTheme.typography.labelMedium, color = TextLo)
                        Text(value, style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
}

/** Single-series bar chart; tap a bar to read its value. */
@Composable
private fun PerDayChart(s: Stats) {
    var selected by remember(s) { mutableStateOf<Int?>(null) }
    val data = s.perDay
    val max = (data.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val fmt = DateTimeFormatter.ofPattern("EEE d MMM")
    VibeCard {
        Text("completed per day", style = MaterialTheme.typography.titleMedium)
        val sel = selected?.let { data.getOrNull(it) }
        Text(
            sel?.let { "${it.first.format(fmt)} · ${it.second} done" } ?: "tap a bar for details · peak $max/day",
            style = MaterialTheme.typography.bodySmall, color = TextLo,
        )
        Spacer(Modifier.height(12.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(140.dp)
                .pointerInput(data) {
                    detectTapGestures { pos ->
                        val slot = size.width / data.size.coerceAtLeast(1)
                        selected = (pos.x / slot).toInt().coerceIn(0, data.lastIndex)
                    }
                },
        ) {
            if (data.isEmpty()) return@Canvas
            val gap = 2.dp.toPx()
            val slot = size.width / data.size
            val barW = (slot - gap).coerceAtMost(28.dp.toPx())
            // Recessive baseline
            drawLine(Ink4, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            data.forEachIndexed { i, (_, v) ->
                val h = if (v == 0) 2.dp.toPx() else size.height * v / max
                val x = i * slot + (slot - barW) / 2
                drawRoundRect(
                    color = if (selected == null || selected == i) NeonPurple else NeonPurple.copy(alpha = 0.35f),
                    topLeft = Offset(x, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(data.firstOrNull()?.first?.format(DateTimeFormatter.ofPattern("d MMM")) ?: "", style = MaterialTheme.typography.labelSmall, color = TextLo, modifier = Modifier.weight(1f))
            Text("today", style = MaterialTheme.typography.labelSmall, color = TextLo)
        }
    }
}

@Composable
private fun TypeBreakdown(s: Stats) {
    val max = s.byType.maxOf { it.second }.coerceAtLeast(1)
    VibeCard {
        Text("what you got done", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        s.byType.forEach { (type, count) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${type.emoji} ${type.label}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(130.dp))
                Box(Modifier.weight(1f).height(14.dp)) {
                    Box(
                        Modifier.fillMaxWidth(count.toFloat() / max).height(14.dp)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(NeonPurple),
                    )
                }
                Text(count.toString(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
            }
        }
    }
}

@Composable
private fun Birthdays(s: Stats) {
    VibeCard {
        Text("upcoming birthdays 🎂", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        if (s.upcomingBirthdays.isEmpty()) {
            Text("none in the next 30 days (or calendar not connected)", style = MaterialTheme.typography.bodySmall, color = TextLo)
        }
        val today = LocalDate.now()
        s.upcomingBirthdays.forEach { (d, name) ->
            val days = ChronoUnit.DAYS.between(today, d)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    when (days) { 0L -> "TODAY 🎉"; 1L -> "tomorrow"; else -> "in $days days" },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (days <= 1) Lime else TextLo,
                )
            }
        }
    }
}
