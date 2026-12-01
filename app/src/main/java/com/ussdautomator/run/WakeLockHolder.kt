package com.ussdautomator.run

import android.annotation.SuppressLint
import android.content.Context
import android.os.PowerManager

/**
 * Holds a screen-bright wake lock with ACQUIRE_CAUSES_WAKEUP so a scheduled
 * run can turn the display on. Released when the queue is empty so the screen
 * can go off again.
 */
object WakeLockHolder {
    private const val TAG = "ussdautomator:run"

    @Volatile private var lock: PowerManager.WakeLock? = null

    @SuppressLint("WakelockTimeout")
    @Suppress("DEPRECATION")
    @Synchronized
    fun acquire(context: Context, timeoutMs: Long = 3 * 60_000L) {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (lock == null) {
            val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP
            lock = pm.newWakeLock(flags, TAG).apply { setReferenceCounted(false) }
        }
        val wl = lock ?: return
        if (wl.isHeld) {
            // Refresh the timeout by releasing and re-acquiring when possible.
            try {
                wl.release()
            } catch (_: Exception) {
            }
        }
        wl.acquire(timeoutMs.coerceAtLeast(5_000L))
    }

    @Synchronized
    fun release() {
        val wl = lock ?: return
        if (wl.isHeld) {
            try {
                wl.release()
            } catch (_: Exception) {
            }
        }
    }

    fun isHeld(): Boolean = lock?.isHeld == true
}
