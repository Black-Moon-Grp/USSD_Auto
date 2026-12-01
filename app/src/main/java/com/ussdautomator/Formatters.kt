package com.ussdautomator

import android.content.Context
import com.ussdautomator.data.RepeatType
import com.ussdautomator.data.ScheduledTask
import com.ussdautomator.schedule.ScheduleCalculator
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

object Formatters {

    fun dateTime(context: Context, millis: Long): String {
        val locale = context.resources.configuration.locales[0]
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
            .format(Date(millis))
    }

    fun date(context: Context, millis: Long): String {
        val locale = context.resources.configuration.locales[0]
        return DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(millis))
    }

    fun time(context: Context, hour: Int, minute: Int): String {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        val locale = context.resources.configuration.locales[0]
        return DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(cal.time)
    }

    fun repeatSummary(context: Context, task: ScheduledTask): String {
        val interval = task.repeatInterval.coerceAtLeast(1)
        return when (task.repeatType) {
            RepeatType.ONCE -> context.getString(R.string.repeat_once)
            RepeatType.EVERY_MINUTES -> context.getString(R.string.repeat_minutes).replace("N", interval.toString())
            RepeatType.EVERY_HOURS -> context.getString(R.string.repeat_hours).replace("N", interval.toString())
            RepeatType.DAILY -> context.getString(R.string.repeat_daily)
            RepeatType.EVERY_DAYS -> context.getString(R.string.repeat_days).replace("N", interval.toString())
            RepeatType.WEEKLY -> {
                val days = listOf(
                    Calendar.SATURDAY to R.string.day_sat,
                    Calendar.SUNDAY to R.string.day_sun,
                    Calendar.MONDAY to R.string.day_mon,
                    Calendar.TUESDAY to R.string.day_tue,
                    Calendar.WEDNESDAY to R.string.day_wed,
                    Calendar.THURSDAY to R.string.day_thu,
                    Calendar.FRIDAY to R.string.day_fri,
                ).filter { ScheduleCalculator.isDaySelected(task.weekDays, it.first) }
                    .joinToString("، ") { context.getString(it.second) }
                context.getString(R.string.repeat_weekly) + if (days.isBlank()) "" else " ($days)"
            }
        }
    }
}
