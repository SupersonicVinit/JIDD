package com.showup.habits.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** CHECK: one tap. COUNT: a number such as pages. TIMED: minutes, usually with the timer. */
enum class HabitType { CHECK, COUNT, TIMED }

/** PARTIAL keeps minutes or counts logged so far; it does not count as showing up. */
enum class Status { PARTIAL, FULL, TINY, SKIPPED }

@Entity(tableName = "habits")
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: HabitType = HabitType.CHECK,
    /** COUNT: how many. TIMED: minutes. Unused for CHECK. */
    val target: Int = 0,
    val unit: String = "",
    /** The smallest version that still counts, in the user's words. Blank means none. */
    val tiny: String = "",
    /** Minute of the day when pushing begins; null follows the app-wide setting. */
    val pushStart: Int? = null,
    val createdDay: Long,
)

@Entity(
    tableName = "entries",
    primaryKeys = ["habitId", "day"],
    foreignKeys = [ForeignKey(Habit::class, ["id"], ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("day")],
)
data class Entry(
    val habitId: Long,
    /** LocalDate.toEpochDay() */
    val day: Long,
    val status: Status,
    /** COUNT: items done. TIMED: seconds. */
    val amount: Int = 0,
    val reason: String = "",
)

val Entry?.showedUp: Boolean get() = this?.status == Status.FULL || this?.status == Status.TINY
/** Nothing more to push for on this day. */
val Entry?.settled: Boolean get() = showedUp || this?.status == Status.SKIPPED

data class Settings(
    /** Minute of the day when reminders begin. */
    val pushStart: Int = 18 * 60,
    /** Minutes from the reminder to the first full-screen alarm. */
    val alarmAfter: Int = 30,
    val repeatEvery: Int = 10,
    /** No alarms from this minute of the day. */
    val quietFrom: Int = 22 * 60 + 30,
    /** From this minute the alarm also offers the tiny version. */
    val rescueFrom: Int = 21 * 60,
    /** Ignored alarms come more often and sound louder. */
    val stronger: Boolean = true,
) {
    /** 0 to 2, from how many alarms in a row got no answer. */
    fun level(ignored: Int): Int = if (stronger) (ignored / 3).coerceIn(0, 2) else 0

    /** Minutes until the next alarm after [ignored] unanswered ones. */
    fun interval(ignored: Int): Int = if (level(ignored) == 0) repeatEvery else minOf(repeatEvery, maxOf(5, repeatEvery / 2))
}

val SKIP_REASONS = listOf("Too tired", "Work ran over", "In a rush", "Forgot", "Not well", "Didn't feel like it")
