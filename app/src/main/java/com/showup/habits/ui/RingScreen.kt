package com.showup.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.showup.habits.data.Habit
import com.showup.habits.data.HabitType

@Composable
fun RingScreen(
    habit: Habit?, test: Boolean, offerTiny: Boolean, followUp: Boolean, ignored: Int, level: Int, repeatEvery: Int,
    onStart: (Habit) -> Unit, onDone: (Habit) -> Unit, onTiny: (Habit) -> Unit, onSkip: (Habit, String) -> Unit, onLater: () -> Unit,
) {
    var skipping by remember { mutableStateOf(false) }
    val big = Modifier.fillMaxWidth().height(64.dp)
    val outline = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
    Column(
        Modifier.fillMaxSize().background(if (level == 2) RingBackgroundLoud else RingBackground).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(72.dp))
        Text(if (test) "Test alarm" else if (followUp) "Did you finish?" else "Time for", color = Amber, style = MaterialTheme.typography.titleMedium)
        Text(
            if (test) "Your alarm works" else habit?.name.orEmpty(), color = Color.White,
            style = MaterialTheme.typography.displayMedium,
        )
        if (habit != null) Text(
            if (level > 0) "You've let $ignored alarms go by. Even a little counts."
            else if (followUp) "You said you were starting. Check it off if it's done."
            else if (habit.type == HabitType.CHECK) "Just start. Showing up is what counts." else "Goal: ${habit.goal()}. Starting is what counts.",
            color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(48.dp))
        val amber = ButtonDefaults.buttonColors(Amber, Color(0xFF2B1F00))
        if (test) Button(onLater, big, colors = amber) { Text("Stop the test", style = MaterialTheme.typography.titleMedium) }
        if (habit != null) {
            Button({ if (followUp) onDone(habit) else onStart(habit) }, big, colors = amber) {
                Text(if (followUp) "Yes, it's done" else if (habit.type == HabitType.TIMED) "Start the timer" else "I'm starting now", style = MaterialTheme.typography.titleMedium)
            }
            if (offerTiny) OutlinedButton({ onTiny(habit) }, big, colors = outline) { Text("I did the tiny version: ${habit.tiny}") }
            if (followUp) OutlinedButton({ onStart(habit) }, big, colors = outline) { Text("I need another hour") }
            else OutlinedButton({ onDone(habit) }, big, colors = outline) { Text("Already done") }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                val quiet = ButtonDefaults.textButtonColors(contentColor = Color.White)
                TextButton(onLater, colors = quiet) { Text("Ring again in $repeatEvery min") }
                TextButton({ skipping = true }, colors = quiet) { Text("Not today") }
            }
        }
    }
    if (skipping && habit != null) SkipDialog(habit, { skipping = false }) { skipping = false; onSkip(habit, it) }
}
