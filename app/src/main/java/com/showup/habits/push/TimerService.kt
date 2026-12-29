package com.showup.habits.push

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.showup.habits.app
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps a session counting with the screen off, and saves it every half minute. */
class TimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val repo = app.repo
        val t = repo.prefs.timer.value
        val startedWall = System.currentTimeMillis() - (t?.seconds(SystemClock.elapsedRealtime()) ?: 0) * 1000L
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifs.TIMER_ID, Notifs.timer(this, null, startedWall), type)
        if (intent?.action == STOP) {
            loop?.cancel()
            scope.launch { repo.stopTimer(); end() }
            return START_NOT_STICKY
        }
        if (t == null) { end(); return START_NOT_STICKY }
        if (wake == null) wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "showup:timer").apply { setReferenceCounted(false) }
        loop?.cancel()
        loop = scope.launch {
            val habit = repo.dao.habit(t.habitId)
            if (habit != null) ServiceCompat.startForeground(this@TimerService, Notifs.TIMER_ID, Notifs.timer(this@TimerService, habit, startedWall), type)
            while (repo.prefs.timer.value?.habitId == t.habitId) {
                wake?.acquire(60_000)
                if (repo.bankTimer() && habit != null) Notifs.timerDone(this@TimerService, habit)
                val left = habit?.let { it.target * 60_000L - (repo.prefs.timer.value?.seconds(SystemClock.elapsedRealtime()) ?: 0) * 1000L } ?: 0
                delay(if (left in 1..30_000) left else 30_000)
            }
            end()
        }
        return START_STICKY
    }

    private fun end() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onDestroy() { scope.cancel(); wake?.takeIf { it.isHeld }?.release(); super.onDestroy() }

    companion object {
        private const val STOP = "stop"
        fun stopIntent(c: Context): Intent = Intent(c, TimerService::class.java).setAction(STOP)
        fun start(c: Context) = ContextCompat.startForegroundService(c, Intent(c, TimerService::class.java))
        fun end(c: Context) { c.stopService(Intent(c, TimerService::class.java)) }
    }
}
