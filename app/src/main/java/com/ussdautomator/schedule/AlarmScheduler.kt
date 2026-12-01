package com.ussdautomator.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ussdautomator.data.AppDatabase
import com.ussdautomator.data.RepeatType
import com.ussdautomator.data.ScheduledTask

object AlarmScheduler {
    const val ACTION_TASK_ALARM = "com.ussdautomator.ACTION_TASK_ALARM"
    const val EXTRA_TASK_ID = "task_id"
    private const val MISSED_GRACE_MS = 15 * 60_000L

    fun pendingIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TASK_ALARM
            putExtra(EXTRA_TASK_ID, taskId)
            data = android.net.Uri.parse("ussdautomator://task/$taskId")
        }
        return PendingIntent.getBroadcast(
            context,
            (taskId xor (taskId ushr 32)).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    fun schedule(context: Context, task: ScheduledTask) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val whenAt = task.nextRunAt
        if (!task.enabled || whenAt == null) {
            cancel(context, task.id)
            return
        }
        val pi = pendingIntent(context, task.id)
        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
        }
    }

    fun cancel(context: Context, taskId: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pendingIntent(context, taskId))
    }

    /**
     * Recompute and register every enabled task. Used on boot, time change,
     * app update, and exact-alarm permission grant.
     */
    fun rescheduleAll(context: Context) {
        val db = AppDatabase.get(context)
        val now = System.currentTimeMillis()
        db.taskDao().getAllSync().forEach { task ->
            if (!task.enabled) {
                cancel(context, task.id)
                return@forEach
            }
            val next = resolveNext(task, now)
            val updated = if (next == null && task.repeatType == RepeatType.ONCE) {
                task.copy(enabled = false, nextRunAt = null, updatedAt = now)
            } else {
                task.copy(nextRunAt = next, updatedAt = now)
            }
            db.taskDao().update(updated)
            schedule(context, updated)
        }
    }

    /**
     * After a run finishes, move a repeating task to its next slot (or disable a one-shot).
     */
    fun afterRun(context: Context, task: ScheduledTask) {
        val now = System.currentTimeMillis()
        val db = AppDatabase.get(context)
        val latest = db.taskDao().getById(task.id) ?: task
        if (latest.repeatType == RepeatType.ONCE) {
            val updated = latest.copy(enabled = false, nextRunAt = null, updatedAt = now)
            db.taskDao().update(updated)
            cancel(context, latest.id)
            return
        }
        if (!latest.enabled) {
            cancel(context, latest.id)
            return
        }
        val next = ScheduleCalculator.nextOccurrence(latest, now)
        val updated = latest.copy(nextRunAt = next, updatedAt = now)
        db.taskDao().update(updated)
        schedule(context, updated)
    }

    fun saveAndSchedule(context: Context, task: ScheduledTask): Long {
        val db = AppDatabase.get(context)
        val now = System.currentTimeMillis()
        val next = ScheduleCalculator.nextOccurrence(task, now)
        val toSave = task.copy(
            nextRunAt = next,
            enabled = task.enabled && (next != null || task.repeatType != RepeatType.ONCE),
            updatedAt = now,
        )
        val id = if (toSave.id == 0L) {
            db.taskDao().insert(toSave)
        } else {
            db.taskDao().update(toSave)
            toSave.id
        }
        val stored = db.taskDao().getById(id) ?: toSave.copy(id = id)
        schedule(context, stored)
        return id
    }

    private fun resolveNext(task: ScheduledTask, now: Long): Long? {
        val planned = task.nextRunAt
        if (planned != null && planned <= now && now - planned <= MISSED_GRACE_MS) {
            // Ran late after a reboot or doze; fire shortly.
            return now + 5_000L
        }
        return ScheduleCalculator.nextOccurrence(task, now)
    }
}
