package com.viknikux.belltime.bellschedule

import com.viknikux.belltime.data.entity.PeriodConfig
import java.util.Locale

/**
 * Pure, deterministic compiler for [ScheduleProfile].
 *
 * Precedence:
 * 1. Explicit [PeriodOverride]
 * 2. Matching [DurationRule] / [BreakRule] (first match in ordered list; overlapping ranges emit a warning)
 * 3. Profile default (`defaultDurationMin` / `defaultBreakAfterMin`)
 *
 * Never throws on invalid user input; all issues are returned as structured warnings/errors.
 */
object BellScheduleCompiler {

    fun compileSchedule(profile: ScheduleProfile): CompiledSchedule {
        val warnings = mutableListOf<ScheduleIssue>()
        val errors = mutableListOf<ScheduleIssue>()

        val safeCount = profile.periodCount.coerceAtLeast(0)
        val safeDayStart = when {
            profile.dayStartMin in 0 until ScheduleProfile.MINUTES_PER_DAY -> profile.dayStartMin
            else -> {
                errors += ScheduleIssue(
                    code = IssueCode.INVALID_DAY_START,
                    severity = IssueSeverity.ERROR,
                    message = "Day start (${profile.dayStartMin}m) is outside 00:00–23:59; wrapped into day range."
                )
                ((profile.dayStartMin % ScheduleProfile.MINUTES_PER_DAY) + ScheduleProfile.MINUTES_PER_DAY) %
                    ScheduleProfile.MINUTES_PER_DAY
            }
        }

        // Preserve overrides beyond periodCount instead of deleting them.
        val orphanedOverrides = profile.overrides
            .filterKeys { it < 1 || it > safeCount }
            .filterValues { it.hasAnyValue }
        if (orphanedOverrides.isNotEmpty()) {
            val keys = orphanedOverrides.keys.sorted().joinToString(", ")
            warnings += ScheduleIssue(
                code = IssueCode.ORPHANED_OVERRIDE,
                severity = IssueSeverity.WARNING,
                message = "Saved overrides for period(s) $keys are hidden because period count is $safeCount."
            )
        }

        // Detect duplicate or overlapping duration rule ranges (deterministic first-match precedence).
        val sortedRules = profile.rules.filter { it.fromPeriod >= 1 }
        val seenPeriodRule = mutableSetOf<Int>()
        val overlappingPeriods = mutableSetOf<Int>()
        for (rule in sortedRules) {
            val upper = (rule.toPeriod ?: safeCount).coerceAtLeast(rule.fromPeriod)
            for (p in rule.fromPeriod..upper.coerceAtMost(safeCount.coerceAtLeast(rule.fromPeriod))) {
                if (!seenPeriodRule.add(p)) overlappingPeriods += p
            }
        }
        if (overlappingPeriods.isNotEmpty()) {
            warnings += ScheduleIssue(
                code = IssueCode.DUPLICATE_RULE_RANGE,
                severity = IssueSeverity.WARNING,
                message = "Overlapping duration rules on period(s) ${overlappingPeriods.sorted().joinToString(", ")}; first matching rule wins."
            )
        }

        // Detect duplicate break rules for the same period.
        val breakRuleGroups = profile.breakRules.groupBy { it.afterPeriod }
        breakRuleGroups.filter { it.value.size > 1 }.keys.sorted().forEach { p ->
            warnings += ScheduleIssue(
                code = IssueCode.DUPLICATE_RULE_RANGE,
                severity = IssueSeverity.WARNING,
                message = "Multiple break rules after period $p; first matching rule wins.",
                periodNumber = p
            )
        }

        val periods = mutableListOf<CompiledPeriod>()
        var cursor = safeDayStart

        for (periodNum in 1..safeCount) {
            val override = profile.overrides[periodNum]

            // Duration resolution: override > first matching rule > default
            val matchingDurationRule = sortedRules.firstOrNull { rule ->
                periodNum >= rule.fromPeriod && (rule.toPeriod == null || periodNum <= rule.toPeriod)
            }
            val (rawDuration, durationSource) = when {
                override?.durationMin != null -> override.durationMin to RuleSource.OVERRIDE
                matchingDurationRule != null -> matchingDurationRule.minutes to RuleSource.RULE
                else -> profile.defaultDurationMin to RuleSource.DEFAULT
            }
            val durationMin = if (rawDuration <= 0) {
                errors += ScheduleIssue(
                    code = IssueCode.NEGATIVE_OR_ZERO_DURATION,
                    severity = IssueSeverity.ERROR,
                    message = "Period $periodNum has invalid duration (${rawDuration}m); clamped to 1m.",
                    periodNumber = periodNum
                )
                1
            } else {
                rawDuration
            }

            // Start time resolution: locked/explicit start override vs cascading cursor
            val desiredStart = override?.startMin ?: cursor
            if (override?.locked == true && override.startMin != null && override.startMin < cursor) {
                errors += ScheduleIssue(
                    code = IssueCode.LOCKED_CONFLICT,
                    severity = IssueSeverity.ERROR,
                    message = "Locked period $periodNum starts at ${formatMinutes24h(override.startMin)}, overlapping previous end (${formatMinutes24h(cursor)}).",
                    periodNumber = periodNum
                )
            } else if (periodNum > 1 && desiredStart < periods.last().endMin) {
                errors += ScheduleIssue(
                    code = IssueCode.OVERLAP,
                    severity = IssueSeverity.ERROR,
                    message = "Period $periodNum (${formatMinutes24h(desiredStart)}) overlaps period ${periodNum - 1} ending at ${formatMinutes24h(periods.last().endMin)}.",
                    periodNumber = periodNum
                )
            }

            val startMin = desiredStart
            val endMin = startMin + durationMin

            if (endMin > ScheduleProfile.MINUTES_PER_DAY) {
                warnings += ScheduleIssue(
                    code = IssueCode.MIDNIGHT_OVERFLOW,
                    severity = IssueSeverity.WARNING,
                    message = "Period $periodNum ends after midnight (${formatMinutes24h(endMin % ScheduleProfile.MINUTES_PER_DAY)} next day).",
                    periodNumber = periodNum
                )
            }

            // Break resolution: only applied for period < periodCount
            val (breakAfterMin, breakSource) = if (periodNum >= safeCount) {
                0 to RuleSource.DEFAULT
            } else {
                val matchingBreakRule = profile.breakRules.firstOrNull { it.afterPeriod == periodNum }
                when {
                    override?.breakAfterMin != null -> override.breakAfterMin.coerceAtLeast(0) to RuleSource.OVERRIDE
                    matchingBreakRule != null -> matchingBreakRule.minutes.coerceAtLeast(0) to RuleSource.RULE
                    else -> profile.defaultBreakAfterMin.coerceAtLeast(0) to RuleSource.DEFAULT
                }
            }

            if ((override?.breakAfterMin ?: 0) < 0) {
                warnings += ScheduleIssue(
                    code = IssueCode.NEGATIVE_OR_ZERO_DURATION,
                    severity = IssueSeverity.WARNING,
                    message = "Break after period $periodNum cannot be negative; clamped to 0m.",
                    periodNumber = periodNum
                )
            }

            periods += CompiledPeriod(
                periodNumber = periodNum,
                startMin = startMin,
                endMin = endMin,
                durationMin = durationMin,
                breakAfterMin = breakAfterMin,
                durationSource = durationSource,
                breakSource = breakSource,
                isOverridden = override?.hasAnyValue == true,
                isLocked = override?.locked == true
            )

            cursor = endMin + breakAfterMin
        }

        return CompiledSchedule(
            periods = periods,
            orphanedOverrides = orphanedOverrides,
            warnings = warnings,
            errors = errors
        )
    }

    /** Converts a compiled schedule into Room [PeriodConfig] rows (normalized to `0..1439`). */
    fun toPeriodConfigs(compiled: CompiledSchedule, shiftType: Int): List<PeriodConfig> =
        compiled.periods.map { period ->
            PeriodConfig(
                periodNumber = period.periodNumber,
                shiftType = shiftType,
                startTimeMinutes = normalizeMinuteOfDay(period.startMin),
                endTimeMinutes = normalizeMinuteOfDay(period.endMin)
            )
        }

    fun normalizeMinuteOfDay(minutes: Int): Int =
        ((minutes % ScheduleProfile.MINUTES_PER_DAY) + ScheduleProfile.MINUTES_PER_DAY) %
            ScheduleProfile.MINUTES_PER_DAY

    fun formatMinutes24h(minutes: Int): String {
        val m = normalizeMinuteOfDay(minutes)
        return String.format(Locale.getDefault(), "%02d:%02d", m / 60, m % 60)
    }

    fun formatMinutes12h(minutes: Int): String {
        val m = normalizeMinuteOfDay(minutes)
        val hour24 = m / 60
        val min = m % 60
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.getDefault(), "%02d:%02d %s", hour12, min, amPm)
    }
}
