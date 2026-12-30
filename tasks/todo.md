# Everyday Tracker - Implementation Plan

## Completed

- [x] 1. **FAB purple color** — Added `primaryContainer`/`onPrimaryContainer` to both light and dark schemes in `AppRoot.kt` (FAB now green, not purple)
- [x] 2. **Scientific sleep calculation** — Replaced `deriveSleepQuality` in `MoodLogic.kt` with NSF-aligned model:
  - Duration adequacy (0–40 pts): 7–9h recommended per National Sleep Foundation
  - Sleep regularity (0–30 pts): vs own median bedtime over prior 13 nights
  - Sleep continuity (0–20 pts): −2 pts per wake
  - Efficiency proxy (0–10 pts): duration reasonableness (true TST/TIB needs latency data we don't capture)
  - Renormalises to 100 when a component is missing
- [x] Build verified (`BUILD SUCCESSFUL`)
- [x] Deployed to Moto G60 — sleep start/stop tracking verified end-to-end

## Feature Verification — All Present

| Domain | Features |
|--------|----------|
| **Habits** | Create/edit, color, specific days, temporary, pause/resume, per-habit reminders, soft delete (trash), permanent delete, goals w/ linked habits, streaks, completion rate, calendar, analytics (trend, rhythm, matrix, heatmap, pairings, Pearson correlation) |
| **Mood** | Rating (always on), emotions (basic+advanced), tags, people, message, menstruation (once/day), Pixy reminder step, sleep derived from tracker (not asked in logger), calendar, stats, day view, entry summary, draft recovery, mood color scales |
| **Sleep** | Start/stop tracking, idle FGS (~0% battery), persisted start (survives reboot), delete any entry (swipe undo + edit screen), manual add, edit, stats (7/14/30/365/all), graphs |
| **Reminders** | Mood evening reflection, sleep bedtime/wake-up, per-habit, AlarmManager.setAndAllowWhileIdle, BootReceiver reschedule, POST_NOTIFICATIONS permission |
| **Export/Import** | JSON backup (all data + settings), imports unified + Habit-Tracker + Pixy formats, replaces all data after validation |
| **Local only** | Room SQLite, DataStore, SharedPreferences — no internet permission, no accounts |
| **Analytics** | Habit, mood, and sleep analytics across all three domains |
