package com.goodtech.countdown90

import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Calendar-based countdown date calculations.
 * Uses the supplied local time zone so daylight-saving transitions do not
 * turn a calendar-day duration into a fixed 24-hour duration.
 */
internal object CountdownDateMath {
    fun endAfterCalendarDays(
        startMillis: Long,
        days: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        require(days >= 0) { "days must not be negative" }
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = startMillis
            add(Calendar.DAY_OF_YEAR, days.toInt())
        }.timeInMillis
    }

    fun moveStartKeepingCalendarDuration(
        oldStartMillis: Long,
        oldEndMillis: Long,
        newStartMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        require(oldEndMillis > oldStartMillis) { "end must be after start" }
        val oldStart = Calendar.getInstance(timeZone).apply { timeInMillis = oldStartMillis }
        val oldEnd = Calendar.getInstance(timeZone).apply { timeInMillis = oldEndMillis }

        fun dateOnlyUtc(source: Calendar): Calendar {
            return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    source.get(Calendar.YEAR),
                    source.get(Calendar.MONTH),
                    source.get(Calendar.DAY_OF_MONTH)
                )
            }
        }

        val calendarDays = TimeUnit.MILLISECONDS.toDays(
            dateOnlyUtc(oldEnd).timeInMillis - dateOnlyUtc(oldStart).timeInMillis
        )
        val oldStartClock = clockMillis(oldStart)
        val oldEndClock = clockMillis(oldEnd)
        return endAfterCalendarDays(newStartMillis, calendarDays, timeZone) +
            (oldEndClock - oldStartClock)
    }

    private fun clockMillis(calendar: Calendar): Long =
        (((calendar.get(Calendar.HOUR_OF_DAY) * 60L + calendar.get(Calendar.MINUTE)) * 60L +
            calendar.get(Calendar.SECOND)) * 1000L) +
            calendar.get(Calendar.MILLISECOND)
}
