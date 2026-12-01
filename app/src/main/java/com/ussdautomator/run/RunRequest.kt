package com.ussdautomator.run

import android.telecom.PhoneAccountHandle

data class RunRequest(
    val taskId: Long?,
    val name: String,
    val code: String,
    val replies: List<String>,
    val handle: PhoneAccountHandle?,
    val source: String,
) {
    companion object {
        const val SOURCE_SCHEDULED = "SCHEDULED"
        const val SOURCE_MANUAL_TASK = "MANUAL"
        const val SOURCE_ADHOC = "ADHOC"
    }

    val isScheduled: Boolean get() = source == SOURCE_SCHEDULED
}
