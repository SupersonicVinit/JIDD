package com.showup.habits

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.showup.habits.data.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DataTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val db = Room.inMemoryDatabaseBuilder(ctx, Db::class.java).allowMainThreadQueries().build()
    private var changes = 0
    private val repo = Repo(db.dao(), Prefs(ctx)) { changes++ }
    private val day = repo.today()

    @After fun close() = db.close()
    private suspend fun add(h: Habit): Habit { repo.saveHabit(h); return db.dao().habits().last() }
    private suspend fun entry(h: Habit) = db.dao().entry(h.id, day)
    private fun pass(min: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMinutes(min))

    @Test fun `editing a habit keeps its history`() = runBlocking {
        val h = add(Habit(name = "Walk", createdDay = day)); repo.complete(h)
        repo.saveHabit(h.copy(name = "Long walk"))
        assertEquals(Status.FULL, entry(h)?.status); assertEquals("Long walk", db.dao().habit(h.id)?.name)
    }
    @Test fun `count goes partial then done then back`() = runBlocking {
        val h = add(Habit(name = "Read", type = HabitType.COUNT, target = 10, createdDay = day))
        repo.setCount(h, 4); assertEquals(Status.PARTIAL, entry(h)?.status)
        repo.setCount(h, 12); assertEquals(Status.FULL, entry(h)?.status); assertEquals(12, entry(h)?.amount)
        repo.reopen(h); assertNull(entry(h))
    }
    @Test fun `timer pauses, resumes, completes and keeps counting`() = runBlocking {
        val h = add(Habit(name = "Meditate", type = HabitType.TIMED, target = 30, createdDay = day))
        repo.startTimer(h); pass(10); repo.stopTimer()
        assertEquals(Status.PARTIAL, entry(h)?.status); assertEquals(600, entry(h)?.amount)
        pass(60) // paused time must not count
        repo.startTimer(h); pass(20); assertTrue(repo.bankTimer()); assertFalse(repo.bankTimer())
        assertEquals(Status.FULL, entry(h)?.status)
        pass(5); repo.stopTimer(); assertEquals(35 * 60, entry(h)?.amount); assertNull(repo.prefs.timer.value)
    }
    @Test fun `ticking off mid-session stops the timer and keeps minutes`() = runBlocking {
        val h = add(Habit(name = "Meditate", type = HabitType.TIMED, target = 30, createdDay = day))
        repo.startTimer(h); pass(8); repo.complete(h)
        assertNull(repo.prefs.timer.value); assertEquals(Entry(h.id, day, Status.FULL, 480), entry(h))
        repo.reopen(h); assertEquals(Status.PARTIAL, entry(h)?.status)
    }
    @Test fun `backup round trip, and a bad file changes nothing`() = runBlocking {
        val h = add(Habit(name = "Walk \"daily\"", tiny = "5 min", pushStart = 420, createdDay = day - 3))
        repo.complete(h, day = day - 1); repo.skip(h, "Too tired")
        val b = repo.backup()
        for (bad in listOf("", "{}", "[1]", b.toJson().replace("\"SKIPPED\"", "\"NOPE\""), b.toJson().replace("\"habitId\": ${h.id}", "\"habitId\": 99")))
            assertTrue(bad, runCatching { parseBackup(bad) }.isFailure)
        repo.deleteHabit(h.id); assertTrue(db.dao().entries().isEmpty())
        repo.restore(parseBackup(b.toJson())); assertEquals(b, repo.backup())
    }
    @Test fun `yesterday needs a reason once, today's answer calms the alarm`() = runBlocking {
        val h = add(Habit(name = "Walk", createdDay = day - 1)); add(Habit(name = "New", createdDay = day))
        suspend fun open() = unexplained(db.dao().habits(), db.dao().entries().index(), day).map { it.name }
        assertEquals(listOf("Walk"), open())
        repo.prefs.ringsIgnored = 4
        repo.skip(h, "Forgot", day - 1); assertTrue(open().isEmpty()); assertNull(entry(h)); assertEquals(4, repo.prefs.ringsIgnored)
        repo.skip(h, "Too tired"); assertEquals(0, repo.prefs.ringsIgnored)
    }
    @Test fun `a backup from the first version still opens`() = runBlocking {
        val old = repo.backup().toJson().replace(Regex(",?\\s*\"stronger\": true"), "")
        assertFalse(old.contains("stronger")); assertTrue(parseBackup(old).settings.stronger)
    }
    @Test fun `comeback after two missed days, history kept`() {
        val h = Habit(1, "Walk", createdDay = 100)
        fun m(vararg d: Long) = d.associateWith { Entry(1, it, Status.FULL) }
        assertFalse(inComeback(h, m(108), 110)); assertTrue(inComeback(h, m(107), 110)); assertEquals(2, missedInARow(h, m(107), 110))
        assertFalse(inComeback(h, m(107, 110), 110)); assertFalse(inComeback(h.copy(createdDay = 110), m(), 110))
        assertTrue(inComeback(h, m(107) + (108L to Entry(1, 108, Status.SKIPPED)) + (109L to Entry(1, 109, Status.SKIPPED)), 110))
    }
    @Test fun `week summary counts only days that existed`() {
        val mon = LocalDate.of(2026, 12, 28); val d = mon.toEpochDay()
        val hs = listOf(Habit(1, "A", HabitType.TIMED, 30, createdDay = 0), Habit(2, "B", createdDay = d + 1))
        val w = weekSummary(mon, mon.plusDays(2), hs, listOf(Entry(1, d, Status.FULL, 1800), Entry(2, d + 1, Status.TINY), Entry(2, d + 2, Status.SKIPPED, 0, "Forgot"), Entry(1, d - 1, Status.FULL, 999)))
        assertEquals(5, w.possible); assertEquals(2, w.shownUp); assertEquals(30, w.minutes); assertEquals("Forgot", w.topReason)
    }
}
