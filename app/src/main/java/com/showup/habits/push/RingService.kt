package com.showup.habits.push

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.showup.habits.RingActivity
import com.showup.habits.app
import com.showup.habits.data.settled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Plays the alarm for one habit. Rings for [RING_MILLIS], then the planner brings it back later. */
class RingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(HABIT, 0) ?: 0
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0
        ServiceCompat.startForeground(this, Notifs.RING_ID, Notifs.ring(this, null, id), type)
        if (id == 0L) { finish(); return START_NOT_STICKY }
        if (_ringing.value != null) { _ringing.value = id } else { _ringing.value = id; startNoise(intent!!.getIntExtra(LEVEL, 2)) }
        scope.launch {
            val habit = app.db.dao().habit(id)
            // It may have been completed in the moment between planning and ringing.
            if (id != TEST_ID && (habit == null || app.db.dao().entry(id, app.repo.today()).settled)) { finish(); return@launch }
            NotificationManagerCompat.from(this@RingService).let {
                @Suppress("MissingPermission")
                if (Build.VERSION.SDK_INT < 33 || it.areNotificationsEnabled()) it.notify(Notifs.RING_ID, Notifs.ring(this@RingService, habit, id))
            }
            // With "display over other apps", the alarm also takes over a phone that is in use.
            if (Settings.canDrawOverlays(this@RingService)) startActivity(RingActivity.intent(this@RingService, id))
            delay(RING_MILLIS)
            finish()
        }
        return START_NOT_STICKY
    }

    private fun startNoise(level: Int) {
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "showup:ring").apply { acquire(RING_MILLIS + 5_000) }
        val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val sounds = listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)
            .mapNotNull { RingtoneManager.getActualDefaultRingtoneUri(this, it) ?: RingtoneManager.getDefaultUri(it) }
        for (uri in sounds) {
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(alarm); p.setDataSource(this, uri); p.isLooping = true; p.prepare()
                val volume = VOLUME[level]
                p.setVolume(volume, volume); p.start()
                player = p
                break
            } catch (e: Exception) {
                Log.w("RingService", "Cannot play $uri", e); p.release()
            }
        }
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0), alarm)
    }

    private fun finish() {
        silence()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun silence() {
        player?.run { runCatching { stop() }; release() }; player = null
        getSystemService(Vibrator::class.java)?.cancel()
        wake?.takeIf { it.isHeld }?.release(); wake = null
        _ringing.value = null
    }

    override fun onDestroy() { silence(); scope.cancel(); super.onDestroy() }

    companion object {
        private const val HABIT = "habit"
        private const val LEVEL = "level"
        /** Share of the phone's own alarm volume at each level. */
        private val VOLUME = floatArrayOf(.5f, .75f, 1f)
        const val TEST_ID = -1L
        const val RING_MILLIS = 120_000L
        private val _ringing = MutableStateFlow<Long?>(null)
        /** Habit currently ringing, or null. */
        val ringing: StateFlow<Long?> = _ringing

        fun intent(c: Context, habitId: Long, level: Int = 2) = Intent(c, RingService::class.java).putExtra(HABIT, habitId).putExtra(LEVEL, level)
        fun stop(c: Context) {
            c.stopService(Intent(c, RingService::class.java))
            NotificationManagerCompat.from(c).cancel(Notifs.RING_ID)
        }
    }
}
