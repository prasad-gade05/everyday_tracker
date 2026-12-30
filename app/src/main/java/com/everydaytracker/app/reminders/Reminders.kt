package com.everydaytracker.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.everydaytracker.app.MainActivity
import com.everydaytracker.app.R
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.data.HabitEntity
import com.everydaytracker.app.habits.isActiveOn
import com.everydaytracker.app.habits.toDateStr
import com.everydaytracker.app.habits.todayLocal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderTypes {
    const val HABIT = "habit"
    const val MOOD = "mood"
    const val SLEEP_BEDTIME = "sleep_bedtime"
    const val SLEEP_WAKEUP = "sleep_wakeup"
}

object NotificationChannels {
    const val TRACKING = "tracking"
    const val HABIT = "habit_reminders"
    const val MOOD = "mood_reminder"
    const val SLEEP = "sleep_reminders"

    fun ensure(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(TRACKING, "Sleep tracking", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Shows while sleep tracking is running" }
        )
        nm.createNotificationChannel(
            NotificationChannel(HABIT, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Gentle nudges for habits you set a time for" }
        )
        nm.createNotificationChannel(
            NotificationChannel(MOOD, "Mood check-in", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Daily evening reflection reminder" }
        )
        nm.createNotificationChannel(
            NotificationChannel(SLEEP, "Sleep reminders", NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null); description = "Bedtime and wake-up reminders" }
        )
    }

    fun post(context: Context, channelId: String, id: Int, title: String, text: String, tab: String, silent: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("tab", tab)
        }
        val pi = PendingIntent.getActivity(
            context, id * 31 + 7, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_bell)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(if (channelId == SLEEP) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        if (silent) builder.setSilent(true)
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (e: SecurityException) {
            // Permission revoked between check and post; reminder simply doesn't show.
        }
    }
}

/**
 * Self-chaining one-shot alarms (setAndAllowWhileIdle). No exact-alarm permission,
 * no polling, no wakelocks — the receiver re-arms tomorrow's alarm when it fires.
 */
object ReminderScheduler {
    private const val EXTRA_TYPE = "reminder_type"
    private const val EXTRA_HABIT_ID = "habit_id"
    private const val REQ_MOOD = 200
    private const val REQ_BEDTIME = 100 // Plees request codes
    private const val REQ_WAKEUP = 101

    private fun habitRequestCode(habitId: String): Int = 1000 + (habitId.hashCode() and 0x3FFFFF)

    private fun parseTime(hhmm: String): LocalTime? = try {
        val parts = hhmm.split(":")
        LocalTime.of(parts[0].toInt(), parts[1].toInt())
    } catch (e: Exception) {
        null
    }

    private fun nextTriggerMs(hhmm: String): Long? {
        val time = parseTime(hhmm) ?: return null
        var dt = LocalDateTime.of(todayLocal(), time)
        if (!dt.isAfter(LocalDateTime.now())) dt = dt.plusDays(1)
        return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun schedule(context: Context, requestCode: Int, triggerMs: Long, type: String, habitId: String? = null) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TYPE, type)
            if (habitId != null) putExtra(EXTRA_HABIT_ID, habitId)
        }
        val pi = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = context.getSystemService(AlarmManager::class.java)
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        } catch (e: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    private fun cancel(context: Context, requestCode: Int, type: String, habitId: String? = null) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TYPE, type)
            if (habitId != null) putExtra(EXTRA_HABIT_ID, habitId)
        }
        val pi = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pi)
        pi.cancel()
    }

    // ------------------------------------------------------------ habits

    fun rescheduleHabit(context: Context, habit: HabitEntity) {
        val code = habitRequestCode(habit.id)
        val time = habit.reminderTime
        if (habit.isDeleted || time.isNullOrBlank()) {
            cancel(context, code, ReminderTypes.HABIT, habit.id)
            return
        }
        val trigger = nextTriggerMs(time) ?: return
        schedule(context, code, trigger, ReminderTypes.HABIT, habit.id)
    }

    fun cancelHabit(context: Context, habitId: String) =
        cancel(context, habitRequestCode(habitId), ReminderTypes.HABIT, habitId)

    // ------------------------------------------------------------ mood

    fun scheduleMoodReminder(context: Context, time: String) {
        val trigger = nextTriggerMs(time) ?: return
        schedule(context, REQ_MOOD, trigger, ReminderTypes.MOOD)
    }

    fun cancelMoodReminder(context: Context) = cancel(context, REQ_MOOD, ReminderTypes.MOOD)

    suspend fun rescheduleMoodReminderFromSettings(context: Context) {
        val s = AppStore.get().settings.first()
        if (s.moodReminderEnabled) scheduleMoodReminder(context, s.moodReminderTime) else cancelMoodReminder(context)
    }

    /** Fire-and-forget variant used by store mutations. */
    fun rescheduleMoodReminder(context: Context) {
        CoroutineScope(Dispatchers.IO).launch { rescheduleMoodReminderFromSettings(context) }
    }

    // ------------------------------------------------------------ sleep

    fun scheduleSleepReminders(context: Context, bedtime: String, wakeup: String) {
        nextTriggerMs(bedtime)?.let { schedule(context, REQ_BEDTIME, it, ReminderTypes.SLEEP_BEDTIME) }
        nextTriggerMs(wakeup)?.let { schedule(context, REQ_WAKEUP, it, ReminderTypes.SLEEP_WAKEUP) }
    }

    fun cancelSleepReminders(context: Context) {
        cancel(context, REQ_BEDTIME, ReminderTypes.SLEEP_BEDTIME)
        cancel(context, REQ_WAKEUP, ReminderTypes.SLEEP_WAKEUP)
    }

    suspend fun rescheduleSleepRemindersFromSettings(context: Context) {
        val s = AppStore.get().settings.first()
        if (s.sleepRemindersEnabled) scheduleSleepReminders(context, s.bedtime, s.wakeupTime)
        else cancelSleepReminders(context)
    }

    fun cancelAll(context: Context) {
        cancelMoodReminder(context)
        cancelSleepReminders(context)
    }

    /** Re-arm everything (boot, package replaced, app start). */
    suspend fun rescheduleAll(context: Context) {
        val store = AppStore.get()
        val s = store.settings.first()
        if (s.moodReminderEnabled) scheduleMoodReminder(context, s.moodReminderTime) else cancelMoodReminder(context)
        if (s.sleepRemindersEnabled) scheduleSleepReminders(context, s.bedtime, s.wakeupTime) else cancelSleepReminders(context)
        store.db.habitDao().getAll().forEach { rescheduleHabit(context, it) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra("reminder_type") ?: return
        val habitId = intent.getStringExtra("habit_id")
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = AppStore.get()
                when (type) {
                    ReminderTypes.HABIT -> {
                        if (habitId != null) {
                            val habit = store.db.habitDao().getById(habitId)
                            if (habit != null && !habit.isDeleted && !habit.reminderTime.isNullOrBlank()) {
                                val today = todayLocal()
                                val completedToday = store.db.completionDao().countFor(habitId, today.toDateStr()) > 0
                                if (isActiveOn(habit, today) && !completedToday) {
                                    NotificationChannels.post(
                                        context, NotificationChannels.HABIT,
                                        habitId.hashCode() and 0xFFFF,
                                        habit.name,
                                        "You planned to do this at ${habit.reminderTime}. A small step counts.",
                                        "habits"
                                    )
                                }
                                ReminderScheduler.rescheduleHabit(context, habit)
                            }
                        }
                    }
                    ReminderTypes.MOOD -> {
                        val s = store.settings.first()
                        if (s.moodReminderEnabled) {
                            val todayStr = todayLocal().toDateStr()
                            val loggedToday = store.db.moodDao().getItems().any { it.date == todayStr }
                            if (!loggedToday) {
                                NotificationChannels.post(
                                    context, NotificationChannels.MOOD, 2001,
                                    "Evening reflection",
                                    "How was your day? A quick check-in takes a moment.",
                                    "mood"
                                )
                            }
                            ReminderScheduler.scheduleMoodReminder(context, s.moodReminderTime)
                        }
                    }
                    ReminderTypes.SLEEP_BEDTIME -> {
                        val s = store.settings.first()
                        if (s.sleepRemindersEnabled) {
                            NotificationChannels.post(
                                context, NotificationChannels.SLEEP, 1001,
                                "Bedtime Reminder",
                                "It's time to go to bed. Remember to start tracking your sleep!",
                                "sleep"
                            )
                            ReminderScheduler.scheduleSleepReminders(context, s.bedtime, s.wakeupTime)
                        }
                    }
                    ReminderTypes.SLEEP_WAKEUP -> {
                        val s = store.settings.first()
                        if (s.sleepRemindersEnabled) {
                            NotificationChannels.post(
                                context, NotificationChannels.SLEEP, 1002,
                                "Wake Up Reminder",
                                "Good morning! Don't forget to stop tracking if you haven't already.",
                                "sleep"
                            )
                            ReminderScheduler.scheduleSleepReminders(context, s.bedtime, s.wakeupTime)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppStore.init(context)
                ReminderScheduler.rescheduleAll(context)
                // If sleep was being tracked across a reboot, re-assert the FGS (Plees resumes from prefs on next open).
                if (AppStore.get().sleepStartMs.value > 0) {
                    com.everydaytracker.app.sleep.SleepServiceController.start(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
