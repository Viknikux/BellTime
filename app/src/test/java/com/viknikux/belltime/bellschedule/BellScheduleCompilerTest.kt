package com.viknikux.belltime.bellschedule

import com.viknikux.belltime.data.entity.PeriodConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BellScheduleCompilerTest {

    @Test
    fun `mixed 1-3 at 45m and 4-7 at 40m with multiple breaks compiles accurately for both shifts`() {
        val shift1 = ScheduleProfile(
            id = "shift_1",
            shiftName = "Shift 1",
            dayStartMin = 8 * 60, // 08:00
            periodCount = 7,
            defaultDurationMin = 40,
            defaultBreakAfterMin = 5,
            rules = listOf(
                DurationRule(fromPeriod = 1, toPeriod = 3, minutes = 45),
                DurationRule(fromPeriod = 4, toPeriod = null, minutes = 40)
            ),
            breakRules = listOf(
                BreakRule(afterPeriod = 2, minutes = 10),
                BreakRule(afterPeriod = 3, minutes = 15)
            )
        )

        val compiled1 = BellScheduleCompiler.compileSchedule(shift1)
        assertTrue(compiled1.errors.isEmpty())
        assertEquals(7, compiled1.periods.size)

        // Period 1: 08:00 - 08:45 (break 5)
        assertEquals(480, compiled1.periods[0].startMin)
        assertEquals(525, compiled1.periods[0].endMin)
        assertEquals(5, compiled1.periods[0].breakAfterMin)
        assertEquals(RuleSource.RULE, compiled1.periods[0].durationSource)

        // Period 2: 08:50 - 09:35 (break 10)
        assertEquals(530, compiled1.periods[1].startMin)
        assertEquals(575, compiled1.periods[1].endMin)
        assertEquals(10, compiled1.periods[1].breakAfterMin)

        // Period 3: 09:45 - 10:30 (break 15)
        assertEquals(585, compiled1.periods[2].startMin)
        assertEquals(630, compiled1.periods[2].endMin)
        assertEquals(15, compiled1.periods[2].breakAfterMin)

        // Period 4: 10:45 - 11:25 (40m, break 5)
        assertEquals(645, compiled1.periods[3].startMin)
        assertEquals(685, compiled1.periods[3].endMin)
        assertEquals(40, compiled1.periods[3].durationMin)

        // Last period never gets a trailing break
        assertEquals(0, compiled1.periods.last().breakAfterMin)

        // Shift 2 offset by +5h30m (13:30)
        val shift2 = shift1.copy(id = "shift_2", shiftName = "Shift 2", dayStartMin = 13 * 60 + 30)
        val compiled2 = BellScheduleCompiler.compileSchedule(shift2)
        assertTrue(compiled2.errors.isEmpty())
        assertEquals(13 * 60 + 30, compiled2.periods.first().startMin)
        assertEquals(compiled1.periods.last().endMin - compiled1.periods.first().startMin,
            compiled2.periods.last().endMin - compiled2.periods.first().startMin)
    }

    @Test
    fun `shrinking periodCount from 7 to 5 and back to 7 preserves period 6-7 overrides`() {
        val original = ScheduleProfile(
            dayStartMin = 8 * 60,
            periodCount = 7,
            defaultDurationMin = 40,
            defaultBreakAfterMin = 5,
            overrides = mapOf(
                6 to PeriodOverride(periodNumber = 6, durationMin = 50),
                7 to PeriodOverride(periodNumber = 7, durationMin = 30, locked = true)
            )
        )

        val shrunk = original.copy(periodCount = 5)
        val compiledShrunk = BellScheduleCompiler.compileSchedule(shrunk)
        assertEquals(5, compiledShrunk.periods.size)
        assertEquals(setOf(6, 7), compiledShrunk.orphanedOverrides.keys)
        assertTrue(compiledShrunk.warnings.any { it.code == IssueCode.ORPHANED_OVERRIDE })

        // Expand back to 7 — overrides for 6 and 7 must still be intact
        val expanded = shrunk.copy(periodCount = 7)
        val compiledExpanded = BellScheduleCompiler.compileSchedule(expanded)
        assertEquals(7, compiledExpanded.periods.size)
        assertTrue(compiledExpanded.orphanedOverrides.isEmpty())
        assertEquals(50, compiledExpanded.periods[5].durationMin)
        assertEquals(RuleSource.OVERRIDE, compiledExpanded.periods[5].durationSource)
        assertEquals(30, compiledExpanded.periods[6].durationMin)
        assertTrue(compiledExpanded.periods[6].isLocked)
    }

    @Test
    fun `midnight overflow emits structured warning without throwing`() {
        val late = ScheduleProfile(
            dayStartMin = 23 * 60 + 30,
            periodCount = 2,
            defaultDurationMin = 45,
            defaultBreakAfterMin = 10
        )

        val compiled = BellScheduleCompiler.compileSchedule(late)
        assertTrue(compiled.warnings.any { it.code == IssueCode.MIDNIGHT_OVERFLOW })

        val configs = BellScheduleCompiler.toPeriodConfigs(compiled, shiftType = 2)
        assertEquals(2, configs.size)
        assertTrue(configs.all { it.startTimeMinutes in 0..1439 && it.endTimeMinutes in 0..1439 })
    }

    @Test
    fun `overlapping rule ranges emit warning and use deterministic first-match precedence`() {
        val profile = ScheduleProfile(
            dayStartMin = 8 * 60,
            periodCount = 4,
            rules = listOf(
                DurationRule(fromPeriod = 1, toPeriod = 3, minutes = 45),
                DurationRule(fromPeriod = 2, toPeriod = 4, minutes = 35)
            ),
            breakRules = emptyList()
        )

        val compiled = BellScheduleCompiler.compileSchedule(profile)
        assertTrue(compiled.warnings.any { it.code == IssueCode.DUPLICATE_RULE_RANGE })
        // First rule wins for periods 2 and 3
        assertEquals(45, compiled.periods[1].durationMin)
        assertEquals(45, compiled.periods[2].durationMin)
        assertEquals(35, compiled.periods[3].durationMin)
    }

    @Test
    fun `round-trip JSON serialization and legacy migration preserve schedules`() {
        val original = BellScheduleStorage.presetProfile(
            preset = BellSchedulePreset.CUSTOM,
            shiftType = 1,
            dayStartMin = 7 * 60 + 45,
            periodCount = 6
        ).copy(
            overrides = mapOf(3 to PeriodOverride(periodNumber = 3, durationMin = 55, locked = true))
        )

        val json = BellScheduleStorage.toJson(original)
        val restored = BellScheduleStorage.fromJson(json)
        assertNotNull(restored)
        assertEquals(original, restored)

        val legacyConfigs = listOf(
            PeriodConfig(periodNumber = 1, shiftType = 1, startTimeMinutes = 480, endTimeMinutes = 525),
            PeriodConfig(periodNumber = 2, shiftType = 1, startTimeMinutes = 530, endTimeMinutes = 575),
            PeriodConfig(periodNumber = 3, shiftType = 1, startTimeMinutes = 590, endTimeMinutes = 630)
        )
        val migrated = BellScheduleStorage.migrateLegacyPeriodConfigs(legacyConfigs, shiftType = 1)
        val recompiled = BellScheduleCompiler.compileSchedule(migrated)
        assertEquals(3, recompiled.periods.size)
        assertEquals(480, recompiled.periods[0].startMin)
        assertEquals(525, recompiled.periods[0].endMin)
        assertEquals(590, recompiled.periods[2].startMin)
        assertEquals(630, recompiled.periods[2].endMin)
    }
}
