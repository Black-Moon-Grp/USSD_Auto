package com.ussdautomator.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM run_history WHERE taskId = :taskId ORDER BY startedAt DESC LIMIT :limit")
    fun observeForTask(taskId: Long, limit: Int = 50): Flow<List<RunHistory>>

    @Query("SELECT * FROM run_history WHERE taskId = :taskId ORDER BY startedAt DESC LIMIT :limit")
    fun listForTask(taskId: Long, limit: Int = 50): List<RunHistory>

    @Insert
    fun insert(row: RunHistory): Long

    @Query(
        "DELETE FROM run_history WHERE taskId = :taskId AND id NOT IN (" +
            "SELECT id FROM run_history WHERE taskId = :taskId ORDER BY startedAt DESC LIMIT :keep" +
            ")",
    )
    fun prune(taskId: Long, keep: Int = 50)
}
