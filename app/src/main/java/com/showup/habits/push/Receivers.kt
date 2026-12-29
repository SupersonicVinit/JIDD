package com.showup.habits.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.showup.habits.app
import kotlinx.coroutines.launch

private fun BroadcastReceiver.syncAsync(context: Context) {
    val pending = goAsync()
    context.app.scope.launch {
        try { Push.sync(context.applicationContext) } finally { pending.finish() }
    }
}

/** Fires at the time the last plan asked for. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getBooleanExtra(TEST, false)) {
            ContextCompat.startForegroundService(context, RingService.intent(context, RingService.TEST_ID))
        } else syncAsync(context)
    }

    companion object { const val TEST = "test" }
}

/** Android forgets alarms on restart and update, and a clock change makes them wrong. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> syncAsync(context)
        }
    }
}
