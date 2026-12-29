package com.showup.habits.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY id") fun habitsFlow(): Flow<List<Habit>>
    @Query("SELECT * FROM entries") fun entriesFlow(): Flow<List<Entry>>
    @Query("SELECT * FROM habits ORDER BY id") suspend fun habits(): List<Habit>
    @Query("SELECT * FROM entries") suspend fun entries(): List<Entry>
    @Query("SELECT * FROM habits WHERE id = :id") suspend fun habit(id: Long): Habit?
    @Query("SELECT * FROM entries WHERE habitId = :habitId AND day = :day") suspend fun entry(habitId: Long, day: Long): Entry?
    @Upsert suspend fun save(habit: Habit)
    @Upsert suspend fun save(entry: Entry)
    @Query("DELETE FROM habits WHERE id = :id") suspend fun deleteHabit(id: Long)
    @Query("DELETE FROM entries WHERE habitId = :habitId AND day = :day") suspend fun deleteEntry(habitId: Long, day: Long)
    @Query("DELETE FROM habits") suspend fun clear()
    @Insert suspend fun insertHabits(habits: List<Habit>)
    @Insert suspend fun insertEntries(entries: List<Entry>)

    @Transaction
    suspend fun replaceAll(habits: List<Habit>, entries: List<Entry>) {
        clear()
        insertHabits(habits)
        insertEntries(entries)
    }
}

@Database(entities = [Habit::class, Entry::class], version = 1, exportSchema = true)
abstract class Db : RoomDatabase() {
    abstract fun dao(): HabitDao

    companion object {
        fun open(context: Context): Db = Room.databaseBuilder(context, Db::class.java, "habits.db").build()
    }
}
