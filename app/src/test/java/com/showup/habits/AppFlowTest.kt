package com.showup.habits

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ActivityScenario
import com.showup.habits.data.*
import com.showup.habits.push.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.app
    private val dao get() = app.db.dao()
    private val today = LocalDate.now()

    private fun shot(name: String, activity: android.app.Activity = rule.activity) {
        val dir = System.getProperty("shots") ?: return
        rule.waitForIdle()
        val v = activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        activity.runOnUiThread { v.draw(Canvas(b)) }
        File(dir).mkdirs(); File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun see(text: String) = rule.waitUntil(5000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun entry(id: Long) = runBlocking { dao.entry(id, today.toEpochDay()) }

    private fun seed() = runBlocking {
        val d = today.toEpochDay()
        val hs = listOf(
            Habit(1, "Morning walk", tiny = "5-minute walk", pushStart = 7 * 60, createdDay = d - 40),
            Habit(2, "Meditation", HabitType.TIMED, 30, tiny = "2 minutes", createdDay = d - 40),
            Habit(3, "Read", HabitType.COUNT, 10, "pages", createdDay = d - 40),
            Habit(4, "Badminton or gym", createdDay = d - 40),
        )
        val es = (1..40L).flatMap { b -> hs.mapNotNull { h ->
            val r = (b * 7 + h.id * 5) % 11
            if (h.id == 4L && b <= 3) null
            else if (r < 7) Entry(h.id, d - b, Status.FULL, if (h.id == 2L) 1800 else if (h.id == 3L) 10 else 0)
            else if (r == 7L) Entry(h.id, d - b, Status.TINY)
            else if (r == 8L) Entry(h.id, d - b, Status.SKIPPED, 0, "Work ran over") else null
        } }
        app.repo.restore(Backup(hs, es, Settings()))
    }

    @Test fun `add a habit, check it off, undo it`() {
        see("What do you want to do every day?"); shot("1-empty")
        rule.onNodeWithText("Add your first habit").performClick()
        rule.onNodeWithText("Add habit").assertIsNotEnabled()
        rule.onNodeWithText("Habit").performTextInput("Meditation")
        rule.onNodeWithText("Minutes").performClick()
        rule.onNodeWithText("Minutes a day").performTextInput("30")
        rule.onNodeWithText("Tiny version (optional)").performTextInput("2 minutes")
        shot("2-new")
        rule.onNodeWithText("Add habit").performScrollTo().performClick()
        see("0 of 1 done")
        rule.onNodeWithContentDescription("Mark Meditation done").performClick(); see("All done today")
        rule.onNodeWithContentDescription("Undo Meditation").performClick(); see("0 of 1 done")
        rule.onNodeWithText("Start").performClick(); see("Session running")
        assertTrue(runCatching { rule.waitUntil(5000) { shadowOf(app).nextStartedService?.component?.className?.contains("TimerService") == true } }.isSuccess)
        rule.onNodeWithText("Pause").performClick(); see("Start")
        rule.waitUntil(5000) { app.prefs.timer.value == null }
    }

    @Test fun `every screen with history`() {
        seed(); see("0 of 4 done"); see("Back after 3 days")
        see("What got in the way of Badminton or gym yesterday?"); shot("3-today")
        rule.onNodeWithText("In a rush").performClick()
        rule.waitUntil(5000) { runBlocking { dao.entry(4, today.toEpochDay() - 1) }?.reason == "In a rush" }
        rule.onNodeWithContentDescription("Mark Morning walk done").performClick(); see("1 of 4 done")
        rule.onNodeWithText("Log pages").performClick()
        repeat(4) { rule.onNodeWithText("+1").performClick() }
        rule.onNodeWithText("Save").performClick()
        see("4 of 10 pages")
        rule.onAllNodesWithText("Did tiny version")[0].performClick(); see("Tiny version done"); 
        rule.onAllNodesWithText("Not today")[1].performScrollTo().performClick()
        rule.onNodeWithText("Skip today").assertIsNotEnabled()
        rule.onNodeWithText("Too tired").performClick(); rule.onNodeWithText("Skip today").performClick(); see("Skipped: Too tired")
        shot("4-today-later")
        rule.onNodeWithText("Morning walk").performScrollTo().performClick(); see("showed up in total"); shot("5-detail")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Week").performClick(); see("This week"); shot("6-week")
        rule.onNodeWithContentDescription("Previous week").performClick(); see("minutes invested"); shot("7-last-week")
        rule.onNodeWithText("Settings").performClick(); see("Phone setup"); shot("8-settings")
        rule.onNodeWithText("Save backup").performScrollTo(); shot("9-settings-end")
        assertEquals("Too tired", entry(4)?.reason)
    }

    @Test fun `alarm goes reminder, ring, done`() {
        seed(); shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val am = shadowOf(app.getSystemService(AlarmManager::class.java))
        runBlocking {
            for (id in 2..4L) app.repo.complete(dao.habit(id)!!)
            Push.sync(app, today.atTime(6, 0)); assertNull(nm.getNotification(Notifs.REMINDER_ID))
            Push.sync(app, today.atTime(7, 0)); assertNotNull(nm.getNotification(Notifs.REMINDER_ID))
            val next = am.scheduledAlarms.minOf { it.triggerAtMs }
            assertEquals(today.atTime(7, 30).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), next)
            app.prefs.lastRing = 0
            while (shadowOf(app).nextStartedService != null) Unit
            Push.sync(app, today.atTime(7, 30))
        }
        val i = shadowOf(app).nextStartedService
        assertTrue(i.component!!.className.endsWith("RingService"))
        val service = org.robolectric.Robolectric.buildService(RingService::class.java, i).create().startCommand(0, 1)
        assertEquals(1L, RingService.ringing.value)
        assertNotNull(shadowOf(service.get()).lastForegroundNotification.fullScreenIntent)
        ActivityScenario.launch<RingActivity>(RingActivity.intent(app, 1)).use { sc ->
            see("Time for"); see("Morning walk"); see("Already done")
            sc.onActivity { shot("a-ring", it) }
            rule.onNodeWithText("Already done").performClick()
            rule.waitUntil(5000) { entry(1)?.status == Status.FULL }
        }
        service.destroy(); assertNull(RingService.ringing.value)
        assertEquals(0, app.prefs.ringsIgnored)
        // "I'm starting now" an hour ago: the next alarm asks whether it is done.
        runBlocking { app.repo.reopen(dao.habit(1)!!) }
        app.prefs.hold(1, System.currentTimeMillis() - 1000); app.prefs.ringsIgnored = 7
        ActivityScenario.launch<RingActivity>(RingActivity.intent(app, 1)).use { sc ->
            see("Did you finish?"); see("I need another hour"); see("You've let 6 alarms go by")
            sc.onActivity { shot("b-follow-up", it) }
            rule.onNodeWithText("Yes, it's done").performClick()
            rule.waitUntil(5000) { entry(1)?.status == Status.FULL }
        }
        rule.waitUntil(5000) { nm.getNotification(Notifs.REMINDER_ID) == null }
    }
}
