package com.ussdautomator

import android.os.Handler
import android.os.Looper
import android.telecom.PhoneAccountHandle
import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-memory session shared between [MainActivity] and [UssdAccessibilityService].
 * Only an explicitly started session will type into a USSD dialog.
 */
object UssdSession {

    enum class Phase {
        IDLE,
        DIALING,
        WAITING_FOR_PROMPT,
        COOLDOWN,
        WAITING_FOR_RESULT,
        DONE,
        CANCELLED,
        TIMEOUT,
        ERROR,
    }

    data class Snapshot(
        val phase: Phase,
        val ussdCode: String,
        val replies: List<String>,
        val nextReplyIndex: Int,
        val lastReplySent: String?,
        val lastResponse: String,
        val statusMessage: String,
        val phoneAccount: PhoneAccountHandle?,
        val taskId: Long?,
        val source: String,
        val startedAt: Long,
    )

    interface Listener {
        fun onSessionChanged(snapshot: Snapshot)
    }

    const val STEP_TIMEOUT_MS = 25_000L
    const val COOLDOWN_MS = 700L
    const val FINAL_WAIT_MS = 12_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val lock = Any()

    @Volatile private var phase: Phase = Phase.IDLE
    @Volatile private var ussdCode: String = ""
    @Volatile private var replies: List<String> = emptyList()
    @Volatile private var nextReplyIndex: Int = 0
    @Volatile private var lastReplySent: String? = null
    @Volatile private var lastResponse: String = ""
    @Volatile private var statusMessage: String = ""
    @Volatile private var phoneAccount: PhoneAccountHandle? = null
    @Volatile private var startedAt: Long = 0L
    @Volatile private var lastActionAt: Long = 0L
    @Volatile var lastDialedHash: String? = null
        private set
    @Volatile private var taskId: Long? = null
    @Volatile private var source: String = "ADHOC"

    private var timeoutRunnable: Runnable? = null

    val isActive: Boolean
        get() = when (phase) {
            Phase.DIALING,
            Phase.WAITING_FOR_PROMPT,
            Phase.COOLDOWN,
            Phase.WAITING_FOR_RESULT,
            -> true
            else -> false
        }

    fun snapshot(): Snapshot = synchronized(lock) {
        Snapshot(
            phase = phase,
            ussdCode = ussdCode,
            replies = replies,
            nextReplyIndex = nextReplyIndex,
            lastReplySent = lastReplySent,
            lastResponse = lastResponse,
            statusMessage = statusMessage,
            phoneAccount = phoneAccount,
            taskId = taskId,
            source = source,
            startedAt = startedAt,
        )
    }

    fun addListener(listener: Listener) {
        listeners.addIfAbsent(listener)
        listener.onSessionChanged(snapshot())
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun start(
        code: String,
        replyList: List<String>,
        account: PhoneAccountHandle?,
        waitingMessage: String,
        taskId: Long? = null,
        source: String = "ADHOC",
    ) {
        cancelTimeoutLocked()
        synchronized(lock) {
            ussdCode = code
            replies = replyList
            nextReplyIndex = 0
            lastReplySent = null
            lastResponse = ""
            phoneAccount = account
            this.taskId = taskId
            this.source = source
            startedAt = System.currentTimeMillis()
            lastActionAt = startedAt
            lastDialedHash = code.trim()
            phase = Phase.DIALING
            statusMessage = waitingMessage
        }
        scheduleTimeout(STEP_TIMEOUT_MS)
        notifyListeners()
    }

    fun markDialed(waitingMessage: String) {
        synchronized(lock) {
            if (phase != Phase.DIALING) return
            phase = Phase.WAITING_FOR_PROMPT
            statusMessage = waitingMessage
            lastActionAt = System.currentTimeMillis()
        }
        scheduleTimeout(STEP_TIMEOUT_MS)
        notifyListeners()
    }

    fun peekNextReply(): String? = synchronized(lock) {
        if (phase != Phase.WAITING_FOR_PROMPT) return null
        if (nextReplyIndex >= replies.size) return null
        replies[nextReplyIndex]
    }

    fun onReplySent(reply: String, filledMessage: String, nextWaitingMessage: String?, waitingForResult: Boolean) {
        synchronized(lock) {
            lastReplySent = reply
            lastActionAt = System.currentTimeMillis()
            if (nextReplyIndex < replies.size && replies[nextReplyIndex] == reply) {
                nextReplyIndex += 1
            }
            if (waitingForResult) {
                phase = Phase.WAITING_FOR_RESULT
                statusMessage = filledMessage
            } else {
                phase = Phase.COOLDOWN
                statusMessage = filledMessage
            }
        }
        notifyListeners()
        if (waitingForResult) {
            scheduleTimeout(FINAL_WAIT_MS)
        } else {
            mainHandler.postDelayed({
                var resume = false
                synchronized(lock) {
                    if (phase == Phase.COOLDOWN) {
                        phase = Phase.WAITING_FOR_PROMPT
                        statusMessage = nextWaitingMessage ?: statusMessage
                        resume = true
                    }
                }
                if (resume) {
                    scheduleTimeout(STEP_TIMEOUT_MS)
                    notifyListeners()
                }
            }, COOLDOWN_MS)
        }
    }

    fun onFinalResponse(text: String, doneMessage: String) {
        cancelTimeoutLocked()
        synchronized(lock) {
            if (phase == Phase.DONE || phase == Phase.CANCELLED) return
            lastResponse = text
            lastActionAt = System.currentTimeMillis()
            phase = Phase.DONE
            statusMessage = doneMessage
        }
        notifyListeners()
    }

    fun updateCapturedText(text: String) {
        synchronized(lock) {
            if (text.isNotBlank()) lastResponse = text
        }
        notifyListeners()
    }

    fun fail(message: String) {
        cancelTimeoutLocked()
        synchronized(lock) {
            if (phase == Phase.DONE || phase == Phase.CANCELLED) return
            phase = Phase.ERROR
            statusMessage = message
        }
        notifyListeners()
    }

    fun timeout(message: String) {
        cancelTimeoutLocked()
        synchronized(lock) {
            if (!isActive) return
            if (lastResponse.isBlank() && statusMessage.isNotBlank()) {
                // keep any text already captured
            }
            phase = Phase.TIMEOUT
            statusMessage = message
        }
        notifyListeners()
    }

    fun cancel(message: String) {
        cancelTimeoutLocked()
        synchronized(lock) {
            phase = Phase.CANCELLED
            statusMessage = message
        }
        notifyListeners()
    }

    fun hasRemainingReplies(): Boolean = synchronized(lock) {
        nextReplyIndex < replies.size
    }

    fun remainingCount(): Int = synchronized(lock) {
        (replies.size - nextReplyIndex).coerceAtLeast(0)
    }

    fun totalReplies(): Int = synchronized(lock) { replies.size }

    fun currentStepNumber(): Int = synchronized(lock) {
        (nextReplyIndex + 1).coerceAtMost(replies.size.coerceAtLeast(1))
    }

    fun recentlyDialed(windowMs: Long = 90_000L): Boolean {
        val t = lastActionAt
        return t > 0 && System.currentTimeMillis() - t < windowMs
    }

    fun isWaitingForFirstPrompt(): Boolean = synchronized(lock) {
        (phase == Phase.WAITING_FOR_PROMPT || phase == Phase.DIALING) &&
            nextReplyIndex == 0 &&
            lastReplySent == null
    }

    fun resetForRetry(waitingMessage: String) {
        cancelTimeoutLocked()
        synchronized(lock) {
            if (!isActive) return
            nextReplyIndex = 0
            lastReplySent = null
            phase = Phase.DIALING
            lastActionAt = System.currentTimeMillis()
            statusMessage = waitingMessage
        }
        scheduleTimeout(STEP_TIMEOUT_MS)
        notifyListeners()
    }

    private fun scheduleTimeout(delayMs: Long) {
        cancelTimeoutLocked()
        val r = Runnable {
            timeout(/* filled by activity resources if possible */ "TIMEOUT")
        }
        timeoutRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun cancelTimeoutLocked() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun notifyListeners() {
        val snap = snapshot()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listeners.forEach { it.onSessionChanged(snap) }
        } else {
            mainHandler.post { listeners.forEach { it.onSessionChanged(snap) } }
        }
    }
}
