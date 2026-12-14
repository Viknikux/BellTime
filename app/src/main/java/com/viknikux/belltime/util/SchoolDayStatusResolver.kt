package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.CalendarDateOverride
import java.time.LocalDate

data class NonSchoolDayStatus(
    val title: String,
    val note: String = "",
    val iconKind: String? = null
)

object SchoolDayStatusResolver {
    fun isExplicitNonSchoolOverride(override: CalendarDateOverride?): Boolean =
        override?.kind?.uppercase() in setOf("HOLIDAY", "ABSENT")

    fun resolve(
        dayOfWeek: Int,
        activeDays: Set<Int>,
        override: CalendarDateOverride?,
        dateIso: String? = null,
        winterBreakStartIso: String = "",
        winterBreakEndIso: String = "",
        summerBreakStartIso: String = "",
        summerBreakEndIso: String = "",
        permanentHolidays: String = ""
    ): NonSchoolDayStatus? {
        when (override?.kind?.uppercase()) {
            "HOLIDAY" -> return NonSchoolDayStatus("Holiday — Not in school", override.note, "HOLIDAY")
            "ABSENT" -> return NonSchoolDayStatus("Marked Absent — Not in school", override.note, "ABSENT")
        }

        val date = dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (date != null && isInDateRange(date, winterBreakStartIso, winterBreakEndIso)) {
            return NonSchoolDayStatus("No school now, enjoy your winter break!", iconKind = "WINTER_BREAK")
        }
        if (date != null && isInDateRange(date, summerBreakStartIso, summerBreakEndIso)) {
            return NonSchoolDayStatus("No school now, enjoy your summer break!", iconKind = "SUMMER_BREAK")
        }
        if (date != null) {
            val annualHoliday = AcademicCalendarJsonParser.parseStoredPermanentHolidays(permanentHolidays)
                .firstOrNull { it.date == date.toString().substring(5) }
            if (annualHoliday != null) {
                return NonSchoolDayStatus("Holiday — Not in school", annualHoliday.name, "HOLIDAY")
            }
        }

        return if (dayOfWeek !in activeDays) NonSchoolDayStatus("Not in school") else null
    }

    private fun isInDateRange(date: LocalDate, startIso: String, endIso: String): Boolean {
        val start = runCatching { LocalDate.parse(startIso) }.getOrNull() ?: return false
        val end = runCatching { LocalDate.parse(endIso) }.getOrNull() ?: return false
        return !date.isBefore(start) && !date.isAfter(end)
    }
}
