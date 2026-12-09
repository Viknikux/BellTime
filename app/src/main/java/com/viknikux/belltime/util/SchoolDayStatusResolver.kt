package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.CalendarDateOverride

data class NonSchoolDayStatus(val title: String, val note: String = "")

object SchoolDayStatusResolver {
    fun isExplicitNonSchoolOverride(override: CalendarDateOverride?): Boolean =
        override?.kind?.uppercase() in setOf("HOLIDAY", "ABSENT")

    fun resolve(dayOfWeek: Int, activeDays: Set<Int>, override: CalendarDateOverride?): NonSchoolDayStatus? = when (override?.kind?.uppercase()) {
        "HOLIDAY" -> NonSchoolDayStatus("Holiday — Not in school", override.note)
        "ABSENT" -> NonSchoolDayStatus("Marked Absent — Not in school", override.note)
        else -> if (dayOfWeek !in activeDays) NonSchoolDayStatus("Not in school") else null
    }
}
