package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.CalendarDateOverride
import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.ShiftRotation
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class NextSchoolStart(
    val date: LocalDate,
    val daysFromToday: Long,
    val startTime: String,
    val subjectName: String?,
    val classroom: String? = null,
    val teacherName: String? = null,
    val periodNumber: Int? = null
) {
    val dayLabel: String
        get() = if (daysFromToday == 1L) "Tomorrow" else {
            "${date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}, " +
                date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
        }

    val displayText: String
        get() = "$dayLabel · $startTime"
}

/** Finds the next configured school day, honoring active days, date overrides and shift rotation. */
object NextSchoolDayResolver {
    private data class CacheKey(
        val today: LocalDate,
        val scheduleItems: List<ScheduleItemWithSubject>,
        val periodConfigs: List<PeriodConfig>,
        val shiftRotation: ShiftRotation?,
        val quickShifts: List<QuickShift>,
        val activeDays: Set<Int>,
        val dateOverrides: List<CalendarDateOverride>,
        val winterBreakStartIso: String,
        val winterBreakEndIso: String,
        val summerBreakStartIso: String,
        val summerBreakEndIso: String,
        val permanentHolidays: String,
        val searchDays: Long
    )

    private var cachedKey: CacheKey? = null
    private var cachedValue: NextSchoolStart? = null

    fun resolve(
        nowMillis: Long,
        scheduleItems: List<ScheduleItemWithSubject>,
        periodConfigs: List<PeriodConfig>,
        shiftRotation: ShiftRotation?,
        quickShifts: List<QuickShift>,
        activeDays: Set<Int>,
        dateOverrides: List<CalendarDateOverride>,
        winterBreakStartIso: String = "",
        winterBreakEndIso: String = "",
        summerBreakStartIso: String = "",
        summerBreakEndIso: String = "",
        permanentHolidays: String = "",
        searchDays: Long = 366L
    ): NextSchoolStart? {
        if (scheduleItems.isEmpty() || activeDays.isEmpty()) return null

        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val key = CacheKey(
            today, scheduleItems, periodConfigs, shiftRotation, quickShifts, activeDays, dateOverrides,
            winterBreakStartIso, winterBreakEndIso, summerBreakStartIso, summerBreakEndIso, permanentHolidays, searchDays
        )
        synchronized(this) {
            if (key == cachedKey) return cachedValue
        }

        val overridesByDate = dateOverrides.associateBy { it.dateIso }
        val quickShiftsByDate = quickShifts.associateBy { it.dateIso }

        for (dayOffset in 1..searchDays) {
            val date = today.plusDays(dayOffset)
            val dayStartMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayOfWeek = TimeUtils.getBellTimeDayOfWeekAt(dayStartMillis)
            if (SchoolDayStatusResolver.resolve(
                    dayOfWeek = dayOfWeek,
                    activeDays = activeDays,
                    override = overridesByDate[date.toString()],
                    dateIso = date.toString(),
                    winterBreakStartIso = winterBreakStartIso,
                    winterBreakEndIso = winterBreakEndIso,
                    summerBreakStartIso = summerBreakStartIso,
                    summerBreakEndIso = summerBreakEndIso,
                    permanentHolidays = permanentHolidays
                ) != null
            ) {
                continue
            }

            val activeShift = ShiftRotationEngine.calculateActiveShift(dayStartMillis, shiftRotation)
            val itemsForDay = scheduleItems.filter { item ->
                val slot = item.scheduleItem
                slot.dayOfWeek == dayOfWeek && (slot.shiftType == 0 || slot.shiftType == activeShift)
            }
            if (itemsForDay.isEmpty()) continue

            val quickShift = quickShiftsByDate[date.toString()]?.let {
                it.copy(quickShiftMinutes = QuickShift.normalizeOffsetMinutes(it.quickShiftMinutes))
            }
            val resolved = QuickShiftScheduleResolver.resolveItems(
                baseItems = itemsForDay,
                periodConfigs = periodConfigs,
                quickShift = quickShift,
                activeShiftType = activeShift
            )
            val first = resolved.minByOrNull { it.startTimeMinutes } ?: continue
            val next = NextSchoolStart(
                date = date,
                daysFromToday = dayOffset,
                startTime = TimeUtils.formatMinutesToTime(first.startTimeMinutes),
                subjectName = first.subject?.name,
                classroom = first.scheduleItem.classroom.ifBlank { first.subject?.classroom.orEmpty() }
                    .takeIf(String::isNotBlank),
                teacherName = first.subject?.teacher?.takeIf(String::isNotBlank),
                periodNumber = first.periodIndex
            )
            synchronized(this) {
                cachedKey = key
                cachedValue = next
            }
            return next
        }
        synchronized(this) {
            cachedKey = key
            cachedValue = null
        }
        return null
    }
}
