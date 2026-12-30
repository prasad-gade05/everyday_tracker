package com.everydaytracker.app.ui.habits

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.data.HabitEntity
import com.everydaytracker.app.habits.HABIT_COLORS
import com.everydaytracker.app.habits.WEEKDAY_ORDER_MON
import com.everydaytracker.app.habits.WEEKDAY_SHORT_SUN
import com.everydaytracker.app.habits.completionRatePercent
import com.everydaytracker.app.habits.currentStreak
import com.everydaytracker.app.habits.dayStats
import com.everydaytracker.app.habits.daysList
import com.everydaytracker.app.habits.fmtLocal
import com.everydaytracker.app.habits.goalStatus
import com.everydaytracker.app.habits.isActiveOn
import com.everydaytracker.app.habits.isCompletedOn
import com.everydaytracker.app.habits.isExpiredOn
import com.everydaytracker.app.habits.isPausedOn
import com.everydaytracker.app.habits.parseLocalDateOrNull
import com.everydaytracker.app.habits.perfectDaysCount
import com.everydaytracker.app.habits.scheduleText
import com.everydaytracker.app.habits.toDateStr
import com.everydaytracker.app.habits.todayLocal
import com.everydaytracker.app.ui.common.ChipRowOption
import com.everydaytracker.app.ui.common.ColorDot
import com.everydaytracker.app.ui.common.ConfirmDialog
import com.everydaytracker.app.ui.common.EmptyState
import com.everydaytracker.app.ui.common.ScreenTopBar
import com.everydaytracker.app.ui.common.SectionHeader
import com.everydaytracker.app.ui.common.StatCard
import com.everydaytracker.app.habits.createdLocalDate
import com.everydaytracker.app.ui.common.TimePickerField
import com.everydaytracker.app.ui.common.ensureNotificationPermission
import com.everydaytracker.app.ui.common.parseHexColor
import com.everydaytracker.app.ui.common.toHexString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

@Composable
fun HabitsSubNav(selected: String, nav: NavController) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(Triple("overview", "Overview", Icons.Filled.Dashboard), Triple("goals", "Goals", Icons.Filled.Flag), Triple("analytics", "Analytics", Icons.Filled.BarChart)).forEach { (key, label, icon) ->
            val isSel = selected == key
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable {
                        when (key) {
                            "overview" -> nav.navigate("habits") { popUpTo("habits") { inclusive = true }; launchSingleTop = true }
                            "goals" -> nav.navigate("habits/goals") { launchSingleTop = true }
                            "analytics" -> nav.navigate("habits/analytics") { launchSingleTop = true }
                        }
                    }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(icon, contentDescription = label, modifier = Modifier.size(17.dp), tint = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    Text(label, style = MaterialTheme.typography.labelLarge, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun HabitOverviewStats(nav: NavController) {
    val store = AppStore.get()
    val habits by store.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val completions by store.completions.collectAsStateWithLifecycle(initialValue = emptyList())
    val today = todayLocal()
    val nonDeleted = habits.filter { !it.isDeleted }
    val activeToday = nonDeleted.filter { isActiveOn(it, today) }
    val completedTodayCount = activeToday.count { c -> completions.any { it.habitId == c.id && it.date == today.toDateStr() } }
    val rate = completionRatePercent(nonDeleted, completions, today)
    val perfect = remember(habits, completions) { perfectDaysCount(habits, completions, today) }

    SectionHeader("Overview", "Your day, at a glance")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("Active Habits", "${activeToday.size}", "due today", Modifier.weight(1f))
        StatCard("Completed Today", "$completedTodayCount${if (activeToday.isNotEmpty()) "/" + activeToday.size else ""}", if (activeToday.isEmpty()) "nothing due yet" else "habits checked off", Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("Completion Rate", "$rate%", "of today's habits", Modifier.weight(1f))
        StatCard("Perfect Days", "$perfect", "all habits completed", Modifier.weight(1f))
    }
}

@Composable
private fun HabitMonthCalendar(
    nav: NavController,
    selectedDate: LocalDate,
    viewedMonth: YearMonth,
    today: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onMonthChange: (YearMonth) -> Unit
) {
    val store = AppStore.get()
    val habits by store.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val completions by store.completions.collectAsStateWithLifecycle(initialValue = emptyList())
    val nonDeleted = habits.filter { !it.isDeleted }
    val completionKeys = remember(completions) { completions.map { "${it.habitId}|${it.date}" }.toSet() }

    Card(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { onMonthChange(viewedMonth.minusMonths(1)) }) { Icon(Icons.Filled.ChevronLeft, "Previous month") }
                Text(fmtLocal(viewedMonth.atDay(1), "MMMM yyyy"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                IconButton(onClick = { onMonthChange(viewedMonth.plusMonths(1)) }) { Icon(Icons.Filled.ChevronRight, "Next month") }
                TextButton(onClick = { onDateSelected(today) }) { Text("Today") }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach {
                    Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val first = viewedMonth.atDay(1)
            val offset = (first.dayOfWeek.value + 6) % 7
            val startCell = first.minusDays(offset.toLong())
            for (row in 0 until 6) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val date = startCell.plusDays((row * 7 + col).toLong())
                        val inMonth = YearMonth.from(date) == viewedMonth
                        val isFuture = date.isAfter(today)
                        val isSelected = date == selectedDate
                        val isToday = date == today
                        val stats = dayStats(nonDeleted, completions, date)
                        Box(
                            modifier = Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .then(if (isToday && !isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
                                .alpha(if (isFuture) 0.35f else if (!inMonth) 0.45f else 1f)
                                .clickable(enabled = !isFuture) { onDateSelected(date) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${date.dayOfMonth}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                if (stats.hasData) {
                                    val fill = (stats.percent.coerceIn(0, 100) / 100f).coerceAtLeast(0.08f)
                                    Box(modifier = Modifier.fillMaxWidth(0.7f).padding(horizontal = 4.dp).height(3.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                                        Box(modifier = Modifier.fillMaxWidth(fill).height(3.dp).background(if (isSelected) MaterialTheme.colorScheme.onPrimary else Color(0xFF10B981)))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val monday = selectedDate.minusDays(((selectedDate.dayOfWeek.value + 6) % 7).toLong())
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0..6) {
                    val date = monday.plusDays(i.toLong())
                    val stats = dayStats(nonDeleted, completions, date)
                    val isFuture = date.isAfter(today)
                    val dotColor = when {
                        !stats.hasData -> Color.Transparent
                        stats.percent >= 100 -> Color(0xFF10B981)
                        stats.percent > 0 -> Color(0xFFF59E0B)
                        else -> Color.Gray
                    }
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                            .background(if (date == selectedDate) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .alpha(if (isFuture) 0.4f else 1f)
                            .clickable(enabled = !isFuture) { onDateSelected(date) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(fmtLocal(date, "EEEEE").take(1), style = MaterialTheme.typography.labelSmall, color = if (date == selectedDate) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${date.dayOfMonth}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (date == selectedDate) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor).border(0.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    }
                }
            }
            val selStats = dayStats(nonDeleted, completions, selectedDate)
            Text(
                if (selStats.hasData) "${selStats.completed}/${selStats.active} completed on ${fmtLocal(selectedDate, "MMM d")}" else "No habits scheduled on ${fmtLocal(selectedDate, "MMM d")}",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun HabitDayList(
    nav: NavController,
    selectedDate: LocalDate,
    scope: CoroutineScope,
    context: Context,
    onEditHabit: (String) -> Unit,
    onNewHabit: () -> Unit,
    onDeleteHabit: (HabitEntity) -> Unit,
    onPauseToggle: (HabitEntity, Boolean) -> Unit,
    onResetToToday: () -> Unit
) {
    val store = AppStore.get()
    val habits by store.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val completions by store.completions.collectAsStateWithLifecycle(initialValue = emptyList())
    val goals by store.goals.collectAsStateWithLifecycle(initialValue = emptyList())
    val links by store.goalLinks.collectAsStateWithLifecycle(initialValue = emptyList())
    val today = todayLocal()
    val nonDeleted = habits.filter { !it.isDeleted }
    val selStats = dayStats(nonDeleted, completions, selectedDate)
    val completedSet = remember(completions) { completions.map { "${it.habitId}|${it.date}" }.toSet() }

    SectionHeader("Habits", fmtLocal(selectedDate, "EEEE, MMM d")) {
        Button(onClick = onNewHabit) { Text("New habit") }
    }
    Text(
        if (selStats.hasData) "${selStats.completed}/${selStats.active} • ${selStats.percent}% complete" else "nothing scheduled",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (selectedDate != today) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFFFBEB)).border(1.dp, Color(0xFFFDE68A), RoundedCornerShape(10.dp)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Viewing ${fmtLocal(selectedDate, "MMM d, yyyy")}. Toggles update that day only.", modifier = Modifier.weight(1f), color = Color(0xFF92400E), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onResetToToday) { Text("Back to today") }
        }
    }

    val dueList = nonDeleted.filter { isActiveOn(it, selectedDate) }
    val doneList = dueList.filter { isCompletedOn(completedSet, it.id, selectedDate) }
    val missedList = dueList.filter { !isCompletedOn(completedSet, it.id, selectedDate) }
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChipRowOption("All (${nonDeleted.size})", true) { /* no-op */ }
        ChipRowOption("Due (${dueList.size})", true) { /* no-op */ }
        ChipRowOption("Done (${doneList.size})", true) { /* no-op */ }
        ChipRowOption("Missed (${missedList.size})", true) { /* no-op */ }
    }

    val sorted = nonDeleted.sortedWith(
        compareBy<HabitEntity> { h ->
            val due = isActiveOn(h, selectedDate)
            val done = isCompletedOn(completedSet, h.id, selectedDate)
            when { due && !done -> 0; due && done -> 1; else -> 2 }
        }.thenBy { it.name.lowercase() }
    )

    if (nonDeleted.isEmpty()) {
        EmptyState("No habits yet.\nCreate your first habit and check it off each day it is due.", "Create a habit") { onNewHabit() }
    } else {
        sorted.forEach { habit ->
            val due = isActiveOn(habit, selectedDate)
            val done = isCompletedOn(completedSet, habit.id, selectedDate)
            val streak = remember(habit.id, completions, selectedDate) { currentStreak(habit, completions, selectedDate) }
            val linkedNames = links.filter { it.habitId == habit.id }.mapNotNull { l -> goals.firstOrNull { it.id == l.goalId } }
                .filter { goalStatus(it, today) != com.everydaytracker.app.habits.GoalStatus.COMPLETED }
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    val toggleEnabled = due || done
                    Box(
                        modifier = Modifier.size(38.dp).clip(CircleShape)
                            .background(if (done) parseHexColor(habit.color) else Color.Transparent)
                            .border(2.dp, parseHexColor(habit.color), CircleShape)
                            .alpha(if (toggleEnabled) 1f else 0.4f)
                            .clickable(enabled = toggleEnabled) {
                                scope.launch(Dispatchers.IO) { store.toggleCompletion(habit.id, selectedDate) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) Icon(Icons.Filled.Check, "Completed", tint = Color.White, modifier = Modifier.size(22.dp))
                        else Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(parseHexColor(habit.color)))
                    }
                    Spacer(Modifier.height(0.dp))
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(
                            habit.name,
                            style = MaterialTheme.typography.titleMedium.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 3.dp)) {
                            if (isPausedOn(habit, selectedDate)) BadgePill("Paused", Color(0xFFFEF3C7), Color(0xFF92400E))
                            if (isExpiredOn(habit, selectedDate)) BadgePill("Ended", Color(0xFFFFE4E6), Color(0xFF9F1239))
                            if (!due) {
                                val startsLater = selectedDate.isBefore(habit.createdLocalDate())
                                BadgePill(if (startsLater) "Starts later" else "Not due", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        val meta = buildString {
                            append(scheduleText(habit))
                            if (habit.isTemporary && habit.endDate != null && !isExpiredOn(habit, selectedDate)) append(" • Ends ${fmtLocal(parseLocalDateOrNull(habit.endDate) ?: selectedDate, "MMM d")}")
                            if (habit.isPaused && habit.pausedUntil != null) append(" • Until ${fmtLocal(parseLocalDateOrNull(habit.pausedUntil) ?: selectedDate, "MMM d")}")
                            if (streak > 0) append(" • ${streak}d streak")
                        }
                        Text(meta, style = MaterialTheme.typography.bodySmall, color = if (streak > 0) Color(0xFFF97316) else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (streak > 0) FontWeight.SemiBold else FontWeight.Normal)
                        if (!habit.description.isNullOrBlank()) {
                            Text(habit.description!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (linkedNames.isNotEmpty()) {
                            Row(modifier = Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                linkedNames.take(2).forEach { g ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ColorDot(g.color, 8)
                                        Spacer(Modifier.height(0.dp))
                                        Text(" ${g.name}", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (linkedNames.size > 2) Text("+${linkedNames.size - 2}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        val pausedNow = isPausedOn(habit, today)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { onEditHabit(habit.id) }, modifier = Modifier.size(38.dp)) { Icon(Icons.Filled.Edit, "Edit", Modifier.size(20.dp)) }
                            IconButton(onClick = { onPauseToggle(habit, pausedNow) }, modifier = Modifier.size(38.dp)) { Icon(if (pausedNow) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (pausedNow) "Resume" else "Pause 7 days", Modifier.size(20.dp)) }
                            IconButton(onClick = { onDeleteHabit(habit) }, modifier = Modifier.size(38.dp)) { Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)) }
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    Text("Stored locally on this device. Export a backup regularly.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 16.dp))
}

@Composable
fun HabitsOverviewScreen(nav: NavController) {
    val store = AppStore.get()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedDate by remember { mutableStateOf(todayLocal()) }
    var viewedMonth by remember { mutableStateOf(YearMonth.from(todayLocal())) }
    var pendingDelete by remember { mutableStateOf<HabitEntity?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        HabitsSubNav("overview", nav)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Build the day, one check at a time.", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Your habits and history stay on this device.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.Whatshot, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFF97316))
                Text(fmtLocal(todayLocal(), "EEEE, MMMM d"), style = MaterialTheme.typography.labelLarge)
            }
        }

        HabitOverviewStats(nav)

        HabitMonthCalendar(
            nav = nav,
            selectedDate = selectedDate,
            viewedMonth = viewedMonth,
            today = todayLocal(),
            onDateSelected = { date ->
                selectedDate = date
                viewedMonth = YearMonth.from(date)
            },
            onMonthChange = { ym ->
                viewedMonth = ym
            }
        )

        HabitDayList(
            nav = nav,
            selectedDate = selectedDate,
            scope = scope,
            context = context,
            onEditHabit = { nav.navigate("habitEdit?habitId=$it") },
            onNewHabit = { nav.navigate("habitEdit") },
            onDeleteHabit = { pendingDelete = it },
            onPauseToggle = { habit, pausedNow ->
                scope.launch(Dispatchers.IO) {
                    if (pausedNow) {
                        store.upsertHabit(habit.copy(isPaused = false, pausedUntil = null))
                        withContext(Dispatchers.Main) { Toast.makeText(context, "\"${habit.name}\" resumed", Toast.LENGTH_SHORT).show() }
                    } else {
                        val until = todayLocal().plusDays(7)
                        store.upsertHabit(habit.copy(isPaused = true, pausedUntil = until.toDateStr()))
                        withContext(Dispatchers.Main) { Toast.makeText(context, "\"${habit.name}\" paused for 7 days", Toast.LENGTH_SHORT).show() }
                    }
                }
            },
            onResetToToday = {
                selectedDate = todayLocal()
                viewedMonth = YearMonth.from(todayLocal())
            }
        )

        pendingDelete?.let { habit ->
            ConfirmDialog(
                title = "Move to deleted habits?",
                text = "\"${habit.name}\" will be moved to deleted habits. Its history stays available, and you can restore it from Settings.",
                confirmText = "Move to deleted",
                onDismiss = { pendingDelete = null },
                onConfirm = {
                    scope.launch(Dispatchers.IO) {
                        store.softDeleteHabit(habit)
                        withContext(Dispatchers.Main) { Toast.makeText(context, "\"${habit.name}\" moved to deleted habits", Toast.LENGTH_SHORT).show() }
                    }
                    pendingDelete = null
                }
            )
        }
    }
}

@Composable
fun BadgePill(text: String, bg: Color, fg: Color) {
    Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun HabitEditScreen(nav: NavController, habitId: String?) {
    val store = AppStore.get()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(habitId == null) }
    var existing by remember { mutableStateOf<HabitEntity?>(null) }

    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#3B82F6") }
    var specificDays by remember { mutableStateOf(false) }
    var selectedDays by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var isTemporary by remember { mutableStateOf(false) }
    var durationText by remember { mutableStateOf("7") }
    var isPaused by remember { mutableStateOf(false) }
    var pauseText by remember { mutableStateOf("7") }
    var reminderOn by remember { mutableStateOf(false) }
    var reminderTime by remember { mutableStateOf(LocalTime.of(20, 0)) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(habitId) {
        if (habitId == null) { loaded = true; return@LaunchedEffect }
        val h = withContext(Dispatchers.IO) { store.db.habitDao().getById(habitId) }
        existing = h
        if (h != null) {
            name = h.name; description = h.description ?: ""; color = h.color
            val days = h.daysList()
            specificDays = days.isNotEmpty(); selectedDays = days.toSet()
            isTemporary = h.isTemporary
            durationText = (h.durationDays ?: h.endDate?.let { parseLocalDateOrNull(it)?.let { e -> com.everydaytracker.app.habits.diffDays(e, todayLocal()) + 1 } } ?: 7).toString()
            isPaused = h.isPaused
            if (specificDays && selectedDays.isEmpty()) selectedDays = emptySet()
            pauseText = (h.pausedUntil?.let { parseLocalDateOrNull(it)?.let { u -> com.everydaytracker.app.habits.diffDays(u, todayLocal()) } } ?: 7).toString()
            reminderOn = !h.reminderTime.isNullOrBlank()
            h.reminderTime?.let { t -> reminderTime = t.split(":").let { LocalTime.of(it[0].toInt(), it[1].toInt()) } }
        }
        loaded = true
    }

    val today = todayLocal()
    val durationDays = durationText.toIntOrNull()?.coerceIn(1, 3650) ?: 1
    val pauseDays = pauseText.toIntOrNull()?.coerceIn(1, 3650) ?: 1

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar(if (habitId == null) "New habit" else "Edit habit", onBack = { nav.popBackStack() })
        Text("Keep it small enough to do on a bad day.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!loaded) { Text("Loading…", modifier = Modifier.padding(top = 16.dp)); return@Column }

        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = name, onValueChange = { if (it.length <= 80) name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description (why does this matter?)") }, minLines = 2, modifier = Modifier.fillMaxWidth())

        Text("Color", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            HABIT_COLORS.take(6).forEach { (hex, label) ->
                Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(parseHexColor(hex)).border(if (color == hex) 3.dp else 1.dp, MaterialTheme.colorScheme.primary, CircleShape).clickable { color = hex }, contentAlignment = Alignment.Center) {
                    if (color == hex) Icon(Icons.Filled.Check, label, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HABIT_COLORS.drop(6).forEach { (hex, label) ->
                Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(parseHexColor(hex)).border(if (color == hex) 3.dp else 1.dp, MaterialTheme.colorScheme.primary, CircleShape).clickable { color = hex }, contentAlignment = Alignment.Center) {
                    if (color == hex) Icon(Icons.Filled.Check, label, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
        Text(color, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 18.dp)) {
            Checkbox(checked = specificDays, onCheckedChange = { specificDays = it; if (!it) selectedDays = emptySet() })
            Text("Only on specific days", style = MaterialTheme.typography.titleSmall)
        }
        if (specificDays) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WEEKDAY_SHORT_SUN.indices.forEach { d ->
                    val sel = selectedDays.contains(d)
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { selectedDays = if (sel) selectedDays - d else selectedDays + d }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(WEEKDAY_SHORT_SUN[d], style = MaterialTheme.typography.labelMedium, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Row(modifier = Modifier.padding(top = 6.dp)) {
                TextButton(onClick = { selectedDays = (0..6).toSet() }) { Text("Select all") }
                TextButton(onClick = { selectedDays = emptySet() }) { Text("Clear days") }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
            Checkbox(checked = isTemporary, onCheckedChange = { isTemporary = it })
            Text("Make this a temporary habit", style = MaterialTheme.typography.titleSmall)
        }
        if (isTemporary) {
            OutlinedTextField(value = durationText, onValueChange = { v -> durationText = v.filter { it.isDigit() }.take(4) }, label = { Text("Duration in days (1–3650)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("$durationDays days, ending ${fmtLocal(today.plusDays((durationDays - 1).toLong()), "MMM d, yyyy")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
            Checkbox(checked = isPaused, onCheckedChange = { isPaused = it })
            Text("Pause this habit", style = MaterialTheme.typography.titleSmall)
        }
        if (isPaused) {
            OutlinedTextField(value = pauseText, onValueChange = { v -> pauseText = v.filter { it.isDigit() }.take(4) }, label = { Text("Pause length in days (1–3650)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("$pauseDays days, until ${fmtLocal(today.plusDays(pauseDays.toLong()), "MMM d, yyyy")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
            Switch(checked = reminderOn, onCheckedChange = { reminderOn = it; if (it) context.ensureNotificationPermission() })
            Spacer(Modifier.height(0.dp))
            Text("  Daily reminder at a set time", style = MaterialTheme.typography.titleSmall)
        }
        if (reminderOn) {
            TimePickerField("Reminder time", reminderTime, onChange = { reminderTime = it }, modifier = Modifier.padding(top = 8.dp))
            Text("You'll get a gentle nudge on days this habit is due and not yet done.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }

        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 14.dp))

        Spacer(Modifier.height(20.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { nav.popBackStack() }) { Text("Cancel") }
            Button(onClick = {
                val trimmed = name.trim()
                when {
                    trimmed.isEmpty() -> error = "Habit name is required."
                    specificDays && selectedDays.isEmpty() -> error = "Pick at least one day for this habit."
                    else -> {
                        error = null
                        val ex = existing
                        val habit = HabitEntity(
                            id = ex?.id ?: com.everydaytracker.app.data.newId(),
                            name = trimmed,
                            description = description.trim().ifBlank { null },
                            color = color,
                            createdAtMs = ex?.createdAtMs ?: System.currentTimeMillis(),
                            daysOfWeek = if (specificDays) selectedDays.sorted().joinToString(",") else "",
                            isTemporary = isTemporary,
                            durationDays = if (isTemporary) durationDays else null,
                            endDate = if (isTemporary) today.plusDays((durationDays - 1).toLong()).toDateStr() else null,
                            isDeleted = ex?.isDeleted ?: false,
                            deletedAtMs = ex?.deletedAtMs,
                            isPaused = isPaused,
                            pausedUntil = if (isPaused) today.plusDays(pauseDays.toLong()).toDateStr() else null,
                            reminderTime = if (reminderOn) "%02d:%02d".format(reminderTime.hour, reminderTime.minute) else null
                        )
                        scope.launch(Dispatchers.IO) {
                            store.upsertHabit(habit)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, if (habitId == null) "Habit created" else "Habit updated", Toast.LENGTH_SHORT).show()
                                nav.popBackStack()
                            }
                        }
                    }
                }
            }) { Text(if (habitId == null) "Create habit" else "Save changes") }
        }
    }
}
