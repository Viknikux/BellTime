package com.viknikux.belltime.data.model

import com.viknikux.belltime.data.entity.PeriodConfig

/**
 * Master Bell Schedule mapping period numbers (1, 2, 3... N) to startTimeMinutes and endTimeMinutes
 * for a specific profile and shift.
 */
data class MasterBellSchedule(
    val profileId: Long = 1L,
    val shiftType: Int = 1, // 1 = Shift 1, 2 = Shift 2, 0 = All shifts
    val periodConfigs: List<PeriodConfig> = emptyList()
) {
    fun getTimeForPeriod(periodNumber: Int): Pair<Int, Int>? {
        val config = periodConfigs.firstOrNull {
            it.periodNumber == periodNumber && (it.shiftType == shiftType || it.shiftType == 0 || shiftType == 0)
        } ?: periodConfigs.firstOrNull { it.periodNumber == periodNumber }

        return config?.let { Pair(it.startTimeMinutes, it.endTimeMinutes) }
    }
}
