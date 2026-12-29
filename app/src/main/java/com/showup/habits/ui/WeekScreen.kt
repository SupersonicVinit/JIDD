package com.showup.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.showup.habits.R
import com.showup.habits.data.weekStart
import com.showup.habits.data.weekSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun WeekScreen(s: UiState, padding: PaddingValues) {
    val today = LocalDate.ofEpochDay(s.today)
    val thisWeek = weekStart(today)
    var back by remember { mutableLongStateOf(0) }
    val start = thisWeek.minusWeeks(back)
    val sum = weekSummary(start, today, s.habits, s.entries.values.flatMap { it.values })
    val f = DateTimeFormatter.ofPattern("d MMM")
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton({ back++ }) { AppIcon(R.drawable.ic_back, "Previous week") }
            Text(if (back == 0L) "This week" else "${start.format(f)} to ${start.plusDays(6).format(f)}", style = MaterialTheme.typography.titleMedium)
            IconButton({ back-- }, enabled = back > 0) { AppIcon(R.drawable.ic_next, "Next week") }
        }
        if (sum.possible == 0) {
            Text("Nothing to show for this week yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Column {
            Text("${sum.shownUp} of ${sum.possible}", style = MaterialTheme.typography.headlineLarge)
            Text("times you showed up" + if (sum.minutes > 0) ", with ${sum.minutes} minutes invested" else "", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f))
            "MTWTFSS".forEach { Text("$it", Modifier.size(32.dp, 20.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        s.habits.forEach { h ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(h.name, Modifier.weight(1f).padding(end = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                (0L..6L).forEach { i ->
                    val day = start.plusDays(i).toEpochDay()
                    val live = day in h.createdDay..s.today
                    Box(Modifier.size(32.dp), Alignment.Center) {
                        Box(Modifier.size(22.dp).background(if (live) statusColor(s.entry(h.id, day)) else Color.Transparent, CircleShape)
                            .then(if (live) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)))
                    }
                }
            }
        }
        Legend()
        sum.topReason?.let {
            Column {
                Text("Most common reason for skipping", style = MaterialTheme.typography.titleMedium)
                Text("$it (${if (sum.topReasonCount == 1) "once" else "${sum.topReasonCount} times"})")
            }
        }
    }
}
