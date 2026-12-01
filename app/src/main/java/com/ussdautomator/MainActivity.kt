package com.ussdautomator

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.tabs.TabLayout
import com.ussdautomator.data.AppDatabase
import com.ussdautomator.data.RepeatType
import com.ussdautomator.data.ScheduledTask
import com.ussdautomator.databinding.ActivityMainBinding
import com.ussdautomator.run.RunCoordinator
import com.ussdautomator.run.RunRequest
import com.ussdautomator.schedule.AlarmScheduler
import com.ussdautomator.schedule.ScheduleCalculator
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), UssdSession.Listener {

    companion object {
        const val EXTRA_OPEN_TASK_HISTORY = "open_task_history"
    }

    private lateinit var binding: ActivityMainBinding
    private var simOptions: List<SimOption> = emptyList()
    private lateinit var taskAdapter: TaskListAdapter

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        refreshPermissionUi()
        loadSims()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.title = getString(R.string.title)

        binding.cardAccessibility.setOnClickListener { AppPermissions.openAccessibility(this) }
        binding.cardPhone.setOnClickListener { requestPhonePermissions() }
        binding.cardNotifications.setOnClickListener { requestNotificationPermission() }
        binding.cardExactAlarms.setOnClickListener { AppPermissions.openExactAlarms(this) }
        binding.cardFullScreen.setOnClickListener { AppPermissions.openFullScreenIntent(this) }
        binding.cardBattery.setOnClickListener { AppPermissions.openBattery(this) }

        binding.btnRun.setOnClickListener { startAdhoc() }
        binding.btnStop.setOnClickListener {
            UssdSession.cancel(getString(R.string.status_cancelled))
        }

        binding.tabLayout.addTab(binding.tabLayout.newTab().setText(R.string.tab_run))
        binding.tabLayout.addTab(binding.tabLayout.newTab().setText(R.string.tab_tasks))
        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = showTab(tab.position)
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        taskAdapter = TaskListAdapter(
            onToggle = { task, enabled -> toggleTask(task, enabled) },
            onRun = { runTaskNow(it) },
            onEdit = { openEditor(it.id) },
            onDelete = { confirmDelete(it) },
            onHistory = { openHistory(it.id) },
        )
        binding.recyclerTasks.layoutManager = LinearLayoutManager(this)
        binding.recyclerTasks.adapter = taskAdapter
        binding.fabAdd.setOnClickListener { openEditor(0L) }

        lifecycleScope.launch {
            AppDatabase.get(this@MainActivity).taskDao().observeAll().collectLatest { list ->
                taskAdapter.submit(list)
                binding.txtEmptyTasks.isVisible = list.isEmpty()
            }
        }

        refreshPermissionUi()
        loadSims()
        handleOpenHistory(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenHistory(intent)
    }

    private fun handleOpenHistory(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_OPEN_TASK_HISTORY, -1L) ?: -1L
        if (id > 0) {
            binding.tabLayout.getTabAt(1)?.select()
            showTab(1)
            openHistory(id)
            intent?.removeExtra(EXTRA_OPEN_TASK_HISTORY)
        }
    }

    private fun showTab(position: Int) {
        binding.panelRunNow.isVisible = position == 0
        binding.panelTasks.isVisible = position == 1
    }

    override fun onStart() {
        super.onStart()
        UssdSession.addListener(this)
    }

    override fun onStop() {
        UssdSession.removeListener(this)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionUi()
        loadSims()
    }

    override fun onSessionChanged(snapshot: UssdSession.Snapshot) {
        runOnUiThread { render(snapshot) }
    }

    private fun render(snapshot: UssdSession.Snapshot) {
        val active = UssdSession.isActive
        binding.btnRun.isEnabled = !active
        binding.btnStop.isEnabled = active
        binding.edtCode.isEnabled = !active
        binding.edtReplies.isEnabled = !active
        binding.spnSim.isEnabled = !active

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
            UssdSession.Phase.ERROR -> {
                if (snapshot.statusMessage.startsWith("Error")) snapshot.statusMessage
                else getString(R.string.status_error, snapshot.statusMessage)
            }
        }
        if (snapshot.lastResponse.isNotBlank()) {
            binding.txtResponse.text = snapshot.lastResponse
        }
    }

    private fun startAdhoc() {
        if (!preflight()) return
        val code = binding.edtCode.text?.toString()?.trim().orEmpty()
        if (code.isEmpty() || !code.contains('*')) {
            toast(getString(R.string.error_no_code))
            return
        }
        val replies = parseReplies(binding.edtReplies.text?.toString().orEmpty())
        if (replies.isEmpty()) {
            toast(getString(R.string.error_no_replies))
            return
        }
        val selected = simOptions.getOrNull(binding.spnSim.selectedItemPosition)
        val busy = UssdSession.isActive || RunCoordinator.currentRequest() != null
        RunCoordinator.enqueue(
            this,
            RunRequest(
                taskId = null,
                name = getString(R.string.tab_run),
                code = code,
                replies = replies,
                handle = selected?.handle,
                source = RunRequest.SOURCE_ADHOC,
            ),
        )
        if (busy) toast(getString(R.string.status_queued))
    }

    private fun runTaskNow(task: ScheduledTask) {
        if (!preflight()) return
        val busy = UssdSession.isActive || RunCoordinator.currentRequest() != null
        val handle = UssdDialer.deserializeHandle(this, task.simHandleKey)
        RunCoordinator.enqueue(
            this,
            RunRequest(
                taskId = task.id,
                name = task.name,
                code = task.ussdCode,
                replies = task.replyList(),
                handle = handle,
                source = RunRequest.SOURCE_MANUAL_TASK,
            ),
        )
        if (busy) toast(getString(R.string.status_queued))
    }

    private fun preflight(): Boolean {
        if (!AppPermissions.isAccessibilityEnabled(this)) {
            toast(getString(R.string.error_no_accessibility))
            AppPermissions.openAccessibility(this)
            return false
        }
        if (!UssdDialer.hasCallPermission(this)) {
            toast(getString(R.string.error_no_phone))
            requestPhonePermissions()
            return false
        }
        return true
    }

    private fun toggleTask(task: ScheduledTask, enabled: Boolean) {
        AppExecutors.io.execute {
            val now = System.currentTimeMillis()
            if (enabled) {
                val next = ScheduleCalculator.nextOccurrence(task, now)
                if (next == null) {
                    AppExecutors.main {
                        toast(getString(R.string.cannot_enable_past))
                        taskAdapter.notifyDataSetChanged()
                    }
                    return@execute
                }
                val updated = task.copy(enabled = true, nextRunAt = next, updatedAt = now)
                AppDatabase.get(this).taskDao().update(updated)
                AlarmScheduler.schedule(this, updated)
            } else {
                val updated = task.copy(enabled = false, updatedAt = now)
                AppDatabase.get(this).taskDao().update(updated)
                AlarmScheduler.cancel(this, task.id)
            }
        }
    }

    private fun confirmDelete(task: ScheduledTask) {
        AlertDialog.Builder(this)
            .setMessage(R.string.confirm_delete)
            .setPositiveButton(R.string.delete) { _, _ ->
                AppExecutors.io.execute {
                    AlarmScheduler.cancel(this, task.id)
                    AppDatabase.get(this).taskDao().deleteById(task.id)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun openEditor(taskId: Long) {
        startActivity(
            Intent(this, TaskEditActivity::class.java).putExtra(TaskEditActivity.EXTRA_TASK_ID, taskId),
        )
    }

    private fun openHistory(taskId: Long) {
        startActivity(
            Intent(this, TaskHistoryActivity::class.java).putExtra(TaskHistoryActivity.EXTRA_TASK_ID, taskId),
        )
    }

    private fun parseReplies(raw: String): List<String> {
        return raw.split(',', '،', '\n', ';', '؛').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun refreshPermissionUi() {
        val acc = AppPermissions.isAccessibilityEnabled(this)
        binding.txtAccessibility.text =
            if (acc) getString(R.string.accessibility_on) else getString(R.string.accessibility_off)
        binding.txtAccessibility.setTextColor(
            ContextCompat.getColor(this, if (acc) R.color.status_ok else R.color.status_bad),
        )

        val phone = UssdDialer.hasCallPermission(this)
        binding.txtPhone.text =
            if (phone) getString(R.string.phone_granted) else getString(R.string.phone_missing)
        binding.txtPhone.setTextColor(
            ContextCompat.getColor(this, if (phone) R.color.status_ok else R.color.status_bad),
        )

        val needNotify = Build.VERSION.SDK_INT >= 33 && !AppPermissions.canPostNotifications(this)
        binding.cardNotifications.isVisible = needNotify
        binding.txtNotifications.text = getString(R.string.notifications_missing)
        binding.txtNotifications.setTextColor(ContextCompat.getColor(this, R.color.status_bad))

        val needExact = !AppPermissions.canExactAlarms(this)
        binding.cardExactAlarms.isVisible = needExact
        binding.txtExactAlarms.text = getString(R.string.exact_alarms_missing)
        binding.txtExactAlarms.setTextColor(ContextCompat.getColor(this, R.color.status_bad))

        val needFsi = !AppPermissions.canFullScreenIntent(this)
        binding.cardFullScreen.isVisible = needFsi
        binding.txtFullScreen.text = getString(R.string.fullscreen_missing)
        binding.txtFullScreen.setTextColor(ContextCompat.getColor(this, R.color.status_bad))

        val batteryOk = AppPermissions.isIgnoringBattery(this)
        binding.txtBattery.text =
            if (batteryOk) getString(R.string.battery_unrestricted) else getString(R.string.battery_restricted)
        binding.txtBattery.setTextColor(
            ContextCompat.getColor(this, if (batteryOk) R.color.status_ok else R.color.status_bad),
        )
    }

    private fun loadSims() {
        val previousHandle = simOptions.getOrNull(binding.spnSim.selectedItemPosition)?.handle
        simOptions = UssdDialer.listSims(this, getString(R.string.sim_default))
        binding.spnSim.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            simOptions.map { it.label },
        )
        val restore = simOptions.indexOfFirst { it.handle == previousHandle }.takeIf { it >= 0 } ?: 0
        binding.spnSim.setSelection(restore)
    }

    private fun requestPhonePermissions() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_PHONE_NUMBERS,
            ),
        )
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}
