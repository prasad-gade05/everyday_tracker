package com.everydaytracker.app.ui.mood

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.habits.fmtLocal
import com.everydaytracker.app.habits.parseLocalDateOrNull
import com.everydaytracker.app.habits.toDateStr
import com.everydaytracker.app.habits.todayLocal
import com.everydaytracker.app.mood.EMOTION_BY_KEY
import com.everydaytracker.app.mood.MoodRating
import com.everydaytracker.app.mood.currentMoodStreak
import com.everydaytracker.app.mood.dailyMoodSeries
import com.everydaytracker.app.mood.emotionCounts
import com.everydaytracker.app.mood.fmtMonthYear
import com.everydaytracker.app.mood.groupByDay
import com.everydaytracker.app.mood.highlightsUnlocked
import com.everydaytracker.app.mood.longestMoodStreak
import com.everydaytracker.app.mood.monthReport
import com.everydaytracker.app.mood.moodPatternDeltas
import com.everydaytracker.app.mood.personPatternDeltas
import com.everydaytracker.app.mood.sleepQualityByDate
import com.everydaytracker.app.settings.AppSettings
import com.everydaytracker.app.ui.common.ChartPoint
import com.everydaytracker.app.ui.common.LineChart
import com.everydaytracker.app.ui.common.ProgressBarRow
import com.everydaytracker.app.ui.common.ScreenTopBar
import com.everydaytracker.app.ui.common.StatCard
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun StatsCard(title: String, highlighted: Boolean = false, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (highlighted) Text("★ Highlight", style = MaterialTheme.typography.labelMedium, color = Color(0xFFD97706))
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun MoodStatsScreen(nav: NavController) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val sleeps by store.sleeps.collectAsStateWithLifecycle(initialValue = emptyList())
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Statistics", onBack = { nav.popBackStack() })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Current streak", "${currentMoodStreak(items)}d", "days in a row ending today", Modifier.weight(1f))
            StatCard("Longest streak", "${longestMoodStreak(items)}d", "best run ever", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { nav.navigate("mood/stats/month/${YearMonth.now()}") }, modifier = Modifier.weight(1f)) { Text("Month") }
            OutlinedButton(onClick = { nav.navigate("mood/stats/year/${LocalDate.now().year}") }, modifier = Modifier.weight(1f)) { Text("Year") }
            OutlinedButton(onClick = { nav.navigate("mood/recaps") }, modifier = Modifier.weight(1f)) { Text("Recaps") }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { nav.navigate("mood/stats/highlights") }, modifier = Modifier.fillMaxWidth()) { Text("All highlight cards") }
        Spacer(Modifier.height(14.dp))
        HighlightsContent(highlightsOnly = false)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun MoodHighlightsAllScreen(nav: NavController) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("All highlights", onBack = { nav.popBackStack() })
        HighlightsContent(highlightsOnly = true)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HighlightsContent(highlightsOnly: Boolean) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val itemTags by store.moodItemTags.collectAsStateWithLifecycle(initialValue = emptyList())
    val itemPeople by store.moodItemPeople.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by store.tags.collectAsStateWithLifecycle(initialValue = emptyList())
    val people by store.people.collectAsStateWithLifecycle(initialValue = emptyList())
    val sleeps by store.sleeps.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val today = todayLocal()

    val unlocked = remember(items) { highlightsUnlocked(items) }
    if (!unlocked) {
        val from = System.currentTimeMillis() - 14L * 24 * 3600 * 1000
        val inWindow = items.count { it.dateTimeMs >= from }
        StatsCard("Highlights are locked") {
            Text(
                "Log ${7 - inWindow} more ${if (7 - inWindow == 1) "entry" else "entries"} in the last 14 days to unlock your mood highlights.",
                style = MaterialTheme.typography.bodyLarge
            )
        }
        return
    }

    val tagIdsByItem = remember(itemTags) { itemTags.groupBy({ it.itemId }) { it.tagId } }
    val personIdsByItem = remember(itemPeople) { itemPeople.groupBy({ it.itemId }) { it.personId } }

    // Mood chart (14d)
    StatsCard("Mood — last 14 days") {
        val points = dailyMoodSeries(items, 14, today).map { (d, v) -> ChartPoint(fmtLocal(d, "MMM d"), v) }
        LineChart(points, yMin = 0.0, yMax = 6.0, yFormat = { MoodRating.fromNumeric(it.roundToInt()).numeric.toString() })
    }
    // Sleep chart from tracker
    val sleepByDate = remember(sleeps) { sleepQualityByDate(sleeps) }
    if (sleepByDate.isNotEmpty()) {
        StatsCard("Sleep quality — last 14 days (from tracker)") {
            val points = (0 until 14).map { i ->
                val d = today.minusDays((13 - i).toLong())
                ChartPoint(fmtLocal(d, "MMM d"), sleepByDate[d.toDateStr()]?.numeric?.toDouble())
            }
            LineChart(points, yMin = 0.0, yMax = 4.0, yFormat = { it.roundToInt().toString() })
            Text("0 = very bad … 4 = very good, derived from your tracked sleep.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    // Emotions distribution
    val emotionCounts = remember(items) { emotionCounts(items) }
    if (emotionCounts.size > 3 || !highlightsOnly) {
        StatsCard("Emotions") {
            if (emotionCounts.isEmpty()) Text("No emotions logged yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                val max = emotionCounts.values.max()
                emotionCounts.entries.sortedByDescending { it.value }.take(10).forEach { (k, c) ->
                    ProgressBarRow(EMOTION_BY_KEY[k]?.label ?: k, (c * 100f / max).roundToInt(), "$c")
                }
            }
        }
    }
    // Mood average
    StatsCard("Average mood", highlighted = items.isNotEmpty() && run {
        val counts = MoodRating.entries.map { r -> items.count { MoodRating.fromKey(it.rating) == r } }
        val topShare = counts.maxOrNull()?.let { it.toFloat() / items.size } ?: 0f
        topShare > 0.6f
    }) {
        if (items.isEmpty()) Text("No entries yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            val avg = items.map { MoodRating.fromKey(it.rating).numeric }.average()
            val avgRating = MoodRating.fromNumeric(avg.roundToInt())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(MoodColors.colorFor(settings.moodScale, avgRating)))
                Text(" ${avgRating.label} (${"%.1f".format(avg)} / 6)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            MoodRating.entries.forEach { r ->
                val c = items.count { MoodRating.fromKey(it.rating) == r }
                if (c > 0) ProgressBarRow(r.label, (c * 100f / items.size).roundToInt(), "$c (${(c * 100f / items.size).roundToInt()}%)", MoodColors.colorFor(settings.moodScale, r))
            }
        }
    }
    // Mood peaks
    val days = remember(items) { groupByDay(items, sleepByDate) }
    val posDays = days.filter { it.ratingAvg != null && it.ratingAvg >= 4.0 }
    val negDays = days.filter { it.ratingAvg != null && it.ratingAvg < 3.0 }
    StatsCard("Mood peaks", highlighted = posDays.size >= 2 || negDays.size >= 2) {
        Text("Good days (avg Good or better): ${posDays.size}", style = MaterialTheme.typography.bodyLarge)
        if (posDays.isNotEmpty()) Text(posDays.takeLast(5).joinToString(", ") { fmtLocal(it.date, "MMM d") }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text("Hard days (avg below Neutral): ${negDays.size}", style = MaterialTheme.typography.bodyLarge)
        if (negDays.isNotEmpty()) Text(negDays.takeLast(5).joinToString(", ") { fmtLocal(it.date, "MMM d") }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    // Tags distribution + peaks
    val tagCounts = remember(items, itemTags) {
        items.flatMap { item -> itemTags.filter { it.itemId == item.id }.map { it.tagId } }.groupingBy { it }.eachCount()
    }
    StatsCard("Tags") {
        if (tagCounts.isEmpty()) Text("No tags used yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            val max = tagCounts.values.max()
            val tagById = tags.associateBy { it.id }
            tagCounts.entries.sortedByDescending { it.value }.take(10).forEach { (tid, c) ->
                val t = tagById[tid]
                ProgressBarRow(t?.title ?: tid, (c * 100f / max).roundToInt(), "$c", t?.let { MoodColors.tagColor(it.color) } ?: MaterialTheme.colorScheme.primary)
            }
            // Tag peaks: mood on entries with tag vs overall
            val overallAvg = items.map { MoodRating.fromKey(it.rating).numeric }.average()
            val peaks = tagCounts.entries.mapNotNull { (tid, c) ->
                val withItems = items.filter { item -> itemTags.any { it.itemId == item.id && it.tagId == tid } }
                if (withItems.isEmpty()) null else Triple(tid, withItems.map { MoodRating.fromKey(it.rating).numeric }.average() - overallAvg, c)
            }.sortedByDescending { abs(it.second) }.take(5)
            if (peaks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Mood with tag vs your average:", style = MaterialTheme.typography.labelLarge)
                peaks.forEach { (tid, delta, c) ->
                    val name = tags.firstOrNull { it.id == tid }?.title ?: tid
                    Text("$name: ${if (delta >= 0) "+" else ""}${"%.1f".format(delta)} (${c} entries)${if (c > 5) " ★" else ""}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    // People distribution + peaks
    val personCounts = remember(items, itemPeople) {
        items.flatMap { item -> itemPeople.filter { it.itemId == item.id }.map { it.personId } }.groupingBy { it }.eachCount()
    }
    StatsCard("People") {
        if (personCounts.isEmpty()) Text("No people added to entries yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            val max = personCounts.values.max()
            val byId = people.associateBy { it.id }
            personCounts.entries.sortedByDescending { it.value }.take(10).forEach { (pid, c) ->
                ProgressBarRow(byId[pid]?.name ?: pid, (c * 100f / max).roundToInt(), "$c")
            }
            val overallAvg = items.map { MoodRating.fromKey(it.rating).numeric }.average()
            val peaks = personCounts.entries.mapNotNull { (pid, c) ->
                val withItems = items.filter { item -> itemPeople.any { it.itemId == item.id && it.personId == pid } }
                if (withItems.isEmpty()) null else Triple(pid, withItems.map { MoodRating.fromKey(it.rating).numeric }.average() - overallAvg, c)
            }.filter { abs(it.second) >= 0.5 }.sortedByDescending { abs(it.second) }.take(5)
            if (peaks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("People who shift your mood most:", style = MaterialTheme.typography.labelLarge)
                peaks.forEach { (pid, delta, c) ->
                    Text("${byId[pid]?.name ?: pid}: ${if (delta >= 0) "+" else ""}${"%.1f".format(delta)} (${c} entries)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    // Cross-module insight
    val (longAvg, shortAvg) = remember(items, sleeps) { com.everydaytracker.app.mood.moodVsSleep(items, sleeps) }
    if (longAvg != null || shortAvg != null) {
        StatsCard("Sleep & mood") {
            if (longAvg != null) Text("After nights ≥ 7h you average ${"%.1f".format(longAvg)} / 6.", style = MaterialTheme.typography.bodyLarge)
            if (shortAvg != null) Text("After nights < 6h you average ${"%.1f".format(shortAvg)} / 6.", style = MaterialTheme.typography.bodyLarge)
            Text("Based on tracked sleep ending on each entry day (needs 7+ days in a group).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MoodMonthScreen(nav: NavController, ymStr: String) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val itemTags by store.moodItemTags.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by store.tags.collectAsStateWithLifecycle(initialValue = emptyList())
    var ym by remember { mutableStateOf(runCatching { YearMonth.parse(ymStr) }.getOrElse { YearMonth.now() }) }
    val tagIdsByItem = remember(itemTags) { itemTags.groupBy({ it.itemId }) { it.tagId } }
    val report = monthReport(ym, items, tagIdsByItem, tags)
    val prev = monthReport(ym.minusMonths(1), items, tagIdsByItem, tags)
    val hasPrev = prev.entries > 0
    val hasNext = monthReport(ym.plusMonths(1), items, tagIdsByItem, tags).entries > 0
    fun delta(v: Double, p: Double): String = if (!hasPrev) "vs —" else {
        val d = v - p
        val arrow = when { d > 0.01 -> "▲"; d < -0.01 -> "▼"; else -> "•" }
        "$arrow ${"%.1f".format(abs(d))} vs ${fmtMonthYear(ym.minusMonths(1))}"
    }
    fun deltaInt(v: Int, p: Int): String = if (!hasPrev) "vs —" else {
        val d = v - p
        val arrow = when { d > 0 -> "▲"; d < 0 -> "▼"; else -> "•" }
        "$arrow $d vs ${fmtMonthYear(ym.minusMonths(1))}"
    }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Month report", onBack = { nav.popBackStack() })
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { ym = ym.minusMonths(1) }, enabled = hasPrev) { Icon(Icons.Filled.ChevronLeft, "Previous month") }
            Text(fmtMonthYear(ym), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { ym = ym.plusMonths(1) }, enabled = hasNext) { Icon(Icons.Filled.ChevronRight, "Next month") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Entries", "${report.entries}", deltaInt(report.entries, prev.entries), Modifier.weight(1f))
            StatCard("Entries / day", "%.1f".format(report.entriesPerDay), delta(report.entriesPerDay, prev.entriesPerDay), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Tags used", "${report.tagsUsed}", deltaInt(report.tagsUsed, prev.tagsUsed), Modifier.weight(1f))
            StatCard("Tags / day", "%.1f".format(report.tagsPerDay), delta(report.tagsPerDay, prev.tagsPerDay), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Words written", "${report.words}", deltaInt(report.words, prev.words), Modifier.weight(1f))
            StatCard("Words / day", "%.1f".format(report.wordsPerDay), delta(report.wordsPerDay, prev.wordsPerDay), Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        StatsCard("Mood chart") {
            val daysInMonth = ym.lengthOfMonth()
            val byDate = items.groupBy { it.date }
            val points = (1..daysInMonth).map { d ->
                val date = ym.atDay(d)
                ChartPoint(fmtLocal(date, "MMM d"), byDate[date.toDateStr()]?.map { MoodRating.fromKey(it.rating).numeric }?.average())
            }
            LineChart(points, yMin = 0.0, yMax = 6.0)
        }
        StatsCard("Mood counts") {
            MoodRating.entries.forEach { r ->
                val c = report.moodCounts[r.numeric] ?: 0
                if (c > 0) ProgressBarRow(r.label, if (report.entries > 0) (c * 100f / report.entries).roundToInt() else 0, "$c")
            }
            if (report.entries == 0) Text("No entries this month.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StatsCard("Most used tags") {
            if (report.mostUsedTags.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else report.mostUsedTags.forEach { (t, c) -> ProgressBarRow(t.title, 0, "$c", MoodColors.tagColor(t.color)); Text("${t.title} — $c", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        StatsCard("Most used emotions") {
            if (report.mostUsedEmotions.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else report.mostUsedEmotions.forEach { (k, c) -> Text("${EMOTION_BY_KEY[k]?.label ?: k} — $c", style = MaterialTheme.typography.bodyLarge) }
        }
        StatsCard("Mood peaks") {
            Text("Good days: ${report.positiveDays} • Hard days: ${report.negativeDays}", style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
fun MoodYearScreen(nav: NavController, year: Int) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val itemTags by store.moodItemTags.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by store.tags.collectAsStateWithLifecycle(initialValue = emptyList())
    var yr by remember { mutableIntStateOf(year) }
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val yearItems = items.filter { parseLocalDateOrNull(it.date)?.year == yr }
    val tagIdsByItem = remember(itemTags) { itemTags.groupBy({ it.itemId }) { it.tagId } }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Year report", onBack = { nav.popBackStack() })
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { yr-- }) { Icon(Icons.Filled.ChevronLeft, "Previous year") }
            Text("$yr in pixels", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { yr++ }) { Icon(Icons.Filled.ChevronRight, "Next year") }
        }
        // Best / worst month
        val days = remember(yearItems) { groupByDay(yearItems, emptyMap()) }
        val byMonth = days.groupBy { it.date.monthValue }.mapValues { (_, v) -> v.mapNotNull { it.ratingAvg }.average() }.filter { !it.value.isNaN() }
        val bestMonth = byMonth.maxByOrNull { it.value }
        val worstMonth = if (byMonth.size > 1) byMonth.minByOrNull { it.value } else null
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Best month", bestMonth?.let { "${fmtLocal(LocalDate.of(yr, it.key, 1), "MMMM")} (${"%.1f".format(it.value)})" } ?: "—", "highest average mood", Modifier.weight(1f))
            StatCard("Hardest month", worstMonth?.let { "${fmtLocal(LocalDate.of(yr, it.key, 1), "MMMM")} (${"%.1f".format(it.value)})" } ?: "—", "lowest average mood", Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        StatsCard("Mood counts") {
            MoodRating.entries.forEach { r ->
                val c = yearItems.count { MoodRating.fromKey(it.rating) == r }
                if (c > 0) ProgressBarRow(r.label, if (yearItems.isNotEmpty()) (c * 100f / yearItems.size).roundToInt() else 0, "$c")
            }
            if (yearItems.isEmpty()) Text("No entries in $yr.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StatsCard("Year in pixels") {
            val dayByDate = days.associateBy { it.date.toDateStr() }
            val jan1 = LocalDate.of(yr, 1, 1)
            val startMonday = jan1.minusDays(((jan1.dayOfWeek.value + 6) % 7).toLong())
            var selected by remember(yr) { mutableStateOf<LocalDate?>(null) }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                for (week in 0 until 54) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(end = 3.dp)) {
                        for (dow in 0 until 7) {
                            val date = startMonday.plusDays((week * 7 + dow).toLong())
                            val inYear = date.year == yr
                            val day = dayByDate[date.toDateStr()]
                            val color = day?.ratingAvg?.let { MoodColors.colorFor(settings.moodScale, MoodRating.fromNumeric(it.roundToInt())) }
                            Box(
                                modifier = Modifier.size(13.dp).clip(RoundedCornerShape(3.dp))
                                    .background(color ?: MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .alpha(if (!inYear) 0.25f else 1f)
                                    .clickable(enabled = inYear) { selected = date }
                            )
                        }
                    }
                }
            }
            selected?.let { d ->
                Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${fmtLocal(d, "EEE, MMM d")} — ${dayByDate[d.toDateStr()]?.ratingAvg?.let { MoodRating.fromNumeric(it.roundToInt()).label } ?: "no entry"}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Button(onClick = { nav.navigate("mood/day/${d.toDateStr()}") }) { Text("Open day") }
                }
            }
            Text("One pixel per day, colored by that day's average mood. Tap a day to open it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
        StatsCard("Monthly mood") {
            val points = (1..12).map { m ->
                val avg = byMonth[m]
                ChartPoint(fmtLocal(LocalDate.of(yr, m, 1), "MMM"), avg)
            }
            LineChart(points, yMin = 0.0, yMax = 6.0)
        }
        val tagCounts = yearItems.flatMap { tagIdsByItem[it.id].orEmpty() }.groupingBy { it }.eachCount()
        val tagById = tags.associateBy { it.id }
        StatsCard("Most used tags") {
            if (tagCounts.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else tagCounts.entries.sortedByDescending { it.value }.take(8).forEach { (tid, c) -> Text("${tagById[tid]?.title ?: tid} — $c", style = MaterialTheme.typography.bodyLarge) }
        }
        StatsCard("Most used emotions") {
            val counts = emotionCounts(yearItems)
            if (counts.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else counts.entries.sortedByDescending { it.value }.take(8).forEach { (k, c) -> Text("${EMOTION_BY_KEY[k]?.label ?: k} — $c", style = MaterialTheme.typography.bodyLarge) }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
fun MoodRecapsScreen(nav: NavController) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val itemTags by store.moodItemTags.collectAsStateWithLifecycle(initialValue = emptyList())
    val itemPeople by store.moodItemPeople.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by store.tags.collectAsStateWithLifecycle(initialValue = emptyList())
    val people by store.people.collectAsStateWithLifecycle(initialValue = emptyList())
    var yr by remember { mutableIntStateOf(LocalDate.now().year) }
    val tagIdsByItem = remember(itemTags) { itemTags.groupBy({ it.itemId }) { it.tagId } }
    val personIdsByItem = remember(itemPeople) { itemPeople.groupBy({ it.itemId }) { it.personId } }
    val yearItems = items.filter { parseLocalDateOrNull(it.date)?.year == yr }
    val days = remember(yearItems) { groupByDay(yearItems, emptyMap()) }
    val byMonth = days.groupBy { it.date.monthValue }.mapValues { (_, v) -> v.mapNotNull { it.ratingAvg }.average() }.filter { !it.value.isNaN() }
    val bestMonth = byMonth.maxByOrNull { it.value }
    val worstMonth = if (byMonth.size > 1) byMonth.minByOrNull { it.value } else byMonth.minByOrNull { it.value }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Recaps", onBack = { nav.popBackStack() })
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { yr-- }) { Icon(Icons.Filled.ChevronLeft, "Previous year") }
            Text("$yr recap", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { yr++ }) { Icon(Icons.Filled.ChevronRight, "Next year") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Days logged", "${days.size}", "check-in days in $yr", Modifier.weight(1f))
            StatCard("Entries", "${yearItems.size}", "total check-ins", Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        StatsCard("Best & hardest month") {
            Text("Best: ${bestMonth?.let { fmtLocal(LocalDate.of(yr, it.key, 1), "MMMM") } ?: "—"}", style = MaterialTheme.typography.bodyLarge)
            Text("Hardest: ${worstMonth?.let { fmtLocal(LocalDate.of(yr, it.key, 1), "MMMM") } ?: "—"}", style = MaterialTheme.typography.bodyLarge)
        }
        StatsCard("What moves your mood") {
            val rows = remember(yearItems, yr, tags, itemTags) { moodPatternDeltas(items, tagIdsByItem, tags, yr) }
            if (days.size < 40) {
                Text("Needs at least 40 check-in days in $yr to spot patterns (you have ${days.size}). Keep logging!", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (rows.isEmpty()) {
                Text("No strong tag patterns yet this year.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                rows.forEach { r ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            "${if (r.delta >= 0) "+" else ""}${"%.2f".format(r.delta)} mood (${r.withCount} days with)",
                            color = if (r.delta >= 0) Color(0xFF059669) else Color(0xFFE11D48),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        StatsCard("People & mood") {
            val rows = remember(yearItems, yr, people, itemPeople) { personPatternDeltas(items, personIdsByItem, people, yr) }
            if (rows.isEmpty()) {
                Text("Not enough shared days yet (needs people in 5+ entries).", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                rows.forEach { r ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            "${if (r.delta >= 0) "+" else ""}${"%.2f".format(r.delta)} mood (${r.withCount} days)",
                            color = if (r.delta >= 0) Color(0xFF059669) else Color(0xFFE11D48),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}
