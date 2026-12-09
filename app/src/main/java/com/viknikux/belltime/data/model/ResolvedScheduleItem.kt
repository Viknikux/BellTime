package com.viknikux.belltime.data.model

import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.entity.QuickShift
import com.viknikux.belltime.data.entity.ScheduleItem
import com.viknikux.belltime.data.entity.Subject

data class ResolvedScheduleItemWithSubject(
    val scheduleItem: ScheduleItem,
    val subject: Subject?,
    val startTimeMinutes: Int,
    val endTimeMinutes: Int,
    val hasReminderDueToday: Boolean = false
) {
    val id: Long get() = scheduleItem.id
    val dayOfWeek: Int get() = scheduleItem.dayOfWeek
    val subjectId: Long get() = scheduleItem.subjectId
    val periodNumber: Int get() = scheduleItem.periodIndex
    val periodIndex: Int get() = scheduleItem.periodIndex
    val shiftType: Int get() = scheduleItem.shiftType
    val classroom: String get() = scheduleItem.classroom
}

object PeriodResolver {
    /**
     * Resolves start and end times in minutes from midnight for a given period number/index and shift type,
     * applying any active QuickShift duration adjustment. The master slot start stays fixed.
     * Looks up the configured slot by its period number. A class's order or identity never
     * selects a different slot timeframe; only the active shift/profile's master config does.
     */
    fun resolvePeriodTimes(
        periodNumber: Int,
        shiftType: Int = 0,
        periodConfigs: List<PeriodConfig> = emptyList(),
        quickShiftOffsetMinutes: Int = 0,
        activeShiftType: Int? = null
    ): Pair<Int, Int> {
        val targetPeriodNumber = periodNumber.coerceAtLeast(1)
        val effectiveShift = if (shiftType == 0) activeShiftType ?: 0 else shiftType
        val exactShiftConfigs = periodConfigs
            .filter { it.shiftType == effectiveShift }
            .sortedBy { it.periodNumber }
        val allShiftConfigs = periodConfigs
            .filter { it.shiftType == 0 }
            .sortedBy { it.periodNumber }
        // The database instance is scoped to the active profile. Fall back to the shared
        // (shift 0) master slot only when this shift has no explicit config for that period.
        val config = exactShiftConfigs.firstOrNull { it.periodNumber == targetPeriodNumber }
            ?: allShiftConfigs.firstOrNull { it.periodNumber == targetPeriodNumber }

        val (start, end) = if (config != null) {
            Pair(config.startTimeMinutes, config.endTimeMinutes)
        } else {
            // Default 45-min slot fallback based on the configured period number.
            val baseStart = if (effectiveShift == 2) 780 else 480 // 13:00 for Shift 2, 08:00 for Shift 1/0
            val defaultStart = baseStart + (targetPeriodNumber - 1) * 55
            Pair(defaultStart, defaultStart + 45)
        }

        val exactOffset = QuickShift.normalizeOffsetMinutes(quickShiftOffsetMinutes)
        val adjustedDuration = (end - start + exactOffset).coerceAtLeast(1)
        return Pair(start, start + adjustedDuration)
    }

    fun resolveItem(
        itemWithSubject: ScheduleItemWithSubject,
        periodConfigs: List<PeriodConfig> = emptyList(),
        quickShiftOffsetMinutes: Int = 0,
        activeShiftType: Int? = null
    ): ResolvedScheduleItemWithSubject {
        val (start, end) = resolvePeriodTimes(
            periodNumber = itemWithSubject.scheduleItem.periodIndex,
            shiftType = itemWithSubject.scheduleItem.shiftType,
            periodConfigs = periodConfigs,
            quickShiftOffsetMinutes = quickShiftOffsetMinutes,
            activeShiftType = activeShiftType
        )
        return ResolvedScheduleItemWithSubject(
            scheduleItem = itemWithSubject.scheduleItem,
            subject = itemWithSubject.subject,
            startTimeMinutes = start,
            endTimeMinutes = end
        )
    }

    /**
     * Resolves each item against its fixed period slot, preserving that slot through reorders.
     * QuickShift changes each class duration by the exact signed offset. The first configured
     * start remains fixed; later starts move by prior duration changes, retaining master breaks.
     */
    fun resolveItems(
        items: List<ScheduleItemWithSubject>,
        periodConfigs: List<PeriodConfig> = emptyList(),
        quickShiftOffsetMinutes: Int = 0,
        activeShiftType: Int? = null
    ): List<ResolvedScheduleItemWithSubject> {
        val orderedItems = items.sortedWith(
            compareBy({ it.scheduleItem.periodIndex }, { it.scheduleItem.id })
        )
        val exactOffset = QuickShift.normalizeOffsetMinutes(quickShiftOffsetMinutes)
        var accumulatedDurationChange = 0
        return orderedItems.map { item ->
            val (baseStart, baseEnd) = resolvePeriodTimes(
                periodNumber = item.scheduleItem.periodIndex,
                shiftType = item.scheduleItem.shiftType,
                periodConfigs = periodConfigs,
                quickShiftOffsetMinutes = 0,
                activeShiftType = activeShiftType
            )
            val baseDuration = (baseEnd - baseStart).coerceAtLeast(1)
            val adjustedDuration = (baseDuration + exactOffset).coerceAtLeast(1)
            val start = baseStart + accumulatedDurationChange
            val end = start + adjustedDuration
            accumulatedDurationChange += adjustedDuration - baseDuration
            ResolvedScheduleItemWithSubject(
                scheduleItem = item.scheduleItem,
                subject = item.subject,
                startTimeMinutes = start,
                endTimeMinutes = end
            )
        }
    }

    /** Resolves a displayed ordered sequence without transferring timestamps between slots. */
    fun resolvePeriodSequence(
        periodNumbers: List<Int>,
        shiftType: Int = 0,
        periodConfigs: List<PeriodConfig> = emptyList(),
        quickShiftOffsetMinutes: Int = 0,
        activeShiftType: Int? = null
    ): List<Pair<Int, Int>> {
        val exactOffset = QuickShift.normalizeOffsetMinutes(quickShiftOffsetMinutes)
        var accumulatedDurationChange = 0
        return periodNumbers.map { periodNumber ->
            val (baseStart, baseEnd) = resolvePeriodTimes(
                periodNumber = periodNumber,
                shiftType = shiftType,
                periodConfigs = periodConfigs,
                quickShiftOffsetMinutes = 0,
                activeShiftType = activeShiftType
            )
            val baseDuration = (baseEnd - baseStart).coerceAtLeast(1)
            val adjustedDuration = (baseDuration + exactOffset).coerceAtLeast(1)
            val adjustedStart = baseStart + accumulatedDurationChange
            val adjustedEnd = adjustedStart + adjustedDuration
            accumulatedDurationChange += adjustedDuration - baseDuration
            adjustedStart to adjustedEnd
        }
    }
}

