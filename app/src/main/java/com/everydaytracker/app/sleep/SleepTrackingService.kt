package com.everydaytracker.app.sleep

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.everydaytracker.app.R
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.reminders.NotificationChannels

/**
 * Plees' idle foreground service: builds ONE static notification and does nothing else.
 * No ticks, no wakelock, no sensors — the CPU sleeps normally, hence ~0% battery drain.
 * The start timestamp in SharedPreferences is the source of truth, not this service.
 */
class SleepTrackingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val startMs = AppStore.get().sleepSession.getStartMs()
        val text = if (startMs > 0) "Sleeping since ${formatTimestamp(startMs)}" else "Sleep tracking"
        val notification = NotificationCompat.Builder(this, NotificationChannels.TRACKING)
            .setSmallIcon(R.drawable.ic_stat_moon)
            .setContentTitle("Sleeping since ${formatTimeOfDay(startMs.takeIf { it > 0 } ?: System.currentTimeMillis())}")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
        return START_STICKY
    }
}

object SleepServiceController {
    fun start(context: Context) {
        try {
            context.startForegroundService(Intent(context, SleepTrackingService::class.java))
        } catch (e: Exception) {
            // Android 12+ background-start restrictions / OEM quirks: tracking still
            // persists via SharedPreferences, so a failed FGS start is non-fatal.
        }
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, SleepTrackingService::class.java))
    }
}
