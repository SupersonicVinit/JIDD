package com.showup.habits

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import com.showup.habits.data.Backup
import com.showup.habits.data.Habit
import com.showup.habits.data.Status
import com.showup.habits.data.index
import com.showup.habits.data.parseBackup
import com.showup.habits.data.toJson
import com.showup.habits.push.Push
import com.showup.habits.push.TimerService
import com.showup.habits.ui.Actions
import com.showup.habits.ui.AppIcon
import com.showup.habits.ui.ConfirmDialog
import com.showup.habits.ui.DetailScreen
import com.showup.habits.ui.EditScreen
import com.showup.habits.ui.SettingsScreen
import com.showup.habits.ui.SetupItem
import com.showup.habits.ui.ShowUpTheme
import com.showup.habits.ui.TodayScreen
import com.showup.habits.ui.UiState
import com.showup.habits.ui.WeekScreen
import com.showup.habits.ui.days
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class MainActivity : ComponentActivity(), Actions {
    private var setup by mutableStateOf<List<SetupItem>>(emptyList())
    private var today by mutableLongStateOf(LocalDate.now().toEpochDay())
    private var restoring by mutableStateOf<Backup?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // After two refusals Android stops asking, so open its settings page instead.
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotificationSettings()
        refresh()
    }
    private val exportTo = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) lifecycleScope.launch {
            val ok = runCatching {
                val text = app.repo.backup().toJson()
                withContext(Dispatchers.IO) { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }
            }.isSuccess
            toast(if (ok) "Backup saved" else "Could not save the backup. Try another folder.")
        }
    }
    private val importFrom = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            runCatching {
                parseBackup(withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } })
            }.onSuccess { restoring = it }.onFailure { toast("This file is not a Show Up backup. Nothing was changed.") }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ShowUpTheme { Root() } }
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        today = LocalDate.now().toEpochDay()
        setup = readSetup()
        if (app.prefs.timer.value != null) TimerService.start(this)
        app.scope.launch { Push.sync(this@MainActivity.applicationContext) }
    }

    @androidx.compose.runtime.Composable
    private fun Root() {
        val dao = app.db.dao()
        val habits by remember { dao.habitsFlow() }.collectAsState(null)
        val entries by remember { dao.entriesFlow() }.collectAsState(emptyList())
        val settings by app.prefs.settings.collectAsState()
        val timer by app.prefs.timer.collectAsState()
        val seconds by produceState(0, timer) {
            val t = timer
            while (t != null) { value = t.seconds(SystemClock.elapsedRealtime()); delay(500) }
        }
        var tab by rememberSaveable { mutableIntStateOf(0) }
        // 0 = tabs, -1 = new habit, otherwise a habit id
        var open by rememberSaveable { mutableLongStateOf(0) }
        var editing by rememberSaveable { mutableStateOf(false) }
        val list = habits ?: return
        val index = remember(entries) { entries.index() }
        val state = UiState(today, list, index, timer?.habitId, seconds, setup.count { it.required && !it.ok })
        val habit = list.find { it.id == open }
        val inTabs = open == 0L || (open > 0 && habit == null)
        fun back() { if (editing) editing = false else open = 0 }
        BackHandler(!inTabs || tab != 0) { if (inTabs) tab = 0 else back() }

        Scaffold(
            bottomBar = {
                if (inTabs) NavigationBar {
                    listOf(R.drawable.ic_today to "Today", R.drawable.ic_week to "Week", R.drawable.ic_settings to "Settings").forEachIndexed { i, (icon, label) ->
                        NavigationBarItem(tab == i, { tab = i }, { AppIcon(icon, null) }, label = { Text(label) })
                    }
                }
            },
            floatingActionButton = {
                if (inTabs && tab == 0 && list.isNotEmpty()) ExtendedFloatingActionButton({ open = -1 }) {
                    AppIcon(R.drawable.ic_add, null); Text("New habit", Modifier.padding(start = 8.dp))
                }
            },
        ) { p ->
            when {
                open == -1L -> EditScreen(null, settings.pushStart, today, p, ::back) { save(it); open = 0; askOnce() }
                habit != null && editing -> EditScreen(habit, settings.pushStart, today, p, ::back) { save(it); editing = false }
                habit != null -> DetailScreen(habit, state, this, p, ::back) { editing = true }
                tab == 1 -> WeekScreen(state, p)
                tab == 2 -> SettingsScreen(settings, setup, p, { s -> run { app.repo.saveSettings(s) } }, {
                    Push.testAlarm(this); toast("Lock your phone now")
                }, { exportTo.launch("show-up-backup-${LocalDate.now()}.json") }, { importFrom.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) })
                else -> TodayScreen(state, this, p, { open = -1 }, { open = it }, { tab = 2 })
            }
        }
        restoring?.let { b ->
            ConfirmDialog(
                "Replace everything on this phone?",
                "The backup has ${b.habits.size} habits and ${days(b.entries.map { it.day }.distinct().size)} of history. Your current habits and history will be deleted.",
                "Replace", { restoring = null },
            ) { restoring = null; run { app.repo.restore(b) } }
        }
    }

    private fun askOnce() { if (Build.VERSION.SDK_INT >= 33 && !NotificationManagerCompat.from(this).areNotificationsEnabled()) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }

    private fun readSetup(): List<SetupItem> = buildList {
        val pkg = Uri.parse("package:$packageName")
        add(SetupItem("Notifications", "Needed for reminders and alarms", NotificationManagerCompat.from(this@MainActivity).areNotificationsEnabled(), true) {
            if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings()
        })
        if (Build.VERSION.SDK_INT in 31..32) add(SetupItem("Exact alarms", "Lets the alarm ring on time", getSystemService(AlarmManager::class.java).canScheduleExactAlarms(), true) {
            open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
        })
        if (Build.VERSION.SDK_INT >= 34) add(SetupItem("Full-screen alarm", "Shows the alarm over the lock screen", getSystemService(NotificationManager::class.java).canUseFullScreenIntent(), true) {
            open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
        })
        add(SetupItem("Unrestricted battery", "Stops the phone from putting the app to sleep", getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName), true) {
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        })
        add(SetupItem("Take over the screen", "Shows the alarm full screen even while you use another app", Settings.canDrawOverlays(this@MainActivity), false) {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg))
        })
    }

    private fun openNotificationSettings() = open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    private fun open(i: Intent) { runCatching { startActivity(i) }.onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun run(block: suspend () -> Unit) { app.scope.launch { block() } }
    private fun save(h: Habit) = run { app.repo.saveHabit(h) }

    override fun complete(h: Habit, status: Status, day: Long?) = run { app.repo.complete(h, status, day ?: app.repo.today()) }
    override fun reopen(h: Habit, day: Long?) = run { app.repo.reopen(h, day ?: app.repo.today()) }
    override fun setCount(h: Habit, count: Int) = run { app.repo.setCount(h, count) }
    override fun skip(h: Habit, reason: String, day: Long?) = run { app.repo.skip(h, reason, day ?: app.repo.today()) }
    override fun startTimer(h: Habit) { lifecycleScope.launch { app.repo.startTimer(h); TimerService.start(this@MainActivity) } }
    override fun stopTimer() = run { app.repo.stopTimer() }
    override fun delete(h: Habit) = run { app.repo.deleteHabit(h.id) }
}
