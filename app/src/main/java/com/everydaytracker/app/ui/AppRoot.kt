package com.everydaytracker.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.ui.habits.GoalEditScreen
import com.everydaytracker.app.ui.habits.GoalsScreen
import com.everydaytracker.app.ui.habits.HabitAnalyticsScreen
import com.everydaytracker.app.ui.habits.HabitEditScreen
import com.everydaytracker.app.ui.habits.HabitsOverviewScreen
import com.everydaytracker.app.ui.mood.EntrySummaryScreen
import com.everydaytracker.app.ui.mood.MoodCalendarScreen
import com.everydaytracker.app.ui.mood.MoodDayScreen
import com.everydaytracker.app.ui.mood.MoodHighlightsAllScreen
import com.everydaytracker.app.ui.mood.MoodLoggerScreen
import com.everydaytracker.app.ui.mood.MoodMonthScreen
import com.everydaytracker.app.ui.mood.MoodRecapsScreen
import com.everydaytracker.app.ui.mood.MoodStatsScreen
import com.everydaytracker.app.ui.mood.MoodYearScreen
import com.everydaytracker.app.ui.settings.LicensesScreen
import com.everydaytracker.app.ui.settings.OnboardingScreen
import com.everydaytracker.app.ui.settings.PeopleManagerScreen
import com.everydaytracker.app.ui.settings.SettingsScreen
import com.everydaytracker.app.ui.settings.SleepPrefsScreen
import com.everydaytracker.app.ui.settings.TagsManagerScreen
import com.everydaytracker.app.ui.settings.TrashScreen
import com.everydaytracker.app.ui.sleep.SleepEditScreen
import com.everydaytracker.app.ui.sleep.SleepGraphsScreen
import com.everydaytracker.app.ui.sleep.SleepHomeScreen
import com.everydaytracker.app.ui.sleep.SleepStatsScreen

private val GreenPrimary = Color(0xFF166534)
private val DarkGreenPrimary = Color(0xFF86EFAC)

private val DarkScheme = darkColorScheme(
    primary = DarkGreenPrimary, onPrimary = Color(0xFF052E16),
    primaryContainer = Color(0xFF14532D), onPrimaryContainer = Color(0xFF86EFAC),
    background = Color(0xFF0B0D10), surface = Color(0xFF12161B),
    surfaceContainerLow = Color(0xFF161B21), surfaceContainer = Color(0xFF1B2129),
    surfaceContainerHigh = Color(0xFF222A34)
)

private val LightScheme = lightColorScheme(
    primary = GreenPrimary, onPrimary = Color.White,
    primaryContainer = Color(0xFF86EFAC), onPrimaryContainer = Color(0xFF00331A),
    background = Color(0xFFF7F8F7), surface = Color.White,
    surfaceContainerLow = Color(0xFFEFF3EF), surfaceContainer = Color(0xFFE7EEE7),
    surfaceContainerHigh = Color(0xFFDCE7DC)
)

@Composable
fun AppRoot(pendingTab: State<String?>) {
    val store = AppStore.get()
    val settings by store.settingsState.collectAsStateWithLifecycle()
    val sysDark = isSystemInDarkTheme()
    val dark = when (settings?.themeMode) {
        "dark" -> true
        "light" -> false
        else -> sysDark
    }
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme) {
        val loadedSettings = settings
        if (loadedSettings == null) {
            // Avoid flashing OnboardingScreen during the brief initial DataStore read.
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {}
            return@MaterialTheme
        }
        if (!loadedSettings.onboardingDone) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                OnboardingScreen(onFinish = {
                    store.scope.launch {
                        store.settingsRepo.update { it.copy(onboardingDone = true) }
                    }
                })
            }
            return@MaterialTheme
        }
        AppNav(pendingTab)
    }
}

@Composable
private fun AppNav(pendingTab: State<String?>) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "habits"
    val isTopLevel = route in listOf("habits", "habits/goals", "habits/analytics", "mood", "sleep", "settings")

    fun navigateTab(dest: String) {
        nav.navigate(dest) {
            popUpTo(nav.graph.findStartDestination().id) {
                inclusive = false
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(pendingTab.value) {
        val tab = pendingTab.value ?: return@LaunchedEffect
        val dest = when (tab) {
            "habits" -> "habits"; "mood" -> "mood"; "sleep" -> "sleep"; "settings" -> "settings"
            else -> null
        }
        if (dest != null) navigateTab(dest)
    }

    Scaffold(
        bottomBar = {
            if (isTopLevel) {
                NavigationBar {
                    NavigationBarItem(
                        selected = route.startsWith("habits"),
                        onClick = { navigateTab("habits") },
                        icon = { Icon(Icons.Filled.CheckCircle, contentDescription = "Habits") },
                        label = { Text("Habits") }
                    )
                    NavigationBarItem(
                        selected = route.startsWith("mood"),
                        onClick = { navigateTab("mood") },
                        icon = { Icon(Icons.Filled.Mood, contentDescription = "Mood") },
                        label = { Text("Mood") }
                    )
                    NavigationBarItem(
                        selected = route.startsWith("sleep"),
                        onClick = { navigateTab("sleep") },
                        icon = { Icon(Icons.Filled.Bedtime, contentDescription = "Sleep") },
                        label = { Text("Sleep") }
                    )
                    NavigationBarItem(
                        selected = route == "settings",
                        onClick = { navigateTab("settings") },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).statusBarsPadding()) {
            NavHost(
                navController = nav,
                startDestination = "habits",
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None }
            ) {
                // Habits
                composable("habits") { HabitsOverviewScreen(nav) }
                composable("habits/goals") { GoalsScreen(nav) }
                composable("habits/analytics") { HabitAnalyticsScreen(nav) }
                composable(
                    "habitEdit?habitId={habitId}",
                    arguments = listOf(navArgument("habitId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry -> HabitEditScreen(nav, entry.arguments?.getString("habitId")) }
                composable(
                    "goalEdit?goalId={goalId}",
                    arguments = listOf(navArgument("goalId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry -> GoalEditScreen(nav, entry.arguments?.getString("goalId")) }

                // Mood
                composable("mood") { MoodCalendarScreen(nav) }
                composable("mood/day/{date}", arguments = listOf(navArgument("date") { type = NavType.StringType })) { entry ->
                    MoodDayScreen(nav, entry.arguments?.getString("date") ?: "")
                }
                composable(
                    "mood/log?date={date}&itemId={itemId}&step={step}",
                    arguments = listOf(
                        navArgument("date") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("itemId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("step") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    MoodLoggerScreen(
                        nav,
                        entry.arguments?.getString("date"),
                        entry.arguments?.getString("itemId"),
                        entry.arguments?.getString("step")
                    )
                }
                composable("mood/summary/{itemId}", arguments = listOf(navArgument("itemId") { type = NavType.StringType })) { entry ->
                    EntrySummaryScreen(nav, entry.arguments?.getString("itemId") ?: "")
                }
                composable("mood/stats") { MoodStatsScreen(nav) }
                composable("mood/stats/highlights") { MoodHighlightsAllScreen(nav) }
                composable("mood/stats/month/{ym}", arguments = listOf(navArgument("ym") { type = NavType.StringType })) { entry ->
                    MoodMonthScreen(nav, entry.arguments?.getString("ym") ?: "")
                }
                composable("mood/stats/year/{year}", arguments = listOf(navArgument("year") { type = NavType.IntType })) { entry ->
                    MoodYearScreen(nav, entry.arguments?.getInt("year") ?: java.time.LocalDate.now().year)
                }
                composable("mood/recaps") { MoodRecapsScreen(nav) }

                // Sleep
                composable("sleep") { SleepHomeScreen(nav) }
                composable("sleep/edit/{sid}", arguments = listOf(navArgument("sid") { type = NavType.IntType })) { entry ->
                    SleepEditScreen(nav, entry.arguments?.getInt("sid") ?: 0)
                }
                composable("sleep/add") { SleepEditScreen(nav, 0) }
                composable("sleep/stats") { SleepStatsScreen(nav) }
                composable("sleep/graphs") { SleepGraphsScreen(nav) }

                // Settings
                composable("settings") { SettingsScreen(nav) }
                composable("settings/tags") { TagsManagerScreen(nav) }
                composable("settings/people") { PeopleManagerScreen(nav) }
                composable("settings/trash") { TrashScreen(nav) }
                composable("settings/sleepPrefs") { SleepPrefsScreen(nav) }
                composable("settings/licenses") { LicensesScreen(nav) }
                composable("onboarding") {
                    BackHandler { nav.popBackStack() }
                    OnboardingScreen(onFinish = { nav.popBackStack() })
                }
            }
        }
    }
}
