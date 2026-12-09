package com.viknikux.belltime

import com.viknikux.belltime.data.entity.FocusSession
import com.viknikux.belltime.util.PomodoroEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class PomodoroEngineTest {
    @Test
    fun pauseResumeUsesRemainingTimeFromTimestamp() {
        val session = FocusSession(status = "RUNNING", phaseEndsAtMillis = 80_000L)
        val paused = PomodoroEngine.pause(session, 25_000L)
        assertEquals(55_000L, paused.pausedRemainingMillis)
        val resumed = PomodoroEngine.resume(paused, 100_000L)
        assertEquals(155_000L, resumed.phaseEndsAtMillis)
    }

    @Test
    fun focusIntervalSelectsShortThenLongBreakAndStopsAtTarget() {
        val first = PomodoroEngine.advance(
            FocusSession(status = "RUNNING", phaseEndsAtMillis = 10_000L, autoStartBreaks = true, targetRounds = 4),
            10_000L
        )
        assertEquals("SHORT_BREAK", first.phase)
        assertEquals(1, first.focusRoundsCompleted)
        assertEquals(5 * 60_000L, first.phaseDurationMillis)

        val fourth = PomodoroEngine.advance(
            first.copy(status = "RUNNING", phase = "FOCUS", phaseEndsAtMillis = 20_000L, focusRoundsCompleted = 3),
            20_000L
        )
        assertEquals("LONG_BREAK", fourth.phase)
        assertEquals(15 * 60_000L, fourth.phaseDurationMillis)

        val complete = PomodoroEngine.advance(
            FocusSession(status = "RUNNING", phaseEndsAtMillis = 30_000L, targetRounds = 1),
            30_000L
        )
        assertEquals("COMPLETE", complete.status)
    }

    @Test
    fun elapsedBackgroundTimeCanAdvanceAcrossMultipleAutomaticPhases() {
        val initial = FocusSession(
            status = "RUNNING", phaseEndsAtMillis = 60_000L,
            targetRounds = 2, autoStartBreaks = true, autoStartWork = true,
            workMinutes = 1, shortBreakMinutes = 1, intervalsBeforeLongBreak = 4
        )
        val after = PomodoroEngine.advance(initial, 2 * 60_000L)
        assertEquals("FOCUS", after.phase)
        assertEquals(1, after.focusRoundsCompleted)
        assertEquals(3 * 60_000L, after.phaseEndsAtMillis)
    }
}
