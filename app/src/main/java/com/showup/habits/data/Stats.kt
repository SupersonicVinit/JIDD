package com.showup.habits.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Days in a row before today without showing up. A skip with a reason is still a missed day. */
fun missedInARow(habit: Habit, entries: Map<Long, Entry>, today: Long): Int {
    var day = today - 1
    while (day >= habit.createdDay && !entries[day].showedUp) day--
    return (today - 1 - day).toInt()
}

fun inComeback(habit: Habit, entries: Map<Long, Entry>, today: Long): Boolean =
    !entries[today].showedUp && missedInARow(habit, entries, today) >= 2

/** Habits that ended yesterday with neither a check nor a reason. */
fun unexplained(habits: List<Habit>, entries: Map<Long, Map<Long, Entry>>, today: Long): List<Habit> =
    habits.filter { it.createdDay < today && !entries[it.id]?.get(today - 1).settled }

/** entries grouped by habit, then by day */
fun List<Entry>.index(): Map<Long, Map<Long, Entry>> =
    groupBy { it.habitId }.mapValues { (_, l) -> l.associateBy { it.day } }

data class WeekSummary(
    val start: LocalDate,
    val shownUp: Int,
    val possible: Int,
    val minutes: Int,
    val topReason: String?,
    val topReasonCount: Int,
)

fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun weekSummary(start: LocalDate, today: LocalDate, habits: List<Habit>, entries: List<Entry>): WeekSummary {
    val from = start.toEpochDay()
    val to = minOf(from + 6, today.toEpochDay())
    val week = entries.filter { it.day in from..to }
    val timed = habits.filter { it.type == HabitType.TIMED }.map { it.id }.toSet()
    val top = week.filter { it.status == Status.SKIPPED && it.reason.isNotBlank() }
        .groupingBy { it.reason }.eachCount().maxByOrNull { it.value }
    return WeekSummary(
        start = start,
        shownUp = week.count { it.showedUp },
        possible = habits.sumOf { h -> (to - maxOf(from, h.createdDay) + 1).coerceAtLeast(0).toInt() },
        minutes = week.filter { it.habitId in timed }.sumOf { it.amount } / 60,
        topReason = top?.key,
        topReasonCount = top?.value ?: 0,
    )
}
