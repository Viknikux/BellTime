package com.viknikux.belltime

import com.viknikux.belltime.data.entity.CalendarDateOverride
import com.viknikux.belltime.util.SchoolDayStatusResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolDayStatusResolverTest {
    @Test
    fun onlyExplicitHolidayAndAbsentOverridesSuppressSchoolNotifications() {
        assertTrue(SchoolDayStatusResolver.isExplicitNonSchoolOverride(CalendarDateOverride("2026-12-08", "HOLIDAY")))
        assertTrue(SchoolDayStatusResolver.isExplicitNonSchoolOverride(CalendarDateOverride("2026-12-08", "ABSENT")))
        assertFalse(SchoolDayStatusResolver.isExplicitNonSchoolOverride(null))
        assertFalse(SchoolDayStatusResolver.isExplicitNonSchoolOverride(CalendarDateOverride("2026-12-08", "OTHER")))
    }

    @Test
    fun calendarHolidayTakesPriorityAndKeepsItsNote() {
        val result = SchoolDayStatusResolver.resolve(
            dayOfWeek = 1,
            activeDays = setOf(1, 2, 3, 4, 5),
            override = CalendarDateOverride("2026-11-30", "HOLIDAY", "National Holiday")
        )
        assertEquals("Holiday — Not in school", result?.title)
        assertEquals("National Holiday", result?.note)
    }

    @Test
    fun absenceTakesPriorityOverRecurringDayOff() {
        val result = SchoolDayStatusResolver.resolve(
            dayOfWeek = 6,
            activeDays = setOf(1, 2, 3, 4, 5),
            override = CalendarDateOverride("2026-12-05", "ABSENT", "Sick day")
        )
        assertEquals("Marked Absent — Not in school", result?.title)
        assertEquals("Sick day", result?.note)
    }

    @Test
    fun recurringOffDayUsesConfiguredDaysAndActiveDayHasNoOverride() {
        assertEquals("Not in school", SchoolDayStatusResolver.resolve(7, setOf(1, 2, 3, 4, 5), null)?.title)
        assertEquals("Not in school", SchoolDayStatusResolver.resolve(1, emptySet(), null)?.title)
        assertNull(SchoolDayStatusResolver.resolve(6, setOf(1, 2, 3, 4, 5, 6), null))
    }
}
