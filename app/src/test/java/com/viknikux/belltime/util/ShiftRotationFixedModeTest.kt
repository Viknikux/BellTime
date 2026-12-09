package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.ShiftRotation
import org.junit.Assert.assertEquals
import org.junit.Test

class ShiftRotationFixedModeTest {
    @Test
    fun fixedModeKeepsSelectedShiftAcrossDates() {
        val rotation = ShiftRotation(
            rotationType = "FIXED",
            currentShift = 2,
            shiftStartDateMillis = 1_000L,
            shiftEndDateMillis = 2_000L
        )

        assertEquals(2, ShiftRotationEngine.calculateActiveShift(1_000L, rotation))
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(20_000_000_000L, rotation))
    }
}
