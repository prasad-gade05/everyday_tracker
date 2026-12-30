package com.everydaytracker.app.ui.habits

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.data.GoalEntity
import com.everydaytracker.app.data.newId
import com.everydaytracker.app.habits.GoalStatus
import com.everydaytracker.app.habits.HABIT_COLORS
import com.everydaytracker.app.habits.bestStreak
import com.everydaytracker.app.habits.currentStreak
import com.everydaytracker.app.habits.dailyStats
import com.everydaytracker.app.habits.dayStats
import com.everydaytracker.app.habits.daysList
import com.everydaytracker.app.habits.diffDays
import com.everydaytracker.app.habits.fmtLocal
import com.everydaytracker.app.habits.goalDailyLabel
import com.everydaytracker.app.habits.goalDateSpan
import com.everydaytracker.app.habits.goalMetrics
import com.everydaytracker.app.habits.goalStatus
import com.everydaytracker.app.habits.goalTimeLabel
import com.everydaytracker.app.habits.habitCorrelations
import com.everydaytracker.app.habits.habitDots
import com.everydaytracker.app.habits.habitPairings
import com.everydaytracker.app.habits.isPausedOn
import com.everydaytracker.app.habits.pairingLabel
import com.everydaytracker.app.habits.parseLocalDateOrNull
import com.everydaytracker.app.habits.summarize
import com.everydaytracker.app.habits.toDateStr
import com.everydaytracker.app.habits.todayLocal
import com.everydaytracker.app.habits.weeklyRhythm
import com.everydaytracker.app.ui.common.ChipRowOption
import com.everydaytracker.app.ui.common.ColorDot
import com.everydaytracker.app.ui.common.ConfirmDialog
import com.everydaytracker.app.ui.common.DatePickerField
import com.everydaytracker.app.ui.common.EmptyState
import com.everydaytracker.app.ui.common.PercentBars
import com.everydaytracker.app.ui.common.ProgressBarRow
import com.everydaytracker.app.ui.common.ScreenTopBar
import com.everydaytracker.app.ui.common.SectionHeader
import com.everydaytracker.app.ui.common.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun GoalsScreen(nav: NavController) {
    val store = AppStore.get()
    val habits by store.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val completions by store.completions.collectAsStateWithLifecycle(initialValue = emptyList())
    val goals by store.goals.collectAsStateWithLifecycle(initialValue = emptyList())
    val links by store.goalLinks.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("all") }
    var pendingDelete by remember { mutableStateOf<GoalEntity?>(null) }
    val today = todayLocal()

    val statusOf = { g: GoalEntity -> goalStatus(g, today) }
    val counts = mapOf(
        "all" to goals.size,
        "active" to goals.count { statusOf(it) == GoalStatus.ACTIVE },
        "upcoming" to goals.count { statusOf(it) == GoalStatus.UPCOMING },
        "completed" to goals.count { statusOf(it) == GoalStatus.COMPLETED }
    )
    val filtered = goals.filter { g ->
        when (filter) {
            "active" -> statusOf(g) == GoalStatus.ACTIVE
            "upcoming" -> statusOf(g) == GoalStatus.UPCOMING
            "completed" -> statusOf(g) == GoalStatus.COMPLETED
            else -> true
        }
    }
    val rank = { g: GoalEntity -> when (statusOf(g)) { GoalStatus.ACTIVE -> 0; GoalStatus.UPCOMING -> 1; GoalStatus.COMPLETED -> 2 } }
    val sorted = filtered.sortedWith(compareBy<GoalEntity> { rank(it) }
        .thenBy { g -> if (statusOf(g) == GoalStatus.COMPLETED) -(parseLocalDateOrNull(g.endDate)?.toEpochDay() ?: 0) else (parseLocalDateOrNull(g.endDate)?.toEpochDay() ?: 0) })

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        HabitsSubNav("goals", nav)
        SectionHeader("Goals", "Turn habits into a finish line", "A goal bundles habits over a window and shows your pace.") {
            Button(onClick = { nav.navigate("goalEdit") }) { Text("New goal") }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipRowOption("All (${counts["all"]})", filter == "all") { filter = "all" }
            ChipRowOption("Active (${counts["active"]})", filter == "active") { filter = "active" }
            ChipRowOption("Upcoming (${counts["upcoming"]})", filter == "upcoming") { filter = "upcoming" }
            ChipRowOption("Completed (${counts["completed"]})", filter == "completed") { filter = "completed" }
        }
        if (goals.isEmpty()) {
            EmptyState("No goals yet.\nPick a window and link habits to watch your pace.", "Create your first goal") { nav.navigate("goalEdit") }
        } else if (sorted.isEmpty()) {
            EmptyState("No ${filter} goals right now.")
        } else {
            sorted.forEach { goal ->
                val linkedIds = links.filter { it.goalId == goal.id }.sortedBy { it.position }.map { it.habitId }
                val m = remember(goal.id, habits, completions, links) { goalMetrics(goal, linkedIds, habits, completions, today) }
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column {
                        Box(modifier = Modifier.fillMaxWidth().height(4.dp).background(parseHexColor(goal.color)))
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ColorDot(goal.color, 14)
                                Text(" ${goal.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val (pillBg, pillFg, pillText) = when (m.status) {
                                    GoalStatus.ACTIVE -> Triple(Color(0xFFD1FAE5), Color(0xFF065F46), "Active")
                                    GoalStatus.UPCOMING -> Triple(Color(0xFFE0F2FE), Color(0xFF075985), "Upcoming")
                                    GoalStatus.COMPLETED -> Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant, "Completed")
                                }
                                BadgePill(pillText, pillBg, pillFg)
                                IconButton(onClick = { nav.navigate("goalEdit?goalId=${goal.id}") }) { Icon(Icons.Filled.Edit, "Edit goal") }
                                IconButton(onClick = { pendingDelete = goal }) { Icon(Icons.Filled.Delete, "Delete goal", tint = MaterialTheme.colorScheme.error) }
                            }
                            Text("${goalDateSpan(goal)} • ${goalTimeLabel(m)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                            if (m.linkedHabits.isNotEmpty()) {
                                Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    m.linkedHabits.take(4).forEach { h ->
                                        Row(modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            ColorDot(h.color, 8)
                                            Text(" ${h.name}${if (isPausedOn(h, today)) " (paused)" else ""}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                        }
                                    }
                                    if (m.linkedHabits.size > 4) Text("+${m.linkedHabits.size - 4}", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                Text("No active linked habits", color = Color(0xFFD97706), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                            }
                            if (m.pausedHabits.isNotEmpty()) {
                                Text("${m.pausedHabits.size} paused habit(s) excluded from progress.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val dailyLabel = when (m.status) {
                                GoalStatus.UPCOMING -> "Start"
                                GoalStatus.COMPLETED -> "Final day"
                                GoalStatus.ACTIVE -> "Today"
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("$dailyLabel — ${goalDailyLabel(goal, m)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            ProgressBarRow("Daily", m.dailyPercent, "${m.dailyCompleted}/${m.dailyTarget}", parseHexColor(goal.color))
                            ProgressBarRow("Overall", m.overallPercent, "${m.completedActions}/${m.totalTargetActions} actions", parseHexColor(goal.color))
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                Text("Pace: ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                val paceText = when (m.status) {
                                    GoalStatus.UPCOMING -> "Not started yet"
                                    GoalStatus.COMPLETED -> "Goal window finished"
                                    GoalStatus.ACTIVE -> {
                                        val word = when { m.pacePercent >= 100 -> "Ahead of pace"; m.pacePercent >= 90 -> "On pace"; else -> "Behind pace" }
                                        "${m.pacePercent}% • $word"
                                    }
                                }
                                Text(paceText, style = MaterialTheme.typography.bodyMedium, color = when {
                                    m.status != GoalStatus.ACTIVE -> MaterialTheme.colorScheme.onSurfaceVariant
                                    m.pacePercent >= 90 -> Color(0xFF059669)
                                    else -> Color(0xFFD97706)
                                })
                            }
                            if (m.status == GoalStatus.ACTIVE) {
                                ProgressBarRow("", m.pacePercent.coerceAtMost(100), "${m.pacePercent}%", parseHexColor(goal.color))
                            }
                            // Timeline
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                items(m.dayCells.size) { idx ->
                                    val cell = m.dayCells[idx]
                                    val base = parseHexColor(goal.color)
                                    val bg = when {
                                        cell.target == 0 -> MaterialTheme.colorScheme.surfaceContainerHighest
                                        cell.percent >= 100 -> base
                                        cell.percent >= 50 -> base.copy(alpha = 0.7f)
                                        cell.percent > 0 -> base.copy(alpha = 0.4f)
                                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                    Box(
                                        modifier = Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)).background(bg)
                                            .then(if (cell.isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(3.dp)) else Modifier)
                                            .alpha(if (cell.isFuture) 0.45f else 1f)
                                    )
                                }
                            }
                            Text(
                                "○ Missed / future   ◐ Partial   ● Complete   — ring = today",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    pendingDelete?.let { goal ->
        ConfirmDialog(
            title = "Delete goal?",
            text = "\"${goal.name}\" will be removed. Your habits and completions stay untouched.",
            confirmText = "Delete goal",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                scope.launch(Dispatchers.IO) {
                    store.deleteGoal(goal.id)
                    withContext(Dispatchers.Main) { Toast.makeText(context, "Goal deleted", Toast.LENGTH_SHORT).show() }
                }
                pendingDelete = null
            }
        )
    }
}

@Composable
fun GoalEditScreen(nav: NavController, goalId: String?) {
    val store = AppStore.get()
    val habits by store.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(goalId == null) }
    var existing by remember { mutableStateOf<GoalEntity?>(null) }

    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#10B981") }
    var mode by remember { mutableStateOf("duration") } // duration | range
    var startDate by remember { mutableStateOf(todayLocal()) }
    var durationText by remember { mutableStateOf("30") }
    var endDate by remember { mutableStateOf(todayLocal().plusDays(29)) }
    var linked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val today = todayLocal()
    val durationDays = durationText.toIntOrNull()?.coerceIn(1, 3650) ?: 1
    val effectiveEnd = if (mode == "duration") startDate.plusDays((durationDays - 1).toLong()) else endDate

    androidx.compose.runtime.LaunchedEffect(goalId) {
        if (goalId != null) {
            val g = withContext(Dispatchers.IO) { store.db.goalDao().getAll().firstOrNull { it.id == goalId } }
            existing = g
            if (g != null) {
                name = g.name; color = g.color
                mode = "range"
                startDate = parseLocalDateOrNull(g.startDate) ?: today
                endDate = parseLocalDateOrNull(g.endDate) ?: today
                linked = withContext(Dispatchers.IO) { store.db.goalDao().linksForGoal(g.id).map { it.habitId }.toSet() }
            }
        }
        loaded = true
    }

    val nonDeleted = habits.filter { !it.isDeleted }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar(if (goalId == null) "New goal" else "Edit goal", onBack = { nav.popBackStack() })
        if (!loaded) { Text("Loading…", modifier = Modifier.padding(top = 12.dp)); return@Column }

        OutlinedTextField(value = name, onValueChange = { if (it.length <= 60) name = it }, label = { Text("Goal name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("${name.length}/60", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))

        Text("Color", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        Text("Window", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipRowOption("Duration", mode == "duration") {
                mode = "duration"
                durationText = (diffDays(endDate, startDate) + 1).coerceIn(1, 3650).toString()
            }
            ChipRowOption("Date range", mode == "range") {
                mode = "range"
                endDate = startDate.plusDays((durationDays - 1).toLong())
            }
        }
        Spacer(Modifier.height(10.dp))
        DatePickerField("Start date", startDate, onChange = { startDate = it; if (it.isAfter(endDate)) endDate = it })
        if (mode == "duration") {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = durationText, onValueChange = { durationText = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Duration in days (1–3650)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 14, 30, 45, 90, 180).forEach { d ->
                    ChipRowOption("${d}d", durationDays == d) { durationText = d.toString() }
                }
            }
            Text("Ends ${fmtLocal(effectiveEnd, "MMM d, yyyy")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        } else {
            Spacer(Modifier.height(10.dp))
            DatePickerField("End date", endDate, onChange = { endDate = if (it.isBefore(startDate)) startDate else it })
            Text("${(diffDays(endDate, startDate) + 1).coerceAtLeast(1)} inclusive days selected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }

        // Live preview
        Card(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(name.trim().ifBlank { "Untitled goal" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                val total = (diffDays(effectiveEnd, startDate) + 1).coerceAtLeast(1)
                Text("Active for $total day${if (total == 1) "" else "s"}: ${fmtLocal(startDate, "MMM d, yyyy")} → ${fmtLocal(effectiveEnd, "MMM d, yyyy")}", style = MaterialTheme.typography.bodyMedium)
                Text("${linked.size} linked habit(s) • ends ${fmtLocal(effectiveEnd, "MMM d, yyyy")}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 18.dp)) {
            Text("Link habits", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            val allSelected = nonDeleted.isNotEmpty() && linked.containsAll(nonDeleted.map { it.id }.toSet())
            TextButton(onClick = { linked = if (allSelected) emptySet() else nonDeleted.map { it.id }.toSet() }) {
                Text(if (allSelected) "Clear all" else "Select all")
            }
        }
        if (nonDeleted.isEmpty()) {
            Text("No active habits yet. Create a habit first, then link it here.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                nonDeleted.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                        linked = if (linked.contains(h.id)) linked - h.id else linked + h.id
                    }.padding(vertical = 4.dp)) {
                        Checkbox(checked = linked.contains(h.id), onCheckedChange = { linked = if (it) linked + h.id else linked - h.id })
                        ColorDot(h.color, 10)
                        Text(" ${h.name}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (h.isPaused) BadgePill("Paused", Color(0xFFFEF3C7), Color(0xFF92400E))
                    }
                }
            }
        }

        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))

        Spacer(Modifier.height(18.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { nav.popBackStack() }) { Text("Cancel") }
            Button(enabled = !saving, onClick = {
                val trimmed = name.trim()
                when {
                    trimmed.isEmpty() -> error = "Goal name is required."
                    effectiveEnd.isBefore(startDate) -> error = "End date must be on or after the start date."
                    linked.isEmpty() -> error = "Link at least one habit to this goal."
                    else -> {
                        saving = true
                        error = null
                        val ex = existing
                        val now = System.currentTimeMillis()
                        val goal = GoalEntity(
                            id = ex?.id ?: newId(), name = trimmed.take(60), color = color,
                            startDate = startDate.toDateStr(), endDate = effectiveEnd.toDateStr(),
                            createdAtMs = ex?.createdAtMs ?: now, updatedAtMs = now
                        )
                        val ordered = nonDeleted.filter { linked.contains(it.id) }.map { it.id }
                        scope.launch(Dispatchers.IO) {
                            store.upsertGoal(goal, ordered)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, if (goalId == null) "Goal created" else "Goal updated", Toast.LENGTH_SHORT).show()
                                nav.popBackStack()
                            }
                        }
                    }
                }
            }) { Text(if (saving) "Saving…" else if (goalId == null) "Create goal" else "Save changes") }
        }
    }
}

@Composable
fun HabitAnalyticsScreen(nav: NavController) {
    val store = AppStore.get()
    val habits by store.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val completions by store.completions.collectAsStateWithLifecycle(initialValue = emptyList())
    val today = todayLocal()
    var rangeDays by remember { mutableIntStateOf(30) }
    var corrDays by remember { mutableIntStateOf(60) }
    var heatHabitId by remember { mutableStateOf<String?>(null) }
    var heatMenuOpen by remember { mutableStateOf(false) }
    var selectedHeatDate by remember { mutableStateOf<LocalDate?>(null) }

    val nonDeleted = habits.filter { !it.isDeleted }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        HabitsSubNav("analytics", nav)
        SectionHeader("Analytics", "Patterns, not guesswork")

        // Completion trend
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Completion trend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    listOf(7 to "7D", 30 to "30D", 90 to "90D", 365 to "1Y").forEach { (d, label) ->
                        ChipRowOption(label, rangeDays == d) { rangeDays = d }
                    }
                }
                val start = today.minusDays((rangeDays - 1).toLong())
                val days = dailyStats(nonDeleted, completions, start, today)
                val summary = summarize(days)
                if (summary.activeDays == 0) {
                    Text("No habits were scheduled in this range.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val bars = days.map { fmtLocal(it.date, "MMM d") to if (it.hasData) it.percent else null }
                    PercentBars(bars)
                    if (summary.totalCompleted == 0) {
                        Text("No completions yet in this range — check off a habit to get started.", color = Color(0xFFD97706), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    }
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("Avg rate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("${summary.averagePercent}%", fontWeight = FontWeight.Bold) }
                        Column { Text("Best day", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(summary.bestDay?.let { "${it.percent}% • ${fmtLocal(it.date, "MMM d")}" } ?: "—", fontWeight = FontWeight.Bold) }
                        Column { Text("Completed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("${summary.totalCompleted} • ${summary.activeDays} days tracked", fontWeight = FontWeight.Bold) }
                    }
                    Text("Dashed average line in the web app = ${summary.averagePercent}% here.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Weekly rhythm
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(modifier = Modifier.padding(14.dp)) {
                val rhythm = remember(nonDeleted, completions) { weeklyRhythm(nonDeleted, completions, 30, today) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Weekly rhythm", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    BadgePill("${rhythm.trackedDays} days", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (rhythm.days.none { it.hasData }) {
                    Text("Not enough scheduled days yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                } else {
                    rhythm.days.forEach { d ->
                        val c = when { d.percent >= 75 -> Color(0xFF10B981); d.percent >= 40 -> Color(0xFFF59E0B); else -> Color(0xFFF43F5E) }
                        ProgressBarRow(d.label, if (d.hasData) d.percent else 0, if (d.hasData) "${d.percent}%" else "—", c)
                    }
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Best day: ${rhythm.bestDay?.label ?: "—"} (${rhythm.bestDay?.percent ?: 0}%)", style = MaterialTheme.typography.bodyMedium)
                        Text("Needs attention: ${rhythm.quietestDay?.label ?: "—"} (${rhythm.quietestDay?.percent ?: 0}%)", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        BadgePill("Weekdays ${rhythm.weekdayAverage?.let { "$it%" } ?: "—"}", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
                        BadgePill("Weekends ${rhythm.weekendAverage?.let { "$it%" } ?: "—"}", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Habit matrix
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Habit matrix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    BadgePill("${nonDeleted.size} habits", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (nonDeleted.isEmpty()) {
                    Text("No habits yet — create one from the Overview tab.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                } else {
                    val rows = nonDeleted.map { h ->
                        val s30 = summarize(dailyStats(nonDeleted, completions, today.minusDays(29), today, h.id))
                        val cur = currentStreak(h, completions, today)
                        val best = bestStreak(h, completions, today)
                        val total = completions.count { it.habitId == h.id }
                        Triple(h, Triple(s30.averagePercent, cur, best), total)
                    }.sortedWith(compareByDescending<Triple<com.everydaytracker.app.data.HabitEntity, Triple<Int, Int, Int>, Int>> { it.second.second }
                        .thenByDescending { it.second.first }.thenBy { it.first.name.lowercase() })
                    rows.forEach { (h, stats, total) ->
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ColorDot(h.color, 12)
                                Text(" ${h.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("$total total", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "${if (h.daysList().isEmpty()) "Daily" else com.everydaytracker.app.habits.scheduleText(h)} • 30d ${stats.first}% • Streak ${stats.second}d • Best ${stats.third}d",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(modifier = Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                habitDots(h, completions, 30, today).forEach { dot ->
                                    val c = when { !dot.scheduled -> Color.Gray.copy(alpha = 0.4f); dot.completed -> Color(0xFF10B981); else -> Color(0xFFF43F5E).copy(alpha = 0.3f) }
                                    Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(c))
                                }
                            }
                        }
                    }
                    Text("● done   ● missed   ● not scheduled (last 30 days)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Consistency heatmap (52 weeks)
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Consistency — last year", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Box {
                        TextButton(onClick = { heatMenuOpen = true }) {
                            Text(heatHabitId?.let { id -> nonDeleted.firstOrNull { it.id == id }?.name } ?: "All habits")
                        }
                        DropdownMenu(expanded = heatMenuOpen, onDismissRequest = { heatMenuOpen = false }) {
                            DropdownMenuItem(text = { Text("All habits") }, onClick = { heatHabitId = null; heatMenuOpen = false })
                            nonDeleted.forEach { h ->
                                DropdownMenuItem(text = { Text(h.name) }, onClick = { heatHabitId = h.id; heatMenuOpen = false })
                            }
                        }
                    }
                }
                if (nonDeleted.isEmpty()) {
                    Text("No habits to map yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val endMonday = today.minusDays(((today.dayOfWeek.value + 6) % 7).toLong())
                    val startMonday = endMonday.minusWeeks(51)
                    val statsByDate = remember(nonDeleted, completions, heatHabitId) {
                        dailyStats(nonDeleted, completions, startMonday, today, heatHabitId).associateBy { it.date }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        for (week in 0 until 52) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(end = 3.dp)) {
                                for (dow in 0 until 7) {
                                    val date = startMonday.plusDays((week * 7 + dow).toLong())
                                    val st = statsByDate[date]
                                    val future = date.isAfter(today)
                                    val bg = when {
                                        future -> Color.Transparent
                                        st == null || !st.hasData -> MaterialTheme.colorScheme.surfaceContainerHighest
                                        st.percent >= 100 -> Color(0xFF10B981)
                                        st.percent >= 75 -> Color(0xFF10B981).copy(alpha = 0.8f)
                                        st.percent >= 50 -> Color(0xFF10B981).copy(alpha = 0.6f)
                                        st.percent >= 25 -> Color(0xFF10B981).copy(alpha = 0.4f)
                                        st.percent > 0 -> Color(0xFF10B981).copy(alpha = 0.2f)
                                        else -> Color.Gray.copy(alpha = 0.35f)
                                    }
                                    Box(
                                        modifier = Modifier.size(13.dp).clip(RoundedCornerShape(3.dp)).background(bg)
                                            .then(if (date == today) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(3.dp)) else Modifier)
                                            .clickable(enabled = !future) { selectedHeatDate = date }
                                    )
                                }
                            }
                        }
                    }
                    selectedHeatDate?.let { d ->
                        val st = statsByDate[d]
                        Text(
                            if (st != null && st.hasData) "${fmtLocal(d, "MMM d, yyyy")}: ${st.completed}/${st.active} completed (${st.percent}%)"
                            else "${fmtLocal(d, "MMM d, yyyy")}: no habits scheduled",
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Less", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOf(0.05f, 0.25f, 0.45f, 0.7f, 1f).forEach { a ->
                            Box(modifier = Modifier.size(11.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF10B981).copy(alpha = a)))
                        }
                        Text("More", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val window = dailyStats(nonDeleted, completions, startMonday, today, heatHabitId)
                    val sum = summarize(window)
                    Text(
                        "${sum.totalCompleted} completions • ${sum.activeDays} scheduled days • ${sum.averagePercent}% average (last 52 weeks)",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
                    )
                    if (sum.totalCompleted == 0) Text("No completions in this window yet.", color = Color(0xFFD97706), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Heatmap orientation note: web draws columns as weeks; ours rows — same data, rotated for phones.

        // Pairings
        val pairings = remember(nonDeleted, completions) { habitPairings(nonDeleted, completions, 60, today, 3) }
        if (pairings.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Habit pairings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        BadgePill("Top ${pairings.size}", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    pairings.forEach { p ->
                        val pillColor = when { p.rate >= 70 -> Color(0xFF059669); p.rate >= 40 -> Color(0xFFD97706); else -> Color(0xFFE11D48) }
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ColorDot(p.habitA.color, 12); ColorDot(p.habitB.color, 12)
                                Text(" ${p.habitA.name} + ${p.habitB.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            BadgePill("${p.rate}%", pillColor.copy(alpha = 0.15f), pillColor)
                        }
                        Text("${pairingLabel(p.rate)} • ${p.togetherDays} of ${p.sharedDays} shared days (last 60 days)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Pearson correlations (revived)
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Habit correlations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Do habits tend to happen together — or get in each other's way? (Pearson r over scheduled days.)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    listOf(14 to "14d", 30 to "30D", 60 to "60D").forEach { (d, label) ->
                        ChipRowOption(label, corrDays == d) { corrDays = d }
                    }
                }
                val corrs = remember(nonDeleted, completions, corrDays) { habitCorrelations(nonDeleted, completions, corrDays, today) }
                if (corrs.isEmpty()) {
                    Text("Not enough habits/data yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    corrs.take(5).forEach { c ->
                        val rText = "%.2f".format(c.r)
                        val interp = when { c.r >= 0.3 -> "tend to happen together"; c.r <= -0.3 -> "tend to get in each other's way"; else -> "weakly related" }
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${c.a.name} + ${c.b.name}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(interp, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            BadgePill("r = $rText", if (c.r >= 0) Color(0xFFD1FAE5) else Color(0xFFFFE4E6), if (c.r >= 0) Color(0xFF065F46) else Color(0xFF9F1239))
                        }
                    }
                }
            }
        }
    }
}
