package com.ussdautomator.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class ScheduledTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ussdCode: String,
    val replies: String,
    val simHandleKey: String?,
    val simLabel: String?,
    val enabled: Boolean,
    val firstRunAt: Long,
    val hour: Int,
    val minute: Int,
    val repeatType: RepeatType,
    val repeatInterval: Int,
    val weekDays: Int,
    val nextRunAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun replyList(): List<String> {
        return replies
            .split(',', '،', '\n', ';', '؛')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
}
