package com.everydaytracker.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.everydaytracker.app.habits.CompletionIndex
import com.everydaytracker.app.habits.ParsedHabit
import com.everydaytracker.app.habits.buildCompletionIndex
import com.everydaytracker.app.habits.parseHabits
import com.everydaytracker.app.habits.toDateStr
import com.everydaytracker.app.mood.SleepQuality
import com.everydaytracker.app.mood.sleepQualityByDate as computeSleepQualityByDate
import com.everydaytracker.app.reminders.ReminderScheduler
import com.everydaytracker.app.settings.AppSettings
import com.everydaytracker.app.settings.SettingsRepository
import com.everydaytracker.app.settings.SleepSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/**
 * Single local store for the whole app. Room flows are cached as hot eager StateFlows
 * so switching tabs/panels renders immediately from memory with no SQLite re-queries.
 */
class AppStore private constructor(context: Context) {
    val appContext: Context = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val db: AppDatabase = Room.databaseBuilder(appContext, AppDatabase::class.java, "everyday.db")
        .addMigrations()
        .build()

    val settingsRepo = SettingsRepository(appContext)
    /** Null until DataStore finishes its initial disk read (avoids flashing onboarding). */
    val settingsState: StateFlow<AppSettings?> = settingsRepo.settings
        .stateIn(scope, SharingStarted.Eagerly, null)
    val settings: Flow<AppSettings> = settingsState.filterNotNull()
    val currentSettings: AppSettings get() = settingsState.value ?: AppSettings()

    val sleepSession = SleepSessionStore(appContext)

    private val _sleepStartMs = MutableStateFlow(sleepSession.getStartMs())
    /** Non-zero while a sleep is being tracked (Plees in-progress state). */
    val sleepStartMs: StateFlow<Long> = _sleepStartMs.asStateFlow()

    val habits: StateFlow<List<HabitEntity>> = db.habitDao().observeAll()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val completions: StateFlow<List<CompletionEntity>> = db.completionDao().observeAll()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val goals: StateFlow<List<GoalEntity>> = db.goalDao().observeAll()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val goalLinks: StateFlow<List<GoalHabitEntity>> = db.goalDao().observeLinks()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val moodItems: StateFlow<List<MoodItemEntity>> = db.moodDao().observeItems()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val moodItemTags: StateFlow<List<MoodItemTagEntity>> = db.moodDao().observeItemTags()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val moodItemPeople: StateFlow<List<MoodItemPersonEntity>> = db.moodDao().observeItemPeople()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val tags: StateFlow<List<TagEntity>> = db.moodDao().observeTags()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val tagCategories: StateFlow<List<TagCategoryEntity>> = db.moodDao().observeCategories()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val people: StateFlow<List<PersonEntity>> = db.moodDao().observePeople()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val sleeps: StateFlow<List<SleepEntity>> = db.sleepDao().observeAllDesc()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    // Shared precomputed indices updated off the main thread whenever source tables change.
    val parsedHabits: StateFlow<List<ParsedHabit>> = habits
        .map { parseHabits(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val completionIndex: StateFlow<CompletionIndex> = completions
        .map { buildCompletionIndex(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, CompletionIndex(emptyMap(), emptySet()))

    val sleepQualityByDate: StateFlow<Map<String, SleepQuality>> = sleeps
        .map { computeSleepQualityByDate(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val moodTagIdsByItem: StateFlow<Map<String, List<String>>> = moodItemTags
        .map { rows -> rows.groupBy({ it.itemId }) { it.tagId } }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val moodPersonIdsByItem: StateFlow<Map<String, List<String>>> = moodItemPeople
        .map { rows -> rows.groupBy({ it.itemId }) { it.personId } }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val tagById: StateFlow<Map<String, TagEntity>> = tags
        .map { list -> list.associateBy { it.id } }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val personById: StateFlow<Map<String, PersonEntity>> = people
        .map { list -> list.associateBy { it.id } }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    suspend fun seedDefaultsIfEmpty() {
        val mood = db.moodDao()
        if (mood.getCategories().isEmpty()) {
            mood.upsertCategories(DEFAULT_CATEGORIES)
        }
        if (mood.getTags().isEmpty()) {
            mood.upsertTags(DEFAULT_TAGS)
        }
    }

    // ------------------------------------------------------------ habits

    suspend fun upsertHabit(habit: HabitEntity) {
        db.habitDao().upsert(habit)
        ReminderScheduler.rescheduleHabit(appContext, habit)
    }

    suspend fun toggleCompletion(habitId: String, date: LocalDate) {
        val dateStr = date.toDateStr()
        val dao = db.completionDao()
        if (dao.countFor(habitId, dateStr) > 0) dao.delete(habitId, dateStr)
        else dao.insert(CompletionEntity(habitId = habitId, date = dateStr))
    }

    suspend fun softDeleteHabit(habit: HabitEntity) {
        db.habitDao().upsert(habit.copy(isDeleted = true, deletedAtMs = System.currentTimeMillis()))
        ReminderScheduler.cancelHabit(appContext, habit.id)
    }

    suspend fun restoreHabit(habit: HabitEntity) {
        db.habitDao().upsert(habit.copy(isDeleted = false, deletedAtMs = null))
        ReminderScheduler.rescheduleHabit(appContext, habit.copy(isDeleted = false))
    }

    /** Transactional permanent delete: habit + completions + goal links (web behaviour). */
    suspend fun deleteHabitPermanently(habitId: String) {
        db.withTransaction {
            db.habitDao().deleteById(habitId)
            db.completionDao().deleteForHabit(habitId)
            db.goalDao().deleteLinksForHabit(habitId)
            // Bump updatedAt of goals that linked it.
            val now = System.currentTimeMillis()
            db.goalDao().getAll().forEach { g -> db.goalDao().upsert(g.copy(updatedAtMs = now)) }
        }
        ReminderScheduler.cancelHabit(appContext, habitId)
    }

    suspend fun upsertGoal(goal: GoalEntity, habitIds: List<String>) {
        db.withTransaction {
            db.goalDao().upsert(goal)
            db.goalDao().deleteLinksForGoal(goal.id)
            db.goalDao().upsertLinks(habitIds.mapIndexed { i, hid -> GoalHabitEntity(goal.id, hid, i) })
        }
    }

    suspend fun deleteGoal(goalId: String) {
        db.withTransaction {
            db.goalDao().deleteLinksForGoal(goalId)
            db.goalDao().deleteById(goalId)
        }
    }

    // ------------------------------------------------------------ mood

    suspend fun saveMoodItem(item: MoodItemEntity, tagIds: List<String>, personIds: List<String>) {
        db.withTransaction {
            db.moodDao().upsertItem(item)
            db.moodDao().deleteItemTags(item.id)
            db.moodDao().deleteItemPeople(item.id)
            db.moodDao().upsertItemTags(tagIds.mapIndexed { i, t -> MoodItemTagEntity(item.id, t, i) })
            db.moodDao().upsertItemPeople(personIds.mapIndexed { i, p -> MoodItemPersonEntity(item.id, p, i) })
        }
        ReminderScheduler.rescheduleMoodReminder(appContext)
    }

    suspend fun deleteMoodItem(id: String) {
        db.withTransaction {
            db.moodDao().deleteItem(id)
            db.moodDao().deleteItemTags(id)
            db.moodDao().deleteItemPeople(id)
        }
        ReminderScheduler.rescheduleMoodReminder(appContext)
    }

    suspend fun upsertTag(tag: TagEntity) = db.moodDao().upsertTag(tag)

    suspend fun deleteTag(tagId: String) {
        db.withTransaction {
            db.moodDao().deleteTag(tagId)
            db.moodDao().deleteRefsForTag(tagId)
        }
    }

    suspend fun upsertCategory(category: TagCategoryEntity) = db.moodDao().upsertCategory(category)

    /** Deleting a category moves its tags back to General (Pixy behaviour). */
    suspend fun deleteCategory(categoryId: String) {
        db.withTransaction {
            val mood = db.moodDao()
            mood.getTags().filter { it.categoryId == categoryId }.forEach {
                mood.upsertTag(it.copy(categoryId = "general"))
            }
            mood.deleteCategory(categoryId)
        }
    }

    suspend fun upsertPerson(person: PersonEntity) = db.moodDao().upsertPerson(person)

    suspend fun deletePerson(personId: String) {
        db.withTransaction {
            db.moodDao().deletePerson(personId)
            db.moodDao().deleteRefsForPerson(personId)
        }
    }

    // ------------------------------------------------------------ sleep

    fun startSleepTracking(startMs: Long = System.currentTimeMillis()) {
        sleepSession.setStart(startMs)
        _sleepStartMs.value = startMs
    }

    /** Stops tracking, applies the Plees start-delay (clamped), stores the row. Returns it. */
    suspend fun stopSleepTracking(startDelayMin: Int): SleepEntity? {
        val start = sleepSession.getStartMs()
        if (start <= 0L) return null
        val stop = System.currentTimeMillis()
        var adjustedStart = start + startDelayMin * 60_000L
        if (adjustedStart > stop) adjustedStart = stop
        val entity = SleepEntity(startMs = adjustedStart, stopMs = stop)
        db.sleepDao().insert(entity)
        sleepSession.clearStart()
        _sleepStartMs.value = 0L
        return entity
    }

    suspend fun upsertSleep(sleep: SleepEntity) = db.sleepDao().upsert(sleep)
    suspend fun insertSleep(sleep: SleepEntity): Long = db.sleepDao().insert(sleep)
    suspend fun deleteSleep(sid: Int) = db.sleepDao().deleteById(sid)
    suspend fun deleteAllSleeps() = db.sleepDao().deleteAll()

    /** Re-insert a deleted sleep keeping its sid (Undo after swipe-delete). */
    suspend fun restoreSleep(sleep: SleepEntity) {
        db.sleepDao().insert(sleep)
    }

    // ------------------------------------------------------------ wipe

    suspend fun deleteAllData() {
        db.withTransaction {
            db.habitDao().deleteAll()
            db.completionDao().deleteAll()
            db.goalDao().deleteAllLinks()
            db.goalDao().deleteAll()
            db.moodDao().deleteAllItemTags()
            db.moodDao().deleteAllItemPeople()
            db.moodDao().deleteAllItems()
            db.moodDao().deleteAllTags()
            db.moodDao().deleteAllCategories()
            db.moodDao().deleteAllPeople()
            db.sleepDao().deleteAll()
        }
        sleepSession.clearStart()
        _sleepStartMs.value = 0L
        seedDefaultsIfEmpty()
        ReminderScheduler.cancelAll(appContext)
    }

    companion object {
        @Volatile
        private var instance: AppStore? = null

        fun init(context: Context): AppStore {
            return instance ?: synchronized(this) {
                instance ?: AppStore(context).also { instance = it }
            }
        }

        fun get(): AppStore = checkNotNull(instance) { "AppStore.init() not called" }

        val DEFAULT_CATEGORIES = listOf(TagCategoryEntity(id = "general", title = "General", position = 0))

        // Pixy's 18 seeded tags, titles/colors exactly as in tags-provider.
        val DEFAULT_TAGS: List<TagEntity> = listOf(
            "Family 🏡" to "slate", "Friends 🤝" to "orange", "Love ❤️" to "red",
            "Sport 🏃‍♂️" to "blue", "Relax 🛀" to "teal", "Reading 📚" to "purple",
            "Cleaning 🧹" to "indigo", "Sleep early 🛌" to "amber", "Eat Healthy 🥗" to "green",
            "Shopping 🛍️" to "pink", "Gaming 🎮" to "slate", "Watching TV 📺" to "orange",
            "Mindfulness 🧘‍♂️" to "cyan", "Nature 🌳" to "lime", "Creativity 🎨" to "teal",
            "Social Media 📱" to "blue", "Work 💼" to "slate", "Travel ✈️" to "sky"
        ).mapIndexed { i, (title, color) ->
            TagEntity(title = title, color = color, categoryId = "general", position = i)
        }
    }
}
