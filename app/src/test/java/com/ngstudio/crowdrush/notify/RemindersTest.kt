package com.ngstudio.crowdrush.notify

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class RemindersTest {
    private fun at(day: Int, hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
        clear(); set(2026, Calendar.DECEMBER, day, hour, minute)
    }.timeInMillis

    @Test
    fun remindersStayOutOfTheNight() {
        // daytime is left alone
        assertEquals(at(5, 15, 30), Reminders.friendlyTime(at(5, 15, 30)))
        assertEquals(at(5, 10), Reminders.friendlyTime(at(5, 10)))
        assertEquals(at(5, 20, 59), Reminders.friendlyTime(at(5, 20, 59)))
        // early morning waits for 10:00 the same day
        assertEquals(at(5, 10), Reminders.friendlyTime(at(5, 3, 12)))
        // late evening moves to 10:00 the next day
        assertEquals(at(6, 10), Reminders.friendlyTime(at(5, 21, 0)))
        assertEquals(at(6, 10), Reminders.friendlyTime(at(5, 23, 45)))
    }
}
