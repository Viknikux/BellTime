package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.FocusSession
import org.junit.Assert.assertEquals
import org.junit.Test

class FocusTimerControlReducerTest {
    @Test
    fun pauseFreezesRemainingTimeAndRepeatingPauseIsSafe() {
        val running = session(status = "RUNNING", phaseEndsAt = 50_000L)

        val paused = reduceFocusTimerControl(running, FocusTimerControl.PAUSE, nowMillis = 20_000L)
        val repeatedPause = reduceFocusTimerControl(paused, FocusTimerControl.PAUSE, nowMillis = 40_000L)

        assertEquals("PAUSED", repeatedPause.status)
        assertEquals(30_000L, repeatedPause.pausedRemainingMillis)
    }

    @Test
    fun resumeReanchorsFromTheFrozenRemainingTime() {
        val paused = session(status = "PAUSED", pausedRemainingMillis = 30_000L)

        val resumed = reduceFocusTimerControl(paused, FocusTimerControl.RESUME, nowMillis = 40_000L)

        assertEquals("RUNNING", resumed.status)
        assertEquals(70_000L, resumed.phaseEndsAtMillis)
        assertEquals(0L, resumed.pausedRemainingMillis)
    }

    @Test
    fun toggleUsesTheLatestPersistedStateInBothDirections() {
        val running = session(status = "RUNNING", phaseEndsAt = 50_000L)
        val paused = reduceFocusTimerControl(running, FocusTimerControl.TOGGLE, nowMillis = 20_000L)
        val resumed = reduceFocusTimerControl(paused, FocusTimerControl.TOGGLE, nowMillis = 40_000L)

        assertEquals("PAUSED", paused.status)
        assertEquals(30_000L, paused.pausedRemainingMillis)
        assertEquals("RUNNING", resumed.status)
        assertEquals(70_000L, resumed.phaseEndsAtMillis)
    }

    @Test
    fun pauseAtAnExpiredBoundaryReconcilesBeforeApplyingTheButtonAction() {
        val running = session(status = "RUNNING", phaseEndsAt = 10_000L)

        val updated = reduceFocusTimerControl(running, FocusTimerControl.PAUSE, nowMillis = 10_001L)

        assertEquals("SHORT_BREAK", updated.phase)
        assertEquals("PAUSED", updated.status)
        assertEquals(5 * 60_000L, updated.pausedRemainingMillis)
    }

    private fun session(
        status: String,
        phaseEndsAt: Long = 0L,
        pausedRemainingMillis: Long = 0L
    ) = FocusSession(
        status = status,
        phaseEndsAtMillis = phaseEndsAt,
        pausedRemainingMillis = pausedRemainingMillis,
        phaseDurationMillis = 60_000L,
        workMinutes = 1,
        shortBreakMinutes = 5,
        longBreakMinutes = 15
    )
}
