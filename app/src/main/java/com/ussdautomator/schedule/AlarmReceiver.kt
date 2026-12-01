package com.ussdautomator.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ussdautomator.AppExecutors
import com.ussdautomator.data.AppDatabase
import com.ussdautomator.run.RunCoordinator
import com.ussdautomator.run.WakeLockHolder

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AlarmScheduler.ACTION_TASK_ALARM) return
        val taskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return
        WakeLockHolder.acquire(context, 90_000L)
        val pending = goAsync()
        AppExecutors.io.execute {
            try {
                val task = AppDatabase.get(context).taskDao().getById(taskId)
                if (task == null || !task.enabled) {
                    if (task != null) AlarmScheduler.cancel(context, taskId)
                    return@execute
                }
                RunCoordinator.enqueueScheduled(context.applicationContext, task)
            } finally {
                pending.finish()
            }
        }
    }
}
