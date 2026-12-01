package com.ussdautomator

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

object AppExecutors {
    val io = Executors.newSingleThreadExecutor()
    val main = Handler(Looper.getMainLooper())

    fun main(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }
}
