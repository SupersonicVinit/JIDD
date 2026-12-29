package com.showup.habits.push

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.showup.habits.MainActivity
import com.showup.habits.R
import com.showup.habits.RingActivity
import com.showup.habits.app
import com.showup.habits.data.Entry
import com.showup.habits.data.Habit

object Notifs {
    const val REMINDER_ID = 1
    const val RING_ID = 2
    const val TIMER_ID = 3
    const val DONE_ID = 4
    const val YESTERDAY_ID = 5
    private const val REMINDER = "reminder"
    private const val RING = "ring"
    private const val TIMER = "timer"
    private const val DONE = "timer_done"

    fun createChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(REMINDER, "Reminders", NotificationManager.IMPORTANCE_HIGH))
        // The service plays the alarm sound itself, so the channel stays silent.
        nm.createNotificationChannel(NotificationChannel(RING, "Full-screen alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(TIMER, "Running session", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(DONE, "Session complete", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun canPost(c: Context) = android.os.Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(c: Context) = PendingIntent.getActivity(
        c, 10, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun post(c: Context, id: Int, n: Notification) {
        if (canPost(c)) @Suppress("MissingPermission") NotificationManagerCompat.from(c).notify(id, n)
    }

    /** Stays until every listed habit is done or skipped. */
    fun reminder(c: Context, habits: List<Habit>, entries: Map<Long, Entry>) {
        if (habits.isEmpty()) return NotificationManagerCompat.from(c).cancel(REMINDER_ID)
        val title = if (habits.size == 1) "Still to do: ${habits[0].name}" else "${habits.size} habits still to do"
        val text = habits.joinToString(", ") { it.name }
        post(c, REMINDER_ID, NotificationCompat.Builder(c, REMINDER)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(title)
            .setContentText(if (habits.size == 1) "Tap to do it now" else text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (habits.size == 1) "Tap to do it now" else text))
            .setContentIntent(openApp(c)).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).build())
    }

    fun yesterday(c: Context, habits: List<Habit>) = post(c, YESTERDAY_ID, NotificationCompat.Builder(c, REMINDER)
        .setSmallIcon(R.drawable.ic_stat).setContentTitle("What got in the way yesterday?")
        .setContentText("You missed " + habits.joinToString(", ") { it.name })
        .setContentIntent(openApp(c)).setAutoCancel(true).build())

    fun clearYesterday(c: Context) = NotificationManagerCompat.from(c).cancel(YESTERDAY_ID)

    fun ring(c: Context, habit: Habit?, habitId: Long): Notification {
        val open = PendingIntent.getActivity(c, 20, RingActivity.intent(c, habitId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(c, RING)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(habit?.let { if (Push.isFollowUp(c.app.prefs, it.id)) "Did you finish: ${it.name}?" else "Time for: ${it.name}" } ?: "Time for your habit")
            .setContentText("Tap to start, or say why not today")
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(open, true).setContentIntent(open).setOngoing(true).build()
    }

    fun ringWithoutService(c: Context, habit: Habit) = post(c, RING_ID, ring(c, habit, habit.id))

    fun timer(c: Context, habit: Habit?, startedWallClock: Long): Notification {
        val stop = PendingIntent.getService(c, 30, TimerService.stopIntent(c), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(c, TIMER)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(habit?.name ?: "Session running")
            .setContentText(habit?.let { "Goal: ${it.target} min" })
            .setWhen(startedWallClock).setUsesChronometer(true).setShowWhen(true)
            .setContentIntent(openApp(c)).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(0, "Stop", stop).build()
    }

    fun timerDone(c: Context, habit: Habit) = post(c, DONE_ID, NotificationCompat.Builder(c, DONE)
        .setSmallIcon(R.drawable.ic_stat).setContentTitle("${habit.name}: ${habit.target} minutes done")
        .setContentText("Marked as done. The timer keeps counting until you stop it.")
        .setContentIntent(openApp(c)).setAutoCancel(true).build())
}
