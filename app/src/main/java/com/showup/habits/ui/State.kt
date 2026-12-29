package com.showup.habits.ui

import com.showup.habits.data.Entry
import com.showup.habits.data.Habit
import com.showup.habits.data.Status

data class UiState(
    val today: Long,
    val habits: List<Habit> = emptyList(),
    val entries: Map<Long, Map<Long, Entry>> = emptyMap(),
    val timerHabit: Long? = null,
    val timerSeconds: Int = 0,
    val setupMissing: Int = 0,
) {
    fun entry(habitId: Long, day: Long): Entry? = entries[habitId]?.get(day)
}

interface Actions {
    fun complete(h: Habit, status: Status, day: Long? = null)
    fun reopen(h: Habit, day: Long? = null)
    fun setCount(h: Habit, count: Int)
    fun skip(h: Habit, reason: String, day: Long? = null)
    fun startTimer(h: Habit)
    fun stopTimer()
    fun delete(h: Habit)
}
