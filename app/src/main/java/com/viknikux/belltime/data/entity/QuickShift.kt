package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "quick_shifts")
data class QuickShift(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateIso: String, // e.g. "2025-05-18"
    val overrideScheduleJson: String? = null,
    val quickShiftMinutes: Int = 0
) {
    companion object {
        const val MIN_OFFSET_MINUTES = -30
        const val MAX_OFFSET_MINUTES = 30

        fun normalizeOffsetMinutes(minutes: Int): Int =
            minutes.coerceIn(MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES)
    }
}
