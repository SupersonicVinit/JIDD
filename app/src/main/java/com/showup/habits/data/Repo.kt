package com.showup.habits.data

import android.os.SystemClock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** Every change goes through here, then [onChange] refreshes alarms and notifications. */
class Repo(val dao: HabitDao, val prefs: Prefs, private val onChange: suspend () -> Unit) {
    /** Taps and the running timer write the same day, so writes take turns. */
    private val lock = Mutex()

    fun today(): Long = LocalDate.now().toEpochDay()

    suspend fun saveHabit(h: Habit) { dao.save(h); onChange() }

    suspend fun deleteHabit(id: Long) = lock.withLock {
        if (prefs.timer.value?.habitId == id) prefs.clearTimer()
        dao.deleteHabit(id); onChange()
    }

    suspend fun complete(habit: Habit, status: Status = Status.FULL, day: Long = today()) = lock.withLock {
        if (day == today()) answered(habit)
        val old = dao.entry(habit.id, day)?.amount ?: 0
        // Ticking off a count habit means the whole target. Timed habits keep only minutes really spent.
        val amount = if (habit.type == HabitType.COUNT && status == Status.FULL) maxOf(old, habit.target) else old
        dao.save(Entry(habit.id, day, status, amount)); onChange()
    }

    suspend fun setCount(habit: Habit, count: Int) = lock.withLock {
        val day = today()
        prefs.ringsIgnored = 0
        val old = dao.entry(habit.id, day)
        when {
            count >= habit.target -> dao.save(Entry(habit.id, day, Status.FULL, count))
            old?.status == Status.TINY -> dao.save(old.copy(amount = count))
            count <= 0 -> dao.deleteEntry(habit.id, day)
            else -> dao.save(Entry(habit.id, day, Status.PARTIAL, count))
        }
        onChange()
    }

    suspend fun skip(habit: Habit, reason: String, day: Long = today()) = lock.withLock {
        if (day == today()) answered(habit)
        val old = dao.entry(habit.id, day)
        dao.save(Entry(habit.id, day, Status.SKIPPED, old?.amount ?: 0, reason)); onChange()
    }

    /** Any answer calms the alarm down again, and ends a running session of this habit. */
    private suspend fun answered(habit: Habit) {
        prefs.ringsIgnored = 0
        if (prefs.timer.value?.habitId == habit.id) bank(stop = true)
    }

    /** Undo: minutes already spent stay as partial progress. */
    suspend fun reopen(habit: Habit, day: Long = today()) = lock.withLock {
        val old = dao.entry(habit.id, day)
        if (habit.type == HabitType.TIMED && old != null && old.amount > 0) dao.save(Entry(habit.id, day, Status.PARTIAL, old.amount))
        else dao.deleteEntry(habit.id, day)
        onChange()
    }

    suspend fun startTimer(habit: Habit) = lock.withLock {
        val running = prefs.timer.value
        if (running?.habitId == habit.id) return@withLock
        if (running != null) bank(stop = true)
        prefs.ringsIgnored = 0
        prefs.startTimer(habit.id, today(), dao.entry(habit.id, today())?.amount ?: 0)
        onChange()
    }

    /** Saves the session so far. Returns true the moment the target is first reached. */
    suspend fun bankTimer(): Boolean = lock.withLock { bank(stop = false) }

    private suspend fun bank(stop: Boolean): Boolean {
        val t = prefs.timer.value ?: return false
        val habit = dao.habit(t.habitId)
        if (habit == null) { prefs.clearTimer(); return false }
        val secs = t.seconds(SystemClock.elapsedRealtime())
        val old = dao.entry(t.habitId, t.day)
        val reached = secs >= habit.target * 60
        val status = when {
            reached -> Status.FULL
            old.showedUp -> old!!.status
            else -> Status.PARTIAL
        }
        dao.save(Entry(t.habitId, t.day, status, secs))
        if (stop) prefs.clearTimer()
        val justReached = reached && old?.status != Status.FULL
        if (justReached) onChange()
        return justReached
    }

    suspend fun stopTimer() = lock.withLock { bank(stop = true); onChange() }

    suspend fun saveSettings(s: Settings) { prefs.save(s); onChange() }

    suspend fun backup() = Backup(dao.habits(), dao.entries(), prefs.settings.value)

    suspend fun restore(b: Backup) = lock.withLock {
        prefs.clearTimer(); prefs.clearHolds()
        dao.replaceAll(b.habits, b.entries)
        saveSettings(b.settings)
    }
}
