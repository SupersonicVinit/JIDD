package com.showup.habits.push

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.showup.habits.MainActivity
import com.showup.habits.app
import com.showup.habits.data.settled
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Applies the plan to the phone: notifications, the ringing alarm and the next wake-up. */
object Push {
    private val lock = Mutex()

    suspend fun sync(context: Context, now: LocalDateTime = LocalDateTime.now()) = lock.withLock {
        val app = context.app
        val dao = app.db.dao()
        val prefs = app.prefs
        val zone = ZoneId.systemDefault()
        val today = now.toLocalDate().toEpochDay()
        val habits = dao.habits()
        val entries = dao.entries().filter { it.day == today }.associateBy { it.habitId }
        val timer = prefs.timer.value

        val plan = planPush(
            now, habits, entries, prefs.settings.value,
            holds = prefs.holds().mapValues { Instant.ofEpochMilli(it.value).atZone(zone).toLocalDateTime() },
            lastRing = prefs.lastRing.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() },
            lastRungHabit = prefs.lastRungHabit,
            timerRunning = timer != null,
        )

        Notifs.reminder(context, plan.remind.filter { it.id != timer?.habitId }, entries)

        // Stop an alarm whose habit was just settled, deleted or started.
        val ringing = RingService.ringing.value
        if (ringing != null && ringing != RingService.TEST_ID && (timer != null || habits.none { it.id == ringing } || entries[ringing].settled)) {
            RingService.stop(context)
        }
        if (plan.ring != null) {
            prefs.lastRing = now.atZone(zone).toInstant().toEpochMilli()
            prefs.lastRungHabit = plan.ring.id
            try {
                ContextCompat.startForegroundService(context, RingService.intent(context, plan.ring.id))
            } catch (e: IllegalStateException) {
                // Android refused to start the alarm from the background; the notification still goes out.
                Log.w("Push", "Alarm service refused", e)
                Notifs.ringWithoutService(context, plan.ring)
            }
        }
        schedule(context, plan.wakeAt.atZone(zone).toInstant().toEpochMilli(), plan.wakeRings)
    }

    /** Holds the alarm for a habit the user says they are starting now. */
    suspend fun hold(context: Context, habitId: Long, minutes: Long = HOLD_MINUTES) {
        context.app.prefs.hold(habitId, System.currentTimeMillis() + minutes * 60_000)
        RingService.stop(context)
        sync(context)
    }

    /** Rings a harmless test alarm in ten seconds, leaving time to lock the phone. */
    fun testAlarm(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, 3, Intent(context, WakeReceiver::class.java).putExtra(WakeReceiver.TEST, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val at = System.currentTimeMillis() + 10_000
        if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, pi), pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun schedule(context: Context, at: Long, rings: Boolean) {
        val am = context.getSystemService(AlarmManager::class.java)
        val wake = PendingIntent.getBroadcast(
            context, 1, Intent(context, WakeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        when {
            !exact -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, wake)
            rings -> {
                val show = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), wake)
            }
            else -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, wake)
        }
    }

    const val HOLD_MINUTES = 60L
}
