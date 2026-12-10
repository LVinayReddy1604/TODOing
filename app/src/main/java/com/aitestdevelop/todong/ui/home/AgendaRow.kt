package com.aitestdevelop.todong.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aitestdevelop.todong.domain.AgendaItem
import com.aitestdevelop.todong.domain.TaskType
import com.aitestdevelop.todong.ui.theme.CategoryPalette
import com.aitestdevelop.todong.ui.theme.HotPink
import com.aitestdevelop.todong.ui.theme.Ink2
import com.aitestdevelop.todong.ui.theme.Ink3
import com.aitestdevelop.todong.ui.theme.Ink4
import com.aitestdevelop.todong.ui.theme.Lime
import com.aitestdevelop.todong.ui.theme.NeonPurple
import com.aitestdevelop.todong.ui.theme.Sunset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun TaskType.accent(): Color = CategoryPalette[ordinal % CategoryPalette.size]

@Composable
fun AgendaRow(
    item: AgendaItem,
    onToggle: () -> Unit,
    onSkip: () -> Unit,
    onPostponeTomorrow: () -> Unit,
    onPostponePick: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    dragging: Boolean = false,
    dragHandle: (@Composable () -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val state = rememberSwipeToDismissBoxState()
    val lift by animateFloatAsState(if (dragging) 1.03f else 1f, label = "lift")
    val scope = rememberCoroutineScope()

    SwipeToDismissBox(
        state = state,
        modifier = modifier.scale(lift).shadow(if (dragging) 16.dp else 0.dp, RoundedCornerShape(22.dp)),
        gesturesEnabled = !dragging,
        onDismiss = { value ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onToggle()
                SwipeToDismissBoxValue.EndToStart -> onPostponeTomorrow()
                else -> Unit
            }
            scope.launch { state.reset() }
        },
        backgroundContent = {
            val dir = state.dismissDirection
            val (color, label, align) = when (dir) {
                SwipeToDismissBoxValue.StartToEnd ->
                    Triple(Lime, if (item.done) "↩ undo" else "✅ done", Alignment.CenterStart)
                SwipeToDismissBoxValue.EndToStart -> Triple(Sunset, "tomorrow ⏩", Alignment.CenterEnd)
                else -> Triple(Color.Transparent, "", Alignment.Center)
            }
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(color.copy(alpha = 0.85f))
                    .padding(horizontal = 24.dp),
                contentAlignment = align,
            ) { Text(label, color = Color(0xFF0D0B14), fontWeight = FontWeight.ExtraBold) }
        },
    ) {
        RowCard(item, onToggle, onSkip, onPostponeTomorrow, onPostponePick, onEdit, onDelete, onOpenLink, dragHandle)
    }
}

@Composable
private fun RowCard(
    item: AgendaItem,
    onToggle: () -> Unit,
    onSkip: () -> Unit,
    onPostponeTomorrow: () -> Unit,
    onPostponePick: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onOpenLink: (String) -> Unit,
    dragHandle: (@Composable () -> Unit)?,
) {
    val haptics = LocalHapticFeedback.current
    val accent = item.color?.let { Color(it) } ?: item.type.accent()
    val dim = item.done || item.skipped
    var menu by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Ink2)
            .border(1.dp, Ink3, RoundedCornerShape(22.dp))
            .clickable { onEdit?.invoke() ?: onToggle() }
            .alpha(if (dim) 0.6f else 1f)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(5.dp).height(64.dp).background(accent))
        if (dragHandle != null) dragHandle() else Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) { Text(item.emoji, style = MaterialTheme.typography.titleLarge) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (dim) TextDecoration.LineThrough else null,
            )
            val meta = listOfNotNull(
                item.time?.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                if (item.skipped) "skipped" else null,
                item.subtitle,
            ).joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.type == TaskType.EVENT) {
                    Icon(Icons.Rounded.Event, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (meta.isNotBlank()) {
                    Text(
                        meta, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (item.link != null) {
            IconButton(onClick = { onOpenLink(item.link) }) {
                Icon(Icons.Rounded.Link, "Open link", tint = NeonPurple)
            }
        }
        VibeCheck(checked = item.done) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onToggle()
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Postpone to tomorrow") },
                    leadingIcon = { Icon(Icons.Rounded.FastForward, null) },
                    onClick = { menu = false; onPostponeTomorrow() },
                )
                DropdownMenuItem(
                    text = { Text("Postpone to…") },
                    leadingIcon = { Icon(Icons.Rounded.FastForward, null) },
                    onClick = { menu = false; onPostponePick() },
                )
                DropdownMenuItem(
                    text = { Text(if (item.skipped) "Un-skip" else "Skip today") },
                    leadingIcon = { Icon(Icons.Rounded.SkipNext, null) },
                    onClick = { menu = false; onSkip() },
                )
                if (item.link != null) {
                    DropdownMenuItem(
                        text = { Text("Open link") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = { menu = false; onOpenLink(item.link) },
                    )
                }
                if (onEdit != null) {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { menu = false; onEdit() },
                    )
                }
                if (onDelete != null) {
                    DropdownMenuItem(
                        text = { Text("Delete", color = HotPink) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = HotPink) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

/** Round bouncy checkbox. */
@Composable
fun VibeCheck(checked: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (checked) 1.1f else 1f, spring(dampingRatio = 0.35f), label = "s")
    val bg by animateColorAsState(if (checked) Lime else Color.Transparent, label = "c")
    Box(
        Modifier
            .padding(6.dp)
            .size(30.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(bg)
            .border(2.dp, if (checked) Lime else Ink4, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, "Done", tint = Color(0xFF0D0B14), modifier = Modifier.size(20.dp))
    }
}

