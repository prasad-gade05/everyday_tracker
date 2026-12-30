package com.everydaytracker.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        HabitEntity::class,
        CompletionEntity::class,
        GoalEntity::class,
        GoalHabitEntity::class,
        MoodItemEntity::class,
        MoodItemTagEntity::class,
        MoodItemPersonEntity::class,
        TagEntity::class,
        TagCategoryEntity::class,
        PersonEntity::class,
        SleepEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun completionDao(): CompletionDao
    abstract fun goalDao(): GoalDao
    abstract fun moodDao(): MoodDao
    abstract fun sleepDao(): SleepDao
}
