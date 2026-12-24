package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.ShiftRotation
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BackupShiftRestoreTest {
    private fun day(date: String) = LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun restoresActiveShiftAcrossRotationBlocksWithoutChangingBoundaries() {
        val rotation = ShiftRotation(rotationType = "1-WEEK", currentShift = 1,
            shiftStartDateMillis = day("2026-12-07"), shiftEndDateMillis = day("2026-12-13"))
        val now = day("2026-12-15")
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(now, rotation))
        val restored = BackupShiftRestore.alignActiveShift(rotation, 1, now)
        assertEquals(1, ShiftRotationEngine.calculateActiveShift(now, restored))
        assertEquals(rotation.shiftStartDateMillis, restored.shiftStartDateMillis)
        assertEquals(rotation.shiftEndDateMillis, restored.shiftEndDateMillis)
        assertEquals(2, ShiftRotationEngine.calculateActiveShift(day("2026-12-22"), restored))
    }

    @Test fun fixedShiftAndInvalidMetadataDoNotDisturbRotation() {
        val rotation = ShiftRotation(rotationType = "FIXED", currentShift = 2)
        assertEquals(rotation, BackupShiftRestore.alignActiveShift(rotation, 2, 0))
        assertEquals(rotation, BackupShiftRestore.alignActiveShift(rotation, 9, 0))
    }
}
