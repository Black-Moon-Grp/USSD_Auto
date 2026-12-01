package com.ussdautomator.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY enabled DESC, nextRunAt IS NULL, nextRunAt ASC, name ASC")
    fun observeAll(): Flow<List<ScheduledTask>>

    @Query("SELECT * FROM tasks ORDER BY enabled DESC, nextRunAt IS NULL, nextRunAt ASC, name ASC")
    fun getAllSync(): List<ScheduledTask>

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun getById(id: Long): ScheduledTask?

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getByIdAsync(id: Long): ScheduledTask?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(task: ScheduledTask): Long

    @Update
    fun update(task: ScheduledTask)

    @Delete
    fun delete(task: ScheduledTask)

    @Query("DELETE FROM tasks WHERE id = :id")
    fun deleteById(id: Long)
}
