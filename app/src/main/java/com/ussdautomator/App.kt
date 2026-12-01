package com.ussdautomator

import android.app.Application
import com.ussdautomator.data.AppDatabase
import com.ussdautomator.run.AppNotifications
import com.ussdautomator.run.RunCoordinator
import com.ussdautomator.schedule.AlarmScheduler

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppDatabase.get(this)
        AppNotifications.ensureChannels(this)
        RunCoordinator.attach(this)
        AppExecutors.io.execute {
            AlarmScheduler.rescheduleAll(this)
        }
    }
}
