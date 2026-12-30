package com.everydaytracker.app.ui.mood

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.data.MoodItemEntity
import com.everydaytracker.app.data.PersonEntity
import com.everydaytracker.app.data.TagEntity
import com.everydaytracker.app.data.csvToList
import com.everydaytracker.app.data.newId
import com.everydaytracker.app.habits.parseLocalDateOrNull
import com.everydaytracker.app.habits.toDateStr
import com.everydaytracker.app.mood.EMOTION_BY_KEY
import com.everydaytracker.app.mood.EmotionCategory
import com.everydaytracker.app.mood.MenstruationFlow
import com.everydaytracker.app.mood.MoodRating
import com.everydaytracker.app.mood.basicEmotionKeys
import com.everydaytracker.app.mood.deriveSleepQuality
import com.everydaytracker.app.mood.emotionKeys
import com.everydaytracker.app.settings.AppSettings
import com.everydaytracker.app.ui.common.DatePickerField
import com.everydaytracker.app.ui.common.TimePickerField
import com.everydaytracker.app.ui.common.ensureNotificationPermission
import com.everydaytracker.app.ui.common.sleepQualityChipText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private enum class LoggerStep(val key: String) {
    RATING("rating"), MENSTRUATION("menstruation"), EMOTIONS("emotions"),
    TAGS("tags"), PEOPLE("people"), MESSAGE("message"), REMINDER("reminder");

    companion object {
        fun fromKey(k: String?): LoggerStep? = entries.firstOrNull { it.key == k }
    }
}

private val PERSON_ROLES = listOf("partner", "parent", "child", "sibling", "friend", "flatmate", "colleague", "other")

private fun recoveryPrefs(ctx: Context) = ctx.getSharedPreferences("logger_recovery", Context.MODE_PRIVATE)

@Composable
fun MoodLoggerScreen(nav: NavController, dateParam: String?, itemId: String?, stepParam: String?) {
    val store = AppStore.get()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by store.moodItems.collectAsStateWithLifecycle()
    val tags by store.tags.collectAsStateWithLifecycle()
    val categories by store.tagCategories.collectAsStateWithLifecycle()
    val people by store.people.collectAsStateWithLifecycle()
    val tagIdsByItem by store.moodTagIdsByItem.collectAsStateWithLifecycle()
    val personIdsByItem by store.moodPersonIdsByItem.collectAsStateWithLifecycle()
    val tagById by store.tagById.collectAsStateWithLifecycle()
    val personById by store.personById.collectAsStateWithLifecycle()
    val sleeps by store.sleeps.collectAsStateWithLifecycle()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)

    val isEdit = itemId != null
    val initialItem = remember(itemId) {
        if (!isEdit) null else store.moodItems.value.firstOrNull { it.id == itemId }
    }
    var loaded by remember { mutableStateOf(!isEdit || initialItem != null) }
    var existing by remember { mutableStateOf(initialItem) }

    var rating by remember { mutableStateOf(initialItem?.let { MoodRating.fromKey(it.rating) }) }
    var emotions by remember { mutableStateOf(initialItem?.emotionKeys()?.toSet() ?: emptySet()) }
    var tagOrder by remember {
        mutableStateOf(if (initialItem != null) store.moodTagIdsByItem.value[initialItem.id].orEmpty() else emptyList())
    }
    var personOrder by remember {
        mutableStateOf(if (initialItem != null) store.moodPersonIdsByItem.value[initialItem.id].orEmpty() else emptyList())
    }
    var menstruation by remember { mutableStateOf(initialItem?.let { MenstruationFlow.fromKey(it.menstruation) }) }
    var message by remember { mutableStateOf(initialItem?.message ?: "") }
    var dateTime by remember {
        mutableStateOf(
            if (initialItem != null) {
                java.time.Instant.ofEpochMilli(initialItem.dateTimeMs).atZone(ZoneId.systemDefault()).toLocalDateTime().withSecond(0).withNano(0)
            } else {
                (parseLocalDateOrNull(dateParam) ?: LocalDate.now()).atTime(LocalTime.now()).withSecond(0).withNano(0)
            }
        )
    }
    var disabledSteps by remember { mutableStateOf<Set<LoggerStep>>(emptySet()) }
    var reminderHandled by remember { mutableStateOf(false) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var showDiscard by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    // Initial snapshot for dirty-checking
    var initialSnapshot by remember { mutableStateOf("") }
    fun snapshot() = listOf(
        rating?.key ?: "", emotions.sorted().joinToString(","), tagOrder.joinToString(","),
        personOrder.joinToString(","), menstruation?.key ?: "", message, dateTime.toString()
    ).joinToString("|")
    val dirty = loaded && initialSnapshot.isNotEmpty() && snapshot() != initialSnapshot

    // Recovery
    var pendingRecovery by remember { mutableStateOf<JSONObject?>(null) }
    var recoveryChecked by remember { mutableStateOf(false) }

    LaunchedEffect(itemId) {
        if (isEdit && initialItem == null) {
            val item = withContext(Dispatchers.IO) { store.db.moodDao().getItem(itemId!!) }
            existing = item
            if (item != null) {
                rating = MoodRating.fromKey(item.rating)
                emotions = item.emotionKeys().toSet()
                menstruation = MenstruationFlow.fromKey(item.menstruation)
                message = item.message
                dateTime = java.time.Instant.ofEpochMilli(item.dateTimeMs).atZone(ZoneId.systemDefault()).toLocalDateTime().withSecond(0).withNano(0)
                tagOrder = withContext(Dispatchers.IO) {
                    store.db.moodDao().getItemTags().filter { it.itemId == item.id }.sortedBy { it.position }.map { it.tagId }
                }
                personOrder = withContext(Dispatchers.IO) {
                    store.db.moodDao().getItemPeople().filter { it.itemId == item.id }.sortedBy { it.position }.map { it.personId }
                }
            }
        }
        loaded = true
        initialSnapshot = snapshot()
        // Check for a saved draft from a killed session.
        val raw = recoveryPrefs(context).getString("draft", null)
        if (raw != null) {
            try {
                val o = JSONObject(raw)
                val recItem = o.optString("itemId").ifBlank { null }
                if (recItem == itemId) pendingRecovery = o
            } catch (e: Exception) { /* corrupt draft ignored */ }
        }
        recoveryChecked = true
        val startStep = LoggerStep.fromKey(stepParam)
        if (startStep != null) {
            pendingStartStep = startStep
        }
    }

    // Steps resolution (Pixy ordering, no sleep slide, no photos step in text-only mode)
    val entryDate = dateTime.toLocalDate()
    val computedSteps = remember(isEdit, settings, items, existing, dateTime, reminderHandled, disabledSteps, tagIdsByItem, personIdsByItem) {
        val steps = mutableListOf(LoggerStep.RATING)
        val enabled = settings.enabledSteps
        if (isEdit) {
            if (existing?.menstruation != null) steps += LoggerStep.MENSTRUATION
            if (enabled.contains("emotions") || existing?.emotionKeys()?.isNotEmpty() == true) steps += LoggerStep.EMOTIONS
            if (enabled.contains("tags") || (existing != null && !tagIdsByItem[existing!!.id].isNullOrEmpty())) steps += LoggerStep.TAGS
            if (enabled.contains("people") || (existing != null && !personIdsByItem[existing!!.id].isNullOrEmpty())) steps += LoggerStep.PEOPLE
            if (enabled.contains("message") || existing?.message?.isNotBlank() == true) steps += LoggerStep.MESSAGE
        } else {
            val dayHasMenstruation = items.any { it.date == entryDate.toDateStr() && it.menstruation != null }
            if (enabled.contains("menstruation") && !dayHasMenstruation) steps += LoggerStep.MENSTRUATION
            if (enabled.contains("emotions")) steps += LoggerStep.EMOTIONS
            if (enabled.contains("tags")) steps += LoggerStep.TAGS
            if (enabled.contains("people")) steps += LoggerStep.PEOPLE
            if (enabled.contains("message")) steps += LoggerStep.MESSAGE
            if (items.isEmpty() && !settings.moodReminderEnabled && !reminderHandled) steps += LoggerStep.REMINDER
        }
        steps.filterNot { disabledSteps.contains(it) }
    }

    LaunchedEffect(computedSteps, loaded) {
        if (stepIndex >= computedSteps.size) stepIndex = (computedSteps.size - 1).coerceAtLeast(0)
        val pending = pendingStartStep
        if (pending != null && loaded) {
            val idx = computedSteps.indexOf(pending)
            if (idx >= 0) stepIndex = idx
            pendingStartStep = null
        }
    }

    // Persist draft recovery debounced so typing notes never stalls the UI thread.
    LaunchedEffect(rating, emotions, tagOrder, personOrder, menstruation, message, dateTime, stepIndex, loaded) {
        if (!loaded) return@LaunchedEffect
        kotlinx.coroutines.delay(300)
        val o = JSONObject().apply {
            put("itemId", itemId ?: "")
            put("rating", rating?.key ?: "")
            put("emotions", emotions.joinToString(","))
            put("tagIds", tagOrder.joinToString(","))
            put("personIds", personOrder.joinToString(","))
            put("menstruation", menstruation?.key ?: "")
            put("message", message)
            put("dateTimeMs", dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
            put("step", computedSteps.getOrNull(stepIndex)?.key ?: "rating")
        }
        recoveryPrefs(context).edit().putString("draft", o.toString()).apply()
    }

    fun closeLogger() {
        if (dirty) showDiscard = true else nav.popBackStack()
    }
    BackHandler { closeLogger() }

    fun disableStep(step: LoggerStep) {
        disabledSteps = disabledSteps + step
        scope.launch(Dispatchers.IO) {
            store.settingsRepo.update { s -> s.copy(enabledSteps = s.enabledSteps - step.key) }
        }
    }

    fun save() {
        val chosenRating = rating ?: MoodRating.NEUTRAL
        val chosenMenstruation = if (computedSteps.contains(LoggerStep.MENSTRUATION)) menstruation else existing?.let { MenstruationFlow.fromKey(it.menstruation) }
        // Menstruation once-per-day conflict (Pixy save-time check).
        if (chosenMenstruation != null) {
            val conflict = items.any { it.id != existing?.id && it.date == entryDate.toDateStr() && it.menstruation != null }
            if (conflict) {
                errorText = "Another entry on this day already has a menstruation value. Only one entry per day can hold it."
                return
            }
        }
        val ms = dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val entity = MoodItemEntity(
            id = existing?.id ?: newId(),
            date = entryDate.toDateStr(),
            dateTimeMs = ms,
            rating = chosenRating.key,
            message = message.take(10_000),
            emotions = emotions.filter { EMOTION_BY_KEY.containsKey(it) }.joinToString(","),
            menstruation = chosenMenstruation?.key,
            createdAtMs = existing?.createdAtMs ?: System.currentTimeMillis()
        )
        val validTagIds = tagOrder.filter { tagById.containsKey(it) }
        val validPersonIds = personOrder.filter { personById.containsKey(it) }
        recoveryPrefs(context).edit().remove("draft").apply()
        scope.launch(Dispatchers.IO) {
            store.saveMoodItem(entity, validTagIds, validPersonIds)
            withContext(Dispatchers.Main) {
                if (isEdit) {
                    Toast.makeText(context, "Entry updated", Toast.LENGTH_SHORT).show()
                    nav.popBackStack()
                } else {
                    nav.navigate("mood/summary/${entity.id}") { popUpTo("mood") { inclusive = false } }
                }
            }
        }
    }

    val currentStep = computedSteps.getOrNull(stepIndex) ?: LoggerStep.RATING
    val isLast = stepIndex >= computedSteps.size - 1

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { closeLogger() }) { Icon(Icons.Filled.Close, "Close") }
            Text(
                when { currentStep == LoggerStep.RATING -> "How was your day?"
                    currentStep == LoggerStep.MENSTRUATION -> "Menstruation"
                    currentStep == LoggerStep.EMOTIONS -> "What did you feel?"
                    currentStep == LoggerStep.TAGS -> "What shaped your day?"
                    currentStep == LoggerStep.PEOPLE -> "Who played a part?"
                    currentStep == LoggerStep.MESSAGE -> "Write about your day…"
                    else -> "A gentle reminder" },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
            )
            Text("${stepIndex + 1}/${computedSteps.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!loaded) {
            Text("Loading…", modifier = Modifier.padding(top = 20.dp))
        } else {
            Box(modifier = Modifier.weight(1f)) {
                when (currentStep) {
                    LoggerStep.RATING -> RatingStep(
                        rating, { rating = it }, settings.moodScale,
                        dateTime, { dateTime = dateTime.toLocalDate().atTime(it) }, { d -> dateTime = d.atTime(dateTime.toLocalTime()) },
                        sleeps, entryDate
                    )
                    LoggerStep.MENSTRUATION -> MenstruationStep(menstruation, { menstruation = it }) {
                        disableStep(LoggerStep.MENSTRUATION)
                    }
                    LoggerStep.EMOTIONS -> EmotionsStep(emotions, { emotions = it }, rating, items) {
                        disableStep(LoggerStep.EMOTIONS)
                    }
                    LoggerStep.TAGS -> TagsStep(tags, categories, tagOrder, { tagOrder = it }) {
                        disableStep(LoggerStep.TAGS)
                    }
                    LoggerStep.PEOPLE -> PeopleStep(people, personOrder, { personOrder = it }) {
                        disableStep(LoggerStep.PEOPLE)
                    }
                    LoggerStep.MESSAGE -> MessageStep(message, { message = it }) {
                        disableStep(LoggerStep.MESSAGE)
                    }
                    LoggerStep.REMINDER -> ReminderStep(settings, onDone = { reminderHandled = true })
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (stepIndex > 0) {
                    OutlinedButton(onClick = { stepIndex-- }) { Text("Back") }
                }
                Spacer(Modifier.height(0.dp))
                Row(modifier = Modifier.weight(1f)) {}
                Button(onClick = { if (isLast) save() else stepIndex++ }) {
                    Text(if (isLast) "Save" else "Next")
                }
            }
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your unsaved check-in changes will be lost.") },
            confirmButton = {
                Button(onClick = {
                    showDiscard = false
                    recoveryPrefs(context).edit().remove("draft").apply()
                    nav.popBackStack()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("Keep editing") } }
        )
    }
    if (errorText != null) {
        AlertDialog(
            onDismissRequest = { errorText = null },
            title = { Text("Can't save yet") },
            text = { Text(errorText!!) },
            confirmButton = { TextButton(onClick = { errorText = null }) { Text("OK") } }
        )
    }
    if (pendingRecovery != null && recoveryChecked) {
        AlertDialog(
            onDismissRequest = { /* must choose */ },
            title = { Text("Resume draft?") },
            text = { Text("You started a check-in that wasn't finished. Pick up where you left off?") },
            confirmButton = {
                Button(onClick = {
                    val o = pendingRecovery!!
                    rating = o.optString("rating").takeIf { it.isNotBlank() }?.let { MoodRating.fromKey(it) }
                    emotions = o.optString("emotions").csvToList().toSet()
                    tagOrder = o.optString("tagIds").csvToList()
                    personOrder = o.optString("personIds").csvToList()
                    menstruation = MenstruationFlow.fromKey(o.optString("menstruation").takeIf { it.isNotBlank() })
                    message = o.optString("message")
                    val ms = o.optLong("dateTimeMs", 0)
                    if (ms > 0) dateTime = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()
                    val st = LoggerStep.fromKey(o.optString("step"))
                    if (st != null) pendingStartStep = st
                    pendingRecovery = null
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = {
                    recoveryPrefs(context).edit().remove("draft").apply()
                    pendingRecovery = null
                }) { Text("Discard") }
            }
        )
    }
}

private var pendingStartStep: LoggerStep? = null

@Composable
private fun RatingStep(
    rating: MoodRating?,
    onRating: (MoodRating) -> Unit,
    scale: String,
    dateTime: LocalDateTime,
    onTimeChange: (LocalTime) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    sleeps: List<com.everydaytracker.app.data.SleepEntity>,
    entryDate: LocalDate
) {
    val derived = remember(sleeps, entryDate) { deriveSleepQuality(entryDate, sleeps) }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
        MoodRating.entries.forEach { r ->
            val color = MoodColors.colorFor(scale, r)
            val selected = rating == r
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp))
                    .background(color.copy(alpha = if (selected) 1f else 0.92f))
                    .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface else color.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .clickable { onRating(r) }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(r.label, style = MaterialTheme.typography.titleMedium, color = MoodColors.onColor(color), modifier = Modifier.weight(1f))
                if (selected) Icon(Icons.Filled.Check, "Selected", tint = MoodColors.onColor(color))
            }
        }
        if (derived != null) {
            Text(
                "Sleep from your tracker: ${derived.quality.label} (${sleepQualityChipText(derived.durationMs)}, score ${derived.score})",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DatePickerField("Date", dateTime.toLocalDate(), onDateChange, Modifier.weight(1f))
            TimePickerField("Time", dateTime.toLocalTime(), onTimeChange, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun MenstruationStep(selected: MenstruationFlow?, onSelect: (MenstruationFlow?) -> Unit, onDisable: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
        Text("Logged once per day. Choose \"None\" if that's the case — leaving it unchosen means not logged.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MenstruationFlow.entries.forEach { flow ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable { onSelect(if (selected == flow) null else flow) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                RadioButton(selected = selected == flow, onClick = { onSelect(flow) })
                Text(flow.label, style = MaterialTheme.typography.bodyLarge)
            }
        }
        TextButton(onClick = onDisable) { Text("I don't track menstruation") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmotionsStep(
    picks: Set<String>,
    onPicks: (Set<String>) -> Unit,
    rating: MoodRating?,
    allItems: List<MoodItemEntity>,
    onDisable: () -> Unit
) {
    var advanced by remember { mutableStateOf(false) }
    var advCategory by remember {
        mutableStateOf(
            when (rating?.numeric) {
                6, 5 -> EmotionCategory.VERY_GOOD
                4 -> EmotionCategory.GOOD
                2, 1 -> EmotionCategory.BAD
                0 -> EmotionCategory.VERY_BAD
                else -> EmotionCategory.NEUTRAL
            }
        )
    }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (!advanced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { advanced = false }.padding(horizontal = 16.dp, vertical = 9.dp)
            ) { Text("Basic", color = if (!advanced) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge) }
            Box(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (advanced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { advanced = true }.padding(horizontal = 16.dp, vertical = 9.dp)
            ) { Text("More emotions", color = if (advanced) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge) }
        }
        Spacer(Modifier.height(12.dp))
        if (!advanced) {
            val keys = remember(picks, allItems) { basicEmotionKeys(picks.toList(), allItems) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                keys.forEach { key ->
                    val def = EMOTION_BY_KEY[key] ?: return@forEach
                    val sel = picks.contains(key)
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onPicks(if (sel) picks - key else picks + key) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(def.label, style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(EmotionCategory.VERY_BAD, EmotionCategory.BAD, EmotionCategory.NEUTRAL, EmotionCategory.GOOD, EmotionCategory.VERY_GOOD).forEach { cat ->
                    val sel = advCategory == cat
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { advCategory = cat }.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) { Text(cat.label, style = MaterialTheme.typography.labelMedium, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.everydaytracker.app.mood.ENABLED_EMOTIONS.filter { it.category == advCategory }.forEach { def ->
                    val sel = picks.contains(def.key)
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onPicks(if (sel) picks - def.key else picks + def.key) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) { Text(def.label, style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
        if (picks.isNotEmpty()) {
            Text("Selected: ${picks.joinToString(", ") { EMOTION_BY_KEY[it]?.label ?: it }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp))
        }
        if (picks.isEmpty()) TextButton(onClick = onDisable) { Text("I don't add emotions") }
    }
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TagsStep(
    tags: List<TagEntity>,
    categories: List<com.everydaytracker.app.data.TagCategoryEntity>,
    selected: List<String>,
    onSelected: (List<String>) -> Unit,
    onDisable: () -> Unit
) {
    val store = AppStore.get()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showCreate by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<TagEntity?>(null) }
    var longPressTag by remember { mutableStateOf<TagEntity?>(null) }

    val visible = tags.filter { !it.isArchived }
    val visibleSel = visible.filter { selected.contains(it.id) }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
        if (visibleSel.isNotEmpty()) {
            Text("In your order:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                visibleSel.sortedBy { selected.indexOf(it.id) }.forEachIndexed { idx, t ->
                    Text("${idx + 1}. ${t.title}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
        }
        val grouped = visible.groupBy { it.categoryId }
        val catList = categories.sortedBy { it.position }
        val showHeaders = catList.size > 1
        catList.forEach { cat ->
            val inCat = grouped[cat.id].orEmpty().sortedBy { it.position }
            if (inCat.isEmpty() && !(cat.id == "general" && grouped.containsKey("general"))) return@forEach
            if (showHeaders) Text(cat.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                inCat.forEach { t ->
                    val sel = selected.contains(t.id)
                    val order = selected.indexOf(t.id)
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .combinedClickable(
                                onClick = { onSelected(if (sel) selected - t.id else selected + t.id) },
                                onLongClick = { longPressTag = t }
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(MoodColors.tagColor(t.color)))
                            Text(" ${t.title}${if (sel) " (${order + 1})" else ""}", style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        // Tags without a listed category (fallback group)
        val ungrouped = visible.filter { t -> catList.none { it.id == t.categoryId } }
        if (ungrouped.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                ungrouped.forEach { t ->
                    val sel = selected.contains(t.id)
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .combinedClickable(onClick = { onSelected(if (sel) selected - t.id else selected + t.id) }, onLongClick = { longPressTag = t })
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) { Text(t.title, style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedButton(onClick = { showCreate = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, null); Text(" New tag")
        }
        if (selected.isEmpty()) TextButton(onClick = onDisable) { Text("I don't add tags") }
        Text("Long-press a tag to edit, archive or delete it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (showCreate || editingTag != null) {
        TagEditDialog(
            initial = editingTag,
            categories = categories,
            onDismiss = { showCreate = false; editingTag = null },
            onSave = { title, colorName, catId ->
                val ex = editingTag
                val tag = if (ex != null) ex.copy(title = title, color = colorName, categoryId = catId)
                else TagEntity(title = title, color = colorName, categoryId = catId, position = tags.size)
                scope.launch(Dispatchers.IO) {
                    store.upsertTag(tag)
                    withContext(Dispatchers.Main) {
                        if (ex == null) onSelected(selected + tag.id)
                        showCreate = false; editingTag = null
                    }
                }
            }
        )
    }
    longPressTag?.let { t ->
        AlertDialog(
            onDismissRequest = { longPressTag = null },
            title = { Text(t.title) },
            text = { Text("Edit, archive or delete this tag. Deleting removes it from all entries.") },
            confirmButton = {
                TextButton(onClick = { editingTag = t; longPressTag = null }) { Text("Edit") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        scope.launch(Dispatchers.IO) { store.upsertTag(t.copy(isArchived = !t.isArchived)) }
                        longPressTag = null
                    }) { Text(if (t.isArchived) "Unarchive" else "Archive") }
                    TextButton(onClick = {
                        scope.launch(Dispatchers.IO) {
                            store.deleteTag(t.id)
                            withContext(Dispatchers.Main) { Toast.makeText(context, "Tag deleted", Toast.LENGTH_SHORT).show() }
                        }
                        onSelected(selected - t.id)
                        longPressTag = null
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { longPressTag = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagEditDialog(
    initial: TagEntity?,
    categories: List<com.everydaytracker.app.data.TagCategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var colorName by remember { mutableStateOf(initial?.color ?: "slate") }
    var catId by remember { mutableStateOf(initial?.categoryId ?: "general") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New tag" else "Edit tag") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (3–30 characters)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("${title.trim().length}/30", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Text("Color", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoodColors.TAG_COLORS.keys.toList().forEach { name ->
                        Box(
                            modifier = Modifier.size(32.dp).clip(CircleShape).background(MoodColors.tagColor(name))
                                .border(if (colorName == name) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable { colorName = name }
                        )
                    }
                }
                Text("Category", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.sortedBy { it.position }.forEach { c ->
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (catId == c.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { catId = c.id }.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) { Text(c.title, style = MaterialTheme.typography.labelLarge, color = if (catId == c.id) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val t = title.trim()
                if (t.length !in 3..30) error = "Tag title must be 3–30 characters."
                else onSave(t, colorName, catId)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PeopleStep(
    people: List<PersonEntity>,
    selected: List<String>,
    onSelected: (List<String>) -> Unit,
    onDisable: () -> Unit
) {
    val store = AppStore.get()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showList by remember { mutableStateOf(false) }
    var longPressPerson by remember { mutableStateOf<PersonEntity?>(null) }
    var newName by remember { mutableStateOf("") }
    var newRole by remember { mutableStateOf<String?>(null) }

    val visible = people.filter { !it.isArchived }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            visible.sortedBy { it.position }.forEach { p ->
                val sel = selected.contains(p.id)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(96.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
                        .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = { onSelected(if (sel) selected - p.id else selected + p.id) },
                            onLongClick = { longPressPerson = p }
                        )
                        .padding(vertical = 10.dp, horizontal = 6.dp)
                ) {
                    Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Text(p.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Text(p.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    if (sel) Text("✓ ${selected.indexOf(p.id) + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            // Add-new tile (inline form below)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(96.dp).clip(RoundedCornerShape(14.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(vertical = 10.dp, horizontal = 6.dp)
            ) {
                Icon(Icons.Filled.Add, "Add person", modifier = Modifier.size(30.dp))
                Text("Add Person", style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(value = newName, onValueChange = { if (it.length <= 30) newName = it }, label = { Text("New person name (max 30)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Role (optional)", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PERSON_ROLES.forEach { role ->
                val sel = newRole == role
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { newRole = if (sel) null else role }.padding(horizontal = 12.dp, vertical = 8.dp)
                ) { Text(role.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                val n = newName.trim()
                if (n.isEmpty()) {
                    Toast.makeText(context, "Enter a name first", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                val person = PersonEntity(name = n.take(30), role = newRole, createdAtMs = System.currentTimeMillis(), position = people.size)
                scope.launch(Dispatchers.IO) {
                    store.upsertPerson(person)
                    withContext(Dispatchers.Main) {
                        onSelected(selected + person.id)
                        newName = ""; newRole = null
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Add & select") }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { showList = !showList }) { Text(if (showList) "Hide list" else "Open full list") }
            if (selected.isEmpty()) TextButton(onClick = onDisable) { Text("I don't add people") }
        }
        if (showList) {
            visible.sortedBy { it.name.lowercase() }.forEach { p ->
                val sel = selected.contains(p.id)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { onSelected(if (sel) selected - p.id else selected + p.id) }.padding(vertical = 6.dp)
                ) {
                    Checkbox(checked = sel, onCheckedChange = { onSelected(if (it) selected + p.id else selected - p.id) })
                    Text(p.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    p.role?.let { Text(it.replaceFirstChar { c -> c.uppercase() }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        Text("Long-press a person to edit, archive or delete.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    longPressPerson?.let { p ->
        var editName by remember(p.id) { mutableStateOf(p.name) }
        var editRole by remember(p.id) { mutableStateOf(p.role) }
        AlertDialog(
            onDismissRequest = { longPressPerson = null },
            title = { Text(p.name) },
            text = {
                Column {
                    OutlinedTextField(value = editName, onValueChange = { if (it.length <= 30) editName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                        PERSON_ROLES.forEach { role ->
                            val sel = editRole == role
                            Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh).clickable { editRole = if (sel) null else role }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(role.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = editName.trim()
                    if (n.isNotEmpty()) scope.launch(Dispatchers.IO) { store.upsertPerson(p.copy(name = n.take(30), role = editRole)) }
                    longPressPerson = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        scope.launch(Dispatchers.IO) { store.upsertPerson(p.copy(isArchived = !p.isArchived)) }
                        if (!p.isArchived) onSelected(selected - p.id)
                        longPressPerson = null
                    }) { Text(if (p.isArchived) "Unarchive" else "Archive") }
                    TextButton(onClick = {
                        scope.launch(Dispatchers.IO) { store.deletePerson(p.id) }
                        onSelected(selected - p.id)
                        longPressPerson = null
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { longPressPerson = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun MessageStep(message: String, onMessage: (String) -> Unit, onDisable: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
        OutlinedTextField(
            value = message,
            onValueChange = { if (it.length <= 10_000) onMessage(it) },
            placeholder = { Text("Write about your day…") },
            minLines = 8,
            modifier = Modifier.fillMaxWidth()
        )
        Text("${message.length}/10000", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (message.isEmpty()) TextButton(onClick = onDisable) { Text("I don't add notes") }
        Spacer(Modifier.height(8.dp))
        Text("Tip: a few honest sentences beat a perfect entry. You can add several entries in a day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReminderStep(settings: AppSettings, onDone: () -> Unit) {
    val store = AppStore.get()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var time by remember { mutableStateOf(LocalTime.of(20, 0)) }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.Notifications, null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Evening reflection", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        Text(
            "Get a gentle daily nudge at ${"%02d:%02d".format(time.hour, time.minute)}. Days you've already logged are skipped. No sound, no badge.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)
        )
        TimePickerField("Reminder time", time, onChange = { time = it }, modifier = Modifier.padding(top = 16.dp))
        Spacer(Modifier.height(14.dp))
        Button(onClick = {
            context.ensureNotificationPermission()
            val t = "%02d:%02d".format(time.hour, time.minute)
            scope.launch(Dispatchers.IO) {
                store.settingsRepo.update { it.copy(moodReminderEnabled = true, moodReminderTime = t) }
                com.everydaytracker.app.reminders.ReminderScheduler.rescheduleMoodReminderFromSettings(context)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Reminder set for $t", Toast.LENGTH_SHORT).show()
                    onDone()
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Enable reminder") }
        TextButton(onClick = onDone) { Text("Later") }
    }
}

@Composable
fun EntrySummaryScreen(nav: NavController, itemId: String) {
    val store = AppStore.get()
    val items by store.moodItems.collectAsStateWithLifecycle()
    val tagById by store.tagById.collectAsStateWithLifecycle()
    val personById by store.personById.collectAsStateWithLifecycle()
    val tagIdsByItem by store.moodTagIdsByItem.collectAsStateWithLifecycle()
    val personIdsByItem by store.moodPersonIdsByItem.collectAsStateWithLifecycle()
    val sleeps by store.sleeps.collectAsStateWithLifecycle()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = store.currentSettings)

    val item = remember(items, itemId) { items.firstOrNull { it.id == itemId } }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (item == null) {
            Text("Entry saved.", style = MaterialTheme.typography.headlineSmall)
        } else {
            val dayItems = items.filter { it.date == item.date }.sortedBy { it.dateTimeMs }
            val avgNum = dayItems.map { MoodRating.fromKey(it.rating).numeric }.average().let { kotlin.math.round(it).toInt() }
            val avgRating = MoodRating.fromNumeric(avgNum)
            val heroColor = MoodColors.colorFor(settings.moodScale, avgRating)
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = heroColor)) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Saved ✓", style = MaterialTheme.typography.labelLarge, color = MoodColors.onColor(heroColor))
                    Text(avgRating.label, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MoodColors.onColor(heroColor))
                    Text(fmtDateText(item.date), style = MaterialTheme.typography.bodyMedium, color = MoodColors.onColor(heroColor))
                    if (dayItems.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            dayItems.forEach { d ->
                                val c = MoodColors.colorFor(settings.moodScale, MoodRating.fromKey(d.rating))
                                Box(modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(c))
                            }
                        }
                    }
                }
            }
            // Tiles
            val derived = remember(sleeps, item.date) { deriveSleepQuality(parseLocalDateOrNull(item.date) ?: LocalDate.now(), sleeps) }
            SummaryTile("Emotions") {
                val keys = item.emotionKeys()
                if (keys.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Text(keys.joinToString(", ") { EMOTION_BY_KEY[it]?.label ?: it }, style = MaterialTheme.typography.bodyLarge)
            }
            SummaryTile("Sleep (from tracker)") {
                if (derived == null) Text("No tracked sleep for this night yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SleepMeter(derived.quality.numeric)
                        Text(" ${derived.quality.label} • ${sleepQualityChipText(derived.durationMs)} • score ${derived.score}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            SummaryTile("People") {
                val names = personIdsByItem[item.id].orEmpty().mapNotNull { personById[it]?.name }
                Text(if (names.isEmpty()) "—" else names.joinToString(", "), style = MaterialTheme.typography.bodyLarge)
            }
            SummaryTile("Tags") {
                val names = tagIdsByItem[item.id].orEmpty().mapNotNull { tagById[it]?.title }
                Text(if (names.isEmpty()) "—" else names.joinToString(", "), style = MaterialTheme.typography.bodyLarge)
            }
            if (item.message.isNotBlank()) {
                SummaryTile("Note") { Text(item.message, style = MaterialTheme.typography.bodyLarge) }
            }
            item.menstruation?.let { flow ->
                MenstruationFlow.fromKey(flow)?.let { SummaryTile("Menstruation") { Text(it.label, style = MaterialTheme.typography.bodyLarge) } }
            }
        }
        Spacer(Modifier.height(18.dp))
        Button(onClick = { nav.navigate("mood") { popUpTo("mood") { inclusive = false }; launchSingleTop = true } }, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text("Done")
        }
    }
}

@Composable
private fun fmtDateText(dateStr: String): String =
    parseLocalDateOrNull(dateStr)?.let { com.everydaytracker.app.habits.fmtLocal(it, "EEEE, MMMM d") } ?: dateStr

@Composable
private fun SummaryTile(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

/** Pixy's indigo quarter-meter: 0-4 filled bars. */
@Composable
fun SleepMeter(qualityNumeric: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        for (i in 0..4) {
            val filled = i < qualityNumeric
            Box(
                modifier = Modifier.size(width = 6.dp, height = (8 + i * 3).dp).clip(RoundedCornerShape(2.dp))
                    .background(if (filled) Color(0xFF6366F1) else MaterialTheme.colorScheme.surfaceContainerHighest)
            )
        }
    }
}
