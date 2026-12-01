package com.ussdautomator.run

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.ussdautomator.R

/**
 * Short-lived foreground service that keeps the process alive and holds the
 * wake lock while a scheduled (or queued) USSD run is in progress.
 */
class RunForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppNotifications.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val req = RunCoordinator.currentRequest()
        val title = getString(R.string.notify_running_title, req?.name ?: getString(R.string.app_name))
        val text = getString(R.string.notify_running_text, req?.code ?: "")
        WakeLockHolder.acquire(this, 3 * 60_000L)
        startForeground(AppNotifications.ID_FOREGROUND, AppNotifications.runningNotification(this, title, text))
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // Wake lock is released by RunCoordinator when the queue is empty.
        super.onDestroy()
    }
}
