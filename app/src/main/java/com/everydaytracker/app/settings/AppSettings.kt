package com.everydaytracker.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

/** Every user-visible preference across the three source apps, in one place. */
data class AppSettings(
    val themeMode: String = "system", // system | light | dark
    val moodScale: String = "rdylgn", // rdylgn | rdyg | rdylgn_old
    /** Enabled optional logger steps: tags, people, menstruation, emotions, message. Rating is locked on. */
    val enabledSteps: Set<String> = setOf("tags", "emotions", "message"),
    val moodReminderEnabled: Boolean = false,
    val moodReminderTime: String = "20:00",
    val sleepRemindersEnabled: Boolean = false,
    val bedtime: String = "22:00",
    val wakeupTime: String = "07:00",
    val calendarLayout: String = "calendar", // calendar | timeline
    val profileName: String = "",
    val onboardingDone: Boolean = false,
    // Plees dashboard prefs
    val sleepDashboardDuration: String = "-7", // -7|-14|-30|-365|0
    val idealSleepHours: Float = 8.0f,
    val sleepStartDelayMin: Int = 0,
    val compactView: Boolean = true,
    val showAverageSleepDurations: Boolean = false,
    val showAverageDailySums: Boolean = true,
    val ignoreEmptyDays: Boolean = true,
    val useMedian: Boolean = false,
    val showAwakeFor: Boolean = false,
    val showRatingInList: Boolean = false
)

class SettingsRepository(context: Context) {
    private val ds = context.applicationContext.dataStore

    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val scale = stringPreferencesKey("mood_scale")
        val steps = stringSetPreferencesKey("enabled_steps")
        val moodReminderEnabled = booleanPreferencesKey("mood_reminder_enabled")
        val moodReminderTime = stringPreferencesKey("mood_reminder_time")
        val sleepRemindersEnabled = booleanPreferencesKey("sleep_reminders_enabled")
        val bedtime = stringPreferencesKey("bedtime")
        val wakeup = stringPreferencesKey("wakeup")
        val layout = stringPreferencesKey("calendar_layout")
        val profileName = stringPreferencesKey("profile_name")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val dashboardDuration = stringPreferencesKey("sleep_dashboard_duration")
        val idealSleep = floatPreferencesKey("ideal_sleep_hours")
        val startDelay = intPreferencesKey("sleep_start_delay_min")
        val compact = booleanPreferencesKey("compact_view")
        val showAvgSleep = booleanPreferencesKey("show_average_sleep_durations")
        val showAvgDaily = booleanPreferencesKey("show_average_daily_sums")
        val ignoreEmpty = booleanPreferencesKey("ignore_empty_days")
        val useMedian = booleanPreferencesKey("use_median")
        val showAwake = booleanPreferencesKey("show_awake_for")
        val showRating = booleanPreferencesKey("show_rating")
    }

    val settings: Flow<AppSettings> = ds.data.map { p ->
        val d = AppSettings()
        AppSettings(
            themeMode = p[Keys.theme] ?: d.themeMode,
            moodScale = p[Keys.scale] ?: d.moodScale,
            enabledSteps = p[Keys.steps]?.takeIf { it.isNotEmpty() } ?: d.enabledSteps,
            moodReminderEnabled = p[Keys.moodReminderEnabled] ?: d.moodReminderEnabled,
            moodReminderTime = p[Keys.moodReminderTime] ?: d.moodReminderTime,
            sleepRemindersEnabled = p[Keys.sleepRemindersEnabled] ?: d.sleepRemindersEnabled,
            bedtime = p[Keys.bedtime] ?: d.bedtime,
            wakeupTime = p[Keys.wakeup] ?: d.wakeupTime,
            calendarLayout = p[Keys.layout] ?: d.calendarLayout,
            profileName = p[Keys.profileName] ?: d.profileName,
            onboardingDone = p[Keys.onboardingDone] ?: d.onboardingDone,
            sleepDashboardDuration = p[Keys.dashboardDuration] ?: d.sleepDashboardDuration,
            idealSleepHours = p[Keys.idealSleep] ?: d.idealSleepHours,
            sleepStartDelayMin = p[Keys.startDelay] ?: d.sleepStartDelayMin,
            compactView = p[Keys.compact] ?: d.compactView,
            showAverageSleepDurations = p[Keys.showAvgSleep] ?: d.showAverageSleepDurations,
            showAverageDailySums = p[Keys.showAvgDaily] ?: d.showAverageDailySums,
            ignoreEmptyDays = p[Keys.ignoreEmpty] ?: d.ignoreEmptyDays,
            useMedian = p[Keys.useMedian] ?: d.useMedian,
            showAwakeFor = p[Keys.showAwake] ?: d.showAwakeFor,
            showRatingInList = p[Keys.showRating] ?: d.showRatingInList
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = settings.first()
        val next = transform(current)
        ds.edit { p ->
            p[Keys.theme] = next.themeMode
            p[Keys.scale] = next.moodScale
            p[Keys.steps] = next.enabledSteps
            p[Keys.moodReminderEnabled] = next.moodReminderEnabled
            p[Keys.moodReminderTime] = next.moodReminderTime
            p[Keys.sleepRemindersEnabled] = next.sleepRemindersEnabled
            p[Keys.bedtime] = next.bedtime
            p[Keys.wakeup] = next.wakeupTime
            p[Keys.layout] = next.calendarLayout
            p[Keys.profileName] = next.profileName
            p[Keys.onboardingDone] = next.onboardingDone
            p[Keys.dashboardDuration] = next.sleepDashboardDuration
            p[Keys.idealSleep] = next.idealSleepHours
            p[Keys.startDelay] = next.sleepStartDelayMin
            p[Keys.compact] = next.compactView
            p[Keys.showAvgSleep] = next.showAverageSleepDurations
            p[Keys.showAvgDaily] = next.showAverageDailySums
            p[Keys.ignoreEmpty] = next.ignoreEmptyDays
            p[Keys.useMedian] = next.useMedian
            p[Keys.showAwake] = next.showAwakeFor
            p[Keys.showRating] = next.showRatingInList
        }
    }

    /** Write the exportable settings subset (used by backup import). */
    suspend fun replaceFromBackup(next: AppSettings) = update { next }
}

/**
 * In-progress sleep start, mirroring Plees: written synchronously (commit) so the
 * tracking state survives process death with no service tick and no wakelock.
 */
class SleepSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("sleep_session", Context.MODE_PRIVATE)

    fun getStartMs(): Long = prefs.getLong(KEY_START, 0L).takeIf { it > 0 } ?: 0L

    fun clearStart() {
        prefs.edit().remove(KEY_START).commit()
    }

    fun setStart(ms: Long) {
        prefs.edit().putLong(KEY_START, ms).commit()
    }

    private companion object {
        const val KEY_START = "start"
    }
}
