package com.viknikux.belltime.data.model

import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject

sealed class PeriodState {

    data class InClass(
        val item: ScheduleItem,
        val subject: Subject?,
        val remainingMinutes: Int,
        val remainingSeconds: Int,
        val elapsedPercentage: Float, // 0.0f to 1.0f
        val nextSubjectName: String? = null,
        val nextClassroom: String? = null,
        val nextStartTime: String? = null
    ) : PeriodState()

    data class InBreak(
        val previousItem: ScheduleItem? = null,
        val previousSubject: Subject? = null,
        val nextItem: ScheduleItem? = null,
        val nextSubject: Subject? = null,
        val remainingMinutes: Int = 0,
        val remainingSeconds: Int = 0,
        val elapsedMinutes: Int = 0,
        val totalMinutes: Int = 0,
        val progress: Float = 0.0f,
        val nextSubjectName: String? = null,
        val nextClassroom: String? = null,
        val minutesRemaining: Int = remainingMinutes,
        val elapsedPercentage: Float = progress,
        val nextStartTime: String? = null
    ) : PeriodState()

    data class OffHours(
        val schoolStartTomorrowTime: String? = null,
        val nextSchoolDaySubject: String? = null,
        val isBeforeSchool: Boolean = false,
        val minutesUntilStart: Int = 0
    ) : PeriodState()

    data object NoScheduleConfigured : PeriodState()

    // Backwards compatibility for legacy helper functions & tests
    data class InPeriod(
        val item: ScheduleItem,
        val subject: Subject?,
        val minutesRemaining: Int,
        val elapsedMinutes: Int,
        val totalMinutes: Int,
        val progress: Float
    ) : PeriodState()

    data class BeforeSchool(
        val firstItem: ScheduleItem,
        val firstSubject: Subject?,
        val minutesUntilStart: Int
    ) : PeriodState()

    data class AfterSchool(
        val lastItem: ScheduleItem?,
        val lastSubject: Subject?
    ) : PeriodState()

    data object OffDay : PeriodState()
}
