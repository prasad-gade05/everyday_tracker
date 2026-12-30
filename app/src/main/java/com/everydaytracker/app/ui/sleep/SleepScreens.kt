package com.everydaytracker.app.ui.sleep

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.data.SleepEntity
import com.everydaytracker.app.settings.AppSettings
import com.everydaytracker.app.sleep.SleepGraphType
import com.everydaytracker.app.sleep.formatDuration
import com.everydaytracker.app.sleep.formatTimestamp
import com.everydaytracker.app.sleep.msToLocalDateTime
import com.everydaytracker.app.sleep.sleepDashboard
import com.everydaytracker.app.sleep.sleepDashboardForWindow
import com.everydaytracker.app.sleep.sleepDaySeries
import com.everydaytracker.app.sleep.cumulativeAverage
import com.everydaytracker.app.ui.common.ChartPoint
import com.everydaytracker.app.ui.common.ChipRowOption
import com.everydaytracker.app.ui.common.DatePickerField
import com.everydaytracker.app.ui.common.EmptyState
import com.everydaytracker.app.ui.common.LineChart
import com.everydaytracker.app.ui.common.ScreenTopBar
import com.everydaytracker.app.ui.common.StatCard
import com.everydaytracker.app.ui.common.TimePickerField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun dashboardLabel(key: String): String = when (key) {
    "-7" -> "Last week"; "-14" -> "Last two weeks"; "-30" -> "Last month"; "-365" -> "Last year"; else -> "All time"
}

private fun afterMsFor(key: String): Long {
    val days = key.toIntOrNull() ?: -7
    if (days == 0) return 0L
    return System.currentTimeMillis() + days * 24L * 3600_000L // days negative
}

/**
 * Displays elapsed tracking time. Manages its own second-by-second state so the
 * parent screen does not recompose every second while tracking is active.
 */
@Composable
private fun TrackingTimer(startMs: Long, compactView: Boolean) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(startMs) {
        if (startMs <= 0) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }

    val elapsed = nowMs - startMs
    Text(
        "Sleeping since ${formatTimestamp(startMs, compactView)} • ${formatDuration(elapsed, compactView)} elapsed",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 10.dp)
    )
}

@Composable
fun SleepHomeScreen(nav: NavController) {
    val store = AppStore.get()
    val sleeps by store.sleeps.collectAsStateWithLifecycle()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)
    val trackingStart by store.sleepStartMs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var justStopped by remember { mutableStateOf(false) }

    val tracking = trackingStart > 0
    val dashData = remember(sleeps, settings.sleepDashboardDuration, settings.useMedian, settings.ignoreEmptyDays) {
        val after = afterMsFor(settings.sleepDashboardDuration)
        val periodDays = settings.sleepDashboardDuration.toIntOrNull() ?: -7
        val dash = sleepDashboard(sleeps, after, settings.useMedian, settings.ignoreEmptyDays, if (periodDays < 0) -periodDays else 0)
        Pair(dash, dash.filtered)
    }
    val dash = dashData.first
    val filtered = dashData.second
    // Compute awake-for durations once in O(N log N) instead of sorting twice per row in LazyColumn.
    val awakeMsBySid = remember(sleeps, settings.showAwakeFor) {
        if (!settings.showAwakeFor || sleeps.isEmpty()) emptyMap()
        else {
            val sorted = sleeps.sortedByDescending { it.startMs }
            val now = System.currentTimeMillis()
            val map = HashMap<Int, Long>(sorted.size * 2)
            for (i in sorted.indices) {
                val cur = sorted[i]
                val refMs = if (i > 0) sorted[i - 1].startMs else now
                map[cur.sid] = (refMs - cur.stopMs).coerceAtLeast(0L)
            }
            map
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Box(modifier = Modifier.fillMaxSize().padding(pad)) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Sleep", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { nav.navigate("sleep/stats") }) { Icon(Icons.Filled.BarChart, "Statistics") }
                    IconButton(onClick = { nav.navigate("sleep/graphs") }) { Icon(Icons.Filled.ShowChart, "Graphs") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Add sleep manually") }, leadingIcon = { Icon(Icons.Filled.Add, null) }, onClick = {
                                menuOpen = false; nav.navigate("sleep/add")
                            })
                            DropdownMenuItem(text = { Text("Statistics") }, onClick = { menuOpen = false; nav.navigate("sleep/stats") })
                            DropdownMenuItem(text = { Text("Graphs") }, onClick = { menuOpen = false; nav.navigate("sleep/graphs") })
                            DropdownMenuItem(text = { Text("Delete all sleeps") }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = {
                                menuOpen = false; confirmDeleteAll = true
                            })
                        }
                    }
                }
                Text("Status", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                if (tracking) {
                    TrackingTimer(trackingStart, settings.compactView)
                } else {
                    Text(
                        when {
                            justStopped -> "Tracking stopped"
                            else -> "Press the button below to begin tracking"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                Text("Dashboard (${dashboardLabel(settings.sleepDashboardDuration)})", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    listOf("-7" to "Week", "-14" to "2 weeks", "-30" to "Month", "-365" to "Year", "0" to "All").forEach { (key, label) ->
                        ChipRowOption(label, settings.sleepDashboardDuration == key) {
                            scope.launch(Dispatchers.IO) { store.settingsRepo.update { it.copy(sleepDashboardDuration = key) } }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard("Sleeps", "${dash.count}", "", Modifier.weight(1f))
                    if (settings.showAverageSleepDurations) {
                        StatCard("Average", dash.averageSleepMs?.let { formatDuration(it, settings.compactView) } ?: "—", "per sleep", Modifier.weight(1f))
                    }
                    if (settings.showAverageDailySums) {
                        StatCard(if (settings.useMedian) "Daily (median)" else "Daily", dash.dailyAverageMs?.let { formatDuration(it, settings.compactView) } ?: "—", "per day", Modifier.weight(1f))
                    }
                }

                Text("Past sleeps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                if (filtered.isEmpty()) {
                    EmptyState("No sleeps yet in this period.\nStart tracking below, tap a sleep to edit it, or swipe to delete.")
                } else {
                    val listState = rememberLazyListState()
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { it.sid }) { sleep ->
                            SleepRow(
                                sleep = sleep,
                                settings = settings,
                                awakeMs = awakeMsBySid[sleep.sid],
                                onClick = { nav.navigate("sleep/edit/${sleep.sid}") },
                                onDelete = {
                                    scope.launch(Dispatchers.IO) {
                                        store.deleteSleep(sleep.sid)
                                        withContext(Dispatchers.Main) {
                                            val result = snackbar.showSnackbar(message = "Deleted", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
                                            if (result == SnackbarResult.ActionPerformed) {
                                                scope.launch(Dispatchers.IO) { store.restoreSleep(sleep) }
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        item { Spacer(Modifier.height(110.dp)) }
                    }
                }
            }
            // Start/Stop FAB-style button (Plees bottom-right extended button)
            Box(modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
                Button(
                    onClick = {
                        if (tracking) {
                            justStopped = true
                            scope.launch(Dispatchers.IO) {
                                store.stopSleepTracking(settings.sleepStartDelayMin)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Sleep saved", Toast.LENGTH_SHORT).show()
                                }
                            }
                        } else {
                            justStopped = false
                            store.startSleepTracking()
                            Toast.makeText(context, "Tracking started — good night!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (tracking) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(58.dp)
                ) {
                    Icon(if (tracking) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = if (tracking) "Stop" else "Start")
                    Text(if (tracking) " Stop" else " Start", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { /* non-cancelable, like Plees */ },
            title = { Text("Delete all sleeps?") },
            text = { Text("Are you sure you want to delete all sleeps? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteAll = false
                        scope.launch(Dispatchers.IO) { store.deleteAllSleeps() }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Yes") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("No") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepRow(sleep: SleepEntity, settings: AppSettings, awakeMs: Long?, onClick: () -> Unit, onDelete: () -> Unit) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart || value == SwipeToDismissBoxValue.StartToEnd) {
                onDelete()
                false // snackbar Undo owns the restore; keep row until data updates
            } else true
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Started on ${formatTimestamp(sleep.startMs, settings.compactView)}", style = MaterialTheme.typography.bodyMedium)
                Text("Stopped on ${formatTimestamp(sleep.stopMs, settings.compactView)}", style = MaterialTheme.typography.bodyMedium)
                Text("Slept for ${formatDuration(sleep.lengthMs, settings.compactView)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (awakeMs != null) Text("Awake for ${formatDuration(awakeMs, settings.compactView)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (sleep.wakes > 0) Text("Times woken up: ${sleep.wakes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (settings.showRatingInList && (sleep.rating > 0 || sleep.comment.isNotBlank())) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        if (sleep.rating > 0) {
                            Row {
                                for (i in 1..5) {
                                    Box(modifier = Modifier.size(18.dp)) {
                                        Icon(if (i <= sleep.rating) Icons.Filled.Star else Icons.Filled.StarBorder, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        if (sleep.comment.isNotBlank()) Text("  ✎ note", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (sleep.comment.isNotBlank() && !settings.showRatingInList) {
                    Text("✎ ${sleep.comment.take(60)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun SleepEditScreen(nav: NavController, sid: Int) {
    val store = AppStore.get()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAdd = sid == 0
    val initialSleep = remember(sid) {
        if (isAdd) null else store.sleeps.value.firstOrNull { it.sid == sid }
    }
    var loaded by remember { mutableStateOf(isAdd || initialSleep != null) }
    var startLdt by remember {
        mutableStateOf(
            when {
                initialSleep != null -> msToLocalDateTime(initialSleep.startMs)
                isAdd -> LocalDateTime.now().minusHours(8)
                else -> LocalDateTime.now()
            }
        )
    }
    var stopLdt by remember {
        mutableStateOf(if (initialSleep != null) msToLocalDateTime(initialSleep.stopMs) else LocalDateTime.now())
    }
    var rating by remember { mutableIntStateOf(initialSleep?.rating ?: 0) }
    var wakesText by remember { mutableStateOf(initialSleep?.wakes?.toString() ?: "0") }
    var comment by remember { mutableStateOf(initialSleep?.comment ?: "") }
    var showDelete by remember { mutableStateOf(false) }
    val invalid = !stopLdt.isAfter(startLdt)
    var deleting by remember { mutableStateOf(false) }

    LaunchedEffect(sid) {
        if (!isAdd && initialSleep == null) {
            val s = withContext(Dispatchers.IO) { store.db.sleepDao().getById(sid) }
            if (s != null) {
                startLdt = msToLocalDateTime(s.startMs)
                stopLdt = msToLocalDateTime(s.stopMs)
                rating = s.rating
                wakesText = s.wakes.toString()
                comment = s.comment
            }
            loaded = true
        }
    }

    fun toMs(ldt: LocalDateTime): Long = ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val currentEntity = remember(sid, startLdt, stopLdt, rating, wakesText, comment, invalid, isAdd, loaded, deleting) {
        if (isAdd || !loaded || invalid || deleting) null
        else SleepEntity(
            sid = sid,
            startMs = toMs(startLdt), stopMs = toMs(stopLdt),
            rating = rating.coerceIn(0, 5),
            comment = comment,
            wakes = wakesText.toIntOrNull() ?: 0
        )
    }
    val latestEntity by rememberUpdatedState(currentEntity)
    var lastSaved by remember(sid) { mutableStateOf(initialSleep) }

    // Debounced auto-save so typing comments doesn't hammer SQLite on every keystroke.
    LaunchedEffect(currentEntity) {
        val entity = currentEntity ?: return@LaunchedEffect
        if (entity == lastSaved) return@LaunchedEffect
        delay(250)
        store.upsertSleep(entity)
        lastSaved = entity
    }
    // Flush any pending valid edit immediately if leaving the screen before the debounce completes.
    DisposableEffect(sid) {
        onDispose {
            val pending = latestEntity
            if (pending != null && pending != lastSaved) {
                store.scope.launch { store.upsertSleep(pending) }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar(if (isAdd) "Add sleep" else "Sleep #$sid", onBack = { nav.popBackStack() })
        if (!loaded) {
            Text("Loading…", modifier = Modifier.padding(top = 12.dp))
            return@Column
        }
        Text("Start", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DatePickerField("Start date", startLdt.toLocalDate(), { startLdt = startLdt.with(it) }, Modifier.weight(1f))
            TimePickerField("Start time", startLdt.toLocalTime(), { startLdt = startLdt.with(it) }, showNowButton = true, modifier = Modifier.weight(1f))
        }
        Text("Stop", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DatePickerField("Stop date", stopLdt.toLocalDate(), { stopLdt = stopLdt.with(it) }, Modifier.weight(1f))
            TimePickerField("Stop time", stopLdt.toLocalTime(), { stopLdt = stopLdt.with(it) }, showNowButton = true, modifier = Modifier.weight(1f))
        }
        if (invalid) {
            Text("Stop is not after start — fix the times to save.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
        } else {
            Text("Duration: ${formatDuration(toMs(stopLdt) - toMs(startLdt))}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }

        Text("Quality rating", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (i in 1..5) {
                IconButton(onClick = { rating = i }) {
                    Icon(
                        if (i <= rating) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = "$i stars",
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            if (rating > 0) TextButton(onClick = { rating = 0 }) { Text("Clear (unrated)") }
        }

        OutlinedTextField(
            value = wakesText,
            onValueChange = { wakesText = it.filter { c -> c.isDigit() }.take(4) },
            label = { Text("Times woken up") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = comment,
            onValueChange = { comment = it },
            label = { Text("Comment") },
            placeholder = { Text("How was it? Dreams, notes…") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Changes save automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (isAdd) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    if (invalid) {
                        Toast.makeText(context, "Stop is not after start.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val entity = SleepEntity(
                        startMs = toMs(startLdt), stopMs = toMs(stopLdt),
                        rating = rating.coerceIn(0, 5), comment = comment,
                        wakes = wakesText.toIntOrNull() ?: 0
                    )
                    scope.launch(Dispatchers.IO) {
                        store.insertSleep(entity)
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Sleep added", Toast.LENGTH_SHORT).show()
                            nav.popBackStack()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Add sleep") }
        } else {
            Spacer(Modifier.height(18.dp))
            OutlinedButton(
                onClick = { showDelete = true },
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Filled.Delete, null); Text(" Delete this sleep")
            }
            Text("You can also swipe a sleep in the list to delete it (with Undo).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete this sleep?") },
            text = { Text("This entry will be permanently removed.") },
            confirmButton = {
                Button(onClick = {
                    showDelete = false
                    deleting = true
                    scope.launch(Dispatchers.IO) {
                        store.deleteSleep(sid)
                        withContext(Dispatchers.Main) { nav.popBackStack() }
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SleepStatsScreen(nav: NavController) {
    val store = AppStore.get()
    val sleeps by store.sleeps.collectAsStateWithLifecycle()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Statistics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = { nav.navigate("sleep/graphs") }) { Icon(Icons.Filled.ShowChart, "Graphs") }
            IconButton(onClick = { nav.popBackStack() }) { Text("Back", style = MaterialTheme.typography.labelLarge) }
        }
        if (sleeps.isEmpty()) {
            EmptyState("No sleeps tracked yet.")
            return@Column
        }
        listOf(7 to "Last week", 14 to "Last two weeks", 30 to "Last month", 365 to "Last year", 0 to "All time").forEach { (days, label) ->
            val dash = remember(sleeps, days, settings) {
                sleepDashboardForWindow(sleeps, days, settings.useMedian, settings.ignoreEmptyDays)
            }
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Sleeps", "${dash.count}", "", Modifier.weight(1f))
                if (settings.showAverageSleepDurations) StatCard("Average", dash.averageSleepMs?.let { formatDuration(it, settings.compactView) } ?: "—", "per sleep", Modifier.weight(1f))
                if (settings.showAverageDailySums) StatCard(if (settings.useMedian) "Daily (median)" else "Daily", dash.dailyAverageMs?.let { formatDuration(it, settings.compactView) } ?: "—", "per day", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun SleepGraphsScreen(nav: NavController) {
    val store = AppStore.get()
    val sleeps by store.sleeps.collectAsStateWithLifecycle()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)
    var chartType by remember { mutableStateOf(SleepGraphType.LENGTH) }
    val series = remember(sleeps, settings.sleepDashboardDuration, settings.idealSleepHours) {
        val after = afterMsFor(settings.sleepDashboardDuration)
        val filtered = sleeps.filter { it.stopMs > after }
        sleepDaySeries(filtered, settings.idealSleepHours.toDouble())
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Graphs", onBack = { nav.popBackStack() })
        Text("Window: ${dashboardLabel(settings.sleepDashboardDuration)} (from Dashboard setting) • day = stop date", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(modifier = Modifier.padding(vertical = 10.dp).then(Modifier.fillMaxWidth()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Wrap-style selector via scrollable chips row simulation: two rows
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepGraphType.entries.take(3).forEach { t -> ChipRowOption(t.label, chartType == t) { chartType = t } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepGraphType.entries.drop(3).forEach { t -> ChipRowOption(t.label, chartType == t) { chartType = t } }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (series.dates.isEmpty()) {
            EmptyState("No sleeps in this window yet.")
        } else {
            val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
            fun pts(values: List<Double>) = series.dates.mapIndexed { i, d -> ChartPoint(d.format(fmt), values.getOrNull(i)) }
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(chartType.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        when (chartType) {
                            SleepGraphType.DEFICIT -> "Per-day length − ideal (${settings.idealSleepHours}h) and cumulative total (hours)."
                            SleepGraphType.LENGTH -> "Hours slept per day and cumulative moving average."
                            SleepGraphType.START -> "Earliest start time-of-day (hours) and cumulative average."
                            SleepGraphType.STOP -> "Latest stop time-of-day (hours) and cumulative average."
                            SleepGraphType.RATING -> "Per-day average star rating (unrated counts as 0)."
                            SleepGraphType.VARIANCE -> "Cumulative variance of daily lengths (hours²) and standard deviation (hours)."
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    when (chartType) {
                        SleepGraphType.DEFICIT -> LineChart(pts(series.deficit), secondSeries = series.cumulativeDeficit, yFormat = { "%.1f".format(it) })
                        SleepGraphType.LENGTH -> LineChart(pts(series.lengthHours), secondSeries = series.cumulativeAvgLength, yFormat = { "%.1f".format(it) })
                        SleepGraphType.START -> LineChart(pts(series.startOffsetHours), secondSeries = cumulativeAverage(series.startOffsetHours), yMin = 0.0, yMax = 24.0, yFormat = { "%.0f".format(it) })
                        SleepGraphType.STOP -> LineChart(pts(series.stopOffsetHours), secondSeries = cumulativeAverage(series.stopOffsetHours), yMin = 0.0, yMax = 24.0, yFormat = { "%.0f".format(it) })
                        SleepGraphType.RATING -> LineChart(pts(series.rating), yMin = 0.0, yMax = 5.0, yFormat = { "%.0f".format(it) })
                        SleepGraphType.VARIANCE -> LineChart(pts(series.variance), secondSeries = series.stdDev, yFormat = { "%.1f".format(it) })
                    }
                    Text("Orange line = cumulative/second series.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
            // Summary numbers
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Days", "${series.dates.size}", "with sleep", Modifier.weight(1f))
                StatCard("Avg length", "%.1fh".format(series.cumulativeAvgLength.lastOrNull() ?: 0.0), "cumulative avg", Modifier.weight(1f))
                StatCard("Deficit total", "%.1fh".format(series.cumulativeDeficit.lastOrNull() ?: 0.0), "vs ideal", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
