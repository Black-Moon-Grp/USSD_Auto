package com.ussdautomator.run

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.ussdautomator.R
import com.ussdautomator.UssdSession
import com.ussdautomator.databinding.ActivityTaskExecuteBinding

class TaskExecuteActivity : AppCompatActivity(), UssdSession.Listener {

    companion object {
        @Volatile var instance: TaskExecuteActivity? = null
            private set
    }

    private lateinit var binding: ActivityTaskExecuteBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ScreenWake.prepare(this)
        super.onCreate(savedInstanceState)
        instance = this
        binding = ActivityTaskExecuteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WakeLockHolder.acquire(this, 3 * 60_000L)
        applyRequest(RunCoordinator.currentRequest())

        binding.btnStop.setOnClickListener {
            UssdSession.cancel(getString(R.string.status_cancelled))
        }

        val secure = ScreenWake.isSecureLocked(this)
        RunCoordinator.markKeyguardState(secure)
        if (secure) {
            binding.txtLockWarning.visibility = View.VISIBLE
        }
        ScreenWake.requestDismiss(this) { dismissed ->
            if (dismissed) {
                RunCoordinator.markKeyguardState(false)
                binding.txtLockWarning.visibility = View.GONE
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ScreenWake.prepare(this)
        applyRequest(RunCoordinator.currentRequest())
        maybeStart()
    }

    override fun onStart() {
        super.onStart()
        instance = this
        UssdSession.addListener(this)
        maybeStart()
    }

    override fun onStop() {
        UssdSession.removeListener(this)
        super.onStop()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun maybeStart() {
        val req = RunCoordinator.currentRequest() ?: return
        if (UssdSession.isActive) return
        if (!isAccessibilityEnabled()) {
            UssdSession.start(
                req.code,
                req.replies,
                req.handle,
                getString(R.string.status_dialing, req.code),
                req.taskId,
                req.source,
            )
            UssdSession.fail(getString(R.string.error_no_accessibility))
            return
        }
        RunCoordinator.onUiReady(this)
    }

    private fun applyRequest(req: RunRequest?) {
        binding.txtName.text = req?.name ?: getString(R.string.app_name)
        binding.txtCode.text = req?.code ?: ""
    }

    override fun onSessionChanged(snapshot: UssdSession.Snapshot) {
        runOnUiThread { render(snapshot) }
    }

    private fun render(snapshot: UssdSession.Snapshot) {
        val req = RunCoordinator.currentRequest()
        if (req != null) applyRequest(req)
        binding.btnStop.isEnabled = UssdSession.isActive
        binding.txtStatus.text = when (snapshot.phase) {
            UssdSession.Phase.IDLE -> getString(R.string.status_idle)
            UssdSession.Phase.DIALING -> getString(R.string.status_dialing, snapshot.ussdCode)
            UssdSession.Phase.WAITING_FOR_PROMPT,
            UssdSession.Phase.COOLDOWN,
            -> getString(
                R.string.status_waiting,
                snapshot.nextReplyIndex + 1,
                snapshot.replies.size.coerceAtLeast(1),
            )
            UssdSession.Phase.WAITING_FOR_RESULT -> {
                val sent = snapshot.lastReplySent
                if (sent != null) getString(R.string.status_filled, sent)
                else getString(R.string.status_waiting, snapshot.replies.size, snapshot.replies.size)
            }
            UssdSession.Phase.DONE -> getString(R.string.status_done)
            UssdSession.Phase.CANCELLED -> getString(R.string.status_cancelled)
            UssdSession.Phase.TIMEOUT -> getString(R.string.status_timeout)
            UssdSession.Phase.ERROR -> getString(R.string.status_error, snapshot.statusMessage)
        }
        if (snapshot.lastResponse.isNotBlank()) {
            binding.txtResponse.text = snapshot.lastResponse
        } else if (!UssdSession.isActive) {
            RunCoordinator.lastFailureHint?.let { hint ->
                if (binding.txtResponse.text.isNullOrBlank()) binding.txtResponse.text = hint
            }
        }
        if (ScreenWake.isSecureLocked(this) && UssdSession.isActive) {
            binding.txtLockWarning.visibility = View.VISIBLE
        }
    }

    fun finishAndRelease() {
        ScreenWake.clear(this)
        if (!isFinishing) finish()
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, com.ussdautomator.UssdAccessibilityService::class.java)
        val setting = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return setting.split(':').any { raw ->
            val cn = ComponentName.unflattenFromString(raw.trim())
            cn == expected ||
                (raw.contains(packageName, ignoreCase = true) &&
                    raw.contains("UssdAccessibilityService", ignoreCase = true))
        }
    }
}
