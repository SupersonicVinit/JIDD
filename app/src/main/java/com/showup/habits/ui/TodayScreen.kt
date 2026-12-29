package com.showup.habits.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.showup.habits.R
import com.showup.habits.data.Entry
import com.showup.habits.data.Habit
import com.showup.habits.data.HabitType
import com.showup.habits.data.SKIP_REASONS
import com.showup.habits.data.Status
import com.showup.habits.data.inComeback
import com.showup.habits.data.missedInARow
import com.showup.habits.data.settled
import com.showup.habits.data.showedUp
import com.showup.habits.data.unexplained
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun TodayScreen(s: UiState, a: Actions, padding: PaddingValues, onAdd: () -> Unit, onOpen: (Long) -> Unit, onSetup: () -> Unit) {
    var skipping by remember { mutableStateOf<Habit?>(null) }
    var counting by remember { mutableStateOf<Habit?>(null) }
    val done = s.habits.count { s.entry(it.id, s.today).showedUp }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp, padding.calculateTopPadding() + 20.dp, 20.dp, padding.calculateBottomPadding() + 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(LocalDate.ofEpochDay(s.today).format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (s.habits.isNotEmpty()) {
                Text(
                    if (done == s.habits.size) "All done today" else "$done of ${s.habits.size} done",
                    style = MaterialTheme.typography.headlineLarge,
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                    s.habits.forEach { Box(Modifier.weight(1f).height(8.dp).background(statusColor(s.entry(it.id, s.today)), CircleShape)) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (s.habits.isEmpty()) item { Empty(onAdd) }
        if (s.habits.isNotEmpty() && s.setupMissing > 0) item {
            Surface(onSetup, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Your alarms may not ring yet", style = MaterialTheme.typography.titleMedium)
                    Text(if (s.setupMissing == 1) "Allow 1 more phone setting" else "Allow ${s.setupMissing} phone settings", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        val missed = unexplained(s.habits, s.entries, s.today).firstOrNull()
        if (missed != null) item(key = "yesterday") { YesterdayCard(missed, s.today - 1, a) }
        items(s.habits, key = { it.id }) { h ->
            HabitCard(h, s, a, { onOpen(h.id) }, { skipping = h }, { counting = h })
        }
    }
    skipping?.let { h -> SkipDialog(h, { skipping = null }) { a.skip(h, it); skipping = null } }
    counting?.let { h -> CountDialog(h, s.entry(h.id, s.today)?.amount ?: 0, { counting = null }) { a.setCount(h, it); counting = null } }
}

/** One missed habit at a time, so a bad day is a few taps and not a form. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YesterdayCard(h: Habit, day: Long, a: Actions) =
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("What got in the way of ${h.name} yesterday?", style = MaterialTheme.typography.titleMedium)
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SKIP_REASONS.forEach { r -> SuggestionChip({ a.skip(h, r, day) }, { Text(r) }) }
                SuggestionChip({ a.complete(h, Status.FULL, day) }, { Text("I did it") })
            }
        }
    }

@Composable
private fun Empty(onAdd: () -> Unit) = Column(Modifier.padding(top = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("What do you want to do every day?", style = MaterialTheme.typography.headlineLarge)
    Text("Add a habit such as a walk, 30 minutes of meditation or 10 pages of reading. You check it off each day, and the app keeps pushing until you do.",
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Button(onAdd, Modifier.height(52.dp)) { Text("Add your first habit") }
}

@Composable
fun statusColor(e: Entry?): Color = when (e?.status) {
    Status.FULL -> MaterialTheme.colorScheme.primary
    Status.TINY -> Amber
    Status.SKIPPED -> MaterialTheme.colorScheme.outline
    else -> MaterialTheme.colorScheme.surfaceVariant
}

@Composable
private fun HabitCard(h: Habit, s: UiState, a: Actions, onOpen: () -> Unit, onSkip: () -> Unit, onCount: () -> Unit) {
    val e = s.entry(h.id, s.today)
    val history = s.entries[h.id].orEmpty()
    val total = history.values.count { it.showedUp }
    val running = s.timerHabit == h.id
    val comeback = inComeback(h, history, s.today) && !e.settled
    Surface(
        onOpen, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 12.dp, if (e.settled) 12.dp else 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(h.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            running -> "Session running"
                            e?.status == Status.TINY -> "Tiny version done, it counts"
                            e?.status == Status.SKIPPED -> "Skipped: ${e.reason}"
                            h.type == HabitType.COUNT -> "${e?.amount ?: 0} of ${h.goal()}"
                            h.type == HabitType.TIMED && (e?.amount ?: 0) > 0 -> "${e!!.amount / 60} of ${h.goal()}"
                            h.type == HabitType.TIMED -> h.goal()
                            e.showedUp -> "Done"
                            else -> "Once today"
                        } + if (total > 0) " · ${days(total)} so far" else "",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CheckCircle(h, e, a)
            }
            if (comeback) Surface(Modifier.padding(top = 8.dp, end = 4.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                val missed = missedInARow(h, history, s.today)
                Text(
                    (if (total > 0) "Back after ${days(missed)}. Your ${days(total)} still count." else "Today is a good day to begin.") +
                        if (h.tiny.isNotBlank()) " Start small: ${h.tiny}." else " Just do a little today.",
                    Modifier.fillMaxWidth().padding(12.dp, 8.dp), style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (running) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(duration(s.timerSeconds), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                OutlinedButton(a::stopTimer) { AppIcon(R.drawable.ic_stop, null, Modifier.size(18.dp)); Text(if (e?.status == Status.FULL) "Finish" else "Pause", Modifier.padding(start = 6.dp)) }
            }
            if (!e.settled || (h.type == HabitType.TIMED && e.showedUp && !running)) Row(verticalAlignment = Alignment.CenterVertically) {
                if (h.type == HabitType.TIMED && !running) TextButton({ a.startTimer(h) }, contentPadding = PaddingValues(end = 12.dp)) {
                    AppIcon(R.drawable.ic_play, null, Modifier.size(18.dp))
                    Text(if (e.showedUp) "Add more time" else if ((e?.amount ?: 0) > 0) "Continue" else "Start", Modifier.padding(start = 4.dp))
                }
                if (!e.settled) {
                    if (h.type == HabitType.COUNT) TextButton(onCount, contentPadding = PaddingValues(end = 12.dp)) { Text("Log ${h.unit.ifBlank { "count" }}") }
                    if (h.tiny.isNotBlank()) TextButton({ a.complete(h, Status.TINY) }, contentPadding = PaddingValues(end = 12.dp)) { Text("Did tiny version") }
                    TextButton(onSkip, contentPadding = PaddingValues(end = 12.dp)) { Text("Not today", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun CheckCircle(h: Habit, e: Entry?, a: Actions) {
    val settled = e.settled
    FilledIconButton(
        { if (settled) a.reopen(h) else a.complete(h, Status.FULL) },
        Modifier.size(52.dp).semantics { contentDescription = if (settled) "Undo ${h.name}" else "Mark ${h.name} done" },
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (settled) statusColor(e) else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = when (e?.status) {
                Status.FULL -> MaterialTheme.colorScheme.onPrimary
                Status.TINY -> Color(0xFF2B1F00)
                Status.SKIPPED -> MaterialTheme.colorScheme.surface
                else -> MaterialTheme.colorScheme.outline
            },
        ),
    ) {
        if (e?.status == Status.SKIPPED) Text("–", style = MaterialTheme.typography.titleLarge) else AppIcon(R.drawable.ic_check, null, Modifier.size(28.dp))
    }
}
