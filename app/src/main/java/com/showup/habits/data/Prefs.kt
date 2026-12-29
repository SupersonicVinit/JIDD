package com.showup.habits.data

import android.content.Context
import android.provider.Settings.Global
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A running session. Uses the boot clock, so changing the phone's time cannot add minutes. */
data class TimerState(val habitId: Long, val day: Long, val startedAt: Long, val baseSeconds: Int, val boot: Int) {
    fun seconds(elapsedNow: Long): Int = baseSeconds + ((elapsedNow - startedAt) / 1000).toInt().coerceAtLeast(0)
}

class Prefs(private val context: Context) {
    private val p = context.getSharedPreferences("showup", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings
    private val _timer = MutableStateFlow(readTimer())
    val timer: StateFlow<TimerState?> = _timer

    private fun readSettings(): Settings = Settings().let {
        Settings(
            p.getInt("pushStart", it.pushStart), p.getInt("alarmAfter", it.alarmAfter),
            p.getInt("repeatEvery", it.repeatEvery), p.getInt("quietFrom", it.quietFrom),
            p.getInt("rescueFrom", it.rescueFrom), p.getBoolean("stronger", it.stronger),
        )
    }

    fun save(s: Settings) {
        p.edit {
            putInt("pushStart", s.pushStart); putInt("alarmAfter", s.alarmAfter)
            putInt("repeatEvery", s.repeatEvery); putInt("quietFrom", s.quietFrom); putInt("rescueFrom", s.rescueFrom); putBoolean("stronger", s.stronger)
        }
        _settings.value = s
    }

    private fun boot() = Global.getInt(context.contentResolver, Global.BOOT_COUNT, 0)

    private fun readTimer(): TimerState? {
        val id = p.getLong("timerHabit", 0)
        if (id == 0L) return null
        // After a reboot the boot clock restarts; the service has already saved the minutes up to then.
        if (p.getInt("timerBoot", -1) != boot()) return null
        return TimerState(id, p.getLong("timerDay", 0), p.getLong("timerStart", 0), p.getInt("timerBase", 0), boot())
    }

    fun startTimer(habitId: Long, day: Long, baseSeconds: Int) {
        val t = TimerState(habitId, day, SystemClock.elapsedRealtime(), baseSeconds, boot())
        p.edit(commit = true) {
            putLong("timerHabit", t.habitId); putLong("timerDay", t.day); putLong("timerStart", t.startedAt)
            putInt("timerBase", t.baseSeconds); putInt("timerBoot", t.boot)
        }
        _timer.value = t
    }

    fun clearTimer() {
        p.edit(commit = true) { remove("timerHabit") }
        _timer.value = null
    }

    var lastRing: Long
        get() = p.getLong("lastRing", 0)
        set(v) = p.edit(commit = true) { putLong("lastRing", v) }
    /** Alarms in a row without an answer. Only meaningful on the day of [lastRing]. */
    var ringsIgnored: Int
        get() = p.getInt("ringsIgnored", 0)
        set(v) = p.edit(commit = true) { putInt("ringsIgnored", v) }
    /** Day on which the "what got in the way yesterday" notification last went out. */
    var askedDay: Long
        get() = p.getLong("askedDay", 0)
        set(v) = p.edit(commit = true) { putLong("askedDay", v) }
    var lastRungHabit: Long
        get() = p.getLong("lastRungHabit", 0)
        set(v) = p.edit(commit = true) { putLong("lastRungHabit", v) }

    /** "I'm starting now" holds the alarm for a habit until this time. */
    fun hold(habitId: Long, untilMillis: Long) = p.edit(commit = true) { putLong("hold:$habitId", untilMillis) }
    fun holds(): Map<Long, Long> = p.all.filterKeys { it.startsWith("hold:") }
        .map { it.key.removePrefix("hold:").toLong() to (it.value as Long) }.toMap()
    fun clearHolds() = p.edit(commit = true) { p.all.keys.filter { it.startsWith("hold:") }.forEach { remove(it) } }
}
