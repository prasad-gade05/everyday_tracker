package com.everydaytracker.app.backup

import androidx.room.withTransaction
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.data.CompletionEntity
import com.everydaytracker.app.data.GoalEntity
import com.everydaytracker.app.data.GoalHabitEntity
import com.everydaytracker.app.data.HabitEntity
import com.everydaytracker.app.data.MoodItemEntity
import com.everydaytracker.app.data.MoodItemPersonEntity
import com.everydaytracker.app.data.MoodItemTagEntity
import com.everydaytracker.app.data.PersonEntity
import com.everydaytracker.app.data.SleepEntity
import com.everydaytracker.app.data.TagCategoryEntity
import com.everydaytracker.app.data.TagEntity
import com.everydaytracker.app.data.csvToList
import com.everydaytracker.app.data.newId
import com.everydaytracker.app.habits.isValidLocalDateStr
import com.everydaytracker.app.habits.parseLocalDateOrNull
import com.everydaytracker.app.mood.MoodRating
import com.everydaytracker.app.mood.MenstruationFlow
import com.everydaytracker.app.settings.AppSettings
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class BackupData(
    val habits: List<HabitEntity>,
    val completions: List<CompletionEntity>,
    val goals: List<GoalEntity>,
    val goalLinks: List<GoalHabitEntity>,
    val moodItems: List<MoodItemEntity>,
    val moodItemTags: List<MoodItemTagEntity>,
    val moodItemPeople: List<MoodItemPersonEntity>,
    val tags: List<TagEntity>,
    val categories: List<TagCategoryEntity>,
    val people: List<PersonEntity>,
    val sleeps: List<SleepEntity>,
    val settings: AppSettings?,
    val countsSummary: String
)

object BackupManager {

    suspend fun exportJson(store: AppStore): String {
        val db = store.db
        val habits = db.habitDao().getAll()
        val completions = db.completionDao().getAll()
        val goals = db.goalDao().getAll()
        val links = db.goalDao().allLinks()
        val mood = db.moodDao()
        val items = mood.getItems()
        val itemTags = mood.getItemTags()
        val itemPeople = mood.getItemPeople()
        val tags = mood.getTags()
        val categories = mood.getCategories()
        val people = mood.getPeople()
        val sleeps = db.sleepDao().getAllAsc()
        val settings = store.settings.first()
        val root = JSONObject()
        root.put("version", 1)
        root.put("app", "everyday-tracker")
        root.put("exportedAt", Instant.now().toString())

        root.put("habits", JSONArray().apply {
            habits.forEach { h ->
                put(JSONObject().apply {
                    put("id", h.id); put("name", h.name)
                    h.description?.let { put("description", it) }
                    put("color", h.color); put("createdAt", Instant.ofEpochMilli(h.createdAtMs).toString())
                    put("daysOfWeek", JSONArray(h.daysListJson()))
                    put("isTemporary", h.isTemporary)
                    h.durationDays?.let { put("durationDays", it) }
                    h.endDate?.let { put("endDate", it) }
                    put("isDeleted", h.isDeleted)
                    h.deletedAtMs?.let { put("deletedAt", Instant.ofEpochMilli(it).toString()) }
                    put("isPaused", h.isPaused)
                    h.pausedUntil?.let { put("pausedUntil", it) }
                    h.reminderTime?.let { put("reminderTime", it) }
                })
            }
        })
        root.put("completions", JSONArray().apply {
            completions.forEach { put(JSONObject().apply { put("id", it.id); put("habitId", it.habitId); put("date", it.date) }) }
        })
        root.put("goals", JSONArray().apply {
            goals.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id); put("name", g.name); put("color", g.color)
                    put("startDate", g.startDate); put("endDate", g.endDate)
                    put("habitIds", JSONArray(links.filter { it.goalId == g.id }.sortedBy { it.position }.map { it.habitId }))
                    put("createdAt", Instant.ofEpochMilli(g.createdAtMs).toString())
                    put("updatedAt", Instant.ofEpochMilli(g.updatedAtMs).toString())
                })
            }
        })
        root.put("moodItems", JSONArray().apply {
            items.forEach { item ->
                put(JSONObject().apply {
                    put("id", item.id); put("date", item.date)
                    put("dateTime", Instant.ofEpochMilli(item.dateTimeMs).toString())
                    put("rating", item.rating); put("message", item.message)
                    put("emotions", JSONArray(item.emotionKeysBackup()))
                    item.menstruation?.let { put("menstruation", JSONObject().put("flow", it)) }
                    put("createdAt", Instant.ofEpochMilli(item.createdAtMs).toString())
                    put("tags", itemTags.filter { it.itemId == item.id }.sortedBy { it.position }.map { JSONObject().put("id", it.tagId) }.let { JSONArray(it) })
                    put("people", itemPeople.filter { it.itemId == item.id }.sortedBy { it.position }.map { JSONObject().put("id", it.personId) }.let { JSONArray(it) })
                })
            }
        })
        root.put("tags", JSONArray().apply {
            tags.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("title", t.title); put("color", t.color)
                    put("categoryId", t.categoryId); put("isArchived", t.isArchived); put("position", t.position)
                })
            }
        })
        root.put("tagCategories", JSONArray().apply {
            categories.forEach { c -> put(JSONObject().apply { put("id", c.id); put("title", c.title); put("position", c.position) }) }
        })
        root.put("people", JSONArray().apply {
            people.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("name", p.name); p.role?.let { put("role", it) }
                    put("isArchived", p.isArchived); put("createdAt", Instant.ofEpochMilli(p.createdAtMs).toString()); put("position", p.position)
                })
            }
        })
        root.put("sleeps", JSONArray().apply {
            sleeps.forEach { s ->
                put(JSONObject().apply {
                    put("sid", s.sid); put("start", s.startMs); put("stop", s.stopMs)
                    put("rating", s.rating); put("comment", s.comment); put("wakes", s.wakes)
                })
            }
        })
        if (settings != null) {
            root.put("settings", JSONObject().apply {
                put("themeMode", settings.themeMode); put("moodScale", settings.moodScale)
                put("enabledSteps", JSONArray(settings.enabledSteps.toList()))
                put("moodReminderEnabled", settings.moodReminderEnabled); put("moodReminderTime", settings.moodReminderTime)
                put("sleepRemindersEnabled", settings.sleepRemindersEnabled); put("bedtime", settings.bedtime); put("wakeupTime", settings.wakeupTime)
                put("calendarLayout", settings.calendarLayout); put("profileName", settings.profileName)
                put("sleepDashboardDuration", settings.sleepDashboardDuration); put("idealSleepHours", settings.idealSleepHours.toDouble())
                put("sleepStartDelayMin", settings.sleepStartDelayMin); put("compactView", settings.compactView)
                put("showAverageSleepDurations", settings.showAverageSleepDurations); put("showAverageDailySums", settings.showAverageDailySums)
                put("ignoreEmptyDays", settings.ignoreEmptyDays); put("useMedian", settings.useMedian)
                put("showAwakeFor", settings.showAwakeFor); put("showRatingInList", settings.showRatingInList)
            })
        }
        return root.toString(2)
    }

    // ------------------------------------------------------------------ import

    /** Parses + sanitizes. Accepts unified, Habit-Tracker, and Pixy backup shapes. Throws on invalid JSON. */
    fun parse(jsonText: String): BackupData {
        val root = JSONObject(jsonText)

        // --- habits (shared shape with Habit-Tracker backup v2)
        val habits = mutableListOf<HabitEntity>()
        if (root.has("habits")) {
            val arr = root.getJSONArray("habits")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim().take(80)
                if (name.isEmpty()) continue
                val days = mutableListOf<Int>()
                if (o.has("daysOfWeek") && !o.isNull("daysOfWeek")) {
                    val da = o.optJSONArray("daysOfWeek")
                    if (da != null) for (j in 0 until da.length()) {
                        val d = da.optInt(j, -1)
                        if (d in 0..6 && !days.contains(d)) days += d
                    }
                }
                val endDate = o.optString("endDate").takeIf { isValidLocalDateStr(it) }
                val pausedUntil = o.optString("pausedUntil").takeIf { isValidLocalDateStr(it) }
                val reminder = o.optString("reminderTime").takeIf { validTime(it) }
                habits += HabitEntity(
                    id = o.optString("id").ifBlank { newId() },
                    name = name,
                    description = o.optString("description").trim().ifBlank { null },
                    color = o.optString("color").ifBlank { "#3B82F6" },
                    createdAtMs = parseInstantMs(o.opt("createdAt")) ?: System.currentTimeMillis(),
                    daysOfWeek = days.joinToString(","),
                    isTemporary = o.optBoolean("isTemporary", false),
                    durationDays = if (o.has("durationDays")) o.optInt("durationDays") else null,
                    endDate = endDate,
                    isDeleted = o.optBoolean("isDeleted", false),
                    deletedAtMs = parseInstantMs(o.opt("deletedAt")),
                    isPaused = o.optBoolean("isPaused", false),
                    pausedUntil = pausedUntil,
                    reminderTime = reminder
                )
            }
        }
        val habitIds = habits.map { it.id }.toSet()

        // --- completions: drop dangling + dedupe habit|date (web behaviour)
        val completions = mutableListOf<CompletionEntity>()
        val seenComp = mutableSetOf<String>()
        if (root.has("completions")) {
            val arr = root.getJSONArray("completions")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val hid = o.optString("habitId")
                val date = o.optString("date")
                if (!habitIds.contains(hid) || !isValidLocalDateStr(date)) continue
                if (!seenComp.add("$hid|$date")) continue
                completions += CompletionEntity(
                    id = o.optString("id").ifBlank { newId() }, habitId = hid, date = date
                )
            }
        }

        // --- goals
        val goals = mutableListOf<GoalEntity>()
        val goalLinks = mutableListOf<GoalHabitEntity>()
        if (root.has("goals")) {
            val arr = root.getJSONArray("goals")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim().take(60)
                val start = o.optString("startDate"); val end = o.optString("endDate")
                if (name.isEmpty() || !isValidLocalDateStr(start) || !isValidLocalDateStr(end)) continue
                val s = parseLocalDateOrNull(start)!!; val e = parseLocalDateOrNull(end)!!
                if (e.isBefore(s)) continue
                val gid = o.optString("id").ifBlank { newId() }
                goals += GoalEntity(
                    id = gid, name = name,
                    color = o.optString("color").ifBlank { "#3B82F6" },
                    startDate = start, endDate = end,
                    createdAtMs = parseInstantMs(o.opt("createdAt")) ?: System.currentTimeMillis(),
                    updatedAtMs = parseInstantMs(o.opt("updatedAt")) ?: System.currentTimeMillis()
                )
                val linked = mutableListOf<String>()
                val ha = o.optJSONArray("habitIds")
                if (ha != null) for (j in 0 until ha.length()) {
                    val hid = ha.optString(j)
                    if (habitIds.contains(hid) && !linked.contains(hid)) linked += hid
                }
                linked.forEachIndexed { idx, hid -> goalLinks += GoalHabitEntity(gid, hid, idx) }
            }
        }

        // --- mood: unified "moodItems" or Pixy "items"
        val moodItems = mutableListOf<MoodItemEntity>()
        val moodTags = mutableListOf<MoodItemTagEntity>()
        val moodPeople = mutableListOf<MoodItemPersonEntity>()
        // Tags/people parsed first so refs can be validated (Pixy tags may live in settings? No: top-level.)
        val categories = parseCategories(root)
        val categoryIds = categories.map { it.id }.toSet()
        val tags = parseTags(root, categoryIds)
        val tagIds = tags.map { it.id }.toSet()
        val people = parsePeople(root)
        val personIds = people.map { it.id }.toSet()

        val itemsKey = when {
            root.has("moodItems") -> "moodItems"
            root.has("items") -> "items"
            else -> null
        }
        if (itemsKey != null) {
            val arr = root.getJSONArray(itemsKey)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val dateTimeMs = parseInstantMs(o.opt("dateTime")) ?: parseInstantMs(o.opt("dateTimeMs"))
                var date = o.optString("date")
                if (!isValidLocalDateStr(date)) {
                    date = if (dateTimeMs != null) Instant.ofEpochMilli(dateTimeMs).atZone(ZoneId.systemDefault()).toLocalDate().toString() else continue
                }
                val dt = dateTimeMs ?: run {
                    val d = parseLocalDateOrNull(date)!!
                    d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
                val ratingKey = o.optString("rating")
                val rating = MoodRating.entries.firstOrNull { it.key == ratingKey }?.key ?: MoodRating.NEUTRAL.key
                val emotions = mutableListOf<String>()
                val ea = o.optJSONArray("emotions")
                if (ea != null) for (j in 0 until ea.length()) {
                    val k = ea.optString(j).trim()
                    if (k.isNotEmpty() && !emotions.contains(k)) emotions += k
                }
                val menstruation = when (val m = o.opt("menstruation")) {
                    is JSONObject -> m.optString("flow").takeIf { MenstruationFlow.fromKey(it) != null }
                    is String -> m.takeIf { MenstruationFlow.fromKey(it) != null }
                    else -> null
                }
                val item = MoodItemEntity(
                    id = o.optString("id").ifBlank { newId() },
                    date = date, dateTimeMs = dt, rating = rating,
                    message = o.optString("message").take(10_000),
                    emotions = emotions.joinToString(","),
                    menstruation = menstruation,
                    createdAtMs = parseInstantMs(o.opt("createdAt")) ?: dt
                )
                moodItems += item
                val tIds = refIds(o.optJSONArray("tags"))
                tIds.filter { tagIds.contains(it) }.forEachIndexed { idx, tid -> moodTags += MoodItemTagEntity(item.id, tid, idx) }
                val pIds = refIds(o.optJSONArray("people"))
                pIds.filter { personIds.contains(it) }.forEachIndexed { idx, pid -> moodPeople += MoodItemPersonEntity(item.id, pid, idx) }
            }
        }

        // --- sleeps
        val sleeps = mutableListOf<SleepEntity>()
        if (root.has("sleeps")) {
            val arr = root.getJSONArray("sleeps")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val start = o.optLong("start", 0); val stop = o.optLong("stop", 0)
                if (start <= 0 || stop <= start) continue
                sleeps += SleepEntity(
                    sid = o.optInt("sid", 0),
                    startMs = start, stopMs = stop,
                    rating = o.optInt("rating", 0).coerceIn(0, 5),
                    comment = o.optString("comment"),
                    wakes = o.optInt("wakes", 0).coerceAtLeast(0)
                )
            }
        }

        val settings = parseSettings(root)
        val summary = "Imported ${habits.size} habits, ${completions.size} completions, ${goals.size} goals, ${moodItems.size} mood entries, ${sleeps.size} sleeps."
        return BackupData(habits, completions, goals, goalLinks, moodItems, moodTags, moodPeople, tags, categories, people, sleeps, settings, summary)
    }

    suspend fun applyReplace(store: AppStore, data: BackupData) {
        val db = store.db
        db.withTransaction {
            db.habitDao().deleteAll(); db.completionDao().deleteAll()
            db.goalDao().deleteAllLinks(); db.goalDao().deleteAll()
            db.moodDao().deleteAllItemTags(); db.moodDao().deleteAllItemPeople()
            db.moodDao().deleteAllItems(); db.moodDao().deleteAllTags()
            db.moodDao().deleteAllCategories(); db.moodDao().deleteAllPeople()
            db.sleepDao().deleteAll()

            db.habitDao().upsertAll(data.habits)
            db.completionDao().insertAll(data.completions)
            db.goalDao().upsertAll(data.goals)
            db.goalDao().upsertLinks(data.goalLinks)
            val cats = if (data.categories.any { it.id == "general" }) data.categories
                else listOf(TagCategoryEntity("general", "General", 0)) + data.categories
            db.moodDao().upsertCategories(cats)
            db.moodDao().upsertTags(data.tags)
            db.moodDao().upsertPeople(data.people)
            db.moodDao().upsertItems(data.moodItems)
            db.moodDao().upsertItemTags(data.moodItemTags)
            db.moodDao().upsertItemPeople(data.moodItemPeople)
            db.sleepDao().insertAll(data.sleeps)
        }
        store.sleepSession.clearStart()
        store.seedDefaultsIfEmpty()
        data.settings?.let { subset ->
            store.settingsRepo.update { cur ->
                cur.copy(
                    themeMode = subset.themeMode, moodScale = subset.moodScale, enabledSteps = subset.enabledSteps,
                    moodReminderEnabled = subset.moodReminderEnabled, moodReminderTime = subset.moodReminderTime,
                    sleepRemindersEnabled = subset.sleepRemindersEnabled, bedtime = subset.bedtime, wakeupTime = subset.wakeupTime,
                    calendarLayout = subset.calendarLayout, profileName = subset.profileName,
                    sleepDashboardDuration = subset.sleepDashboardDuration, idealSleepHours = subset.idealSleepHours,
                    sleepStartDelayMin = subset.sleepStartDelayMin, compactView = subset.compactView,
                    showAverageSleepDurations = subset.showAverageSleepDurations, showAverageDailySums = subset.showAverageDailySums,
                    ignoreEmptyDays = subset.ignoreEmptyDays, useMedian = subset.useMedian,
                    showAwakeFor = subset.showAwakeFor, showRatingInList = subset.showRatingInList
                )
            }
        }
        com.everydaytracker.app.reminders.ReminderScheduler.rescheduleAll(store.appContext)
    }

    // ------------------------------------------------------------------ helpers

    private fun parseCategories(root: JSONObject): List<TagCategoryEntity> {
        val out = mutableListOf<TagCategoryEntity>()
        fun fromArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                val title = o.optString("title").trim()
                if (title.isBlank()) continue
                if (out.none { it.id == id }) out += TagCategoryEntity(id, title, o.optInt("position", out.size))
            }
        }
        fromArray(root.optJSONArray("tagCategories"))
        if (root.has("settings")) fromArray(root.optJSONObject("settings")?.optJSONArray("tagCategories"))
        if (out.none { it.id == "general" }) out.add(0, TagCategoryEntity("general", "General", 0))
        return out
    }

    private fun parseTags(root: JSONObject, categoryIds: Set<String>): List<TagEntity> {
        val out = mutableListOf<TagEntity>()
        val arr = root.optJSONArray("tags") ?: return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim().take(30)
            if (title.isBlank()) continue
            val cat = o.optString("categoryId").ifBlank { "general" }
            out += TagEntity(
                id = o.optString("id").ifBlank { newId() },
                title = title,
                color = o.optString("color").ifBlank { "slate" },
                categoryId = if (categoryIds.contains(cat)) cat else "general",
                isArchived = o.optBoolean("isArchived", false),
                position = o.optInt("position", i)
            )
        }
        return out
    }

    private fun parsePeople(root: JSONObject): List<PersonEntity> {
        val out = mutableListOf<PersonEntity>()
        val arr = root.optJSONArray("people") ?: return out
        val roles = setOf("partner", "parent", "child", "sibling", "friend", "flatmate", "colleague", "other")
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim().take(30)
            if (name.isBlank()) continue
            val role = o.optString("role").takeIf { roles.contains(it) }
            out += PersonEntity(
                id = o.optString("id").ifBlank { newId() },
                name = name, role = role,
                isArchived = o.optBoolean("isArchived", false),
                createdAtMs = parseInstantMs(o.opt("createdAt")) ?: System.currentTimeMillis(),
                position = o.optInt("position", i)
            )
        }
        return out
    }

    private fun parseSettings(root: JSONObject): AppSettings? {
        val o = root.optJSONObject("settings") ?: return null
        val d = AppSettings()
        val stepsAllowed = setOf("tags", "people", "menstruation", "emotions", "message")
        val steps = mutableSetOf<String>()
        val sa = o.optJSONArray("enabledSteps") ?: o.optJSONArray("steps")
        if (sa != null) for (i in 0 until sa.length()) {
            val s = sa.optString(i)
            val key = when (s) {
                "tags" -> "tags"; "people" -> "people"; "menstruation" -> "menstruation"
                "emotions" -> "emotions"; "message" -> "message"; "photos" -> null; "sleep" -> null; "rating" -> null; "feedback" -> null
                else -> s.takeIf { stepsAllowed.contains(it) }
            }
            if (key != null) steps.add(key)
        }
        fun timeOr(key: String, fallback: String): String {
            val v = o.optString(key)
            return if (validTime(v)) v else fallback
        }
        val theme = o.optString("themeMode", o.optString("colorScheme", d.themeMode))
        val scaleRaw = o.optString("moodScale", o.optString("scaleType", d.moodScale))
        val scale = when (scaleRaw) {
            "rdylgn", "rdyg", "rdylgn_old" -> scaleRaw
            else -> if (scaleRaw.contains("RdYG", ignoreCase = true) && !scaleRaw.contains("RdYlGn", ignoreCase = true)) "rdyg" else "rdylgn"
        }
        return d.copy(
            themeMode = if (theme in setOf("system", "light", "dark", "System", "Light", "Dark")) theme.lowercase() else d.themeMode,
            moodScale = scale,
            enabledSteps = if (steps.isEmpty() && sa == null) d.enabledSteps else steps,
            moodReminderEnabled = o.optBoolean("moodReminderEnabled", o.optBoolean("reminderEnabled", d.moodReminderEnabled)),
            moodReminderTime = timeOr("moodReminderTime", timeOr("reminderTime", d.moodReminderTime)),
            sleepRemindersEnabled = o.optBoolean("sleepRemindersEnabled", d.sleepRemindersEnabled),
            bedtime = timeOr("bedtime", d.bedtime),
            wakeupTime = timeOr("wakeupTime", timeOr("wakeup", d.wakeupTime)),
            calendarLayout = o.optString("calendarLayout", d.calendarLayout).takeIf { it == "calendar" || it == "timeline" } ?: d.calendarLayout,
            profileName = o.optString("profileName").trim().take(40),
            sleepDashboardDuration = o.optString("sleepDashboardDuration", d.sleepDashboardDuration),
            idealSleepHours = o.optDouble("idealSleepHours", d.idealSleepHours.toDouble()).toFloat().coerceIn(2f, 14f),
            sleepStartDelayMin = o.optInt("sleepStartDelayMin", d.sleepStartDelayMin),
            compactView = o.optBoolean("compactView", d.compactView),
            showAverageSleepDurations = o.optBoolean("showAverageSleepDurations", d.showAverageSleepDurations),
            showAverageDailySums = o.optBoolean("showAverageDailySums", d.showAverageDailySums),
            ignoreEmptyDays = o.optBoolean("ignoreEmptyDays", d.ignoreEmptyDays),
            useMedian = o.optBoolean("useMedian", d.useMedian),
            showAwakeFor = o.optBoolean("showAwakeFor", d.showAwakeFor),
            showRatingInList = o.optBoolean("showRatingInList", d.showRatingInList)
        )
    }

    private fun refIds(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val v = arr.opt(i)
            val id = when (v) {
                is JSONObject -> v.optString("id")
                is String -> v
                else -> ""
            }
            if (id.isNotBlank() && !out.contains(id)) out += id
        }
        return out
    }

    private fun validTime(v: String?): Boolean {
        if (v.isNullOrBlank()) return false
        val p = v.split(":")
        if (p.size != 2) return false
        val h = p[0].toIntOrNull() ?: return false
        val m = p[1].toIntOrNull() ?: return false
        return h in 0..23 && m in 0..59
    }

    private fun parseInstantMs(v: Any?): Long? = when (v) {
        null, JSONObject.NULL -> null
        is Number -> if (v.toLong() > 0) v.toLong() else null
        is String -> {
            if (v.isBlank()) null
            else try { java.time.OffsetDateTime.parse(v).toInstant().toEpochMilli() } catch (e: Exception) {
                try { Instant.parse(v).toEpochMilli() } catch (e2: Exception) {
                    try { LocalDateTime.parse(v).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() } catch (e3: Exception) { null }
                }
            }
        }
        else -> null
    }

    private fun HabitEntity.daysListJson(): List<Int> =
        daysOfWeek.csvToList().mapNotNull { it.toIntOrNull() }

    private fun MoodItemEntity.emotionKeysBackup(): List<String> = emotions.csvToList()
}
