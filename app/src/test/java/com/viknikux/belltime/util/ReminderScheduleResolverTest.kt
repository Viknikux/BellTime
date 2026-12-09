package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderScheduleResolverTest {
    @Test
    fun selectsSubjectSlotFromShiftActiveOnTargetDate() {
        val subject = Subject(id = 7, name = "Math", colorHex = "#123456")
        val schedule = listOf(
            ScheduleItemWithSubject(
                ScheduleItem(dayOfWeek = 3, subjectId = subject.id, periodIndex = 1, shiftType = 1),
                subject
            ),
            ScheduleItemWithSubject(
                ScheduleItem(dayOfWeek = 3, subjectId = subject.id, periodIndex = 2, shiftType = 2),
                subject
            )
        )
        val configs = listOf(
            PeriodConfig(periodNumber = 1, shiftType = 1, startTimeMinutes = 450, endTimeMinutes = 495),
            PeriodConfig(periodNumber = 2, shiftType = 2, startTimeMinutes = 810, endTimeMinutes = 855)
        )

        val target = ReminderScheduleResolver.findClassForSubject(
            subjectId = subject.id,
            subjectName = subject.name,
            dayOfWeek = 3,
            activeShift = 2,
            schedule = schedule,
            periodConfigs = configs,
            quickShift = null
        )

        assertEquals(2, target?.shiftType)
        assertEquals(810, target?.startTimeMinutes)
    }
}
