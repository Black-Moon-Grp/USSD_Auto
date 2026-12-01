package com.ussdautomator

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.chip.Chip
import com.ussdautomator.data.AppDatabase
import com.ussdautomator.data.RepeatType
import com.ussdautomator.data.ScheduledTask
import com.ussdautomator.databinding.ActivityTaskEditBinding
import com.ussdautomator.schedule.AlarmScheduler
import com.ussdautomator.schedule.ScheduleCalculator
import java.util.Calendar

class TaskEditActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TASK_ID = "task_id"
    }

    private lateinit var binding: ActivityTaskEditBinding
    private var taskId: Long = 0L
    private var createdAt: Long = 0L
    private var firstCal: Calendar = Calendar.getInstance()
    private var simOptions: List<SimOption> = emptyList()
    private var initialSimKey: String? = null
    private var weekMask: Int = 0

    private val repeatTypes = listOf(
        RepeatType.ONCE,
        RepeatType.EVERY_MINUTES,
        RepeatType.EVERY_HOURS,
        RepeatType.DAILY,
        RepeatType.WEEKLY,
        RepeatType.EVERY_DAYS,
    )

    private val weekOrder = listOf(
        Calendar.SATURDAY to R.string.day_sat,
        Calendar.SUNDAY to R.string.day_sun,
        Calendar.MONDAY to R.string.day_mon,
        Calendar.TUESDAY to R.string.day_tue,
        Calendar.WEDNESDAY to R.string.day_wed,
        Calendar.THURSDAY to R.string.day_thu,
        Calendar.FRIDAY to R.string.day_fri,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTaskEditBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
        binding.toolbar.setNavigationOnClickListener { finish() }

        taskId = intent.getLongExtra(EXTRA_TASK_ID, 0L)
        binding.toolbar.title = getString(if (taskId == 0L) R.string.add_task else R.string.edit_task)

        firstCal.add(Calendar.MINUTE, 10)
        firstCal.set(Calendar.SECOND, 0)
        firstCal.set(Calendar.MILLISECOND, 0)

        simOptions = UssdDialer.listSims(this, getString(R.string.sim_default))
        binding.spnSim.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            simOptions.map { it.label },
        )

        binding.spnRepeat.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf(
                getString(R.string.repeat_once),
                getString(R.string.repeat_minutes),
                getString(R.string.repeat_hours),
                getString(R.string.repeat_daily),
                getString(R.string.repeat_weekly),
                getString(R.string.repeat_days),
            ),
        )
        binding.spnRepeat.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateRepeatUi()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        buildDayChips()

        binding.btnDate.setOnClickListener { pickDate() }
        binding.btnTime.setOnClickListener { pickTime() }
        binding.btnSave.setOnClickListener { save() }

        if (taskId != 0L) {
            AppExecutors.io.execute {
                val task = AppDatabase.get(this).taskDao().getById(taskId)
                AppExecutors.main { if (task != null) bind(task) else finish() }
            }
        } else {
            refreshDateTimeButtons()
            updateRepeatUi()
        }
    }

    private fun bind(task: ScheduledTask) {
        createdAt = task.createdAt
        binding.edtName.setText(task.name)
        binding.edtCode.setText(task.ussdCode)
        binding.edtReplies.setText(task.replies)
        binding.edtInterval.setText(task.repeatInterval.coerceAtLeast(1).toString())
        binding.swEnabled.isChecked = task.enabled
        firstCal.timeInMillis = task.firstRunAt
        firstCal.set(Calendar.HOUR_OF_DAY, task.hour)
        firstCal.set(Calendar.MINUTE, task.minute)
        firstCal.set(Calendar.SECOND, 0)
        firstCal.set(Calendar.MILLISECOND, 0)
        weekMask = task.weekDays
        syncDayChips()
        initialSimKey = task.simHandleKey
        val simIndex = simOptions.indexOfFirst { UssdDialer.serializeHandle(it.handle) == task.simHandleKey }
        binding.spnSim.setSelection(if (simIndex >= 0) simIndex else 0)
        val repeatIndex = repeatTypes.indexOf(task.repeatType).takeIf { it >= 0 } ?: 0
        binding.spnRepeat.setSelection(repeatIndex)
        refreshDateTimeButtons()
        updateRepeatUi()
    }

    private fun buildDayChips() {
        binding.chipDays.removeAllViews()
        weekOrder.forEach { (day, labelRes) ->
            val chip = Chip(this).apply {
                text = getString(labelRes)
                isCheckable = true
                isChecked = ScheduleCalculator.isDaySelected(weekMask, day)
                setOnCheckedChangeListener { _, checked ->
                    val selected = ScheduleCalculator.isDaySelected(weekMask, day)
                    if (checked != selected) {
                        weekMask = ScheduleCalculator.toggleDay(weekMask, day)
                    }
                }
            }
            chip.tag = day
            binding.chipDays.addView(chip)
        }
    }

    private fun syncDayChips() {
        for (i in 0 until binding.chipDays.childCount) {
            val chip = binding.chipDays.getChildAt(i) as? Chip ?: continue
            val day = chip.tag as? Int ?: continue
            chip.isChecked = ScheduleCalculator.isDaySelected(weekMask, day)
        }
    }

    private fun updateRepeatUi() {
        val type = currentRepeat()
        binding.boxInterval.visibility = if (type == RepeatType.EVERY_MINUTES ||
            type == RepeatType.EVERY_HOURS ||
            type == RepeatType.EVERY_DAYS
        ) View.VISIBLE else View.GONE
        binding.boxWeekDays.visibility = if (type == RepeatType.WEEKLY) View.VISIBLE else View.GONE
        binding.boxInterval.hint = when (type) {
            RepeatType.EVERY_MINUTES -> getString(R.string.repeat_minutes)
            RepeatType.EVERY_HOURS -> getString(R.string.repeat_hours)
            RepeatType.EVERY_DAYS -> getString(R.string.repeat_days)
            else -> getString(R.string.repeat_interval)
        }
    }

    private fun currentRepeat(): RepeatType = repeatTypes.getOrElse(binding.spnRepeat.selectedItemPosition) { RepeatType.ONCE }

    private fun pickDate() {
        DatePickerDialog(
            this,
            { _, year, month, day ->
                firstCal.set(Calendar.YEAR, year)
                firstCal.set(Calendar.MONTH, month)
                firstCal.set(Calendar.DAY_OF_MONTH, day)
                refreshDateTimeButtons()
            },
            firstCal.get(Calendar.YEAR),
            firstCal.get(Calendar.MONTH),
            firstCal.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    private fun pickTime() {
        TimePickerDialog(
            this,
            { _, hour, minute ->
                firstCal.set(Calendar.HOUR_OF_DAY, hour)
                firstCal.set(Calendar.MINUTE, minute)
                firstCal.set(Calendar.SECOND, 0)
                firstCal.set(Calendar.MILLISECOND, 0)
                refreshDateTimeButtons()
            },
            firstCal.get(Calendar.HOUR_OF_DAY),
            firstCal.get(Calendar.MINUTE),
            DateFormat.is24HourFormat(this),
        ).show()
    }

    private fun refreshDateTimeButtons() {
        binding.btnDate.text = Formatters.date(this, firstCal.timeInMillis)
        binding.btnTime.text = Formatters.time(
            this,
            firstCal.get(Calendar.HOUR_OF_DAY),
            firstCal.get(Calendar.MINUTE),
        )
    }

    private fun save() {
        val name = binding.edtName.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            toast(getString(R.string.error_no_name))
            return
        }
        val code = binding.edtCode.text?.toString()?.trim().orEmpty()
        if (code.isEmpty() || !code.contains('*')) {
            toast(getString(R.string.error_no_code))
            return
        }
        val replies = binding.edtReplies.text?.toString().orEmpty()
            .split(',', '،', '\n', ';', '؛')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (replies.isEmpty()) {
            toast(getString(R.string.error_no_replies))
            return
        }
        val type = currentRepeat()
        val interval = binding.edtInterval.text?.toString()?.toIntOrNull() ?: 1
        if (type == RepeatType.EVERY_MINUTES || type == RepeatType.EVERY_HOURS || type == RepeatType.EVERY_DAYS) {
            if (interval < 1) {
                toast(getString(R.string.error_interval))
                return
            }
        }
        if (type == RepeatType.WEEKLY && weekMask == 0) {
            toast(getString(R.string.error_no_weekday))
            return
        }
        val firstRunAt = firstCal.timeInMillis
        if (type == RepeatType.ONCE && firstRunAt <= System.currentTimeMillis() + 5_000L) {
            toast(getString(R.string.error_once_past))
            return
        }
        val sim = simOptions.getOrNull(binding.spnSim.selectedItemPosition)
        val now = System.currentTimeMillis()
        val task = ScheduledTask(
            id = taskId,
            name = name,
            ussdCode = code,
            replies = replies.joinToString(","),
            simHandleKey = UssdDialer.serializeHandle(sim?.handle),
            simLabel = sim?.label,
            enabled = binding.swEnabled.isChecked,
            firstRunAt = firstRunAt,
            hour = firstCal.get(Calendar.HOUR_OF_DAY),
            minute = firstCal.get(Calendar.MINUTE),
            repeatType = type,
            repeatInterval = interval.coerceAtLeast(1),
            weekDays = weekMask,
            nextRunAt = null,
            createdAt = if (createdAt == 0L) now else createdAt,
            updatedAt = now,
        )
        AppExecutors.io.execute {
            if (taskId != 0L) AlarmScheduler.cancel(this, taskId)
            AlarmScheduler.saveAndSchedule(this, task)
            AppExecutors.main {
                toast(getString(R.string.saved))
                finish()
            }
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}
