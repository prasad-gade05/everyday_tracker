package com.everydaytracker.app.ui.mood

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.habits.fmtLocal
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
import com.everydaytracker.app.mood.moodVsSleep
import com.everydaytracker.app.mood.personPatternDeltas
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
    val items by store.moodItems.collectAsStateWithLifecycle()
    val today = todayLocal()
    val curStreak = remember(items, today) { currentMoodStreak(items, today) }
    val longStreak = remember(items) { longestMoodStreak(items) }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Statistics", onBack = { nav.popBackStack() })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Current streak", "${curStreak}d", "days in a row ending today", Modifier.weight(1f))
            StatCard("Longest streak", "${longStreak}d", "best run ever", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { nav.navigate("mood/stats/month/${YearMonth.now()}") }, modifier = Modifier.weight(1f)) { Text("Month") }
            OutlinedButton(onClick = { nav.navigate("mood/stats/year/${today.year}") }, modifier = Modifier.weight(1f)) { Text("Year") }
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

private data class RefPeakStats(
    val counts: Map<String, Int>,
    val peaks: List<Triple<String, Double, Int>>
)

@Composable
private fun HighlightsContent(highlightsOnly: Boolean) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle()
    val tagIdsByItem by store.moodTagIdsByItem.collectAsStateWithLifecycle()
    val personIdsByItem by store.moodPersonIdsByItem.collectAsStateWithLifecycle()
    val tagById by store.tagById.collectAsStateWithLifecycle()
    val personById by store.personById.collectAsStateWithLifecycle()
    val sleeps by store.sleeps.collectAsStateWithLifecycle()
    val sleepByDate by store.sleepQualityByDate.collectAsStateWithLifecycle()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)
    val today = todayLocal()

    val unlocked = remember(items) { highlightsUnlocked(items) }
    if (!unlocked) {
        val inWindow = remember(items) {
            val from = System.currentTimeMillis() - 14L * 24 * 3600 * 1000
            items.count { it.dateTimeMs >= from }
        }
        StatsCard("Highlights are locked") {
            Text(
                "Log ${7 - inWindow} more ${if (7 - inWindow == 1) "entry" else "entries"} in the last 14 days to unlock your mood highlights.",
                style = MaterialTheme.typography.bodyLarge
            )
        }
        return
    }

    val moodPoints = remember(items, today) {
        dailyMoodSeries(items, 14, today).map { (d, v) -> ChartPoint(fmtLocal(d, "MMM d"), v) }
    }
    val sleepPoints = remember(sleepByDate, today) {
        if (sleepByDate.isEmpty()) emptyList()
        else (0 until 14).map { i ->
            val d = today.minusDays((13 - i).toLong())
            ChartPoint(fmtLocal(d, "MMM d"), sleepByDate[d.toDateStr()]?.numeric?.toDouble())
        }
    }
    val emotionCounts = remember(items) { emotionCounts(items) }
    val moodDist = remember(items) {
        val countsArr = IntArray(7)
        var sum = 0
        for (it in items) {
            val n = MoodRating.fromKey(it.rating).numeric
            countsArr[n]++
            sum += n
        }
        val avg = if (items.isEmpty()) 0.0 else sum.toDouble() / items.size
        val topCount = countsArr.maxOrNull() ?: 0
        Triple(avg, countsArr, items.isNotEmpty() && topCount.toFloat() / items.size > 0.6f)
    }
    val daysInfo = remember(items, sleepByDate) {
        val days = groupByDay(items, sleepByDate)
        val pos = days.filter { it.ratingAvg != null && it.ratingAvg >= 4.0 }
        val neg = days.filter { it.ratingAvg != null && it.ratingAvg < 3.0 }
        Pair(pos, neg)
    }
    // Single-pass O(I + IT) tag stats & peaks (replaces O(T * I * IT)).
    val tagStats = remember(items, tagIdsByItem, moodDist.first) {
        val overallAvg = moodDist.first
        val counts = HashMap<String, Int>()
        val sums = HashMap<String, Int>()
        for (item in items) {
            val tids = tagIdsByItem[item.id] ?: continue
            val n = MoodRating.fromKey(item.rating).numeric
            for (tid in tids) {
                counts[tid] = (counts[tid] ?: 0) + 1
                sums[tid] = (sums[tid] ?: 0) + n
            }
        }
        val peaks = counts.entries.map { (tid, c) ->
            val avg = (sums[tid] ?: 0).toDouble() / c
            Triple(tid, avg - overallAvg, c)
        }.sortedByDescending { abs(it.second) }.take(5)
        RefPeakStats(counts, peaks)
    }
    // Single-pass O(I + IP) person stats & peaks (replaces O(P * I * IP)).
    val personStats = remember(items, personIdsByItem, moodDist.first) {
        val overallAvg = moodDist.first
        val counts = HashMap<String, Int>()
        val sums = HashMap<String, Int>()
        for (item in items) {
            val pids = personIdsByItem[item.id] ?: continue
            val n = MoodRating.fromKey(item.rating).numeric
            for (pid in pids) {
                counts[pid] = (counts[pid] ?: 0) + 1
                sums[pid] = (sums[pid] ?: 0) + n
            }
        }
        val peaks = counts.entries.mapNotNull { (pid, c) ->
            val delta = (sums[pid] ?: 0).toDouble() / c - overallAvg
            if (abs(delta) >= 0.5) Triple(pid, delta, c) else null
        }.sortedByDescending { abs(it.second) }.take(5)
        RefPeakStats(counts, peaks)
    }
    val (longAvg, shortAvg) = remember(items, sleeps) { moodVsSleep(items, sleeps) }

    StatsCard("Mood — last 14 days") {
        LineChart(moodPoints, yMin = 0.0, yMax = 6.0, yFormat = { MoodRating.fromNumeric(it.roundToInt()).numeric.toString() })
    }
    if (sleepByDate.isNotEmpty()) {
        StatsCard("Sleep quality — last 14 days (from tracker)") {
            LineChart(sleepPoints, yMin = 0.0, yMax = 4.0, yFormat = { it.roundToInt().toString() })
            Text("0 = very bad … 4 = very good, derived from your tracked sleep.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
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
    StatsCard("Average mood", highlighted = moodDist.third) {
        if (items.isEmpty()) Text("No entries yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            val avg = moodDist.first
            val countsArr = moodDist.second
            val avgRating = MoodRating.fromNumeric(avg.roundToInt())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(MoodColors.colorFor(settings.moodScale, avgRating)))
                Text(" ${avgRating.label} (${"%.1f".format(avg)} / 6)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            MoodRating.entries.forEach { r ->
                val c = countsArr[r.numeric]
                if (c > 0) ProgressBarRow(r.label, (c * 100f / items.size).roundToInt(), "$c (${(c * 100f / items.size).roundToInt()}%)", MoodColors.colorFor(settings.moodScale, r))
            }
        }
    }
    val posDays = daysInfo.first
    val negDays = daysInfo.second
    StatsCard("Mood peaks", highlighted = posDays.size >= 2 || negDays.size >= 2) {
        Text("Good days (avg Good or better): ${posDays.size}", style = MaterialTheme.typography.bodyLarge)
        if (posDays.isNotEmpty()) Text(posDays.takeLast(5).joinToString(", ") { fmtLocal(it.date, "MMM d") }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text("Hard days (avg below Neutral): ${negDays.size}", style = MaterialTheme.typography.bodyLarge)
        if (negDays.isNotEmpty()) Text(negDays.takeLast(5).joinToString(", ") { fmtLocal(it.date, "MMM d") }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    StatsCard("Tags") {
        if (tagStats.counts.isEmpty()) Text("No tags used yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            val max = tagStats.counts.values.max()
            tagStats.counts.entries.sortedByDescending { it.value }.take(10).forEach { (tid, c) ->
                val t = tagById[tid]
                ProgressBarRow(t?.title ?: tid, (c * 100f / max).roundToInt(), "$c", t?.let { MoodColors.tagColor(it.color) } ?: MaterialTheme.colorScheme.primary)
            }
            if (tagStats.peaks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Mood with tag vs your average:", style = MaterialTheme.typography.labelLarge)
                tagStats.peaks.forEach { (tid, delta, c) ->
                    val name = tagById[tid]?.title ?: tid
                    Text("$name: ${if (delta >= 0) "+" else ""}${"%.1f".format(delta)} ($c entries)${if (c > 5) " ★" else ""}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    StatsCard("People") {
        if (personStats.counts.isEmpty()) Text("No people added to entries yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            val max = personStats.counts.values.max()
            personStats.counts.entries.sortedByDescending { it.value }.take(10).forEach { (pid, c) ->
                ProgressBarRow(personById[pid]?.name ?: pid, (c * 100f / max).roundToInt(), "$c")
            }
            if (personStats.peaks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("People who shift your mood most:", style = MaterialTheme.typography.labelLarge)
                personStats.peaks.forEach { (pid, delta, c) ->
                    Text("${personById[pid]?.name ?: pid}: ${if (delta >= 0) "+" else ""}${"%.1f".format(delta)} ($c entries)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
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
    val items by store.moodItems.collectAsStateWithLifecycle()
    val tagIdsByItem by store.moodTagIdsByItem.collectAsStateWithLifecycle()
    val tags by store.tags.collectAsStateWithLifecycle()
    var ym by remember { mutableStateOf(runCatching { YearMonth.parse(ymStr) }.getOrElse { YearMonth.now() }) }

    val reports = remember(ym, items, tagIdsByItem, tags) {
        val cur = monthReport(ym, items, tagIdsByItem, tags)
        val prev = monthReport(ym.minusMonths(1), items, tagIdsByItem, tags)
        val nextPrefix = "${ym.plusMonths(1).year}-%02d-".format(ym.plusMonths(1).monthValue)
        val hasNext = items.any { it.date.startsWith(nextPrefix) }
        val byDate = items.groupBy { it.date }
        val daysInMonth = ym.lengthOfMonth()
        val points = (1..daysInMonth).map { d ->
            val date = ym.atDay(d)
            val list = byDate[date.toDateStr()]
            val avg = if (list.isNullOrEmpty()) null else list.sumOf { MoodRating.fromKey(it.rating).numeric }.toDouble() / list.size
            ChartPoint(fmtLocal(date, "MMM d"), avg)
        }
        Triple(Triple(cur, prev, hasNext), points, prev.entries > 0)
    }
    val (report, prev, hasNext) = reports.first
    val points = reports.second
    val hasPrev = reports.third
    val prevMonthLabel = remember(ym) { fmtMonthYear(ym.minusMonths(1)) }

    fun delta(v: Double, p: Double): String = if (!hasPrev) "vs —" else {
        val d = v - p
        val arrow = when { d > 0.01 -> "▲"; d < -0.01 -> "▼"; else -> "•" }
        "$arrow ${"%.1f".format(abs(d))} vs $prevMonthLabel"
    }
    fun deltaInt(v: Int, p: Int): String = if (!hasPrev) "vs —" else {
        val d = v - p
        val arrow = when { d > 0 -> "▲"; d < 0 -> "▼"; else -> "•" }
        "$arrow $d vs $prevMonthLabel"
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
    val items by store.moodItems.collectAsStateWithLifecycle()
    val tagIdsByItem by store.moodTagIdsByItem.collectAsStateWithLifecycle()
    val tagById by store.tagById.collectAsStateWithLifecycle()
    var yr by remember { mutableIntStateOf(year) }
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)

    val yearData = remember(items, yr, tagIdsByItem) {
        val prefix = "$yr-"
        val yearItems = items.filter { it.date.startsWith(prefix) }
        val days = groupByDay(yearItems, emptyMap())
        val dayByDate = days.associateBy { it.date.toDateStr() }
        val byMonth = days.groupBy { it.date.monthValue }
            .mapValues { (_, v) -> v.mapNotNull { it.ratingAvg }.average() }
            .filter { !it.value.isNaN() }
        val ratingCounts = IntArray(7)
        val tagCounts = HashMap<String, Int>()
        for (item in yearItems) {
            ratingCounts[MoodRating.fromKey(item.rating).numeric]++
            tagIdsByItem[item.id]?.forEach { tid -> tagCounts[tid] = (tagCounts[tid] ?: 0) + 1 }
        }
        val emotionCounts = emotionCounts(yearItems)
        val monthlyPoints = (1..12).map { m -> ChartPoint(fmtLocal(LocalDate.of(yr, m, 1), "MMM"), byMonth[m]) }
        Triple(
            Triple(yearItems, dayByDate, byMonth),
            Triple(ratingCounts, tagCounts.entries.sortedByDescending { it.value }.take(8), emotionCounts.entries.sortedByDescending { it.value }.take(8)),
            monthlyPoints
        )
    }
    val (yearItems, dayByDate, byMonth) = yearData.first
    val (ratingCounts, topTags, topEmotions) = yearData.second
    val monthlyPoints = yearData.third
    val bestMonth = remember(byMonth) { byMonth.maxByOrNull { it.value } }
    val worstMonth = remember(byMonth) { if (byMonth.size > 1) byMonth.minByOrNull { it.value } else null }
    val startMonday = remember(yr) {
        val jan1 = LocalDate.of(yr, 1, 1)
        jan1.minusDays(((jan1.dayOfWeek.value + 6) % 7).toLong())
    }
    var selected by remember(yr) { mutableStateOf<LocalDate?>(null) }
    val emptyCellColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val density = LocalDensity.current

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Year report", onBack = { nav.popBackStack() })
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { yr-- }) { Icon(Icons.Filled.ChevronLeft, "Previous year") }
            Text("$yr in pixels", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { yr++ }) { Icon(Icons.Filled.ChevronRight, "Next year") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Best month", bestMonth?.let { "${fmtLocal(LocalDate.of(yr, it.key, 1), "MMMM")} (${"%.1f".format(it.value)})" } ?: "—", "highest average mood", Modifier.weight(1f))
            StatCard("Hardest month", worstMonth?.let { "${fmtLocal(LocalDate.of(yr, it.key, 1), "MMMM")} (${"%.1f".format(it.value)})" } ?: "—", "lowest average mood", Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        StatsCard("Mood counts") {
            MoodRating.entries.forEach { r ->
                val c = ratingCounts[r.numeric]
                if (c > 0) ProgressBarRow(r.label, if (yearItems.isNotEmpty()) (c * 100f / yearItems.size).roundToInt() else 0, "$c")
            }
            if (yearItems.isEmpty()) Text("No entries in $yr.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Single Canvas replaces 54 * 7 = 378 nested Box composables.
        StatsCard("Year in pixels") {
            val cellDp = 13.dp
            val gapDp = 3.dp
            val stepPx = with(density) { (cellDp + gapDp).toPx() }
            val gridW = cellDp * 54 + gapDp * 53
            val gridH = cellDp * 7 + gapDp * 6
            val scale = settings.moodScale
            Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Canvas(
                    modifier = Modifier.width(gridW).height(gridH)
                        .pointerInput(startMonday, yr) {
                            detectTapGestures { offset ->
                                val week = (offset.x / stepPx).toInt().coerceIn(0, 53)
                                val dow = (offset.y / stepPx).toInt().coerceIn(0, 6)
                                val d = startMonday.plusDays((week * 7 + dow).toLong())
                                if (d.year == yr) selected = d
                            }
                        }
                ) {
                    val sz = cellDp.toPx()
                    val step = (cellDp + gapDp).toPx()
                    val cr = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    for (week in 0 until 54) {
                        val x = week * step
                        for (dow in 0 until 7) {
                            val date = startMonday.plusDays((week * 7 + dow).toLong())
                            val inYear = date.year == yr
                            val day = if (inYear) dayByDate[date.toDateStr()] else null
                            val base = day?.ratingAvg?.let { MoodColors.colorFor(scale, MoodRating.fromNumeric(it.roundToInt())) } ?: emptyCellColor
                            val color = if (inYear) base else base.copy(alpha = 0.25f)
                            drawRoundRect(color = color, topLeft = Offset(x, dow * step), size = Size(sz, sz), cornerRadius = cr)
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
            LineChart(monthlyPoints, yMin = 0.0, yMax = 6.0)
        }
        StatsCard("Most used tags") {
            if (topTags.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else topTags.forEach { (tid, c) -> Text("${tagById[tid]?.title ?: tid} — $c", style = MaterialTheme.typography.bodyLarge) }
        }
        StatsCard("Most used emotions") {
            if (topEmotions.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else topEmotions.forEach { (k, c) -> Text("${EMOTION_BY_KEY[k]?.label ?: k} — $c", style = MaterialTheme.typography.bodyLarge) }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
fun MoodRecapsScreen(nav: NavController) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle()
    val tagIdsByItem by store.moodTagIdsByItem.collectAsStateWithLifecycle()
    val personIdsByItem by store.moodPersonIdsByItem.collectAsStateWithLifecycle()
    val tags by store.tags.collectAsStateWithLifecycle()
    val people by store.people.collectAsStateWithLifecycle()
    var yr by remember { mutableIntStateOf(LocalDate.now().year) }

    val recapData = remember(items, yr) {
        val prefix = "$yr-"
        val yearItems = items.filter { it.date.startsWith(prefix) }
        val days = groupByDay(yearItems, emptyMap())
        val byMonth = days.groupBy { it.date.monthValue }
            .mapValues { (_, v) -> v.mapNotNull { it.ratingAvg }.average() }
            .filter { !it.value.isNaN() }
        val best = byMonth.maxByOrNull { it.value }
        val worst = byMonth.minByOrNull { it.value }
        Pair(Pair(yearItems.size, days.size), Pair(best, worst))
    }
    val (entryCount, dayCount) = recapData.first
    val (bestMonth, worstMonth) = recapData.second
    val tagRows = remember(items, yr, tags, tagIdsByItem) { moodPatternDeltas(items, tagIdsByItem, tags, yr) }
    val personRows = remember(items, yr, people, personIdsByItem) { personPatternDeltas(items, personIdsByItem, people, yr) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Recaps", onBack = { nav.popBackStack() })
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { yr-- }) { Icon(Icons.Filled.ChevronLeft, "Previous year") }
            Text("$yr recap", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { yr++ }) { Icon(Icons.Filled.ChevronRight, "Next year") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Days logged", "$dayCount", "check-in days in $yr", Modifier.weight(1f))
            StatCard("Entries", "$entryCount", "total check-ins", Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        StatsCard("Best & hardest month") {
            Text("Best: ${bestMonth?.let { fmtLocal(LocalDate.of(yr, it.key, 1), "MMMM") } ?: "—"}", style = MaterialTheme.typography.bodyLarge)
            Text("Hardest: ${worstMonth?.let { fmtLocal(LocalDate.of(yr, it.key, 1), "MMMM") } ?: "—"}", style = MaterialTheme.typography.bodyLarge)
        }
        StatsCard("What moves your mood") {
            if (dayCount < 40) {
                Text("Needs at least 40 check-in days in $yr to spot patterns (you have $dayCount). Keep logging!", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (tagRows.isEmpty()) {
                Text("No strong tag patterns yet this year.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                tagRows.forEach { r ->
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
            if (personRows.isEmpty()) {
                Text("Not enough shared days yet (needs people in 5+ entries).", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                personRows.forEach { r ->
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
