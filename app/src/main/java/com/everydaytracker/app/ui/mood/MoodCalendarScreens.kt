package com.everydaytracker.app.ui.mood

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.data.MoodItemEntity
import com.everydaytracker.app.habits.fmtLocal
import com.everydaytracker.app.habits.parseLocalDateOrNull
import com.everydaytracker.app.habits.toDateStr
import com.everydaytracker.app.habits.todayLocal
import com.everydaytracker.app.mood.EMOTION_BY_KEY
import com.everydaytracker.app.mood.MenstruationFlow
import com.everydaytracker.app.mood.MoodFilter
import com.everydaytracker.app.mood.MoodRating
import com.everydaytracker.app.mood.deriveSleepQuality
import com.everydaytracker.app.mood.emotionKeys
import com.everydaytracker.app.mood.fmtDateTime
import com.everydaytracker.app.mood.groupByDay
import com.everydaytracker.app.mood.itemMatchesFilter
import com.everydaytracker.app.mood.localDate
import com.everydaytracker.app.mood.timeOfDayLabel
import com.everydaytracker.app.ui.common.ChipRowOption
import com.everydaytracker.app.ui.common.ConfirmDialog
import com.everydaytracker.app.ui.common.EmptyState
import com.everydaytracker.app.ui.common.ScreenTopBar
import com.everydaytracker.app.ui.common.sleepQualityChipText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun MoodCalendarScreen(nav: NavController) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle()
    val tagIdsByItem by store.moodTagIdsByItem.collectAsStateWithLifecycle()
    val personIdsByItem by store.moodPersonIdsByItem.collectAsStateWithLifecycle()
    val tags by store.tags.collectAsStateWithLifecycle()
    val people by store.people.collectAsStateWithLifecycle()
    val tagById by store.tagById.collectAsStateWithLifecycle()
    val personById by store.personById.collectAsStateWithLifecycle()
    val sleepByDate by store.sleepQualityByDate.collectAsStateWithLifecycle()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)
    val scope = rememberCoroutineScope()

    val today = todayLocal()
    var viewedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var filter by remember { mutableStateOf(MoodFilter()) }
    var showFilters by remember { mutableStateOf(false) }

    val dayByDate = remember(items, sleepByDate) {
        groupByDay(items, sleepByDate).associateBy { it.date.toDateStr() }
    }
    val matchingIds = remember(items, tagIdsByItem, personIdsByItem, filter) {
        if (!filter.isActive) null
        else {
            val out = HashSet<String>()
            for (item in items) {
                val ok = itemMatchesFilter(
                    item,
                    tagIdsByItem[item.id]?.toSet() ?: emptySet(),
                    personIdsByItem[item.id]?.toSet() ?: emptySet(),
                    filter
                )
                if (ok) out.add(item.id)
            }
            out
        }
    }

    val timelineSections = remember(items, matchingIds, settings.calendarLayout) {
        if (settings.calendarLayout != "timeline") emptyList()
        else {
            val filtered = if (matchingIds == null) items else items.filter { matchingIds.contains(it.id) }
            filtered.sortedByDescending { it.dateTimeMs }
                .groupBy { parseLocalDateOrNull(it.date)?.let { d -> YearMonth.from(d) } }
                .entries
                .sortedByDescending { it.key }
                .map { (ym, list) -> ym to list }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { nav.navigate("mood/stats") }) { Icon(Icons.Filled.BarChart, "Statistics") }
                Text("Mood calendar", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showFilters = true }) {
                    Box {
                        Icon(Icons.Filled.FilterList, "Filters")
                        if (filter.activeCount > 0) {
                            Box(modifier = Modifier.align(Alignment.TopEnd).size(16.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                                Text("${filter.activeCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
                IconButton(onClick = {
                    val next = if (settings.calendarLayout == "calendar") "timeline" else "calendar"
                    scope.launch(Dispatchers.IO) { store.settingsRepo.update { it.copy(calendarLayout = next) } }
                }) {
                    Icon(if (settings.calendarLayout == "calendar") Icons.Filled.List else Icons.Filled.CalendarMonth, "Switch layout")
                }
            }

            if (settings.calendarLayout == "timeline") {
                if (timelineSections.isEmpty()) {
                    EmptyState(if (filter.isActive) "No entries match these filters." else "No mood entries yet.\nTap + to log how your day was.")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        timelineSections.forEach { (ym, monthItems) ->
                            item(key = "m-$ym") {
                                Text(ym?.let { fmtLocal(it.atDay(1), "MMMM yyyy") } ?: "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 10.dp))
                            }
                            items(monthItems, key = { it.id }) { item ->
                                TimelineEntryCard(item, tagById, personById, tagIdsByItem[item.id].orEmpty(), personIdsByItem[item.id].orEmpty(), settings.moodScale) {
                                    nav.navigate("mood/day/${item.date}")
                                }
                            }
                        }
                        item { Spacer(Modifier.height(90.dp)) }
                    }
                }
            } else {
                val firstDow: DayOfWeek = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
                val orderedDows = remember(firstDow) { (0..6).map { firstDow.plus(it.toLong()) } }
                val first = remember(viewedMonth) { viewedMonth.atDay(1) }
                val startCell = remember(first, firstDow) {
                    val offset = (first.dayOfWeek.value - firstDow.value + 7) % 7
                    first.minusDays(offset.toLong())
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { viewedMonth = viewedMonth.minusMonths(1) }) { Icon(Icons.Filled.ChevronLeft, "Previous month") }
                    Text(fmtLocal(first, "MMMM yyyy"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewedMonth = viewedMonth.plusMonths(1) }) { Icon(Icons.Filled.ChevronRight, "Next month") }
                    TextButton(onClick = { viewedMonth = YearMonth.from(today) }) { Text("Today") }
                }
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            orderedDows.forEach { dow ->
                                Text(dow.name.take(3).lowercase().replaceFirstChar { it.uppercase() }, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        for (w in 0 until 6) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                for (col in 0 until 7) {
                                    val date = startCell.plusDays((w * 7 + col).toLong())
                                    val dateStr = date.toDateStr()
                                    val inMonth = YearMonth.from(date) == viewedMonth
                                    val isFuture = date.isAfter(today)
                                    val day = dayByDate[dateStr]
                                    val hasMatching = if (matchingIds == null) true else day?.items?.any { matchingIds.contains(it.id) } == true
                                    val dimmed = filter.isActive && day != null && !hasMatching
                                    val avgRating = day?.avgRating
                                    val cellColor = avgRating?.let { MoodColors.colorFor(settings.moodScale, it) }
                                    Box(
                                        modifier = Modifier.weight(1f).aspectRatio(0.92f).padding(3.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(cellColor ?: Color.Transparent)
                                            .then(
                                                if (cellColor == null && !isFuture)
                                                    Modifier.border(1.dp, if (inMonth) MaterialTheme.colorScheme.outline.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(10.dp))
                                                else Modifier
                                            )
                                            .alpha(if (isFuture) 0.35f else if (!inMonth) 0.45f else if (dimmed) 0.25f else 1f)
                                            .clickable(enabled = !isFuture) { nav.navigate("mood/day/$dateStr") },
                                        contentAlignment = Alignment.TopStart
                                    ) {
                                        if (date == today) {
                                            Box(modifier = Modifier.size(24.dp).clip(CircleShape).border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape), contentAlignment = Alignment.Center) {
                                                Text("${date.dayOfMonth}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Text(
                                                "${date.dayOfMonth}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (cellColor != null) MoodColors.onColor(cellColor) else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Text(
                            if (items.isEmpty()) "Tap a day to add your first check-in."
                            else "${items.size} ${if (items.size == 1) "entry" else "entries"} logged • tap a day to see its entries",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                        Spacer(Modifier.height(90.dp))
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { nav.navigate("mood/log?date=${today.toDateStr()}") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) { Icon(Icons.Filled.Add, "New check-in") }
    }

    if (showFilters) {
        MoodFiltersSheet(
            filter = filter,
            tags = remember(tags) { tags.filter { !it.isArchived } },
            people = remember(people) { people.filter { !it.isArchived } },
            onDismiss = { showFilters = false },
            onApply = { filter = it; showFilters = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MoodFiltersSheet(
    filter: MoodFilter,
    tags: List<com.everydaytracker.app.data.TagEntity>,
    people: List<com.everydaytracker.app.data.PersonEntity>,
    onDismiss: () -> Unit,
    onApply: (MoodFilter) -> Unit
) {
    var text by remember { mutableStateOf(filter.text) }
    var ratings by remember { mutableStateOf(filter.ratings) }
    var selTags by remember { mutableStateOf(filter.tagIds) }
    var selPeople by remember { mutableStateOf(filter.personIds) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close") }
            }
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Search notes") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("Mood ratings", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoodRating.entries.forEach { r ->
                    val sel = ratings.contains(r.numeric)
                    val color = MoodColors.colorFor("rdylgn", r)
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) color else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { ratings = if (sel) ratings - r.numeric else ratings + r.numeric }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(r.label, style = MaterialTheme.typography.labelLarge, color = if (sel) MoodColors.onColor(color) else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            if (tags.isNotEmpty()) {
                Text("Tags (must have all)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { t ->
                        val sel = selTags.contains(t.id)
                        ChipRowOption(t.title, sel) { selTags = if (sel) selTags - t.id else selTags + t.id }
                    }
                }
            }
            if (people.isNotEmpty()) {
                Text("People (any of these)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { p ->
                        val sel = selPeople.contains(p.id)
                        ChipRowOption(p.name, sel) { selPeople = if (sel) selPeople - p.id else selPeople + p.id }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { text = ""; ratings = emptySet(); selTags = emptySet(); selPeople = emptySet() }, modifier = Modifier.weight(1f)) { Text("Reset") }
                Button(onClick = { onApply(MoodFilter(text, ratings, selTags, selPeople)) }, modifier = Modifier.weight(1f)) { Text("Apply") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimelineEntryCard(
    item: MoodItemEntity,
    tagById: Map<String, com.everydaytracker.app.data.TagEntity>,
    personById: Map<String, com.everydaytracker.app.data.PersonEntity>,
    tagIds: List<String>,
    personIds: List<String>,
    scale: String,
    onClick: () -> Unit
) {
    val rating = MoodRating.fromKey(item.rating)
    val color = MoodColors.colorFor(scale, rating)
    val emotions = remember(item.emotions) { item.emotionKeys() }
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(modifier = Modifier.padding(12.dp)) {
            Box(modifier = Modifier.size(width = 4.dp, height = 44.dp).clip(RoundedCornerShape(2.dp)).background(color))
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text("${item.localDate().let { fmtLocal(it, "EEE, MMM d") }} • ${timeOfDayLabel(item.dateTimeMs)} • ${rating.label}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                if (emotions.isNotEmpty()) Text(emotions.joinToString(", ") { EMOTION_BY_KEY[it]?.label ?: it }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tagIds.forEach { tid ->
                        tagById[tid]?.let { t ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MoodColors.tagColor(t.color)))
                                Text(" ${t.title}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    personIds.forEach { pid ->
                        personById[pid]?.let { p ->
                            Text(p.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                }
                if (item.message.isNotBlank()) Text(item.message, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun MoodDayScreen(nav: NavController, dateStr: String) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle()
    val tagIdsByItem by store.moodTagIdsByItem.collectAsStateWithLifecycle()
    val personIdsByItem by store.moodPersonIdsByItem.collectAsStateWithLifecycle()
    val tagById by store.tagById.collectAsStateWithLifecycle()
    val personById by store.personById.collectAsStateWithLifecycle()
    val sleeps by store.sleeps.collectAsStateWithLifecycle()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<MoodItemEntity?>(null) }
    var expandedNotes by remember { mutableStateOf<Set<String>>(emptySet()) }

    val date = remember(dateStr) { parseLocalDateOrNull(dateStr) ?: todayLocal() }
    val dayItems = remember(items, dateStr) { items.filter { it.date == dateStr }.sortedBy { it.dateTimeMs } }
    val derivedSleep = remember(sleeps, date) { deriveSleepQuality(date, sleeps) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            ScreenTopBar(fmtLocal(date, "EEEE, MMMM d"), onBack = { nav.popBackStack() })
            if (derivedSleep != null) {
                Text(
                    "Sleep: ${derivedSleep.quality.label} • score ${derivedSleep.score} • ${sleepQualityChipText(derivedSleep.durationMs)}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            if (dayItems.isEmpty()) {
                EmptyState("Nothing logged this day yet.", "Add a check-in") { nav.navigate("mood/log?date=$dateStr") }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(dayItems.size, key = { dayItems[it].id }) { index ->
                        val item = dayItems[index]
                        var menuOpen by remember(item.id) { mutableStateOf(false) }
                        val rating = MoodRating.fromKey(item.rating)
                        val color = MoodColors.colorFor(settings.moodScale, rating)
                        val emotions = remember(item.emotions) { item.emotionKeys() }
                        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Row(modifier = Modifier.padding(12.dp)) {
                                Box(modifier = Modifier.size(width = 4.dp, height = 56.dp).clip(RoundedCornerShape(2.dp)).background(color))
                                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(fmtDateTime(item.dateTimeMs), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(" • ${timeOfDayLabel(item.dateTimeMs)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (dayItems.size > 1) Text("  ${index + 1}/${dayItems.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.weight(1f))
                                        Box {
                                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "Entry options") }
                                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = {
                                                    menuOpen = false; nav.navigate("mood/log?itemId=${item.id}")
                                                })
                                                DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = {
                                                    menuOpen = false; pendingDelete = item
                                                })
                                            }
                                        }
                                    }
                                    if (derivedSleep != null && index == 0) {
                                        Text("Sleep quality (from tracker): ${derivedSleep.quality.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    item.menstruation?.let { flow ->
                                        MenstruationFlow.fromKey(flow)?.let {
                                            Text("Menstruation: ${it.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (emotions.isNotEmpty()) {
                                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            emotions.forEach { key ->
                                                Text(
                                                    EMOTION_BY_KEY[key]?.label ?: key,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                    val pIds = personIdsByItem[item.id].orEmpty()
                                    if (pIds.isNotEmpty()) {
                                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            pIds.forEach { pid ->
                                                personById[pid]?.let { p ->
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                                        Box(modifier = Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                                                            Text(p.name.take(1).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                                                        }
                                                        Text(" ${p.name}", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    val tIds = tagIdsByItem[item.id].orEmpty()
                                    if (tIds.isNotEmpty()) {
                                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            tIds.forEach { tid ->
                                                tagById[tid]?.let { t ->
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MoodColors.tagColor(t.color)))
                                                        Text(" ${t.title}", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (item.message.isNotBlank()) {
                                        val expanded = expandedNotes.contains(item.id)
                                        val long = item.message.length > 280
                                        Text(
                                            item.message,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = if (expanded || !long) Int.MAX_VALUE else 4,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 8.dp)
                                        )
                                        if (long) {
                                            TextButton(onClick = {
                                                expandedNotes = if (expanded) expandedNotes - item.id else expandedNotes + item.id
                                            }) { Text(if (expanded) "Less" else "More") }
                                        }
                                    }
                                    Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (settings.enabledSteps.contains("emotions") && emotions.isEmpty()) {
                                            AddPill("＋ Emotions") { nav.navigate("mood/log?itemId=${item.id}&step=emotions") }
                                        }
                                        if (settings.enabledSteps.contains("people") && pIds.isEmpty()) {
                                            AddPill("＋ People") { nav.navigate("mood/log?itemId=${item.id}&step=people") }
                                        }
                                        if (settings.enabledSteps.contains("tags") && tIds.isEmpty()) {
                                            AddPill("＋ Tags") { nav.navigate("mood/log?itemId=${item.id}&step=tags") }
                                        }
                                        if (settings.enabledSteps.contains("message") && item.message.isBlank()) {
                                            AddPill("＋ Note") { nav.navigate("mood/log?itemId=${item.id}&step=message") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(90.dp)) }
                }
            }
        }
        FloatingActionButton(
            onClick = { nav.navigate("mood/log?date=$dateStr") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) { Icon(Icons.Filled.Add, "Add entry") }
    }

    pendingDelete?.let { item ->
        ConfirmDialog(
            title = "Delete this entry?",
            text = "This check-in will be permanently removed.",
            confirmText = "Delete",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                scope.launch(Dispatchers.IO) { store.deleteMoodItem(item.id) }
                pendingDelete = null
            }
        )
    }
}

@Composable
private fun AddPill(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
