package com.siduri.app

import android.app.Application
import com.siduri.app.reminders.Scheduler
import kotlin.concurrent.thread

class SiduriApp : Application() {
    companion object {
        lateinit var instance: SiduriApp
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // keep the last crash so About can show it (the user has no logcat)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            com.siduri.app.widget.WidgetErrors.record(this, "crash (${t.name})", e)
            prev?.uncaughtException(t, e)
        }
        com.siduri.app.prayer.Tehillim.init(this)
        // reads settings from disk, so keep it off the main thread
        thread(name = "channels") { runCatching { Scheduler.ensureChannel(this) } }
    }
}
