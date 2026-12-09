package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.data.model.ScheduleItemWithSubject

/** Resolves a reminder's class link against the schedule and shift active on its due date. */
object ReminderScheduleResolver {
    fun findClassForSubject(
        subjectId: Long,
        subjectName: String?,
        dayOfWeek: Int,
        activeShift: Int,
        schedule: List<ScheduleItemWithSubject>,
        periodConfigs: List<PeriodConfig>,
        quickShift: QuickShift?
    ): ResolvedScheduleItemWithSubject? {
        val applicableSchedule = schedule.filter { item ->
            item.scheduleItem.dayOfWeek == dayOfWeek &&
                (item.scheduleItem.shiftType == 0 || item.scheduleItem.shiftType == activeShift)
        }
        return QuickShiftScheduleResolver.resolveItems(
            baseItems = applicableSchedule,
            periodConfigs = periodConfigs,
            quickShift = quickShift,
            activeShiftType = activeShift
        )
            .asSequence()
            .filter { item ->
                item.subjectId == subjectId ||
                    (!subjectName.isNullOrBlank() && item.subject?.name.equals(subjectName, ignoreCase = true))
            }
            .minWithOrNull(compareBy({ it.startTimeMinutes }, { it.periodIndex }))
    }
}
