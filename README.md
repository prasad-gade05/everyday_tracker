# Everyday Tracker

A 3-in-1 offline Android tracker: habits, mood, and sleep. Local storage only — no accounts, no internet, no ads.

## Built from

- **Habits** — feature set recreated from [Habit-Tracker](D:\AI_SLOP\Habit-Tracker): goals, streaks, soft-delete trash, analytics, per-habit reminders.
- **Mood** — daily check-in flow, emotions/tags/people model, pixel calendar recreated from [pixy-mood-tracker-app](D:\AI_SLOP\pixy-mood-tracker-app). Sleep quality is derived from the sleep tracker (no sleep question in the logger).
- **Sleep** — manual start/stop tracking with ~0% background drain recreated from [plees-tracker](D:\AI_SLOP\plees-tracker). Added delete-any-entry and manual add.

## Features

- **Habits**: create/edit, color, specific weekdays, temporary habits, pause/resume, per-habit reminders, soft-delete (trash), permanent delete, goals with linked habits, streaks, completion rate, calendar, analytics (trend, weekly rhythm, matrix, heatmap, pairings, Pearson correlation).
- **Mood**: rating (always on), emotions (basic + advanced), tags, people, note, menstruation (once/day), daily reminder, draft recovery, calendar, stats, day view, entry summary, mood color scales, sleep quality auto-derived from tracker.
- **Sleep**: start/stop tracking, idle foreground service (~0% battery), persisted start survives reboot, delete any entry (swipe with Undo + edit screen), manual add, edit, stats (7/14/30/365/all), graphs.
- **Reminders**: mood evening reflection, sleep bedtime/wake-up, per-habit. AlarmManager, rescheduled on boot.
- **Backup**: JSON export/import (all data + settings). Imports unified, Habit-Tracker, and Pixy formats.
- **Local only**: Room SQLite + DataStore + SharedPreferences. No internet permission.

## Tech

Kotlin, Jetpack Compose, Material 3, Room, DataStore, Coroutines.
