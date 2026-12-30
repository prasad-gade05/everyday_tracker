package com.everydaytracker.app.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.backup.BackupData
import com.everydaytracker.app.backup.BackupManager
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.habits.fmtStrDate
import com.everydaytracker.app.reminders.ReminderScheduler
import com.everydaytracker.app.settings.AppSettings
import com.everydaytracker.app.sleep.formatDuration
import com.everydaytracker.app.ui.common.ChipRowOption
import com.everydaytracker.app.ui.common.ColorDot
import com.everydaytracker.app.ui.common.EmptyState
import com.everydaytracker.app.ui.common.ScreenTopBar
import com.everydaytracker.app.ui.common.SectionHeader
import com.everydaytracker.app.ui.common.StatCard
import com.everydaytracker.app.ui.common.TimePickerField
import com.everydaytracker.app.ui.common.TypedConfirmDialog
import com.everydaytracker.app.ui.common.ensureNotificationPermission
import com.everydaytracker.app.ui.mood.MoodColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, subtitle: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun SettingsScreen(nav: NavController) {
    val store = AppStore.get()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val habits by store.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val completions by store.completions.collectAsStateWithLifecycle(initialValue = emptyList())
    val goals by store.goals.collectAsStateWithLifecycle(initialValue = emptyList())
    val moodItems by store.moodItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val sleeps by store.sleeps.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingImport by remember { mutableStateOf<BackupData?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var showDeleteAll by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var profileNameDraft by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val json = BackupManager.exportJson(store)
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                withContext(Dispatchers.Main) { Toast.makeText(context, "Backup exported", Toast.LENGTH_SHORT).show() }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { Toast.makeText(context, "Could not export your data.", Toast.LENGTH_SHORT).show() }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText()
                    ?: throw IllegalArgumentException("Could not read the file.")
                val data = BackupManager.parse(text)
                withContext(Dispatchers.Main) { pendingImport = data }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { importError = "Invalid backup: ${e.message ?: "could not parse file"}. Nothing was changed." }
            }
        }
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        scope.launch(Dispatchers.IO) { store.settingsRepo.update(transform) }
    }
    fun timeOf(hhmm: String): LocalTime = hhmm.split(":").let { LocalTime.of(it[0].toInt(), it[1].toInt()) }
    fun fmtTime(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Keep your data yours — everything stays on this device.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        // Profile (name only; text-only mode)
        Spacer(Modifier.height(14.dp))
        SettingsSection("Profile") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                profileNameDraft = settings.profileName; showProfileDialog = true
            }) {
                Box(modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    Text(
                        settings.profileName.firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(settings.profileName.ifBlank { "Your name" }, style = MaterialTheme.typography.titleMedium)
                    Text("Tap to edit • shown in your entries", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SettingsSection("Appearance") {
            Text("Theme", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                ChipRowOption("Light", settings.themeMode == "light") { update { it.copy(themeMode = "light") } }
                ChipRowOption("Dark", settings.themeMode == "dark") { update { it.copy(themeMode = "dark") } }
                ChipRowOption("System", settings.themeMode == "system") { update { it.copy(themeMode = "system") } }
            }
            Text("Mood color scale", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
            listOf("rdylgn" to "ColorBrewer RdYlGn (default)", "rdyg" to "ColorBrewer RdYG", "rdylgn_old" to "RdYlGn (older)").forEach { (key, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { update { it.copy(moodScale = key) } }.padding(vertical = 6.dp)
                ) {
                    RadioButton(selected = settings.moodScale == key, onClick = { update { it.copy(moodScale = key) } })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 2.dp)) {
                            MoodColors.scale(key).forEach { c ->
                                Box(modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(c))
                            }
                        }
                    }
                    if (settings.moodScale == key) Icon(Icons.Filled.Check, null)
                }
            }
        }

        SettingsSection("Check-in steps") {
            Text("Rating is always asked. Turn steps off to skip them in the logger.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("Mood rating", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("Always on", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                }
            }
            SwitchRow("Emotions", settings.enabledSteps.contains("emotions"), { on -> update { it.copy(enabledSteps = if (on) it.enabledSteps + "emotions" else it.enabledSteps - "emotions") } })
            SwitchRow("Tags (activities)", settings.enabledSteps.contains("tags"), { on -> update { it.copy(enabledSteps = if (on) it.enabledSteps + "tags" else it.enabledSteps - "tags") } })
            SwitchRow("People", settings.enabledSteps.contains("people"), { on -> update { it.copy(enabledSteps = if (on) it.enabledSteps + "people" else it.enabledSteps - "people") } })
            SwitchRow("Menstruation", settings.enabledSteps.contains("menstruation"), { on -> update { it.copy(enabledSteps = if (on) it.enabledSteps + "menstruation" else it.enabledSteps - "menstruation") } }, subtitle = "Logged once per day")
            SwitchRow("Note / journal text", settings.enabledSteps.contains("message"), { on -> update { it.copy(enabledSteps = if (on) it.enabledSteps + "message" else it.enabledSteps - "message") } })
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { nav.navigate("settings/tags") }, modifier = Modifier.weight(1f)) { Text("Manage tags") }
                OutlinedButton(onClick = { nav.navigate("settings/people") }, modifier = Modifier.weight(1f)) { Text("Manage people") }
            }
            Text("Sleep quality in your mood entries comes from the Sleep tracker — there is no sleep question in the logger.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }

        SettingsSection("Reminders") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.primary)
                Text(" Daily mood check-in", style = MaterialTheme.typography.titleSmall)
            }
            SwitchRow("Evening reflection reminder", settings.moodReminderEnabled, { on ->
                if (on) context.ensureNotificationPermission()
                update { it.copy(moodReminderEnabled = on) }
                scope.launch(Dispatchers.IO) { ReminderScheduler.rescheduleMoodReminderFromSettings(context) }
            })
            if (settings.moodReminderEnabled) {
                TimePickerField("Reminder time", timeOf(settings.moodReminderTime), { t ->
                    update { it.copy(moodReminderTime = fmtTime(t)) }
                })
                Text("Skipped on days you've already logged. No sound, no badge.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.primary)
                Text(" Sleep reminders", style = MaterialTheme.typography.titleSmall)
            }
            SwitchRow("Bedtime & wake-up reminders", settings.sleepRemindersEnabled, { on ->
                if (on) context.ensureNotificationPermission()
                update { it.copy(sleepRemindersEnabled = on) }
                scope.launch(Dispatchers.IO) { ReminderScheduler.rescheduleSleepRemindersFromSettings(context) }
            })
            if (settings.sleepRemindersEnabled) {
                TimePickerField("Bedtime", timeOf(settings.bedtime), { t ->
                    update { it.copy(bedtime = fmtTime(t)) }
                    scope.launch(Dispatchers.IO) { ReminderScheduler.rescheduleSleepRemindersFromSettings(context) }
                })
                Spacer(Modifier.height(8.dp))
                TimePickerField("Wake-up", timeOf(settings.wakeupTime), { t ->
                    update { it.copy(wakeupTime = fmtTime(t)) }
                    scope.launch(Dispatchers.IO) { ReminderScheduler.rescheduleSleepRemindersFromSettings(context) }
                })
            }
            Text("Per-habit reminders are set on each habit's edit screen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }

        SettingsSection("Sleep preferences") {
            Row(modifier = Modifier.fillMaxWidth().clickable { nav.navigate("settings/sleepPrefs") }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Dashboard, ideal length, start delay, display options…", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val deletedCount = habits.count { it.isDeleted }
        SettingsSection("Deleted habits") {
            if (deletedCount == 0) {
                Text("Nothing deleted. Habits you remove from Overview land here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(modifier = Modifier.fillMaxWidth().clickable { nav.navigate("settings/trash") }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${deletedCount} habit(s) in trash — restore or permanently delete", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SettingsSection("Your data") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Habits", "${habits.count { !it.isDeleted }}", "${deletedCount} deleted", Modifier.weight(1f))
                StatCard("Completions", "${completions.size}", "all time", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Goals", "${goals.size}", "", Modifier.weight(1f))
                StatCard("Mood entries", "${moodItems.size}", "${sleeps.size} sleeps", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                val name = "everyday-tracker-backup-${LocalDate.now()}.json"
                exportLauncher.launch(name)
            }, modifier = Modifier.fillMaxWidth()) { Text("Export backup (JSON)") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Import backup (JSON)") }
            Text(
                "One JSON file with habits, completions, goals, mood entries, tags, people and sleeps. Older Habit-Tracker and Pixy backups also import. Importing replaces everything after validation.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)
            )
        }

        SettingsSection("About") {
            Row(modifier = Modifier.fillMaxWidth().clickable { nav.navigate("settings/licenses") }.padding(vertical = 6.dp)) {
                Text("Open-source licenses", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(modifier = Modifier.fillMaxWidth().clickable { nav.navigate("onboarding") }.padding(vertical = 6.dp)) {
                Text("Replay welcome tour", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Everyday Tracker v1.0 — Habits • Mood • Sleep, all on-device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }

        // Danger zone
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Danger zone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                Text("Delete absolutely everything — habits, mood entries, sleeps, tags and people. This cannot be undone. Export a backup first if unsure.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
                Button(
                    onClick = { showDeleteAll = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Delete all data") }
            }
        }
    }

    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Your name") },
            text = {
                OutlinedTextField(value = profileNameDraft, onValueChange = { if (it.length <= 40) profileNameDraft = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    val n = profileNameDraft.trim()
                    update { it.copy(profileName = n) }
                    showProfileDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Cancel") } }
        )
    }

    pendingImport?.let { data ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all current data?") },
            text = { Text("Importing a backup clears the habits, mood entries and sleeps currently on this device. The file has been validated:\n\n${data.countsSummary}\n\nContinue?") },
            confirmButton = {
                Button(onClick = {
                    pendingImport = null
                    scope.launch(Dispatchers.IO) {
                        BackupManager.applyReplace(store, data)
                        withContext(Dispatchers.Main) { Toast.makeText(context, data.countsSummary, Toast.LENGTH_LONG).show() }
                    }
                }) { Text("Replace everything") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } }
        )
    }
    if (importError != null) {
        AlertDialog(
            onDismissRequest = { importError = null },
            title = { Text("Import failed") },
            text = { Text(importError!!) },
            confirmButton = { TextButton(onClick = { importError = null }) { Text("OK") } }
        )
    }
    if (showDeleteAll) {
        TypedConfirmDialog(
            title = "Delete everything?",
            text = "This permanently deletes all habits, completions, goals, mood entries, tags, people and sleeps on this device. Your theme preference is kept.",
            requiredPhrase = "DELETE ALL DATA",
            confirmText = "Delete all data",
            onDismiss = { showDeleteAll = false },
            onConfirm = {
                showDeleteAll = false
                scope.launch(Dispatchers.IO) {
                    store.deleteAllData()
                    withContext(Dispatchers.Main) { Toast.makeText(context, "All data deleted", Toast.LENGTH_SHORT).show() }
                }
            }
        )
    }
}

@Composable
fun TrashScreen(nav: NavController) {
    val store = AppStore.get()
    val habits by store.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingPermanent by remember { mutableStateOf<com.everydaytracker.app.data.HabitEntity?>(null) }
    val deleted = habits.filter { it.isDeleted }.sortedByDescending { it.deletedAtMs ?: 0 }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Deleted habits", onBack = { nav.popBackStack() })
        if (deleted.isEmpty()) {
            EmptyState("Nothing deleted. Habits you remove from Overview land here.")
        } else {
            Text("${deleted.size} habit(s) in trash. Restoring brings back its history and goal links.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            deleted.forEach { habit ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(habit.color, 14)
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(habit.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            val deletedText = habit.deletedAtMs?.let { ms ->
                                java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
                                    .format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
                            } ?: "—"
                            Text(
                                "Deleted $deletedText" + if (habit.isTemporary && habit.endDate != null) " • was ending ${fmtStrDate(habit.endDate!!, "MMM d, yyyy")}" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {
                            scope.launch(Dispatchers.IO) {
                                store.restoreHabit(habit)
                                withContext(Dispatchers.Main) { Toast.makeText(context, "\"${habit.name}\" restored", Toast.LENGTH_SHORT).show() }
                            }
                        }) { Text("Restore") }
                        IconButton(onClick = { pendingPermanent = habit.packages }) { Icon(Icons.Filled.Delete, "Delete permanently", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    pendingPermanent?.let { habit ->
        AlertDialog(
            onDismissRequest = { pendingPermanent = null },
            title = { Text("Delete permanently?") },
            text = { Text("\"${habit.name}\" and all of its completion history will be removed from the database, analytics, and linked goals. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            store.deleteHabitPermanently(habit.id)
                            withContext(Dispatchers.Main) { Toast.makeText(context, "\"${habit.name}\" permanently deleted", Toast.LENGTH_SHORT).show() }
                        }
                        pendingPermanent = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete permanently") }
            },
            dismissButton = { TextButton(onClick = { pendingPermanent = null }) { Text("Cancel") } }
        )
    }
}

// Small helper kept for readability of the permanent-delete call site above.
private val com.everydaytracker.app.data.HabitEntity.packages: com.everydaytracker.app.data.HabitEntity get() = this

@Composable
fun SleepPrefsScreen(nav: NavController) {
    val store = AppStore.get()
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val scope = rememberCoroutineScope()
    fun update(transform: (AppSettings) -> AppSettings) {
        scope.launch(Dispatchers.IO) { store.settingsRepo.update(transform) }
    }
    var dialog by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Sleep preferences", onBack = { nav.popBackStack() })
        SettingsSection("Dashboard") {
            PrefValueRow("Dashboard duration", when (settings.sleepDashboardDuration) {
                "-7" -> "Last week"; "-14" -> "Last two weeks"; "-30" -> "Last month"; "-365" -> "Last year"; else -> "All time"
            }) { dialog = "duration" }
            PrefValueRow("Ideal sleep length", "${settings.idealSleepHours}h") { dialog = "ideal" }
            PrefValueRow("Sleep start delay", if (settings.sleepStartDelayMin == 0) "None" else "${settings.sleepStartDelayMin} min") { dialog = "delay" }
        }
        SettingsSection("Display") {
            SwitchRow("Compact view (hide seconds/timezone)", settings.compactView, { update { s -> s.copy(compactView = it) } })
            SwitchRow("Show average sleep durations", settings.showAverageSleepDurations, { update { s -> s.copy(showAverageSleepDurations = it) } })
            SwitchRow("Show average daily sums", settings.showAverageDailySums, { update { s -> s.copy(showAverageDailySums = it) } })
            SwitchRow("Ignore empty days in daily average", settings.ignoreEmptyDays, { update { s -> s.copy(ignoreEmptyDays = it) } })
            SwitchRow("Use median for daily stat", settings.useMedian, { update { s -> s.copy(useMedian = it) } })
        }
        SettingsSection("Past sleeps list") {
            SwitchRow("Show awake-for duration", settings.showAwakeFor, { update { s -> s.copy(showAwakeFor = it) } })
            SwitchRow("Show rating & note indicator", settings.showRatingInList, { update { s -> s.copy(showRatingInList = it) } })
        }
        Text("Start delay is added to the start time when you stop tracking (for falling-asleep time). It never applies to imports or manual edits.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
    }

    when (dialog) {
        "duration" -> SelectionDialog(
            title = "Dashboard duration",
            options = listOf("-7" to "Last week", "-14" to "Last two weeks", "-30" to "Last month", "-365" to "Last year", "0" to "All time"),
            selected = settings.sleepDashboardDuration,
            onDismiss = { dialog = null },
            onSelect = { update { s -> s.copy(sleepDashboardDuration = it) }; dialog = null }
        )
        "ideal" -> SelectionDialog(
            title = "Ideal sleep length",
            options = (4..28).map { i -> val v = i / 2.0; "${v.toFloat()}" to "${v}h" },
            selected = settings.idealSleepHours.toString(),
            onDismiss = { dialog = null },
            onSelect = { v -> update { s -> s.copy(idealSleepHours = v.toFloat()) }; dialog = null }
        )
        "delay" -> SelectionDialog(
            title = "Sleep start delay",
            options = listOf(0, 1, 5, 10, 15, 30, 45, 60).map { it.toString() to if (it == 0) "None" else "$it min" },
            selected = settings.sleepStartDelayMin.toString(),
            onDismiss = { dialog = null },
            onSelect = { v -> update { s -> s.copy(sleepStartDelayMin = v.toInt()) }; dialog = null }
        )
    }
}

@Composable
private fun PrefValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("  ›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SelectionDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(value) }.padding(vertical = 4.dp)
                    ) {
                        RadioButton(selected = selected == value, onClick = { onSelect(value) })
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun LicensesScreen(nav: NavController) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Licenses & credits", onBack = { nav.popBackStack() })
        Text("Everyday Tracker combines three local-first trackers into one on-device app. No accounts, no ads, no network permission.", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(12.dp))
        listOf(
            "Habits" to "Feature set and math recreated from the Habit-Tracker web app (goals, streaks, analytics, soft-delete trash, backup validation).",
            "Mood" to "Daily check-in flow, pixel calendar, emotions/tags/people model and statistics recreated from the Pixy mood tracker design. Backend services (feedback, analytics) intentionally omitted — the app is fully offline.",
            "Sleep" to "Manual start/stop tracking with ~0% background drain recreated from Plees Tracker (idle foreground service + persisted start timestamp). Delete-any-entry and manual add were added at the owner's request.",
            "Android Jetpack Compose / Material 3" to "UI toolkit (Apache-2.0).",
            "AndroidX Room" to "On-device SQLite database layer (Apache-2.0).",
            "AndroidX DataStore" to "Preferences storage (Apache-2.0).",
            "Kotlin Coroutines" to "Asynchronous work (Apache-2.0).",
            "JUnit" to "Unit tests (EPL-1.0)."
        ).forEach { (title, body) ->
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val store = AppStore.get()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(0) }
    var reminderTime by remember { mutableStateOf(LocalTime.of(20, 0)) }
    val pages = listOf(
        Triple("Everyday Tracker", "Three gentle trackers in one private, offline app: habits, mood, and sleep. No accounts, no ads, no internet.", null),
        Triple("Habits, at a glance", "A Monday-first calendar, due/done lists, streaks and goals. Delete something by mistake? It waits in the trash until you say otherwise. Export everything as JSON any time.", null),
        Triple("Mood, in pixels", "One quick check-in a day paints your calendar. Emotions, tags, people and notes — and your sleep quality flows in automatically from the Sleep tracker, so you never answer the same question twice.", null),
        Triple("Sleep, without battery drain", "Just press Start when you go to bed and Stop when you wake up. No sensors, no polling, no wakelocks — tracking uses a single idle notification, so it costs ~0% battery.", null),
        Triple("A gentle reminder?", "We'll nudge you once a day at a time you choose — and skip days you've already logged.", "reminder")
    )
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onFinish) { Text("Skip") }
        }
        val (title, body, special) = pages[page]
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (special == "reminder") {
                Spacer(Modifier.height(18.dp))
                TimePickerField("Daily check-in reminder", reminderTime, { reminderTime = it })
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    context.ensureNotificationPermission()
                    val t = "%02d:%02d".format(reminderTime.hour, reminderTime.minute)
                    scope.launch(Dispatchers.IO) {
                        store.settingsRepo.update { it.copy(moodReminderEnabled = true, moodReminderTime = t) }
                        ReminderScheduler.rescheduleMoodReminderFromSettings(context)
                    }
                    onFinish()
                }) { Text("Enable reminder & finish") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
            pages.indices.forEach { i ->
                Box(modifier = Modifier.size(if (i == page) 10.dp else 8.dp).clip(CircleShape).background(if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)))
            }
        }
        Spacer(Modifier.height(14.dp))
        if (page < pages.lastIndex) {
            Button(onClick = { page++ }, modifier = Modifier.fillMaxWidth()) { Text("Next") }
        } else {
            Button(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("Finish") }
        }
    }
}

// Keep a reference for duration formatting examples elsewhere if needed.
@Suppress("unused")
private fun durationSample() = formatDuration(7 * 3600_000L + 20 * 60_000L)
