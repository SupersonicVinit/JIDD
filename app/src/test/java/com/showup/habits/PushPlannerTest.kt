package com.showup.habits

import com.showup.habits.data.*
import com.showup.habits.push.planPush
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class PushPlannerTest {
    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 29, h, m)
    private val walk = Habit(1, "Walk", createdDay = 0)
    private val read = Habit(2, "Read", HabitType.COUNT, 10, "pages", createdDay = 0)
    private val s = Settings() // reminders 18:00, alarm 18:30, every 10 min, quiet from 22:30
    private fun e(id: Long, st: Status) = mapOf(id to Entry(id, 0, st))

    @Test fun `before push time nothing happens and it wakes for the reminder`() {
        val p = planPush(at(9), listOf(walk), emptyMap(), s)
        assertTrue(p.remind.isEmpty()); assertNull(p.ring); assertEquals(at(18), p.wakeAt); assertFalse(p.wakeRings)
    }
    @Test fun `reminder comes first and the next wake is the alarm`() {
        val p = planPush(at(18), listOf(walk), emptyMap(), s)
        assertEquals(listOf(walk), p.remind); assertNull(p.ring); assertEquals(at(18, 30), p.wakeAt); assertTrue(p.wakeRings)
    }
    @Test fun `alarm rings and returns`() {
        val p = planPush(at(18, 30), listOf(walk), emptyMap(), s)
        assertEquals(walk, p.ring); assertEquals(at(18, 40), p.wakeAt)
        val q = planPush(at(18, 35), listOf(walk), emptyMap(), s, lastRing = at(18, 30), lastRungHabit = 1)
        assertNull(q.ring); assertEquals(at(18, 40), q.wakeAt)
        assertEquals(walk, planPush(at(18, 40), listOf(walk), emptyMap(), s, lastRing = at(18, 30), lastRungHabit = 1).ring)
    }
    @Test fun `settled habits are left alone but partial ones are not`() {
        for (st in listOf(Status.FULL, Status.TINY, Status.SKIPPED)) {
            val p = planPush(at(19), listOf(walk), e(1, st), s)
            assertTrue(p.remind.isEmpty()); assertNull(p.ring); assertEquals(30, p.wakeAt.dayOfMonth)
        }
        assertEquals(walk, planPush(at(19), listOf(walk), e(1, Status.PARTIAL), s).ring)
    }
    @Test fun `several habits take turns, one at a time`() {
        val hs = listOf(walk, read)
        assertEquals(walk, planPush(at(18, 30), hs, emptyMap(), s).ring)
        assertEquals(read, planPush(at(18, 40), hs, emptyMap(), s, lastRing = at(18, 30), lastRungHabit = 1).ring)
        assertEquals(walk, planPush(at(18, 50), hs, emptyMap(), s, lastRing = at(18, 40), lastRungHabit = 2).ring)
    }
    @Test fun `quiet time stops alarms`() {
        assertNull(planPush(at(22, 30), listOf(walk), emptyMap(), s).ring)
        val p = planPush(at(22, 25), listOf(walk), emptyMap(), s)
        assertEquals(walk, p.ring); assertEquals(30, p.wakeAt.dayOfMonth); assertFalse(p.wakeRings)
    }
    @Test fun `a habit deliberately set late still rings`() =
        assertEquals(walk, planPush(at(23, 30), listOf(walk.copy(pushStart = 23 * 60)), emptyMap(), s).ring?.copy(pushStart = null))
    @Test fun `saying I am starting holds only that habit`() {
        val hold = mapOf(1L to at(19, 30))
        val p = planPush(at(18, 40), listOf(walk), emptyMap(), s, hold)
        assertNull(p.ring); assertEquals(at(19, 30), p.wakeAt); assertTrue(p.wakeRings)
        assertEquals(walk, planPush(at(19, 30), listOf(walk), emptyMap(), s, hold, at(18, 30), 1).ring)
        assertEquals(read, planPush(at(18, 40), listOf(walk, read), emptyMap(), s, hold).ring)
    }
    @Test fun `no alarm during a session`() {
        val p = planPush(at(19), listOf(walk, read), emptyMap(), s, timerRunning = true)
        assertNull(p.ring); assertFalse(p.wakeRings)
    }
    @Test fun `clock moved back does not silence alarms`() =
        assertEquals(walk, planPush(at(19), listOf(walk), emptyMap(), s, lastRing = at(23), lastRungHabit = 1).ring)
    @Test fun `ignored alarms come sooner, and can be switched off`() {
        assertEquals(at(18, 55), planPush(at(18, 50), listOf(walk), emptyMap(), s, lastRing = at(18, 40), lastRungHabit = 1, ignored = 2).wakeAt)
        assertEquals(walk, planPush(at(18, 55), listOf(walk), emptyMap(), s, lastRing = at(18, 50), lastRungHabit = 1, ignored = 3).ring)
        val calm = s.copy(stronger = false)
        assertNull(planPush(at(18, 55), listOf(walk), emptyMap(), calm, lastRing = at(18, 50), lastRungHabit = 1, ignored = 3).ring)
        assertEquals(listOf(0, 0, 1, 2, 2), listOf(0, 2, 3, 6, 40).map(s::level)); assertEquals(0, calm.level(40))
        assertEquals(5, s.copy(repeatEvery = 5).interval(9)); assertEquals(15, s.copy(repeatEvery = 30).interval(3))
    }
    @Test fun `asks about yesterday in the morning, not at midnight`() {
        val p = planPush(at(0, 1), listOf(walk), emptyMap(), s, askYesterday = true)
        assertFalse(p.ask); assertEquals(at(8), p.wakeAt); assertFalse(p.wakeRings)
        assertTrue(planPush(at(8), listOf(walk), emptyMap(), s, askYesterday = true).ask)
        assertFalse(planPush(at(9), listOf(walk), emptyMap(), s).ask)
    }
    @Test fun `next wake is always in the future`() {
        for (m in 0 until 1440 step 7) for (last in listOf(null, at(0).plusMinutes(maxOf(0, m - 3L)), at(12))) {
            val now = at(0).plusMinutes(m.toLong())
            assertTrue(planPush(now, listOf(walk, read.copy(pushStart = 1430)), emptyMap(), s, lastRing = last).wakeAt > now)
        }
    }
}
