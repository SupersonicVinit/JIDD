package com.showup.habits.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.showup.habits.data.Settings

class SetupItem(val title: String, val why: String, val ok: Boolean, val required: Boolean, val fix: () -> Unit)

@Composable
fun SettingsScreen(settings: Settings, setup: List<SetupItem>, padding: PaddingValues, onChange: (Settings) -> Unit, onTest: () -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    var edit by remember { mutableStateOf<Triple<String, Int, (Int) -> Settings>?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge)
        Text("How the app pushes you", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        TimeRow("Reminders begin", settings.pushStart) { edit = Triple("Reminders begin", settings.pushStart) { settings.copy(pushStart = it) } }
        Choice("First alarm after", listOf(0, 15, 30, 60, 120), settings.alarmAfter, { if (it == 0) "At once" else "$it min" }) { onChange(settings.copy(alarmAfter = it)) }
        Choice("Ring again every", listOf(5, 10, 15, 30), settings.repeatEvery, { "$it min" }) { onChange(settings.copy(repeatEvery = it)) }
        Row(Modifier.fillMaxWidth().toggleable(settings.stronger, role = Role.Switch) { onChange(settings.copy(stronger = it)) }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Get stronger when ignored")
                Text("After 3 unanswered alarms they get louder and come more often", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(settings.stronger, null)
        }
        TimeRow("Offer the tiny version from", settings.rescueFrom) { edit = Triple("Offer the tiny version from", settings.rescueFrom) { settings.copy(rescueFrom = it) } }
        TimeRow("No alarms after", settings.quietFrom) { edit = Triple("No alarms after", settings.quietFrom) { settings.copy(quietFrom = it) } }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Phone setup", style = MaterialTheme.typography.titleMedium)
        setup.forEach { i ->
            Row(Modifier.fillMaxWidth().clickable(!i.ok, onClick = i.fix).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(i.title); Text(i.why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (i.ok) "On" else if (i.required) "Allow" else "Turn on", color = if (i.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
        }
        OutlinedButton(onTest, Modifier.padding(top = 4.dp)) { Text("Test the alarm in 10 seconds") }
        Text("Tap it, then lock your phone to see the full-screen alarm.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Backup", style = MaterialTheme.typography.titleMedium)
        Text("Your habits are stored only on this phone. Save a backup before you change phones.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onExport) { Text("Save backup") }
            OutlinedButton(onImport) { Text("Restore backup") }
        }
    }
    edit?.let { (title, value, make) -> TimeDialog(title, value, { edit = null }) { onChange(make(it)); edit = null } }
}

@Composable
private fun TimeRow(label: String, value: Int, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label); Text(clock(value), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }

@Composable
private fun Choice(label: String, options: List<Int>, value: Int, name: (Int) -> String, onPick: (Int) -> Unit) = Column {
    Text(label)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        options.forEach { FilterChip(it == value, { onPick(it) }, { Text(name(it)) }) }
    }
}
