package com.viknikux.belltime.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shift_rotations")
data class ShiftRotation(
    @PrimaryKey
    val id: Long = 1,
    val rotationType: String = "2-WEEK", // "2-WEEK", "WEEKLY", "DAILY"
    val currentShift: Int = 1,          // 1 or 2
    val shiftStartDateMillis: Long = System.currentTimeMillis(),
    val shiftEndDateMillis: Long? = null
)
