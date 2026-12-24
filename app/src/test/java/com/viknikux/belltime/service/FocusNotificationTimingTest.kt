package com.viknikux.belltime.service

import org.junit.Assert.assertEquals
import org.junit.Test

class FocusNotificationTimingTest {
    @Test fun runningCountdownAndProgressShareDeadline() {
        val first = FocusNotificationTiming.calculate("RUNNING", 60_000, 0, 60_000, 20_000)
        val next = FocusNotificationTiming.calculate("RUNNING", 60_000, 0, 60_000, 21_000)
        assertEquals(40L, first.remainingSeconds)
        assertEquals(39L, next.remainingSeconds)
        assertEquals(0.35f, next.progress, 0.0001f)
        assertEquals(0L, FocusNotificationTiming.calculate("RUNNING", 60_000, 0, 60_000, 80_000).remainingSeconds)
    }

    @Test fun pauseFreezesAndResumeUsesNewDeadline() {
        val paused = FocusNotificationTiming.calculate("PAUSED", 60_000, 40_000, 60_000, 100_000)
        assertEquals(paused, FocusNotificationTiming.calculate("PAUSED", 60_000, 40_000, 60_000, 200_000))
        val resumed = FocusNotificationTiming.calculate("RUNNING", 240_000, 0, 60_000, 210_000)
        assertEquals(30L, resumed.remainingSeconds)
        assertEquals(0.5f, resumed.progress, 0.0001f)
    }
}
