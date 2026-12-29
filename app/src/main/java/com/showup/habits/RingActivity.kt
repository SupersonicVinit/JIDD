package com.showup.habits

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.lifecycleScope
import com.showup.habits.data.Habit
import com.showup.habits.data.HabitType
import com.showup.habits.data.Status
import com.showup.habits.data.inComeback
import com.showup.habits.data.index
import com.showup.habits.push.Push
import com.showup.habits.push.RingService
import com.showup.habits.push.TimerService
import com.showup.habits.ui.RingScreen
import com.showup.habits.ui.ShowUpTheme
import kotlinx.coroutines.launch
import java.time.LocalTime

/** The full-screen alarm, shown over the lock screen. */
class RingActivity : ComponentActivity() {
    private var habitId by mutableLongStateOf(0)
    private var habit by mutableStateOf<Habit?>(null)
    private var offerTiny by mutableStateOf(false)
    private var followUp by mutableStateOf(false)
    /** Unanswered alarms before this one. */
    private var ignored by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        load(intent)
        setContent {
            ShowUpTheme {
                val settings by app.prefs.settings.collectAsState()
                RingScreen(
                    habit = habit, test = habitId == RingService.TEST_ID, offerTiny = offerTiny, followUp = followUp,
                    ignored = ignored, level = settings.level(ignored), repeatEvery = settings.interval(ignored + 1),
                    onStart = { h -> act { if (h.type == HabitType.TIMED && !followUp) { app.repo.startTimer(h); TimerService.start(this) } else Push.hold(this, h.id) } },
                    onDone = { h -> act { app.repo.complete(h) } },
                    onTiny = { h -> act { app.repo.complete(h, Status.TINY) } },
                    onSkip = { h, reason -> act { app.repo.skip(h, reason) } },
                    onLater = { act { } },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); load(intent) }

    private fun load(intent: Intent) {
        habitId = intent.getLongExtra(HABIT, 0)
        ignored = if (habitId == RingService.TEST_ID) 0 else (app.prefs.ringsIgnored - 1).coerceAtLeast(0)
        followUp = Push.isFollowUp(app.prefs, habitId)
        lifecycleScope.launch {
            habit = app.db.dao().habit(habitId)
            val h = habit
            if (h == null) { if (habitId != RingService.TEST_ID) finish(); return@launch }
            val now = LocalTime.now()
            val rescue = now.hour * 60 + now.minute >= app.prefs.settings.value.rescueFrom
            offerTiny = h.tiny.isNotBlank() &&
                (rescue || inComeback(h, app.db.dao().entries().index()[h.id].orEmpty(), app.repo.today()))
        }
    }

    private fun act(block: suspend () -> Unit) {
        RingService.stop(this)
        // Runs in the app's scope, so leaving this screen early cannot lose the write.
        lifecycleScope.launch { app.scope.launch { block() }.join(); finish() }
    }

    companion object {
        private const val HABIT = "habit"
        fun intent(c: Context, habitId: Long): Intent = Intent(c, RingActivity::class.java).putExtra(HABIT, habitId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
