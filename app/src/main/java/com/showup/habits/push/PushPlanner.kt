package com.showup.habits.push

import com.showup.habits.data.Entry
import com.showup.habits.data.Habit
import com.showup.habits.data.Settings
import com.showup.habits.data.settled
import java.time.LocalDateTime

data class Plan(
    /** Habits whose reminder should be in the notification bar now. */
    val remind: List<Habit>,
    /** The one habit to ring for now, if any. */
    val ring: Habit?,
    /** When to look again. */
    val wakeAt: LocalDateTime,
    /** True when [wakeAt] is a moment the alarm will ring, so it must be exact even in deep sleep. */
    val wakeRings: Boolean,
    /** Time to ask what got in the way yesterday. */
    val ask: Boolean,
)

const val MORNING = 8 * 60

/**
 * Decides who to push and when. Pure, so every rule can be tested without a phone.
 * Only one habit rings at a time; several unfinished habits take turns.
 */
fun planPush(
    now: LocalDateTime,
    habits: List<Habit>,
    todayEntries: Map<Long, Entry>,
    settings: Settings,
    holds: Map<Long, LocalDateTime> = emptyMap(),
    lastRing: LocalDateTime? = null,
    lastRungHabit: Long = 0,
    timerRunning: Boolean = false,
    /** Alarms in a row without an answer, counting the last one. */
    ignored: Int = 0,
    /** Yesterday has a missed habit without a reason, and we have not asked yet. */
    askYesterday: Boolean = false,
): Plan {
    val midnight = now.toLocalDate().atStartOfDay()
    val tomorrow = midnight.plusDays(1)

    class Slot(val habit: Habit, val start: LocalDateTime, val alarm: LocalDateTime, val end: LocalDateTime)

    val slots = habits.filterNot { todayEntries[it.id].settled }.map { h ->
        val startMin = h.pushStart ?: settings.pushStart
        val start = midnight.plusMinutes(startMin.toLong())
        // A habit set to start after quiet time was a deliberate choice, so it may ring until midnight.
        val end = if (startMin + settings.alarmAfter >= settings.quietFrom) tomorrow else midnight.plusMinutes(settings.quietFrom.toLong())
        val alarm = maxOf(start.plusMinutes(settings.alarmAfter.toLong()), holds[h.id] ?: start)
        Slot(h, start, alarm, end)
    }

    // A last ring in the future means the clock was moved back; ignore it.
    val nextTurn = lastRing?.takeIf { it <= now }?.plusMinutes(settings.interval(ignored).toLong())
    val due = slots.filter { it.alarm <= now && now < it.end }.sortedWith(compareBy({ it.alarm }, { it.habit.id }))
    val canRing = !timerRunning && (nextTurn == null || nextTurn <= now)
    val ring = if (canRing && due.isNotEmpty()) {
        val last = due.indexOfFirst { it.habit.id == lastRungHabit }
        due[(last + 1) % due.size].habit
    } else null

    val rings = buildList {
        if (timerRunning) return@buildList
        slots.filter { it.alarm > now && it.alarm < it.end }.forEach { add(maxOf(it.alarm, nextTurn ?: it.alarm)) }
        if (due.isNotEmpty()) {
            val again = if (ring != null) now.plusMinutes(settings.interval(ignored + 1).toLong()) else nextTurn!!
            if (due.any { again < it.end }) add(again)
        }
    }
    val nextRing = rings.filter { it > now }.minOrNull()
    val morning = midnight.plusMinutes(MORNING.toLong())
    val nextOther = ((slots.map { it.start } + if (askYesterday) listOf(morning) else emptyList()).filter { it > now } + tomorrow.plusSeconds(5)).min()
    return Plan(
        remind = slots.filter { it.start <= now }.map { it.habit },
        ring = ring,
        wakeAt = if (nextRing != null && nextRing <= nextOther) nextRing else nextOther,
        wakeRings = nextRing != null && nextRing <= nextOther,
        ask = askYesterday && now >= morning,
    )
}
