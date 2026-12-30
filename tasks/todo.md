# Everyday Tracker - Implementation Plan

## Completed (commits)

- [x] 1-14. Step-wise git commits (project skeleton → data → logic → UI → settings)

## Performance Fix (in progress)

### Root causes identified

1. **SleepHomeScreen infinite loop** (`SleepScreens.kt:126-133`): `LaunchedEffect` updates `nowMs` every second → entire screen recomposes every second while tracking
2. **Monolithic screens**: Every screen collects all flows at top-level `collectAsStateWithLifecycle` → any data change recomposes entire screen including unrelated sections
3. **No sub-composition**: Screens are single large composables with no decomposition into smaller scoped components

### Fixes to apply

- [ ] Extract `TrackingTimer` separate composable in SleepHomeScreen (own state, no parent recomposition)
- [ ] Decompose HabitsOverviewScreen into sub-composables (calendar, habit list, stats) each collecting only needed flows
- [ ] Decompose MoodCalendarScreen, MoodStatsScreen, SleepHomeScreen similarly
- [ ] Add `.distinctUntilChanged()` to flows where data identity doesn't change
- [ ] Verify build + deploy to Moto G60
