package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.ShiftRotation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Locale

object ShiftRotationEngine {

    /**
     * Calculates active shift (1 or 2) for a given target date based on start & end date rotation config.
     * blockDurationDays = (endDate - startDate).toDays() + 1
     * blockIndex = Math.floorDiv(daysBetween(startDate, targetDate), blockDurationDays)
     * activeShift = if (blockIndex % 2 == 0) startingShift else (if (startingShift == 1) 2 else 1)
     */
    fun calculateActiveShift(
        targetDateMillis: Long = System.currentTimeMillis(),
        shiftRotation: ShiftRotation?
    ): Int {
        if (shiftRotation == null) return 1

        val startingShift = shiftRotation.currentShift.coerceIn(1, 2)
        if (shiftRotation.rotationType.equals("FIXED", ignoreCase = true)) return startingShift
        val startDate = toLocalDate(shiftRotation.shiftStartDateMillis)
        val targetDate = toLocalDate(targetDateMillis)

        val defaultDays = when {
            shiftRotation.rotationType.contains("DAILY") || shiftRotation.rotationType.contains("1-DAY") -> 1L
            shiftRotation.rotationType.contains("1-WEEK") || shiftRotation.rotationType.contains("WEEKLY") -> 7L
            else -> 14L
        }
        val defaultEndDate = startDate.plusDays(defaultDays - 1)
        val endDate = if (shiftRotation.shiftEndDateMillis != null) toLocalDate(shiftRotation.shiftEndDateMillis) else defaultEndDate

        val blockDurationDays = (ChronoUnit.DAYS.between(startDate, endDate) + 1).coerceAtLeast(1L)
        val daysBetween = ChronoUnit.DAYS.between(startDate, targetDate)

        val blockIndex = Math.floorDiv(daysBetween, blockDurationDays)
        val isEvenBlock = Math.floorMod(blockIndex, 2L) == 0L

        return if (isEvenBlock) startingShift else (if (startingShift == 1) 2 else 1)
    }

    fun calculateBlockDurationDays(startDateMillis: Long, endDateMillis: Long?, rotationType: String = "2-WEEK"): Long {
        val startDate = toLocalDate(startDateMillis)
        val defaultDays = when {
            rotationType.contains("DAILY") || rotationType.contains("1-DAY") -> 1L
            rotationType.contains("1-WEEK") || rotationType.contains("WEEKLY") -> 7L
            else -> 14L
        }
        val defaultEnd = startDate.plusDays(defaultDays - 1)
        val endDate = if (endDateMillis != null) toLocalDate(endDateMillis) else defaultEnd
        val days = ChronoUnit.DAYS.between(startDate, endDate)
        return (days + 1).coerceAtLeast(1L)
    }

    fun toLocalDate(millis: Long): LocalDate {
        return Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
    }

    fun getMondayStartOfWeek(millis: Long): Calendar {
        val cal = Calendar.getInstance(Locale.getDefault()).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val daysToSubtract = when (dow) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
        cal.add(Calendar.DAY_OF_YEAR, -daysToSubtract)
        return cal
    }
}
