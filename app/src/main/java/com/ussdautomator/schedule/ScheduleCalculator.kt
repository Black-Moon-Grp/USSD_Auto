package com.ussdautomator.schedule

import com.ussdautomator.data.RepeatType
import com.ussdautomator.data.ScheduledTask
import java.util.Calendar

object ScheduleCalculator {

    /**
     * First time strictly after [afterMillis] that matches the task pattern and
     * is not before [ScheduledTask.firstRunAt].
     */
    fun nextOccurrence(task: ScheduledTask, afterMillis: Long): Long? {
        val first = task.firstRunAt
        val after = afterMillis
        return when (task.repeatType) {
            RepeatType.ONCE -> first.takeIf { it > after }
            RepeatType.EVERY_MINUTES -> {
                val step = task.repeatInterval.coerceAtLeast(1) * 60_000L
                nextFixedStep(first, step, after)
            }
            RepeatType.EVERY_HOURS -> {
                val step = task.repeatInterval.coerceAtLeast(1) * 3_600_000L
                nextFixedStep(first, step, after)
            }
            RepeatType.EVERY_DAYS -> nextByAddingDays(first, task.repeatInterval.coerceAtLeast(1), after)
            RepeatType.DAILY -> nextDaily(task.hour, task.minute, first, after)
            RepeatType.WEEKLY -> nextWeekly(task.hour, task.minute, task.weekDays, first, after)
        }
    }

    private fun nextFixedStep(start: Long, interval: Long, after: Long): Long? {
        if (interval <= 0L) return null
        if (start > after) return start
        val k = ((after - start) / interval) + 1
        return start + k * interval
    }

    private fun nextByAddingDays(start: Long, days: Int, after: Long): Long? {
        val cal = Calendar.getInstance()
        cal.timeInMillis = start
        if (start > after) return start
        var guard = 0
        while (cal.timeInMillis <= after && guard < 20000) {
            cal.add(Calendar.DAY_OF_MONTH, days.coerceAtLeast(1))
            guard++
        }
        return cal.timeInMillis.takeIf { it > after }
    }

    private fun nextDaily(hour: Int, minute: Int, first: Long, after: Long): Long {
        val cal = Calendar.getInstance()
        val from = maxOf(after, first - 1)
        cal.timeInMillis = from
        setTime(cal, hour, minute)
        if (cal.timeInMillis <= after || cal.timeInMillis < first) {
            if (cal.timeInMillis < first) {
                cal.timeInMillis = first
                setTime(cal, hour, minute)
            }
            if (cal.timeInMillis <= after) cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    private fun nextWeekly(hour: Int, minute: Int, weekDays: Int, first: Long, after: Long): Long? {
        val mask = if (weekDays == 0) weekMaskAll() else weekDays
        val cal = Calendar.getInstance()
        val startPoint = maxOf(after + 1, first)
        cal.timeInMillis = startPoint
        setTime(cal, hour, minute)
        // If today's time-of-day is still in the future and the day is selected, use it
        // when startPoint's calendar day matches and time > after.
        repeat(8) { offset ->
            val probe = Calendar.getInstance()
            probe.timeInMillis = startPoint
            probe.add(Calendar.DAY_OF_MONTH, offset)
            setTime(probe, hour, minute)
            val day = probe.get(Calendar.DAY_OF_WEEK)
            if (isDaySelected(mask, day) && probe.timeInMillis > after && probe.timeInMillis >= first) {
                return probe.timeInMillis
            }
        }
        return null
    }

    fun isDaySelected(mask: Int, calendarDay: Int): Boolean {
        if (calendarDay !in 1..7) return false
        return (mask and (1 shl calendarDay)) != 0
    }

    fun toggleDay(mask: Int, calendarDay: Int): Int {
        if (calendarDay !in 1..7) return mask
        return mask xor (1 shl calendarDay)
    }

    fun weekMaskAll(): Int {
        var m = 0
        for (d in Calendar.SUNDAY..Calendar.SATURDAY) m = m or (1 shl d)
        return m
    }

    private fun setTime(cal: Calendar, hour: Int, minute: Int) {
        cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        cal.set(Calendar.MINUTE, minute.coerceIn(0, 59))
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }
}
