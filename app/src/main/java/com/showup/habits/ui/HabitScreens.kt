package com.showup.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.showup.habits.R
import com.showup.habits.data.Habit
import com.showup.habits.data.HabitType
import com.showup.habits.data.Status
import com.showup.habits.data.showedUp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun TopRow(title: String, onBack: () -> Unit, action: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { AppIcon(R.drawable.ic_back, "Back") }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        action()
    }

@Composable
fun EditScreen(existing: Habit?, defaultPush: Int, today: Long, padding: PaddingValues, onBack: () -> Unit, onSave: (Habit) -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: HabitType.CHECK) }
    var target by rememberSaveable { mutableStateOf(existing?.target?.takeIf { it > 0 }?.toString() ?: "") }
    var unit by rememberSaveable { mutableStateOf(existing?.unit ?: "") }
    var tiny by rememberSaveable { mutableStateOf(existing?.tiny ?: "") }
    var push by rememberSaveable { mutableStateOf(existing?.pushStart) }
    var picking by remember { mutableStateOf(false) }
    val goal = target.toIntOrNull() ?: 0
    val valid = name.isNotBlank() && (type == HabitType.CHECK || goal > 0)
    val numbers = KeyboardOptions(keyboardType = KeyboardType.Number)
    val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(padding).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopRow(if (existing == null) "New habit" else "Edit habit", onBack)
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Habit") }, placeholder = { Text("Evening walk") }, singleLine = true, keyboardOptions = sentences)
        Column {
            Text("When is it done?", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(type == HabitType.CHECK, { type = HabitType.CHECK }, { Text("I did it") })
                FilterChip(type == HabitType.COUNT, { type = HabitType.COUNT }, { Text("A number") })
                FilterChip(type == HabitType.TIMED, { type = HabitType.TIMED }, { Text("Minutes") })
            }
        }
        if (type == HabitType.TIMED) OutlinedTextField(target, { t -> target = t.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(),
            label = { Text("Minutes a day") }, placeholder = { Text("30") }, singleLine = true, keyboardOptions = numbers)
        if (type == HabitType.COUNT) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(target, { t -> target = t.filter(Char::isDigit).take(5) }, Modifier.weight(1f), label = { Text("How many") }, placeholder = { Text("10") }, singleLine = true, keyboardOptions = numbers)
            OutlinedTextField(unit, { unit = it.take(20) }, Modifier.weight(1f), label = { Text("Of what") }, placeholder = { Text("pages") }, singleLine = true)
        }
        OutlinedTextField(tiny, { tiny = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Tiny version (optional)") }, placeholder = { Text("5-minute walk") },
            supportingText = { Text("For hard days. It still counts as showing up.") }, singleLine = true, keyboardOptions = sentences)
        Column {
            Text("Push me from", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(push == null, { push = null }, { Text("Usual time, ${clock(defaultPush)}") })
                FilterChip(push != null, { picking = true }, { Text(push?.let { clock(it) } ?: "Own time") })
            }
        }
        Button({
            onSave((existing ?: Habit(name = "", createdDay = today)).copy(
                name = name.trim(), type = type, target = if (type == HabitType.CHECK) 0 else goal,
                unit = if (type == HabitType.COUNT) unit.trim() else "", tiny = tiny.trim(), pushStart = push,
            ))
        }, Modifier.fillMaxWidth().height(52.dp), enabled = valid) { Text(if (existing == null) "Add habit" else "Save") }
    }
    if (picking) TimeDialog("Push me from", push ?: defaultPush, { picking = false }) { push = it; picking = false }
}

@Composable
fun DetailScreen(h: Habit, s: UiState, a: Actions, padding: PaddingValues, onBack: () -> Unit, onEdit: () -> Unit) {
    val entries = s.entries[h.id].orEmpty()
    val now = LocalDate.ofEpochDay(s.today)
    var month by remember { mutableStateOf(YearMonth.from(now)) }
    var changing by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val monthDays = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val shown = monthDays.count { entries[it.toEpochDay()].showedUp }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopRow(h.name, onBack) { TextButton(onEdit) { Text("Edit") } }
        Column {
            Text(days(entries.values.count { it.showedUp }), style = MaterialTheme.typography.headlineLarge)
            Text("showed up in total. A gap never resets this.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton({ month = month.minusMonths(1) }) { AppIcon(R.drawable.ic_back, "Previous month") }
            Text("${month.format(DateTimeFormatter.ofPattern("MMMM yyyy"))}: ${days(shown)}", style = MaterialTheme.typography.titleMedium)
            IconButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.from(now)) { AppIcon(R.drawable.ic_next, "Next month") }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row { "MTWTFSS".forEach { Text("$it", Modifier.weight(1f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) } }
            val cells = List<LocalDate?>(monthDays[0].dayOfWeek.value - 1) { null } + monthDays
            cells.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (week + List(7 - week.size) { null }).forEach { d ->
                        if (d == null) Box(Modifier.weight(1f)) else {
                            val e = entries[d.toEpochDay()]
                            val open = d.toEpochDay() < s.today
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                                    .background(if (e?.status == null || e.status == Status.PARTIAL) Color.Transparent else statusColor(e))
                                    .clickable(open) { changing = d.toEpochDay() }
                                    .semantics { contentDescription = "${d.dayOfMonth}, ${e?.status.label()}" },
                                Alignment.Center,
                            ) {
                                Text("${d.dayOfMonth}", fontWeight = if (d == now) FontWeight.Bold else null, color = when (e?.status) {
                                    Status.FULL -> MaterialTheme.colorScheme.onPrimary
                                    Status.TINY -> Color(0xFF2B1F00)
                                    Status.SKIPPED -> MaterialTheme.colorScheme.surface
                                    else -> if (d.toEpochDay() > s.today) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.onSurface
                                })
                            }
                        }
                    }
                }
            }
        }
        Legend()
        TextButton({ deleting = true }) { Text("Delete habit", color = MaterialTheme.colorScheme.error) }
    }
    changing?.let { day ->
        val e = entries[day]
        val label = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMMM"))
        if (e.showedUp) ConfirmDialog("$label is done", "Remove the check for this day?", "Remove", { changing = null }) { a.reopen(h, day); changing = null }
        else ConfirmDialog("Forgot to check off $label?", "Mark ${h.name} as done for that day.", "Mark done", { changing = null }) { a.complete(h, Status.FULL, day); changing = null }
    }
    if (deleting) ConfirmDialog("Delete ${h.name}?", "This also deletes its whole history. You can't undo it.", "Delete", { deleting = false }) { deleting = false; onBack(); a.delete(h) }
}

private fun Status?.label() = when (this) {
    Status.FULL -> "done"; Status.TINY -> "tiny version done"; Status.SKIPPED -> "skipped"; Status.PARTIAL -> "started"; null -> "not done"
}

@Composable
fun Legend() = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    listOf(MaterialTheme.colorScheme.primary to "Done", Amber to "Tiny", MaterialTheme.colorScheme.outline to "Skipped").forEach { (c, t) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.background(c, CircleShape).padding(6.dp))
            Text(t, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}
