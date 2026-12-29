package com.showup.habits

import android.app.Application
import android.content.Context
import com.showup.habits.data.Db
import com.showup.habits.data.Prefs
import com.showup.habits.data.Repo
import com.showup.habits.push.Notifs
import com.showup.habits.push.Push
import com.showup.habits.push.TimerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db by lazy { Db.open(this) }
    val prefs by lazy { Prefs(this) }
    val repo by lazy { Repo(db.dao(), prefs) { Push.sync(this) } }

    override fun onCreate() {
        super.onCreate()
        Notifs.createChannels(this)
        scope.launch { prefs.timer.collect { if (it == null) TimerService.end(this@App) } }
    }
}

val Context.app: App get() = applicationContext as App
