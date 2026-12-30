package com.everydaytracker.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY createdAtMs ASC")
    fun observeAll(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits")
    suspend fun getAll(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getById(id: String): HabitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(habit: HabitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(habits: List<HabitEntity>)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM habits")
    suspend fun deleteAll()
}

@Dao
interface CompletionDao {
    @Query("SELECT * FROM completions")
    fun observeAll(): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completions")
    suspend fun getAll(): List<CompletionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(completion: CompletionEntity): Long

    @Query("DELETE FROM completions WHERE habitId = :habitId AND date = :date")
    suspend fun delete(habitId: String, date: String): Int

    @Query("SELECT COUNT(*) FROM completions WHERE habitId = :habitId AND date = :date")
    suspend fun countFor(habitId: String, date: String): Int

    @Query("DELETE FROM completions WHERE habitId = :habitId")
    suspend fun deleteForHabit(habitId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(completions: List<CompletionEntity>)

    @Query("DELETE FROM completions")
    suspend fun deleteAll()
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY createdAtMs ASC")
    fun observeAll(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals")
    suspend fun getAll(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: GoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(goals: List<GoalEntity>)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM goals")
    suspend fun deleteAll()

    @Query("SELECT * FROM goal_habits WHERE goalId = :goalId ORDER BY position ASC")
    suspend fun linksForGoal(goalId: String): List<GoalHabitEntity>

    @Query("SELECT * FROM goal_habits ORDER BY goalId ASC, position ASC")
    fun observeLinks(): Flow<List<GoalHabitEntity>>

    @Query("SELECT * FROM goal_habits ORDER BY goalId ASC, position ASC")
    suspend fun allLinks(): List<GoalHabitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLinks(links: List<GoalHabitEntity>)

    @Query("DELETE FROM goal_habits WHERE goalId = :goalId")
    suspend fun deleteLinksForGoal(goalId: String)

    @Query("DELETE FROM goal_habits WHERE habitId = :habitId")
    suspend fun deleteLinksForHabit(habitId: String)

    @Query("DELETE FROM goal_habits")
    suspend fun deleteAllLinks()
}

@Dao
interface MoodDao {
    @Query("SELECT * FROM mood_items ORDER BY dateTimeMs ASC")
    fun observeItems(): Flow<List<MoodItemEntity>>

    @Query("SELECT * FROM mood_items")
    suspend fun getItems(): List<MoodItemEntity>

    @Query("SELECT * FROM mood_items WHERE id = :id")
    suspend fun getItem(id: String): MoodItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: MoodItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<MoodItemEntity>)

    @Query("DELETE FROM mood_items WHERE id = :id")
    suspend fun deleteItem(id: String)

    @Query("DELETE FROM mood_items")
    suspend fun deleteAllItems()

    @Query("SELECT * FROM mood_item_tags ORDER BY itemId, position ASC")
    fun observeItemTags(): Flow<List<MoodItemTagEntity>>

    @Query("SELECT * FROM mood_item_tags")
    suspend fun getItemTags(): List<MoodItemTagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItemTags(rows: List<MoodItemTagEntity>)

    @Query("DELETE FROM mood_item_tags WHERE itemId = :itemId")
    suspend fun deleteItemTags(itemId: String)

    @Query("DELETE FROM mood_item_tags WHERE tagId = :tagId")
    suspend fun deleteRefsForTag(tagId: String)

    @Query("DELETE FROM mood_item_tags")
    suspend fun deleteAllItemTags()

    @Query("SELECT * FROM mood_item_people ORDER BY itemId, position ASC")
    fun observeItemPeople(): Flow<List<MoodItemPersonEntity>>

    @Query("SELECT * FROM mood_item_people")
    suspend fun getItemPeople(): List<MoodItemPersonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItemPeople(rows: List<MoodItemPersonEntity>)

    @Query("DELETE FROM mood_item_people WHERE itemId = :itemId")
    suspend fun deleteItemPeople(itemId: String)

    @Query("DELETE FROM mood_item_people WHERE personId = :personId")
    suspend fun deleteRefsForPerson(personId: String)

    @Query("DELETE FROM mood_item_people")
    suspend fun deleteAllItemPeople()

    // Tags
    @Query("SELECT * FROM tags ORDER BY position ASC, title ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun getTags(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTag(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTags(tags: List<TagEntity>)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTag(id: String)

    @Query("DELETE FROM tags")
    suspend fun deleteAllTags()

    // Categories
    @Query("SELECT * FROM tag_categories ORDER BY position ASC")
    fun observeCategories(): Flow<List<TagCategoryEntity>>

    @Query("SELECT * FROM tag_categories")
    suspend fun getCategories(): List<TagCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: TagCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<TagCategoryEntity>)

    @Query("DELETE FROM tag_categories WHERE id = :id")
    suspend fun deleteCategory(id: String)

    @Query("DELETE FROM tag_categories")
    suspend fun deleteAllCategories()

    // People
    @Query("SELECT * FROM people ORDER BY position ASC, name ASC")
    fun observePeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people")
    suspend fun getPeople(): List<PersonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPerson(person: PersonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPeople(people: List<PersonEntity>)

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun deletePerson(id: String)

    @Query("DELETE FROM people")
    suspend fun deleteAllPeople()
}

@Dao
interface SleepDao {
    @Query("SELECT * FROM sleeps ORDER BY startMs DESC")
    fun observeAllDesc(): Flow<List<SleepEntity>>

    @Query("SELECT * FROM sleeps ORDER BY startMs ASC")
    suspend fun getAllAsc(): List<SleepEntity>

    @Query("SELECT * FROM sleeps WHERE sid = :sid")
    suspend fun getById(sid: Int): SleepEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(sleep: SleepEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sleeps: List<SleepEntity>)

    @Update
    suspend fun update(sleep: SleepEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sleep: SleepEntity)

    @Query("DELETE FROM sleeps WHERE sid = :sid")
    suspend fun deleteById(sid: Int)

    @Query("DELETE FROM sleeps")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM sleeps")
    suspend fun count(): Int
}
