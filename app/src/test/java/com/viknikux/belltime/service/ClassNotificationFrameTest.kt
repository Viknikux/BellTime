package com.viknikux.belltime.service

import com.viknikux.belltime.data.model.PeriodState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClassNotificationFrameTest {
    @Test fun formatsMainTitleWithSeconds() {
        assertEquals("18 min 23s left • Math", ClassNotificationFrame.title(1103, "Math"))
        assertEquals("0 min 0s left • Break", ClassNotificationFrame.title(-1, "Break"))
    }

    @Test fun updatesTimeAndProgressFromSameDeadlineAndClampsAtEnd() {
        val state = PeriodState.InBreak(remainingMinutes = 1, progress = 0.5f, elapsedPercentage = 0.5f)
        val frame = ClassNotificationFrame.from(state, 10_250L)!!
        assertEquals(70_000L, frame.endAtMillis)
        val later = frame.stateAt(20_000L) as PeriodState.InBreak
        assertEquals(50, later.remainingSeconds)
        assertEquals(0.583333f, later.elapsedPercentage, 0.0001f)
        val ended = frame.stateAt(100_000L) as PeriodState.InBreak
        assertEquals(0, ended.remainingSeconds)
        assertEquals(1f, ended.elapsedPercentage, 0.0001f)
    }

    @Test fun noTickerForOffHours() {
        assertNull(ClassNotificationFrame.from(PeriodState.NoScheduleConfigured, 10_000L))
    }
}
