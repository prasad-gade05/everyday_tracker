# Everyday Tracker

3-in-1 offline Android tracker: habits, mood, sleep. Local storage only — no accounts, no internet, no ads.

## Sources

- Habits — recreated from Habit-Tracker (`D:\AI_SLOP\Habit-Tracker`): goals, streaks, soft-delete trash, analytics, per-habit reminders.
- Mood — recreated from pixy-mood-tracker-app (`D:\AI_SLOP\pixy-mood-tracker-app`): check-in flow, emotions/tags/people model, pixel calendar. Sleep quality auto-derived from sleep tracker.
- Sleep — recreated from plees-tracker (`D:\AI_SLOP\plees-tracker`): start/stop tracking, ~0% battery drain idle foreground service, delete-any-entry.

## Features

**Habits**: create/edit, color, specific weekdays, temporary habits, pause/resume, per-habit reminders, soft-delete (trash), permanent delete, goals with linked habits, streaks, completion rate, calendar, analytics (trend, weekly rhythm, matrix, heatmap, pairings, Pearson correlation).

**Mood**: rating (always on), emotions, tags, people, note, menstruation (once/day), daily reminder, draft recovery, calendar, stats, day view, entry summary, mood color scales.

**Sleep**: start/stop tracking, idle foreground service (~0% battery), persisted start survives reboot, delete any entry (swipe with Undo + edit screen), manual add, edit, stats (7/14/30/365/all), graphs.

**Reminders**: mood evening reflection, sleep bedtime/wake-up, per-habit. AlarmManager, rescheduled on boot.

**Backup**: JSON export/import of all data + settings. Imports unified, Habit-Tracker, and Pixy formats.

**Local only**: Room SQLite + DataStore + SharedPreferences. No internet permission.

## Tech

Kotlin, Jetpack Compose, Material 3, Room, DataStore, Coroutines.
