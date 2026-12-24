package com.viknikux.belltime.bellschedule

/**
 * Pure domain types for the "Rule-Chain + Sparse Override Ledger" bell schedule engine.
 *
 * All times are represented internally as integer minutes from midnight (`0..1439`).
 * Formatting to 12h/24h strings happens strictly in UI or serialization helpers.
 */
data class DurationRule(
    val fromPeriod: Int,
    val toPeriod: Int? = null, // null means "through the last period"
    val minutes: Int
)

data class BreakRule(
    val afterPeriod: Int,
    val minutes: Int
)

data class PeriodOverride(
    val periodNumber: Int,
    val startMin: Int? = null,
    val durationMin: Int? = null,
    val breakAfterMin: Int? = null,
    val locked: Boolean = false
) {
    val hasAnyValue: Boolean
        get() = startMin != null || durationMin != null || breakAfterMin != null || locked
}

enum class BellSchedulePreset(val label: String, val description: String) {
    UNIFORM("Uniform", "Same duration for every class"),
    FRONT_LOADED_SPLIT("Split (1–3: 45m)", "Periods 1–3 at 45 min, 4–N at 40 min"),
    CUSTOM("Custom", "Define your own duration & break rules")
}

data class ScheduleProfile(
    val id: String = "shift_1",
    val shiftName: String = "Shift 1",
    val dayStartMin: Int = 8 * 60,
    val periodCount: Int = 7,
    val defaultDurationMin: Int = 40,
    val defaultBreakAfterMin: Int = 5,
    val rules: List<DurationRule> = emptyList(),
    val breakRules: List<BreakRule> = listOf(BreakRule(afterPeriod = 2, minutes = 15)),
    val overrides: Map<Int, PeriodOverride> = emptyMap(),
    val version: Int = CURRENT_VERSION
) {
    companion object {
        const val CURRENT_VERSION = 1
        const val MINUTES_PER_DAY = 24 * 60
    }
}

enum class RuleSource {
    OVERRIDE,
    RULE,
    DEFAULT
}

enum class IssueSeverity {
    WARNING,
    ERROR
}

enum class IssueCode {
    INVALID_DAY_START,
    NEGATIVE_OR_ZERO_DURATION,
    OVERLAP,
    MIDNIGHT_OVERFLOW,
    ORPHANED_OVERRIDE,
    DUPLICATE_RULE_RANGE,
    LOCKED_CONFLICT
}

data class ScheduleIssue(
    val code: IssueCode,
    val severity: IssueSeverity,
    val message: String,
    val periodNumber: Int? = null
)

data class CompiledPeriod(
    val periodNumber: Int,
    val startMin: Int,
    val endMin: Int,
    val durationMin: Int,
    val breakAfterMin: Int,
    val durationSource: RuleSource,
    val breakSource: RuleSource,
    val isOverridden: Boolean,
    val isLocked: Boolean
)

data class CompiledSchedule(
    val periods: List<CompiledPeriod>,
    val orphanedOverrides: Map<Int, PeriodOverride>,
    val warnings: List<ScheduleIssue>,
    val errors: List<ScheduleIssue>
) {
    val allIssues: List<ScheduleIssue>
        get() = errors + warnings
}
