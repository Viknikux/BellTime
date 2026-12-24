package com.viknikux.belltime.util

import com.viknikux.belltime.data.entity.ShiftRotation

/** Keeps rotation boundaries while restoring the shift that was active at export. */
internal object BackupShiftRestore {
    fun alignActiveShift(rotation: ShiftRotation, activeShift: Int, nowMillis: Long): ShiftRotation {
        if (activeShift !in 1..2) return rotation
        val calculated = ShiftRotationEngine.calculateActiveShift(nowMillis, rotation)
        return if (calculated == activeShift) rotation else rotation.copy(currentShift = 3 - rotation.currentShift.coerceIn(1, 2))
    }
}
