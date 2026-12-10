package com.aitestdevelop.todong.ui.edit

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.aitestdevelop.todong.domain.Vibe
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.aitestdevelop.todong.domain.Repeat
import com.aitestdevelop.todong.domain.TaskDraft
import com.aitestdevelop.todong.domain.TaskType
import com.aitestdevelop.todong.ui.components.DateRangeDialog
import com.aitestdevelop.todong.ui.components.GradientButton
import com.aitestdevelop.todong.ui.components.SingleDateDialog
import com.aitestdevelop.todong.ui.components.TimeDialog
import com.aitestdevelop.todong.ui.home.accent
import com.aitestdevelop.todong.ui.theme.HotPink
import com.aitestdevelop.todong.ui.theme.Ink
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM")
private val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditTaskSheet(
    initial: TaskDraft,
    onDismiss: () -> Unit,
    onSave: (TaskDraft) -> Unit,
    onDelete: ((String) -> Unit)?,
) {
    val context = LocalContext.current
    var draft by remember(initial) { mutableStateOf(initial) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var titleError by remember { mutableStateOf(false) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) draft = draft.copy(notify = false)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                if (draft.id == null) "new task ✨" else "edit task ✏️",
                style = MaterialTheme.typography.headlineSmall,
            )

            OutlinedTextField(
                value = draft.title,
                onValueChange = { draft = draft.copy(title = it); titleError = false },
                label = { Text("what's the plan?") },
                placeholder = { Text("meet Aman for coffee ☕") },
                isError = titleError,
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("vibe", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TaskType.userSelectable.forEach { t ->
                    FilterChip(
                        selected = draft.type == t,
                        onClick = {
                            // Birthdays come back every year: default new ones to yearly.
                            val repeat = if (t == TaskType.BIRTHDAY && draft.id == null && draft.repeat == Repeat.NONE) Repeat.YEARLY
                            else draft.repeat
                            draft = draft.copy(type = t, repeat = repeat)
                        },
                        label = {
                            val custom = if (t == TaskType.OTHER) Vibe.parse(draft.customVibe) else null
                            Text(
                                if (custom != null) "${custom.emoji} ${custom.label.ifBlank { t.label }}".take(28)
                                else "${t.emoji} ${t.label}",
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = t.accent(),
                            selectedLabelColor = Ink,
                        ),
                    )
                }
            }

            if (draft.type == TaskType.OTHER) {
                OutlinedTextField(
                    value = draft.customVibe,
                    onValueChange = { draft = draft.copy(customVibe = it.take(40)) },
                    label = { Text("your own vibe (emoji, text or both)") },
                    placeholder = { Text("🎸 band practice") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    VIBE_EMOJIS.forEach { e ->
                        Text(
                            e,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    // Replace an existing leading emoji, keep the text.
                                    val label = Vibe.parse(draft.customVibe)
                                        ?.takeIf { it.emoji != Vibe.DEFAULT_EMOJI || draft.customVibe.trim().startsWith(Vibe.DEFAULT_EMOJI) }
                                        ?.label ?: draft.customVibe.trim()
                                    draft = draft.copy(customVibe = "$e $label".trim())
                                }
                                .padding(6.dp),
                        )
                    }
                }
            }

            Text("when", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !draft.isMultiDay,
                    onClick = { draft = draft.copy(endDate = draft.startDate) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("One day") }
                SegmentedButton(
                    selected = draft.isMultiDay,
                    onClick = { dialog = "range" },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Every day in a range") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AssistChip(
                    onClick = { dialog = if (draft.isMultiDay) "range" else "date" },
                    label = {
                        Text(
                            if (draft.isMultiDay) "${draft.startDate.format(dateFmt)} → ${draft.endDate.format(dateFmt)}"
                            else draft.startDate.format(dateFmt),
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
                )
                AssistChip(
                    onClick = { dialog = "time" },
                    label = { Text(draft.time?.format(timeFmt) ?: "any time") },
                    leadingIcon = { Icon(Icons.Rounded.Schedule, null) },
                )
                if (draft.time != null) {
                    TextButton(onClick = { draft = draft.copy(time = null) }) { Text("clear") }
                }
            }

            // Repeat
            Text("repeat", style = MaterialTheme.typography.labelLarge)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Repeat.entries.forEach { r ->
                    FilterChip(
                        selected = draft.repeat == r,
                        onClick = {
                            // Weekday series are single-day; collapse a range.
                            draft = draft.copy(
                                repeat = r,
                                endDate = if (r == Repeat.WEEKDAYS) draft.startDate else draft.endDate,
                            )
                        },
                        label = { Text(if (r == Repeat.NONE) "never" else "🔁 ${r.label.lowercase()}") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HotPink,
                            selectedLabelColor = Ink,
                        ),
                    )
                }
            }
            if (draft.repeat != Repeat.NONE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = { dialog = "until" },
                        label = { Text(draft.repeatUntil?.let { "until ${it.format(dateFmt)}" } ?: "forever") },
                        leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
                    )
                    if (draft.repeatUntil != null) {
                        TextButton(onClick = { draft = draft.copy(repeatUntil = null) }) { Text("no end") }
                    }
                }
            }

            // Notify me
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, null, tint = HotPink)
                Spacer(Modifier.padding(start = 10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Notify me", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (draft.notify) "ping at ${(draft.notifyTime ?: draft.time ?: LocalTime.of(9, 0)).format(timeFmt)}" +
                            if (draft.isMultiDay || draft.repeat != Repeat.NONE) " each time" else ""
                        else "get a reminder for this",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (draft.notify) {
                    TextButton(onClick = { dialog = "notify" }) { Text("change") }
                }
                Switch(
                    checked = draft.notify,
                    onCheckedChange = { on ->
                        draft = draft.copy(
                            notify = on,
                            notifyTime = draft.notifyTime ?: draft.time?.minusMinutes(15) ?: LocalTime.of(9, 0),
                        )
                        if (on && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                            PackageManager.PERMISSION_GRANTED
                        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                )
            }

            // Link
            OutlinedTextField(
                value = draft.link,
                onValueChange = { draft = draft.copy(link = it) },
                label = { Text("add link (optional)") },
                placeholder = { Text("youtube.com/watch?v=…") },
                leadingIcon = { Icon(Icons.Rounded.Link, null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            youtubeId(draft.link)?.let { id ->
                AsyncImage(
                    model = "https://img.youtube.com/vi/$id/hqdefault.jpg",
                    contentDescription = "Video preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)),
                )
            }

            OutlinedTextField(
                value = draft.notes,
                onValueChange = { draft = draft.copy(notes = it) },
                label = { Text("notes") },
                shape = RoundedCornerShape(18.dp),
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            GradientButton(
                text = if (draft.id == null) "add it 🚀" else "save changes",
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (draft.title.isBlank()) titleError = true else onSave(draft)
            }
            if (draft.id != null && onDelete != null) {
                TextButton(onClick = { onDelete(draft.id!!) }, modifier = Modifier.fillMaxWidth()) {
                    Text("delete task", color = HotPink)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    when (dialog) {
        "date" -> SingleDateDialog(draft.startDate, { dialog = null }) {
            draft = draft.copy(startDate = it, endDate = it)
        }
        "range" -> DateRangeDialog(draft.startDate, draft.endDate, { dialog = null }) { s, e ->
            draft = draft.copy(startDate = s, endDate = e)
        }
        "until" -> SingleDateDialog(draft.repeatUntil ?: draft.startDate.plusMonths(3), { dialog = null }) {
            draft = draft.copy(repeatUntil = maxOf(it, draft.startDate))
        }
        "time" -> TimeDialog(draft.time ?: LocalTime.of(18, 0), "what time?", { dialog = null }) {
            draft = draft.copy(time = it)
        }
        "notify" -> TimeDialog(draft.notifyTime ?: LocalTime.of(9, 0), "remind me at", { dialog = null }) {
            draft = draft.copy(notifyTime = it)
        }
    }
}

private val VIBE_EMOJIS = listOf(
    "🎮", "🎸", "🍕", "🧘", "🎉", "🛍️", "🎬", "☕", "💅", "🐶", "🏋️", "🎨", "🧹", "💸", "📞", "🛌", "🍳", "📸", "🎵", "⚽",
)

private val ytRegex = Regex("""(?:youtube\.com/(?:watch\?v=|shorts/|embed/)|youtu\.be/)([A-Za-z0-9_-]{11})""")

fun youtubeId(link: String): String? = ytRegex.find(link)?.groupValues?.get(1)
