package com.showup.habits.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.showup.habits.data.Habit
import com.showup.habits.data.HabitType
import com.showup.habits.data.SKIP_REASONS
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun AppIcon(@DrawableRes id: Int, label: String?, modifier: Modifier = Modifier) = Icon(painterResource(id), label, modifier)

@Composable
fun clock(minuteOfDay: Int): String {
    val pattern = if (android.text.format.DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(DateTimeFormatter.ofPattern(pattern))
}

fun days(n: Int) = if (n == 1) "1 day" else "$n days"

fun Habit.goal(): String = when (type) {
    HabitType.CHECK -> "Check off"
    HabitType.COUNT -> "$target ${unit.ifBlank { "times" }}"
    HabitType.TIMED -> "$target min"
}

fun duration(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
fun SkipDialog(habit: Habit, onDismiss: () -> Unit, onSkip: (String) -> Unit) {
    var reason by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Why not ${habit.name} today?") },
        text = {
            Column {
                SKIP_REASONS.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(reason == r, role = Role.RadioButton) { reason = r },
                        verticalAlignment = Alignment.CenterVertically,
                    ) { RadioButton(reason == r, onClick = null); Text(r, Modifier.padding(start = 12.dp)) }
                }
            }
        },
        confirmButton = { TextButton({ reason?.let(onSkip) }, enabled = reason != null) { Text("Skip today") } },
        dismissButton = { TextButton(onDismiss) { Text("Go back") } },
    )
}

@Composable
fun CountDialog(habit: Habit, current: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var count by remember { mutableIntStateOf(current) }
    // Big goals, such as 10000 steps, need bigger jumps than 10 pages.
    val jump = habit.target / 10
    val steps = if (jump > 1) listOf(-jump, -1, 1, jump) else listOf(-1, 1)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(habit.name) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$count", style = MaterialTheme.typography.displayMedium)
                Text("of ${habit.goal()} today")
                Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) {
                    steps.forEach { d -> OutlinedButton({ count = (count + d).coerceIn(0, 99_999) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(if (d > 0) "+$d" else "−${-d}") } }
                }
            }
        },
        confirmButton = { TextButton({ onSave(count) }) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, minuteOfDay: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minuteOfDay / 60, minuteOfDay % 60, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state) },
        confirmButton = { TextButton({ onPick(state.hour * 60 + state.minute) }) { Text("Set time") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onConfirm) { Text(action) } },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
)
