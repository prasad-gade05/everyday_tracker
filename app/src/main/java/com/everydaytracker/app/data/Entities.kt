package com.everydaytracker.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

/** CSV helpers for list columns stored as text (empty string = empty list). */
fun List<String>.toCsv(): String = joinToString(",")
fun String?.csvToList(): List<String> =
    if (this.isNullOrBlank()) emptyList() else split(",").filter { it.isNotBlank() }

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val description: String? = null,
    val color: String = "#3B82F6",
    val createdAtMs: Long,
    /** Comma-separated weekday numbers, 0=Sun..6=Sat. Empty = every day. */
    val daysOfWeek: String = "",
    val isTemporary: Boolean = false,
    val durationDays: Int? = null,
    val endDate: String? = null,
    val isDeleted: Boolean = false,
    val deletedAtMs: Long? = null,
    val isPaused: Boolean = false,
    val pausedUntil: String? = null,
    /** Daily reminder time "HH:mm" — addition requested for the combined app. */
    val reminderTime: String? = null
)

@Entity(
    tableName = "completions",
    indices = [Index(value = ["habitId", "date"], unique = true), Index("habitId")]
)
data class CompletionEntity(
    @PrimaryKey val id: String = newId(),
    val habitId: String,
    /** Local date "YYYY-MM-DD". */
    val date: String
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val color: String = "#10B981",
    val startDate: String,
    val endDate: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(tableName = "goal_habits", primaryKeys = ["goalId", "habitId"])
data class GoalHabitEntity(
    val goalId: String,
    val habitId: String,
    val position: Int
)

@Entity(tableName = "mood_items", indices = [Index("date"), Index("dateTimeMs")])
data class MoodItemEntity(
    @PrimaryKey val id: String = newId(),
    val date: String,
    val dateTimeMs: Long,
    /** Pixy rating key: extremely_good|very_good|good|neutral|bad|very_bad|extremely_bad */
    val rating: String,
    val message: String = "",
    /** Comma-separated emotion keys. */
    val emotions: String = "",
    /** none|spotting|light|medium|heavy, null = not logged. */
    val menstruation: String? = null,
    val createdAtMs: Long
)

@Entity(tableName = "mood_item_tags", primaryKeys = ["itemId", "tagId"])
data class MoodItemTagEntity(val itemId: String, val tagId: String, val position: Int)

@Entity(tableName = "mood_item_people", primaryKeys = ["itemId", "personId"])
data class MoodItemPersonEntity(val itemId: String, val personId: String, val position: Int)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String = newId(),
    val title: String,
    /** Color name (18-name palette), Pixy uses named Tailwind colors. */
    val color: String = "slate",
    val categoryId: String = "general",
    val isArchived: Boolean = false,
    val position: Int = 0
)

@Entity(tableName = "tag_categories")
data class TagCategoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val position: Int = 0
)

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    /** partner|parent|child|sibling|friend|flatmate|colleague|other */
    val role: String? = null,
    val isArchived: Boolean = false,
    val createdAtMs: Long,
    val position: Int = 0
)

/** Plees `sleep` row. Grouping convention everywhere: a sleep belongs to its stop date. */
@Entity(tableName = "sleeps")
data class SleepEntity(
    @PrimaryKey(autoGenerate = true) val sid: Int = 0,
    val startMs: Long,
    val stopMs: Long,
    /** 0-5 stars, 0 = unrated. */
    val rating: Int = 0,
    val comment: String = "",
    val wakes: Int = 0
) {
    val lengthMs: Long get() = stopMs - startMs
}
