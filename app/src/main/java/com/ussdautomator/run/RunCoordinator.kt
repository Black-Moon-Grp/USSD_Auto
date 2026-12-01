package com.ussdautomator.run

import android.content.Context
import android.content.Intent
import android.os.Build
import com.ussdautomator.AppExecutors
import com.ussdautomator.R
import com.ussdautomator.UssdDialer
import com.ussdautomator.UssdSession
import com.ussdautomator.data.AppDatabase
import com.ussdautomator.data.RunHistory
import com.ussdautomator.data.ScheduledTask
import com.ussdautomator.schedule.AlarmScheduler
import java.util.ArrayDeque

/**
 * Serializes USSD runs (only one session at a time) and ties a finished
 * session to history, notifications and the next alarm.
 */
object RunCoordinator : UssdSession.Listener {

    private val queue = ArrayDeque<RunRequest>()
    @Volatile private var current: RunRequest? = null
    @Volatile private var startedAt: Long = 0L
    @Volatile private var retried: Boolean = false
    @Volatile private var finishing: Boolean = false
    @Volatile private var appContext: Context? = null
    @Volatile var keyguardBlocked: Boolean = false
        private set
    @Volatile var lastFailureHint: String? = null
        private set

    private val retryWatchdog = Runnable { maybeRetry() }

    fun attach(context: Context) {
        appContext = context.applicationContext
        UssdSession.addListener(this)
    }

    fun currentRequest(): RunRequest? = current

    fun enqueueScheduled(context: Context, task: ScheduledTask) {
        val ctx = context.applicationContext
        appContext = ctx
        val handle = UssdDialer.deserializeHandle(ctx, task.simHandleKey)
        enqueue(
            ctx,
            RunRequest(
                taskId = task.id,
                name = task.name,
                code = task.ussdCode,
                replies = task.replyList(),
                handle = handle,
                source = RunRequest.SOURCE_SCHEDULED,
            ),
        )
    }

    fun enqueue(context: Context, request: RunRequest) {
        val ctx = context.applicationContext
        appContext = ctx
        AppExecutors.main {
            queue.addLast(request)
            pump(ctx)
        }
    }

    fun onUiReady(activity: android.app.Activity) {
        val req = current ?: return
        if (UssdSession.isActive) return
        if (finishing) return
        startSession(activity, req)
    }

    fun markKeyguardState(lockedSecure: Boolean) {
        keyguardBlocked = lockedSecure
    }

    override fun onSessionChanged(snapshot: UssdSession.Snapshot) {
        val ctx = appContext ?: return
        when (snapshot.phase) {
            UssdSession.Phase.DONE,
            UssdSession.Phase.ERROR,
            UssdSession.Phase.TIMEOUT,
            UssdSession.Phase.CANCELLED,
            -> {
                if (current != null && !finishing) {
                    finishing = true
                    AppExecutors.main.removeCallbacks(retryWatchdog)
                    onTerminal(ctx, snapshot)
                }
            }
            else -> Unit
        }
    }

    private fun pump(ctx: Context) {
        if (UssdSession.isActive || finishing) return
        if (current != null) return
        val next = queue.pollFirst() ?: run {
            cleanupIdle(ctx)
            return
        }
        current = next
        retried = false
        keyguardBlocked = false
        lastFailureHint = null
        startedAt = System.currentTimeMillis()
        WakeLockHolder.acquire(ctx, 3 * 60_000L)
        AppNotifications.postFullScreen(
            ctx,
            ctx.getString(R.string.notify_running_title, next.name),
            ctx.getString(R.string.notify_running_text, next.code),
        )
        startForegroundAndActivity(ctx)
    }

    private fun startForegroundAndActivity(ctx: Context) {
        try {
            val svc = Intent(ctx, RunForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(svc)
            } else {
                ctx.startService(svc)
            }
        } catch (_: Exception) {
        }
        val activity = Intent(ctx, TaskExecuteActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            ctx.startActivity(activity)
        } catch (_: Exception) {
            // Full-screen notification should still bring the activity up.
        }
    }

    private fun startSession(activity: android.app.Activity, req: RunRequest) {
        val ctx = activity.applicationContext
        if (!UssdDialer.hasCallPermission(activity)) {
            UssdSession.start(req.code, req.replies, req.handle, activity.getString(R.string.status_dialing, req.code), req.taskId, req.source)
            UssdSession.fail(activity.getString(R.string.error_no_phone))
            return
        }
        // Accessibility is checked in the activity; still start so we record a failure if missing.
        AppExecutors.main.removeCallbacks(retryWatchdog)
        UssdSession.start(
            req.code,
            req.replies,
            req.handle,
            activity.getString(R.string.status_dialing, req.code),
            req.taskId,
            req.source,
        )
        try {
            UssdDialer.placeCall(activity, req.code, req.handle)
            UssdSession.markDialed(
                activity.getString(R.string.status_waiting, 1, req.replies.size.coerceAtLeast(1)),
            )
            AppExecutors.main.postDelayed(retryWatchdog, 12_000L)
        } catch (t: Throwable) {
            UssdSession.fail(t.message ?: t.javaClass.simpleName)
        }
    }

    private fun maybeRetry() {
        val ctx = appContext ?: return
        val req = current ?: return
        if (retried) return
        if (!UssdSession.isWaitingForFirstPrompt()) return
        retried = true
        UssdSession.resetForRetry(ctx.getString(R.string.status_retrying, req.code))
        try {
            val activity = TaskExecuteActivity.instance
            val host: Context = activity ?: ctx
            if (!UssdDialer.hasCallPermission(host)) {
                UssdSession.fail(ctx.getString(R.string.error_no_phone))
                return
            }
            UssdDialer.placeCall(host, req.code, req.handle)
            UssdSession.markDialed(
                ctx.getString(R.string.status_waiting, 1, req.replies.size.coerceAtLeast(1)),
            )
        } catch (t: Throwable) {
            UssdSession.fail(t.message ?: t.javaClass.simpleName)
        }
    }

    private fun onTerminal(ctx: Context, snapshot: UssdSession.Snapshot) {
        val req = current
        val finishedAt = System.currentTimeMillis()
        val success = snapshot.phase == UssdSession.Phase.DONE
        val failure = failureText(ctx, snapshot)
        if (!success) lastFailureHint = failure

        if (req?.taskId != null) {
            AppExecutors.io.execute {
                val db = AppDatabase.get(ctx)
                db.historyDao().insert(
                    RunHistory(
                        taskId = req.taskId,
                        startedAt = startedAt,
                        finishedAt = finishedAt,
                        success = success,
                        responseText = snapshot.lastResponse,
                        failureReason = if (success) null else failure,
                        source = req.source,
                    ),
                )
                db.historyDao().prune(req.taskId, 50)
                val task = db.taskDao().getById(req.taskId)
                if (task != null && req.isScheduled) {
                    AlarmScheduler.afterRun(ctx, task)
                }
            }
        }

        if (req?.isScheduled == true) {
            val title = if (success) {
                ctx.getString(R.string.notify_result_ok, req.name)
            } else {
                ctx.getString(R.string.notify_result_fail, req.name)
            }
            val body = if (success) {
                snapshot.lastResponse.ifBlank { ctx.getString(R.string.status_done) }
            } else {
                failure
            }
            AppNotifications.postResult(ctx, req.taskId ?: 0L, title, body, success)
        }

        AppExecutors.main.postDelayed({
            current = null
            finishing = false
            pump(ctx)
            if (current == null) {
                TaskExecuteActivity.instance?.finishAndRelease()
            }
        }, 1_200L)
    }

    private fun failureText(ctx: Context, snapshot: UssdSession.Snapshot): String {
        val base = when (snapshot.phase) {
            UssdSession.Phase.TIMEOUT -> ctx.getString(R.string.status_timeout)
            UssdSession.Phase.CANCELLED -> ctx.getString(R.string.status_cancelled)
            UssdSession.Phase.ERROR -> snapshot.statusMessage.ifBlank { ctx.getString(R.string.status_error, "") }
            else -> snapshot.statusMessage
        }
        return if (keyguardBlocked) {
            ctx.getString(R.string.fail_lock_screen, base)
        } else {
            base
        }
    }

    private fun cleanupIdle(ctx: Context) {
        AppNotifications.cancelRunning(ctx)
        try {
            ctx.stopService(Intent(ctx, RunForegroundService::class.java))
        } catch (_: Exception) {
        }
        WakeLockHolder.release()
    }
}
