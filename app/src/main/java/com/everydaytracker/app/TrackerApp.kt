package com.everydaytracker.app

import android.app.Application
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.reminders.NotificationChannels
import com.everydaytracker.app.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TrackerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppStore.init(this)
        NotificationChannels.ensure(this)
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                AppStore.get().seedDefaultsIfEmpty()
                ReminderScheduler.rescheduleAll(this@TrackerApp)
            }
        }
    }
}
