package com.ussdautomator.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "run_history",
    foreignKeys = [
        ForeignKey(
            entity = ScheduledTask::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("taskId")],
)
data class RunHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val startedAt: Long,
    val finishedAt: Long,
    val success: Boolean,
    val responseText: String,
    val failureReason: String?,
    val source: String,
)
