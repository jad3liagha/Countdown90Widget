package com.goodtech.countdown90

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class CountdownDateMathTest {
    @Test
    fun movingStartPreservesNinetyCalendarDaysAndStartTime() {
        val zone = TimeZone.getTimeZone("Europe/Amsterdam")
        fun localDate(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
            Calendar.getInstance(zone).apply {
                set(year, month - 1, day, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

        val oldStart = localDate(2026, 12, 21, 10, 46)
        val oldEnd = localDate(2027, 3, 21, 10, 46)
        val newStart = localDate(2026, 12, 19, 9, 0)

        val actualEnd = CountdownDateMath.moveStartKeepingCalendarDuration(
            oldStart, oldEnd, newStart, zone
        )

        assertEquals(localDate(2027, 3, 19, 9, 0), actualEnd)
    }

    @Test
    fun addingNinetyCalendarDaysFromDecemberNineteenthEndsMarchNineteenth() {
        val zone = TimeZone.getTimeZone("Europe/Amsterdam")
        val start = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 19, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val actualEnd = CountdownDateMath.endAfterCalendarDays(start, 90, zone)

        val expected = Calendar.getInstance(zone).apply {
            set(2027, Calendar.MARCH, 19, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expected, actualEnd)
    }
}
