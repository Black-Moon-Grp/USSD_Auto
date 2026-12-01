package com.ussdautomator.run

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import android.view.WindowManager

object ScreenWake {
    @Suppress("DEPRECATION")
    fun prepare(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
        }
        activity.window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
        )
    }

    fun clear(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(false)
            activity.setTurnScreenOn(false)
        }
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    fun isSecureLocked(activity: Activity): Boolean {
        val km = activity.getSystemService(KeyguardManager::class.java) ?: return false
        return km.isKeyguardLocked && km.isKeyguardSecure
    }

    fun requestDismiss(activity: Activity, onDone: (dismissed: Boolean) -> Unit) {
        val km = activity.getSystemService(KeyguardManager::class.java) ?: run {
            onDone(true)
            return
        }
        if (!km.isKeyguardLocked) {
            onDone(true)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(
                activity,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = onDone(true)
                    override fun onDismissError() = onDone(false)
                    override fun onDismissCancelled() = onDone(false)
                },
            )
        } else {
            onDone(!km.isKeyguardLocked)
        }
    }
}
