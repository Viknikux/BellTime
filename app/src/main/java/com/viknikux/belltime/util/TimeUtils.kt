package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.PeriodConfig
import com.viknikux.belltime.data.model.PeriodResolver
import com.viknikux.belltime.data.model.PeriodState
import com.viknikux.belltime.data.model.ResolvedScheduleItemWithSubject
import com.viknikux.belltime.data.model.ScheduleItemWithSubject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeUtils {

    /**
     * Maps java Calendar day of week to BellTime 1=Monday .. 7=Sunday.
     */
    fun getBellTimeDayOfWeek(
        calendarDay: Int = Calendar.getInstance().apply {
            timeInMillis = DeveloperClock.nowMillis()
        }.get(Calendar.DAY_OF_WEEK)
    ): Int {
        return when (calendarDay) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    /**
     * Returns today's ISO date string (e.g. "2025-05-18").
     */
    fun getTodayIsoDate(timestamp: Long = DeveloperClock.nowMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return sdf.format(Date(timestamp))
    }

    /**
     * Converts total seconds to readable format (e.g. "14m 32s" or "01h 05m 12s").
     */
    fun formatSecondsToFormattedTime(totalSeconds: Int): String {
        val sec = totalSeconds.coerceAtLeast(0)
        val hours = sec / 3600
        val mins = (sec % 3600) / 60
        val secs = sec % 60

        return if (hours > 0) {
            String.format(Locale.getDefault(), "%02dh %02dm %02ds", hours, mins, secs)
        } else {
            String.format(Locale.getDefault(), "%02dm %02ds", mins, secs)
        }
    }

    /**
     * Converts minutes from midnight (e.g. 480) to formatted string ("08:00 AM").
     */
    fun formatMinutesToTime(minutesFromMidnight: Int, is24HourFormat: Boolean = false): String {
        val totalMin = minutesFromMidnight.coerceIn(0, 1439)
        val hours = totalMin / 60
        val mins = totalMin % 60

        return if (is24HourFormat) {
            String.format(Locale.getDefault(), "%02d:%02d", hours, mins)
        } else {
            val hour12 = if (hours % 12 == 0) 12 else hours % 12
            val amPm = if (hours < 12) "AM" else "PM"
            String.format(Locale.getDefault(), "%02d:%02d %s", hour12, mins, amPm)
        }
    }

    /**
     * Parses time string (e.g. "08:00 AM", "8:00 AM", "08:00", "8:00", "14:30") to minutes from midnight.
     */
    fun parseTimeToMinutes(timeStr: String): Int {
        val clean = timeStr.trim().uppercase(Locale.getDefault())
        if (clean.isEmpty()) return 0

        clean.toIntOrNull()?.let { return it.coerceIn(0, 1439) }

        return try {
            val isPm = clean.contains("PM")
            val isAm = clean.contains("AM")
            val digits = clean.replace("AM", "").replace("PM", "").trim()
            val parts = digits.split(":")

            var hour = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0

            if (isPm && hour < 12) {
                hour += 12
            } else if (isAm && hour == 12) {
                hour = 0
            }

            (hour * 60 + minute).coerceIn(0, 1439)
        } catch (e: Exception) {
            0
        }
    }

    /**
     * Gets current time in minutes from midnight.
     */
    fun getCurrentMinutesFromMidnight(timestampMillis: Long = DeveloperClock.nowMillis()): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        return hour * 60 + minute
    }

    /**
     * Gets current time in seconds from midnight.
     */
    fun getCurrentSecondsFromMidnight(timestampMillis: Long = DeveloperClock.nowMillis()): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val second = calendar.get(Calendar.SECOND)
        return hour * 3600 + minute * 60 + second
    }

    fun getBellTimeDayOfWeekAt(timestampMillis: Long): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        return getBellTimeDayOfWeek(calendar.get(Calendar.DAY_OF_WEEK))
    }

    /**
     * Determines detailed period state with second-precision for Live Glance Countdown.
     */
    fun determineDetailedPeriodState(
        itemsWithSubject: List<ScheduleItemWithSubject>,
        periodConfigs: List<PeriodConfig> = emptyList(),
        currentSeconds: Int = getCurrentSecondsFromMidnight(),
        isDatabaseEmpty: Boolean = false,
        quickShiftMinutes: Int = 0,
        activeShiftType: Int? = null
    ): PeriodState {
        val resolved = PeriodResolver.resolveItems(
            items = itemsWithSubject,
            periodConfigs = periodConfigs,
            quickShiftOffsetMinutes = quickShiftMinutes,
            activeShiftType = activeShiftType
        )
        return determineDetailedPeriodStateResolved(resolved, currentSeconds, isDatabaseEmpty)
    }

    fun determineDetailedPeriodStateResolved(
        resolvedItems: List<ResolvedScheduleItemWithSubject>,
        currentSeconds: Int = getCurrentSecondsFromMidnight(),
        isDatabaseEmpty: Boolean = false
    ): PeriodState {
        if (isDatabaseEmpty) {
            return PeriodState.NoScheduleConfigured
        }

        if (resolvedItems.isEmpty()) {
            return PeriodState.OffHours(
                schoolStartTomorrowTime = null,
                nextSchoolDaySubject = "No scheduled classes today",
                isBeforeSchool = false
            )
        }

        val sorted = resolvedItems.sortedBy { it.periodIndex }
        val firstStartSec = sorted.first().startTimeMinutes * 60
        val lastEndSec = sorted.last().endTimeMinutes * 60

        // Before school starts today
        if (currentSeconds < firstStartSec) {
            val first = sorted.first()
            val minutesUntilStart = (firstStartSec - currentSeconds) / 60
            return PeriodState.OffHours(
                schoolStartTomorrowTime = formatMinutesToTime(first.startTimeMinutes),
                nextSchoolDaySubject = first.subject?.name ?: "First Class",
                isBeforeSchool = true,
                minutesUntilStart = minutesUntilStart
            )
        }

        // After school ends today
        if (currentSeconds >= lastEndSec) {
            return PeriodState.OffHours(
                schoolStartTomorrowTime = null,
                nextSchoolDaySubject = null,
                isBeforeSchool = false
            )
        }

        // Check if inside any period
        for (i in sorted.indices) {
            val itemWithSubject = sorted[i]
            val item = itemWithSubject.scheduleItem
            val startSec = itemWithSubject.startTimeMinutes * 60
            val endSec = itemWithSubject.endTimeMinutes * 60

            if (currentSeconds >= startSec && currentSeconds < endSec) {
                val totalSec = (endSec - startSec).coerceAtLeast(1)
                val elapsedSec = currentSeconds - startSec
                val remainingSecTotal = endSec - currentSeconds
                val remainingMinutes = remainingSecTotal / 60
                val remainingSeconds = remainingSecTotal % 60
                val progress = (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)

                val nextItemWithSubject = sorted.getOrNull(i + 1)
                val nextSubjectName = nextItemWithSubject?.subject?.name
                val nextClassroom = nextItemWithSubject?.let { next ->
                    next.scheduleItem.classroom.ifBlank { next.subject?.classroom.orEmpty() }
                        .takeIf(String::isNotBlank)
                }
                val nextStartTime = nextItemWithSubject?.let {
                    formatMinutesToTime(it.startTimeMinutes)
                }

                return PeriodState.InClass(
                    item = item,
                    subject = itemWithSubject.subject,
                    remainingMinutes = remainingMinutes,
                    remainingSeconds = remainingSeconds,
                    elapsedPercentage = progress,
                    nextSubjectName = nextSubjectName,
                    nextClassroom = nextClassroom,
                    nextStartTime = nextStartTime
                )
            }
        }

        // Check if inside a break between periods
        for (i in 0 until sorted.size - 1) {
            val prev = sorted[i]
            val next = sorted[i + 1]
            val breakStartSec = prev.endTimeMinutes * 60
            val breakEndSec = next.startTimeMinutes * 60

            if (currentSeconds >= breakStartSec && currentSeconds < breakEndSec) {
                val totalSec = (breakEndSec - breakStartSec).coerceAtLeast(1)
                val elapsedSec = currentSeconds - breakStartSec
                val remainingSecTotal = breakEndSec - currentSeconds
                val remainingMinutes = remainingSecTotal / 60
                val remainingSeconds = remainingSecTotal % 60
                val progress = (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)

                return PeriodState.InBreak(
                    previousItem = prev.scheduleItem,
                    previousSubject = prev.subject,
                    nextItem = next.scheduleItem,
                    nextSubject = next.subject,
                    remainingMinutes = remainingMinutes,
                    remainingSeconds = remainingSeconds,
                    elapsedMinutes = elapsedSec / 60,
                    totalMinutes = totalSec / 60,
                    progress = progress,
                    nextSubjectName = next.subject?.name,
                    nextClassroom = next.scheduleItem.classroom.ifBlank { next.subject?.classroom.orEmpty() }
                        .takeIf(String::isNotBlank),
                    nextStartTime = formatMinutesToTime(next.startTimeMinutes)
                )
            }
        }

        return PeriodState.OffHours(
            schoolStartTomorrowTime = null,
            nextSchoolDaySubject = null,
            isBeforeSchool = false
        )
    }

    /**
     * Determines current period status (InPeriod, InBreak, BeforeSchool, AfterSchool, OffDay)
     * from a list of schedule items for today. (Legacy overload)
     */
    fun determinePeriodState(
        itemsWithSubject: List<ScheduleItemWithSubject>,
        periodConfigs: List<PeriodConfig> = emptyList(),
        currentMinutes: Int = getCurrentMinutesFromMidnight()
    ): PeriodState {
        if (itemsWithSubject.isEmpty()) {
            return PeriodState.OffDay
        }

        val resolved = PeriodResolver.resolveItems(itemsWithSubject, periodConfigs)
        val firstStart = resolved.first().startTimeMinutes
        val lastEnd = resolved.last().endTimeMinutes

        if (currentMinutes < firstStart) {
            return PeriodState.BeforeSchool(
                firstItem = resolved.first().scheduleItem,
                firstSubject = resolved.first().subject,
                minutesUntilStart = firstStart - currentMinutes
            )
        }

        if (currentMinutes >= lastEnd) {
            return PeriodState.AfterSchool(
                lastItem = resolved.last().scheduleItem,
                lastSubject = resolved.last().subject
            )
        }

        for (itemWithSubject in resolved) {
            val item = itemWithSubject.scheduleItem
            if (currentMinutes >= itemWithSubject.startTimeMinutes && currentMinutes < itemWithSubject.endTimeMinutes) {
                val totalMin = (itemWithSubject.endTimeMinutes - itemWithSubject.startTimeMinutes).coerceAtLeast(1)
                val elapsed = currentMinutes - itemWithSubject.startTimeMinutes
                val remaining = itemWithSubject.endTimeMinutes - currentMinutes
                val progress = (elapsed.toFloat() / totalMin.toFloat()).coerceIn(0f, 1f)

                return PeriodState.InPeriod(
                    item = item,
                    subject = itemWithSubject.subject,
                    minutesRemaining = remaining,
                    elapsedMinutes = elapsed,
                    totalMinutes = totalMin,
                    progress = progress
                )
            }
        }

        for (i in 0 until resolved.size - 1) {
            val prev = resolved[i]
            val next = resolved[i + 1]

            if (currentMinutes >= prev.endTimeMinutes && currentMinutes < next.startTimeMinutes) {
                val breakStart = prev.endTimeMinutes
                val breakEnd = next.startTimeMinutes
                val totalMin = (breakEnd - breakStart).coerceAtLeast(1)
                val elapsed = currentMinutes - breakStart
                val remaining = breakEnd - currentMinutes
                val progress = (elapsed.toFloat() / totalMin.toFloat()).coerceIn(0f, 1f)

                return PeriodState.InBreak(
                    previousItem = prev.scheduleItem,
                    previousSubject = prev.subject,
                    nextItem = next.scheduleItem,
                    nextSubject = next.subject,
                    remainingMinutes = remaining,
                    elapsedMinutes = elapsed,
                    totalMinutes = totalMin,
                    progress = progress
                )
            }
        }

        return PeriodState.OffDay
    }
}
